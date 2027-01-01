package com.aesoltec.afrowebserv.data.tools

import android.content.Context
import android.net.Uri
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.security.assessment.AuditScopePolicy
import com.aesoltec.afrowebserv.data.security.assessment.ScopePolicyValidator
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
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.security.cert.X509Certificate
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger
import kotlin.math.abs

@Serializable
internal data class NativeDiagnosticJsonPayload(
    val toolId: String,
    val target: String,
    val summary: String,
    val status: String,
    val items: List<ToolParsedFinding>
)

private data class TcpPortProbeResult(
    val host: String,
    val port: Int,
    val banner: String = ""
)

/**
 * Moteur 1 : Diagnostic réseau, Web/API, Fuzzer, SGBD et bannières TCP 100 % autonome en Kotlin pur
 * (OkHttp + Coroutines + Socket). Fonctionne hors ligne sur le smartphone sans root ni serveur externe.
 */
class NativeDiagnosticExecutor(
    private val context: Context? = null
) : ToolExecutor {

    private val _executionState = MutableStateFlow(ToolExecutionState())
    override val executionState: StateFlow<ToolExecutionState> = _executionState.asStateFlow()

    private val json = Json { prettyPrint = true }
    private val lenientJson = Json { ignoreUnknownKeys = true; isLenient = true }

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
            consoleLines = listOf("[NATIF] Initialisation autonome de ${tool.name}…"),
            startedAtMs = startMs
        )

        try {
            val action = tool.nativeAction.ifBlank { ToolProfileRepository.inferNativeAction(tool) }
            val payload = when (action) {
                ToolProfileRepository.ACTION_HTTP_TLS ->
                    runHttpTlsAudit(tool, validatedParams, scopePolicy, authorizationConfirmed)

                ToolProfileRepository.ACTION_WEB_DIR_FUZZ, "web_dir_enum" ->
                    runWebDirFuzzer(tool, validatedParams, scopePolicy, authorizationConfirmed)

                ToolProfileRepository.ACTION_WEB_DB_PARAM, "web_db_diagnostic" ->
                    runWebDbParamDiagnostic(tool, validatedParams, scopePolicy, authorizationConfirmed)

                ToolProfileRepository.ACTION_TCP_DNS ->
                    runTcpDnsInventory(tool, validatedParams, scopePolicy, authorizationConfirmed)

                else ->
                    runTcpDnsInventory(tool, validatedParams, scopePolicy, authorizationConfirmed)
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

    // -------------------------------------------------------------------------
    // 1. Audit Web, En-têtes HTTP/TLS, Cookies & JWT
    // -------------------------------------------------------------------------

    private fun runHttpTlsAudit(
        tool: ToolDefinition,
        params: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean
    ): NativeDiagnosticJsonPayload {
        val url = resolveUrlParam(params)
        val timeoutMs = (params["timeout_ms"]?.toLongOrNull() ?: 8000L).coerceIn(1000L, 30000L)
        val followRedirects = params["follow_redirects"]?.lowercase(Locale.ROOT) != "false"
        val customHeader = params["custom_header"].orEmpty().trim()
        val explicitJwt = params["jwt_token"].orEmpty().trim()
            .ifBlank { params["token"].orEmpty().trim() }
            .ifBlank { params["jwt"].orEmpty().trim() }

        validateTargetScopeIfNeeded(tool, url, scopePolicy, authorizationConfirmed)

        _executionState.update { it.copy(progress = 0.2f) }
        val client = OkHttpClient.Builder()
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
        val discoveredJwts = linkedSetOf<String>()
        if (explicitJwt.isNotBlank()) {
            discoveredJwts += explicitJwt
        }

        while (true) {
            val reqBuilder = Request.Builder()
                .url(currentUrl)
                .header("User-Agent", "AfroWebServ-Diagnostic/1.0")
            sanitizedHeader?.let { (name, value) -> reqBuilder.header(name, value) }

            val rawResponse = client.newCall(reqBuilder.build()).execute()
            val redirectLocation = rawResponse.header("Location")
            val isRedirect = rawResponse.code in setOf(301, 302, 303, 307, 308)

            if (followRedirects && isRedirect && !redirectLocation.isNullOrBlank() && hop < maxRedirects) {
                val resolvedNext = rawResponse.request.url.resolve(redirectLocation)?.toString()
                rawResponse.close()
                if (resolvedNext.isNullOrBlank()) {
                    throw SecurityException("Redirection HTTP invalide ou malformée.")
                }
                validateTargetScopeIfNeeded(tool, resolvedNext, scopePolicy, authorizationConfirmed)
                hop++
                appendConsole("[HTTP] Redirection #$hop -> $resolvedNext")
                currentUrl = resolvedNext
                continue
            }

            rawResponse.use { response ->
                code = response.code
                finalUrl = response.request.url.toString()
                appendConsole("[HTTP] Réponse $code ${response.message} · URL finale : $finalUrl")
                _executionState.update { it.copy(progress = 0.55f) }

                findings += ToolParsedFinding(
                title = "Statut HTTP $code (${response.protocol})",
                severity = if (code in 200..399) FindingSeverity.INFO else FindingSeverity.LOW,
                details = "URL finale : $finalUrl · Durée estimée : ${response.receivedResponseAtMillis - response.sentRequestAtMillis} ms"
            )

            // TLS & Certificat X.509
            val handshake = response.handshake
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

            // En-têtes de sécurité
            val headers = response.headers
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

            // Cookies & extraction JWT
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
                extractJwtsFromText(rawCookie).forEach { discoveredJwts += it }
            }

            headers.values("Authorization").forEach { authVal ->
                extractJwtsFromText(authVal).forEach { discoveredJwts += it }
            }
            val bodySample = runCatching { response.body?.string()?.take(32_768).orEmpty() }.getOrDefault("")
            extractJwtsFromText(bodySample).forEach { discoveredJwts += it }
            }
            break
        }

        if (discoveredJwts.isNotEmpty()) {
            appendConsole("[JWT] ${discoveredJwts.size} jeton(s) JWT inspecté(s).")
            discoveredJwts.take(5).forEachIndexed { idx, jwt ->
                findings += inspectJwtToken(jwt, idx + 1)
            }
        }

        val critCount = findings.count { it.severity == FindingSeverity.CRITICAL }
        val medCount = findings.count { it.severity == FindingSeverity.MEDIUM }
        return NativeDiagnosticJsonPayload(
            toolId = tool.id,
            target = finalUrl,
            status = "HTTP $code — $critCount critique(s), $medCount moyen(s)",
            summary = "Audit HTTP/TLS, cookies et JWT terminé sur $finalUrl (${findings.size} points vérifiés).",
            items = findings
        )
    }

    // -------------------------------------------------------------------------
    // 2. Fuzzer de répertoires Web et endpoints API (Semaphore 15 + common.txt)
    // -------------------------------------------------------------------------

    private suspend fun runWebDirFuzzer(
        tool: ToolDefinition,
        params: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean
    ): NativeDiagnosticJsonPayload = coroutineScope {
        val rawUrl = resolveUrlParam(params)
        val normalizedBase = rawUrl.trimEnd('/')
        val timeoutMs = (params["timeout_ms"]?.toLongOrNull() ?: 4000L).coerceIn(800L, 20000L)
        val concurrency = (params["concurrency"]?.toIntOrNull() ?: 15).coerceIn(1, 15)
        val maxEntries = (params["max_entries"]?.toIntOrNull() ?: 250).coerceIn(10, 1000)
        val customWordlist = params["wordlist"].orEmpty().trim()
            .ifBlank { params["wordlist_path"].orEmpty().trim() }

        validateTargetScopeIfNeeded(tool, normalizedBase, scopePolicy, authorizationConfirmed)

        val entries = loadWordlistEntries(customWordlist, maxEntries)
        appendConsole("[FUZZ] Wordlist chargée : ${entries.size} chemin(s) · Concurrence = $concurrency")

        val client = OkHttpClient.Builder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        // Sonde Soft-404 pour éviter les faux positifs sur les serveurs wildcard
        val baseline404 = runCatching {
            val probeReq = Request.Builder()
                .url("$normalizedBase/__afro_soft404_probe_8a9f7c__")
                .header("User-Agent", "AfroWebServ-Fuzzer/1.0")
                .build()
            client.newCall(probeReq).execute().use { resp ->
                resp.code to (resp.body?.bytes()?.size ?: 0)
            }
        }.getOrNull()

        if (baseline404 != null && baseline404.first == 200) {
            appendConsole("[FUZZ] Détection Soft-404 active (code 200 baseline, taille=${baseline404.second} o) : filtrage automatique activé.")
        }

        val semaphore = Semaphore(concurrency)
        val doneCount = AtomicInteger(0)
        val total = entries.size.coerceAtLeast(1)

        val hits = entries.map { path ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    if (!isActive) return@withPermit null
                    val targetUrl = "$normalizedBase/$path"
                    val finding = runCatching {
                        val req = Request.Builder()
                            .url(targetUrl)
                            .header("User-Agent", "AfroWebServ-Fuzzer/1.0")
                            .build()
                        client.newCall(req).execute().use { resp ->
                            val status = resp.code
                            val bodyBytesLen = resp.body?.bytes()?.size ?: 0
                            val isInteresting = status in setOf(200, 204, 301, 302, 401, 403)
                            val isSoft404 = status == 200 &&
                                baseline404 != null &&
                                baseline404.first == 200 &&
                                abs(bodyBytesLen - baseline404.second) <= 32

                            if (!isInteresting || isSoft404) {
                                null
                            } else {
                                val location = resp.header("Location").orEmpty()
                                classifyFuzzedEndpoint(path, targetUrl, status, bodyBytesLen, location)
                            }
                        }
                    }.getOrNull()

                    val done = doneCount.incrementAndGet()
                    if (finding != null) {
                        appendConsole("[FUZZ] $targetUrl -> ${finding.title}")
                    }
                    if (done % 25 == 0 || done == total) {
                        _executionState.update {
                            it.copy(progress = 0.1f + (0.85f * done.toFloat() / total.toFloat()))
                        }
                    }
                    finding
                }
            }
        }.awaitAll().filterNotNull()

        val findings = hits.toMutableList()
        if (findings.isEmpty()) {
            findings += ToolParsedFinding(
                title = "Aucun répertoire ou endpoint exposé détecté (${entries.size} testés)",
                severity = FindingSeverity.INFO,
                details = "Cible : $normalizedBase · Codes HTTP surveillés : 200, 204, 301, 302, 401, 403."
            )
        }

        val critCount = findings.count { it.severity == FindingSeverity.CRITICAL }
        val medCount = findings.count { it.severity == FindingSeverity.MEDIUM }
        NativeDiagnosticJsonPayload(
            toolId = tool.id,
            target = normalizedBase,
            status = "${hits.size} endpoint(s) repéré(s) — $critCount critique(s), $medCount moyen(s)",
            summary = "Énumération Web/API terminée sur $normalizedBase (${entries.size} chemins testés, ${hits.size} réponse(s) utile(s)).",
            items = findings
        )
    }

    private fun loadWordlistEntries(customPath: String, maxEntries: Int): List<String> {
        val ctx = context
        val isAssetCommon = customPath.isBlank() ||
            customPath.equals("wordlists/common.txt", ignoreCase = true) ||
            customPath.equals("assets/wordlists/common.txt", ignoreCase = true)

        val customLines = if (!isAssetCommon) {
            runCatching {
                when {
                    customPath.startsWith("content://") && ctx != null ->
                        ctx.contentResolver.openInputStream(Uri.parse(customPath))
                            ?.bufferedReader(Charsets.UTF_8)
                            ?.useLines { it.toList() }
                            .orEmpty()

                    File(customPath).isFile && File(customPath).canRead() ->
                        File(customPath).readLines(Charsets.UTF_8)

                    else -> emptyList()
                }
            }.getOrNull().orEmpty()
        } else {
            emptyList()
        }

        val rawLines = when {
            customLines.isNotEmpty() -> customLines
            ctx != null ->
                runCatching {
                    ctx.assets.open("wordlists/common.txt").bufferedReader(Charsets.UTF_8).use { it.readLines() }
                }.getOrNull().orEmpty()
            else ->
                listOf(
                    File("src/main/assets/wordlists/common.txt"),
                    File("app/src/main/assets/wordlists/common.txt")
                ).firstOrNull { it.isFile && it.canRead() }
                    ?.let { assetFile -> runCatching { assetFile.readLines(Charsets.UTF_8) }.getOrNull().orEmpty() }
                    .orEmpty()
        }.ifEmpty {
            DEFAULT_FALLBACK_WORDLIST
        }

        return rawLines.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { it.trimStart('/') }
            .filter { it.isNotEmpty() && !it.contains("..") }
            .distinct()
            .take(maxEntries)
            .toList()
    }

    private fun classifyFuzzedEndpoint(
        path: String,
        targetUrl: String,
        code: Int,
        bodyBytesLen: Int,
        location: String
    ): ToolParsedFinding {
        val lower = path.lowercase(Locale.ROOT)
        val isSensitiveAsset = lower in SENSITIVE_EXPOSED_PATHS ||
            lower.endsWith(".env") ||
            lower.endsWith(".sql") ||
            lower.endsWith(".bak") ||
            lower.contains(".git/") ||
            lower.contains("backup") ||
            lower.contains("phpinfo") ||
            lower.contains("phpmyadmin") ||
            lower.contains("actuator/env") ||
            lower.contains("actuator/heapdump")
        val isAdminOrSpec = lower.contains("admin") ||
            lower.contains("swagger") ||
            lower.contains("openapi") ||
            lower.contains("graphql") ||
            lower.contains("console") ||
            lower.contains("metrics") ||
            lower.contains("manager")

        val (sev, rec) = when {
            code in setOf(200, 204) && isSensitiveAsset ->
                FindingSeverity.CRITICAL to "Restreindre ou supprimer immédiatement l'accès HTTP à /$path (fichier ou outil sensible exposé)."

            code in setOf(200, 204) && isAdminOrSpec ->
                FindingSeverity.MEDIUM to "Protéger /$path par authentification forte, VPN ou liste blanche IP."

            code in setOf(401, 403) ->
                FindingSeverity.LOW to "Ressource /$path existante et protégée (HTTP $code) : vérifier la robustesse du contrôle d'accès."

            code in setOf(301, 302) ->
                FindingSeverity.INFO to "Redirection vers ${location.ifBlank { "autre URL" }}."

            else ->
                FindingSeverity.INFO to "Endpoint accessible (HTTP $code) : vérifier que les données renvoyées sont attendues."
        }

        val locNote = if (location.isNotBlank()) " · Location: $location" else ""
        return ToolParsedFinding(
            title = "HTTP $code sur /$path",
            severity = sev,
            details = "URL : $targetUrl · Taille : $bodyBytesLen o$locNote",
            recommendation = rec
        )
    }

    // -------------------------------------------------------------------------
    // 3. Diagnostic Paramètres Web & Exposition Base de Données
    // -------------------------------------------------------------------------

    private suspend fun runWebDbParamDiagnostic(
        tool: ToolDefinition,
        params: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean
    ): NativeDiagnosticJsonPayload = coroutineScope {
        val rawUrl = params["url"].orEmpty().trim()
            .ifBlank { params["target_url"].orEmpty().trim() }
        val rawTarget = params["target"].orEmpty().trim()
            .ifBlank { params["target_ip"].orEmpty().trim() }
            .ifBlank { params["host"].orEmpty().trim() }
            .ifBlank { params["domain"].orEmpty().trim() }
        val effectiveUrl = when {
            rawUrl.isNotBlank() -> rawUrl
            rawTarget.isNotBlank() -> if (rawTarget.startsWith("http://") || rawTarget.startsWith("https://")) rawTarget else "http://$rawTarget"
            else -> ""
        }
        val extractedParam = effectiveUrl.toHttpUrlOrNull()?.queryParameterNames?.firstOrNull().orEmpty()
        val paramName = params["param_name"].orEmpty().trim()
            .ifBlank { params["param"].orEmpty().trim() }
            .ifBlank { extractedParam }
            .ifBlank { "id" }
        val timeoutMs = (params["timeout_ms"]?.toLongOrNull() ?: 6000L).coerceIn(1000L, 25000L)
        val dbPortsSpec = params["ports"].orEmpty().trim()
            .ifBlank { params["port"].orEmpty().trim() }
            .ifBlank { "3306,5432,6379,1433,1521,27017" }
        val dbPorts = ToolParameterValidator.parsePortList(dbPortsSpec).ifEmpty {
            listOf(3306, 5432, 6379, 1433, 1521, 27017)
        }
        val hostToProbe = when {
            effectiveUrl.isNotBlank() -> effectiveUrl.toHttpUrlOrNull()?.host.orEmpty()
            rawTarget.isNotBlank() -> rawTarget
            else -> NetsUtil.getSuggestedRouterIp() ?: NetsUtil.getDeviceIpInfo()?.ip ?: "127.0.0.1"
        }

        if (effectiveUrl.isNotBlank()) {
            validateTargetScopeIfNeeded(tool, effectiveUrl, scopePolicy, authorizationConfirmed)
        } else if (hostToProbe.isNotBlank()) {
            validateTargetScopeIfNeeded(tool, hostToProbe, scopePolicy, authorizationConfirmed)
        }

        val findings = mutableListOf<ToolParsedFinding>()

        if (effectiveUrl.isNotBlank() && effectiveUrl.toHttpUrlOrNull() != null) {
            appendConsole("[DB-WEB] Sonde de base sur $effectiveUrl (paramètre « $paramName »)…")
            val client = OkHttpClient.Builder()
                .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
                .followRedirects(true)
                .build()

            val baseline = executeTimedGet(client, effectiveUrl)
            _executionState.update { it.copy(progress = 0.25f) }

            if (baseline != null) {
                appendConsole("[DB-WEB] Baseline HTTP ${baseline.code} en ${baseline.durationMs} ms (${baseline.body.length} car.)")
                val probes = listOf(
                    "quote_single" to "'",
                    "quote_double" to "\"",
                    "logic_expr" to "1 AND 1=1",
                    "nosql_op" to "[\$ne]=1"
                )

                probes.forEachIndexed { idx, (label, probeValue) ->
                    if (!isActive) return@forEachIndexed
                    val probeUrl = buildProbedUrl(effectiveUrl, paramName, probeValue)
                    val resp = executeTimedGet(client, probeUrl)
                    _executionState.update { it.copy(progress = 0.3f + (0.35f * (idx + 1) / probes.size)) }
                    if (resp != null) {
                        val matchedDbSigs = detectDbErrorSignatures(resp.body)
                        if (matchedDbSigs.isNotEmpty()) {
                            appendConsole("[DB-WEB] Signature erreur SGBD ($label) : ${matchedDbSigs.joinToString(", ")}")
                            findings += ToolParsedFinding(
                                title = "Signature d'erreur SGBD exposée (${matchedDbSigs.joinToString("/")})",
                                severity = FindingSeverity.CRITICAL,
                                details = "Sonde « $label » sur le paramètre « $paramName » (HTTP ${resp.code}, ${resp.durationMs} ms).",
                                recommendation = "Utiliser des requêtes préparées (PreparedStatements/PDO), typer les paramètres et masquer les erreurs SQL/SGBD en production."
                            )
                        }

                        if (resp.durationMs >= 2500L && resp.durationMs >= baseline.durationMs * 4L) {
                            appendConsole("[DB-WEB] Latence anormale ($label) : ${resp.durationMs} ms vs ${baseline.durationMs} ms")
                            findings += ToolParsedFinding(
                                title = "Variation anormale du temps de réponse ($label)",
                                severity = FindingSeverity.MEDIUM,
                                details = "Baseline=${baseline.durationMs} ms · Sonde=${resp.durationMs} ms sur « $paramName ».",
                                recommendation = "Vérifier le traitement backend du paramètre « $paramName » et ajouter une validation stricte côté serveur."
                            )
                        }

                        if (resp.code >= 500 && baseline.code < 500 && matchedDbSigs.isEmpty()) {
                            findings += ToolParsedFinding(
                                title = "Erreur serveur HTTP ${resp.code} déclenchée par le paramètre « $paramName »",
                                severity = FindingSeverity.MEDIUM,
                                details = "Sonde « $label » a provoqué HTTP ${resp.code} (baseline HTTP ${baseline.code}).",
                                recommendation = "Valider et assainir le type du paramètre « $paramName » avant passage à la couche d'accès aux données."
                            )
                        }
                    }
                }
            } else {
                appendConsole("[DB-WEB] Endpoint HTTP injoignable sur $effectiveUrl — poursuite sur audit des ports SGBD.")
                findings += ToolParsedFinding(
                    title = "Endpoint HTTP/API non joignable sur $effectiveUrl",
                    severity = FindingSeverity.INFO,
                    details = "Vérification réseau des ports SGBD effectuée directement sur $hostToProbe."
                )
            }
        }

        // Contrôle exposition TCP & bannières des SGBD sur l'hôte
        if (hostToProbe.isNotBlank()) {
            appendConsole("[SGBD] Contrôle des ports TCP SGBD sur $hostToProbe (${dbPorts.joinToString(",")})…")
            val primaryIp = runCatching { InetAddress.getByName(hostToProbe).hostAddress }.getOrNull() ?: hostToProbe
            val openDbPorts = scanPortsOnHost(primaryIp, dbPorts, timeoutMs.toInt().coerceIn(300, 1500), grabBanners = true)
            _executionState.update { it.copy(progress = 0.9f) }

            for (res in openDbPorts) {
                val svc = serviceLabel(res.port)
                val bannerNote = if (res.banner.isNotBlank()) " · Bannière : ${res.banner}" else ""
                appendConsole("[SGBD] Port ${res.port}/tcp ($svc) OUVERT$bannerNote")
                findings += ToolParsedFinding(
                    title = "Service SGBD $svc exposé sur le port ${res.port}/tcp",
                    severity = FindingSeverity.MEDIUM,
                    details = "Hôte : $primaryIp$bannerNote",
                    recommendation = "Restreindre $svc à 127.0.0.1 ou au VLAN applicatif et exiger TLS + authentification forte."
                )
            }
        }

        if (findings.none { it.severity != FindingSeverity.INFO }) {
            findings += ToolParsedFinding(
                title = "Aucune erreur SGBD exposée ni port SGBD ouvert détecté",
                severity = FindingSeverity.INFO,
                details = "Cible : ${effectiveUrl.ifBlank { hostToProbe }} · Paramètre testé : « $paramName »."
            )
        }

        val critCount = findings.count { it.severity == FindingSeverity.CRITICAL }
        val medCount = findings.count { it.severity == FindingSeverity.MEDIUM }
        NativeDiagnosticJsonPayload(
            toolId = tool.id,
            target = effectiveUrl.ifBlank { hostToProbe },
            status = "$critCount critique(s), $medCount moyen(s)",
            summary = "Diagnostic Web/Paramètres & SGBD terminé sur ${effectiveUrl.ifBlank { hostToProbe }}.",
            items = findings
        )
    }

    // -------------------------------------------------------------------------
    // 4. Inventaire Réseau DNS, Sous-réseau Wi-Fi LAN, Ports TCP & Bannières
    // -------------------------------------------------------------------------

    private suspend fun runTcpDnsInventory(
        tool: ToolDefinition,
        params: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean
    ): NativeDiagnosticJsonPayload = coroutineScope {
        val rawTarget = params["target"].orEmpty().trim()
            .ifBlank { params["target_ip"].orEmpty().trim() }
            .ifBlank { params["target_cidr"].orEmpty().trim() }
            .ifBlank { params["domain"].orEmpty().trim() }
            .ifBlank { params["dc_ip"].orEmpty().trim() }
            .ifBlank { params["host"].orEmpty().trim() }
            .ifBlank { params["ip"].orEmpty().trim() }
            .ifBlank { "auto" }
        val defaultPorts = if (tool.category == ToolCategory.INFRASTRUCTURE_AD) {
            "22,53,88,135,139,389,445,636,3268,3389,5985,8291,8728,8729"
        } else {
            "22,53,80,443,445,3306,5432,6379,8080,8291,8443"
        }
        val rawPorts = params["ports"].orEmpty().trim()
            .ifBlank { params["port"].orEmpty().trim() }
            .ifBlank { defaultPorts }
        val ports = ToolParameterValidator.parsePortList(rawPorts)
            .ifEmpty { ToolParameterValidator.parsePortList(defaultPorts) }
        val timeoutMs = (params["timeout_ms"]?.toIntOrNull() ?: 900).coerceIn(200, 5000)
        val reverseDns = params["reverse_dns"]?.lowercase(Locale.ROOT) != "false"
        val grabBanners = params["grab_banners"]?.lowercase(Locale.ROOT) != "false"
        val scanLanFlag = params["scan_lan"]?.lowercase(Locale.ROOT) == "true"

        val isAutoLan = rawTarget.lowercase(Locale.ROOT) in setOf("auto", "lan", "wifi")
        val isCidr = rawTarget.contains('/') && NetsUtil.ipv4ToInt(rawTarget.substringBefore('/')) != null

        val findings = mutableListOf<ToolParsedFinding>()
        val targetDisplay: String
        val totalScanned: Int

        if (isAutoLan || isCidr) {
            val cidr = if (isAutoLan) {
                val wifi = NetsUtil.getPrimaryWifiNetwork()
                val gw = NetsUtil.getSuggestedRouterIp()
                when {
                    wifi != null -> wifi.subnet
                    gw != null -> "${NetsUtil.slash24Prefix(gw)}0/24"
                    else -> {
                        appendConsole("[LAN] Aucune interface Wi-Fi/LAN active détectée — repli sur 127.0.0.1")
                        "127.0.0.1/32"
                    }
                }
            } else {
                rawTarget
            }

            if (cidr.endsWith("/32")) {
                val singleIp = cidr.substringBefore('/')
                validateTargetScopeIfNeeded(tool, singleIp, scopePolicy, authorizationConfirmed)
                val open = scanPortsOnHost(singleIp, ports, timeoutMs, grabBanners = grabBanners)
                totalScanned = ports.size
                targetDisplay = singleIp
                appendOpenPortFindings(open, findings)
            } else {
                val baseIp = cidr.substringBefore('/')
                validateTargetScopeIfNeeded(tool, baseIp, scopePolicy, authorizationConfirmed)
                val candidateHosts = NetsUtil.enumerateCidrHosts(cidr, maxHosts = 64)
                val discoveryPorts = listOf(22, 80, 443, 445, 8291).filter { it in ports || ports.size > 4 }
                    .ifEmpty { ports.take(3) }
                appendConsole("[LAN] Découverte Wi-Fi/LAN sur $cidr (${candidateHosts.size} hôte(s), ports sondes=${discoveryPorts.joinToString(",")})…")

                val hostSemaphore = Semaphore(24)
                val liveHosts = candidateHosts.map { hostIp ->
                    async(Dispatchers.IO) {
                        hostSemaphore.withPermit {
                            if (!isActive) return@withPermit null
                            val alive = discoveryPorts.any { p -> probeTcpPort(hostIp, p, timeoutMs.coerceAtMost(350)) }
                            if (alive) hostIp else null
                        }
                    }
                }.awaitAll().filterNotNull()

                appendConsole("[LAN] ${liveHosts.size} hôte(s) actif(s) détecté(s) sur $cidr.")
                findings += ToolParsedFinding(
                    title = "Découverte sous-réseau ($cidr) : ${liveHosts.size} hôte(s) actif(s)",
                    severity = FindingSeverity.INFO,
                    details = if (liveHosts.isEmpty()) "Aucun hôte actif détecté sur les ports de découverte." else "Hôtes actifs : ${liveHosts.joinToString(", ")}"
                )

                var openTotal = 0
                liveHosts.take(12).forEachIndexed { idx, hostIp ->
                    if (!isActive) return@forEachIndexed
                    appendConsole("[TCP] Scan et bannières sur $hostIp…")
                    val hostOpen = scanPortsOnHost(hostIp, ports, timeoutMs.coerceAtMost(700), grabBanners = grabBanners)
                    openTotal += hostOpen.size
                    appendOpenPortFindings(hostOpen, findings)
                    _executionState.update {
                        it.copy(progress = 0.4f + (0.55f * (idx + 1).toFloat() / liveHosts.size.coerceAtLeast(1)))
                    }
                }
                totalScanned = candidateHosts.size
                targetDisplay = "$cidr (${liveHosts.size} actifs, $openTotal ports)"
            }
        } else {
            validateTargetScopeIfNeeded(tool, rawTarget, scopePolicy, authorizationConfirmed)

            if (scanLanFlag) {
                val wifi = NetsUtil.getPrimaryWifiNetwork()
                val gw = NetsUtil.getSuggestedRouterIp()
                val lanCidr = wifi?.subnet ?: gw?.let { "${NetsUtil.slash24Prefix(it)}0/24" }
                if (lanCidr != null) {
                    val candidateHosts = NetsUtil.enumerateCidrHosts(lanCidr, maxHosts = 64)
                    val discoveryPorts = listOf(22, 80, 443, 445, 8291)
                    appendConsole("[LAN] Découverte Wi-Fi/LAN complémentaire sur $lanCidr (${candidateHosts.size} hôtes)…")
                    val hostSemaphore = Semaphore(24)
                    val liveHosts = candidateHosts.map { hostIp ->
                        async(Dispatchers.IO) {
                            hostSemaphore.withPermit {
                                if (!isActive) return@withPermit null
                                val alive = discoveryPorts.any { p -> probeTcpPort(hostIp, p, timeoutMs.coerceAtMost(300)) }
                                if (alive) hostIp else null
                            }
                        }
                    }.awaitAll().filterNotNull()
                    findings += ToolParsedFinding(
                        title = "Découverte sous-réseau ($lanCidr) : ${liveHosts.size} hôte(s) actif(s)",
                        severity = FindingSeverity.INFO,
                        details = if (liveHosts.isEmpty()) "Aucun hôte actif détecté sur le LAN." else "Hôtes actifs : ${liveHosts.joinToString(", ")}"
                    )
                }
            }

            appendConsole("[DNS] Résolution de $rawTarget…")
            val resolvedAddresses = InetAddress.getAllByName(rawTarget).toList()
            val primaryIp = resolvedAddresses.firstOrNull()?.hostAddress ?: rawTarget
            val ptrName = if (reverseDns) {
                runCatching { resolvedAddresses.firstOrNull()?.canonicalHostName }.getOrNull()
            } else null

            appendConsole("[DNS] Adresses résolues : ${resolvedAddresses.joinToString { it.hostAddress.orEmpty() }}")
            if (!ptrName.isNullOrBlank()) {
                appendConsole("[DNS] Nom canonique (PTR) : $ptrName")
            }

            findings += ToolParsedFinding(
                title = "Résolution DNS ($rawTarget)",
                severity = FindingSeverity.INFO,
                details = "IP(s) : ${resolvedAddresses.joinToString { it.hostAddress.orEmpty() }}" +
                    (ptrName?.let { " | PTR : $it" } ?: "")
            )

            appendConsole("[TCP] Vérification concurrente de ${ports.size} port(s) sur $primaryIp (bannières=$grabBanners, timeout=${timeoutMs} ms)…")
            val openPorts = scanPortsOnHost(primaryIp, ports, timeoutMs, grabBanners = grabBanners)
            appendOpenPortFindings(openPorts, findings)
            totalScanned = ports.size
            targetDisplay = "$rawTarget ($primaryIp)"
        }

        if (findings.none { it.title.startsWith("Port ") }) {
            findings += ToolParsedFinding(
                title = "Aucun port ouvert parmi la liste testée",
                severity = FindingSeverity.INFO,
                details = "Ports testés : ${ports.joinToString(",")}"
            )
        }

        val openCount = findings.count { it.title.startsWith("Port ") }
        NativeDiagnosticJsonPayload(
            toolId = tool.id,
            target = targetDisplay,
            status = "$openCount port(s) ouvert(s) ($totalScanned sondés)",
            summary = "Inventaire DNS, TCP & bannières terminé sur $targetDisplay : $openCount port(s) ouvert(s).",
            items = findings
        )
    }

    private suspend fun scanPortsOnHost(
        hostIp: String,
        ports: List<Int>,
        timeoutMs: Int,
        grabBanners: Boolean
    ): List<TcpPortProbeResult> = coroutineScope {
        val semaphore = Semaphore(32)
        val doneCount = AtomicInteger(0)
        val total = ports.size.coerceAtLeast(1)

        ports.map { port ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    if (!isActive) return@withPermit null
                    val result = if (grabBanners) {
                        probeTcpPortWithBanner(hostIp, port, timeoutMs)
                    } else {
                        if (probeTcpPort(hostIp, port, timeoutMs)) TcpPortProbeResult(hostIp, port) else null
                    }
                    val completed = doneCount.incrementAndGet()
                    _executionState.update {
                        it.copy(progress = 0.2f + (0.75f * completed.toFloat() / total.toFloat()))
                    }
                    if (result != null) {
                        val bNote = if (result.banner.isNotBlank()) " · Bannière: ${result.banner}" else ""
                        appendConsole("[TCP] $hostIp:$port OUVERT (${serviceLabel(port)})$bNote")
                    }
                    result
                }
            }
        }.awaitAll().filterNotNull().sortedBy { it.port }
    }

    private fun appendOpenPortFindings(
        openPorts: List<TcpPortProbeResult>,
        findings: MutableList<ToolParsedFinding>
    ) {
        for (res in openPorts) {
            val port = res.port
            val svc = serviceLabel(port)
            val (sev, rec) = when (port) {
                21, 23 -> FindingSeverity.CRITICAL to "Désactiver le protocole en clair ($svc) au profit de SFTP/SSH."
                389 -> FindingSeverity.MEDIUM to "Privilégier LDAPS (636) ou StartTLS et imposer la signature LDAP."
                445, 3389 -> FindingSeverity.MEDIUM to "Restreindre $svc au VPN/VLAN d'administration et vérifier la signature SMB/NLA."
                3306, 5432, 6379, 1433, 1521, 27017 -> FindingSeverity.MEDIUM to "Vérifier que la base ($svc) n'est pas exposée hors VLAN applicatif."
                80, 8080, 8728 -> FindingSeverity.LOW to "Vérifier si HTTPS/API-SSL (443/8729) peut remplacer l'accès en clair."
                else -> FindingSeverity.INFO to "Service détecté à l'écoute ; vérifier le contrôle d'accès."
            }
            val bannerPart = if (res.banner.isNotBlank()) " | Bannière : ${res.banner}" else ""
            findings += ToolParsedFinding(
                title = "Port $port/tcp ouvert ($svc)",
                severity = sev,
                details = "Hôte : ${res.host} · Service usuel : $svc$bannerPart",
                recommendation = rec
            )
        }
    }

    // -------------------------------------------------------------------------
    // Helpers Réseau, JWT, SGBD et URL
    // -------------------------------------------------------------------------

    private fun validateTargetScopeIfNeeded(
        tool: ToolDefinition,
        rawTarget: String,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean
    ) {
        if (!tool.requiresScopeAuthorization) return
        appendConsole("[SCOPE] Validation du périmètre pour $rawTarget…")
        val scopeCheck = ScopePolicyValidator.validateTarget(
            rawTarget = rawTarget,
            scope = scopePolicy,
            explicitAuthorizationConfirmed = authorizationConfirmed,
            resolveDns = true
        )
        if (!scopeCheck.allowed) {
            throw SecurityException(scopeCheck.rejectionReason ?: "Cible refusée par la politique de périmètre.")
        }
        appendConsole("[SCOPE] Autorisé (${scopeCheck.matchedRule}) · IP(s): ${scopeCheck.resolvedIps.joinToString(", ")}")
    }

    private fun resolveUrlParam(params: Map<String, String>): String {
        val rawUrl = params["url"].orEmpty().trim()
            .ifBlank { params["target_url"].orEmpty().trim() }
        if (rawUrl.isNotBlank()) return rawUrl
        val target = params["target"].orEmpty().trim()
            .ifBlank { params["target_ip"].orEmpty().trim() }
            .ifBlank { params["domain"].orEmpty().trim() }
            .ifBlank { params["host"].orEmpty().trim() }
            .ifBlank { params["dc_ip"].orEmpty().trim() }
        if (target.isNotBlank()) {
            return if (target.startsWith("http://") || target.startsWith("https://")) target else "http://$target"
        }
        val gw = NetsUtil.getSuggestedRouterIp() ?: NetsUtil.getDeviceIpInfo()?.ip ?: "127.0.0.1"
        return "http://$gw"
    }

    private fun extractJwtsFromText(text: String): List<String> {
        if (text.isBlank()) return emptyList()
        return JWT_PATTERN.findAll(text).map { it.value }.toList()
    }

    private fun inspectJwtToken(jwt: String, index: Int): ToolParsedFinding {
        val parts = jwt.split('.')
        val headerRaw = decodeBase64UrlToString(parts.getOrElse(0) { "" })
        val payloadRaw = decodeBase64UrlToString(parts.getOrElse(1) { "" })

        val headerObj = headerRaw?.let { runCatching { lenientJson.parseToJsonElement(it) as? JsonObject }.getOrNull() }
        val payloadObj = payloadRaw?.let { runCatching { lenientJson.parseToJsonElement(it) as? JsonObject }.getOrNull() }

        val alg = (headerObj?.get("alg") as? JsonPrimitive)?.contentOrNull ?: "inconnu"
        val exp = (payloadObj?.get("exp") as? JsonPrimitive)?.longOrNull
        val iss = (payloadObj?.get("iss") as? JsonPrimitive)?.contentOrNull
        val sub = (payloadObj?.get("sub") as? JsonPrimitive)?.contentOrNull
        val aud = (payloadObj?.get("aud") as? JsonPrimitive)?.contentOrNull

        val sensitiveKeys = payloadObj?.keys?.filter { k ->
            val l = k.lowercase(Locale.ROOT)
            SENSITIVE_JWT_KEYS.any { l.contains(it) }
        }.orEmpty()

        val nowSec = System.currentTimeMillis() / 1000L
        val isAlgNone = alg.equals("none", ignoreCase = true) || alg == "inconnu"
        val isExpired = exp != null && exp < nowSec
        val missingExp = exp == null

        val severity = when {
            isAlgNone || sensitiveKeys.isNotEmpty() -> FindingSeverity.CRITICAL
            isExpired || missingExp -> FindingSeverity.MEDIUM
            else -> FindingSeverity.INFO
        }

        val recParts = mutableListOf<String>()
        if (isAlgNone) recParts += "Interdire alg=none et imposer une signature HMAC/RSA/ECDSA vérifiée côté serveur."
        if (sensitiveKeys.isNotEmpty()) recParts += "Ne jamais stocker de champs sensibles (${sensitiveKeys.joinToString(", ")}) dans un JWT non chiffré (JWS)."
        if (isExpired) recParts += "Jeton expiré (exp=$exp) : vérifier son rejet par l'API."
        if (missingExp) recParts += "Ajouter une date d'expiration courte (claim exp)."

        val expLabel = when {
            exp == null -> "absente"
            isExpired -> "expiré (${(nowSec - exp)} s)"
            else -> "valide (${(exp - nowSec)} s restantes)"
        }
        val details = buildString {
            append("alg=$alg · exp=$expLabel")
            if (!iss.isNullOrBlank()) append(" · iss=$iss")
            if (!sub.isNullOrBlank()) append(" · sub=$sub")
            if (!aud.isNullOrBlank()) append(" · aud=$aud")
            if (sensitiveKeys.isNotEmpty()) append(" · Claims sensibles non chiffrés : ${sensitiveKeys.joinToString(", ")}")
        }

        return ToolParsedFinding(
            title = "Analyse JWT #$index (alg=$alg)",
            severity = severity,
            details = details,
            recommendation = recParts.joinToString(" ")
        )
    }

    private data class TimedHttpResp(
        val code: Int,
        val durationMs: Long,
        val body: String
    )

    private fun executeTimedGet(client: OkHttpClient, url: String): TimedHttpResp? =
        runCatching {
            val t0 = System.currentTimeMillis()
            val req = Request.Builder()
                .url(url)
                .header("User-Agent", "AfroWebServ-Diagnostic/1.0")
                .build()
            client.newCall(req).execute().use { resp ->
                val body = resp.body?.string()?.take(32_768).orEmpty()
                val dt = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                TimedHttpResp(code = resp.code, durationMs = dt, body = body)
            }
        }.getOrNull()

    private fun buildProbedUrl(baseUrl: String, paramName: String, probeValue: String): String {
        val parsed = baseUrl.toHttpUrlOrNull() ?: return baseUrl
        return parsed.newBuilder()
            .setQueryParameter(paramName, probeValue)
            .build()
            .toString()
    }

    private fun detectDbErrorSignatures(body: String): List<String> {
        if (body.isBlank()) return emptyList()
        val lower = body.lowercase(Locale.ROOT)
        return DB_ERROR_SIGNATURES.mapNotNull { (engine, markers) ->
            if (markers.any { lower.contains(it) }) engine else null
        }
    }

    private fun probeTcpPort(host: String, port: Int, timeoutMs: Int): Boolean =
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                true
            }
        }.getOrDefault(false)

    private fun probeTcpPortWithBanner(host: String, port: Int, timeoutMs: Int): TcpPortProbeResult? =
        runCatching {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                val banner = runCatching {
                    socket.soTimeout = 350
                    val out = socket.getOutputStream()
                    val inp = socket.getInputStream()
                    if (port in setOf(80, 8080, 8000, 8008, 8888)) {
                        out.write("HEAD / HTTP/1.0\r\nHost: $host\r\nConnection: close\r\n\r\n".toByteArray(Charsets.US_ASCII))
                        out.flush()
                    } else if (port == 6379) {
                        out.write("PING\r\n".toByteArray(Charsets.US_ASCII))
                        out.flush()
                    }
                    val buf = ByteArray(256)
                    val read = inp.read(buf)
                    if (read > 0) {
                        sanitizeBanner(String(buf, 0, read, Charsets.UTF_8))
                    } else ""
                }.getOrDefault("")
                TcpPortProbeResult(host = host, port = port, banner = banner)
            }
        }.getOrNull()

    private fun sanitizeBanner(raw: String): String {
        val cleaned = raw
            .replace("\r", " ")
            .replace("\n", " | ")
            .map { ch -> if (ch.code in 32..126) ch else ' ' }
            .joinToString("")
            .replace(Regex("\\s+"), " ")
            .trim()
        return cleaned.take(140)
    }

    private fun decodeBase64UrlToString(segment: String): String? {
        if (segment.isBlank()) return null
        return runCatching {
            val bytes = decodeBase64UrlBytes(segment)
            String(bytes, Charsets.UTF_8)
        }.getOrNull()
    }

    private fun decodeBase64UrlBytes(input: String): ByteArray {
        val clean = input.replace('-', '+').replace('_', '/').filter { !it.isWhitespace() }
        val out = ByteArrayOutputStream()
        var buffer = 0
        var bitsLeft = 0
        for (ch in clean) {
            if (ch == '=') break
            val val6 = when (ch) {
                in 'A'..'Z' -> ch - 'A'
                in 'a'..'z' -> ch - 'a' + 26
                in '0'..'9' -> ch - '0' + 52
                '+' -> 62
                '/' -> 63
                else -> -1
            }
            if (val6 < 0) continue
            buffer = (buffer shl 6) or val6
            bitsLeft += 6
            if (bitsLeft >= 8) {
                bitsLeft -= 8
                out.write((buffer shr bitsLeft) and 0xFF)
            }
        }
        return out.toByteArray()
    }

    private fun serviceLabel(port: Int): String = when (port) {
        21 -> "FTP"
        22 -> "SSH"
        23 -> "Telnet"
        25 -> "SMTP"
        53 -> "DNS"
        80 -> "HTTP"
        88 -> "Kerberos"
        110 -> "POP3"
        123 -> "NTP"
        135 -> "MSRPC"
        139 -> "NetBIOS"
        143 -> "IMAP"
        161 -> "SNMP"
        389 -> "LDAP"
        443 -> "HTTPS"
        445 -> "SMB"
        636 -> "LDAPS"
        1433 -> "MSSQL"
        1521 -> "Oracle"
        3268 -> "AD-GlobalCatalog"
        3306 -> "MySQL/MariaDB"
        3389 -> "RDP"
        5432 -> "PostgreSQL"
        5985 -> "WinRM"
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
        private val JWT_PATTERN = Regex("\\beyJ[A-Za-z0-9_-]{4,}\\.[A-Za-z0-9_-]{4,}\\.[A-Za-z0-9_-]*")

        private val SENSITIVE_JWT_KEYS = listOf(
            "password", "passwd", "pwd", "secret", "private_key", "apikey", "api_key", "pin", "cvv"
        )

        private val SENSITIVE_EXPOSED_PATHS = setOf(
            ".env", ".env.local", ".env.production", ".git/config", ".git/head",
            "config.php", "wp-config.php", "wp-config.php.bak", "database.yml",
            "backup.sql", "dump.sql", "db.sql", "phpinfo.php", "server-status"
        )

        private val DB_ERROR_SIGNATURES: List<Pair<String, List<String>>> = listOf(
            "MySQL" to listOf("you have an error in your sql syntax", "warning: mysql", "mysqli_", "mariadb server version"),
            "PostgreSQL" to listOf("pg_query", "psqlexception", "unterminated quoted string", "postgresql"),
            "MSSQL" to listOf("odbc sql server driver", "unclosed quotation mark", "microsoft ole db provider for sql server"),
            "Oracle" to listOf("ora-00933", "ora-01756", "ora-00907", "quoted string not properly terminated"),
            "SQLite" to listOf("sqlite3::", "sqlite_error", "near \": syntax error", "sqliteexception"),
            "MongoDB/Redis" to listOf("mongoservererror", "mongoerror", "wrongtype operation against a key", "err syntax error"),
            "SQLSTATE" to listOf("sqlstate[", "syntax error at or near")
        )

        private val DEFAULT_FALLBACK_WORDLIST = listOf(
            "admin", "login", "api", "api/v1", ".env", ".git/config",
            "phpmyadmin", "wp-admin", "wp-login.php", "backup", "swagger",
            "swagger-ui.html", "graphql", "config.php", "phpinfo.php",
            "health", "status", "metrics", "actuator", "robots.txt"
        )
    }
}
