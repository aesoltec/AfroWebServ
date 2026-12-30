package com.aesoltec.afrowebserv.data.routeros

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Locale
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

/**
 * Trust-On-First-Use (TOFU) TLS certificate fingerprint store for MikroTik api-ssl (8729).
 * Accepts system-trusted CAs immediately; for self-signed RouterOS certificates, pins the
 * SHA-256 fingerprint on first connection and rejects unexpected certificate replacements.
 */
object RouterTlsConfig {
    private const val PREFS = "afrowebserv_tls_tofu_pins"
    @Volatile
    private var appContext: Context? = null

    fun init(context: Context) {
        appContext = context.applicationContext
    }

    fun getPinnedFingerprint(host: String, port: Int): String? {
        val ctx = appContext ?: return null
        return ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString("${host.trim().lowercase(Locale.ROOT)}:$port", null)
    }

    fun saveFingerprint(host: String, port: Int, sha256Hex: String) {
        val ctx = appContext ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString("${host.trim().lowercase(Locale.ROOT)}:$port", sha256Hex)
            .apply()
    }

    fun resetPin(host: String, port: Int) {
        val ctx = appContext ?: return
        ctx.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .remove("${host.trim().lowercase(Locale.ROOT)}:$port")
            .apply()
    }
}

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

data class ConnectedClientNode(
    val label: String,
    val ip: String,
    val mac: String = "",
    val source: String = "DHCP"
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
    val connectedNodes: List<ConnectedClientNode> = emptyList(),
    val errorMessage: String? = null
)

data class HotspotActiveUser(
    val id: String = "",
    val user: String = "",
    val address: String = "",
    val macAddress: String = "",
    val uptime: String = "",
    val bytesIn: String = "",
    val bytesOut: String = "",
    val bytesInRaw: Long = 0L,
    val bytesOutRaw: Long = 0L,
    val loginBy: String = "",
    val idleTime: String = ""
) {
    val totalBytesRaw: Long get() = bytesInRaw + bytesOutRaw
}

data class HotspotHostItem(
    val id: String = "",
    val address: String = "",
    val toAddress: String = "",
    val macAddress: String = "",
    val uptime: String = "",
    val idleTime: String = "",
    val bytesIn: String = "",
    val bytesOut: String = "",
    val bytesInRaw: Long = 0L,
    val bytesOutRaw: Long = 0L,
    val authorized: Boolean = false,
    val bypassed: Boolean = false,
    val comment: String = ""
) {
    val totalBytesRaw: Long get() = bytesInRaw + bytesOutRaw
}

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

data class WifiInterfaceInfo(
    val name: String = "",
    val band: String = "",
    val is5Ghz: Boolean = false,
    val driver: String = "wireless", // "wireless" | "wifi" | "wifiwave2"
    val ssid: String = "",
    val disabled: Boolean = false
)

data class RouterCapabilities(
    val connected: Boolean = false,
    val latencyMs: Long = 0L,
    val systemResource: SystemResource = SystemResource(),
    val isRosV7: Boolean = false,
    val allInterfaces: List<String> = emptyList(),
    val ethernetInterfaces: List<String> = emptyList(),
    val bridgeInterfaces: List<String> = emptyList(),
    val wifiInterfaces: List<WifiInterfaceInfo> = emptyList(),
    val installedPackages: List<String> = emptyList(),
    val hasWifi24: Boolean = false,
    val hasWifi5: Boolean = false,
    val hasDualBandWifi: Boolean = false,
    val wifiDriver: String = "none", // "wireless" | "wifi" | "wifiwave2" | "none"
    val hasWireguard: Boolean = false,
    val hasZeroTierPackage: Boolean = false,
    val zeroTierCompatibleArch: Boolean = false,
    val currentTimeZone: String = "manual",
    val currentDate: String = "",
    val currentTime: String = "",
    val existingHotspots: List<String> = emptyList(),
    val existingDhcpServers: List<String> = emptyList(),
    val errorMessage: String? = null
)

data class BandwidthTestSample(
    val elapsedMs: Long,
    val rxCurrentBps: Double = 0.0,
    val txCurrentBps: Double = 0.0,
    val rxTotalAvgBps: Double = 0.0,
    val txTotalAvgBps: Double = 0.0,
    val lostPackets: Long = 0L,
    val status: String = ""
)

