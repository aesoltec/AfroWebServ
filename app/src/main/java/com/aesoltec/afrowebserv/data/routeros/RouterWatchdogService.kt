package com.aesoltec.afrowebserv.data.routeros

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.aesoltec.afrowebserv.R
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class WatchdogAlert(
    val timestamp: String,
    val routerName: String,
    val severity: String, // "CRITICAL" | "WARNING" | "INFO"
    val message: String
)

object WatchdogStore {
    private const val PREFS = "afro_watchdog_prefs"
    private const val KEY_RUNNING = "wd_running"
    private const val KEY_CPU_LIMIT = "wd_cpu_limit"
    private const val KEY_RAM_LIMIT = "wd_ram_limit"
    private const val KEY_INTERVAL_SEC = "wd_interval_sec"
    private const val KEY_ALERTS = "wd_alerts_json"
    private const val KEY_LAST_CLIENTS = "wd_last_active_clients"

    fun isEnabled(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_RUNNING, false)

    fun setEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_RUNNING, enabled).apply()
    }

    fun getCpuThreshold(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_CPU_LIMIT, 85)

    fun getRamThreshold(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_RAM_LIMIT, 85)

    fun getIntervalSeconds(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_INTERVAL_SEC, 60)

    fun saveSettings(context: Context, cpu: Int, ram: Int, intervalSec: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_CPU_LIMIT, cpu.coerceIn(50, 99))
            .putInt(KEY_RAM_LIMIT, ram.coerceIn(50, 99))
            .putInt(KEY_INTERVAL_SEC, intervalSec.coerceIn(15, 600))
            .apply()
    }

    fun setLastActiveClients(context: Context, count: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putInt(KEY_LAST_CLIENTS, count).apply()
    }

    fun getLastActiveClients(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_LAST_CLIENTS, 0)

    fun getAlerts(context: Context): List<WatchdogAlert> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_ALERTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WatchdogAlert(
                    timestamp = o.optString("ts"),
                    routerName = o.optString("router"),
                    severity = o.optString("sev", "INFO"),
                    message = o.optString("msg")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun pushAlert(context: Context, alert: WatchdogAlert) {
        val current = getAlerts(context).toMutableList()
        current.add(0, alert)
        val trimmed = current.take(40)
        val arr = JSONArray()
        trimmed.forEach { a ->
            arr.put(JSONObject().apply {
                put("ts", a.timestamp)
                put("router", a.routerName)
                put("sev", a.severity)
                put("msg", a.message)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putString(KEY_ALERTS, arr.toString()).apply()
    }

    fun clearAlerts(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_ALERTS).apply()
    }
}

class RouterWatchdogService : Service() {
    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var pollJob: Job? = null

    companion object {
        const val CHANNEL_ID = "afrowebserv_watchdog"
        const val ALERT_CHANNEL_ID = "afrowebserv_watchdog_alerts"
        private const val FG_NOTIF_ID = 4101

        fun start(context: Context) {
            WatchdogStore.setEnabled(context, true)
            val intent = Intent(context, RouterWatchdogService::class.java)
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                WatchdogStore.setEnabled(context, false)
            }
        }

        fun stop(context: Context) {
            WatchdogStore.setEnabled(context, false)
            context.stopService(Intent(context, RouterWatchdogService::class.java))
        }
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        createChannels()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val statusNotif = buildStatusNotification("Surveillance proactive des routeurs active")
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(FG_NOTIF_ID, statusNotif, ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        } else {
            startForeground(FG_NOTIF_ID, statusNotif)
        }
        if (pollJob?.isActive != true) {
            pollJob = serviceScope.launch {
                while (isActive) {
                    runSweepOnce()
                    val waitSec = WatchdogStore.getIntervalSeconds(applicationContext)
                    delay(waitSec * 1000L)
                }
            }
        }
        return START_STICKY
    }

    private suspend fun runSweepOnce() {
        val sites = MikhmonRepository(applicationContext).getSites().filter { it.ip.isNotBlank() }
        val cpuLimit = WatchdogStore.getCpuThreshold(applicationContext)
        val ramLimit = WatchdogStore.getRamThreshold(applicationContext)
        val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)
        var totalActive = 0

        for (site in sites) {
            val client = RouterOsApiClient(
                host = site.ip.trim(),
                port = site.port,
                timeoutMs = 2500,
                useTls = site.useTls || site.port == 8729
            )
            val ok = client.connectAndLogin(site.user, site.pass)
            val now = timeFmt.format(Date())
            if (!ok) {
                val msg = "Routeur injoignable (${site.ip}:${site.port})"
                recordAndNotify(WatchdogAlert(now, site.name, "CRITICAL", msg))
                client.close()
                continue
            }
            try {
                val res = client.getSystemResource()
                val activeCount = client.getActiveUsers().size
                totalActive += activeCount

                if (res.cpuLoad >= cpuLimit) {
                    recordAndNotify(WatchdogAlert(now, site.name, "WARNING", "Pic CPU élevé : ${res.cpuLoad}% (seuil $cpuLimit%)"))
                }
                if (res.memoryUsedPercent >= ramLimit) {
                    recordAndNotify(WatchdogAlert(now, site.name, "WARNING", "Mémoire RAM élevée : ${res.memoryUsedPercent}% (seuil $ramLimit%)"))
                }

                // Check recent brute-force login failures in logs
                val logs = client.queryMaps("/log/print").takeLast(25)
                val failedLogins = logs.count { it["message"]?.contains("login failure", true) == true }
                if (failedLogins >= 5) {
                    recordAndNotify(WatchdogAlert(now, site.name, "CRITICAL", "Alerte brute-force : $failedLogins échecs de connexion récents !"))
                }
            } catch (_: Exception) {
            } finally {
                client.close()
            }
        }
        WatchdogStore.setLastActiveClients(applicationContext, totalActive)
    }

    private fun recordAndNotify(alert: WatchdogAlert) {
        WatchdogStore.pushAlert(applicationContext, alert)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            androidx.core.content.ContextCompat.checkSelfPermission(
                this,
                android.Manifest.permission.POST_NOTIFICATIONS
            ) != android.content.pm.PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        val notif = NotificationCompat.Builder(this, ALERT_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("${alert.routerName} · ${alert.severity}")
            .setContentText(alert.message)
            .setPriority(NotificationCompat.PRIORITY_HIGH)
            .setAutoCancel(true)
            .build()
        runCatching { nm.notify((System.currentTimeMillis() and 0x7FFF).toInt(), notif) }
    }

    private fun buildStatusNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("AfroWebServ Watchdog")
            .setContentText(text)
            .setOngoing(true)
            .build()
    }

    private fun createChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, "Surveillance Watchdog", NotificationManager.IMPORTANCE_LOW)
            )
            nm.createNotificationChannel(
                NotificationChannel(ALERT_CHANNEL_ID, "Alertes Routeurs", NotificationManager.IMPORTANCE_HIGH)
            )
        }
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        pollJob?.cancel()
        WatchdogStore.setEnabled(applicationContext, false)
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        pollJob?.cancel()
        serviceScope.cancel()
        super.onDestroy()
    }
}
