package com.aesoltec.afrowebserv.widget

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import com.aesoltec.afrowebserv.MainActivity
import com.aesoltec.afrowebserv.R
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.routeros.WatchdogStore
import com.aesoltec.afrowebserv.data.server.LocalMikhmonServer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch

class AfroWebServWidgetProvider : AppWidgetProvider() {

    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        val pending = goAsync()
        val appCtx = context.applicationContext
        CoroutineScope(Dispatchers.IO).launch {
            try {
                for (id in appWidgetIds) {
                    updateWidget(appCtx, appWidgetManager, id)
                }
            } finally {
                pending.finish()
            }
        }
    }

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action == ACTION_REFRESH) {
            val mgr = AppWidgetManager.getInstance(context)
            val ids = mgr.getAppWidgetIds(ComponentName(context, AfroWebServWidgetProvider::class.java))
            onUpdate(context, mgr, ids)
            return
        }
        super.onReceive(context, intent)
    }

    companion object {
        const val ACTION_REFRESH = "com.aesoltec.afrowebserv.WIDGET_REFRESH"

        fun updateWidget(context: Context, manager: AppWidgetManager, appWidgetId: Int) {
            val views = RemoteViews(context.packageName, R.layout.widget_afrowebserv)
            val srvStatus = LocalMikhmonServer.status.value
            val serverUp = srvStatus.isRunning
            val sitesCount = runCatching { MikhmonRepository(context).getSites().size }.getOrDefault(0)
            val clientsCount = WatchdogStore.getLastActiveClients(context)
            val alertsCount = WatchdogStore.getAlerts(context).size

            views.setTextViewText(
                R.id.widget_server_status,
                if (serverUp) "● Serveur ACTIF · ${srvStatus.baseUrl.removePrefix("http://")}" else "○ Serveur local arrêté"
            )
            views.setTextViewText(
                R.id.widget_metrics,
                "$sitesCount site(s) · $clientsCount client(s) actifs · $alertsCount alerte(s)"
            )

            val openIntent = Intent(context, MainActivity::class.java)
            val openPending = PendingIntent.getActivity(
                context,
                0,
                openIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_root, openPending)

            val refreshIntent = Intent(context, AfroWebServWidgetProvider::class.java).apply {
                action = ACTION_REFRESH
            }
            val refreshPending = PendingIntent.getBroadcast(
                context,
                1,
                refreshIntent,
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
            )
            views.setOnClickPendingIntent(R.id.widget_refresh, refreshPending)

            manager.updateAppWidget(appWidgetId, views)
        }
    }
}
