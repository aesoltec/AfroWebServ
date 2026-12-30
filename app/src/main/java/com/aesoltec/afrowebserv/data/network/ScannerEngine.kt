package com.aesoltec.afrowebserv.data.network

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.net.URL
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger
import java.util.regex.Pattern

enum class LatencySource {
    ICMP, TCP, MNDP, NONE
}

enum class LatencyTier {
    EXCELLENT, GOOD, SLOW, TCP_ONLY
}

data class PingTestSummary(
    val ip: String,
    val samplesMs: List<Double>,
    val sentCount: Int,
    val receivedCount: Int,
    val minMs: Double?,
    val avgMs: Double?,
    val maxMs: Double?,
    val jitterMs: Double?
) {
    val packetLossPct: Int
        get() = if (sentCount <= 0) 100 else (((sentCount - receivedCount) * 100) / sentCount).coerceIn(0, 100)
}

data class ScannedHost(
    val key: Long,
    val ip: String,
    val name: String = "",
    val mac: String = "",
    val vendor: String = "",
    val web: String = "",
    val ports: List<Int> = emptyList(),
    val os: String = "",
    val upnp: String = "",
    val ping: Boolean = false,
    val ttl: Int = 0,
    val latencyMs: Double? = null,
    val latencySource: LatencySource = LatencySource.NONE,
    val isMikroTik: Boolean = false,
    val mndpInfo: String = "",
    val deviceType: NetworkDeviceType = NetworkDeviceType.UNKNOWN,
    val dhcpStatus: DhcpStatus = DhcpStatus.NONE,
    val dhcpNote: String = "",
    val isGateway: Boolean = false,
    val isLocalDevice: Boolean = false,
    val signalDbm: Int? = null,
    val pingHistoryMs: List<Double> = emptyList(),
    val packetLossPct: Int = 0,
    val leaseStatus: String = ""
) {
    val portsString: String get() = ports.joinToString(",")

    val latencyTier: LatencyTier
        get() = when {
            !ping -> LatencyTier.TCP_ONLY
            latencyMs == null -> LatencyTier.GOOD
            latencyMs < 15.0 -> LatencyTier.EXCELLENT
            latencyMs < 60.0 -> LatencyTier.GOOD
            else -> LatencyTier.SLOW
        }

    fun formattedLatency(): String {
        val ms = latencyMs ?: return if (ping) "OK" else "TCP"
        return if (ms < 1.0) String.format(Locale.ROOT, "%.2f ms", ms)
        else if (ms < 10.0) String.format(Locale.ROOT, "%.1f ms", ms)
        else String.format(Locale.ROOT, "%.0f ms", ms)
    }

    val hasWeb: Boolean
        get() = isMikroTik || web.isNotEmpty() || ports.any { it in listOf(80, 443, 8080, 8443) }

    fun bestWebUrl(): String {
        return when {
            ports.contains(443) -> "https://$ip"
            ports.contains(80) -> "http://$ip"
            ports.contains(8080) -> "http://$ip:8080"
            ports.contains(8443) -> "https://$ip:8443"
            else -> "http://$ip"
        }
    }

    fun describe(): String {
        val sb = StringBuilder()
        sb.append(ip)
        if (name.isNotEmpty()) sb.append("  ·  ").append(name)
        sb.append("\nType : ").append(deviceType.label)
        if (dhcpStatus != DhcpStatus.NONE) {
            sb.append("\nDHCP : ").append(dhcpStatus.label)
            if (dhcpNote.isNotEmpty()) sb.append(" (").append(dhcpNote).append(')')
        }
        sb.append("\nLatence : ").append(if (latencyMs != null) "${formattedLatency()} (${latencySource.name})" else "TCP ouvert")
        if (signalDbm != null) sb.append("\nSignal Wi-Fi : ").append(signalDbm).append(" dBm")
        sb.append("\nMAC : ").append(mac.ifEmpty { "non disponible" })
        sb.append("\nFabricant : ").append(vendor.ifEmpty { "inconnu" })
        sb.append("\nSystème (estimé) : ").append(os.ifEmpty { "inconnu" })
        sb.append("\nPorts ouverts : ").append(if (ports.isEmpty()) "aucun des ports testés" else formatServices())
        if (mndpInfo.isNotEmpty()) sb.append("\nMNDP : ").append(mndpInfo)
        if (web.isNotEmpty()) sb.append("\nWeb : ").append(web)
        if (upnp.isNotEmpty()) sb.append("\nUPnP : ").append(upnp)
        return sb.toString()
    }

    fun formatServices(): String {
        return ports.joinToString("  ·  ") { num ->
            val svc = when (num) {
                21 -> "FTP"
                22 -> "SSH"
                23 -> "Telnet"
                25 -> "SMTP"
                53 -> "DNS"
                80, 8000, 8080, 8081, 8888 -> "HTTP"
                110 -> "POP3"
                139 -> "NetBIOS"
                143 -> "IMAP"
                443, 8443 -> "HTTPS"
                445 -> "SMB"
                554 -> "RTSP/Cam"
                631, 9100 -> "Impression"
                3306 -> "MySQL"
                3389 -> "RDP"
                5000, 7000 -> "Multimédia"
                5060 -> "VoIP/SIP"
                5432 -> "Postgres"
                5555 -> "ADB"
                5900 -> "VNC"
                6379 -> "Redis"
                8291 -> "WinBox"
                8728 -> "API MikroTik"
                8729 -> "API-SSL"
                62078 -> "Apple Sync"
                else -> "Port $num"
            }
            "$num ($svc)"
        }
    }
}

