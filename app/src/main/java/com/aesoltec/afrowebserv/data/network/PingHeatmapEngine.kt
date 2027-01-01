package com.aesoltec.afrowebserv.data.network

import android.content.Context
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.ConnectedClientNode
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class HeatmapNodeRole(val label: String) {
    ROUTER("Routeur"),
    GATEWAY("Passerelle"),
    WAN("WAN / DNS"),
    CLIENT("Client"),
    CUSTOM("Perso")
}

enum class HeatmapCellTier {
    EXCELLENT,  // < 15 ms
    GOOD,       // 15..50 ms
    MODERATE,   // 50..120 ms
    HIGH,       // 120..250 ms
    CRITICAL,   // > 250 ms
    LOSS,       // Packet lost / timeout
    EMPTY       // No sample yet
}

data class PingHeatmapSample(
    val timestampMs: Long,
    val latencyMs: Double?,
    val reachable: Boolean,
    val source: String = "ICMP" // "ICMP" | "TCP" | "TIMEOUT"
) {
    val tier: HeatmapCellTier
        get() = when {
            !reachable || latencyMs == null -> HeatmapCellTier.LOSS
            latencyMs < 15.0 -> HeatmapCellTier.EXCELLENT
            latencyMs < 50.0 -> HeatmapCellTier.GOOD
            latencyMs < 120.0 -> HeatmapCellTier.MODERATE
            latencyMs < 250.0 -> HeatmapCellTier.HIGH
            else -> HeatmapCellTier.CRITICAL
        }

    fun formattedTime(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestampMs))

    fun formattedLatency(): String {
        val ms = latencyMs ?: return "Perte"
        return when {
            ms < 1.0 -> String.format(Locale.ROOT, "%.2f ms", ms)
            ms < 10.0 -> String.format(Locale.ROOT, "%.1f ms", ms)
            else -> String.format(Locale.ROOT, "%.0f ms", ms)
        }
    }
}

data class CustomHeatmapTarget(
    val id: String,
    val label: String,
    val host: String
)

data class HeatmapNodeState(
    val id: String,
    val label: String,
    val host: String,
    val role: HeatmapNodeRole,
    val probePort: Int? = null,
    val isCustom: Boolean = false,
    val subtitle: String = "",
    val samples: List<PingHeatmapSample> = emptyList()
) {
    val totalSamples: Int get() = samples.size
    val lostSamples: Int get() = samples.count { !it.reachable }
    val lossPct: Double
        get() = if (samples.isEmpty()) 0.0 else (lostSamples.toDouble() / samples.size) * 100.0
    val reachableSamples: List<Double>
        get() = samples.mapNotNull { if (it.reachable) it.latencyMs else null }
    val lastSample: PingHeatmapSample? get() = samples.lastOrNull()
    val lastLatencyMs: Double? get() = lastSample?.takeIf { it.reachable }?.latencyMs
    val avgLatencyMs: Double?
        get() = reachableSamples.takeIf { it.isNotEmpty() }?.average()
    val minLatencyMs: Double?
        get() = reachableSamples.minOrNull()
    val maxLatencyMs: Double?
        get() = reachableSamples.maxOrNull()
    val jitterMs: Double?
        get() {
            val vals = reachableSamples
            if (vals.size < 2) return null
            var sum = 0.0
            for (i in 1 until vals.size) {
                sum += abs(vals[i] - vals[i - 1])
            }
            return sum / (vals.size - 1)
        }

    fun formattedLoss(): String =
        if (samples.isEmpty()) "—"
        else String.format(Locale.ROOT, "%.0f%%", lossPct)
}

object PingHeatmapStore {
    private const val PREFS = "afro_ping_heatmap_prefs"
    private const val KEY_CUSTOM = "custom_targets_json"

