package com.example.network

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
import java.net.NetworkInterface
import java.net.Socket
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

object NetworkScanner {
    val DEFAULT_PORTS = listOf(21, 22, 23, 53, 80, 139, 443, 445, 5000, 7000, 8080, 8291, 8728, 8729, 62078)

    fun friendlyPortLabel(port: Int): String = when (port) {
        21 -> "21 (FTP)"
        22 -> "22 (SSH)"
        23 -> "23 (Telnet)"
        53 -> "53 (DNS)"
        80 -> "80 (HTTP web)"
        139 -> "139 (partage Windows)"
        443 -> "443 (HTTPS web)"
        445 -> "445 (partage de fichiers)"
        5000 -> "5000 (AirPlay / UPnP)"
        7000 -> "7000 (AirPlay)"
        8080 -> "8080 (HTTP alt)"
        8291 -> "8291 (WinBox)"
        8728 -> "8728 (API MikroTik)"
        8729 -> "8729 (API-SSL)"
        62078 -> "62078 (sync iPhone/iPad)"
        else -> port.toString()
    }

    fun detectLocalSubnetPrefix(): String {
        val ip = detectLocalIpv4() ?: return "192.168.1"
        return ip.substringBeforeLast(".")
    }

    fun detectLocalIpv4(): String? = runCatching {
        NetworkInterface.getNetworkInterfaces()?.toList()
            ?.filter { it.isUp && !it.isLoopback }
            ?.sortedByDescending {
                when {
                    it.name.startsWith("wlan") -> 3
                    it.name.startsWith("eth") -> 2
                    it.name.startsWith("zt") || it.name.startsWith("tun") || it.name.startsWith("tail") -> 1
                    else -> 0
                }
            }
            ?.flatMap { it.inetAddresses.toList() }
            ?.firstOrNull { !it.isLoopbackAddress && it.hostAddress?.contains(':') == false }
            ?.hostAddress
    }.getOrNull()

    fun expandRange(startIp: String, endIp: String, maxHosts: Int = 1024): List<String> {
        val start = ipToLong(startIp) ?: return emptyList()
        val end = ipToLong(endIp) ?: return emptyList()
        val low = minOf(start, end)
        val high = maxOf(start, end)
        val count = (high - low + 1).coerceAtMost(maxHosts.toLong()).toInt()
        return List(count) { i -> longToIp(low + i) }
    }

    suspend fun scanRange(
        ips: List<String>,
        ports: List<Int> = DEFAULT_PORTS,
        apiOnly: Boolean = false,
        onProgress: (done: Int, total: Int, found: ScannedHost?) -> Unit,
    ): List<ScannedHost> = withContext(Dispatchers.IO) {
        val targetPorts = if (apiOnly) listOf(8728, 8291, 80, 443) else ports
        val sem = Semaphore(28)
        val results = java.util.Collections.synchronizedList(mutableListOf<ScannedHost>())
        val doneCount = java.util.concurrent.atomic.AtomicInteger(0)

        coroutineScope {
            ips.map { ip ->
                async {
                    sem.withPermit {
                        val host = probeHost(ip, targetPorts)
                        if (host != null) results.add(host)
                        val done = doneCount.incrementAndGet()
                        onProgress(done, ips.size, host)
                    }
                }
            }.awaitAll()
        }
        results.sortedBy { ipToLong(it.ip) ?: 0L }
    }

