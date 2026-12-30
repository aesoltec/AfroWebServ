package com.aesoltec.afrowebserv.data.network

import android.content.Context
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.atomic.AtomicInteger

enum class PortScanProfile(
    val label: String,
    val description: String,
    val ports: List<Int>
) {
    NETWORK_ADMIN(
        label = "Essentiels Réseau & Admin",
        description = "SSH, HTTP/S, DNS, NTP, SNMP, VPN, WinBox, API",
        ports = listOf(21, 22, 23, 53, 80, 123, 161, 443, 500, 1701, 1723, 8080, 8291, 8443, 8728, 8729)
    ),
    COMMON_SERVICES(
        label = "Top 32 Services",
        description = "Ports système, web, bases, bureau à distance",
        ports = listOf(
            21, 22, 23, 25, 53, 80, 110, 123, 139, 143, 161, 389, 443, 445,
            514, 554, 587, 631, 993, 995, 1433, 1723, 3306, 3389, 5432,
            5900, 6379, 8000, 8080, 8291, 8443, 8728
        )
    ),
    SERVERS_DB(
        label = "Serveurs, AD & Bases",
        description = "Active Directory, SMB, RDP, VNC, MySQL, PostgreSQL, Redis",
        ports = listOf(22, 25, 53, 88, 135, 139, 389, 443, 445, 587, 636, 1433, 3306, 3389, 5432, 5900, 6379, 8080, 27017)
    ),
    WEB_CAMERAS_NAS(
        label = "Web, Caméras & NAS",
        description = "HTTP/HTTPS, RTSP, Dahua/Hikvision, Imprimantes, NAS",
        ports = listOf(80, 81, 443, 554, 1883, 1935, 3000, 5000, 5001, 7000, 8000, 8080, 8081, 8443, 8888, 9000, 9100, 37777)
    ),
    CUSTOM(
        label = "Personnalisé",
        description = "Liste ou plage libre (ex: 22,80,443,8000-8090)",
        ports = emptyList()
    )
}

enum class PortCategory {
    ADMIN_NETWORK,
    WEB,
    REMOTE_ACCESS,
    FILE_SHARE,
    DATABASE,
    MEDIA_IOT,
    INSECURE_LEGACY,
    OTHER
}

data class OpenPortService(
    val port: Int,
    val serviceName: String,
    val category: PortCategory,
    val latencyMs: Long,
    val banner: String = "",
    val isWebUi: Boolean = false
)

data class SubnetHostPorts(
    val ip: String,
    val ipOrder: Long,
    val hostLabel: String = "",
    val mac: String = "",
    val openPorts: List<OpenPortService>
) {
    val hasInsecurePort: Boolean
        get() = openPorts.any { it.category == PortCategory.INSECURE_LEGACY }

    val hasMikroTikPort: Boolean
        get() = openPorts.any { it.port == 8291 || it.port == 8728 || it.port == 8729 }

    val hasWebPort: Boolean
        get() = openPorts.any { it.isWebUi }

    val fastestLatencyMs: Long?
        get() = openPorts.minOfOrNull { it.latencyMs }

    fun bestWebUrl(): String? {
        val web = openPorts.firstOrNull { it.port == 443 }
            ?: openPorts.firstOrNull { it.port == 80 }
            ?: openPorts.firstOrNull { it.port == 8443 }
            ?: openPorts.firstOrNull { it.isWebUi }
            ?: return null
        val scheme = if (web.port in setOf(443, 8443, 5001)) "https" else "http"
        return if (web.port == 80 || web.port == 443) "$scheme://$ip" else "$scheme://$ip:${web.port}"
    }
}

sealed class PortScanEvent {
    data class Progress(
        val completedProbes: Int,
        val totalProbes: Int,
        val scannedHosts: Int,
        val totalHosts: Int,
        val hostsWithOpenPorts: List<SubnetHostPorts>
    ) : PortScanEvent()

    data class Completed(
        val hostsWithOpenPorts: List<SubnetHostPorts>,
        val totalHosts: Int,
        val totalPortsTestedPerHost: Int,
        val durationMs: Long
    ) : PortScanEvent()
}

data class ScanTargetHost(
    val ip: String,
    val label: String = "",
    val mac: String = ""
)