    fun loadCustomTargets(context: Context): List<CustomHeatmapTarget> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_CUSTOM, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.getJSONObject(i)
                val host = o.optString("host").trim()
                if (host.isEmpty()) null
                else CustomHeatmapTarget(
                    id = o.optString("id", "custom_$host"),
                    label = o.optString("label", host).ifBlank { host },
                    host = host
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveCustomTargets(context: Context, targets: List<CustomHeatmapTarget>) {
        val arr = JSONArray()
        targets.forEach { t ->
            arr.put(
                JSONObject().apply {
                    put("id", t.id)
                    put("label", t.label)
                    put("host", t.host)
                }
            )
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_CUSTOM, arr.toString())
            .apply()
    }
}

object PingHeatmapEngine {
    const val MAX_HISTORY_SAMPLES = 14
    private const val PROBE_TIMEOUT_MS = 900
    private val timeRegex = Regex("""time[=<]\s*([0-9]+(?:[.,][0-9]+)?)\s*ms""", RegexOption.IGNORE_CASE)

    /**
     * Builds a deduplicated ordered list of real network nodes to monitor:
     * 1. Saved MikroTik routers
     * 2. Local LAN/Wi-Fi gateway inferred from device IP
     * 3. Connected Hotspot/DHCP client nodes from active router telemetry
     * 4. User-added custom nodes
     * 5. Public WAN DNS anchors (1.1.1.1 & 8.8.8.8)
     */
    fun buildTargetNodes(
        sites: List<MikhmonSite>,
        deviceIpInfo: DeviceIpInfo?,
        connectedClients: List<ConnectedClientNode>,
        customTargets: List<CustomHeatmapTarget>,
        existing: List<HeatmapNodeState>
    ): List<HeatmapNodeState> {
        val existingById = existing.associateBy { it.id }
        val result = linkedMapOf<String, HeatmapNodeState>()
        val seenHosts = mutableSetOf<String>()

        fun addNode(
            id: String,
            label: String,
            host: String,
            role: HeatmapNodeRole,
            probePort: Int? = null,
            isCustom: Boolean = false,
            subtitle: String = ""
        ) {
            val cleanHost = host.trim()
            if (cleanHost.isEmpty() || !seenHosts.add(cleanHost.lowercase(Locale.ROOT))) return
            val prev = existingById[id]
            result[id] = HeatmapNodeState(
                id = id,
                label = label.ifBlank { cleanHost },
                host = cleanHost,
                role = role,
                probePort = probePort,
                isCustom = isCustom,
                subtitle = subtitle,
                samples = prev?.samples ?: emptyList()
            )
        }

        // 1. Configured MikroTik routers (only active profiles with an IP/host set)
        sites.filter { it.ip.isNotBlank() }.take(6).forEach { site ->
            addNode(
                id = "router_${site.ip}",
                label = site.name.ifBlank { site.ip },
                host = site.ip,
                role = HeatmapNodeRole.ROUTER,
                probePort = site.port.takeIf { it > 0 } ?: 8728,
                subtitle = "API :${site.port}"
            )
        }

        // 2. Active OS default gateway (detected from /proc/net/route or active LAN subnet)
        if (deviceIpInfo != null &&
            deviceIpInfo.connectionType in listOf("Wi-Fi", "Ethernet", "LAN")
        ) {
            val gw = deviceIpInfo.gatewayIp?.takeIf { it.isNotBlank() } ?: run {
                val parts = deviceIpInfo.ip.split(".")
                if (parts.size == 4 && parts[3] != "1") "${parts[0]}.${parts[1]}.${parts[2]}.1" else ""
            }
            if (gw.isNotBlank() && gw != deviceIpInfo.ip) {
                addNode(
                    id = "gw_$gw",
                    label = "Passerelle",
                    host = gw,
                    role = HeatmapNodeRole.GATEWAY,
                    probePort = 80,
                    subtitle = deviceIpInfo.interfaceName
                )
            }
        }

        // 3. Connected Hotspot/DHCP client nodes from active router telemetry
        connectedClients.take(6).forEach { client ->
            addNode(
                id = "client_${client.ip}",
                label = client.label.ifBlank { client.ip },
                host = client.ip,
                role = HeatmapNodeRole.CLIENT,
                probePort = null,
                subtitle = client.source
            )
        }

        // 4. User custom targets
        customTargets.forEach { target ->
            addNode(
                id = target.id,
                label = target.label,
                host = target.host,
                role = HeatmapNodeRole.CUSTOM,
                probePort = null,
                isCustom = true,
                subtitle = "Perso"
            )
        }

        // 5. Public WAN DNS anchors for real Internet reachability tracking
        addNode(
            id = "wan_cloudflare",
            label = "Cloudflare",
            host = "1.1.1.1",
            role = HeatmapNodeRole.WAN,
            probePort = 53,
            subtitle = "DNS WAN"
        )
        addNode(
            id = "wan_google",
            label = "Google DNS",
            host = "8.8.8.8",
            role = HeatmapNodeRole.WAN,
            probePort = 53,
            subtitle = "DNS WAN"
        )

        return result.values.toList()
    }

