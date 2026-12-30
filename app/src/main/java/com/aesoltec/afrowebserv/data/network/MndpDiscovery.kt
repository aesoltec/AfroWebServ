package com.aesoltec.afrowebserv.data.network

import android.content.Context
import android.net.wifi.WifiManager
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class DiscoveredRouter(
    val ip: String,
    val mac: String,
    val identity: String,
    val version: String,
    val boardName: String,
    val interfaceName: String,
    val source: String = "MNDP",
    val openPorts: List<Int> = emptyList()
)

object MndpDiscovery {
    private const val MNDP_PORT = 5678
    private val mikrotikPorts = listOf(8291, 8728, 8729)

    private inline fun <T> withMulticastLock(context: Context?, block: () -> T): T {
        if (context == null) return block()
        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val lock = wm?.createMulticastLock("afrowebserv_mndp_lock")?.apply {
            setReferenceCounted(false)
            runCatching { acquire() }
        }
        return try {
            block()
        } finally {
            runCatching {
                if (lock?.isHeld == true) lock.release()
            }
        }
    }

    /**
     * Listens for MikroTik MNDP discovery packets on BOTH UDP 5678 (bound with reuseAddress)
     * and an ephemeral sender socket, sending repeated probes to all subnet broadcasts.
     */
    suspend fun discover(
        broadcastAddresses: List<String>,
        timeoutMs: Int = 3000,
        context: Context? = null
    ): List<DiscoveredRouter> = withContext(Dispatchers.IO) {
        val routers = ConcurrentHashMap<String, DiscoveredRouter>()
        val targets = (broadcastAddresses + listOf("255.255.255.255"))
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .distinct()

        withMulticastLock(context) {
            // Dual-socket strategy: MikroTik replies to EITHER UDP 5678 OR the probe source port
            val sockets = mutableListOf<DatagramSocket>()
            try {
                runCatching {
                    val s5678 = DatagramSocket(null).apply {
                        reuseAddress = true
                        broadcast = true
                        bind(InetSocketAddress(MNDP_PORT))
                        soTimeout = 350
                    }
                    sockets.add(s5678)
                }
                runCatching {
                    val sEph = DatagramSocket().apply {
                        broadcast = true
                        soTimeout = 350
                    }
                    sockets.add(sEph)
                }

                if (sockets.isEmpty()) return@withMulticastLock

                val probe = byteArrayOf(0, 0, 0, 0)
                fun sendProbes() {
                    for (sock in sockets) {
                        for (bcast in targets) {
                            runCatching {
                                val addr = InetAddress.getByName(bcast)
                                sock.send(DatagramPacket(probe, probe.size, addr, MNDP_PORT))
                            }
                        }
                    }
                }

                sendProbes()
                val startTime = System.currentTimeMillis()
                val endTime = startTime + timeoutMs
                var sentSecondProbe = false
                val buf = ByteArray(2048)

                while (System.currentTimeMillis() < endTime) {
                    val elapsed = System.currentTimeMillis() - startTime
                    if (!sentSecondProbe && elapsed >= 900L) {
                        sendProbes()
                        sentSecondProbe = true
                    }
                    for (sock in sockets) {
                        val packet = DatagramPacket(buf, buf.size)
                        try {
                            sock.receive(packet)
                            val senderIp = packet.address?.hostAddress ?: ""
                            val len = packet.length
                            if (len >= 8) {
                                val parsed = parseMndpPacket(packet.data, len, senderIp)
                                if (parsed != null && parsed.ip.isNotBlank()) {
                                    val key = parsed.mac.ifEmpty { parsed.ip }
                                    routers[key] = parsed
                                }
                            }
                        } catch (_: SocketTimeoutException) {
                            // Continue listening
                        } catch (_: Exception) {
                            // Ignore transient socket errors
                        }
                    }
                }
            } finally {
                sockets.forEach { runCatching { it.close() } }
            }
        }

        routers.values.toList()
    }