object PortScanSnapshotStore {
    private const val PREFS = "afro_port_scan_prefs"
    private const val KEY_LAST_JSON = "last_scan_json"

    fun saveSnapshot(context: Context, hosts: List<SubnetHostPorts>, targetSpec: String, portCount: Int) {
        val root = JSONObject().apply {
            put("timestampMs", System.currentTimeMillis())
            put("targetSpec", targetSpec)
            put("portCount", portCount)
            val arr = JSONArray()
            hosts.forEach { h ->
                arr.put(JSONObject().apply {
                    put("ip", h.ip)
                    put("ipOrder", h.ipOrder)
                    put("hostLabel", h.hostLabel)
                    put("mac", h.mac)
                    val pArr = JSONArray()
                    h.openPorts.forEach { p ->
                        pArr.put(JSONObject().apply {
                            put("port", p.port)
                            put("serviceName", p.serviceName)
                            put("category", p.category.name)
                            put("latencyMs", p.latencyMs)
                            put("banner", p.banner)
                            put("isWebUi", p.isWebUi)
                        })
                    }
                    put("openPorts", pArr)
                })
            }
            put("hosts", arr)
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LAST_JSON, root.toString())
            .apply()
    }

    fun loadLastSnapshot(context: Context): Triple<String, Long, List<SubnetHostPorts>>? {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LAST_JSON, null) ?: return null
        return runCatching {
            val root = JSONObject(raw)
            val targetSpec = root.optString("targetSpec", "")
            val ts = root.optLong("timestampMs", 0L)
            val hArr = root.optJSONArray("hosts") ?: JSONArray()
            val hosts = (0 until hArr.length()).mapNotNull { i ->
                val o = hArr.optJSONObject(i) ?: return@mapNotNull null
                val pArr = o.optJSONArray("openPorts") ?: JSONArray()
                val ports = (0 until pArr.length()).mapNotNull { j ->
                    val po = pArr.optJSONObject(j) ?: return@mapNotNull null
                    val rawCat = po.optString("category")
                    val cat = if (rawCat == "ADMIN_MIKROTIK") {
                        PortCategory.ADMIN_NETWORK
                    } else {
                        runCatching { PortCategory.valueOf(rawCat) }.getOrDefault(PortCategory.OTHER)
                    }
                    OpenPortService(
                        port = po.optInt("port"),
                        serviceName = po.optString("serviceName", "TCP"),
                        category = cat,
                        latencyMs = po.optLong("latencyMs", 0L),
                        banner = po.optString("banner", ""),
                        isWebUi = po.optBoolean("isWebUi", false)
                    )
                }
                SubnetHostPorts(
                    ip = o.optString("ip"),
                    ipOrder = o.optLong("ipOrder", 0L),
                    hostLabel = o.optString("hostLabel", ""),
                    mac = o.optString("mac", ""),
                    openPorts = ports
                )
            }
            Triple(targetSpec, ts, hosts)
        }.getOrNull()
    }
}

object SubnetPortScannerEngine {

    private const val MAX_HOSTS = 512
    private const val MAX_PORTS = 512