    /**
     * Probes every node concurrently using real ICMP ping (with fast TCP fallback when ICMP is filtered).
     */
    suspend fun probeAllNodes(
        nodes: List<HeatmapNodeState>,
        maxConcurrency: Int = 8
    ): List<HeatmapNodeState> = withContext(Dispatchers.IO) {
        if (nodes.isEmpty()) return@withContext emptyList()
        val semaphore = Semaphore(maxConcurrency.coerceIn(1, 16))
        val cycleTs = System.currentTimeMillis()
        coroutineScope {
            nodes.map { node ->
                async {
                    semaphore.withPermit {
                        val sample = probeSingleNode(node.host, node.probePort, cycleTs)
                        val updatedSamples = (node.samples + sample).takeLast(MAX_HISTORY_SAMPLES)
                        node.copy(samples = updatedSamples)
                    }
                }
            }.awaitAll()
        }
    }

    /**
     * Probes a single validated host once using real ICMP ping (with fast TCP fallback).
     * Used by the RF oscilloscope (`INNOV-11`) to correlate signal strength with latency/loss.
     */
    suspend fun probeHostOnce(
        host: String,
        preferredPort: Int? = null
    ): PingHeatmapSample = withContext(Dispatchers.IO) {
        val clean = host.trim()
        if (clean.isBlank() || !com.aesoltec.afrowebserv.data.network.NetsUtil.isSafeHostOrIp(clean)) {
            return@withContext PingHeatmapSample(
                timestampMs = System.currentTimeMillis(),
                latencyMs = null,
                reachable = false,
                source = "INVALID"
            )
        }
        probeSingleNode(clean, preferredPort, System.currentTimeMillis())
    }

    private fun probeSingleNode(
        host: String,
        preferredPort: Int?,
        timestampMs: Long
    ): PingHeatmapSample {
        // 1. Real ICMP ping via /system/bin/ping
        val icmpMs = runIcmpPing(host)
        if (icmpMs != null) {
            return PingHeatmapSample(
                timestampMs = timestampMs,
                latencyMs = icmpMs,
                reachable = true,
                source = "ICMP"
            )
        }

        // 2. Fallback TCP connect probe (useful when ICMP is blocked by firewall/Android policy)
        val fallbackPorts = buildList {
            if (preferredPort != null) add(preferredPort)
            addAll(listOf(8291, 8728, 80, 443, 53, 22))
        }.distinct().take(3)

        for (port in fallbackPorts) {
            val tcpMs = runTcpProbe(host, port, timeoutMs = 450)
            if (tcpMs != null) {
                return PingHeatmapSample(
                    timestampMs = timestampMs,
                    latencyMs = tcpMs,
                    reachable = true,
                    source = "TCP:$port"
                )
            }
        }

        return PingHeatmapSample(
            timestampMs = timestampMs,
            latencyMs = null,
            reachable = false,
            source = "TIMEOUT"
        )
    }

