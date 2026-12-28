package com.aesoltec.afrowebserv.data.server

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.aesoltec.afrowebserv.MainActivity
import com.aesoltec.afrowebserv.R

class LocalServerService : Service() {

    companion object {
        private const val CHANNEL_ID = "afrowebserv_local_server"
        private const val NOTIF_ID = 1080
        const val ACTION_START = "com.aesoltec.afrowebserv.action.START_SERVER"
        const val ACTION_STOP = "com.aesoltec.afrowebserv.action.STOP_SERVER"

        fun startService(context: Context) {
            val intent = Intent(context, LocalServerService::class.java).apply {
                action = ACTION_START
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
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
            stopForeground(STOP_FOREGROUND_REMOVE)
            stopSelf()
            return START_NOT_STICKY
        }

        LocalMikhmonServer.start(applicationContext)
        val status = LocalMikhmonServer.status.value
        val notification = buildNotification(status)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            startForeground(
                NOTIF_ID,
                notification,
                ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
            )
        } else {
            startForeground(NOTIF_ID, notification)
        }
        return START_STICKY
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java) ?: return
            if (mgr.getNotificationChannel(CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    CHANNEL_ID,
                    "Serveur Local AfroWebServ",
                    NotificationManager.IMPORTANCE_LOW
                ).apply {
                    description = "Maintient le serveur Mikhmon actif sur 127.0.0.1:8080"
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

        return NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle("AfroWebServ · Serveur actif")
            .setContentText("${status.baseUrl}/ ($modeLabel)")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, "Arrêter", stopIntent)
            .build()
    }
}
