package com.aesoltec.afrowebserv.data.network

import android.content.Context
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import com.aesoltec.afrowebserv.data.util.CsvUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class TraceHop(
    val hop: Int,
    val ip: String,
    val hostname: String = "",
    val rttMs: Double? = null,
    val status: String = "OK", // "OK" | "TIMEOUT" | "REACHED"
    val lossPct: Int = 0
)

data class PortProbeResult(
    val port: Int,
    val service: String,
    val open: Boolean,
    val latencyMs: Long = 0L
)

data class WolDevice(
    val id: String,
    val name: String,
    val mac: String,
    val ip: String = "",
    val broadcastIp: String = "255.255.255.255",
    val port: Int = 9,
    val routerInterface: String = "",
    val lastWakeAt: String = ""
)

object WolDeviceStore {
    private const val PREFS = "afro_wol_devices_prefs"
    private const val KEY_LIST = "wol_saved_json"

    fun loadDevices(context: Context): List<WolDevice> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                WolDevice(
                    id = o.optString("id", "wol_$i"),
                    name = o.optString("name", "Équipement"),
                    mac = o.optString("mac"),
                    ip = o.optString("ip"),
                    broadcastIp = o.optString("bcast", "255.255.255.255"),
                    port = o.optInt("port", 9),
                    routerInterface = o.optString("iface"),
                    lastWakeAt = o.optString("last")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveDevices(context: Context, devices: List<WolDevice>) {
        val arr = JSONArray()
        devices.forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("name", d.name)
                put("mac", d.mac)
                put("ip", d.ip)
                put("bcast", d.broadcastIp)
                put("port", d.port)
                put("iface", d.routerInterface)
                put("last", d.lastWakeAt)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, arr.toString())
            .apply()
    }
}

object NetworkDiagEngine {

    val defaultDiagnosticPorts = listOf(
        21 to "FTP",
        22 to "SSH",
        23 to "Telnet",
        53 to "DNS",
        80 to "HTTP / WebFig",
        443 to "HTTPS",
        8291 to "WinBox",
        8728 to "API RouterOS",
        8729 to "API-SSL"
    )

    fun normalizeMac(raw: String): String {
        val hex = raw.uppercase(Locale.ROOT).filter { it in '0'..'9' || it in 'A'..'F' }
        if (hex.length != 12) return raw.trim().uppercase(Locale.ROOT)
        return hex.chunked(2).joinToString(":")
    }

    fun isValidMac(raw: String): Boolean {
        val hex = raw.uppercase(Locale.ROOT).filter { it in '0'..'9' || it in 'A'..'F' }
        return hex.length == 12
    }

    fun computeSubnetBroadcast(ip: String): String {
        val parts = ip.trim().split(".")
        if (parts.size == 4 && parts.all { it.toIntOrNull() in 0..255 }) {
            return "${parts[0]}.${parts[1]}.${parts[2]}.255"
        }
        return "255.255.255.255"
    }

    /**
     * Builds an IEEE 802.3 Magic Packet: 6 bytes of 0xFF followed by 16 repetitions of the 6-byte MAC.
     */
    fun buildMagicPacket(mac: String): ByteArray {
        val hex = mac.uppercase(Locale.ROOT).filter { it in '0'..'9' || it in 'A'..'F' }
        require(hex.length == 12) { "Adresse MAC invalide ($mac)" }
        val macBytes = ByteArray(6) { i -> hex.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
        val packet = ByteArray(6 + 16 * 6)
        for (i in 0 until 6) packet[i] = 0xFF.toByte()
        for (i in 0 until 16) {
            System.arraycopy(macBytes, 0, packet, 6 + i * 6, 6)
        }
        return packet
    }

    /**
     * Sends redundant Wake-on-LAN Magic Packets over UDP broadcast (directed subnet + global).
     */
    suspend fun sendMagicPacket(
        mac: String,
        broadcastIp: String = "255.255.255.255",
        port: Int = 9,
        burstCount: Int = 3
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            val cleanMac = normalizeMac(mac)
            if (!isValidMac(cleanMac)) {
                return@withContext false to "Adresse MAC invalide. Format attendu : AA:BB:CC:DD:EE:FF"
            }
            val payload = buildMagicPacket(cleanMac)
            val targets = linkedSetOf(broadcastIp.trim().ifBlank { "255.255.255.255" }, "255.255.255.255")

            DatagramSocket().use { socket ->
                socket.broadcast = true
                repeat(burstCount.coerceIn(1, 5)) {
                    for (t in targets) {
                        val addr = InetAddress.getByName(t)
                        socket.send(DatagramPacket(payload, payload.size, addr, port))
                    }
                }
            }
            true to "Magic Packet envoyé ($burstCount×) à $cleanMac via ${targets.joinToString(", ")}:$port"
        } catch (e: Exception) {
            false to "Échec envoi WoL : ${e.message}"
        }
    }

