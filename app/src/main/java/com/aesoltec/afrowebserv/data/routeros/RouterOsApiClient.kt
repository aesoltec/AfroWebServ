package com.aesoltec.afrowebserv.data.routeros

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.util.Locale

data class SystemResource(
    val identity: String = "MikroTik",
    val platform: String = "",
    val boardName: String = "",
    val version: String = "",
    val uptime: String = "",
    val cpuLoad: Int = 0,
    val cpuCount: Int = 1,
    val cpuFrequencyMhz: Int = 0,
    val architectureName: String = "",
    val freeMemoryBytes: Long = 0L,
    val totalMemoryBytes: Long = 0L,
    val freeMemory: String = "",
    val totalMemory: String = ""
) {
    val memoryUsedBytes: Long
        get() = (totalMemoryBytes - freeMemoryBytes).coerceAtLeast(0L)

    val memoryUsedPercent: Int
        get() = if (totalMemoryBytes > 0) {
            (((totalMemoryBytes - freeMemoryBytes).toDouble() / totalMemoryBytes) * 100).toInt().coerceIn(0, 100)
        } else 0
}

data class InterfaceTrafficSample(
    val name: String = "",
    val type: String = "",
    val running: Boolean = false,
    val disabled: Boolean = false,
    val rxBitsPerSecond: Long = 0L,
    val txBitsPerSecond: Long = 0L,
    val rxPacketsPerSecond: Long = 0L,
    val txPacketsPerSecond: Long = 0L,
    val rxTotalBytes: Long = 0L,
    val txTotalBytes: Long = 0L
)

data class RouterPingSample(
    val seq: Int = 0,
    val host: String = "",
    val timeMs: Double? = null,
    val ttl: Int = 0,
    val status: String = ""
)

data class HealthPollSnapshot(
    val reachable: Boolean = false,
    val apiLatencyMs: Long = 0L,
    val systemResource: SystemResource = SystemResource(),
    val interfaces: List<InterfaceTrafficSample> = emptyList(),
    val monitoredInterface: InterfaceTrafficSample? = null,
    val errorMessage: String? = null
)

data class HotspotServerInfo(
    val name: String = "",
    val interfaceName: String = "",
    val profile: String = "",
    val disabled: Boolean = false
)

data class RouterTelemetry(
    val reachable: Boolean = false,
    val latencyMs: Long = 0L,
    val systemResource: SystemResource = SystemResource(),
    val hotspotServers: List<HotspotServerInfo> = emptyList(),
    val activeHotspotCount: Int = 0,
    val hotspotHostCount: Int = 0,
    val totalVouchersCount: Int = 0,
    val dhcpLeaseCount: Int = 0,
    val pppActiveCount: Int = 0,
    val profiles: List<String> = listOf("default"),
    val errorMessage: String? = null
)

data class HotspotActiveUser(
    val id: String = "",
    val user: String = "",
    val address: String = "",
    val macAddress: String = "",
    val uptime: String = "",
    val bytesIn: String = "",
    val bytesOut: String = ""
)

data class HotspotUser(
    val id: String = "",
    val name: String = "",
    val profile: String = "",
    val uptimeLimit: String = "",
    val comment: String = "",
    val disabled: Boolean = false
)

data class DhcpLease(
    val id: String = "",
    val address: String = "",
    val macAddress: String = "",
    val hostName: String = "",
    val status: String = ""
)

data class PppSecretItem(
    val id: String = "",
    val name: String = "",
    val profile: String = "",
    val service: String = "pppoe",
    val disabled: Boolean = false,
    val comment: String = ""
)

data class PppActiveItem(
    val id: String = "",
    val name: String = "",
    val address: String = "",
    val uptime: String = "",
    val callerId: String = ""
)