    /**
     * Listens for MikroTik Neighbor Discovery Protocol (MNDP) UDP broadcasts on port 5678.
     */
    suspend fun discoverMndp(durationMs: Long = 8000L): List<ScannedHost> = withContext(Dispatchers.IO) {
        val found = linkedMapOf<String, ScannedHost>()
        var sock: DatagramSocket? = null
        try {
            sock = DatagramSocket(null).apply {
                reuseAddress = true
                broadcast = true
                soTimeout = 700
                bind(InetSocketAddress(5678))
            }
            // Send MNDP trigger packet to broadcast address
            val trigger = byteArrayOf(0, 0, 0, 0)
            runCatching {
                sock.send(DatagramPacket(trigger, trigger.size, InetAddress.getByName("255.255.255.255"), 5678))
            }
            val buf = ByteArray(2048)
            val deadline = System.currentTimeMillis() + durationMs
            while (System.currentTimeMillis() < deadline) {
                val pkt = DatagramPacket(buf, buf.size)
                try {
                    sock.receive(pkt)
                    val parsed = parseMndpPacket(pkt.data, pkt.length, pkt.address.hostAddress.orEmpty())
                    if (parsed != null) {
                        val key = parsed.macAddress.ifBlank { parsed.ip }
                        found[key] = parsed
                    }
                } catch (_: Exception) {
                    // Timeout slice, continue listening
                }
            }
        } catch (_: Exception) {
            // Port may be busy or multicast blocked
        } finally {
            runCatching { sock?.close() }
        }
        found.values.toList()
    }

    private fun parseMndpPacket(data: ByteArray, length: Int, senderIp: String): ScannedHost? {
        if (length < 8) return null
        val bb = ByteBuffer.wrap(data, 4, length - 4).order(ByteOrder.BIG_ENDIAN)
        var mac = ""
        var identity = ""
        var version = ""
        var board = ""
        var ip = senderIp
        while (bb.remaining() >= 4) {
            val type = bb.short.toInt() and 0xFFFF
            val len = bb.short.toInt() and 0xFFFF
            if (len < 0 || bb.remaining() < len) break
            val valBytes = ByteArray(len)
            bb.get(valBytes)
            when (type) {
                1 -> if (len == 6) mac = valBytes.joinToString(":") { "%02X".format(it) }
                5 -> identity = String(valBytes, Charsets.UTF_8)
                7 -> version = String(valBytes, Charsets.UTF_8)
                12 -> board = String(valBytes, Charsets.UTF_8)
                17 -> if (len == 4) ip = valBytes.joinToString(".") { (it.toInt() and 0xFF).toString() }
            }
        }
        if (identity.isEmpty() && mac.isEmpty() && board.isEmpty()) return null
        return ScannedHost(
            ip = ip,
            pingOk = true,
            latencyMs = 1,
            openPorts = listOf(8291, 8728),
            hostname = identity,
            macAddress = mac,
            vendor = "MikroTik",
            vendorHintSource = "MNDP",
            osGuess = "RouterOS $version".trim(),
            mikrotikIdentity = identity,
            mikrotikVersion = version,
            mikrotikBoard = board,
            isMikroTik = true,
        )
    }

    private fun probeHost(ip: String, ports: List<Int>): ScannedHost? {
        val start = System.currentTimeMillis()
        val addr = runCatching { InetAddress.getByName(ip) }.getOrNull() ?: return null
        val reachable = runCatching { addr.isReachable(380) }.getOrDefault(false)
        val latency = if (reachable) (System.currentTimeMillis() - start).toInt().coerceAtLeast(1) else null

        val open = mutableListOf<Int>()
        for (p in ports) {
            if (isTcpOpen(ip, p, 260)) open.add(p)
        }
        if (!reachable && open.isEmpty()) return null

        val isMt = open.contains(8291) || open.contains(8728) || open.contains(8729)
        val title = if (open.contains(80)) grabHttpTitle(ip, 80) else ""
        val hostName = runCatching {
            val ch = addr.canonicalHostName
            if (ch != ip) ch else ""
        }.getOrDefault("")
        val (vendor, src) = inferVendor(open, title, isMt)
        val os = inferOs(open, isMt)

        return ScannedHost(
            ip = ip,
            pingOk = reachable,
            latencyMs = latency,
            openPorts = open,
            hostname = hostName,
            macAddress = "Non disponible (ARP bloqué par Android)",
            vendor = vendor,
            vendorHintSource = src,
            osGuess = os,
            httpTitle = title,
            isMikroTik = isMt,
        )
    }

