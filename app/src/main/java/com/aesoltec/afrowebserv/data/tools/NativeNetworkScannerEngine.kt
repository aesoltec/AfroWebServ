package com.aesoltec.afrowebserv.data.tools

import com.aesoltec.afrowebserv.data.security.assessment.AuditScopePolicy
import com.aesoltec.afrowebserv.data.security.assessment.ScopeValidationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import java.net.Inet4Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

internal object NativeNetworkScannerEngine {

    private data class OpenPortResult(
        val port: Int,
        val banner: String
    )

    private val LAN_PROBE_PORTS = listOf(22, 80, 443, 445, 3389, 8080, 8291)
    private val HTTP_BANNER_PORTS = setOf(80, 8000, 8080, 8081, 8443, 8888, 3000, 5000, 9000)

    suspend fun runTcpDnsAndLanInventory(
        tool: ToolDefinition,
        params: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean,
        targetValidator: (String, AuditScopePolicy?, Boolean, Boolean) -> ScopeValidationResult,
        appendConsole: (String) -> Unit,
        updateProgress: (Float) -> Unit
    ): NativeDiagnosticJsonPayload = coroutineScope {
        val rawTarget = params["target"].orEmpty().trim()
        val ports = ToolParameterValidator.parsePortList(
            params["ports"].orEmpty().ifBlank { "22,53,80,443,445,3306,5432,6379,8080,8291" }
        )
        val timeoutMs = (params["timeout_ms"]?.toIntOrNull() ?: 900).coerceIn(200, 5000)
        val reverseDns = params["reverse_dns"]?.lowercase(Locale.ROOT) != "false"
        val grabBanners = params["grab_banners"]?.lowercase(Locale.ROOT) != "false"
        val scanLanFlag = params["scan_lan"]?.lowercase(Locale.ROOT) == "true" ||
            rawTarget.equals("auto", ignoreCase = true) ||
            rawTarget.equals("lan", ignoreCase = true) ||
            rawTarget.isBlank()

        val findings = mutableListOf<ToolParsedFinding>()
        var discoveredHosts: List<String> = emptyList()

        if (scanLanFlag) {
            appendConsole("[LAN] Détection du sous-réseau Wi-Fi / LAN local…")
            val localIpv4 = detectPreferredLocalIpv4()
            if (localIpv4 != null) {
                val prefix = localIpv4.substringBeforeLast('.')
                appendConsole("[LAN] Interface active : $localIpv4 · Balayage rapide $prefix.1-254…")
                discoveredHosts = discoverActiveLanHosts(prefix, localIpv4, appendConsole)
                findings += ToolParsedFinding(
                    title = "Découverte LAN Wi-Fi (${discoveredHosts.size} hôte(s) actif(s))",
                    severity = FindingSeverity.INFO,
                    details = if (discoveredHosts.isEmpty()) {
                        "Interface locale : $localIpv4 ($prefix.0/24). Aucun autre hôte n'a répondu sur les ports de découverte."
                    } else {
                        "Sous-réseau $prefix.0/24 · Hôtes actifs : ${discoveredHosts.take(25).joinToString(", ")}"
                    }
                )
            } else {
                appendConsole("[LAN] Aucune interface IPv4 LAN privée détectée (Wi-Fi désactivé ?).")
            }
        }

        val effectiveTarget = when {
            rawTarget.isNotBlank() &&
                !rawTarget.equals("auto", ignoreCase = true) &&
                !rawTarget.equals("lan", ignoreCase = true) -> rawTarget
            discoveredHosts.isNotEmpty() -> discoveredHosts.first()
            else -> detectPreferredLocalIpv4() ?: "127.0.0.1"
        }

        appendConsole("[SCOPE] Validation de la cible $effectiveTarget…")
        if (tool.requiresScopeAuthorization) {
            val scopeCheck = targetValidator(effectiveTarget, scopePolicy, authorizationConfirmed, true)
            if (!scopeCheck.allowed) {
                throw SecurityException(scopeCheck.rejectionReason ?: "Cible hors périmètre autorisé.")
            }
            appendConsole("[SCOPE] Périmètre validé : ${scopeCheck.matchedRule}")
        }

        appendConsole("[DNS] Résolution de $effectiveTarget…")
        val resolvedAddresses = InetAddress.getAllByName(effectiveTarget).toList()
        val primaryIp = resolvedAddresses.firstOrNull()?.hostAddress ?: effectiveTarget
        val ptrName = if (reverseDns) {
            runCatching { resolvedAddresses.firstOrNull()?.canonicalHostName }.getOrNull()
        } else null

        appendConsole("[DNS] Adresses résolues : ${resolvedAddresses.joinToString { it.hostAddress.orEmpty() }}")
        if (!ptrName.isNullOrBlank()) {
            appendConsole("[DNS] Nom canonique (PTR) : $ptrName")
        }

        findings += ToolParsedFinding(
            title = "Résolution DNS ($effectiveTarget)",
            severity = FindingSeverity.INFO,
            details = "IP(s) : ${resolvedAddresses.joinToString { it.hostAddress.orEmpty() }}" +
                (ptrName?.let { " | PTR : $it" } ?: "")
        )

        val semaphore = Semaphore(32)
        val doneCount = AtomicInteger(0)
        val total = ports.size.coerceAtLeast(1)

        appendConsole("[TCP] Scan concurrent de ${ports.size} port(s) sur $primaryIp (bannières=$grabBanners, timeout=${timeoutMs} ms)…")
        val openPorts = ports.map { port ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    if (!isActive) return@withPermit null
                    val result = probeTcpPortAndBanner(primaryIp, port, timeoutMs, grabBanners)
                    val completed = doneCount.incrementAndGet()
                    updateProgress(0.25f + (0.7f * completed.toFloat() / total.toFloat()))
                    if (result != null) {
                        val bannerSuffix = if (result.banner.isNotBlank()) " · Bannière: ${result.banner}" else ""
                        appendConsole("[TCP] Port ${result.port}/tcp OUVERT (${serviceLabel(result.port)})$bannerSuffix")
                    }
                    result
                }
            }
        }.awaitAll().filterNotNull().sortedBy { it.port }

        for (open in openPorts) {
            val svc = serviceLabel(open.port)
            val (sev, rec) = when (open.port) {
                21, 23 -> FindingSeverity.CRITICAL to "Désactiver le protocole en clair ($svc) au profit de SFTP/SSH."
                389 -> FindingSeverity.MEDIUM to "Privilégier LDAPS (636) ou StartTLS et imposer la signature LDAP."
                445, 3389 -> FindingSeverity.MEDIUM to "Restreindre $svc au VPN/VLAN d'administration et vérifier la signature SMB/NLA."
                1433, 1521, 3306, 5432, 6379, 27017 -> FindingSeverity.MEDIUM to "Vérifier que la base ($svc) n'est pas exposée hors VLAN applicatif."
                80, 8080, 8728 -> FindingSeverity.LOW to "Vérifier si HTTPS/API-SSL (443/8729) peut remplacer l'accès en clair."
                else -> FindingSeverity.INFO to "Service détecté à l'écoute ; vérifier le contrôle d'accès."
            }
            val bannerPart = if (open.banner.isNotBlank()) " · Bannière : ${open.banner}" else ""
            findings += ToolParsedFinding(
                title = "Port ${open.port}/tcp ouvert ($svc)",
                severity = sev,
                details = "Hôte : $primaryIp · Service usuel : $svc$bannerPart",
                recommendation = rec
            )
        }

        if (openPorts.isEmpty()) {
            findings += ToolParsedFinding(
                title = "Aucun port ouvert parmi la liste testée",
                severity = FindingSeverity.INFO,
                details = "Hôte : $primaryIp · Ports testés : ${ports.joinToString(",")}"
            )
        }

        NativeDiagnosticJsonPayload(
            toolId = tool.id,
            target = "$effectiveTarget ($primaryIp)",
            status = "${openPorts.size} port(s) ouvert(s) sur ${ports.size}",
            summary = "Inventaire DNS, bannières TCP & LAN terminé sur $effectiveTarget : ${openPorts.size} port(s) ouvert(s).",
            items = findings
        )
    }

    private suspend fun discoverActiveLanHosts(
        prefix: String,
        selfIp: String,
        appendConsole: (String) -> Unit
    ): List<String> = coroutineScope {
        val semaphore = Semaphore(32)
        (1..254).map { octet ->
            val candidate = "$prefix.$octet"
            async(Dispatchers.IO) {
                if (candidate == selfIp) return@async null
                semaphore.withPermit {
                    if (!isActive) return@withPermit null
                    val reachable = LAN_PROBE_PORTS.any { port ->
                        runCatching {
                            Socket().use { s ->
                                s.connect(InetSocketAddress(candidate, port), 180)
                                true
                            }
                        }.getOrDefault(false)
                    }
                    if (reachable) {
                        appendConsole("[LAN] Hôte actif détecté : $candidate")
                        candidate
                    } else {
                        null
                    }
                }
            }
        }.awaitAll().filterNotNull()
    }

    internal fun detectPreferredLocalIpv4(): String? = runCatching {
        val interfaces = NetworkInterface.getNetworkInterfaces()?.toList().orEmpty()
        val candidates = mutableListOf<Pair<String, String>>()
        for (iface in interfaces) {
            if (!iface.isUp || iface.isLoopback) continue
            val name = iface.name.orEmpty().lowercase(Locale.ROOT)
            for (addr in iface.inetAddresses.toList()) {
                if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                    val ip = addr.hostAddress.orEmpty()
                    if (ip.isNotBlank()) candidates += name to ip
                }
            }
        }
        candidates.firstOrNull { it.first.startsWith("wlan") }?.second
            ?: candidates.firstOrNull()?.second
    }.getOrNull()

    private fun probeTcpPortAndBanner(
        host: String,
        port: Int,
        timeoutMs: Int,
        grabBanner: Boolean
    ): OpenPortResult? = runCatching {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(host, port), timeoutMs)
            if (!grabBanner) return@use OpenPortResult(port, "")

            socket.soTimeout = minOf(timeoutMs, 1000)
            val buffer = ByteArray(256)
            val input = socket.getInputStream()

            // Lecture passive immédiate (SSH, FTP, SMTP, MySQL, Redis...)
            var readLen = runCatching {
                if (port !in HTTP_BANNER_PORTS) input.read(buffer) else -1
            }.getOrDefault(-1)

            // Si aucun salut initial ou port HTTP, envoyer une sonde HEAD minimale
            if (readLen <= 0 && port in HTTP_BANNER_PORTS) {
                runCatching {
                    val out = socket.getOutputStream()
                    out.write("HEAD / HTTP/1.0\r\nHost: $host\r\n\r\n".toByteArray(Charsets.US_ASCII))
                    out.flush()
                    readLen = input.read(buffer)
                }
            }

            val banner = if (readLen > 0) {
                sanitizeBanner(String(buffer, 0, readLen, Charsets.UTF_8))
            } else {
                ""
            }
            OpenPortResult(port, banner)
        }
    }.getOrNull()

    internal fun sanitizeBanner(raw: String): String {
        val cleaned = raw
            .replace("\r\n", " | ")
            .replace('\n', ' ')
            .replace('\r', ' ')
            .map { ch -> if (ch.code in 32..126) ch else ' ' }
            .joinToString("")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.take(120)
    }

    internal fun serviceLabel(port: Int): String = when (port) {
        21 -> "FTP"
        22 -> "SSH"
        23 -> "Telnet"
        25 -> "SMTP"
        53 -> "DNS"
        80 -> "HTTP"
        88 -> "Kerberos"
        110 -> "POP3"
        123 -> "NTP"
        135 -> "MS-RPC"
        139 -> "NetBIOS"
        143 -> "IMAP"
        161 -> "SNMP"
        389 -> "LDAP"
        443 -> "HTTPS"
        445 -> "SMB"
        464 -> "Kerberos-Passwd"
        636 -> "LDAPS"
        1433 -> "MSSQL"
        1521 -> "Oracle"
        3268 -> "AD-GlobalCatalog"
        3269 -> "AD-GlobalCatalog-SSL"
        3306 -> "MySQL/MariaDB"
        3389 -> "RDP"
        5432 -> "PostgreSQL"
        6379 -> "Redis"
        8080 -> "HTTP-Alt"
        8291 -> "Winbox"
        8443 -> "HTTPS-Alt"
        8728 -> "RouterOS-API"
        8729 -> "RouterOS-API-SSL"
        9000 -> "PHP-FPM / App"
        27017 -> "MongoDB"
        else -> "TCP/$port"
    }
}
