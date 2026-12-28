package com.example.server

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
import androidx.core.app.ServiceCompat
import com.example.AfroWebServApp
import com.example.MainActivity
import com.example.R

class WebServerService : Service() {
    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        val app = application as AfroWebServApp
        when (intent?.action) {
            ACTION_STOP -> {
                app.webServer.stop()
                app.phpRuntime.stop()
                stopForeground(STOP_FOREGROUND_REMOVE)
                stopSelf()
                return START_NOT_STICKY
            }
            else -> {
                val port = intent?.getIntExtra(EXTRA_PORT, 8080) ?: 8080
                val bindLan = intent?.getBooleanExtra(EXTRA_BIND_LAN, false) ?: false
                val site = intent?.getStringExtra(EXTRA_SITE) ?: "portail-hotspot"
                ensureChannel()
                val notification = buildNotification(port, bindLan)
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    ServiceCompat.startForeground(
                        this,
                        NOTIF_ID,
                        notification,
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                            ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC
                        } else {
                            0
                        },
                    )
                } else {
                    startForeground(NOTIF_ID, notification)
                }
                app.webServer.start(port, bindLan, site)
                return START_STICKY
            }
        }
    }

    override fun onDestroy() {
        (application as? AfroWebServApp)?.let {
            it.webServer.stop()
            it.phpRuntime.stop()
        }
        super.onDestroy()
    }

    private fun ensureChannel() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val mgr = getSystemService(NotificationManager::class.java)
            val ch = NotificationChannel(
                CHANNEL_ID,
                getString(R.string.notif_channel_server),
                NotificationManager.IMPORTANCE_LOW,
            )
            mgr.createNotificationChannel(ch)
        }
    }

    private fun buildNotification(port: Int, bindLan: Boolean) = run {
        val openIntent = PendingIntent.getActivity(
            this,
            0,
            Intent(this, MainActivity::class.java),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val stopIntent = PendingIntent.getService(
            this,
            1,
            Intent(this, WebServerService::class.java).setAction(ACTION_STOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        val scopeLabel = if (bindLan) "LAN + local" else "local uniquement"
        NotificationCompat.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(getString(R.string.notif_server_title))
            .setContentText("Port $port ($scopeLabel)")
            .setOngoing(true)
            .setContentIntent(openIntent)
            .addAction(0, getString(R.string.server_action_stop), stopIntent)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "afrowebserv_http"
        private const val NOTIF_ID = 4101
        const val ACTION_START = "com.aesoltec.afrowebserv.START_SERVER"
        const val ACTION_STOP = "com.aesoltec.afrowebserv.STOP_SERVER"
        const val EXTRA_PORT = "extra_port"
        const val EXTRA_BIND_LAN = "extra_bind_lan"
        const val EXTRA_SITE = "extra_site"

        fun start(context: Context, port: Int, bindLan: Boolean, site: String) {
            val intent = Intent(context, WebServerService::class.java).apply {
                action = ACTION_START
                putExtra(EXTRA_PORT, port)
                putExtra(EXTRA_BIND_LAN, bindLan)
                putExtra(EXTRA_SITE, site)
            }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
                context.startForegroundService(intent)
            } else {
                context.startService(intent)
            }
        }

        fun stop(context: Context) {
            val intent = Intent(context, WebServerService::class.java).setAction(ACTION_STOP)
            context.startService(intent)
        }
    }
}