    private fun isTcpOpen(ip: String, port: Int, timeoutMs: Int): Boolean = runCatching {
        Socket().use { s ->
            s.connect(InetSocketAddress(ip, port), timeoutMs)
            true
        }
    }.getOrDefault(false)

    suspend fun pingHostDetailed(
        target: String,
        count: Int = 4,
        onSample: (PingSample) -> Unit,
    ): List<PingSample> = withContext(Dispatchers.IO) {
        val clean = target.trim()
        val safeCount = count.coerceIn(1, 20)
        val out = mutableListOf<PingSample>()
        val probePorts = listOf(80, 443, 8291, 8728, 53, 22)

        for (seq in 1..safeCount) {
            val addr = runCatching { InetAddress.getByName(clean) }.getOrNull()
            if (addr == null) {
                val err = PingSample(seq, clean, false, null, "DNS", "Hôte introuvable ou adresse invalide")
                out.add(err)
                onSample(err)
                break
            }
            val resolvedIp = addr.hostAddress ?: clean
            val t0 = System.currentTimeMillis()
            val icmpOk = runCatching { addr.isReachable(1200) }.getOrDefault(false)
            val sample = if (icmpOk) {
                val ms = (System.currentTimeMillis() - t0).toInt().coerceAtLeast(1)
                PingSample(seq, resolvedIp, true, ms, "ICMP", "Réponse de $resolvedIp")
            } else {
                var tcpPort: Int? = null
                val t1 = System.currentTimeMillis()
                for (p in probePorts) {
                    if (isTcpOpen(resolvedIp, p, 450)) {
                        tcpPort = p
                        break
                    }
                }
                if (tcpPort != null) {
                    val ms = (System.currentTimeMillis() - t1).toInt().coerceAtLeast(1)
                    PingSample(seq, resolvedIp, true, ms, "TCP:$tcpPort", "ICMP bloqué — joint sur port ${friendlyPortLabel(tcpPort)}")
                } else {
                    PingSample(seq, resolvedIp, false, null, "TIMEOUT", "Aucune réponse (ICMP + ports courants)")
                }
            }
            out.add(sample)
            onSample(sample)
            if (seq < safeCount) kotlinx.coroutines.delay(450L)
        }
        out
    }

    private fun grabHttpTitle(ip: String, port: Int): String = runCatching {
        Socket().use { s ->
            s.soTimeout = 450
            s.connect(InetSocketAddress(ip, port), 450)
            s.getOutputStream().write("GET / HTTP/1.0\r\nHost: $ip\r\n\r\n".toByteArray())
            val reader = BufferedReader(InputStreamReader(s.getInputStream()))
            val text = buildString {
                var lines = 0
                while (lines < 35) {
                    val l = reader.readLine() ?: break
                    append(l).append('\n')
                    lines++
                }
            }
            val titleMatch = Regex("<title>(.*?)</title>", setOf(RegexOption.IGNORE_CASE, RegexOption.DOT_MATCHES_ALL))
                .find(text)?.groupValues?.get(1)?.trim().orEmpty()
            val serverMatch = Regex("(?im)^Server:\\s*(.+)$").find(text)?.groupValues?.get(1)?.trim().orEmpty()
            (titleMatch.ifBlank { serverMatch }).take(60)
        }
    }.getOrDefault("")