    /**
     * Sends a Wake-on-LAN Magic Packet directly from the MikroTik router itself via API `/tool/wol`.
     * Useful when the phone is on a different VLAN or connected over VPN.
     */
    suspend fun sendWolViaMikroTik(
        host: String,
        port: Int,
        user: String,
        pass: String,
        mac: String,
        interfaceName: String,
        useTls: Boolean = (port == 8729)
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        if (host.isBlank()) {
            return@withContext false to "Aucun routeur MikroTik configuré (IP vide)."
        }
        val cleanMac = normalizeMac(mac)
        if (!isValidMac(cleanMac)) {
            return@withContext false to "Adresse MAC invalide ($mac)"
        }
        val client = RouterOsApiClient(host.trim(), port, timeoutMs = 4000, useTls = useTls)
        if (!client.connectAndLogin(user.trim(), pass)) {
            client.close()
            return@withContext false to "API MikroTik injoignable ($host:$port)"
        }
        try {
            val args = mutableListOf("/tool/wol", "=mac=$cleanMac")
            if (interfaceName.isNotBlank()) args.add("=interface=${interfaceName.trim()}")
            val (ok, msg) = client.executeRawSentence(args)
            if (ok) {
                true to "WoL relayé par MikroTik ($host) vers $cleanMac" + if (interfaceName.isNotBlank()) " sur $interfaceName" else ""
            } else {
                false to "Refus RouterOS /tool/wol : $msg"
            }
        } finally {
            client.close()
        }
    }

