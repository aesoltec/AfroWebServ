package com.aesoltec.afrowebserv.data.tools

import com.aesoltec.afrowebserv.data.security.assessment.AuditScopePolicy
import com.aesoltec.afrowebserv.data.security.assessment.ScopePolicyValidator
import com.aesoltec.afrowebserv.data.security.assessment.ScopeValidationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import okhttp3.Request
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.cert.X509Certificate
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

@Serializable
internal data class NativeDiagnosticJsonPayload(
    val toolId: String,
    val target: String,
    val summary: String,
    val status: String,
    val items: List<ToolParsedFinding>
)

/**
 * Moteur 1 : Diagnostic réseau et HTTP/TLS natif en Kotlin pur (OkHttp + Coroutines + Socket).
 * Fonctionne sans root et valide chaque cible via [ScopePolicyValidator] avant connexion.
 */
class NativeDiagnosticExecutor(
    private val targetValidator: (String, AuditScopePolicy?, Boolean, Boolean) -> ScopeValidationResult =
        { rawTarget, scope, confirmed, resolveDns ->
            ScopePolicyValidator.validateTarget(rawTarget, scope, confirmed, resolveDns)
        }
) : ToolExecutor {

    private val _executionState = MutableStateFlow(ToolExecutionState())
    override val executionState: StateFlow<ToolExecutionState> = _executionState.asStateFlow()

    private val json = Json { prettyPrint = true }

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var cancelledByUser: Boolean = false

    override suspend fun execute(
        tool: ToolDefinition,
        validatedParams: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean
    ): ToolExecutionResult = withContext(Dispatchers.IO) {
        cancelledByUser = false
        activeJob = currentCoroutineContext()[Job]
        val startMs = System.currentTimeMillis()
        _executionState.value = ToolExecutionState(
            status = ToolRunStatus.RUNNING,
            progress = 0.05f,
            consoleLines = listOf("[NATIF] Initialisation de ${tool.name}…"),
            startedAtMs = startMs
        )

        try {
            val payload = when (tool.nativeAction) {
                "http_tls_headers" -> runHttpTlsAudit(tool, validatedParams, scopePolicy, authorizationConfirmed)
                "tcp_dns_inventory" -> runTcpDnsInventory(tool, validatedParams, scopePolicy, authorizationConfirmed)
                else -> throw IllegalArgumentException("Action native non prise en charge : ${tool.nativeAction.ifBlank { tool.id }}")
            }

            val rawJson = json.encodeToString(payload)
            val finishedMs = System.currentTimeMillis()
            appendConsole("[NATIF] Diagnostic terminé en ${finishedMs - startMs} ms (${payload.items.size} points contrôlés).")
            _executionState.update {
                it.copy(
                    status = ToolRunStatus.COMPLETED,
                    progress = 1f,
                    rawOutput = rawJson,
                    finishedAtMs = finishedMs
                )
            }
            ToolExecutionResult(
                status = ToolRunStatus.COMPLETED,
                rawOutput = rawJson,
                consoleLog = _executionState.value.consoleLines.joinToString("\n"),
                durationMs = finishedMs - startMs
            )
        } catch (ce: CancellationException) {
            val finishedMs = System.currentTimeMillis()
            val status = if (cancelledByUser) ToolRunStatus.CANCELLED else ToolRunStatus.FAILED
            appendConsole("[NATIF] Exécution interrompue.")
            _executionState.update {
                it.copy(
                    status = status,
                    errorMessage = if (cancelledByUser) "Arrêt demandé par l'opérateur." else ce.message,
                    finishedAtMs = finishedMs
                )
            }
            ToolExecutionResult(
                status = status,
                rawOutput = _executionState.value.rawOutput,
                consoleLog = _executionState.value.consoleLines.joinToString("\n"),
                errorMessage = _executionState.value.errorMessage,
                durationMs = finishedMs - startMs
            )
        } catch (ex: Exception) {
            val finishedMs = System.currentTimeMillis()
            val msg = ex.message ?: "Erreur diagnostic natif"
            appendConsole("[ERREUR] $msg")
            _executionState.update {
                it.copy(
                    status = ToolRunStatus.FAILED,
                    errorMessage = msg,
                    finishedAtMs = finishedMs
                )
            }
            ToolExecutionResult(
                status = ToolRunStatus.FAILED,
                rawOutput = _executionState.value.rawOutput,
                consoleLog = _executionState.value.consoleLines.joinToString("\n"),
                errorMessage = msg,
                durationMs = finishedMs - startMs
            )
        } finally {
            activeJob = null
        }
    }

    override fun stop() {
        cancelledByUser = true
        activeJob?.cancel()
    }

    private fun runHttpTlsAudit(
        tool: ToolDefinition,
        params: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean
    ): NativeDiagnosticJsonPayload {
        val url = params["url"].orEmpty().trim()
        val timeoutMs = (params["timeout_ms"]?.toLongOrNull() ?: 8000L).coerceIn(1000L, 30000L)
        val followRedirects = params["follow_redirects"]?.lowercase(Locale.ROOT) != "false"
        val customHeader = params["custom_header"].orEmpty().trim()

        appendConsole("[SCOPE] Validation du périmètre pour $url…")
        if (tool.requiresScopeAuthorization) {
            val scopeCheck = targetValidator(
                url,
                scopePolicy,
                authorizationConfirmed,
                true
            )
            if (!scopeCheck.allowed) {
                throw SecurityException(scopeCheck.rejectionReason ?: "Cible refusée par la politique de périmètre.")
            }
            appendConsole("[SCOPE] Autorisé (${scopeCheck.matchedRule}) · IP(s): ${scopeCheck.resolvedIps.joinToString(", ")}")
        }

        _executionState.update { it.copy(progress = 0.25f) }
        val client = baseClient.newBuilder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        var sanitizedHeader: Pair<String, String>? = null
        if (customHeader.contains(':')) {
            val name = customHeader.substringBefore(':').replace("\r", "").replace("\n", "").trim()
            val value = customHeader.substringAfter(':').replace("\r", "").replace("\n", "").trim()
            val blocked = name.equals("Authorization", true) ||
                name.equals("Cookie", true) ||
                name.equals("Host", true) ||
                name.equals("Proxy-Authorization", true)
            if (name.isNotBlank() && !blocked) {
                sanitizedHeader = name to value
            }
        }

        appendConsole("[HTTP] Envoi requête GET vers $url (redirections=$followRedirects)…")
        val findings = mutableListOf<ToolParsedFinding>()
        var currentUrl = url
        var finalUrl = url
        var code = 0
        var hop = 0
        val maxRedirects = 5

        while (true) {
            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "AfroWebServ-Diagnostic/1.0")
            sanitizedHeader?.let { (name, value) -> reqBuilder.header(name, value) }

            val response = client.newCall(reqBuilder.build()).execute()
            val redirectLocation = response.header("Location")
            val isRedirect = response.code in listOf(301, 302, 303, 307, 308)

            if (followRedirects && isRedirect && !redirectLocation.isNullOrBlank() && hop < maxRedirects) {
                val resolvedUrl = response.request.url.resolve(redirectLocation)?.toString()
                response.close()
                if (resolvedUrl.isNullOrBlank()) {
                    throw SecurityException("Redirection HTTP invalide ou malformée.")
                }
                if (tool.requiresScopeAuthorization) {
                    val hopCheck = targetValidator(
                        resolvedUrl,
                        scopePolicy,
                        authorizationConfirmed,
                        true
                    )
                    if (!hopCheck.allowed) {
                        throw SecurityException(
                            "Redirection bloquée par le périmètre : ${hopCheck.rejectionReason ?: resolvedUrl}"
                        )
                    }
                }
                hop++
                appendConsole("[HTTP] Redirection #$hop -> $resolvedUrl")
                currentUrl = resolvedUrl
                continue
            }

            response.use { finalResponse ->
                code = finalResponse.code
                finalUrl = finalResponse.request.url.toString()
                appendConsole("[HTTP] Réponse $code ${finalResponse.message} · URL finale : $finalUrl")
                _executionState.update { it.copy(progress = 0.6f) }

                findings += ToolParsedFinding(
                    title = "Statut HTTP $code (${finalResponse.protocol})",
                    severity = if (code in 200..399) FindingSeverity.INFO else FindingSeverity.LOW,
                    details = "URL finale : $finalUrl · Durée estimée : ${finalResponse.receivedResponseAtMillis - finalResponse.sentRequestAtMillis} ms"
                )

                // TLS inspection
                val handshake = finalResponse.handshake
                if (handshake == null) {
                    if (finalUrl.startsWith("http://", ignoreCase = true)) {
                        findings += ToolParsedFinding(
                            title = "Connexion HTTP en clair (sans TLS)",
                            severity = FindingSeverity.CRITICAL,
                            details = "Le service répond sans chiffrement TLS sur $finalUrl.",
                            recommendation = "Activer HTTPS (TLS 1.2/1.3) et rediriger le port 80 vers 443."
                        )
                        appendConsole("[TLS] ALERTE : Trafic non chiffré (HTTP).")
                    }
                } else {
                    val tlsName = handshake.tlsVersion.javaName
                    val cipher = handshake.cipherSuite.javaName
                    appendConsole("[TLS] Version=$tlsName · Suite=$cipher")
                    val weakTls = tlsName.contains("1.0") || tlsName.contains("1.1") || tlsName.contains("SSL")
                    findings += ToolParsedFinding(
                        title = "Poignée de main TLS ($tlsName)",
                        severity = if (weakTls) FindingSeverity.CRITICAL else FindingSeverity.INFO,
                        details = "Protocole : $tlsName · Suite : $cipher",
                        recommendation = if (weakTls) "Désactiver TLS 1.0/1.1 et n'autoriser que TLS 1.2 et TLS 1.3." else ""
                    )

                    val leafCert = handshake.peerCertificates.firstOrNull() as? X509Certificate
                    if (leafCert != null) {
                        val daysLeft = ((leafCert.notAfter.time - System.currentTimeMillis()) / 86_400_000L)
                        val certSev = when {
                            daysLeft < 0 -> FindingSeverity.CRITICAL
                            daysLeft <= 15 -> FindingSeverity.MEDIUM
                            daysLeft <= 30 -> FindingSeverity.LOW
                            else -> FindingSeverity.INFO
                        }
                        appendConsole("[CERT] Sujet=${leafCert.subjectX500Principal.name} · Expiration dans $daysLeft j")
                        findings += ToolParsedFinding(
                            title = "Certificat X.509 (${if (daysLeft < 0) "Expiré" else "Valide $daysLeft j"})",
                            severity = certSev,
                            details = "Sujet : ${leafCert.subjectX500Principal.name} | Émetteur : ${leafCert.issuerX500Principal.name}",
                            recommendation = if (daysLeft <= 30) "Renouveler le certificat TLS avant expiration." else ""
                        )
                    }
                }

                // Security headers inspection
                val headers = finalResponse.headers
            val isHttps = finalUrl.startsWith("https://", ignoreCase = true)
            if (isHttps) {
                val hsts = headers["Strict-Transport-Security"]
                findings += if (hsts.isNullOrBlank()) {
                    ToolParsedFinding(
                        title = "En-tête HSTS absent",
                        severity = FindingSeverity.MEDIUM,
                        details = "Strict-Transport-Security non envoyé sur HTTPS.",
                        recommendation = "Ajouter Strict-Transport-Security: max-age=31536000; includeSubDomains."
                    )
                } else {
                    ToolParsedFinding(
                        title = "En-tête HSTS présent",
                        severity = FindingSeverity.INFO,
                        details = hsts
                    )
                }
            }

            val csp = headers["Content-Security-Policy"]
            findings += if (csp.isNullOrBlank()) {
                ToolParsedFinding(
                    title = "Content-Security-Policy (CSP) absent",
                    severity = FindingSeverity.MEDIUM,
                    details = "Aucune politique CSP détectée pour restreindre scripts/ressources.",
                    recommendation = "Définir un en-tête Content-Security-Policy adapté à l'application."
                )
            } else {
                ToolParsedFinding(
                    title = "Content-Security-Policy configurée",
                    severity = FindingSeverity.INFO,
                    details = csp.take(180)
                )
            }

            val xfo = headers["X-Frame-Options"]
            if (xfo.isNullOrBlank() && (csp == null || !csp.contains("frame-ancestors", true))) {
                findings += ToolParsedFinding(
                    title = "Protection Clickjacking absente",
                    severity = FindingSeverity.LOW,
                    details = "Ni X-Frame-Options ni directive CSP frame-ancestors.",
                    recommendation = "Ajouter X-Frame-Options: DENY ou SAMEORIGIN."
                )
            } else {
                findings += ToolParsedFinding(
                    title = "Protection Clickjacking active",
                    severity = FindingSeverity.INFO,
                    details = xfo ?: "CSP frame-ancestors configurée"
                )
            }

            val xcto = headers["X-Content-Type-Options"]
            if (!xcto.equals("nosniff", ignoreCase = true)) {
                findings += ToolParsedFinding(
                    title = "X-Content-Type-Options manquant",
                    severity = FindingSeverity.LOW,
                    details = "Valeur actuelle : ${xcto ?: "absent"}.",
                    recommendation = "Configurer X-Content-Type-Options: nosniff."
                )
            }

            val refPolicy = headers["Referrer-Policy"]
            if (refPolicy.isNullOrBlank()) {
                findings += ToolParsedFinding(
                    title = "Referrer-Policy absent",
                    severity = FindingSeverity.LOW,
                    details = "Le navigateur peut transmettre l'URL complète dans Referer.",
                    recommendation = "Définir Referrer-Policy: strict-origin-when-cross-origin."
                )
            }

            val serverBanner = headers["Server"]
            val poweredBy = headers["X-Powered-By"]
            if (!serverBanner.isNullOrBlank() || !poweredBy.isNullOrBlank()) {
                findings += ToolParsedFinding(
                    title = "Exposition de bannière technologique",
                    severity = FindingSeverity.LOW,
                    details = "Server=${serverBanner ?: "-"} | X-Powered-By=${poweredBy ?: "-"}",
                    recommendation = "Masquer les versions exactes des serveurs et runtimes."
                )
            }

            // Set-Cookie flags inspection
            val cookies = headers.values("Set-Cookie")
            appendConsole("[COOKIES] ${cookies.size} cookie(s) Set-Cookie analysé(s).")
            cookies.forEach { rawCookie ->
                val cookieName = rawCookie.substringBefore('=').trim()
                val lower = rawCookie.lowercase(Locale.ROOT)
                val missingFlags = buildList {
                    if (isHttps && !lower.contains("secure")) add("Secure")
                    if (!lower.contains("httponly")) add("HttpOnly")
                    if (!lower.contains("samesite")) add("SameSite")
                }
                if (missingFlags.isNotEmpty()) {
                    findings += ToolParsedFinding(
                        title = "Cookie « $cookieName » sans attribut(s) ${missingFlags.joinToString(", ")}",
                        severity = if ("Secure" in missingFlags || "HttpOnly" in missingFlags) FindingSeverity.MEDIUM else FindingSeverity.LOW,
                        details = "Attributs manquants : ${missingFlags.joinToString(", ")}",
                        recommendation = "Positionner Secure, HttpOnly et SameSite=Lax/Strict sur les cookies de session."
                    )
                } else {
                    findings += ToolParsedFinding(
                        title = "Cookie « $cookieName » conforme",
                        severity = FindingSeverity.INFO,
                        details = "Attributs Secure / HttpOnly / SameSite présents."
                    )
                }
            }
            }
            break
        }

        val critCount = findings.count { it.severity == FindingSeverity.CRITICAL }
        val medCount = findings.count { it.severity == FindingSeverity.MEDIUM }
        return NativeDiagnosticJsonPayload(
            toolId = tool.id,
            target = finalUrl,
            status = "HTTP $code — $critCount critique(s), $medCount moyen(s)",
            summary = "Audit HTTP/TLS et cookies terminé sur $finalUrl (${findings.size} points vérifiés).",
            items = findings
        )
    }

    private suspend fun runTcpDnsInventory(
        tool: ToolDefinition,
        params: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean
    ): NativeDiagnosticJsonPayload = coroutineScope {
        val target = params["target"].orEmpty().trim()
        val ports = ToolParameterValidator.parsePortList(params["ports"].orEmpty())
        val timeoutMs = (params["timeout_ms"]?.toIntOrNull() ?: 900).coerceIn(200, 5000)
        val reverseDns = params["reverse_dns"]?.lowercase(Locale.ROOT) != "false"

        appendConsole("[SCOPE] Validation de la cible $target…")
        if (tool.requiresScopeAuthorization) {
            val scopeCheck = targetValidator(
                target,
                scopePolicy,
                authorizationConfirmed,
                true
            )
            if (!scopeCheck.allowed) {
                throw SecurityException(scopeCheck.rejectionReason ?: "Cible hors périmètre autorisé.")
            }
            appendConsole("[SCOPE] Périmètre validé : ${scopeCheck.matchedRule}")
        }

        appendConsole("[DNS] Résolution de $target…")
        val resolvedAddresses = InetAddress.getAllByName(target).toList()
        val primaryIp = resolvedAddresses.firstOrNull()?.hostAddress ?: target
        val ptrName = if (reverseDns) {
            runCatching { resolvedAddresses.firstOrNull()?.canonicalHostName }.getOrNull()
        } else null

        appendConsole("[DNS] Adresses résolues : ${resolvedAddresses.joinToString { it.hostAddress.orEmpty() }}")
        if (!ptrName.isNullOrBlank()) {
            appendConsole("[DNS] Nom canonique (PTR) : $ptrName")
        }

        val findings = mutableListOf<ToolParsedFinding>()
        findings += ToolParsedFinding(
            title = "Résolution DNS ($target)",
            severity = FindingSeverity.INFO,
            details = "IP(s) : ${resolvedAddresses.joinToString { it.hostAddress.orEmpty() }}" +
                (ptrName?.let { " | PTR : $it" } ?: "")
        )

        val semaphore = Semaphore(32)
        val doneCount = AtomicInteger(0)
        val total = ports.size.coerceAtLeast(1)

        appendConsole("[TCP] Vérification concurrente de ${ports.size} port(s) sur $primaryIp (timeout=${timeoutMs} ms)…")
        val openPorts = ports.map { port ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    if (!isActive) return@withPermit null
                    val isOpen = probeTcpPort(primaryIp, port, timeoutMs)
                    val completed = doneCount.incrementAndGet()
                    _executionState.update {
                        it.copy(progress = 0.2f + (0.75f * completed.toFloat() / total.toFloat()))
                    }
                    if (isOpen) {
                        appendConsole("[TCP] Port $port/tcp OUVERT (${serviceLabel(port)})")
                        port
                    } else {
                        null
                    }
                }
            }
        }.awaitAll().filterNotNull().sorted()

        for (port in openPorts) {
            val svc = serviceLabel(port)
            val (sev, rec) = when (port) {
                21, 23 -> FindingSeverity.CRITICAL to "Désactiver le protocole en clair ($svc) au profit de SFTP/SSH."
                445, 3389 -> FindingSeverity.MEDIUM to "Restreindre $svc au VPN/VLAN d'administration et vérifier la signature SMB/NLA."
                3306, 5432, 6379, 27017 -> FindingSeverity.MEDIUM to "Vérifier que la base ($svc) n'est pas exposée hors VLAN applicatif."
                80, 8080, 8728 -> FindingSeverity.LOW to "Vérifier si HTTPS/API-SSL (443/8729) peut remplacer l'accès en clair."
                else -> FindingSeverity.INFO to "Service détecté à l'écoute ; vérifier le contrôle d'accès."
            }
            findings += ToolParsedFinding(
                title = "Port $port/tcp ouvert ($svc)",
                severity = sev,
                details = "Hôte : $primaryIp · Service usuel : $svc",
                recommendation = rec
            )
        }

        if (openPorts.isEmpty()) {
            findings += ToolParsedFinding(
                title = "Aucun port ouvert parmi la liste testée",
                severity = FindingSeverity.INFO,
                details = "Ports testés : ${ports.joinToString(",")}"
            )
        }

        NativeDiagnosticJsonPayload(
            toolId = tool.id,
            target = "$target ($primaryIp)",
            status = "${openPorts.size} port(s) ouvert(s) sur ${ports.size}",
            summary = "Inventaire DNS & TCP terminé sur $target : ${openPorts.size} port(s) ouvert(s).",
            items = findings
        )
    }

    private fun probeTcpPort(host: String, port: Int, timeoutMs: Int): Boolean =
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        }.getOrDefault(false)

    private fun serviceLabel(port: Int): String = when (port) {
        21 -> "FTP"
        22 -> "SSH"
        23 -> "Telnet"
        25 -> "SMTP"
        53 -> "DNS"
        80 -> "HTTP"
        110 -> "POP3"
        123 -> "NTP"
        139 -> "NetBIOS"
        143 -> "IMAP"
        161 -> "SNMP"
        389 -> "LDAP"
        443 -> "HTTPS"
        445 -> "SMB"
        636 -> "LDAPS"
        3306 -> "MySQL/MariaDB"
        3389 -> "RDP"
        5432 -> "PostgreSQL"
        6379 -> "Redis"
        8080 -> "HTTP-Alt"
        8291 -> "Winbox"
        8443 -> "HTTPS-Alt"
        8728 -> "RouterOS-API"
        8729 -> "RouterOS-API-SSL"
        27017 -> "MongoDB"
        else -> "TCP/$port"
    }

    private fun appendConsole(line: String) {
        _executionState.update { current ->
            current.copy(consoleLines = (current.consoleLines + line).takeLast(1500))
        }
    }

    companion object {
        private val baseClient = OkHttpClient()
    }
}