    fun parseTargetHosts(input: String): List<ScanTargetHost> {
        val trimmed = input.trim()
        require(trimmed.isNotEmpty()) { "Saisissez une cible CIDR (ex: 192.168.88.0/24), plage ou IP." }

        // 1. CIDR notation: a.b.c.d/prefix
        if (trimmed.contains('/')) {
            val parts = trimmed.split('/', limit = 2)
            val ip = parts[0].trim()
            val prefix = parts[1].trim().toIntOrNull()
                ?: throw IllegalArgumentException("Préfixe CIDR invalide.")
            require(prefix in 23..32) { "Plage CIDR supportée : /23 à /32 (max $MAX_HOSTS hôtes)." }
            val ipLong = ScannerEngine.ipToLong(ip)
            val mask = if (prefix == 0) 0L else (0xFFFFFFFFL shl (32 - prefix)) and 0xFFFFFFFFL
            val net = ipLong and mask
            val broadcast = net or (mask.inv() and 0xFFFFFFFFL)
            val start = if (prefix <= 30) net + 1 else net
            val end = if (prefix <= 30) broadcast - 1 else broadcast
            val count = (end - start + 1)
            require(count <= MAX_HOSTS) { "Plage limitée à $MAX_HOSTS hôtes simultanés ($count demandés)." }
            return (start..end).map { ScanTargetHost(ScannerEngine.longToIp(it)) }
        }

        // 2. Range notation: 192.168.88.1-192.168.88.50 OR 192.168.88.1-50
        if (trimmed.contains('-')) {
            val parts = trimmed.split('-', limit = 2)
            val left = parts[0].trim()
            val rightRaw = parts[1].trim()
            val start = ScannerEngine.ipToLong(left)
            val end = if (rightRaw.contains('.')) {
                ScannerEngine.ipToLong(rightRaw)
            } else {
                val lastOctet = rightRaw.toIntOrNull()
                    ?: throw IllegalArgumentException("Fin de plage invalide ($rightRaw)")
                require(lastOctet in 0..255) { "Octet de fin hors limite ($lastOctet)" }
                val prefix = left.substringBeforeLast('.')
                ScannerEngine.ipToLong("$prefix.$lastOctet")
            }
            require(end >= start) { "L'adresse de fin doit être supérieure ou égale au début." }
            val count = end - start + 1
            require(count <= MAX_HOSTS) { "Plage limitée à $MAX_HOSTS hôtes ($count demandés)." }
            return (start..end).map { ScanTargetHost(ScannerEngine.longToIp(it)) }
        }

        // 3. Comma-separated IPs or single IP
        val tokens = trimmed.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        require(tokens.size <= MAX_HOSTS) { "Maximum $MAX_HOSTS hôtes par analyse." }
        return tokens.map { ip ->
            ScannerEngine.ipToLong(ip) // validates IPv4
            ScanTargetHost(ip)
        }.distinctBy { it.ip }
    }

    fun parseCustomPorts(spec: String): List<Int> {
        val result = linkedSetOf<Int>()
        spec.split(',', ';', ' ').map { it.trim() }.filter { it.isNotEmpty() }.forEach { token ->
            if (token.contains('-')) {
                val bounds = token.split('-', limit = 2)
                val a = bounds[0].trim().toIntOrNull() ?: throw IllegalArgumentException("Port invalide : $token")
                val b = bounds[1].trim().toIntOrNull() ?: throw IllegalArgumentException("Port invalide : $token")
                require(a in 1..65535 && b in 1..65535 && b >= a) { "Plage de ports invalide : $token" }
                require(b - a <= MAX_PORTS) { "Plage trop large ($token, max $MAX_PORTS ports)" }
                for (p in a..b) {
                    result.add(p)
                    if (result.size >= MAX_PORTS) break
                }
            } else {
                val p = token.toIntOrNull() ?: throw IllegalArgumentException("Port invalide : $token")
                require(p in 1..65535) { "Port hors limite (1..65535) : $p" }
                result.add(p)
            }
            require(result.size <= MAX_PORTS) { "Maximum $MAX_PORTS ports par profil personnalisé." }
        }
        require(result.isNotEmpty()) { "Indiquez au moins un port TCP (ex: 22,80,443,8291)." }
        return result.toList().sorted()
    }

