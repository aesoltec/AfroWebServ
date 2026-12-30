package com.aesoltec.afrowebserv.data.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.net.wifi.WifiManager
import android.os.Build
import android.os.IBinder
import android.os.PowerManager
import androidx.core.app.NotificationCompat
import com.aesoltec.afrowebserv.MainActivity
import com.aesoltec.afrowebserv.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

class LocalServerService : Service() {

    private val serviceScope = CoroutineScope(Dispatchers.Main + SupervisorJob())
    private var statusObserverJob: Job? = null
    private var wakeLock: PowerManager.WakeLock? = null
    private var multicastLock: WifiManager.MulticastLock? = null

    companion object {
        private const val CHANNEL_ID = "afrowebserv_local_server"
        private const val NOTIF_ID = 1080
        const val ACTION_START = "com.aesoltec.afrowebserv.action.START_SERVER"
        const val ACTION_STOP = "com.aesoltec.afrowebserv.action.STOP_SERVER"

        fun startService(context: Context) {
            val intent = Intent(context, LocalServerService::class.java).apply {
                action = ACTION_START
            }
            try {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                    context.startForegroundService(intent)
                } else {
                    context.startService(intent)
                }
            } catch (_: Exception) {
                LocalMikhmonServer.start(context.applicationContext)
            }
        }

        fun stopService(context: Context) {
            val intent = Intent(context, LocalServerService::class.java).apply {
                action = ACTION_STOP
            }
            try {
                context.startService(intent)
            } catch (_: Exception) {
                LocalMikhmonServer.stop()
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        ensureChannel()
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            LocalMikhmonServer.stop()
            releaseLocks()
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        acquireLocks()
        LocalMikhmonServer.start(applicationContext)

        val notification = buildNotification(LocalMikhmonServer.status.value)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }

        if (statusObserverJob == null) {
            statusObserverJob = serviceScope.launch {
                LocalMikhmonServer.status
                    .map { Triple(it.isRunning, it.port, it.engineMode) }
                    .distinctUntilChanged()
                    .collect {
                        val mgr = getSystemService(NotificationManager::class.java)
                        mgr?.notify(NOTIF_ID, buildNotification(LocalMikhmonServer.status.value))
                    }
            }
        }

        return START_STICKY
    }

    override fun onTimeout(startId: Int, fgsType: Int) {
        LocalMikhmonServer.stop()
        releaseLocks()
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf(startId)
    }

    override fun onDestroy() {
        statusObserverJob?.cancel()
        statusObserverJob = null
        serviceScope.cancel()
        releaseLocks()
        super.onDestroy()
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun acquireLocks() {
        try {
            if (wakeLock == null) {
                val pm = getSystemService(POWER_SERVICE) as PowerManager
                wakeLock = pm.newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "afrowebserv:php").apply {
                    setReferenceCounted(false)
                }
            }
            if (wakeLock?.isHeld == false) {
                wakeLock?.acquire()
            }
        } catch (_: Exception) { }

        try {
            if (multicastLock == null) {
                val wm = applicationContext.getSystemService(WIFI_SERVICE) as WifiManager
                multicastLock = wm.createMulticastLock("afro").apply {
                    setReferenceCounted(false)
                }
            }
            if (multicastLock?.isHeld == false) {
                multicastLock?.acquire()
            }
        } catch (_: Exception) { }
    }

    private fun releaseLocks() {
        try {
            if (wakeLock?.isHeld == true) wakeLock?.release()
        } catch (_: Exception) { }
        try {
            if (multicastLock?.isHeld == true) multicastLock?.release()
        } catch (_: Exception) { }
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java) ?: return
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Serveur Local AfroWebServ",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Maintient le serveur PHP Mikhmon actif sur 127.0.0.1:8080"
                    setShowBadge(false)
                }
                mgr.createNotificationChannel(ch)
            }
        }
    }

    private fun buildNotification(status: LocalServerStatus): Notification {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, LocalServerService::class.java).apply { action = ACTION_STOP },
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val modeLabel = if (status.engineMode == ServerEngineMode.NATIVE_PHP) {
            "PHP 7.4 Natif"
        } else {
            "Moteur Mikhmon intégré"
        }
        val stateText = when {
            status.isRunning -> "${status.baseUrl}/ ($modeLabel)"
            status.isStarting -> "Démarrage du serveur Mikhmon…"
            else -> status.lastError ?: "Serveur arrêté"
        }

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("AfroWebServ · Serveur Mikhmon")
            .setContentText(stateText)
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Arrêter", stopIntent)
            .build()
    }
}
