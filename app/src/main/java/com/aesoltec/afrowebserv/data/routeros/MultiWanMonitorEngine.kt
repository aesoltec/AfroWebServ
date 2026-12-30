package com.aesoltec.afrowebserv.data.routeros

import android.Manifest
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.aesoltec.afrowebserv.MainActivity
import com.aesoltec.afrowebserv.R
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

enum class WanProbeMode(val label: String) {
    ICMP_ONLY("ICMP Ping uniquement"),
    DNS_ONLY("Résolution DNS :53 uniquement"),
    ICMP_AND_DNS("Double sonde ICMP + DNS (Recommandé)")
}

enum class WanLinkHealthState(val label: String) {
    HEALTHY("Sain"),
    DEGRADED("Dégradé (Pré-panne)"),
    DOWN("Hors ligne / Failover")
}

data class WanProbeProfile(
    val id: String,
    val wanName: String,
    val interfaceName: String,
    val gatewayIp: String = "",
    val enabled: Boolean = true,
    val probeMode: WanProbeMode = WanProbeMode.ICMP_AND_DNS,
    val icmpTargetHost: String = "1.1.1.1",
    val dnsServerIp: String = "1.1.1.1",
    val dnsQueryDomain: String = "cloudflare.com",
    val intervalSec: Int = 10,
    val timeoutMs: Int = 1000,
    val degradedLatencyMs: Int = 140,
    val degradedLossPercent: Int = 25,
    val failureThresholdCount: Int = 3,
    val recoveryThresholdCount: Int = 2,
    val bindToWanInterface: Boolean = true
)

data class WanProbeHealthResult(
    val profileId: String,
    val wanName: String,
    val state: WanLinkHealthState,
    val icmpAvgMs: Double?,
    val icmpLossPercent: Int,
    val dnsAvgMs: Double?,
    val dnsResolvedOk: Boolean?,
    val summary: String,
    val timestampLabel: String
)

enum class WanAlertTriggerType(val label: String, val defaultThreshold: Int, val unit: String) {
    PRIMARY_WAN_DOWN_FAILOVER("WAN Principal coupé -> Bascule Backup", 1, "échec(s)"),
    LINK_DEGRADATION_LATENCY("Dégradation Latence WAN (Pré-panne)", 140, "ms"),
    LINK_DEGRADATION_LOSS("Pertes Paquets WAN >= Seuil", 25, "%"),
    PRIMARY_WAN_RESTORED("Rétablissement WAN Principal", 2, "succès"),
    ALL_WANS_DEGRADED("Dégradation critique Multi-WAN", 2, "WAN(s)")
}

data class WanAlertRule(
    val id: String,
    val name: String,
    val enabled: Boolean = true,
    val triggerType: WanAlertTriggerType = WanAlertTriggerType.PRIMARY_WAN_DOWN_FAILOVER,
    val targetWanName: String = "WAN1",
    val thresholdValue: Int = 1,
    val cooldownSec: Int = 60,
    val sendAndroidNotification: Boolean = true,
    val highPrioritySoundVibrate: Boolean = true,
    val sendRouterOsLog: Boolean = true,
    val sendWebhook: Boolean = false,
    val webhookUrl: String = ""
)

data class WanAlertEvent(
    val id: String,
    val timestamp: String,
    val ruleName: String,
    val wanName: String,
    val severity: String, // "CRITICAL" | "WARNING" | "INFO"
    val message: String,
    val acknowledged: Boolean = false
)

data class WanThroughputPoint(
    val timestampMs: Long,
    val timeLabel: String,
    val rxMbpsByWan: Map<String, Float>,
    val txMbpsByWan: Map<String, Float>,
    val sharePercentByWan: Map<String, Float>,
    val latencyMsByWan: Map<String, Float>
)

enum class WanSwitchoverType(val label: String) {
    FAILOVER_DOWN("Coupure -> Bascule Failover"),
    PREEMPT_DEGRADED("Pré-panne / Latence Critique"),
    WAN_RESTORED("Rétablissement WAN"),
    MANUAL_SIMULATION("Test Failover Enregistré")
}

data class WanFailoverIncident(
    val id: String,
    val routerName: String,
    val routerIp: String,
    val type: WanSwitchoverType,
    val fromWanName: String,
    val toWanName: String,
    val startedAtIso: String,
    val startedAtMs: Long,
    val recoveredAtIso: String? = null,
    val recoveredAtMs: Long? = null,
    val downtimeSeconds: Long? = null,
    val triggerReason: String
)

object WanFailoverLogStore {
    private const val PREFS = "afro_multiwan_failover_logs"
    private const val KEY_INCIDENTS = "failover_incidents_json"