    fun describeService(port: Int): Triple<String, PortCategory, Boolean> = when (port) {
        21 -> Triple("FTP", PortCategory.INSECURE_LEGACY, false)
        22 -> Triple("SSH", PortCategory.REMOTE_ACCESS, false)
        23 -> Triple("Telnet", PortCategory.INSECURE_LEGACY, false)
        25 -> Triple("SMTP", PortCategory.OTHER, false)
        53 -> Triple("DNS", PortCategory.ADMIN_NETWORK, false)
        80 -> Triple("HTTP", PortCategory.WEB, true)
        81 -> Triple("HTTP Alt", PortCategory.WEB, true)
        88 -> Triple("Kerberos (AD)", PortCategory.ADMIN_NETWORK, false)
        110 -> Triple("POP3", PortCategory.INSECURE_LEGACY, false)
        123 -> Triple("NTP", PortCategory.ADMIN_NETWORK, false)
        135 -> Triple("MS-RPC", PortCategory.FILE_SHARE, false)
        139 -> Triple("NetBIOS", PortCategory.FILE_SHARE, false)
        143 -> Triple("IMAP", PortCategory.OTHER, false)
        161 -> Triple("SNMP-TCP", PortCategory.ADMIN_NETWORK, false)
        389 -> Triple("LDAP (AD)", PortCategory.ADMIN_NETWORK, false)
        443 -> Triple("HTTPS", PortCategory.WEB, true)
        445 -> Triple("SMB / Samba", PortCategory.FILE_SHARE, false)
        500 -> Triple("ISAKMP", PortCategory.ADMIN_NETWORK, false)
        514 -> Triple("Syslog/RSH", PortCategory.OTHER, false)
        554 -> Triple("RTSP Caméra", PortCategory.MEDIA_IOT, false)
        587 -> Triple("SMTP-TLS", PortCategory.OTHER, false)
        631 -> Triple("IPP Imprimante", PortCategory.MEDIA_IOT, false)
        636 -> Triple("LDAPS", PortCategory.ADMIN_NETWORK, false)
        993 -> Triple("IMAPS", PortCategory.OTHER, false)
        995 -> Triple("POP3S", PortCategory.OTHER, false)
        1433 -> Triple("SQL Server", PortCategory.DATABASE, false)
        1701 -> Triple("L2TP", PortCategory.ADMIN_NETWORK, false)
        1723 -> Triple("PPTP VPN", PortCategory.INSECURE_LEGACY, false)
        1883 -> Triple("MQTT IoT", PortCategory.MEDIA_IOT, false)
        1935 -> Triple("RTMP Stream", PortCategory.MEDIA_IOT, false)
        2000 -> Triple("Bandwidth Test", PortCategory.ADMIN_NETWORK, false)
        3000 -> Triple("Web App (3000)", PortCategory.WEB, true)
        3306 -> Triple("MySQL / MariaDB", PortCategory.DATABASE, false)
        3389 -> Triple("RDP Bureau", PortCategory.REMOTE_ACCESS, false)
        5000 -> Triple("NAS / UPnP", PortCategory.WEB, true)
        5001 -> Triple("NAS HTTPS", PortCategory.WEB, true)
        5432 -> Triple("PostgreSQL", PortCategory.DATABASE, false)
        5555 -> Triple("Android ADB", PortCategory.REMOTE_ACCESS, false)
        5900 -> Triple("VNC", PortCategory.REMOTE_ACCESS, false)
        6379 -> Triple("Redis", PortCategory.DATABASE, false)
        7000 -> Triple("AirPlay / Stream", PortCategory.MEDIA_IOT, false)
        8000 -> Triple("HTTP / DVR", PortCategory.WEB, true)
        8080 -> Triple("HTTP Proxy / Web", PortCategory.WEB, true)
        8081 -> Triple("HTTP Alt (8081)", PortCategory.WEB, true)
        8291 -> Triple("MikroTik WinBox", PortCategory.ADMIN_NETWORK, false)
        8443 -> Triple("HTTPS Alt", PortCategory.WEB, true)
        8728 -> Triple("API RouterOS", PortCategory.ADMIN_NETWORK, false)
        8729 -> Triple("API-SSL MikroTik", PortCategory.ADMIN_NETWORK, false)
        8888 -> Triple("HTTP Alt (8888)", PortCategory.WEB, true)
        8999 -> Triple("RouterOS Alt", PortCategory.ADMIN_NETWORK, false)
        9000 -> Triple("Admin / Portainer", PortCategory.WEB, true)
        9100 -> Triple("Imprimante RAW", PortCategory.MEDIA_IOT, false)
        27017 -> Triple("MongoDB", PortCategory.DATABASE, false)
        37777 -> Triple("Dahua NVR/DVR", PortCategory.MEDIA_IOT, false)
        else -> Triple("TCP $port", PortCategory.OTHER, false)
    }

