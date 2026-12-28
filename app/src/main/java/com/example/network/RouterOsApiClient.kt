package com.example.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest

class RouterOsApiException(message: String) : IOException(message)

/**
 * Pure Kotlin MikroTik RouterOS Binary API client (TCP port 8728).
 * Supports both modern post-6.43 plaintext login and legacy MD5 challenge-response login.
 */
class RouterOsApiClient(
    private val host: String,
    private val port: Int = 8728,
    private val timeoutMs: Int = 6000,
) {
    private var socket: Socket? = null
    private var input: BufferedInputStream? = null
    private var output: BufferedOutputStream? = null

    suspend fun connectAndLogin(username: String, password: String): Result<Unit> =
        withContext(Dispatchers.IO) {
            runCatching {
                disconnect()
                val s = Socket()
                s.connect(InetSocketAddress(host.trim(), port), timeoutMs)
                s.soTimeout = timeoutMs
                socket = s
                input = BufferedInputStream(s.getInputStream())
                output = BufferedOutputStream(s.getOutputStream())

                // Attempt modern RouterOS >= 6.43 login
                val modern = executeRaw(listOf("/login", "=name=$username", "=password=$password"))
                val challenge = modern.firstOrNull { it.containsKey("ret") }?.get("ret")
                val hasTrap = modern.any { it.containsKey("!trap") }

                if (!challenge.isNullOrBlank()) {
                    // Legacy pre-6.43 challenge-response login
                    val challengeBytes = hexToBytes(challenge)
                    val md5 = MessageDigest.getInstance("MD5")
                    md5.update(0.toByte())
                    md5.update(password.toByteArray(Charsets.UTF_8))
                    md5.update(challengeBytes)
                    val responseHex = "00" + bytesToHex(md5.digest())
                    val legacy = executeRaw(listOf("/login", "=name=$username", "=response=$responseHex"))
                    if (legacy.any { it.containsKey("!trap") }) {
                        val msg = legacy.firstOrNull { it.containsKey("!trap") }?.get("message")
                        throw RouterOsApiException(msg ?: "Identifiants refusés par le routeur.")
                    }
                } else if (hasTrap) {
                    val msg = modern.firstOrNull { it.containsKey("!trap") }?.get("message")
                    throw RouterOsApiException(msg ?: "Identifiants refusés par le routeur.")
                }
            }
        }

    fun disconnect() {
        runCatching { socket?.close() }
        socket = null
        input = null
        output = null
    }

    suspend fun execute(command: String, params: Map<String, String> = emptyMap()): List<Map<String, String>> =
        withContext(Dispatchers.IO) {
            val words = mutableListOf(command)
            for ((k, v) in params) {
                val word = when {
                    k.startsWith("?") && k.contains("=") -> "$k$v"
                    k.startsWith("?") -> "$k=$v"
                    else -> "=$k=$v"
                }
                words.add(word)
            }
            val raw = executeRaw(words)
            val trap = raw.firstOrNull { it.containsKey("!trap") }
            if (trap != null) {
                throw RouterOsApiException(trap["message"] ?: "Commande refusée : $command")
            }
            raw.filter { it.containsKey("!re") }
        }

    private fun executeRaw(words: List<String>): List<Map<String, String>> {
        val out = output ?: throw RouterOsApiException("Non connecté au routeur.")
        val inp = input ?: throw RouterOsApiException("Non connecté au routeur.")

        for (w in words) {
            writeWord(out, w)
        }
        out.write(0)
        out.flush()

        val sentences = mutableListOf<Map<String, String>>()
        while (true) {
            val sentence = readSentence(inp) ?: break
            if (sentence.isEmpty()) continue
            sentences.add(sentence)
            if (sentence.containsKey("!done") || sentence.containsKey("!fatal")) break
        }
        return sentences
    }

    private fun writeWord(out: BufferedOutputStream, word: String) {
        val bytes = word.toByteArray(Charsets.UTF_8)
        writeLength(out, bytes.size)
        out.write(bytes)
    }

    private fun writeLength(out: BufferedOutputStream, len: Int) {
        when {
            len < 0x80 -> out.write(len)
            len < 0x4000 -> {
                val l = len or 0x8000
                out.write((l shr 8) and 0xFF)
                out.write(l and 0xFF)
            }
            len < 0x200000 -> {
                val l = len or 0xC00000
                out.write((l shr 16) and 0xFF)
                out.write((l shr 8) and 0xFF)
                out.write(l and 0xFF)
            }
            len < 0x10000000 -> {
                val l = len or 0xE0000000.toInt()
                out.write((l shr 24) and 0xFF)
                out.write((l shr 16) and 0xFF)
                out.write((l shr 8) and 0xFF)
                out.write(l and 0xFF)
            }
            else -> {
                out.write(0xF0)
                out.write((len shr 24) and 0xFF)
                out.write((len shr 16) and 0xFF)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
    }

    private fun readSentence(inp: BufferedInputStream): Map<String, String>? {
        val map = linkedMapOf<String, String>()
        var firstWord = true
        while (true) {
            val len = readLength(inp) ?: return if (firstWord) null else map
            if (len == 0) return map
            val data = readFully(inp, len) ?: return map
            val word = String(data, Charsets.UTF_8)
            if (firstWord && word.startsWith("!")) {
                map[word] = "true"
            } else if (word.startsWith("=")) {
                val rest = word.substring(1)
                val eq = rest.indexOf('=')
                if (eq > 0) map[rest.substring(0, eq)] = rest.substring(eq + 1)
                else map[rest] = ""
            }
            firstWord = false
        }
    }

    private fun readLength(inp: BufferedInputStream): Int? {
        val b0 = inp.read()
        if (b0 == -1) return null
        return when {
            (b0 and 0x80) == 0 -> b0
            (b0 and 0xC0) == 0x80 -> {
                val b1 = inp.read()
                if (b1 == -1) null else ((b0 and 0x3F) shl 8) + b1
            }
            (b0 and 0xE0) == 0xC0 -> {
                val b1 = inp.read(); val b2 = inp.read()
                if (b1 == -1 || b2 == -1) null else ((b0 and 0x1F) shl 16) + (b1 shl 8) + b2
            }
            (b0 and 0xF0) == 0xE0 -> {
                val b1 = inp.read(); val b2 = inp.read(); val b3 = inp.read()
                if (b1 == -1 || b2 == -1 || b3 == -1) null
                else ((b0 and 0x0F) shl 24) + (b1 shl 16) + (b2 shl 8) + b3
            }
            else -> {
                val b1 = inp.read(); val b2 = inp.read(); val b3 = inp.read(); val b4 = inp.read()
                if (b4 == -1) null else (b1 shl 24) + (b2 shl 16) + (b3 shl 8) + b4
            }
        }
    }

    private fun readFully(inp: BufferedInputStream, length: Int): ByteArray? {
        val out = ByteArrayOutputStream(length)
        val buf = ByteArray(minOf(length, 4096))
        var remaining = length
        while (remaining > 0) {
            val n = inp.read(buf, 0, minOf(remaining, buf.size))
            if (n == -1) return null
            out.write(buf, 0, n)
            remaining -= n
        }
        return out.toByteArray()
    }

    private fun hexToBytes(hex: String): ByteArray {
        val out = ByteArray(hex.length / 2)
        for (i in out.indices) {
            out[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return out
    }

    private fun bytesToHex(bytes: ByteArray): String =
        bytes.joinToString("") { "%02x".format(it) }

    // --- High-level MikroTik helpers ---

    suspend fun fetchDiagnostic(): RouterDiagnostic {
        val id = execute("/system/identity/print").firstOrNull()
        val res = execute("/system/resource/print").firstOrNull()
        val rb = runCatching { execute("/system/routerboard/print").firstOrNull() }.getOrNull()
        val ifaces = execute("/interface/print").map {
            RouterInterface(
                name = it["name"].orEmpty(),
                type = it["type"].orEmpty(),
                macAddress = it["mac-address"].orEmpty(),
                running = it["running"] == "true",
                disabled = it["disabled"] == "true",
                rxBytes = it["rx-byte"]?.toLongOrNull() ?: 0L,
                txBytes = it["tx-byte"]?.toLongOrNull() ?: 0L,
            )
        }
        val wifi = ifaces.filter {
            it.type.contains("wlan", ignoreCase = true) ||
                it.type.contains("wifi", ignoreCase = true)
        }.map { it.name }

        val pkgs = runCatching { execute("/system/package/print") }.getOrDefault(emptyList())
        val hasZt = pkgs.any { it["name"]?.contains("zerotier", ignoreCase = true) == true }
        val mode = runCatching {
            execute("/system/device-mode/print").firstOrNull()?.get("mode") ?: "Non géré"
        }.getOrDefault("Non disponible")

        return RouterDiagnostic(
            identity = id?.get("name").orEmpty(),
            boardName = rb?.get("model") ?: res?.get("board-name").orEmpty(),
            version = res?.get("version").orEmpty(),
            architecture = res?.get("architecture-name").orEmpty(),
            cpuLoad = "${res?.get("cpu-load") ?: "0"}%",
            freeMemoryBytes = res?.get("free-memory")?.toLongOrNull() ?: 0L,
            totalMemoryBytes = res?.get("total-memory")?.toLongOrNull() ?: 0L,
            uptime = res?.get("uptime").orEmpty(),
            interfaces = ifaces,
            wirelessInterfaces = wifi,
            hasZeroTierPackage = hasZt,
            deviceModeSummary = mode,
        )
    }

    suspend fun fetchHotspotUsers(): List<HotspotUser> =
        execute("/ip/hotspot/user/print").map {
            HotspotUser(
                id = it[".id"].orEmpty(),
                name = it["name"].orEmpty(),
                password = it["password"].orEmpty(),
                profile = it["profile"] ?: "default",
                uptime = it["uptime"] ?: "0s",
                limitUptime = it["limit-uptime"].orEmpty(),
                bytesIn = it["bytes-in"]?.toLongOrNull() ?: 0L,
                bytesOut = it["bytes-out"]?.toLongOrNull() ?: 0L,
                comment = it["comment"].orEmpty(),
                disabled = it["disabled"] == "true",
            )
        }

    suspend fun fetchHotspotActive(): List<HotspotActive> =
        execute("/ip/hotspot/active/print").map {
            HotspotActive(
                id = it[".id"].orEmpty(),
                user = it["user"].orEmpty(),
                address = it["address"].orEmpty(),
                macAddress = it["mac-address"].orEmpty(),
                uptime = it["uptime"] ?: "0s",
                bytesIn = it["bytes-in"]?.toLongOrNull() ?: 0L,
                bytesOut = it["bytes-out"]?.toLongOrNull() ?: 0L,
            )
        }

    suspend fun fetchHotspotProfiles(): List<String> =
        execute("/ip/hotspot/user/profile/print").mapNotNull { it["name"] }.distinct()

    suspend fun fetchPppActiveSessions(): List<PppActiveSession> =
        runCatching {
            val activeRows = execute("/ppp/active/print")
            val ifaceMap = runCatching {
                execute("/interface/print").associateBy { it["name"].orEmpty() }
            }.getOrDefault(emptyMap())
            activeRows.map { row ->
                val user = row["name"].orEmpty()
                val ifaceCandidates = listOf(
                    row["interface"].orEmpty(),
                    "<pppoe-$user>",
                    "<pptp-$user>",
                    "<l2tp-$user>",
                    "<sstp-$user>",
                    "<ovpn-$user>",
                ).filter { it.isNotBlank() }
                val matchedIface = ifaceCandidates.firstNotNullOfOrNull { ifaceMap[it] }
                val rx = matchedIface?.get("rx-byte")?.toLongOrNull() ?: 0L
                val tx = matchedIface?.get("tx-byte")?.toLongOrNull() ?: 0L
                PppActiveSession(
                    id = row[".id"].orEmpty(),
                    name = user,
                    service = row["service"] ?: "pppoe",
                    callerId = row["caller-id"].orEmpty(),
                    address = row["address"].orEmpty(),
                    uptime = row["uptime"] ?: "0s",
                    encoding = row["encoding"].orEmpty(),
                    sessionId = row["session-id"].orEmpty(),
                    interfaceName = matchedIface?.get("name") ?: row["interface"].orEmpty(),
                    bytesIn = rx,
                    bytesOut = tx,
                    limitBytesIn = row["limit-bytes-in"]?.toLongOrNull() ?: 0L,
                    limitBytesOut = row["limit-bytes-out"]?.toLongOrNull() ?: 0L,
                )
            }
        }.getOrDefault(emptyList())

    suspend fun fetchPppSecrets(): List<PppSecret> {
        val activeNames = runCatching {
            execute("/ppp/active/print").mapNotNull { it["name"] }.toSet()
        }.getOrDefault(emptySet())
        val today = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US).format(java.util.Date())
        val soonDate = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
            .format(java.util.Date(System.currentTimeMillis() + 7L * 86_400_000L))

        return execute("/ppp/secret/print").map {
            val comment = it["comment"].orEmpty()
            val expMatch = Regex("EXP:(\\d{4}-\\d{2}-\\d{2})").find(comment)?.groupValues?.get(1).orEmpty()
            val telMatch = Regex("TEL:([+0-9]+)").find(comment)?.groupValues?.get(1).orEmpty()
            val quotaMatch = Regex("QUOTA:(\\d+(?:\\.\\d+)?)", RegexOption.IGNORE_CASE)
                .find(comment)?.groupValues?.get(1)?.toDoubleOrNull() ?: 0.0
            val autoExp = comment.contains("AUTOEXP:1")
            val isExp = expMatch.isNotEmpty() && expMatch < today
            val soon = expMatch.isNotEmpty() && !isExp && expMatch <= soonDate
            PppSecret(
                id = it[".id"].orEmpty(),
                name = it["name"].orEmpty(),
                password = it["password"].orEmpty(),
                profile = it["profile"] ?: "default",
                service = it["service"] ?: "pppoe",
                remoteAddress = it["remote-address"].orEmpty(),
                comment = comment,
                disabled = it["disabled"] == "true",
                expireDate = expMatch,
                phone = telMatch,
                autoExpire = autoExp,
                isActive = activeNames.contains(it["name"]),
                isExpired = isExp,
                expiresSoon = soon,
                quotaGb = quotaMatch,
                limitBytesOut = it["limit-bytes-out"]?.toLongOrNull() ?: 0L,
                lastLoggedOut = it["last-logged-out"].orEmpty(),
                lastCallerId = it["last-caller-id"].orEmpty(),
            )
        }
    }

    suspend fun fetchPppProfiles(): List<PppProfile> =
        execute("/ppp/profile/print").map {
            PppProfile(
                id = it[".id"].orEmpty(),
                name = it["name"].orEmpty(),
                localAddress = it["local-address"].orEmpty(),
                remoteAddress = it["remote-address"].orEmpty(),
                rateLimit = it["rate-limit"].orEmpty(),
                onlyOne = it["only-one"] ?: "default",
            )
        }

    suspend fun fetchPppoeServers(): List<PppoeServer> =
        runCatching {
            execute("/interface/pppoe-server/server/print").map {
                PppoeServer(
                    id = it[".id"].orEmpty(),
                    serviceName = it["service-name"].orEmpty(),
                    iface = it["interface"].orEmpty(),
                    defaultProfile = it["default-profile"] ?: "default",
                    disabled = it["disabled"] == "true",
                )
            }
        }.getOrDefault(emptyList())

    suspend fun fetchDhcpLeases(): List<DhcpLease> =
        runCatching {
            execute("/ip/dhcp-server/lease/print").map {
                DhcpLease(
                    id = it[".id"].orEmpty(),
                    address = it["active-address"].orEmpty().ifBlank { it["address"].orEmpty() },
                    macAddress = it["active-mac-address"].orEmpty().ifBlank { it["mac-address"].orEmpty() },
                    hostName = it["host-name"].orEmpty(),
                    server = it["active-server"].orEmpty().ifBlank { it["server"].orEmpty() },
                    status = it["status"].orEmpty().ifBlank { if (it["dynamic"] == "true") "bound" else "static" },
                    expiresAfter = it["expires-after"].orEmpty(),
                    dynamic = it["dynamic"] == "true",
                    comment = it["comment"].orEmpty(),
                )
            }
        }.getOrDefault(emptyList())

    suspend fun runReadOnlyAudit(): List<AuditCheck> {
        val checks = mutableListOf<AuditCheck>()
        val clock = runCatching { execute("/system/clock/print").firstOrNull() }.getOrNull()
        checks.add(
            AuditCheck(
                "Horloge & fuseau horaire",
                clock != null,
                if (clock != null) "${clock["date"]} ${clock["time"]} (${clock["time-zone-name"]})"
                else "Impossible de lire l'horloge",
            )
        )
        val ntp = runCatching { execute("/system/ntp/client/print").firstOrNull() }.getOrNull()
        val ntpOn = ntp?.get("enabled") == "true"
        checks.add(
            AuditCheck(
                "Client NTP",
                ntpOn,
                if (ntpOn) "Actif (${ntp?.get("servers") ?: ntp?.get("primary-ntp") ?: "configuré"})"
                else "Désactivé — risque d'expiration des tickets incorrecte",
            )
        )
        val dns = runCatching { execute("/ip/dns/print").firstOrNull() }.getOrNull()
        val dnsServers = dns?.get("servers").orEmpty()
        checks.add(
            AuditCheck(
                "Serveurs DNS",
                dnsServers.isNotBlank(),
                dnsServers.ifBlank { "Aucun DNS configuré" },
            )
        )
        val dhcp = runCatching { execute("/ip/dhcp-server/print") }.getOrDefault(emptyList())
        checks.add(
            AuditCheck(
                "Serveur DHCP",
                dhcp.any { it["disabled"] != "true" },
                if (dhcp.isNotEmpty()) "${dhcp.size} serveur(s) DHCP détecté(s)" else "Aucun serveur DHCP",
            )
        )
        val nat = runCatching { execute("/ip/firewall/nat/print") }.getOrDefault(emptyList())
        val hasMasq = nat.any { it["action"] == "masquerade" && it["disabled"] != "true" }
        checks.add(
            AuditCheck(
                "NAT Masquerade",
                hasMasq,
                if (hasMasq) "Règle masquerade active" else "Aucune règle masquerade active",
            )
        )
        val hs = runCatching { execute("/ip/hotspot/print") }.getOrDefault(emptyList())
        checks.add(
            AuditCheck(
                "Serveur Hotspot",
                hs.any { it["disabled"] != "true" },
                if (hs.isNotEmpty()) hs.joinToString { "${it["name"]} (${it["interface"]})" }
                else "Aucun serveur Hotspot",
            )
        )
        val pppoe = runCatching { execute("/interface/pppoe-server/server/print") }.getOrDefault(emptyList())
        checks.add(
            AuditCheck(
                "Serveur PPPoE",
                pppoe.any { it["disabled"] != "true" },
                if (pppoe.isNotEmpty()) pppoe.joinToString { "${it["service-name"]} (${it["interface"]})" }
                else "Aucun serveur PPPoE configuré",
                isWarning = pppoe.isEmpty(),
            )
        )
        val sched = runCatching { execute("/system/scheduler/print") }.getOrDefault(emptyList())
        val hasExpire = sched.any { it["name"] == "afro-ppp-expire" && it["disabled"] != "true" }
        checks.add(
            AuditCheck(
                "Tâche expiration auto PPP",
                hasExpire,
                if (hasExpire) "afro-ppp-expire planifiée (1h)" else "Non installée",
                isWarning = !hasExpire,
            )
        )
        return checks
    }

    suspend fun installPppAutoExpireScheduler(isRos710Plus: Boolean) {
        val scriptSource = MikroTikSetupEngine.buildPppExpireScript(isRos710Plus)
        val existing = execute("/system/scheduler/print", mapOf("?name" to "afro-ppp-expire")).firstOrNull()
        if (existing != null) {
            execute(
                "/system/scheduler/set",
                mapOf(
                    ".id" to existing[".id"].orEmpty(),
                    "interval" to "01:00:00",
                    "disabled" to "no",
                    "on-event" to scriptSource,
                )
            )
        } else {
            execute(
                "/system/scheduler/add",
                mapOf(
                    "name" to "afro-ppp-expire",
                    "interval" to "01:00:00",
                    "start-time" to "startup",
                    "on-event" to scriptSource,
                    "comment" to "AfroWebServ PPP expiration auto",
                )
            )
        }
    }

    suspend fun removePppAutoExpireScheduler() {
        val existing = execute("/system/scheduler/print", mapOf("?name" to "afro-ppp-expire")).firstOrNull()
        if (existing != null) {
            execute("/system/scheduler/remove", mapOf(".id" to existing[".id"].orEmpty()))
        }
    }
}