    private fun runIcmpPing(host: String): Double? {
        if (!NetsUtil.isSafeHostOrIp(host)) return null
        return try {
            val startNs = System.nanoTime()
            val proc = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", host)
                .redirectErrorStream(true)
                .start()
            val output = BufferedReader(InputStreamReader(proc.inputStream)).use { it.readText() }
            val exitCode = proc.waitFor()
            if (exitCode == 0) {
                val match = timeRegex.find(output)
                val parsed = match?.groupValues?.getOrNull(1)?.replace(",", ".")?.toDoubleOrNull()
                parsed ?: ((System.nanoTime() - startNs) / 1_000_000.0)
            } else {
                null
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun runTcpProbe(host: String, port: Int, timeoutMs: Int = PROBE_TIMEOUT_MS): Double? {
        return try {
            Socket().use { socket ->
                val startNs = System.nanoTime()
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                (System.nanoTime() - startNs) / 1_000_000.0
            }
        } catch (_: Exception) {
            null
        }
    }

    fun exportSummaryCsv(
        nodes: List<HeatmapNodeState>,
        deviceIpInfo: DeviceIpInfo? = null
    ): String {
        val sb = StringBuilder()
        fun esc(s: String) = com.aesoltec.afrowebserv.data.util.CsvUtils.quote(s)
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        sb.append("# Rapport Heatmap Latence Ping AfroWebServ,$now\n")
        if (deviceIpInfo != null) {
            sb.append("# Appareil,${esc(deviceIpInfo.ip)},Interface,${esc("${deviceIpInfo.connectionType} (${deviceIpInfo.interfaceName})")},Passerelle,${esc(deviceIpInfo.gatewayIp ?: "")}\n")
        }
        val totalSamples = nodes.sumOf { it.totalSamples }
        val totalLost = nodes.sumOf { it.lostSamples }
        val globalLoss = if (totalSamples == 0) 0.0 else (totalLost.toDouble() / totalSamples) * 100.0
        val globalAvg = nodes.flatMap { it.reachableSamples }.takeIf { it.isNotEmpty() }?.average()
        sb.append("# Noeuds,${nodes.size},Moyenne_Globale_ms,${globalAvg?.let { String.format(Locale.ROOT, "%.2f", it) } ?: ""},Pertes_Globales_pct,${String.format(Locale.ROOT, "%.1f", globalLoss)}\n")
        sb.append("Noeud,Hote,Role,Dernier_Statut,Dernier_RTT_ms,Moyenne_ms,Min_ms,Max_ms,Jitter_ms,Pertes_pct,Paquets_Perdus,Total_Echantillons,Source,Heure_Derniere_Sonde,Historique_ms\n")
        nodes.forEach { n ->
            val last = n.lastSample
            val status = when {
                last == null -> "N/A"
                last.reachable -> "EN_LIGNE"
                else -> "PERTE"
            }
            val fmt: (Double?) -> String = { v -> v?.let { String.format(Locale.ROOT, "%.2f", it) } ?: "" }
            val historyStr = n.samples.joinToString(" | ") { s ->
                if (s.reachable && s.latencyMs != null) String.format(Locale.ROOT, "%.1f", s.latencyMs) else "LOSS"
            }
            sb.append(
                listOf(
                    esc(n.label),
                    esc(n.host),
                    esc(n.role.label),
                    esc(status),
                    fmt(n.lastLatencyMs),
                    fmt(n.avgLatencyMs),
                    fmt(n.minLatencyMs),
                    fmt(n.maxLatencyMs),
                    fmt(n.jitterMs),
                    if (n.totalSamples > 0) String.format(Locale.ROOT, "%.1f", n.lossPct) else "",
                    n.lostSamples.toString(),
                    n.totalSamples.toString(),
                    esc(last?.source ?: ""),
                    esc(last?.formattedTime() ?: ""),
                    esc(historyStr)
                ).joinToString(",")
            ).append('\n')
        }
        return sb.toString()
    }
}