    /**
     * Full hybrid MikroTik discovery:
     * 1) Dual-socket MNDP broadcast (UDP 5678) with MulticastLock
     * 2) Concurrent LAN TCP probe on WinBox (8291), API (8728), and API-SSL (8729)
     *    across the active /24 subnet(s) so routers are ALWAYS found even when the Wi-Fi AP
     *    drops UDP broadcasts or RouterOS disables MNDP on the client interface.
     */
    suspend fun discoverWithLanFallback(
        context: Context?,
        timeoutMs: Int = 2600,
        onStatus: suspend (String) -> Unit = {}
    ): List<DiscoveredRouter> = withContext(Dispatchers.IO) {
        val nets = NetsUtil.getLocalNetworks().filter { !it.ip.startsWith("127.") }
        val broadcasts = nets.map { it.broadcast } + listOf("255.255.255.255")
        val primaryNet = NetsUtil.getPrimaryWifiNetwork()
        val deviceInfo = NetsUtil.getDeviceIpInfo()
        val prefixes = buildList {
            nets.filter { !it.isVpn }.forEach { n ->
                add(NetsUtil.slash24Prefix(n.subnet))
            }
            if (isEmpty() && primaryNet != null) add(NetsUtil.slash24Prefix(primaryNet.subnet))
        }.distinct()

        withContext(Dispatchers.Main) {
            val label = if (prefixes.isNotEmpty()) {
                prefixes.joinToString(", ") { "${it}0/24" }
            } else {
                "broadcast UDP"
            }
            onStatus("Écoute MNDP (UDP 5678) + scan LAN $label…")
        }

        val mergedByIp = ConcurrentHashMap<String, DiscoveredRouter>()

        coroutineScope {
            val mndpJob = async {
                discover(broadcastAddresses = broadcasts, timeoutMs = timeoutMs, context = context)
            }

            // Build candidate IPs dynamically from active /24 subnet(s) and detected default gateway
            val candidates = linkedSetOf<String>()
            deviceInfo?.gatewayIp?.takeIf { it.isNotBlank() }?.let { candidates.add(it) }
            prefixes.take(2).forEach { prefix ->
                for (i in 1..254) candidates.add("$prefix$i")
            }

            val sem = Semaphore(64)
            val lanJob = async {
                val arpMap = readLocalArpMap()
                candidates.map { ip ->
                    async {
                        sem.withPermit {
                            val open = mikrotikPorts.filter { port ->
                                isTcpPortOpen(ip, port, timeoutMs = 300)
                            }
                            if (open.isNotEmpty()) {
                                val mac = arpMap[ip] ?: ""
                                val webTitle = if (isTcpPortOpen(ip, 80, 220)) fetchQuickHttpTitle(ip) else ""
                                val inferredBoard = when {
                                    webTitle.contains("RouterOS", ignoreCase = true) -> "RouterOS WebFig"
                                    8291 in open && 8728 in open -> "WinBox + API"
                                    8291 in open -> "WinBox ouvert"
                                    8728 in open -> "API ouverte"
                                    else -> "API-SSL ouverte"
                                }
                                val label = when {
                                    webTitle.contains("MikroTik", ignoreCase = true) -> webTitle.take(28)
                                    else -> "MikroTik ($ip)"
                                }
                                DiscoveredRouter(
                                    ip = ip,
                                    mac = mac,
                                    identity = label,
                                    version = if (8728 in open) "API OK" else "LAN",
                                    boardName = inferredBoard,
                                    interfaceName = primaryNet?.interfaceName ?: "wlan0",
                                    source = "LAN (${open.joinToString("/")})",
                                    openPorts = open
                                )
                            } else {
                                null
                            }
                        }
                    }
                }.awaitAll().filterNotNull()
            }

            val mndpFound = runCatching { mndpJob.await() }.getOrDefault(emptyList())
            val lanFound = runCatching { lanJob.await() }.getOrDefault(emptyList())

            for (r in lanFound) {
                mergedByIp[r.ip] = r
            }
            for (r in mndpFound) {
                val existing = mergedByIp[r.ip]
                if (existing != null) {
                    mergedByIp[r.ip] = r.copy(
                        mac = r.mac.ifEmpty { existing.mac },
                        openPorts = existing.openPorts,
                        source = if (existing.openPorts.isNotEmpty()) "MNDP + ${existing.openPorts.joinToString("/")}" else "MNDP"
                    )
                } else {
                    mergedByIp[r.ip] = r
                }
            }
        }

        mergedByIp.values.sortedWith(
            compareBy<DiscoveredRouter> { if (it.source.startsWith("MNDP")) 0 else 1 }
                .thenBy { ipSortKey(it.ip) }
        )
    }