    suspend fun discoverLocalLanHosts(): Pair<List<ScanTargetHost>, String?> = withContext(Dispatchers.IO) {
        val map = linkedMapOf<String, ScanTargetHost>()
        val gw = NetsUtil.getSuggestedRouterIp()
        if (!gw.isNullOrBlank()) {
            map[gw] = ScanTargetHost(gw, "Passerelle LAN", "")
        }

        // 1. Kernel neighbor table via `/system/bin/ip neigh`
        runCatching {
            val proc = ProcessBuilder("/system/bin/ip", "neigh", "show").redirectErrorStream(true).start()
            val lines = BufferedReader(InputStreamReader(proc.inputStream)).use { it.readLines() }
            proc.waitFor()
            val macRegex = Regex("""([0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}""")
            lines.forEach { line ->
                val parts = line.trim().split(Regex("\\s+"))
                val ip = parts.firstOrNull().orEmpty()
                if (ip.count { it == '.' } == 3 && !ip.startsWith("127.") &&
                    !line.contains("FAILED", ignoreCase = true)
                ) {
                    val mac = macRegex.find(line)?.value?.uppercase(Locale.ROOT).orEmpty()
                    if (ip !in map) {
                        map[ip] = ScanTargetHost(ip, if (ip == gw) "Passerelle LAN" else "Voisin ARP", mac)
                    } else if (mac.isNotEmpty()) {
                        map[ip] = map[ip]!!.copy(mac = mac)
                    }
                }
            }
        }

        // 2. Fallback `/proc/net/arp`
        runCatching {
            val f = java.io.File("/proc/net/arp")
            if (f.canRead()) {
                f.readLines().drop(1).forEach { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    if (cols.size >= 4) {
                        val ip = cols[0]
                        val mac = cols[3].uppercase(Locale.ROOT)
                        if (ip.count { it == '.' } == 3 && mac != "00:00:00:00:00:00" && ip !in map) {
                            map[ip] = ScanTargetHost(ip, "ARP Local", mac)
                        }
                    }
                }
            }
        }

        if (map.isEmpty()) {
            return@withContext emptyList<ScanTargetHost>() to "Aucun hôte trouvé dans la table ARP locale. Lancez directement le scan CIDR."
        }
        map.values.sortedBy { runCatching { ScannerEngine.ipToLong(it.ip) }.getOrDefault(0L) }.take(MAX_HOSTS) to null
    }

    suspend fun fetchMikroTikConnectedHosts(site: MikhmonSite): Pair<List<ScanTargetHost>, String?> =
        withContext(Dispatchers.IO) {
            val client = RouterOsApiClient.forSite(site, timeoutMs = 3000)
            if (!client.connectAndLogin(site.user, site.pass)) {
                client.close()
                return@withContext emptyList<ScanTargetHost>() to "Routeur ${site.name} (${site.ip}) injoignable."
            }
            try {
                val map = linkedMapOf<String, ScanTargetHost>()
                map[site.ip] = ScanTargetHost(site.ip, "${site.name} (Routeur)")

                client.queryMaps("/ip/hotspot/active/print").forEach { row ->
                    val ip = row["address"].orEmpty().trim()
                    if (ip.isNotEmpty() && runCatching { ScannerEngine.ipToLong(ip) }.isSuccess) {
                        val user = row["user"]?.takeIf { it.isNotBlank() } ?: "Client Hotspot"
                        map[ip] = ScanTargetHost(ip, user, row["mac-address"].orEmpty())
                    }
                }
                client.queryMaps("/ip/dhcp-server/lease/print").forEach { row ->
                    val ip = (row["active-address"] ?: row["address"]).orEmpty().trim()
                    if (ip.isNotEmpty() && runCatching { ScannerEngine.ipToLong(ip) }.isSuccess && ip !in map) {
                        val name = row["host-name"]?.takeIf { it.isNotBlank() }
                            ?: row["comment"]?.takeIf { it.isNotBlank() }
                            ?: "Bail DHCP"
                        map[ip] = ScanTargetHost(ip, name, (row["active-mac-address"] ?: row["mac-address"]).orEmpty())
                    }
                }
                client.queryMaps("/ip/arp/print").forEach { row ->
                    val ip = row["address"].orEmpty().trim()
                    if (ip.isNotEmpty() && runCatching { ScannerEngine.ipToLong(ip) }.isSuccess && ip !in map) {
                        map[ip] = ScanTargetHost(ip, row["interface"] ?: "ARP", row["mac-address"].orEmpty())
                    }
                }
                map.values.take(MAX_HOSTS) to null
            } finally {
                client.close()
            }
        }