    private fun inferVendor(open: List<Int>, httpTitle: String, isMt: Boolean): Pair<String, String> {
        val low = httpTitle.lowercase(Locale.US)
        return when {
            isMt || low.contains("routeros") || low.contains("mikrotik") -> "MikroTik" to "déduit des ports"
            low.contains("ubnt") || low.contains("unifi") || low.contains("airmax") -> "Ubiquiti" to "annoncé HTTP"
            low.contains("grandstream") || low.contains("gwn") -> "Grandstream" to "annoncé HTTP"
            low.contains("tp-link") || low.contains("tplink") -> "TP-Link" to "annoncé HTTP"
            low.contains("cudy") -> "Cudy" to "annoncé HTTP"
            low.contains("tenda") -> "Tenda" to "annoncé HTTP"
            low.contains("wavlink") -> "Wavlink" to "annoncé HTTP"
            low.contains("comfast") -> "Comfast" to "annoncé HTTP"
            open.contains(62078) || (open.contains(5000) && open.contains(7000)) -> "Apple" to "déduit des ports"
            open.contains(139) || open.contains(445) -> "Microsoft / Samba" to "déduit des ports"
            else -> "Inconnu" to ""
        }
    }

    private fun inferOs(open: List<Int>, isMt: Boolean): String = when {
        isMt -> "RouterOS (estimé)"
        open.contains(62078) -> "iOS / iPadOS (estimé)"
        open.contains(5000) && open.contains(7000) -> "macOS (estimé)"
        open.contains(139) || open.contains(445) -> "Windows / SMB (estimé)"
        open.contains(22) && !open.contains(445) -> "Linux / Embarqué (estimé)"
        else -> "Non déterminé"
    }

    fun exportCsv(hosts: List<ScannedHost>): String = buildString {
        appendLine("IP;Ping;Latence_ms;Fabricant;Source_Fabricant;OS_Estime;Nom;Ports;Info_HTTP")
        for (h in hosts) {
            val ports = h.openPorts.joinToString(" | ") { friendlyPortLabel(it) }
            appendLine("${h.ip};${if (h.pingOk) "OK" else "TCP"};${h.latencyMs ?: ""};${h.vendor};${h.vendorHintSource};${h.osGuess};${h.hostname};$ports;${h.httpTitle.replace(";", ",")}")
        }
    }

    fun exportTxt(hosts: List<ScannedHost>): String = buildString {
        appendLine("AfroWebServ — Export Scanner IP (${hosts.size} appareils)")
        appendLine("==========================================================")
        for (h in hosts) {
            appendLine("${h.ip}  [${if (h.pingOk) "PING ${h.latencyMs}ms" else "TCP ONLY"}]  ${h.vendor}  ${h.osGuess}")
            if (h.openPorts.isNotEmpty()) appendLine("   Ports : ${h.openPorts.joinToString(" · ") { friendlyPortLabel(it) }}")
            if (h.hostname.isNotBlank()) appendLine("   Nom   : ${h.hostname}")
        }
    }

    fun exportXml(hosts: List<ScannedHost>): String = buildString {
        appendLine("""<?xml version="1.0" encoding="UTF-8"?>""")
        appendLine("<scan app=\"AfroWebServ\" count=\"${hosts.size}\">")
        for (h in hosts) {
            appendLine("  <host ip=\"${h.ip}\" ping=\"${h.pingOk}\" latencyMs=\"${h.latencyMs ?: ""}\" vendor=\"${xmlEsc(h.vendor)}\" os=\"${xmlEsc(h.osGuess)}\">")
            appendLine("    <hostname>${xmlEsc(h.hostname)}</hostname>")
            appendLine("    <ports>${h.openPorts.joinToString(",")}</ports>")
            appendLine("  </host>")
        }
        appendLine("</scan>")
    }

    private fun xmlEsc(s: String) =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun ipToLong(ip: String): Long? {
        val parts = ip.trim().split(".")
        if (parts.size != 4) return null
        var res = 0L
        for (p in parts) {
            val n = p.toIntOrNull() ?: return null
            if (n !in 0..255) return null
            res = (res shl 8) + n
        }
        return res
    }

    private fun longToIp(v: Long): String =
        "${(v shr 24) and 0xFF}.${(v shr 16) and 0xFF}.${(v shr 8) and 0xFF}.${v and 0xFF}"
}