    private fun isTcpPortOpen(ip: String, port: Int, timeoutMs: Int): Boolean {
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
            }
            true
        } catch (_: Exception) {
            false
        }
    }

    private fun fetchQuickHttpTitle(ip: String): String {
        return runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, 80), 300)
                socket.soTimeout = 350
                val out = socket.getOutputStream()
                out.write("GET / HTTP/1.0\r\nHost: $ip\r\n\r\n".toByteArray(Charsets.US_ASCII))
                out.flush()
                val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.UTF_8))
                val buf = CharArray(1024)
                val n = reader.read(buf)
                if (n <= 0) return ""
                val body = String(buf, 0, n)
                val match = Regex("<title[^>]*>([^<]+)</title>", RegexOption.IGNORE_CASE).find(body)
                match?.groupValues?.get(1)?.trim() ?: ""
            }
        }.getOrDefault("")
    }

    private fun readLocalArpMap(): Map<String, String> {
        val map = mutableMapOf<String, String>()
        runCatching {
            val file = java.io.File("/proc/net/arp")
            if (file.canRead()) {
                file.useLines { lines ->
                    lines.drop(1).forEach { line ->
                        val parts = line.trim().split(Regex("\\s+"))
                        if (parts.size >= 4) {
                            val ip = parts[0]
                            val mac = parts[3].uppercase(Locale.ROOT)
                            if (mac != "00:00:00:00:00:00" && mac.length == 17) {
                                map[ip] = mac
                            }
                        }
                    }
                }
            }
        }
        return map
    }

    private fun ipSortKey(ip: String): Long {
        val p = ip.split(".").mapNotNull { it.toLongOrNull() }
        if (p.size != 4) return Long.MAX_VALUE
        return (p[0] shl 24) or (p[1] shl 16) or (p[2] shl 8) or p[3]
    }

    /**
     * Parses official MikroTik MNDP TLV frames:
     * Header (4 bytes): 2-byte header + 2-byte sequence number.
     * TLVs: 1=MAC, 5=Identity, 7=Version, 8=Platform, 10=Uptime (LE uint32),
     *       12=Board, 16=InterfaceName, 17=IPv4Address.
     */
    private fun parseMndpPacket(data: ByteArray, length: Int, senderIp: String): DiscoveredRouter? {
        var mac = ""
        var identity = ""
        var version = ""
        var platform = ""
        var board = ""
        var iface = ""
        var ipv4FromTlv = ""

        var idx = if (length > 4) 4 else 0

        while (idx + 4 <= length) {
            val type = ((data[idx].toInt() and 0xFF) shl 8) or (data[idx + 1].toInt() and 0xFF)
            val tLen = ((data[idx + 2].toInt() and 0xFF) shl 8) or (data[idx + 3].toInt() and 0xFF)
            idx += 4
            if (tLen < 0 || idx + tLen > length) break

            when (type) {
                1 -> { // MAC address (6 bytes)
                    if (tLen == 6) {
                        mac = String.format(
                            Locale.ROOT,
                            "%02X:%02X:%02X:%02X:%02X:%02X",
                            data[idx].toInt() and 0xFF,
                            data[idx + 1].toInt() and 0xFF,
                            data[idx + 2].toInt() and 0xFF,
                            data[idx + 3].toInt() and 0xFF,
                            data[idx + 4].toInt() and 0xFF,
                            data[idx + 5].toInt() and 0xFF
                        )
                    }
                }
                5 -> identity = String(data, idx, tLen, Charsets.UTF_8).trim('\u0000', ' ')
                7 -> version = String(data, idx, tLen, Charsets.UTF_8).trim('\u0000', ' ')
                8 -> platform = String(data, idx, tLen, Charsets.UTF_8).trim('\u0000', ' ')
                12 -> board = String(data, idx, tLen, Charsets.UTF_8).trim('\u0000', ' ')
                16 -> iface = String(data, idx, tLen, Charsets.UTF_8).trim('\u0000', ' ')
                17 -> { // IPv4 address (4 bytes)
                    if (tLen == 4) {
                        ipv4FromTlv = "${data[idx].toInt() and 0xFF}.${data[idx + 1].toInt() and 0xFF}.${data[idx + 2].toInt() and 0xFF}.${data[idx + 3].toInt() and 0xFF}"
                    }
                }
            }
            idx += tLen
        }

        val finalIp = senderIp.takeIf { it.isNotBlank() && it != "0.0.0.0" } ?: ipv4FromTlv
        val finalBoard = board.ifBlank { platform }
        if (identity.isNotEmpty() || mac.isNotEmpty() || finalBoard.isNotEmpty()) {
            return DiscoveredRouter(
                ip = finalIp,
                mac = mac,
                identity = identity.ifEmpty { "MikroTik" },
                version = version,
                boardName = finalBoard,
                interfaceName = iface,
                source = "MNDP"
            )
        }
        return null
    }
}