sealed class ScanEvent {
    data class Progress(val completed: Int, val total: Int, val hosts: List<ScannedHost>) : ScanEvent()
    data class Enriching(val hosts: List<ScannedHost>) : ScanEvent()
    data class Completed(
        val hosts: List<ScannedHost>,
        val arpRestricted: Boolean,
        val dhcpContext: ActiveDhcpContext = ActiveDhcpContext()
    ) : ScanEvent()
}

class ScannerEngine(private val context: Context) {
    private val standardPorts = intArrayOf(22, 23, 53, 80, 139, 443, 445, 554, 8080, 8291, 8728, 631, 5000, 5555, 7000, 9100, 62078)
    private val extendedPorts = intArrayOf(
        21, 22, 23, 25, 53, 80, 110, 139, 143, 443, 445, 554, 631,
        3306, 3389, 5000, 5060, 5432, 5555, 5900, 6379, 7000,
        8000, 8080, 8081, 8291, 8443, 8728, 8729, 8888, 9100, 62078
    )
    private val ouiMap = HashMap<String, String>()

    init {
        loadOuiDatabase()
    }

    private fun loadOuiDatabase() {
        try {
            context.assets.open("oui.txt").bufferedReader().use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    val tab = line.indexOf('\t')
                    if (tab > 0) {
                        val prefix = line.substring(0, tab).trim().uppercase(Locale.ROOT)
                        val vendor = line.substring(tab + 1).trim()
                        ouiMap[prefix] = vendor
                    }
                    line = reader.readLine()
                }
            }
        } catch (_: Exception) { }
    }

    companion object {
        fun ipToLong(ip: String): Long {
            require(ip.matches(Regex("(\\d{1,3}\\.){3}\\d{1,3}"))) { "Adresse IP invalide ($ip)" }
            var n = 0L
            for (p in ip.split(".")) {
                val byteVal = p.toInt()
                require(byteVal in 0..255) { "Octet hors limite ($p)" }
                n = n * 256 + byteVal
            }
            return n
        }

        fun longToIp(n: Long): String {
            return "${(n shr 24) and 255}.${(n shr 16) and 255}.${(n shr 8) and 255}.${n and 255}"
        }
    }

    fun scanRangeFlow(startIp: String, endIp: String, extendedPortScan: Boolean = false): Flow<ScanEvent> = channelFlow {
        val a = ipToLong(startIp)
        val b = ipToLong(endIp)
        require(b >= a) { "La dernière adresse doit être supérieure ou égale à la première" }
        require(b - a <= 1023) { "Plage limitée à 1024 adresses maximum" }

        val portsToProbe = if (extendedPortScan) extendedPorts else standardPorts
        val total = (b - a + 1).toInt()
        val completed = AtomicInteger(0)
        val hostMap = ConcurrentHashMap<Long, ScannedHost>()
        val semaphore = Semaphore(32)

        withContext(Dispatchers.IO) {
            // Run MNDP discovery in parallel to pre-seed MikroTik devices with MAC & identity
            val mndpDeferred = async {
                val bcasts = NetsUtil.getLocalNetworks().map { it.broadcast } + listOf("255.255.255.255")
                withMulticastLock { MndpDiscovery.discover(bcasts, timeoutMs = 2400, context = context) }
            }

            coroutineScope {
                val jobs = (a..b).map { key ->
                    async {
                        semaphore.withPermit {
                            val host = probeHost(key, portsToProbe)
                            val doneCount = completed.incrementAndGet()
                            if (host != null) {
                                hostMap[key] = host
                            }
                            if (host != null || doneCount % 8 == 0 || doneCount == total) {
                                val sorted = hostMap.values.sortedBy { it.key }
                                trySend(ScanEvent.Progress(doneCount, total, sorted))
                            }
                        }
                    }
                }
                jobs.awaitAll()
            }

            val mndpRouters = try { mndpDeferred.await() } catch (_: Exception) { emptyList() }
            for (r in mndpRouters) {
                try {
                    val key = ipToLong(r.ip)
                    if (key in a..b) {
                        val existing = hostMap[key]
                        if (existing != null) {
                            hostMap[key] = existing.copy(
                                name = existing.name.ifEmpty { r.identity },
                                mac = existing.mac.ifEmpty { r.mac },
                                isMikroTik = true,
                                mndpInfo = "${r.boardName} ${r.version}".trim()
                            )
                        } else {
                            hostMap[key] = ScannedHost(
                                key = key,
                                ip = r.ip,
                                name = r.identity,
                                mac = r.mac,
                                vendor = "MikroTik",
                                os = "RouterOS (MikroTik)",
                                latencySource = LatencySource.MNDP,
                                isMikroTik = true,
                                mndpInfo = "${r.boardName} ${r.version}".trim()
                            )
                        }
                    }
                } catch (_: Exception) { }
            }

            val initialSorted = hostMap.values.sortedBy { it.key }
            trySend(ScanEvent.Enriching(initialSorted))

            val arpMap = readArpNeighbors()
            val upnpMap = withMulticastLock { readUpnp() }
            val baseDhcpCtx = DhcpRogueDetector.readActiveDhcpContext(context)
            val dhcpCtx = withMulticastLock { DhcpRogueDetector.detectActiveDhcpAndAlerts(context, baseDhcpCtx) }
            val wifiSnapshot = WifiRealtimeScanner(context).readSnapshot(triggerActiveScan = false)

            // Ensure any rogue DHCP server reported by RouterOS or UDP probe appears on the map
            val mergedByKey = hostMap.toMutableMap()
            dhcpCtx.confirmedActiveServers.forEach { (srvIp, _) ->
                runCatching {
                    val k = ipToLong(srvIp)
                    if (!mergedByKey.containsKey(k)) {
                        mergedByKey[k] = ScannedHost(
                            key = k,
                            ip = srvIp,
                            name = dhcpCtx.leaseNamesByIp[srvIp].orEmpty(),
                            mac = arpMap[srvIp].orEmpty(),
                            ping = false,
                            latencySource = LatencySource.NONE
                        )
                    }
                }
            }

            // Ensure local gateway appears if known and inside or adjacent to the scan
            dhcpCtx.gatewayIp?.let { gw ->
                runCatching {
                    val k = ipToLong(gw)
                    if (k in a..b && !mergedByKey.containsKey(k)) {
                        mergedByKey[k] = ScannedHost(
                            key = k,
                            ip = gw,
                            name = "Passerelle active",
                            mac = arpMap[gw].orEmpty()
                        )
                    }
                }
            }

            val enriched = mergedByKey.values.sortedBy { it.key }.map { h ->
                val resolvedMac = h.mac.ifEmpty { arpMap[h.ip] ?: "" }
                val resolvedUpnp = h.upnp.ifEmpty { upnpMap[h.ip] ?: "" }
                val resolvedName = h.name.ifEmpty { dhcpCtx.leaseNamesByIp[h.ip] ?: "" }
                val temp = h.copy(
                    mac = resolvedMac,
                    upnp = resolvedUpnp,
                    name = resolvedName,
                    leaseStatus = dhcpCtx.leaseStatusByIp[h.ip].orEmpty()
                )
                val resolvedVendor = resolveVendor(temp)
                val resolvedOs = estimateSystem(temp)
                val isMt = temp.isMikroTik ||
                    resolvedVendor.contains("MikroTik", ignoreCase = true) ||
                    resolvedOs.contains("MikroTik", ignoreCase = true) ||
                    temp.ports.contains(8291) || temp.ports.contains(8728)
                val isGw = !dhcpCtx.gatewayIp.isNullOrBlank() && temp.ip == dhcpCtx.gatewayIp
                val isSelf = !dhcpCtx.localIp.isNullOrBlank() && temp.ip == dhcpCtx.localIp
                val matchedSignal = when {
                    isSelf && wifiSnapshot.connected.isConnected -> wifiSnapshot.connected.rssiDbm
                    resolvedMac.isNotEmpty() && wifiSnapshot.connected.isConnected &&
                        wifiSnapshot.connected.bssid.equals(resolvedMac, ignoreCase = true) -> wifiSnapshot.connected.rssiDbm
                    resolvedMac.isNotEmpty() -> wifiSnapshot.accessPoints
                        .firstOrNull { it.bssid.equals(resolvedMac, ignoreCase = true) }?.rssiDbm
                    else -> null
                }
                val preClassified = temp.copy(
                    vendor = resolvedVendor,
                    os = resolvedOs,
                    isMikroTik = isMt,
                    isGateway = isGw,
                    isLocalDevice = isSelf,
                    signalDbm = matchedSignal,
                    pingHistoryMs = temp.latencyMs?.let { listOf(it) } ?: emptyList()
                )
                val (devType, dStatus, dNote) = DeviceTaxonomy.classifyHost(
                    host = preClassified,
                    authorizedDhcpIps = dhcpCtx.authorizedServerIps,
                    confirmedActiveDhcpServers = dhcpCtx.confirmedActiveServers,
                    gatewayIp = dhcpCtx.gatewayIp
                )
                preClassified.copy(
                    deviceType = devType,
                    dhcpStatus = dStatus,
                    dhcpNote = dNote
                )
            }

            trySend(ScanEvent.Completed(enriched, arpRestricted = arpMap.isEmpty(), dhcpContext = dhcpCtx))
        }
    }

    suspend fun measurePingLatency(ip: String): Double? = withContext(Dispatchers.IO) {
        val icmp = runIcmpPing(ip)
        if (icmp.first && icmp.third != null) return@withContext icmp.third
        // Fallback TCP latency on common router/web ports
        for (port in intArrayOf(80, 443, 8291, 8728, 22, 53)) {
            val startNs = System.nanoTime()
            try {
                Socket().use { s ->
                    s.connect(InetSocketAddress(ip, port), 800)
                    return@withContext (System.nanoTime() - startNs) / 1_000_000.0
                }
            } catch (_: IOException) { }
        }
        null
    }

    suspend fun runMultiPingTest(ip: String, count: Int = 4): PingTestSummary = withContext(Dispatchers.IO) {
        val samples = mutableListOf<Double>()
        repeat(count.coerceIn(1, 8)) {
            val ms = measurePingLatency(ip)
            if (ms != null) samples.add(ms)
        }
        val minMs = samples.minOrNull()
        val maxMs = samples.maxOrNull()
        val avgMs = if (samples.isNotEmpty()) samples.average() else null
        val jitterMs = if (samples.size >= 2) {
            var sumDiff = 0.0
            for (i in 1 until samples.size) {
                sumDiff += kotlin.math.abs(samples[i] - samples[i - 1])
            }
            sumDiff / (samples.size - 1)
        } else 0.0
        PingTestSummary(
            ip = ip,
            samplesMs = samples,
            sentCount = count.coerceIn(1, 8),
            receivedCount = samples.size,
            minMs = minMs,
            avgMs = avgMs,
            maxMs = maxMs,
            jitterMs = if (samples.isNotEmpty()) jitterMs else null
        )
    }

    suspend fun sendWakeOnLan(macAddress: String, broadcastIp: String = "255.255.255.255"): Boolean = withContext(Dispatchers.IO) {
        try {
            val clean = macAddress.replace(":", "").replace("-", "").trim()
            if (clean.length != 12) return@withContext false
            val macBytes = ByteArray(6) { i ->
                clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
            }
            val packetBytes = ByteArray(6 + 16 * 6)
            for (i in 0 until 6) packetBytes[i] = 0xFF.toByte()
            for (i in 6 until packetBytes.size step 6) {
                System.arraycopy(macBytes, 0, packetBytes, i, 6)
            }
            DatagramSocket().use { socket ->
                socket.broadcast = true
                val packet = DatagramPacket(packetBytes, packetBytes.size, InetAddress.getByName(broadcastIp), 9)
                socket.send(packet)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private inline fun <T> withMulticastLock(block: () -> T): T {
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = wifi?.createMulticastLock("afro_scanner_mcast")?.apply {
            setReferenceCounted(false)
            try { acquire() } catch (_: Exception) { }
        }
        return try {
            block()
        } finally {
            try {
                if (lock?.isHeld == true) lock.release()
            } catch (_: Exception) { }
        }
    }

    private fun runIcmpPing(ip: String): Triple<Boolean, Int, Double?> {
        if (!NetsUtil.isSafeHostOrIp(ip)) return Triple(false, 0, null)
        val startNs = System.nanoTime()
        return try {
            val process = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", ip)
                .redirectErrorStream(true)
                .start()
            val output = process.inputStream.bufferedReader().use { it.readText() }
            val exitCode = process.waitFor()
            val elapsedMs = (System.nanoTime() - startNs) / 1_000_000.0

            val ttlMatcher = Pattern.compile("ttl=(\\d+)", Pattern.CASE_INSENSITIVE).matcher(output)
            val ttl = if (ttlMatcher.find()) ttlMatcher.group(1)?.toIntOrNull() ?: 0 else 0

            val timeMatcher = Pattern.compile("time=([0-9]+(?:\\.[0-9]+)?)\\s*ms", Pattern.CASE_INSENSITIVE).matcher(output)
            val parsedMs = if (timeMatcher.find()) timeMatcher.group(1)?.toDoubleOrNull() else null

            val ok = exitCode == 0
            Triple(ok, ttl, if (ok) (parsedMs ?: elapsedMs) else null)
        } catch (ce: CancellationException) {
            throw ce
        } catch (_: Exception) {
            Triple(false, 0, null)
        }
    }

    private fun probeHost(key: Long, portsToProbe: IntArray = standardPorts): ScannedHost? {
        val ip = longToIp(key)
        val (pingOk, ttl, icmpLatency) = runIcmpPing(ip)

        val openPorts = mutableListOf<Int>()
        var fastestTcpMs: Double? = null

        for (port in portsToProbe) {
            if (Thread.currentThread().isInterrupted) return null
            val t0 = System.nanoTime()
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(ip, port), if (pingOk) 450 else 200)
                    val dt = (System.nanoTime() - t0) / 1_000_000.0
                    if (fastestTcpMs == null || dt < fastestTcpMs) fastestTcpMs = dt
                    openPorts.add(port)
                }
            } catch (_: IOException) { }
        }

        if (!pingOk && openPorts.isEmpty()) {
            return null
        }

        val (nbName, nbMac) = probeNetBios(ip)
        var name = nbName
        if (name.isEmpty()) name = probeMdns(ip)
        if (name.isEmpty()) {
            try {
                val canon = InetAddress.getByName(ip).canonicalHostName
                if (canon != ip) name = canon
            } catch (_: Exception) { }
        }

        val webInfo = if (openPorts.contains(80) || openPorts.contains(8080)) probeWeb(ip) else ""

        val finalLatency = icmpLatency ?: fastestTcpMs
        val source = when {
            icmpLatency != null -> LatencySource.ICMP
            fastestTcpMs != null -> LatencySource.TCP
            else -> LatencySource.NONE
        }

        val draft = ScannedHost(
            key = key,
            ip = ip,
            name = name,
            mac = nbMac,
            web = webInfo,
            ports = openPorts,
            ping = pingOk,
            ttl = ttl,
            latencyMs = finalLatency,
            latencySource = source,
            isMikroTik = openPorts.contains(8291) || openPorts.contains(8728)
        )
        return draft.copy(os = estimateSystem(draft))
    }

    private fun probeNetBios(ip: String): Pair<String, String> {
        return try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 350
                val query = ByteArray(50)
                query[1] = 1; query[5] = 1; query[12] = 32; query[13] = 'C'.code.toByte(); query[14] = 'K'.code.toByte()
                for (i in 15 until 45) query[i] = 'A'.code.toByte()
                query[47] = 0x21; query[49] = 1
                socket.send(DatagramPacket(query, query.size, InetAddress.getByName(ip), 137))

                val buf = ByteArray(1024)
                val response = DatagramPacket(buf, buf.size)
                socket.receive(response)
                val data = response.data
                val count = data[56].toInt() and 255
                val end = 57 + count * 18
                if (count > 0 && end + 6 <= response.length) {
                    val nbName = String(data, 57, 15, Charsets.US_ASCII).trim()
                    val nbMac = String.format(
                        Locale.ROOT,
                        "%02X:%02X:%02X:%02X:%02X:%02X",
                        data[end].toInt() and 255,
                        data[end + 1].toInt() and 255,
                        data[end + 2].toInt() and 255,
                        data[end + 3].toInt() and 255,
                        data[end + 4].toInt() and 255,
                        data[end + 5].toInt() and 255
                    )
                    Pair(nbName, nbMac)
                } else Pair("", "")
            }
        } catch (_: Exception) {
            Pair("", "")
        }
    }

    private fun probeMdns(ip: String): String {
        return try {
            DatagramSocket().use { socket ->
                socket.soTimeout = 400
                val q = ByteArrayOutputStream()
                q.write(byteArrayOf(0, 0, 0, 0, 0, 1, 0, 0, 0, 0, 0, 0))
                val b = ip.split(".")
                for (label in arrayOf(b[3], b[2], b[1], b[0], "in-addr", "arpa")) {
                    q.write(label.length)
                    q.write(label.toByteArray(Charsets.US_ASCII))
                }
                q.write(byteArrayOf(0, 0, 12, 0x80.toByte(), 1))
                val packetData = q.toByteArray()
                socket.send(DatagramPacket(packetData, packetData.size, InetAddress.getByName(ip), 5353))

                val r = DatagramPacket(ByteArray(1500), 1500)
                socket.receive(r)
                val d = r.data
                for (i in 12 until r.length - 12) {
                    if (d[i].toInt() == 0 && d[i + 1].toInt() == 12 &&
                        (d[i + 2].toInt() == 0 || d[i + 2].toInt() == 0x80.toByte().toInt()) &&
                        d[i + 3].toInt() == 1
                    ) {
                        val at = i + 10
                        if (at < r.length && d[at] > 0 && at + 1 + d[at] <= r.length) {
                            return String(d, at + 1, d[at].toInt(), Charsets.UTF_8)
                        }
                    }
                }
                ""
            }
        } catch (_: Exception) {
            ""
        }
    }

    private fun probeWeb(ip: String): String {
        return try {
            val url = URL("http://$ip/")
            val conn = url.openConnection() as HttpURLConnection
            conn.connectTimeout = 700
            conn.readTimeout = 1000
            conn.instanceFollowRedirects = false
            val server = conn.getHeaderField("Server") ?: ""
            var title = ""
            conn.inputStream.use { input ->
                val buf = ByteArray(8192)
                var total = 0
                var n = 0
                while (total < buf.size && input.read(buf, total, buf.size - total).also { n = it } > 0) {
                    total += n
                }
                val html = String(buf, 0, total, Charsets.UTF_8)
                val matcher = Pattern.compile("(?is)<title>(.*?)</title>").matcher(html)
                if (matcher.find()) title = matcher.group(1)?.trim() ?: ""
            }
            ("$title ${if (server.isNotEmpty()) "[$server]" else ""}")
                .replace("\\s+".toRegex(), " ")
                .trim()
        } catch (_: Exception) {
            ""
        }
    }

    internal fun readArpNeighbors(): Map<String, String> {
        val table = HashMap<String, String>()
        val linePattern = Pattern.compile("^(\\d+\\.\\d+\\.\\d+\\.\\d+)\\s.*?([0-9a-fA-F]{2}(:[0-9a-fA-F]{2}){5})")
        val commands = arrayOf(
            arrayOf("/system/bin/ip", "neigh", "show"),
            arrayOf("/system/bin/cat", "/proc/net/arp")
        )
        for (cmd in commands) {
            var proc: Process? = null
            try {
                proc = ProcessBuilder(*cmd).start()
                proc.inputStream.bufferedReader().use { reader ->
                    var s = reader.readLine()
                    while (s != null) {
                        val m = linePattern.matcher(s)
                        if (m.find() && m.group(2) != "00:00:00:00:00:00") {
                            val ip = m.group(1) ?: ""
                            val mac = m.group(2)?.uppercase(Locale.ROOT) ?: ""
                            table[ip] = mac
                        }
                        s = reader.readLine()
                    }
                }
                proc.waitFor()
            } catch (_: Exception) {
            } finally {
                runCatching { proc?.destroy() }
            }
        }
        return table
    }

    private fun readUpnp(): Map<String, String> {
        val found = HashMap<String, String>()
        try {
            DatagramSocket().use { s ->
                s.soTimeout = 400
                val query = ("M-SEARCH * HTTP/1.1\r\nHOST: 239.255.255.250:1900\r\nMAN: \"ssdp:discover\"\r\nMX: 2\r\nST: ssdp:all\r\n\r\n")
                    .toByteArray(Charsets.US_ASCII)
                s.send(DatagramPacket(query, query.size, InetAddress.getByName("239.255.255.250"), 1900))
                val end = System.currentTimeMillis() + 1800
                while (System.currentTimeMillis() < end) {
                    val p = DatagramPacket(ByteArray(2048), 2048)
                    try {
                        s.receive(p)
                    } catch (_: SocketTimeoutException) {
                        continue
                    }
                    val lines = String(p.data, 0, p.length, Charsets.UTF_8).split("\r\n")
                    for (line in lines) {
                        if (line.regionMatches(0, "SERVER:", 0, 7, ignoreCase = true)) {
                            found[p.address.hostAddress ?: ""] = line.substring(7).trim()
                        }
                    }
                }
            }
        } catch (_: Exception) { }
        return found
    }

    private fun resolveVendor(h: ScannedHost): String {
        var vendor = h.vendor
        if (h.mac.length >= 8) {
            val prefix = h.mac.substring(0, 8).replace(":", "").uppercase(Locale.ROOT)
            val direct = ouiMap[prefix]
            val isRandom = try {
                (h.mac.substring(0, 2).toInt(16) and 2) != 0
            } catch (_: Exception) { false }

            vendor = direct ?: if (isRandom) "Adresse privée (aléatoire)" else vendor
        }

        if (vendor.isEmpty() || vendor.startsWith("Adresse privée")) {
            val guess = guessBrandFromContext(h)
            if (guess.isNotEmpty()) vendor = guess
        }
        return vendor
    }

    private fun guessBrandFromContext(h: ScannedHost): String {
        val t = "${h.upnp} ${h.web} ${h.name} ${h.mndpInfo}".lowercase(Locale.ROOT)
        val brands = arrayOf(
            "TP-Link", "MikroTik", "Ubiquiti", "Cudy", "Grandstream", "Tenda", "Wavlink",
            "Comfast", "Huawei", "D-Link", "Netgear", "Linksys", "Hikvision", "Dahua",
            "Canon", "Epson", "Brother", "Samsung", "Xiaomi"
        )
        for (b in brands) {
            if (t.contains(b.lowercase(Locale.ROOT))) return "$b (annoncé)"
        }
        if (h.ports.contains(8291) || h.ports.contains(8728)) return "MikroTik (ports)"
        if (h.ports.contains(62078)) return "Apple (port sync)"
        return ""
    }

    private fun estimateSystem(h: ScannedHost): String {
        val t = "${h.web} ${h.upnp} ${h.name} ${h.mndpInfo}".lowercase(Locale.ROOT)
        if (h.ports.contains(8291) || h.ports.contains(8728) || t.contains("routeros") || h.isMikroTik) return "RouterOS (MikroTik)"
        if (t.contains("airos") || t.contains("ubnt")) return "airOS (Ubiquiti)"
        if (h.ports.contains(62078) || t.contains("iphone") || t.contains("ipad")) return "iOS"
        if (t.contains("android") || h.ports.contains(5555)) return "Android"
        if (t.contains("windows") || (h.ports.contains(445) && h.ttl in 65..128)) return "Windows"
        if (h.ports.contains(9100) || h.ports.contains(631)) return "Imprimante"
        if (h.ttl in 65..128) return "Windows (TTL ${h.ttl})"
        if (h.ttl > 128) return "Équipement réseau (TTL ${h.ttl})"
        if (h.ttl > 0) return "Linux / Embarqué (TTL ${h.ttl})"
        return ""
    }

    fun exportData(hosts: List<ScannedHost>, format: String): String {
        return when (format.uppercase(Locale.ROOT)) {
            "CSV" -> {
                val sb = StringBuilder("IP;Type_Equipement;Statut_DHCP;Note_DHCP;Signal_dBm;Ping;Latence_ms;Pertes_pct;Nom;MAC;Fabricant;Ports;Web;Systeme\n")
                for (h in hosts) {
                    sb.append(h.ip).append(';')
                        .append(csvEscape(h.deviceType.label)).append(';')
                        .append(csvEscape(h.dhcpStatus.label)).append(';')
                        .append(csvEscape(h.dhcpNote)).append(';')
                        .append(h.signalDbm?.toString() ?: "").append(';')
                        .append(if (h.ping) "oui" else "non").append(';')
                        .append(h.latencyMs?.let { String.format(Locale.ROOT, "%.1f", it) } ?: "").append(';')
                        .append(h.packetLossPct).append(';')
                        .append(csvEscape(h.name)).append(';')
                        .append(h.mac).append(';')
                        .append(csvEscape(h.vendor)).append(';')
                        .append(csvEscape(h.portsString)).append(';')
                        .append(csvEscape(h.web)).append(';')
                        .append(csvEscape(h.os)).append('\n')
                }
                sb.toString()
            }
            "XML" -> {
                val sb = StringBuilder("<?xml version=\"1.0\" encoding=\"UTF-8\"?>\n<scan>\n")
                for (h in hosts) {
                    sb.append("  <host ip=\"").append(xmlEscape(h.ip))
                        .append("\" type=\"").append(xmlEscape(h.deviceType.label))
                        .append("\" dhcpStatus=\"").append(xmlEscape(h.dhcpStatus.name))
                        .append("\" dhcpNote=\"").append(xmlEscape(h.dhcpNote))
                        .append("\" signalDbm=\"").append(h.signalDbm?.toString() ?: "")
                        .append("\" ping=\"").append(h.ping)
                        .append("\" latencyMs=\"").append(h.latencyMs?.let { String.format(Locale.ROOT, "%.1f", it) } ?: "")
                        .append("\" name=\"").append(xmlEscape(h.name))
                        .append("\" mac=\"").append(xmlEscape(h.mac))
                        .append("\" vendor=\"").append(xmlEscape(h.vendor))
                        .append("\" ports=\"").append(xmlEscape(h.portsString))
                        .append("\" os=\"").append(xmlEscape(h.os))
                        .append("\" web=\"").append(xmlEscape(h.web))
                        .append("\"/>\n")
                }
                sb.append("</scan>\n")
                sb.toString()
            }
            else -> hosts.joinToString("\n\n") { it.describe() }
        }
    }

    private fun csvEscape(s: String): String {
        var clean = s
        if (clean.isNotEmpty() && "=+-@\t\r".contains(clean[0])) clean = "'$clean"
        return "\"${clean.replace("\"", "\"\"")}\""
    }

    private fun xmlEscape(s: String): String {
        return s.replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&apos;")
    }
}