class RouterOsApiClient(
    private val host: String,
    private val port: Int = 8728,
    private val timeoutMs: Int = 3500
) {
    private var socket: Socket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    var lastConnectLatencyMs: Long = 0L
        private set

    suspend fun connectAndLogin(user: String, pass: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val t0 = System.currentTimeMillis()
            val s = Socket()
            s.connect(InetSocketAddress(host, port), timeoutMs)
            lastConnectLatencyMs = System.currentTimeMillis() - t0
            s.soTimeout = timeoutMs
            socket = s
            input = DataInputStream(s.getInputStream())
            output = DataOutputStream(s.getOutputStream())

            writeSentence(listOf("/login", "=name=$user", "=password=$pass"))
            val reply = readSentence()

            if (reply.contains("!done")) {
                val ret = reply.firstOrNull { it.startsWith("=ret=") }?.removePrefix("=ret=")
                if (ret != null && ret.length == 32) {
                    val md5 = MessageDigest.getInstance("MD5")
                    md5.update(0.toByte())
                    md5.update(pass.toByteArray(Charsets.UTF_8))
                    md5.update(hexStringToByteArray(ret))
                    val chalResponse = "00" + bytesToHex(md5.digest())

                    writeSentence(listOf("/login", "=name=$user", "=response=$chalResponse"))
                    val authReply = readSentence()
                    return@withContext authReply.contains("!done")
                }
                return@withContext true
            }
            false
        } catch (_: Exception) {
            close()
            false
        }
    }

    suspend fun fetchFullTelemetry(user: String, pass: String): RouterTelemetry = withContext(Dispatchers.IO) {
        val ok = connectAndLogin(user, pass)
        if (!ok) {
            close()
            return@withContext RouterTelemetry(
                reachable = false,
                errorMessage = "Routeur $host:$port injoignable ou identifiants API refusés"
            )
        }
        try {
            val res = getSystemResource()
            val servers = getHotspotServers()
            val activeCount = countItems("/ip/hotspot/active/print")
            val hostCount = countItems("/ip/hotspot/host/print")
            val userCount = countItems("/ip/hotspot/user/print")
            val leaseCount = countItems("/ip/dhcp-server/lease/print")
            val pppCount = countItems("/ppp/active/print")
            val profiles = getHotspotProfileNames()

            RouterTelemetry(
                reachable = true,
                latencyMs = lastConnectLatencyMs,
                systemResource = res,
                hotspotServers = servers,
                activeHotspotCount = activeCount,
                hotspotHostCount = hostCount,
                totalVouchersCount = userCount,
                dhcpLeaseCount = leaseCount,
                pppActiveCount = pppCount,
                profiles = profiles.ifEmpty { listOf("default") }
            )
        } catch (e: Exception) {
            RouterTelemetry(
                reachable = false,
                errorMessage = e.message ?: "Erreur de lecture RouterOS"
            )
        } finally {
            close()
        }
    }

    suspend fun getSystemIdentity(): String = withContext(Dispatchers.IO) {
        try {
            writeSentence(listOf("/system/identity/print"))
            val replies = readAllSentences()
            for (s in replies) {
                val map = parseSentenceMap(s)
                if (map.containsKey("name")) return@withContext map["name"] ?: "MikroTik"
            }
        } catch (_: Exception) { }
        "MikroTik"
    }

    suspend fun getSystemResource(): SystemResource = withContext(Dispatchers.IO) {
        val out = mutableMapOf<String, String>()
        val identity = getSystemIdentity()
        try {
            writeSentence(listOf("/system/resource/print"))
            val replies = readAllSentences()
            for (sentence in replies) {
                for (word in sentence) {
                    if (word.startsWith("=")) {
                        val parts = word.substring(1).split("=", limit = 2)
                        if (parts.size == 2) out[parts[0]] = parts[1]
                    }
                }
            }
        } catch (_: Exception) { }
        val freeMem = out["free-memory"]?.toLongOrNull() ?: 0L
        val totalMem = out["total-memory"]?.toLongOrNull() ?: 0L
        SystemResource(
            identity = identity,
            platform = out["platform"] ?: "MikroTik",
            boardName = out["board-name"] ?: out["model"] ?: "RouterBOARD",
            version = out["version"] ?: "RouterOS",
            uptime = out["uptime"] ?: "Inconnu",
            cpuLoad = out["cpu-load"]?.toIntOrNull() ?: 0,
            cpuCount = out["cpu-count"]?.toIntOrNull() ?: 1,
            cpuFrequencyMhz = out["cpu-frequency"]?.toIntOrNull() ?: 0,
            architectureName = out["architecture-name"] ?: "",
            freeMemoryBytes = freeMem,
            totalMemoryBytes = totalMem,
            freeMemory = formatBytes(freeMem),
            totalMemory = formatBytes(totalMem)
        )
    }

    suspend fun getInterfaces(): List<String> = withContext(Dispatchers.IO) {
        val list = mutableListOf<String>()
        try {
            writeSentence(listOf("/interface/print"))
            val replies = readAllSentences()
            for (s in replies) {
                if (s.contains("!re")) {
                    val name = parseSentenceMap(s)["name"]
                    if (!name.isNullOrEmpty()) list.add(name)
                }
            }
        } catch (_: Exception) { }
        list
    }

    suspend fun getInterfaceDetails(): List<InterfaceTrafficSample> = withContext(Dispatchers.IO) {
        val list = mutableListOf<InterfaceTrafficSample>()
        try {
            writeSentence(listOf("/interface/print"))
            val replies = readAllSentences()
            for (s in replies) {
                if (s.contains("!re")) {
                    val map = parseSentenceMap(s)
                    val name = map["name"] ?: continue
                    list.add(
                        InterfaceTrafficSample(
                            name = name,
                            type = map["type"] ?: "",
                            running = map["running"] == "true",
                            disabled = map["disabled"] == "true",
                            rxTotalBytes = map["rx-byte"]?.toLongOrNull() ?: 0L,
                            txTotalBytes = map["tx-byte"]?.toLongOrNull() ?: 0L
                        )
                    )
                }
            }
        } catch (_: Exception) { }
        list
    }

    suspend fun monitorInterfaceTraffic(interfaceName: String): InterfaceTrafficSample? = withContext(Dispatchers.IO) {
        try {
            writeSentence(listOf("/interface/monitor-traffic", "=interface=$interfaceName", "=once="))
            val replies = readAllSentences()
            for (s in replies) {
                if (s.contains("!re")) {
                    val map = parseSentenceMap(s)
                    return@withContext InterfaceTrafficSample(
                        name = interfaceName,
                        running = true,
                        rxBitsPerSecond = map["rx-bits-per-second"]?.toLongOrNull() ?: 0L,
                        txBitsPerSecond = map["tx-bits-per-second"]?.toLongOrNull() ?: 0L,
                        rxPacketsPerSecond = map["rx-packets-per-second"]?.toLongOrNull() ?: 0L,
                        txPacketsPerSecond = map["tx-packets-per-second"]?.toLongOrNull() ?: 0L
                    )
                }
            }
        } catch (_: Exception) { }
        null
    }

    suspend fun runRouterPing(target: String, count: Int = 4): List<RouterPingSample> = withContext(Dispatchers.IO) {
        val list = mutableListOf<RouterPingSample>()
        try {
            socket?.soTimeout = (count.coerceIn(1, 10) * 1500) + 2500
            writeSentence(listOf("/ping", "=address=$target", "=count=${count.coerceIn(1, 10)}"))
            val replies = readAllSentences()
            for (s in replies) {
                if (s.contains("!re")) {
                    val map = parseSentenceMap(s)
                    val timeRaw = map["time"] ?: ""
                    val parsedMs = parseRouterOsTimeMs(timeRaw)
                    list.add(
                        RouterPingSample(
                            seq = map["seq"]?.toIntOrNull() ?: list.size,
                            host = map["host"] ?: target,
                            timeMs = parsedMs,
                            ttl = map["ttl"]?.toIntOrNull() ?: 0,
                            status = map["status"] ?: if (parsedMs != null) "OK" else "timeout"
                        )
                    )
                }
            }
        } catch (_: Exception) { }
        list
    }

    suspend fun pollHealthSnapshot(
        user: String,
        pass: String,
        preferredInterface: String? = null
    ): HealthPollSnapshot = withContext(Dispatchers.IO) {
        val ok = connectAndLogin(user, pass)
        if (!ok) {
            close()
            return@withContext HealthPollSnapshot(
                reachable = false,
                errorMessage = "Impossible de joindre l'API MikroTik sur $host:$port"
            )
        }
        try {
            val res = getSystemResource()
            val ifaces = getInterfaceDetails()
            val targetName = preferredInterface?.takeIf { pref -> ifaces.any { it.name == pref } }
                ?: ifaces.firstOrNull { it.running && !it.disabled }?.name
                ?: ifaces.firstOrNull()?.name
            val live = if (targetName != null) monitorInterfaceTraffic(targetName) else null
            val merged = ifaces.map { item ->
                if (live != null && item.name == live.name) {
                    item.copy(
                        rxBitsPerSecond = live.rxBitsPerSecond,
                        txBitsPerSecond = live.txBitsPerSecond,
                        rxPacketsPerSecond = live.rxPacketsPerSecond,
                        txPacketsPerSecond = live.txPacketsPerSecond
                    )
                } else item
            }
            HealthPollSnapshot(
                reachable = true,
                apiLatencyMs = lastConnectLatencyMs,
                systemResource = res,
                interfaces = merged,
                monitoredInterface = merged.firstOrNull { it.name == targetName } ?: live
            )
        } catch (e: Exception) {
            HealthPollSnapshot(
                reachable = false,
                errorMessage = e.message ?: "Erreur lors du relevé de santé"
            )
        } finally {
            close()
        }
    }

    private fun parseRouterOsTimeMs(raw: String): Double? {
        if (raw.isBlank()) return null
        val trimmed = raw.trim().lowercase(Locale.ROOT)
        return when {
            trimmed.endsWith("us") -> trimmed.removeSuffix("us").toDoubleOrNull()?.div(1000.0)
            trimmed.endsWith("ms") -> trimmed.removeSuffix("ms").toDoubleOrNull()
            trimmed.endsWith("s") -> trimmed.removeSuffix("s").toDoubleOrNull()?.times(1000.0)
            else -> trimmed.toDoubleOrNull()
        }
    }

    suspend fun getHotspotServers(): List<HotspotServerInfo> = withContext(Dispatchers.IO) {
        val list = mutableListOf<HotspotServerInfo>()
        try {
            writeSentence(listOf("/ip/hotspot/print"))
            val replies = readAllSentences()
            for (s in replies) {
                if (s.contains("!re")) {
                    val map = parseSentenceMap(s)
                    list.add(
                        HotspotServerInfo(
                            name = map["name"] ?: "hotspot",
                            interfaceName = map["interface"] ?: "",
                            profile = map["profile"] ?: "default",
                            disabled = map["disabled"] == "true"
                        )
                    )
                }
            }
        } catch (_: Exception) { }
        list
    }

    suspend fun getHotspotProfileNames(): List<String> = withContext(Dispatchers.IO) {
        val list = mutableListOf<String>()
        try {
            writeSentence(listOf("/ip/hotspot/user/profile/print"))
            val replies = readAllSentences()
            for (s in replies) {
                if (s.contains("!re")) {
                    val name = parseSentenceMap(s)["name"]
                    if (!name.isNullOrEmpty()) list.add(name)
                }
            }
        } catch (_: Exception) { }
        list
    }

    private fun countItems(command: String): Int {
        return try {
            writeSentence(listOf(command, "=count-only="))
            val replies = readAllSentences()
            for (s in replies) {
                val ret = s.firstOrNull { it.startsWith("=ret=") }?.removePrefix("=ret=")
                if (ret != null) return ret.toIntOrNull() ?: 0
            }
            replies.count { it.contains("!re") }
        } catch (_: Exception) {
            0
        }
    }

    suspend fun getActiveUsers(): List<HotspotActiveUser> = withContext(Dispatchers.IO) {
        val list = mutableListOf<HotspotActiveUser>()
        try {
            writeSentence(listOf("/ip/hotspot/active/print"))
            val replies = readAllSentences()
            for (sentence in replies) {
                if (sentence.contains("!re")) {
                    val map = parseSentenceMap(sentence)
                    list.add(
                        HotspotActiveUser(
                            id = map[".id"] ?: "",
                            user = map["user"] ?: "Anonyme",
                            address = map["address"] ?: "",
                            macAddress = map["mac-address"] ?: "",
                            uptime = map["uptime"] ?: "",
                            bytesIn = formatBytes(map["bytes-in"]?.toLongOrNull() ?: 0L),
                            bytesOut = formatBytes(map["bytes-out"]?.toLongOrNull() ?: 0L)
                        )
                    )
                }
            }
        } catch (_: Exception) { }
        list
    }

    suspend fun getHotspotUsers(): List<HotspotUser> = withContext(Dispatchers.IO) {
        val list = mutableListOf<HotspotUser>()
        try {
            writeSentence(listOf("/ip/hotspot/user/print"))
            val replies = readAllSentences()
            for (sentence in replies) {
                if (sentence.contains("!re")) {
                    val map = parseSentenceMap(sentence)
                    list.add(
                        HotspotUser(
                            id = map[".id"] ?: "",
                            name = map["name"] ?: "",
                            profile = map["profile"] ?: "default",
                            uptimeLimit = map["limit-uptime"] ?: "illimité",
                            comment = map["comment"] ?: "",
                            disabled = map["disabled"] == "true"
                        )
                    )
                }
            }
        } catch (_: Exception) { }
        list
    }

    suspend fun getDhcpLeases(): List<DhcpLease> = withContext(Dispatchers.IO) {
        val list = mutableListOf<DhcpLease>()
        try {
            writeSentence(listOf("/ip/dhcp-server/lease/print"))
            val replies = readAllSentences()
            for (sentence in replies) {
                if (sentence.contains("!re")) {
                    val map = parseSentenceMap(sentence)
                    list.add(
                        DhcpLease(
                            id = map[".id"] ?: "",
                            address = map["address"] ?: "",
                            macAddress = map["mac-address"] ?: "",
                            hostName = map["host-name"] ?: "",
                            status = map["status"] ?: "bound"
                        )
                    )
                }
            }
        } catch (_: Exception) { }
        list
    }

    suspend fun addHotspotUser(name: String, pass: String, profile: String, limitUptime: String = "", comment: String = ""): Boolean = withContext(Dispatchers.IO) {
        try {
            val cmd = mutableListOf("/ip/hotspot/user/add", "=name=$name", "=password=$pass", "=profile=$profile")
            if (limitUptime.isNotEmpty()) cmd.add("=limit-uptime=$limitUptime")
            if (comment.isNotEmpty()) cmd.add("=comment=$comment")
            writeSentence(cmd)
            val reply = readAllSentences().flatten()
            reply.contains("!done") && !reply.contains("!trap")
        } catch (_: Exception) { false }
    }

    suspend fun executeRawSentence(words: List<String>): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            writeSentence(words)
            val replies = readAllSentences()
            val trap = replies.flatten().firstOrNull { it.startsWith("=message=") }?.removePrefix("=message=")
            if (trap != null) Pair(false, trap) else Pair(true, "OK")
        } catch (e: Exception) {
            Pair(false, e.message ?: "Erreur")
        }
    }

    suspend fun removeHotspotUser(id: String): Boolean = withContext(Dispatchers.IO) {
        try {
            writeSentence(listOf("/ip/hotspot/user/remove", "=.id=$id"))
            val reply = readAllSentences().flatten()
            reply.contains("!done")
        } catch (_: Exception) { false }
    }

    suspend fun removeActiveUser(id: String): Boolean = withContext(Dispatchers.IO) {
        try {
            writeSentence(listOf("/ip/hotspot/active/remove", "=.id=$id"))
            val reply = readAllSentences().flatten()
            reply.contains("!done")
        } catch (_: Exception) { false }
    }

    suspend fun getPppSecrets(): List<PppSecretItem> = withContext(Dispatchers.IO) {
        val list = mutableListOf<PppSecretItem>()
        try {
            writeSentence(listOf("/ppp/secret/print"))
            for (s in readAllSentences()) {
                if (s.contains("!re")) {
                    val m = parseSentenceMap(s)
                    list.add(
                        PppSecretItem(
                            id = m[".id"] ?: "",
                            name = m["name"] ?: "",
                            profile = m["profile"] ?: "default",
                            service = m["service"] ?: "pppoe",
                            disabled = m["disabled"] == "true",
                            comment = m["comment"] ?: ""
                        )
                    )
                }
            }
        } catch (_: Exception) { }
        list
    }

    suspend fun getPppActive(): List<PppActiveItem> = withContext(Dispatchers.IO) {
        val list = mutableListOf<PppActiveItem>()
        try {
            writeSentence(listOf("/ppp/active/print"))
            for (s in readAllSentences()) {
                if (s.contains("!re")) {
                    val m = parseSentenceMap(s)
                    list.add(
                        PppActiveItem(
                            id = m[".id"] ?: "",
                            name = m["name"] ?: "",
                            address = m["address"] ?: "",
                            uptime = m["uptime"] ?: "",
                            callerId = m["caller-id"] ?: ""
                        )
                    )
                }
            }
        } catch (_: Exception) { }
        list
    }

    suspend fun setPppSecretDisabled(id: String, disabled: Boolean): Boolean = withContext(Dispatchers.IO) {
        try {
            writeSentence(listOf("/ppp/secret/set", "=.id=$id", "=disabled=${if (disabled) "yes" else "no"}"))
            readAllSentences().flatten().contains("!done")
        } catch (_: Exception) { false }
    }

    suspend fun removePppActive(id: String): Boolean = withContext(Dispatchers.IO) {
        try {
            writeSentence(listOf("/ppp/active/remove", "=.id=$id"))
            readAllSentences().flatten().contains("!done")
        } catch (_: Exception) { false }
    }

    fun close() {
        try { socket?.close() } catch (_: Exception) { }
        socket = null
        input = null
        output = null
    }

    private fun parseSentenceMap(sentence: List<String>): Map<String, String> {
        val map = mutableMapOf<String, String>()
        for (w in sentence) {
            if (w.startsWith("=")) {
                val parts = w.substring(1).split("=", limit = 2)
                if (parts.size == 2) map[parts[0]] = parts[1]
            }
        }
        return map
    }

    private fun writeSentence(words: List<String>) {
        val out = output ?: throw IOException("Non connecté")
        for (w in words) {
            writeWord(out, w)
        }
        out.write(0)
        out.flush()
    }

    private fun writeWord(out: OutputStream, word: String) {
        val bytes = word.toByteArray(Charsets.UTF_8)
        val len = bytes.size
        when {
            len < 0x80 -> out.write(len)
            len < 0x4000 -> {
                out.write((len shr 8) or 0x80)
                out.write(len and 0xFF)
            }
            len < 0x200000 -> {
                out.write((len shr 16) or 0xC0)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
            len < 0x10000000 -> {
                out.write((len shr 24) or 0xE0)
                out.write((len shr 16) and 0xFF)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
            else -> {
                out.write(0xF0)
                out.write((len shr 24) and 0xFF)
                out.write((len shr 16) and 0xFF)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
        out.write(bytes)
    }

    private fun readSentence(): List<String> {
        val inStream = input ?: throw IOException("Non connecté")
        val sentence = mutableListOf<String>()
        while (true) {
            val len = readLength(inStream)
            if (len == 0) break
            val b = ByteArray(len)
            var readTotal = 0
            while (readTotal < len) {
                val n = inStream.read(b, readTotal, len - readTotal)
                if (n == -1) throw IOException("Fin de flux inattendue")
                readTotal += n
            }
            sentence.add(String(b, Charsets.UTF_8))
        }
        return sentence
    }

    private fun readAllSentences(): List<List<String>> {
        val all = mutableListOf<List<String>>()
        while (true) {
            val s = readSentence()
            all.add(s)
            if (s.contains("!done") || s.contains("!trap") || s.contains("!fatal") || s.isEmpty()) break
        }
        return all
    }

    private fun readLength(inStream: InputStream): Int {
        val b1 = inStream.read()
        if (b1 == -1) return 0
        if ((b1 and 0x80) == 0) return b1
        if ((b1 and 0xC0) == 0x80) {
            val b2 = inStream.read()
            return ((b1 and 0x3F) shl 8) or b2
        }
        if ((b1 and 0xE0) == 0xC0) {
            val b2 = inStream.read()
            val b3 = inStream.read()
            return ((b1 and 0x1F) shl 16) or (b2 shl 8) or b3
        }
        if ((b1 and 0xF0) == 0xE0) {
            val b2 = inStream.read()
            val b3 = inStream.read()
            val b4 = inStream.read()
            return ((b1 and 0x0F) shl 24) or (b2 shl 16) or (b3 shl 8) or b4
        }
        val b2 = inStream.read()
        val b3 = inStream.read()
        val b4 = inStream.read()
        val b5 = inStream.read()
        return (b2 shl 24) or (b3 shl 16) or (b4 shl 8) or b5
    }

    private fun formatBytes(bytes: Long): String {
        return when {
            bytes >= 1_000_000_000L -> String.format(Locale.ROOT, "%.1f Go", bytes / 1_000_000_000.0)
            bytes >= 1_000_000L -> String.format(Locale.ROOT, "%.1f Mo", bytes / 1_000_000.0)
            bytes >= 1000L -> String.format(Locale.ROOT, "%.1f Ko", bytes / 1000.0)
            else -> "$bytes o"
        }
    }

    private fun hexStringToByteArray(s: String): ByteArray {
        val len = s.length
        val data = ByteArray(len / 2)
        var i = 0
        while (i < len) {
            data[i / 2] = ((Character.digit(s[i], 16) shl 4) + Character.digit(s[i + 1], 16)).toByte()
            i += 2
        }
        return data
    }

    private fun bytesToHex(bytes: ByteArray): String {
        val hexChars = "0123456789abcdef"
        val result = StringBuilder(bytes.size * 2)
        for (b in bytes) {
            val i = b.toInt() and 0xFF
            result.append(hexChars[i shr 4])
            result.append(hexChars[i and 0x0F])
        }
        return result.toString()
    }
}
