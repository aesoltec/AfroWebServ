package com.aesoltec.afrowebserv.data.routeros

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.aesoltec.afrowebserv.R
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ScheduledBackupConfig(
    val enabled: Boolean = false,
    val intervalHours: Int = 24,
    val wifiOnly: Boolean = true,
    val saveOnRouterToo: Boolean = false,
    val maxSnapshotsPerRouter: Int = 10,
    val maxAgeDays: Int = 30,
    val maxTotalStorageMb: Int = 25,
    val nextRunEpochMs: Long = 0L,
    val lastRunEpochMs: Long = 0L
)

data class ScheduledBackupLogEntry(
    val timestamp: String,
    val routerName: String,
    val status: String, // "OK" | "SKIP" | "ERR" | "PRUNE"
    val message: String,
    val bytesDelta: Long = 0L
)

data class RetentionResult(
    val prunedCount: Int,
    val freedBytes: Long,
    val remainingCount: Int,
    val remainingBytes: Long
)

object BackupSchedulerStore {
    private const val PREFS = "afro_backup_scheduler_prefs"
    private const val KEY_ENABLED = "bs_enabled"
    private const val KEY_INTERVAL_H = "bs_interval_hours"
    private const val KEY_WIFI_ONLY = "bs_wifi_only"
    private const val KEY_SAVE_ROUTER = "bs_save_router"
    private const val KEY_MAX_COUNT = "bs_max_count"
    private const val KEY_MAX_AGE_DAYS = "bs_max_age_days"
    private const val KEY_MAX_STORAGE_MB = "bs_max_storage_mb"
    private const val KEY_NEXT_RUN = "bs_next_run"
    private const val KEY_LAST_RUN = "bs_last_run"
    private const val KEY_LOGS = "bs_logs_json"

    fun loadConfig(context: Context): ScheduledBackupConfig {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return ScheduledBackupConfig(
            enabled = sp.getBoolean(KEY_ENABLED, false),
            intervalHours = sp.getInt(KEY_INTERVAL_H, 24),
            wifiOnly = sp.getBoolean(KEY_WIFI_ONLY, true),
            saveOnRouterToo = sp.getBoolean(KEY_SAVE_ROUTER, false),
            maxSnapshotsPerRouter = sp.getInt(KEY_MAX_COUNT, 10),
            maxAgeDays = sp.getInt(KEY_MAX_AGE_DAYS, 30),
            maxTotalStorageMb = sp.getInt(KEY_MAX_STORAGE_MB, 25),
            nextRunEpochMs = sp.getLong(KEY_NEXT_RUN, 0L),
            lastRunEpochMs = sp.getLong(KEY_LAST_RUN, 0L)
        )
    }