    private fun formatIso(ms: Long): String =
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT).format(Date(ms))

    fun getIncidents(context: Context): List<WanFailoverIncident> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_INCIDENTS, null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WanFailoverIncident(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    routerName = o.optString("routerName", "MikroTik"),
                    routerIp = o.optString("routerIp", ""),
                    type = runCatching {
                        WanSwitchoverType.valueOf(o.optString("type", WanSwitchoverType.FAILOVER_DOWN.name))
                    }.getOrDefault(WanSwitchoverType.FAILOVER_DOWN),
                    fromWanName = o.optString("fromWan", "WAN1"),
                    toWanName = o.optString("toWan", "WAN2"),
                    startedAtIso = o.optString("startedAtIso", ""),
                    startedAtMs = o.optLong("startedAtMs", 0L),
                    recoveredAtIso = o.optString("recoveredAtIso", "").ifBlank { null },
                    recoveredAtMs = if (o.has("recoveredAtMs") && !o.isNull("recoveredAtMs")) o.optLong("recoveredAtMs") else null,
                    downtimeSeconds = if (o.has("downtimeSec") && !o.isNull("downtimeSec")) o.optLong("downtimeSec") else null,
                    triggerReason = o.optString("reason", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    private fun saveIncidents(context: Context, list: List<WanFailoverIncident>) {
        val arr = JSONArray()
        list.take(150).forEach { inc ->
            arr.put(JSONObject().apply {
                put("id", inc.id)
                put("routerName", inc.routerName)
                put("routerIp", inc.routerIp)
                put("type", inc.type.name)
                put("fromWan", inc.fromWanName)
                put("toWan", inc.toWanName)
                put("startedAtIso", inc.startedAtIso)
                put("startedAtMs", inc.startedAtMs)
                put("recoveredAtIso", inc.recoveredAtIso ?: "")
                if (inc.recoveredAtMs != null) put("recoveredAtMs", inc.recoveredAtMs)
                if (inc.downtimeSeconds != null) put("downtimeSec", inc.downtimeSeconds)
                put("reason", inc.triggerReason)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_INCIDENTS, arr.toString())
            .apply()
    }

    fun recordFailoverStart(
        context: Context,
        routerName: String,
        routerIp: String,
        fromWanName: String,
        toWanName: String,
        type: WanSwitchoverType,
        triggerReason: String
    ): WanFailoverIncident {
        val list = getIncidents(context).toMutableList()
        // Avoid duplicating an already open outage for the same WAN
        val existingOpen = list.firstOrNull {
            it.fromWanName.equals(fromWanName, ignoreCase = true) &&
                it.recoveredAtMs == null &&
                it.type == type
        }
        if (existingOpen != null) return existingOpen

        val now = System.currentTimeMillis()
        val inc = WanFailoverIncident(
            id = UUID.randomUUID().toString(),
            routerName = routerName.ifBlank { "MikroTik" },
            routerIp = routerIp,
            type = type,
            fromWanName = fromWanName,
            toWanName = toWanName,
            startedAtIso = formatIso(now),
            startedAtMs = now,
            triggerReason = triggerReason
        )
        list.add(0, inc)
        saveIncidents(context, list)
        return inc
    }

    fun recordRecovery(
        context: Context,
        routerName: String,
        routerIp: String,
        wanName: String,
        reason: String
    ) {
        val now = System.currentTimeMillis()
        val nowIso = formatIso(now)
        val list = getIncidents(context).toMutableList()
        var closedAny = false
        val updated = list.map { inc ->
            if (inc.fromWanName.equals(wanName, ignoreCase = true) &&
                inc.recoveredAtMs == null &&
                (inc.type == WanSwitchoverType.FAILOVER_DOWN ||
                    inc.type == WanSwitchoverType.PREEMPT_DEGRADED ||
                    inc.type == WanSwitchoverType.MANUAL_SIMULATION)
            ) {
                closedAny = true
                val dtSec = ((now - inc.startedAtMs) / 1000L).coerceAtLeast(1L)
                inc.copy(
                    recoveredAtIso = nowIso,
                    recoveredAtMs = now,
                    downtimeSeconds = dtSec
                )
            } else inc
        }.toMutableList()

        if (!closedAny) {
            updated.add(
                0,
                WanFailoverIncident(
                    id = UUID.randomUUID().toString(),
                    routerName = routerName.ifBlank { "MikroTik" },
                    routerIp = routerIp,
                    type = WanSwitchoverType.WAN_RESTORED,
                    fromWanName = wanName,
                    toWanName = wanName,
                    startedAtIso = nowIso,
                    startedAtMs = now,
                    recoveredAtIso = nowIso,
                    recoveredAtMs = now,
                    downtimeSeconds = 0L,
                    triggerReason = reason
                )
            )
        }
        saveIncidents(context, updated)
    }

    fun clearAll(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_INCIDENTS).apply()
    }

    fun exportCsv(context: Context): String {
        val sb = StringBuilder()
        sb.appendLine("Horodatage_Debut,Routeur,IP,Type_Evenement,WAN_Source,WAN_Cible,Horodatage_Retablissement,Duree_Panne_Sec,Cause")
        getIncidents(context).forEach { i ->
            val q = { s: String -> "\"${s.replace("\"", "\"\"")}\"" }
            sb.appendLine(
                listOf(
                    q(i.startedAtIso),
                    q(i.routerName),
                    q(i.routerIp),
                    q(i.type.label),
                    q(i.fromWanName),
                    q(i.toWanName),
                    q(i.recoveredAtIso ?: "En cours"),
                    i.downtimeSeconds?.toString() ?: "",
                    q(i.triggerReason)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }
}

object WanProbeStore {
    private const val PREFS = "afro_multiwan_probes_prefs"
    private const val KEY_PROFILES = "probe_profiles_json"

    fun defaultProfiles(): List<WanProbeProfile> = listOf(
        WanProbeProfile(
            id = "wan1",
            wanName = "WAN1",
            interfaceName = "ether1",
            probeMode = WanProbeMode.ICMP_AND_DNS,
            icmpTargetHost = "1.1.1.1",
            dnsServerIp = "1.1.1.1",
            dnsQueryDomain = "cloudflare.com",
            intervalSec = 8,
            timeoutMs = 1000,
            degradedLatencyMs = 120,
            degradedLossPercent = 20,
            failureThresholdCount = 3
        ),
        WanProbeProfile(
            id = "wan2",
            wanName = "WAN2",
            interfaceName = "ether2",
            probeMode = WanProbeMode.ICMP_AND_DNS,
            icmpTargetHost = "8.8.8.8",
            dnsServerIp = "8.8.8.8",
            dnsQueryDomain = "google.com",
            intervalSec = 10,
            timeoutMs = 1200,
            degradedLatencyMs = 150,
            degradedLossPercent = 25,
            failureThresholdCount = 3
        ),
        WanProbeProfile(
            id = "wan3",
            wanName = "WAN3",
            interfaceName = "ether3",
            probeMode = WanProbeMode.ICMP_AND_DNS,
            icmpTargetHost = "9.9.9.9",
            dnsServerIp = "9.9.9.9",
            dnsQueryDomain = "quad9.net",
            intervalSec = 15,
            timeoutMs = 1500,
            degradedLatencyMs = 180,
            degradedLossPercent = 30,
            failureThresholdCount = 3
        )
    )

    fun getProfiles(context: Context): List<WanProbeProfile> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_PROFILES, null)
            ?: return defaultProfiles()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { idx ->
                val o = arr.getJSONObject(idx)
                WanProbeProfile(
                    id = o.optString("id", "wan${idx + 1}"),
                    wanName = o.optString("wanName", "WAN${idx + 1}"),
                    interfaceName = o.optString("interfaceName", "ether${idx + 1}"),
                    gatewayIp = o.optString("gatewayIp", ""),
                    enabled = o.optBoolean("enabled", true),
                    probeMode = runCatching {
                        WanProbeMode.valueOf(o.optString("probeMode", WanProbeMode.ICMP_AND_DNS.name))
                    }.getOrDefault(WanProbeMode.ICMP_AND_DNS),
                    icmpTargetHost = o.optString("icmpTargetHost", "1.1.1.1"),
                    dnsServerIp = o.optString("dnsServerIp", "1.1.1.1"),
                    dnsQueryDomain = o.optString("dnsQueryDomain", "cloudflare.com"),
                    intervalSec = o.optInt("intervalSec", 10).coerceIn(3, 120),
                    timeoutMs = o.optInt("timeoutMs", 1000).coerceIn(200, 5000),
                    degradedLatencyMs = o.optInt("degradedLatencyMs", 140).coerceIn(20, 2000),
                    degradedLossPercent = o.optInt("degradedLossPercent", 25).coerceIn(5, 100),
                    failureThresholdCount = o.optInt("failureThresholdCount", 3).coerceIn(1, 10),
                    recoveryThresholdCount = o.optInt("recoveryThresholdCount", 2).coerceIn(1, 10),
                    bindToWanInterface = o.optBoolean("bindToWanInterface", true)
                )
            }.ifEmpty { defaultProfiles() }
        }.getOrDefault(defaultProfiles())
    }

    fun saveProfiles(context: Context, profiles: List<WanProbeProfile>) {
        val arr = JSONArray()
        profiles.forEach { p ->
            arr.put(JSONObject().apply {
                put("id", p.id)
                put("wanName", p.wanName)
                put("interfaceName", p.interfaceName)
                put("gatewayIp", p.gatewayIp)
                put("enabled", p.enabled)
                put("probeMode", p.probeMode.name)
                put("icmpTargetHost", p.icmpTargetHost)
                put("dnsServerIp", p.dnsServerIp)
                put("dnsQueryDomain", p.dnsQueryDomain)
                put("intervalSec", p.intervalSec)
                put("timeoutMs", p.timeoutMs)
                put("degradedLatencyMs", p.degradedLatencyMs)
                put("degradedLossPercent", p.degradedLossPercent)
                put("failureThresholdCount", p.failureThresholdCount)
                put("recoveryThresholdCount", p.recoveryThresholdCount)
                put("bindToWanInterface", p.bindToWanInterface)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_PROFILES, arr.toString())
            .apply()
    }
}

object WanAlertStore {
    private const val PREFS = "afro_multiwan_alerts_prefs"
    private const val KEY_RULES = "wan_alert_rules_json"
    private const val KEY_EVENTS = "wan_alert_events_json"
    private const val KEY_COOLDOWNS = "wan_alert_cooldowns_json"
    const val MULTIWAN_ALERT_CHANNEL_ID = "afrowebserv_multiwan_alerts"

    fun defaultRules(): List<WanAlertRule> = listOf(
        WanAlertRule(
            id = "rule_failover_primary",
            name = "Bascule Failover WAN Principal",
            enabled = true,
            triggerType = WanAlertTriggerType.PRIMARY_WAN_DOWN_FAILOVER,
            targetWanName = "WAN1",
            thresholdValue = 1,
            cooldownSec = 45,
            sendAndroidNotification = true,
            highPrioritySoundVibrate = true,
            sendRouterOsLog = true
        ),
        WanAlertRule(
            id = "rule_latency_degrade",
            name = "Alerte Pré-Panne Latence > 140 ms",
            enabled = true,
            triggerType = WanAlertTriggerType.LINK_DEGRADATION_LATENCY,
            targetWanName = "ALL",
            thresholdValue = 140,
            cooldownSec = 90,
            sendAndroidNotification = true,
            highPrioritySoundVibrate = false,
            sendRouterOsLog = true
        ),
        WanAlertRule(
            id = "rule_loss_degrade",
            name = "Alerte Pertes Paquets >= 25%",
            enabled = true,
            triggerType = WanAlertTriggerType.LINK_DEGRADATION_LOSS,
            targetWanName = "ALL",
            thresholdValue = 25,
            cooldownSec = 90,
            sendAndroidNotification = true,
            highPrioritySoundVibrate = true,
            sendRouterOsLog = true
        ),
        WanAlertRule(
            id = "rule_primary_restored",
            name = "Notification Retour WAN Principal",
            enabled = true,
            triggerType = WanAlertTriggerType.PRIMARY_WAN_RESTORED,
            targetWanName = "WAN1",
            thresholdValue = 2,
            cooldownSec = 30,
            sendAndroidNotification = true,
            highPrioritySoundVibrate = false,
            sendRouterOsLog = true
        )
    )

    fun getRules(context: Context): List<WanAlertRule> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_RULES, null)
            ?: return defaultRules()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WanAlertRule(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    name = o.optString("name", "Règle Multi-WAN"),
                    enabled = o.optBoolean("enabled", true),
                    triggerType = runCatching {
                        WanAlertTriggerType.valueOf(o.optString("triggerType", WanAlertTriggerType.PRIMARY_WAN_DOWN_FAILOVER.name))
                    }.getOrDefault(WanAlertTriggerType.PRIMARY_WAN_DOWN_FAILOVER),
                    targetWanName = o.optString("targetWanName", "ALL"),
                    thresholdValue = o.optInt("thresholdValue", 1),
                    cooldownSec = o.optInt("cooldownSec", 60).coerceIn(5, 3600),
                    sendAndroidNotification = o.optBoolean("sendAndroidNotification", true),
                    highPrioritySoundVibrate = o.optBoolean("highPrioritySoundVibrate", true),
                    sendRouterOsLog = o.optBoolean("sendRouterOsLog", true),
                    sendWebhook = o.optBoolean("sendWebhook", false),
                    webhookUrl = o.optString("webhookUrl", "")
                )
            }.ifEmpty { defaultRules() }
        }.getOrDefault(defaultRules())
    }

    fun saveRules(context: Context, rules: List<WanAlertRule>) {
        val arr = JSONArray()
        rules.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("name", r.name)
                put("enabled", r.enabled)
                put("triggerType", r.triggerType.name)
                put("targetWanName", r.targetWanName)
                put("thresholdValue", r.thresholdValue)
                put("cooldownSec", r.cooldownSec)
                put("sendAndroidNotification", r.sendAndroidNotification)
                put("highPrioritySoundVibrate", r.highPrioritySoundVibrate)
                put("sendRouterOsLog", r.sendRouterOsLog)
                put("sendWebhook", r.sendWebhook)
                put("webhookUrl", r.webhookUrl)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_RULES, arr.toString())
            .apply()
    }

    fun getEvents(context: Context): List<WanAlertEvent> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getString(KEY_EVENTS, null)
            ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WanAlertEvent(
                    id = o.optString("id", UUID.randomUUID().toString()),
                    timestamp = o.optString("ts", ""),
                    ruleName = o.optString("rule", ""),
                    wanName = o.optString("wan", ""),
                    severity = o.optString("sev", "INFO"),
                    message = o.optString("msg", ""),
                    acknowledged = o.optBoolean("ack", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun pushEvent(context: Context, event: WanAlertEvent) {
        val list = getEvents(context).toMutableList()
        list.add(0, event)
        val trimmed = list.take(60)
        saveEvents(context, trimmed)
    }

    fun acknowledgeAll(context: Context) {
        val updated = getEvents(context).map { it.copy(acknowledged = true) }
        saveEvents(context, updated)
    }

    fun clearEvents(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_EVENTS).apply()
    }

    private fun saveEvents(context: Context, events: List<WanAlertEvent>) {
        val arr = JSONArray()
        events.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("ts", e.timestamp)
                put("rule", e.ruleName)
                put("wan", e.wanName)
                put("sev", e.severity)
                put("msg", e.message)
                put("ack", e.acknowledged)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_EVENTS, arr.toString())
            .apply()
    }

    fun canTrigger(context: Context, ruleId: String, wanName: String, cooldownSec: Int): Boolean {
        val key = "${ruleId}_${wanName}"
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val mapJson = runCatching { JSONObject(prefs.getString(KEY_COOLDOWNS, "{}") ?: "{}") }.getOrDefault(JSONObject())
        val lastMs = mapJson.optLong(key, 0L)
        val now = System.currentTimeMillis()
        if (now - lastMs < cooldownSec * 1000L) return false
        mapJson.put(key, now)
        prefs.edit().putString(KEY_COOLDOWNS, mapJson.toString()).apply()
        return true
    }

    fun ensureChannel(context: Context) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val nm = context.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
            if (nm.getNotificationChannel(MULTIWAN_ALERT_CHANNEL_ID) == null) {
                val ch = NotificationChannel(
                    MULTIWAN_ALERT_CHANNEL_ID,
                    "Alertes Failover Multi-WAN",
                    NotificationManager.IMPORTANCE_HIGH
                ).apply {
                    description = "Notifications automatiques lors d'une coupure WAN, dégradation ou bascule sur backup"
                    enableVibration(true)
                }
                nm.createNotificationChannel(ch)
            }
        }
    }

    fun showSystemNotification(
        context: Context,
        title: String,
        body: String,
        highPriority: Boolean
    ) {
        ensureChannel(context)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            return
        }
        val intent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_SINGLE_TOP or Intent.FLAG_ACTIVITY_CLEAR_TOP
        }
        val pi = PendingIntent.getActivity(
            context,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )

        val builder = NotificationCompat.Builder(context, MULTIWAN_ALERT_CHANNEL_ID)
            .setSmallIcon(R.mipmap.ic_launcher)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(pi)
            .setAutoCancel(true)
            .setPriority(if (highPriority) NotificationCompat.PRIORITY_HIGH else NotificationCompat.PRIORITY_DEFAULT)

        NotificationManagerCompat.from(context).notify((System.currentTimeMillis() and 0x7FFFFFFF).toInt(), builder.build())
    }
}