class RouterOsApiClient(
    private val host: String,
    private val port: Int = 8728,
    private val timeoutMs: Int = 3500,
    private val useTls: Boolean = (port == 8729)
) {
    companion object {
        fun forSite(
            site: com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite,
            timeoutMs: Int = 3500
        ): RouterOsApiClient = RouterOsApiClient(
            host = site.ip,
            port = site.port,
            timeoutMs = timeoutMs,
            useTls = site.useTls || site.port == 8729
        )

        /**
         * Parses RouterOS bandwidth-test rates (plain bits/s integer or suffixed like
         * "12.4Mbps", "850kbps", "1.2Gbps", "45.6K", "0bps") into bits per second.
         */
        fun parseRouterOsBps(raw: String?): Double {
            if (raw.isNullOrBlank()) return 0.0
            val clean = raw.trim().lowercase(Locale.ROOT).replace(" ", "")
            clean.toDoubleOrNull()?.let { return it.coerceAtLeast(0.0) }
            val match = Regex("""^([0-9]+(?:\.[0-9]+)?)([kmgt]?)(?:bps|b/s)?$""").matchEntire(clean)
                ?: return 0.0
            val number = match.groupValues[1].toDoubleOrNull() ?: return 0.0
            val multiplier = when (match.groupValues[2]) {
                "k" -> 1_000.0
                "m" -> 1_000_000.0
                "g" -> 1_000_000_000.0
                "t" -> 1_000_000_000_000.0
                else -> 1.0
            }
            return (number * multiplier).coerceAtLeast(0.0)
        }
    }

    private var socket: Socket? = null
    private var input: InputStream? = null
    private var output: OutputStream? = null
    var lastConnectLatencyMs: Long = 0L
        private set

    private fun openConnectedSocket(): Socket {
        val raw = Socket()
        raw.connect(InetSocketAddress(host, port), timeoutMs)
        raw.soTimeout = timeoutMs
        if (!useTls) return raw

        val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm()).apply {
            init(null as KeyStore?)
        }
        val defaultTm = tmf.trustManagers.filterIsInstance<X509TrustManager>().first()
        val tofuTm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                defaultTm.checkClientTrusted(chain, authType)
            }

            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                try {
                    defaultTm.checkServerTrusted(chain, authType)
                    return
                } catch (caErr: CertificateException) {
                    val leaf = chain?.firstOrNull() ?: throw caErr
                    val fp = sha256Hex(leaf.encoded)
                    val pinned = RouterTlsConfig.getPinnedFingerprint(host, port)
                    if (pinned == null) {
                        RouterTlsConfig.saveFingerprint(host, port, fp)
                    } else if (!pinned.equals(fp, ignoreCase = true)) {
                        throw CertificateException(
                            "Certificat TLS du routeur $host:$port modifié (empreinte attendue $pinned, reçue $fp)."
                        )
                    }
                }
            }

            override fun getAcceptedIssuers(): Array<X509Certificate> = defaultTm.acceptedIssuers
        }

        val sslCtx = SSLContext.getInstance("TLS").apply {
            init(null, arrayOf(tofuTm), null)
        }
        val sslSocket = sslCtx.socketFactory.createSocket(raw, host, port, true) as SSLSocket
        sslSocket.soTimeout = timeoutMs
        sslSocket.enabledProtocols = sslSocket.supportedProtocols
            .filter { it == "TLSv1.2" || it == "TLSv1.3" }
            .ifEmpty { sslSocket.enabledProtocols.toList() }
            .toTypedArray()
        sslSocket.startHandshake()
        return sslSocket
    }

    private fun sha256Hex(bytes: ByteArray): String =
        MessageDigest.getInstance("SHA-256").digest(bytes).joinToString("") { "%02x".format(it) }

    suspend fun connectAndLogin(user: String, pass: String): Boolean = withContext(Dispatchers.IO) {
        try {
            val t0 = System.currentTimeMillis()
            val s = openConnectedSocket()
            lastConnectLatencyMs = System.currentTimeMillis() - t0
            socket = s
            input = DataInputStream(s.getInputStream())
            output = DataOutputStream(s.getOutputStream())

            writeSentence(listOf("/login", "=name=$user", "=password=$pass"))
            val replies = readAllSentences()
            val hasTrap = replies.any { it.firstOrNull() == "!trap" || it.firstOrNull() == "!fatal" }
            val done = replies.firstOrNull { it.firstOrNull() == "!done" }

            if (hasTrap || done == null) {
                close()
                return@withContext false
            }

            val ret = done.firstOrNull { it.startsWith("=ret=") }?.removePrefix("=ret=")
            if (ret != null && ret.length == 32) {
                val md5 = MessageDigest.getInstance("MD5")
                md5.update(0.toByte())
                md5.update(pass.toByteArray(Charsets.UTF_8))
                md5.update(hexStringToByteArray(ret))
                val chalResponse = "00" + bytesToHex(md5.digest())

                writeSentence(listOf("/login", "=name=$user", "=response=$chalResponse"))
                val authReplies = readAllSentences()
                val authOk = authReplies.none { it.firstOrNull() == "!trap" || it.firstOrNull() == "!fatal" } &&
                    authReplies.any { it.firstOrNull() == "!done" }
                if (!authOk) close()
                return@withContext authOk
            }
            return@withContext true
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
            val discoveredClients = linkedMapOf<String, ConnectedClientNode>()
            if (activeCount > 0) {
                getActiveUsers().forEach { u ->
                    if (u.address.isNotBlank() && discoveredClients.size < 6) {
                        discoveredClients[u.address] = ConnectedClientNode(
                            label = u.user.ifBlank { u.address },
                            ip = u.address,
                            mac = u.macAddress,
                            source = "Hotspot"
                        )
                    }
                }
            }
            if (leaseCount > 0 && discoveredClients.size < 6) {
                getDhcpLeases().forEach { lease ->
                    if (lease.address.isNotBlank() &&
                        !discoveredClients.containsKey(lease.address) &&
                        (lease.status.equals("bound", ignoreCase = true) || lease.status.isBlank()) &&
                        discoveredClients.size < 6
                    ) {
                        discoveredClients[lease.address] = ConnectedClientNode(
                            label = lease.hostName.ifBlank { lease.address.substringAfterLast(".").let { "Client .$it" } },
                            ip = lease.address,
                            mac = lease.macAddress,
                            source = "DHCP"
                        )
                    }
                }
            }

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
                profiles = profiles.ifEmpty { listOf("default") },
                connectedNodes = discoveredClients.values.toList()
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

    suspend fun inspectRouterCapabilities(user: String, pass: String): RouterCapabilities = withContext(Dispatchers.IO) {
        val ok = connectAndLogin(user, pass)
        if (!ok) {
            close()
            return@withContext RouterCapabilities(
                connected = false,
                errorMessage = "Impossible d'ouvrir l'API sur $host:$port. Vérifiez l'IP, le port API, le mot de passe ou activez /ip service api."
            )
        }
        try {
            val res = getSystemResource()
            val isV7 = res.version.trim().startsWith("7.")
            val ifaceDetails = getInterfaceDetails()
            val allNames = ifaceDetails.map { it.name }.distinct()
            val ethers = ifaceDetails
                .filter { it.type == "ether" || it.name.startsWith("ether") || it.name.startsWith("sfp") }
                .map { it.name }
                .distinct()
            val bridges = ifaceDetails
                .filter { it.type == "bridge" || it.name.startsWith("bridge") }
                .map { it.name }
                .distinct()

            // Installed packages
            val pkgs = queryMaps("/system/package/print")
                .filter { it["disabled"] != "true" }
                .mapNotNull { it["name"]?.lowercase(Locale.ROOT) }
                .distinct()

            // Inspect Wi-Fi across wireless (v6/v7), wifi (v7.13+), wifiwave2 (v7.0-v7.12)
            val wifiInfos = mutableListOf<WifiInterfaceInfo>()
            var detectedDriver = "none"

            val classicWireless = queryMaps("/interface/wireless/print")
            if (classicWireless.isNotEmpty()) {
                detectedDriver = "wireless"
                for (m in classicWireless) {
                    val name = m["name"] ?: continue
                    val band = m["band"] ?: ""
                    val is5 = band.contains("5ghz", ignoreCase = true) ||
                        band.contains("5g", ignoreCase = true) ||
                        name.contains("5g", ignoreCase = true) ||
                        name == "wlan2"
                    wifiInfos.add(
                        WifiInterfaceInfo(
                            name = name,
                            band = band.ifBlank { if (is5) "5ghz" else "2ghz" },
                            is5Ghz = is5,
                            driver = "wireless",
                            ssid = m["ssid"] ?: "",
                            disabled = m["disabled"] == "true"
                        )
                    )
                }
            }

            if (wifiInfos.isEmpty() && isV7) {
                val wifiV7 = queryMaps("/interface/wifi/print")
                if (wifiV7.isNotEmpty()) {
                    detectedDriver = "wifi"
                    for (m in wifiV7) {
                        val name = m["name"] ?: continue
                        val band = (m["configuration.channel.band"] ?: m["channel.band"] ?: m["default-name"] ?: "")
                        val is5 = band.contains("5ghz", ignoreCase = true) ||
                            band.contains("5g", ignoreCase = true) ||
                            name.contains("5g", ignoreCase = true) ||
                            name == "wifi1" && wifiV7.size > 1 && m["configuration.channel.band"]?.contains("5g", true) == true ||
                            name == "wifi2"
                        wifiInfos.add(
                            WifiInterfaceInfo(
                                name = name,
                                band = band.ifBlank { if (is5) "5ghz-ax" else "2ghz-ax" },
                                is5Ghz = is5,
                                driver = "wifi",
                                ssid = m["configuration.ssid"] ?: m["ssid"] ?: "",
                                disabled = m["disabled"] == "true"
                            )
                        )
                    }
                }
            }

            if (wifiInfos.isEmpty() && isV7) {
                val wave2 = queryMaps("/interface/wifiwave2/print")
                if (wave2.isNotEmpty()) {
                    detectedDriver = "wifiwave2"
                    for (m in wave2) {
                        val name = m["name"] ?: continue
                        val band = (m["channel.band"] ?: m["configuration.channel.band"] ?: "")
                        val is5 = band.contains("5ghz", ignoreCase = true) ||
                            name.contains("5g", ignoreCase = true) ||
                            name == "wifi2"
                        wifiInfos.add(
                            WifiInterfaceInfo(
                                name = name,
                                band = band.ifBlank { if (is5) "5ghz-ax" else "2ghz-ax" },
                                is5Ghz = is5,
                                driver = "wifiwave2",
                                ssid = m["configuration.ssid"] ?: "",
                                disabled = m["disabled"] == "true"
                            )
                        )
                    }
                }
            }

            // Fallback from /interface/print type if driver menu was restricted
            if (wifiInfos.isEmpty()) {
                val ifaceWifi = ifaceDetails.filter {
                    it.type.contains("wlan", true) || it.type.contains("wifi", true) ||
                        it.name.startsWith("wlan") || it.name.startsWith("wifi")
                }
                for (iw in ifaceWifi) {
                    val is5 = iw.name.contains("5g", true) || iw.name == "wlan2" || iw.name == "wifi2"
                    wifiInfos.add(
                        WifiInterfaceInfo(
                            name = iw.name,
                            band = if (is5) "5ghz" else "2ghz",
                            is5Ghz = is5,
                            driver = if (isV7 && iw.name.startsWith("wifi")) "wifi" else "wireless",
                            disabled = iw.disabled
                        )
                    )
                }
                if (wifiInfos.isNotEmpty()) {
                    detectedDriver = wifiInfos.first().driver
                }
            }

            val has24 = wifiInfos.any { !it.is5Ghz }
            val has5 = wifiInfos.any { it.is5Ghz }

            val clockMap = queryMaps("/system/clock/print").firstOrNull() ?: emptyMap()
            val tz = clockMap["time-zone-name"] ?: "manual"
            val date = clockMap["date"] ?: ""
            val time = clockMap["time"] ?: ""

            val existingHs = getHotspotServers().map { it.name }
            val existingDhcp = queryMaps("/ip/dhcp-server/print").mapNotNull { it["name"] }

            val archLower = res.architectureName.lowercase(Locale.ROOT)
            val ztArch = archLower.contains("arm") || archLower.contains("x86")

            RouterCapabilities(
                connected = true,
                latencyMs = lastConnectLatencyMs,
                systemResource = res,
                isRosV7 = isV7,
                allInterfaces = allNames,
                ethernetInterfaces = ethers.ifEmpty { allNames.filter { !it.startsWith("bridge") && !it.startsWith("lo") } },
                bridgeInterfaces = bridges,
                wifiInterfaces = wifiInfos,
                installedPackages = pkgs,
                hasWifi24 = has24,
                hasWifi5 = has5,
                hasDualBandWifi = has24 && has5,
                wifiDriver = detectedDriver,
                hasWireguard = isV7,
                hasZeroTierPackage = pkgs.any { it.contains("zerotier") },
                zeroTierCompatibleArch = isV7 && ztArch,
                currentTimeZone = tz,
                currentDate = date,
                currentTime = time,
                existingHotspots = existingHs,
                existingDhcpServers = existingDhcp
            )
        } catch (e: Exception) {
            RouterCapabilities(
                connected = false,
                errorMessage = e.message ?: "Erreur d'inspection du routeur"
            )
        } finally {
            close()
        }
    }

    suspend fun queryMaps(command: String): List<Map<String, String>> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Map<String, String>>()
        try {
            writeSentence(listOf(command))
            val replies = readAllSentences()
            for (s in replies) {
                if (s.contains("!re")) {
                    result.add(parseSentenceMap(s))
                }
            }
        } catch (_: Exception) { }
        result
    }

    suspend fun executeSentenceMaps(words: List<String>): Pair<Boolean, List<Map<String, String>>> = withContext(Dispatchers.IO) {
        val result = mutableListOf<Map<String, String>>()
        try {
            writeSentence(words)
            val replies = readAllSentences()
            var hasTrap = false
            var hasDone = false
            for (s in replies) {
                val tag = s.firstOrNull()
                if (tag == "!trap" || tag == "!fatal") {
                    hasTrap = true
                }
                if (tag == "!done") {
                    hasDone = true
                }
                if (tag == "!re") {
                    result.add(parseSentenceMap(s))
                }
            }
            (!hasTrap && hasDone) to result
        } catch (_: Exception) {
            false to result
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

    /**
     * Streams live RouterOS `/tool/bandwidth-test` samples directly over the API socket.
     * Supports direction = "both" | "receive" | "transmit", protocol = "tcp" | "udp".
     * Returns (success, optionalErrorOrTrapMessage).
     */
    suspend fun streamBandwidthTest(
        targetAddress: String,
        direction: String = "both",
        protocol: String = "tcp",
        durationSec: Int = 8,
        remoteUser: String = "",
        remotePassword: String = "",
        isActiveCheck: () -> Boolean = { true },
        onSample: (BandwidthTestSample) -> Unit
    ): Pair<Boolean, String?> = withContext(Dispatchers.IO) {
        val safeTarget = targetAddress.trim()
        if (safeTarget.isEmpty()) {
            return@withContext false to "Adresse cible Bandwidth-Test manquante."
        }
        val clampedDuration = durationSec.coerceIn(3, 20)
        val safeDir = when (direction.lowercase(Locale.ROOT)) {
            "receive", "transmit", "both" -> direction.lowercase(Locale.ROOT)
            else -> "both"
        }
        val safeProto = if (protocol.equals("udp", ignoreCase = true)) "udp" else "tcp"

        val words = mutableListOf(
            "/tool/bandwidth-test",
            "=address=$safeTarget",
            "=direction=$safeDir",
            "=protocol=$safeProto",
            "=duration=${clampedDuration}s"
        )
        if (remoteUser.isNotBlank()) {
            words.add("=user=${remoteUser.trim()}")
        }
        if (remotePassword.isNotBlank()) {
            words.add("=password=$remotePassword")
        }

        val startMs = System.currentTimeMillis()
        var trapMsg: String? = null
        var receivedAny = false
        try {
            socket?.soTimeout = (clampedDuration + 6) * 1000
            writeSentence(words)
            while (isActiveCheck()) {
                val sentence = readSentence()
                if (sentence.isEmpty()) break
                val tag = sentence.firstOrNull()
                if (tag == "!re") {
                    val m = parseSentenceMap(sentence)
                    receivedAny = true
                    val sample = BandwidthTestSample(
                        elapsedMs = (System.currentTimeMillis() - startMs).coerceAtLeast(1L),
                        rxCurrentBps = parseRouterOsBps(m["rx-current"]),
                        txCurrentBps = parseRouterOsBps(m["tx-current"]),
                        rxTotalAvgBps = parseRouterOsBps(m["rx-total-average"] ?: m["rx-10-second-average"]),
                        txTotalAvgBps = parseRouterOsBps(m["tx-total-average"] ?: m["tx-10-second-average"]),
                        lostPackets = m["lost-packets"]?.toLongOrNull() ?: 0L,
                        status = m["status"].orEmpty()
                    )
                    onSample(sample)
                    if (sample.status.equals("done testing", ignoreCase = true)) {
                        // Drain trailing !done cleanly
                        continue
                    }
                } else if (tag == "!trap" || tag == "!fatal") {
                    val m = parseSentenceMap(sentence)
                    trapMsg = m["message"] ?: "Erreur RouterOS bandwidth-test"
                    if (tag == "!fatal") break
                } else if (tag == "!done") {
                    break
                }
            }
            if (trapMsg != null) {
                false to trapMsg
            } else if (!isActiveCheck()) {
                true to "Test interrompu par l'utilisateur"
            } else {
                receivedAny to if (receivedAny) null else "Aucun échantillon renvoyé par bandwidth-test"
            }
        } catch (e: Exception) {
            false to (e.message ?: "Erreur connexion bandwidth-test")
        }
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
                    val rxRaw = map["bytes-in"]?.toLongOrNull() ?: 0L
                    val txRaw = map["bytes-out"]?.toLongOrNull() ?: 0L
                    list.add(
                        HotspotActiveUser(
                            id = map[".id"] ?: "",
                            user = map["user"] ?: "Anonyme",
                            address = map["address"] ?: "",
                            macAddress = map["mac-address"] ?: "",
                            uptime = map["uptime"] ?: "",
                            bytesIn = formatBytes(rxRaw),
                            bytesOut = formatBytes(txRaw),
                            bytesInRaw = rxRaw,
                            bytesOutRaw = txRaw,
                            loginBy = map["login-by"] ?: "",
                            idleTime = map["idle-time"] ?: ""
                        )
                    )
                }
            }
        } catch (_: Exception) { }
        list
    }

    suspend fun getHotspotHosts(): List<HotspotHostItem> = withContext(Dispatchers.IO) {
        val list = mutableListOf<HotspotHostItem>()
        try {
            writeSentence(listOf("/ip/hotspot/host/print"))
            val replies = readAllSentences()
            for (sentence in replies) {
                if (sentence.contains("!re")) {
                    val map = parseSentenceMap(sentence)
                    val rxRaw = map["bytes-in"]?.toLongOrNull() ?: 0L
                    val txRaw = map["bytes-out"]?.toLongOrNull() ?: 0L
                    list.add(
                        HotspotHostItem(
                            id = map[".id"] ?: "",
                            address = map["address"] ?: "",
                            toAddress = map["to-address"] ?: "",
                            macAddress = map["mac-address"] ?: "",
                            uptime = map["uptime"] ?: "",
                            idleTime = map["idle-time"] ?: "",
                            bytesIn = formatBytes(rxRaw),
                            bytesOut = formatBytes(txRaw),
                            bytesInRaw = rxRaw,
                            bytesOutRaw = txRaw,
                            authorized = map["authorized"] == "true",
                            bypassed = map["bypassed"] == "true",
                            comment = map["comment"] ?: ""
                        )
                    )
                }
            }
        } catch (_: Exception) { }
        list
    }

    suspend fun addHotspotIpBinding(mac: String, address: String = "", type: String = "bypassed", comment: String = "AfroBox"): Boolean = withContext(Dispatchers.IO) {
        try {
            val cmd = mutableListOf("/ip/hotspot/ip-binding/add", "=type=$type", "=comment=$comment")
            if (mac.isNotBlank()) cmd.add("=mac-address=$mac")
            if (address.isNotBlank()) cmd.add("=address=$address")
            writeSentence(cmd)
            val replies = readAllSentences()
            replies.any { it.firstOrNull() == "!done" } &&
                replies.none { it.firstOrNull() == "!trap" || it.firstOrNull() == "!fatal" }
        } catch (_: Exception) { false }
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
            val replies = readAllSentences()
            replies.any { it.firstOrNull() == "!done" } &&
                replies.none { it.firstOrNull() == "!trap" || it.firstOrNull() == "!fatal" }
        } catch (_: Exception) { false }
    }

    suspend fun executeRawSentence(words: List<String>): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        try {
            writeSentence(words)
            val replies = readAllSentences()
            val trapSentences = replies.filter { it.firstOrNull() == "!trap" || it.firstOrNull() == "!fatal" }
            val hasDone = replies.any { it.firstOrNull() == "!done" }
            if (trapSentences.isNotEmpty()) {
                val messages = trapSentences.mapNotNull { s ->
                    s.firstOrNull { it.startsWith("=message=") }?.removePrefix("=message=")?.takeIf { it.isNotBlank() }
                }
                Pair(false, messages.ifEmpty { listOf("Erreur RouterOS") }.joinToString(" ; "))
            } else if (!hasDone) {
                Pair(false, "Réponse incomplète du routeur")
            } else {
                Pair(true, "OK")
            }
        } catch (e: Exception) {
            Pair(false, e.message ?: "Erreur")
        }
    }

    suspend fun removeHotspotUser(id: String): Boolean = withContext(Dispatchers.IO) {
        try {
            writeSentence(listOf("/ip/hotspot/user/remove", "=.id=$id"))
            val replies = readAllSentences()
            replies.any { it.firstOrNull() == "!done" } &&
                replies.none { it.firstOrNull() == "!trap" || it.firstOrNull() == "!fatal" }
        } catch (_: Exception) { false }
    }

    suspend fun removeActiveUser(id: String): Boolean = withContext(Dispatchers.IO) {
        try {
            writeSentence(listOf("/ip/hotspot/active/remove", "=.id=$id"))
            val replies = readAllSentences()
            replies.any { it.firstOrNull() == "!done" } &&
                replies.none { it.firstOrNull() == "!trap" || it.firstOrNull() == "!fatal" }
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
            val replies = readAllSentences()
            replies.any { it.firstOrNull() == "!done" } &&
                replies.none { it.firstOrNull() == "!trap" || it.firstOrNull() == "!fatal" }
        } catch (_: Exception) { false }
    }

    suspend fun removePppActive(id: String): Boolean = withContext(Dispatchers.IO) {
        try {
            writeSentence(listOf("/ppp/active/remove", "=.id=$id"))
            val replies = readAllSentences()
            replies.any { it.firstOrNull() == "!done" } &&
                replies.none { it.firstOrNull() == "!trap" || it.firstOrNull() == "!fatal" }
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
            if (s.isEmpty()) break
            all.add(s)
            // RouterOS always sends !done AFTER any !trap sentences.
            // Breaking on !trap leaves the trailing !done unread in the TCP stream,
            // desynchronizing every subsequent command in the session.
            val tag = s.firstOrNull()
            if (tag == "!done" || tag == "!fatal") break
        }
        return all
    }

    private fun readLength(inStream: InputStream): Int {
        fun nextByte(): Int {
            val b = inStream.read()
            if (b == -1) throw IOException("Fin de flux inattendue")
            return b
        }
        val b1 = inStream.read()
        if (b1 == -1) return 0
        if ((b1 and 0x80) == 0) return b1
        if ((b1 and 0xC0) == 0x80) {
            val b2 = nextByte()
            return ((b1 and 0x3F) shl 8) or b2
        }
        if ((b1 and 0xE0) == 0xC0) {
            val b2 = nextByte()
            val b3 = nextByte()
            return ((b1 and 0x1F) shl 16) or (b2 shl 8) or b3
        }
        if ((b1 and 0xF0) == 0xE0) {
            val b2 = nextByte()
            val b3 = nextByte()
            val b4 = nextByte()
            return ((b1 and 0x0F) shl 24) or (b2 shl 16) or (b3 shl 8) or b4
        }
        if ((b1 and 0xF8) == 0xF0) {
            val b2 = nextByte()
            val b3 = nextByte()
            val b4 = nextByte()
            val b5 = nextByte()
            return (b2 shl 24) or (b3 shl 16) or (b4 shl 8) or b5
        }
        throw IOException("Longueur de mot RouterOS invalide : 0x${b1.toString(16)}")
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