    fun saveConfig(context: Context, cfg: ScheduledBackupConfig) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, cfg.enabled)
            .putInt(KEY_INTERVAL_H, cfg.intervalHours.coerceIn(1, 720))
            .putBoolean(KEY_WIFI_ONLY, cfg.wifiOnly)
            .putBoolean(KEY_SAVE_ROUTER, cfg.saveOnRouterToo)
            .putInt(KEY_MAX_COUNT, cfg.maxSnapshotsPerRouter.coerceIn(1, 200))
            .putInt(KEY_MAX_AGE_DAYS, cfg.maxAgeDays.coerceIn(1, 365))
            .putInt(KEY_MAX_STORAGE_MB, cfg.maxTotalStorageMb.coerceIn(2, 500))
            .putLong(KEY_NEXT_RUN, cfg.nextRunEpochMs)
            .putLong(KEY_LAST_RUN, cfg.lastRunEpochMs)
            .apply()
    }

    fun getLogs(context: Context): List<ScheduledBackupLogEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LOGS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ScheduledBackupLogEntry(
                    timestamp = o.optString("ts"),
                    routerName = o.optString("router"),
                    status = o.optString("st", "OK"),
                    message = o.optString("msg"),
                    bytesDelta = o.optLong("bytes", 0L)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun appendLog(context: Context, entry: ScheduledBackupLogEntry) {
        val current = getLogs(context).toMutableList()
        current.add(0, entry)
        val trimmed = current.take(40)
        val arr = JSONArray()
        trimmed.forEach { e ->
            arr.put(JSONObject().apply {
                put("ts", e.timestamp)
                put("router", e.routerName)
                put("st", e.status)
                put("msg", e.message)
                put("bytes", e.bytesDelta)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LOGS, arr.toString())
            .apply()
    }

    fun clearLogs(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_LOGS)
            .apply()
    }
}

object BackupSchedulerEngine {
    const val ACTION_AUTO_BACKUP_ALARM = "com.aesoltec.afrowebserv.AUTO_BACKUP_ALARM"
    private const val ALARM_REQ_CODE = 7401

    private fun buildAlarmPendingIntent(context: Context): PendingIntent {
        val intent = Intent(context, BackupSchedulerReceiver::class.java).apply {
            action = ACTION_AUTO_BACKUP_ALARM
        }
        val flags = PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        return PendingIntent.getBroadcast(context, ALARM_REQ_CODE, intent, flags)
    }

    fun applySchedule(context: Context, config: ScheduledBackupConfig): ScheduledBackupConfig {
        val alarmManager = context.getSystemService(Context.ALARM_SERVICE) as AlarmManager
        val pi = buildAlarmPendingIntent(context)
        if (!config.enabled) {
            alarmManager.cancel(pi)
            val updated = config.copy(nextRunEpochMs = 0L)
            BackupSchedulerStore.saveConfig(context, updated)
            return updated
        }
        val intervalMs = config.intervalHours.coerceIn(1, 720) * 3_600_000L
        val nextMs = System.currentTimeMillis() + intervalMs
        alarmManager.setInexactRepeating(
            AlarmManager.RTC_WAKEUP,
            nextMs,
            intervalMs,
            pi
        )
        val updated = config.copy(nextRunEpochMs = nextMs)
        BackupSchedulerStore.saveConfig(context, updated)
        return updated
    }

    fun triggerImmediateRun(context: Context, ignoreWifiConstraint: Boolean = true) {
        val intent = Intent(context, AutoBackupService::class.java).apply {
            putExtra("ignore_wifi", ignoreWifiConstraint)
        }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            context.startForegroundService(intent)
        } else {
            context.startService(intent)
        }
    }

    fun isWifiConnected(context: Context): Boolean {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager
        val net = cm.activeNetwork ?: return false
        val caps = cm.getNetworkCapabilities(net) ?: return false
        return caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) ||
            caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)
    }

    fun getTotalStorageStats(context: Context): Pair<Int, Long> {
        val all = RouterBackupEngine.listSnapshots(context)
        return all.size to all.sumOf { it.sizeBytes }
    }

    /**
     * Enforces retention policies: max age (days), max count per router, and max total disk usage (MB).
     */
    fun applyRetentionPolicies(
        context: Context,
        config: ScheduledBackupConfig = BackupSchedulerStore.loadConfig(context)
    ): RetentionResult {
        val nowMs = System.currentTimeMillis()
        val maxAgeMs = config.maxAgeDays.coerceIn(1, 365).toLong() * 86_400_000L
        val maxTotalBytes = config.maxTotalStorageMb.coerceIn(2, 500).toLong() * 1_048_576L
        var prunedCount = 0
        var freedBytes = 0L

        val all = RouterBackupEngine.listSnapshots(context)
        val kept = mutableListOf<BackupSnapshotMeta>()

        // 1. Prune by age
        for (snap in all) {
            if (nowMs - snap.file.lastModified() > maxAgeMs) {
                val sz = snap.file.length()
                if (snap.file.delete()) {
                    prunedCount++
                    freedBytes += sz
                } else {
                    kept.add(snap)
                }
            } else {
                kept.add(snap)
            }
        }

        // 2. Prune by max snapshots per router (keeping newest)
        val afterPerRouter = mutableListOf<BackupSnapshotMeta>()
        val grouped = kept.groupBy { it.routerKey }
        for ((_, list) in grouped) {
            val sorted = list.sortedByDescending { it.file.lastModified() }
            sorted.forEachIndexed { idx, snap ->
                if (idx >= config.maxSnapshotsPerRouter) {
                    val sz = snap.file.length()
                    if (snap.file.delete()) {
                        prunedCount++
                        freedBytes += sz
                    } else {
                        afterPerRouter.add(snap)
                    }
                } else {
                    afterPerRouter.add(snap)
                }
            }
        }

        // 3. Prune oldest globally if total storage exceeds limit
        val sortedByOldest = afterPerRouter.sortedBy { it.file.lastModified() }.toMutableList()
        var currentTotal = sortedByOldest.sumOf { it.file.length() }
        val iter = sortedByOldest.iterator()
        while (currentTotal > maxTotalBytes && iter.hasNext()) {
            val oldest = iter.next()
            val sz = oldest.file.length()
            if (oldest.file.delete()) {
                currentTotal -= sz
                prunedCount++
                freedBytes += sz
                iter.remove()
            }
        }

        if (prunedCount > 0) {
            val ts = SimpleDateFormat("dd/MM HH:mm:ss", Locale.FRANCE).format(Date())
            BackupSchedulerStore.appendLog(
                context,
                ScheduledBackupLogEntry(
                    timestamp = ts,
                    routerName = "Rétention",
                    status = "PRUNE",
                    message = "$prunedCount ancien(s) snapshot(s) purgé(s) (${formatBytesShort(freedBytes)} libérés)",
                    bytesDelta = -freedBytes
                )
            )
        }

        return RetentionResult(
            prunedCount = prunedCount,
            freedBytes = freedBytes,
            remainingCount = sortedByOldest.size,
            remainingBytes = currentTotal
        )
    }

    fun formatBytesShort(bytes: Long): String {
        return when {
            bytes >= 1_048_576L -> String.format(Locale.ROOT, "%.2f Mo", bytes / 1_048_576.0)
            bytes >= 1_024L -> String.format(Locale.ROOT, "%.1f Ko", bytes / 1_024.0)
            else -> "$bytes o"
        }
    }

    fun formatEpochShort(epochMs: Long): String {
        if (epochMs <= 0L) return "Non planifié"
        return SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date(epochMs))
    }
}

class BackupSchedulerReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val cfg = BackupSchedulerStore.loadConfig(context)
        when (intent.action) {
            Intent.ACTION_BOOT_COMPLETED -> {
                if (cfg.enabled) {
                    BackupSchedulerEngine.applySchedule(context, cfg)
                }
            }
            BackupSchedulerEngine.ACTION_AUTO_BACKUP_ALARM -> {
                if (cfg.enabled) {
                    val nextMs = System.currentTimeMillis() + cfg.intervalHours.coerceIn(1, 720) * 3_600_000L
                    BackupSchedulerStore.saveConfig(context, cfg.copy(nextRunEpochMs = nextMs))
                    BackupSchedulerEngine.triggerImmediateRun(context, ignoreWifiConstraint = false)
                }
            }
        }
    }
}

class AutoBackupService : Service() {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    companion object {
        private const val CH_FG = "afrowebserv_autobackup_fg"
        private const val CH_RESULT = "afrowebserv_autobackup_res"
        private const val FG_ID = 4202
    }

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            nm.createNotificationChannel(
                NotificationChannel(CH_FG, "Sauvegardes automatiques", NotificationManager.IMPORTANCE_LOW)
            )
            nm.createNotificationChannel(
                NotificationChannel(CH_RESULT, "Résultats sauvegardes", NotificationManager.IMPORTANCE_DEFAULT)
            )
        }
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val ignoreWifi = intent?.getBooleanExtra("ignore_wifi", false) ?: false
        startForeground(FG_ID, buildNotification("Sauvegarde périodique des routeurs MikroTik…"))
        scope.launch {
            runBackupSweep(ignoreWifi)
            stopSelf(startId)
        }
        return START_NOT_STICKY
    }

    private suspend fun runBackupSweep(ignoreWifi: Boolean) {
        val ctx = applicationContext
        val cfg = BackupSchedulerStore.loadConfig(ctx)
        val ts = SimpleDateFormat("dd/MM HH:mm:ss", Locale.FRANCE).format(Date())

        if (!ignoreWifi && cfg.wifiOnly && !BackupSchedulerEngine.isWifiConnected(ctx)) {
            BackupSchedulerStore.appendLog(
                ctx,
                ScheduledBackupLogEntry(ts, "Planificateur", "SKIP", "Ignoré : Wi-Fi non connecté (mode Wi-Fi uniquement)")
            )
            return
        }

        val sites = MikhmonRepository(ctx).getSites()
        if (sites.isEmpty()) {
            BackupSchedulerStore.appendLog(
                ctx,
                ScheduledBackupLogEntry(ts, "Planificateur", "SKIP", "Aucun routeur MikroTik enregistré.")
            )
            return
        }

        var okCount = 0
        var errCount = 0
        for (site in sites) {
            val before = File(ctx.filesDir, "router_backups").walkTopDown().filter { it.isFile }.sumOf { it.length() }
            val (ok, msg) = RouterBackupEngine.captureLiveSnapshot(
                context = ctx,
                routerKey = site.name,
                host = site.ip,
                port = site.port,
                user = site.user,
                pass = site.pass,
                alsoSaveOnRouter = cfg.saveOnRouterToo
            )
            val after = File(ctx.filesDir, "router_backups").walkTopDown().filter { it.isFile }.sumOf { it.length() }
            if (ok) {
                okCount++
                BackupSchedulerStore.appendLog(
                    ctx,
                    ScheduledBackupLogEntry(ts, site.name, "OK", msg, bytesDelta = (after - before).coerceAtLeast(0L))
                )
            } else {
                errCount++
                BackupSchedulerStore.appendLog(
                    ctx,
                    ScheduledBackupLogEntry(ts, site.name, "ERR", msg)
                )
            }
        }

        val retention = BackupSchedulerEngine.applyRetentionPolicies(ctx, cfg)
        BackupSchedulerStore.saveConfig(ctx, cfg.copy(lastRunEpochMs = System.currentTimeMillis()))

        val summary = "$okCount OK, $errCount erreur(s)" +
            if (retention.prunedCount > 0) " · ${retention.prunedCount} purgé(s)" else ""
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(
            FG_ID + 1,
            NotificationCompat.Builder(this, CH_RESULT)
                .setSmallIcon(R.mipmap.ic_launcher)
                .setContentTitle("Sauvegarde MikroTik terminée")
                .setContentText(summary)
                .setAutoCancel(true)
                .build()
        )
    }

    private fun buildNotification(text: String): Notification {
        return NotificationCompat.Builder(this, CH_FG)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("AfroWebServ · Backup Auto")
            .setContentText(text)
            .setOngoing(true)
            .build()
    }

    override fun onDestroy() {
        scope.cancel()
        super.onDestroy()
    }
}