    fun scanSubnetPortsFlow(
        targets: List<ScanTargetHost>,
        ports: List<Int>,
        timeoutMs: Int = 550
    ): Flow<PortScanEvent> = channelFlow {
        val startMs = System.currentTimeMillis()
        val uniqueTargets = targets.distinctBy { it.ip }.take(MAX_HOSTS)
        val uniquePorts = ports.distinct().sorted().take(MAX_PORTS)
        val totalProbes = uniqueTargets.size * uniquePorts.size
        val completedProbes = AtomicInteger(0)
        val scannedHosts = AtomicInteger(0)

        val discoveredMap = ConcurrentHashMap<String, SubnetHostPorts>()
        // Bound concurrent sockets carefully so Android FD limits are never exceeded
        val socketSemaphore = Semaphore(48)

        withContext(Dispatchers.IO) {
            coroutineScope {
                val hostJobs = uniqueTargets.map { target ->
                    async {
                        val ipLong = runCatching { ScannerEngine.ipToLong(target.ip) }.getOrDefault(0L)
                        val foundPorts = mutableListOf<OpenPortService>()
                        coroutineScope {
                            val portJobs = uniquePorts.map { port ->
                                async {
                                    socketSemaphore.withPermit {
                                        val res = probeSinglePort(target.ip, port, timeoutMs)
                                        val done = completedProbes.incrementAndGet()
                                        if (res != null) {
                                            synchronized(foundPorts) {
                                                foundPorts.add(res)
                                            }
                                        }
                                        if (res != null || done % 24 == 0 || done == totalProbes) {
                                            if (res != null) {
                                                val sortedPorts = synchronized(foundPorts) { foundPorts.sortedBy { it.port } }
                                                discoveredMap[target.ip] = SubnetHostPorts(
                                                    ip = target.ip,
                                                    ipOrder = ipLong,
                                                    hostLabel = target.label,
                                                    mac = target.mac,
                                                    openPorts = sortedPorts
                                                )
                                            }
                                            trySend(
                                                PortScanEvent.Progress(
                                                    completedProbes = done,
                                                    totalProbes = totalProbes,
                                                    scannedHosts = scannedHosts.get(),
                                                    totalHosts = uniqueTargets.size,
                                                    hostsWithOpenPorts = discoveredMap.values.sortedBy { it.ipOrder }
                                                )
                                            )
                                        }
                                    }
                                }
                            }
                            portJobs.awaitAll()
                        }

                        if (foundPorts.isNotEmpty()) {
                            val resolvedName = if (target.label.isNotBlank()) {
                                target.label
                            } else {
                                runCatching {
                                    val host = InetAddress.getByName(target.ip).hostName
                                    if (host == target.ip) "" else host
                                }.getOrDefault("")
                            }
                            discoveredMap[target.ip] = SubnetHostPorts(
                                ip = target.ip,
                                ipOrder = ipLong,
                                hostLabel = resolvedName,
                                mac = target.mac,
                                openPorts = foundPorts.sortedBy { it.port }
                            )
                        }
                        val hostDone = scannedHosts.incrementAndGet()
                        trySend(
                            PortScanEvent.Progress(
                                completedProbes = completedProbes.get(),
                                totalProbes = totalProbes,
                                scannedHosts = hostDone,
                                totalHosts = uniqueTargets.size,
                                hostsWithOpenPorts = discoveredMap.values.sortedBy { it.ipOrder }
                            )
                        )
                    }
                }
                hostJobs.awaitAll()
            }

            val finalHosts = discoveredMap.values.sortedBy { it.ipOrder }
            trySend(
                PortScanEvent.Completed(
                    hostsWithOpenPorts = finalHosts,
                    totalHosts = uniqueTargets.size,
                    totalPortsTestedPerHost = uniquePorts.size,
                    durationMs = System.currentTimeMillis() - startMs
                )
            )
        }
    }