    suspend fun discoverLocalArpDevices(context: Context): List<WolDevice> = withContext(Dispatchers.IO) {
        val ouiMap = hashMapOf<String, String>()
        runCatching {
            context.assets.open("oui.txt").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val tab = line.indexOf('\t')
                    if (tab > 0) {
                        ouiMap[line.substring(0, tab).uppercase(Locale.ROOT)] = line.substring(tab + 1).trim()
                    }
                }
            }
        }
        fun lookupVendor(mac: String): String {
            val hex = mac.uppercase(Locale.ROOT).filter { it in '0'..'9' || it in 'A'..'F' }
            return if (hex.length >= 6) ouiMap[hex.substring(0, 6)].orEmpty() else ""
        }

        val devices = linkedMapOf<String, WolDevice>()
        val macRegex = Regex("""([0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}""")
        runCatching {
            val proc = ProcessBuilder("/system/bin/ip", "neigh", "show").redirectErrorStream(true).start()
            val lines = try {
                BufferedReader(InputStreamReader(proc.inputStream)).use { it.readLines() }.also {
                    proc.waitFor()
                }
            } finally {
                runCatching { proc.destroy() }
            }
            lines.forEach { line ->
                val parts = line.trim().split(Regex("\\s+"))
                val ip = parts.firstOrNull().orEmpty()
                val rawMac = macRegex.find(line)?.value.orEmpty()
                val mac = normalizeMac(rawMac)
                if (ip.count { it == '.' } == 3 && !ip.startsWith("127.") && isValidMac(mac)) {
                    val vendor = lookupVendor(mac)
                    val label = if (vendor.isNotBlank()) "$vendor ($ip)" else "Hôte LAN ($ip)"
                    devices[mac] = WolDevice(
                        id = "lan_${mac.replace(":", "")}",
                        name = label,
                        mac = mac,
                        ip = ip,
                        broadcastIp = computeSubnetBroadcast(ip)
                    )
                }
            }
        }
        runCatching {
            val f = java.io.File("/proc/net/arp")
            if (f.canRead()) {
                f.readLines().drop(1).forEach { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    if (cols.size >= 4) {
                        val ip = cols[0]
                        val mac = normalizeMac(cols[3])
                        if (ip.count { it == '.' } == 3 && mac != "00:00:00:00:00:00" && isValidMac(mac) && mac !in devices) {
                            val vendor = lookupVendor(mac)
                            val label = if (vendor.isNotBlank()) "$vendor ($ip)" else "Hôte ARP ($ip)"
                            devices[mac] = WolDevice(
                                id = "arp_${mac.replace(":", "")}",
                                name = label,
                                mac = mac,
                                ip = ip,
                                broadcastIp = computeSubnetBroadcast(ip)
                            )
                        }
                    }
                }
            }
        }
        devices.values.toList()
    }

    /**
     * Queries DHCP leases and ARP entries from MikroTik to suggest Wake-on-LAN targets.
     */
    suspend fun fetchRouterWolCandidates(
        host: String,
        port: Int,
        user: String,
        pass: String,
        useTls: Boolean = (port == 8729)
    ): Pair<List<WolDevice>, List<String>> = withContext(Dispatchers.IO) {
        if (host.isBlank()) return@withContext emptyList<WolDevice>() to emptyList()
        val devices = linkedMapOf<String, WolDevice>()
        val interfaces = mutableListOf<String>()
        val client = RouterOsApiClient(host.trim(), port, timeoutMs = 3500, useTls = useTls)
        if (!client.connectAndLogin(user.trim(), pass)) {
            client.close()
            return@withContext emptyList<WolDevice>() to emptyList()
        }
        try {
            val ifaces = client.queryMaps("/interface/print")
            interfaces.addAll(ifaces.mapNotNull { it["name"] }.filter { it.isNotBlank() })

            val leases = client.queryMaps("/ip/dhcp-server/lease/print")
            leases.forEach { m ->
                val mac = normalizeMac(m["mac-address"] ?: "")
                if (isValidMac(mac)) {
                    val ip = m["address"] ?: ""
                    val hostName = m["host-name"]?.takeIf { it.isNotBlank() }
                        ?: m["comment"]?.takeIf { it.isNotBlank() }
                        ?: "Client DHCP ($ip)"
                    devices[mac] = WolDevice(
                        id = "dhcp_${mac.replace(":", "")}",
                        name = hostName,
                        mac = mac,
                        ip = ip,
                        broadcastIp = computeSubnetBroadcast(ip)
                    )
                }
            }

            val arps = client.queryMaps("/ip/arp/print")
            arps.forEach { m ->
                val mac = normalizeMac(m["mac-address"] ?: "")
                if (isValidMac(mac) && mac !in devices) {
                    val ip = m["address"] ?: ""
                    val iface = m["interface"] ?: ""
                    devices[mac] = WolDevice(
                        id = "arp_${mac.replace(":", "")}",
                        name = "Hôte ARP ($ip)",
                        mac = mac,
                        ip = ip,
                        broadcastIp = computeSubnetBroadcast(ip),
                        routerInterface = iface
                    )
                }
            }
            devices.values.toList() to interfaces
        } catch (_: Exception) {
            devices.values.toList() to interfaces
        } finally {
            client.close()
        }
    }

    /**
     * Runs an ICMP TTL-incrementing traceroute directly from the Android device.
     */
    suspend fun traceFromDevice(
        target: String,
        maxHops: Int = 20,
        timeoutSec: Int = 2,
        onHop: suspend (TraceHop) -> Unit
    ): List<TraceHop> = withContext(Dispatchers.IO) {
        val cleanTarget = target.trim()
        if (!NetsUtil.isSafeHostOrIp(cleanTarget)) return@withContext emptyList()
        val targetIp = runCatching { InetAddress.getByName(cleanTarget).hostAddress ?: cleanTarget }
            .getOrDefault(cleanTarget)
        if (!NetsUtil.isSafeHostOrIp(targetIp)) return@withContext emptyList()
        val hops = mutableListOf<TraceHop>()
        val fromRegex = Regex("""(?:From|from)\s+([0-9a-fA-F:.]+)""")
        val timeRegex = Regex("""time=([0-9.]+)\s*ms""")
        var consecutiveTimeouts = 0

        for (ttl in 1..maxHops.coerceIn(1, 30)) {
            val startNs = System.nanoTime()
            val out = runCatching {
                var proc: Process? = null
                try {
                    proc = ProcessBuilder(
                        "/system/bin/ping", "-c", "1", "-t", ttl.toString(), "-W", timeoutSec.toString(), targetIp
                    ).redirectErrorStream(true).start()
                    val text = BufferedReader(InputStreamReader(proc.inputStream)).use { it.readText() }
                    proc.waitFor()
                    text
                } finally {
                    runCatching { proc?.destroy() }
                }
            }.getOrDefault("")
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0

            val reached = out.contains("1 received", ignoreCase = true) ||
                out.contains("bytes from $targetIp", ignoreCase = true)
            val fromIp = fromRegex.find(out)?.groupValues?.get(1)
            val rtt = timeRegex.find(out)?.groupValues?.get(1)?.toDoubleOrNull()

            val hop = when {
                reached -> {
                    val host = resolveShortHostname(targetIp)
                    TraceHop(
                        hop = ttl,
                        ip = targetIp,
                        hostname = host,
                        rttMs = rtt ?: elapsedMs,
                        status = "REACHED",
                        lossPct = 0
                    )
                }
                fromIp != null -> {
                    val host = resolveShortHostname(fromIp)
                    consecutiveTimeouts = 0
                    TraceHop(
                        hop = ttl,
                        ip = fromIp,
                        hostname = host,
                        rttMs = rtt ?: elapsedMs,
                        status = "OK",
                        lossPct = 0
                    )
                }
                else -> {
                    consecutiveTimeouts++
                    TraceHop(
                        hop = ttl,
                        ip = "*",
                        hostname = "",
                        rttMs = null,
                        status = "TIMEOUT",
                        lossPct = 100
                    )
                }
            }

            hops.add(hop)
            withContext(Dispatchers.Main) { onHop(hop) }
            if (reached || (ttl >= 4 && consecutiveTimeouts >= 4)) break
        }
        hops
    }

    /**
     * Runs native RouterOS `/tool/traceroute` via API from the selected MikroTik router.
     */
    suspend fun traceFromRouter(
        host: String,
        port: Int,
        user: String,
        pass: String,
        target: String,
        maxHops: Int = 20,
        useTls: Boolean = (port == 8729)
    ): Pair<Boolean, List<TraceHop>> = withContext(Dispatchers.IO) {
        val cleanTarget = target.trim()
        if (host.isBlank() || !NetsUtil.isSafeHostOrIp(cleanTarget)) return@withContext false to emptyList()
        val client = RouterOsApiClient(host.trim(), port, timeoutMs = 15000, useTls = useTls)
        if (!client.connectAndLogin(user.trim(), pass)) {
            client.close()
            return@withContext false to emptyList()
        }
        try {
            val (ok, rows) = client.executeSentenceMaps(
                listOf(
                    "/tool/traceroute",
                    "=address=$cleanTarget",
                    "=count=1",
                    "=max-hops=${maxHops.coerceIn(1, 30)}"
                )
            )
            val hops = rows.mapIndexed { idx, m ->
                val addr = m["address"]?.takeIf { it.isNotBlank() } ?: "*"
                val loss = m["loss"]?.removeSuffix("%")?.toIntOrNull() ?: if (addr == "*") 100 else 0
                val lastStr = m["last"] ?: m["avg"] ?: ""
                val rttMs = parseRouterOsDurationMs(lastStr)
                TraceHop(
                    hop = idx + 1,
                    ip = addr,
                    hostname = "",
                    rttMs = rttMs,
                    status = when {
                        addr == "*" -> "TIMEOUT"
                        addr == target.trim() -> "REACHED"
                        else -> "OK"
                    },
                    lossPct = loss
                )
            }
            (ok && hops.isNotEmpty()) to hops
        } finally {
            client.close()
        }
    }

    private fun parseRouterOsDurationMs(raw: String): Double? {
        val s = raw.trim().lowercase(Locale.ROOT)
        if (s.isEmpty() || s == "timeout") return null
        return when {
            s.endsWith("ms") -> s.removeSuffix("ms").toDoubleOrNull()
            s.endsWith("us") -> s.removeSuffix("us").toDoubleOrNull()?.div(1000.0)
            s.endsWith("s") -> s.removeSuffix("s").toDoubleOrNull()?.times(1000.0)
            else -> s.toDoubleOrNull()
        }
    }

    private fun resolveShortHostname(ip: String): String {
        return runCatching {
            val name = InetAddress.getByName(ip).canonicalHostName
            if (name != ip && name.isNotBlank()) name else ""
        }.getOrDefault("")
    }

    /**
     * Probes multiple TCP ports concurrently on a host to pinpoint service failures.
     */
    suspend fun probePorts(
        host: String,
        ports: List<Pair<Int, String>> = defaultDiagnosticPorts,
        timeoutMs: Int = 1200
    ): List<PortProbeResult> = coroutineScope {
        val cleanHost = host.trim()
        ports.map { (port, label) ->
            async(Dispatchers.IO) {
                val startNs = System.nanoTime()
                val open = try {
                    Socket().use { sock ->
                        sock.connect(InetSocketAddress(cleanHost, port), timeoutMs)
                    }
                    true
                } catch (_: Exception) {
                    false
                }
                val ms = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                PortProbeResult(port = port, service = label, open = open, latencyMs = if (open) ms else 0L)
            }
        }.awaitAll()
    }

    /**
     * Diagnoses why a target host might be unreachable based on port matrix results.
     */
    fun buildPortDiagnosticSummary(host: String, results: List<PortProbeResult>): String {
        val openPorts = results.filter { it.open }.map { it.port }.toSet()
        return when {
            openPorts.isEmpty() -> "Aucun port TCP ouvert sur $host : vérifiez l'alimentation, le câble Ethernet/Wi-Fi, le sous-réseau ou le pare-feu."
            8291 in openPorts && 8729 !in openPorts && 8728 !in openPorts -> "WinBox (8291) est actif mais l'API RouterOS (api-ssl 8729) est fermée : privilégiez /ip service enable api-ssl avec certificat."
            21 in openPorts -> "Attention : le port FTP en clair (21) est ouvert sur $host. Préférez SFTP/SSH (22) ou HTTPS (443) pour limiter l'exposition."
            8728 in openPorts && 8729 !in openPorts -> "API en clair (8728) active : il est recommandé de migrer vers api-ssl (8729) et de restreindre 8728 au LAN/VPN."
            80 in openPorts && 8291 !in openPorts -> "WebFig/HTTP (80) est actif mais WinBox (8291) est filtré ou sur un port personnalisé."
            else -> "${openPorts.size} service(s) joignable(s) sur $host (${openPorts.sorted().joinToString(", ")})."
        }
    }

    /**
     * Sweeps a /24 or custom IP list quickly using TCP port 80/8291/443/22 reachability.
     */
    suspend fun quickSubnetProbe(
        subnetPrefixOrIp: String,
        targets: List<Int> = listOf(1, 2, 10, 20, 50, 100, 150, 200, 254),
        timeoutMs: Int = 550
    ): List<Pair<String, Long?>> = coroutineScope {
        val parts = subnetPrefixOrIp.trim().substringBefore("/").split(".")
        val prefix = if (parts.size >= 3 && parts[0].toIntOrNull() != null) {
            "${parts[0]}.${parts[1]}.${parts[2]}"
        } else {
            NetsUtil.getPrimaryPrefix()?.removeSuffix(".") ?: return@coroutineScope emptyList()
        }
        targets.distinct().filter { it in 1..254 }.map { octet ->
            val ip = "$prefix.$octet"
            async(Dispatchers.IO) {
                val startNs = System.nanoTime()
                val reachable = try {
                    InetAddress.getByName(ip).isReachable(timeoutMs)
                } catch (_: Exception) {
                    false
                } || listOf(8291, 80, 443, 22, 8728).any { p ->
                    try {
                        Socket().use { s -> s.connect(InetSocketAddress(ip, p), 280) }
                        true
                    } catch (_: Exception) {
                        false
                    }
                }
                val ms = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                ip to if (reachable) ms else null
            }
        }.awaitAll()
    }

    fun exportTraceCsv(target: String, source: String, hops: List<TraceHop>): String {
        val sb = StringBuilder()
        fun esc(s: String) = CsvUtils.quote(s)
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        sb.append("# Rapport Packet Tracer AfroWebServ,$now\n")
        sb.append("# Source,${esc(source)},Cible,${esc(target)},Sauts,${hops.size}\n")
        sb.append("source,target,hop,ip,hostname,rtt_ms,loss_pct,status\n")
        hops.forEach { h ->
            val rtt = h.rttMs?.let { String.format(Locale.ROOT, "%.2f", it) } ?: ""
            sb.append("${esc(source)},${esc(target)},${h.hop},${esc(h.ip)},${esc(h.hostname)},$rtt,${h.lossPct},${h.status}\n")
        }
        return sb.toString()
    }

    fun exportDiagnosticLogsCsv(
        probeTarget: String,
        portResults: List<PortProbeResult>,
        subnetResults: List<Pair<String, Long?>>,
        traceTarget: String,
        traceSource: String,
        traceHops: List<TraceHop>,
        deviceIpInfo: DeviceIpInfo? = null
    ): String {
        val sb = StringBuilder()
        fun esc(s: String) = CsvUtils.quote(s)
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        sb.append("# Journal Diagnostic Reseau AfroWebServ,$now\n")
        if (deviceIpInfo != null) {
            sb.append("# Appareil,${esc(deviceIpInfo.ip)},Interface,${esc("${deviceIpInfo.connectionType} (${deviceIpInfo.interfaceName})")},Passerelle,${esc(deviceIpInfo.gatewayIp ?: "")}\n")
        }
        sb.append("Section,Cible,Element_ou_Port,Statut,Latence_ms,Details\n")
        portResults.forEach { p ->
            sb.append(
                listOf(
                    esc("MATRICE_PORTS"),
                    esc(probeTarget),
                    esc("TCP ${p.port} (${p.service})"),
                    esc(if (p.open) "OUVERT" else "FERME"),
                    p.latencyMs?.toString() ?: "",
                    esc("")
                ).joinToString(",")
            ).append('\n')
        }
        subnetResults.forEach { (ip, ms) ->
            sb.append(
                listOf(
                    esc("SONDE_SOUS_RESEAU"),
                    esc(ip),
                    esc("LAN /24"),
                    esc(if (ms != null) "EN_LIGNE" else "INJOIGNABLE"),
                    ms?.toString() ?: "",
                    esc("")
                ).joinToString(",")
            ).append('\n')
        }
        traceHops.forEach { h ->
            val rtt = h.rttMs?.let { String.format(Locale.ROOT, "%.2f", it) } ?: ""
            sb.append(
                listOf(
                    esc("PACKET_TRACER"),
                    esc(traceTarget),
                    esc("Hop ${h.hop} (${h.ip})"),
                    esc(h.status),
                    rtt,
                    esc("${h.hostname} | perte=${h.lossPct}% | source=$traceSource")
                ).joinToString(",")
            ).append('\n')
        }
        return sb.toString()
    }
}