object MultiWanMonitorEngine {

    private fun nowTimeStr(): String = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date())

    suspend fun runProbeCheck(
        site: MikhmonSite?,
        profile: WanProbeProfile
    ): WanProbeHealthResult = withContext(Dispatchers.IO) {
        var icmpAvg: Double? = null
        var icmpLoss = 0
        var dnsAvg: Double? = null
        var dnsOk: Boolean? = null

        val runIcmp = profile.probeMode == WanProbeMode.ICMP_ONLY || profile.probeMode == WanProbeMode.ICMP_AND_DNS
        val runDns = profile.probeMode == WanProbeMode.DNS_ONLY || profile.probeMode == WanProbeMode.ICMP_AND_DNS

        if (runIcmp && profile.icmpTargetHost.isNotBlank()) {
            var routerTested = false
            if (site != null && site.ip.isNotBlank()) {
                val client = RouterOsApiClient(site.ip, site.port, timeoutMs = 4000)
                if (client.connectAndLogin(site.user, site.pass)) {
                    routerTested = true
                    val samples = runCatching {
                        val cmd = mutableListOf(
                            "/ping",
                            "=address=${profile.icmpTargetHost.trim()}",
                            "=count=4"
                        )
                        if (profile.bindToWanInterface && profile.interfaceName.isNotBlank()) {
                            cmd.add("=interface=${profile.interfaceName.trim()}")
                        }
                        val (ok, rows) = client.executeSentenceMaps(cmd)
                        if (ok && rows.isNotEmpty()) {
                            val rtts = rows.mapNotNull { row -> parseTimeMs(row["time"].orEmpty()) }
                            icmpLoss = (((4 - rtts.size).coerceAtLeast(0)) * 25).coerceIn(0, 100)
                            icmpAvg = if (rtts.isNotEmpty()) rtts.average() else null
                        } else {
                            val fallback = client.runRouterPing(profile.icmpTargetHost.trim(), count = 4)
                            val rtts = fallback.mapNotNull { it.timeMs }
                            icmpLoss = (((4 - rtts.size).coerceAtLeast(0)) * 25).coerceIn(0, 100)
                            icmpAvg = if (rtts.isNotEmpty()) rtts.average() else null
                        }
                    }
                    if (samples.isFailure) {
                        icmpLoss = 100
                        icmpAvg = null
                    }
                }
                client.close()
            }

            if (!routerTested) {
                // Local Android fallback ICMP ping
                val rtts = mutableListOf<Double>()
                repeat(3) {
                    val ms = measureLocalIcmp(profile.icmpTargetHost.trim())
                    if (ms != null) rtts.add(ms)
                }
                icmpLoss = (((3 - rtts.size).coerceAtLeast(0)) * 100 / 3).coerceIn(0, 100)
                icmpAvg = if (rtts.isNotEmpty()) rtts.average() else null
            }
        }

        if (runDns && profile.dnsServerIp.isNotBlank()) {
            val (ok, ms) = measureDnsUdpQuery(
                dnsServer = profile.dnsServerIp.trim(),
                domain = profile.dnsQueryDomain.ifBlank { "cloudflare.com" },
                timeoutMs = profile.timeoutMs
            )
            dnsOk = ok
            dnsAvg = ms
        }

        val degradedByLatency = (icmpAvg != null && icmpAvg > profile.degradedLatencyMs) ||
            (dnsAvg != null && dnsAvg > profile.degradedLatencyMs * 1.4)
        val degradedByLoss = icmpLoss in profile.degradedLossPercent..99
        val isDown = (runIcmp && icmpLoss == 100) || (runDns && dnsOk == false && (!runIcmp || icmpLoss >= 75))

        val state = when {
            isDown -> WanLinkHealthState.DOWN
            degradedByLatency || degradedByLoss -> WanLinkHealthState.DEGRADED
            else -> WanLinkHealthState.HEALTHY
        }

        val summary = buildString {
            if (runIcmp) {
                append("ICMP ")
                append(icmpAvg?.let { String.format(Locale.ROOT, "%.1f ms", it) } ?: "ÉCHEC")
                append(" (pertes $icmpLoss%)")
            }
            if (runDns) {
                if (isNotEmpty()) append(" · ")
                append("DNS ")
                append(if (dnsOk == true) "${String.format(Locale.ROOT, "%.1f", dnsAvg ?: 0.0)} ms" else "ÉCHEC")
            }
            if (state == WanLinkHealthState.DEGRADED) {
                append(" — Seuil pré-panne dépassé")
            }
        }

        WanProbeHealthResult(
            profileId = profile.id,
            wanName = profile.wanName,
            state = state,
            icmpAvgMs = icmpAvg,
            icmpLossPercent = icmpLoss,
            dnsAvgMs = dnsAvg,
            dnsResolvedOk = dnsOk,
            summary = summary,
            timestampLabel = nowTimeStr()
        )
    }

    fun generateProbeWatchdogScript(
        profiles: List<WanProbeProfile>,
        rules: List<WanAlertRule>
    ): String {
        val sb = StringBuilder()
        sb.appendLine("# ==========================================================")
        sb.appendLine("# AfroWebServ · Sondes ICMP/DNS Pré-Panne & Alertes Failover")
        sb.appendLine("# ==========================================================")
        sb.appendLine("/tool netwatch remove [find comment~\"AfroProbe\"]")
        sb.appendLine("/system scheduler remove [find comment~\"AfroProbeDns\"]")
        sb.appendLine()

        profiles.filter { it.enabled }.forEach { p ->
            if (p.probeMode != WanProbeMode.DNS_ONLY) {
                val interval = "${p.intervalSec}s"
                val timeout = "${p.timeoutMs}ms"
                sb.appendLine("/tool netwatch")
                sb.appendLine(
                    "add host=${p.icmpTargetHost} interval=$interval timeout=$timeout " +
                        "thr-rtt-avg=${p.degradedLatencyMs}ms thr-loss-percent=${p.degradedLossPercent} " +
                        "up-script=\":log info \\\"[AfroProbe] ${p.wanName} (${p.interfaceName}) SAIN / RESTABLI\\\"\" " +
                        "down-script=\":log error \\\"[AfroProbe] ALERTE ${p.wanName} (${p.interfaceName}) HORS LIGNE - Bascule Failover\\\"\" " +
                        "comment=\"AfroProbe ICMP ${p.wanName}\""
                )
            }
            if (p.probeMode != WanProbeMode.ICMP_ONLY) {
                sb.appendLine(
                    "/system scheduler add name=\"probe-dns-${p.wanName.lowercase(Locale.ROOT)}\" " +
                        "interval=${p.intervalSec}s on-event=\":do { :resolve domain-name=${p.dnsQueryDomain} server=${p.dnsServerIp} } on-error={ :log warning \\\"[AfroProbe] DNS ECHEC sur ${p.wanName} (${p.dnsServerIp})\\\" }\" " +
                        "comment=\"AfroProbeDns ${p.wanName}\""
                )
            }
        }

        if (rules.any { it.enabled }) {
            sb.appendLine()
            sb.appendLine("# Règles actives configurées : ${rules.count { it.enabled }} règle(s)")
            rules.filter { it.enabled }.forEach { r ->
                sb.appendLine("# - ${r.name} [${r.triggerType.label}] -> ${r.targetWanName} (seuil=${r.thresholdValue}${r.triggerType.unit})")
            }
        }
        return sb.toString()
    }

    suspend fun deployProbesViaApi(
        site: MikhmonSite,
        profiles: List<WanProbeProfile>
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (site.ip.isBlank()) return@withContext false to "IP MikroTik manquante"
        val client = RouterOsApiClient(site.ip, site.port, timeoutMs = 4500)
        if (!client.connectAndLogin(site.user, site.pass)) {
            client.close()
            return@withContext false to "Connexion API refusée sur ${site.ip}:${site.port}"
        }
        try {
            client.queryMaps("/tool/netwatch/print")
                .filter { (it["comment"] ?: "").contains("AfroProbe") }
                .forEach { it[".id"]?.let { id -> client.executeRawSentence(listOf("/tool/netwatch/remove", "=.id=$id")) } }

            client.queryMaps("/system/scheduler/print")
                .filter { (it["comment"] ?: "").contains("AfroProbeDns") }
                .forEach { it[".id"]?.let { id -> client.executeRawSentence(listOf("/system/scheduler/remove", "=.id=$id")) } }

            var added = 0
            profiles.filter { it.enabled }.forEach { p ->
                if (p.probeMode != WanProbeMode.DNS_ONLY) {
                    val (ok, _) = client.executeRawSentence(
                        listOf(
                            "/tool/netwatch/add",
                            "=host=${p.icmpTargetHost}",
                            "=interval=${p.intervalSec}s",
                            "=timeout=${p.timeoutMs}ms",
                            "=up-script=:log info \"[AfroProbe] ${p.wanName} EN LIGNE\"",
                            "=down-script=:log error \"[AfroProbe] ALERTE ${p.wanName} COUPÉ\"",
                            "=comment=AfroProbe ICMP ${p.wanName}"
                        )
                    )
                    if (ok) added++
                }
                if (p.probeMode != WanProbeMode.ICMP_ONLY) {
                    val (ok, _) = client.executeRawSentence(
                        listOf(
                            "/system/scheduler/add",
                            "=name=probe-dns-${p.wanName.lowercase(Locale.ROOT)}",
                            "=interval=${p.intervalSec}s",
                            "=on-event=:do { :resolve domain-name=${p.dnsQueryDomain} server=${p.dnsServerIp} } on-error={ :log warning \"[AfroProbe] DNS ECHEC ${p.wanName}\" }",
                            "=comment=AfroProbeDns ${p.wanName}"
                        )
                    )
                    if (ok) added++
                }
            }
            true to "$added sonde(s) ICMP/DNS déployée(s) sur ${site.name}"
        } catch (e: Exception) {
            false to (e.message ?: "Erreur déploiement sondes")
        } finally {
            client.close()
        }
    }

    suspend fun evaluateAndDispatchAlerts(
        context: Context,
        site: MikhmonSite?,
        previousMetrics: List<WanRuntimeMetric>,
        currentMetrics: List<WanRuntimeMetric>,
        probeResults: List<WanProbeHealthResult>
    ): List<WanAlertEvent> = withContext(Dispatchers.IO) {
        val rules = WanAlertStore.getRules(context).filter { it.enabled }
        if (rules.isEmpty()) return@withContext emptyList()
        val triggeredNow = mutableListOf<WanAlertEvent>()

        for (metric in currentMetrics) {
            val prev = previousMetrics.firstOrNull { it.wanName == metric.wanName }
            val probe = probeResults.firstOrNull { it.wanName.equals(metric.wanName, ignoreCase = true) }

            val isWanDown = !metric.linkUp || metric.checkHostReachable == false || probe?.state == WanLinkHealthState.DOWN
            val wasWanUp = prev == null || (prev.linkUp && prev.checkHostReachable != false)

            val activeBackup = currentMetrics.firstOrNull {
                it.wanName != metric.wanName && it.linkUp && it.activeDefaultRoute
            }?.wanName ?: "Backup"

            if (isWanDown) {
                WanFailoverLogStore.recordFailoverStart(
                    context = context,
                    routerName = site?.name ?: "MikroTik",
                    routerIp = site?.ip ?: "",
                    fromWanName = "${metric.wanName} (${metric.interfaceName})",
                    toWanName = activeBackup,
                    type = WanSwitchoverType.FAILOVER_DOWN,
                    triggerReason = probe?.summary ?: "Lien ${metric.interfaceName} injoignable (${metric.discoveredGateway.ifBlank { "sans passerelle" }})"
                )
            } else if (!wasWanUp || probe?.state == WanLinkHealthState.HEALTHY) {
                val hasOpenIncident = WanFailoverLogStore.getIncidents(context).any {
                    it.fromWanName.startsWith(metric.wanName, ignoreCase = true) && it.recoveredAtMs == null
                }
                if (!wasWanUp || hasOpenIncident) {
                    WanFailoverLogStore.recordRecovery(
                        context = context,
                        routerName = site?.name ?: "MikroTik",
                        routerIp = site?.ip ?: "",
                        wanName = metric.wanName,
                        reason = probe?.summary ?: "${metric.wanName} rétabli en ligne"
                    )
                }
            }

            for (rule in rules) {
                val matchesTarget = rule.targetWanName.equals("ALL", ignoreCase = true) ||
                    rule.targetWanName.equals(metric.wanName, ignoreCase = true)
                if (!matchesTarget) continue

                val fireReason: Triple<String, String, String>? = when (rule.triggerType) {
                    WanAlertTriggerType.PRIMARY_WAN_DOWN_FAILOVER -> {
                        if (isWanDown) {
                            val activeBackup = currentMetrics.firstOrNull {
                                it.wanName != metric.wanName && it.linkUp && it.activeDefaultRoute
                            }?.wanName ?: "lien de secours"
                            Triple(
                                "CRITICAL",
                                "Coupure ${metric.wanName} (${metric.interfaceName}) : failover vers $activeBackup",
                                "Le lien ${metric.wanName} ne répond plus (${metric.discoveredGateway.ifBlank { metric.interfaceName }}). Le trafic bascule automatiquement sur $activeBackup."
                            )
                        } else null
                    }
                    WanAlertTriggerType.LINK_DEGRADATION_LATENCY -> {
                        val rtt = probe?.icmpAvgMs ?: metric.checkHostRttMs
                        if (rtt != null && rtt >= rule.thresholdValue) {
                            Triple(
                                "WARNING",
                                "Latence élevée sur ${metric.wanName} : ${String.format(Locale.ROOT, "%.0f", rtt)} ms",
                                "Dégradation détectée avant coupure : RTT ${String.format(Locale.ROOT, "%.1f", rtt)} ms >= seuil ${rule.thresholdValue} ms."
                            )
                        } else null
                    }
                    WanAlertTriggerType.LINK_DEGRADATION_LOSS -> {
                        val loss = probe?.icmpLossPercent ?: if (metric.checkHostReachable == false) 100 else 0
                        if (loss >= rule.thresholdValue) {
                            Triple(
                                "CRITICAL",
                                "Pertes de paquets sur ${metric.wanName} : $loss%",
                                "La sonde ${metric.wanName} rapporte $loss% de pertes (seuil ${rule.thresholdValue}%)."
                            )
                        } else null
                    }
                    WanAlertTriggerType.PRIMARY_WAN_RESTORED -> {
                        if (!isWanDown && !wasWanUp) {
                            Triple(
                                "INFO",
                                "${metric.wanName} rétabli en ligne",
                                "Le lien ${metric.wanName} (${metric.interfaceName}) est de nouveau opérationnel."
                            )
                        } else null
                    }
                    WanAlertTriggerType.ALL_WANS_DEGRADED -> {
                        val degradedCount = currentMetrics.count { !it.linkUp || it.checkHostReachable == false }
                        if (degradedCount >= rule.thresholdValue) {
                            Triple(
                                "CRITICAL",
                                "Alerte Multi-WAN : $degradedCount liens en panne/dégradés",
                                "Plusieurs accès FAI sont simultanément impactés sur ${site?.name ?: "le routeur"}."
                            )
                        } else null
                    }
                }

                if (fireReason != null && WanAlertStore.canTrigger(context, rule.id, metric.wanName, rule.cooldownSec)) {
                    val (severity, title, message) = fireReason
                    val event = WanAlertEvent(
                        id = UUID.randomUUID().toString(),
                        timestamp = nowTimeStr(),
                        ruleName = rule.name,
                        wanName = metric.wanName,
                        severity = severity,
                        message = message
                    )
                    WanAlertStore.pushEvent(context, event)
                    triggeredNow.add(event)

                    if (rule.sendAndroidNotification) {
                        WanAlertStore.showSystemNotification(
                            context = context,
                            title = title,
                            body = message,
                            highPriority = rule.highPrioritySoundVibrate
                        )
                    }

                    if (rule.sendRouterOsLog && site != null && site.ip.isNotBlank()) {
                        runCatching {
                            val client = RouterOsApiClient(site.ip, site.port, timeoutMs = 2500)
                            if (client.connectAndLogin(site.user, site.pass)) {
                                val topic = if (severity == "INFO") "info" else "warning"
                                client.executeRawSentence(listOf("/log/$topic", "=message=[AfroMultiWan Alert] $message"))
                            }
                            client.close()
                        }
                    }

                    if (rule.sendWebhook && rule.webhookUrl.isNotBlank()) {
                        sendWebhookAsync(rule.webhookUrl.trim(), title, message, severity)
                    }
                }
            }
        }
        triggeredNow
    }

    private fun sendWebhookAsync(urlStr: String, title: String, message: String, severity: String) {
        runCatching {
            val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                connectTimeout = 3000
                readTimeout = 3000
                doOutput = true
                setRequestProperty("Content-Type", "application/json; charset=UTF-8")
            }
            val payload = JSONObject().apply {
                put("title", title)
                put("text", "[$severity] $title — $message")
                put("content", "**[$severity] $title**\n$message")
                put("severity", severity)
            }.toString()
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            conn.responseCode
            conn.disconnect()
        }
    }

    private fun measureLocalIcmp(host: String): Double? {
        if (!com.aesoltec.afrowebserv.data.network.NetsUtil.isSafeHostOrIp(host)) return null
        return try {
            val t0 = System.nanoTime()
            val p = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", host).start()
            val ok = p.waitFor() == 0
            val dt = (System.nanoTime() - t0) / 1_000_000.0
            if (ok) dt else null
        } catch (_: Exception) {
            null
        }
    }

    private fun measureDnsUdpQuery(dnsServer: String, domain: String, timeoutMs: Int): Pair<Boolean, Double?> {
        return try {
            val out = ByteArrayOutputStream()
            // DNS Header: ID=0xA5A5, Flags=0x0100 (standard recursion desired), QDCOUNT=1
            out.write(byteArrayOf(0xA5.toByte(), 0xA5.toByte(), 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
            domain.split(".").filter { it.isNotEmpty() }.forEach { label ->
                val bytes = label.toByteArray(Charsets.US_ASCII)
                out.write(bytes.size)
                out.write(bytes)
            }
            out.write(byteArrayOf(0x00, 0x00, 0x01, 0x00, 0x01)) // QTYPE=A, QCLASS=IN
            val reqBytes = out.toByteArray()
            val respBuf = ByteArray(512)
            val t0 = System.nanoTime()
            DatagramSocket().use { sock ->
                sock.soTimeout = timeoutMs.coerceIn(300, 5000)
                sock.send(DatagramPacket(reqBytes, reqBytes.size, InetAddress.getByName(dnsServer), 53))
                val resp = DatagramPacket(respBuf, respBuf.size)
                sock.receive(resp)
                val ms = (System.nanoTime() - t0) / 1_000_000.0
                val answerCount = ((respBuf[6].toInt() and 0xFF) shl 8) or (respBuf[7].toInt() and 0xFF)
                (resp.length >= 12 && answerCount >= 0) to ms
            }
        } catch (_: Exception) {
            false to null
        }
    }

    private fun parseTimeMs(raw: String): Double? {
        if (raw.isBlank()) return null
        val t = raw.trim().lowercase(Locale.ROOT)
        return when {
            t.endsWith("us") -> t.removeSuffix("us").toDoubleOrNull()?.div(1000.0)
            t.endsWith("ms") -> t.removeSuffix("ms").toDoubleOrNull()
            t.endsWith("s") -> t.removeSuffix("s").toDoubleOrNull()?.times(1000.0)
            else -> t.toDoubleOrNull()
        }
    }
}