    private fun probeSinglePort(ip: String, port: Int, timeoutMs: Int): OpenPortService? {
        val t0 = System.nanoTime()
        return try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(ip, port), timeoutMs)
                val rttMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                val (svcName, cat, isWeb) = describeService(port)
                val banner = grabBanner(socket, ip, port, isWeb)
                OpenPortService(
                    port = port,
                    serviceName = svcName,
                    category = cat,
                    latencyMs = rttMs,
                    banner = banner,
                    isWebUi = isWeb
                )
            }
        } catch (_: Exception) {
            null
        }
    }

    private fun grabBanner(socket: Socket, ip: String, port: Int, isWeb: Boolean): String {
        return runCatching {
            socket.soTimeout = 380
            when {
                // HTTP-like ports: ask for headers / server identity
                isWeb && port !in setOf(443, 8443, 5001) -> {
                    val out = socket.getOutputStream()
                    out.write("HEAD / HTTP/1.0\r\nHost: $ip\r\nUser-Agent: AfroWebServ/1.0\r\n\r\n".toByteArray(Charsets.US_ASCII))
                    out.flush()
                    val reader = BufferedReader(InputStreamReader(socket.getInputStream(), Charsets.ISO_8859_1))
                    var statusLine = ""
                    var serverHeader = ""
                    for (lineIdx in 0..10) {
                        val line = reader.readLine() ?: break
                        if (line.isBlank()) break
                        if (lineIdx == 0 && line.startsWith("HTTP/")) {
                            statusLine = line.substringAfter(' ').trim().take(28)
                        } else if (line.startsWith("Server:", ignoreCase = true)) {
                            serverHeader = line.substringAfter(':').trim().take(42)
                        }
                    }
                    listOf(statusLine, serverHeader).filter { it.isNotBlank() }.joinToString(" · ")
                }
                port == 21 || port == 22 || port == 25 || port == 110 || port == 143 || port == 587 -> {
                    val buf = ByteArray(160)
                    val read = socket.getInputStream().read(buf)
                    if (read > 0) {
                        String(buf, 0, read, Charsets.UTF_8)
                            .lineSequence()
                            .firstOrNull { it.isNotBlank() }
                            .orEmpty()
                            .replace(Regex("[\\p{Cntrl}]"), "")
                            .trim()
                            .take(60)
                    } else ""
                }
                port == 8291 -> "WinBox Management"
                port == 8728 -> "RouterOS Binary API"
                port == 8729 -> "RouterOS TLS API"
                port in setOf(443, 8443, 5001) -> "HTTPS / TLS"
                else -> ""
            }
        }.getOrDefault("")
    }

    fun exportCsv(hosts: List<SubnetHostPorts>, targetSpec: String = ""): String {
        val sb = StringBuilder()
        fun esc(s: String) = com.aesoltec.afrowebserv.data.util.CsvUtils.quote(s)
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val totalPorts = hosts.sumOf { it.openPorts.size }
        sb.append("# Rapport Scan Ports TCP AfroWebServ,$now\n")
        if (targetSpec.isNotBlank()) {
            sb.append("# Cible,${esc(targetSpec)},")
        } else {
            sb.append("# ")
        }
        sb.append("Hotes_Actifs,${hosts.size},Total_Ports_Ouverts,$totalPorts\n")
        sb.append("IP,Nom_Hote,MAC,Port,Service,Categorie,Latence_ms,Banniere\n")
        hosts.forEach { h ->
            h.openPorts.forEach { p ->
                sb.append(
                    listOf(
                        esc(h.ip),
                        esc(h.hostLabel),
                        esc(h.mac),
                        p.port.toString(),
                        esc(p.serviceName),
                        esc(p.category.name),
                        p.latencyMs.toString(),
                        esc(p.banner)
                    ).joinToString(",")
                ).append('\n')
            }
        }
        return sb.toString()
    }

    fun exportJson(hosts: List<SubnetHostPorts>, targetSpec: String): String {
        val root = JSONObject().apply {
            put("generatedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date()))
            put("target", targetSpec)
            put("activeHosts", hosts.size)
            put("totalOpenPorts", hosts.sumOf { it.openPorts.size })
            val arr = JSONArray()
            hosts.forEach { h ->
                arr.put(JSONObject().apply {
                    put("ip", h.ip)
                    put("hostLabel", h.hostLabel)
                    put("mac", h.mac)
                    val pArr = JSONArray()
                    h.openPorts.forEach { p ->
                        pArr.put(JSONObject().apply {
                            put("port", p.port)
                            put("service", p.serviceName)
                            put("category", p.category.name)
                            put("latencyMs", p.latencyMs)
                            put("banner", p.banner)
                        })
                    }
                    put("openPorts", pArr)
                })
            }
            put("hosts", arr)
        }
        return root.toString(2)
    }
}
