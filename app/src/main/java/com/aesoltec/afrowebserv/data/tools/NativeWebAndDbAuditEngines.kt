package com.aesoltec.afrowebserv.data.tools

import android.content.Context
import android.net.Uri
import com.aesoltec.afrowebserv.data.security.assessment.AuditScopePolicy
import com.aesoltec.afrowebserv.data.security.assessment.ScopeValidationResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull
import okhttp3.HttpUrl.Companion.toHttpUrlOrNull
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.File
import java.security.cert.X509Certificate
import java.time.Instant
import java.time.ZoneOffset
import java.time.format.DateTimeFormatter
import java.util.Base64
import java.util.Locale
import java.util.concurrent.TimeUnit
import java.util.concurrent.atomic.AtomicInteger

internal object NativeWebAndDbAuditEngines {

    private val jwtJson = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    private val JWT_BEARER_REGEX = Regex("eyJ[A-Za-z0-9_-]{8,}\\.eyJ[A-Za-z0-9_-]{8,}\\.[A-Za-z0-9_-]*")

    private data class DbSignatureRule(
        val engine: String,
        val regex: Regex
    )

    private val DB_ERROR_SIGNATURES = listOf(
        DbSignatureRule("MySQL / MariaDB", Regex("SQL syntax.*MySQL|Warning.*mysqli?_|MySQLSyntaxErrorException|valid MySQL result|check the manual that corresponds to your (MySQL|MariaDB) server version", RegexOption.IGNORE_CASE)),
        DbSignatureRule("PostgreSQL", Regex("PostgreSQL.*ERROR|ERROR:.*PostgreSQL|Warning.*pg_|valid PostgreSQL result|Npgsql\\.|PG::SyntaxError|PSQLException|org\\.postgresql\\.util", RegexOption.IGNORE_CASE)),
        DbSignatureRule("Microsoft SQL Server", Regex("Driver.* SQL[-_ ]*Server|OLE DB.* SQL Server|Unclosed quotation mark after the character string|Microsoft SQL Native Client|SqlException", RegexOption.IGNORE_CASE)),
        DbSignatureRule("Oracle Database", Regex("\\bORA-[0-9]{4,5}\\b|Oracle error|Oracle.*Driver|quoted string not properly terminated", RegexOption.IGNORE_CASE)),
        DbSignatureRule("SQLite", Regex("SQLite/JDBCDriver|SQLite\\.Exception|System\\.Data\\.SQLite\\.SQLiteException|SQLITE_ERROR|sqlite3\\.OperationalError", RegexOption.IGNORE_CASE)),
        DbSignatureRule("MongoDB / NoSQL", Regex("MongoException|MongoCursorException|BSONObj|MongooseError|CastError: Cast to ObjectId failed", RegexOption.IGNORE_CASE)),
        DbSignatureRule("Trace applicative SGBD (PDO/JDBC/SQLSTATE)", Regex("PDOException|SQLSTATE\\[[0-9A-Z]{5}\\]|java\\.sql\\.SQLException|HibernateException", RegexOption.IGNORE_CASE))
    )

    private val FALLBACK_WORDLIST = listOf(
        "/admin", "/login", "/api", "/api/v1", "/.env", "/.git/config",
        "/phpmyadmin", "/wp-admin", "/backup", "/swagger", "/graphql",
        "/config.php", "/robots.txt", "/sitemap.xml", "/health", "/metrics",
        "/actuator", "/actuator/health", "/dashboard", "/status"
    )

    fun runHttpTlsAndJwtAudit(
        baseClient: OkHttpClient,
        tool: ToolDefinition,
        params: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean,
        targetValidator: (String, AuditScopePolicy?, Boolean, Boolean) -> ScopeValidationResult,
        appendConsole: (String) -> Unit,
        updateProgress: (Float) -> Unit
    ): NativeDiagnosticJsonPayload {
        val url = params["url"].orEmpty().trim()
        val timeoutMs = (params["timeout_ms"]?.toLongOrNull() ?: 8000L).coerceIn(1000L, 30000L)
        val followRedirects = params["follow_redirects"]?.lowercase(Locale.ROOT) != "false"
        val customHeader = params["custom_header"].orEmpty().trim()
        val explicitJwt = params["jwt_token"].orEmpty().trim()

        appendConsole("[SCOPE] Validation du périmètre pour $url…")
        if (tool.requiresScopeAuthorization) {
            val scopeCheck = targetValidator(url, scopePolicy, authorizationConfirmed, true)
            if (!scopeCheck.allowed) {
                throw SecurityException(scopeCheck.rejectionReason ?: "Cible refusée par la politique de périmètre.")
            }
            appendConsole("[SCOPE] Autorisé (${scopeCheck.matchedRule}) · IP(s): ${scopeCheck.resolvedIps.joinToString(", ")}")
        }

        updateProgress(0.25f)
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
        val detectedJwts = linkedMapOf<String, String>()

        if (explicitJwt.isNotBlank()) {
            detectedJwts[explicitJwt] = "Paramètre saisi"
        }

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
                    val hopCheck = targetValidator(resolvedUrl, scopePolicy, authorizationConfirmed, true)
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
                updateProgress(0.6f)

                findings += ToolParsedFinding(
                    title = "Statut HTTP $code (${finalResponse.protocol})",
                    severity = if (code in 200..399) FindingSeverity.INFO else FindingSeverity.LOW,
                    details = "URL finale : $finalUrl · Durée estimée : ${finalResponse.receivedResponseAtMillis - finalResponse.sentRequestAtMillis} ms"
                )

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
                        appendConsole("[CERT] Sujet=${leafCert.subjectX500Principal.name} · Émetteur=${leafCert.issuerX500Principal.name} · Expiration dans $daysLeft j")
                        findings += ToolParsedFinding(
                            title = "Certificat X.509 (${if (daysLeft < 0) "Expiré" else "Valide $daysLeft j"})",
                            severity = certSev,
                            details = "Sujet : ${leafCert.subjectX500Principal.name} | Émetteur : ${leafCert.issuerX500Principal.name}",
                            recommendation = if (daysLeft <= 30) "Renouveler le certificat TLS avant expiration." else ""
                        )
                    }
                }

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

                    JWT_BEARER_REGEX.find(rawCookie)?.value?.let { jwtInCookie ->
                        detectedJwts.putIfAbsent(jwtInCookie, "Cookie $cookieName")
                    }
                }

                for (i in 0 until headers.size) {
                    val hName = headers.name(i)
                    val hVal = headers.value(i)
                    JWT_BEARER_REGEX.find(hVal)?.value?.let { jwtInHeader ->
                        detectedJwts.putIfAbsent(jwtInHeader, "En-tête $hName")
                    }
                }
            }
            break
        }

        if (detectedJwts.isNotEmpty()) {
            appendConsole("[JWT] Analyse structurelle de ${detectedJwts.size} jeton(s) JWT…")
            detectedJwts.forEach { (token, origin) ->
                findings += inspectJwtToken(token, origin)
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

    internal fun inspectJwtToken(token: String, sourceLabel: String): ToolParsedFinding {
        val parts = token.trim().split('.')
        if (parts.size < 2) {
            return ToolParsedFinding(
                title = "Jeton JWT malformé ($sourceLabel)",
                severity = FindingSeverity.LOW,
                details = "Structure JWS attendue en 3 segments séparés par des points.",
                recommendation = "Vérifier le format complet du jeton JWT (header.payload.signature)."
            )
        }

        val headerObj = decodeBase64UrlJson(parts[0])
        val payloadObj = decodeBase64UrlJson(parts[1])
        if (headerObj == null || payloadObj == null) {
            return ToolParsedFinding(
                title = "Décodage JWT impossible ($sourceLabel)",
                severity = FindingSeverity.LOW,
                details = "L'en-tête ou le payload Base64URL n'est pas un objet JSON valide.",
                recommendation = "Vérifier que le jeton est un JWT standard non chiffré (JWS)."
            )
        }

        val alg = (headerObj["alg"] as? JsonPrimitive)?.contentOrNull.orEmpty()
        val typ = (headerObj["typ"] as? JsonPrimitive)?.contentOrNull ?: "JWT"
        val kid = (headerObj["kid"] as? JsonPrimitive)?.contentOrNull
        val iss = (payloadObj["iss"] as? JsonPrimitive)?.contentOrNull
        val exp = (payloadObj["exp"] as? JsonPrimitive)?.longOrNull
        val hasSignature = parts.size >= 3 && parts[2].isNotBlank()
        val nowSec = System.currentTimeMillis() / 1000L

        val issues = mutableListOf<String>()
        var severity = FindingSeverity.INFO
        var rec = "Vérifier la rotation régulière des clés de signature côté serveur."

        if (alg.equals("none", ignoreCase = true) || !hasSignature) {
            issues += "alg=$alg ou signature absente"
            severity = FindingSeverity.CRITICAL
            rec = "Refuser strictement l'algorithme 'none' et exiger une signature RS256/ES256/EdDSA vérifiée."
        } else if (exp == null) {
            issues += "claim exp absent (jeton sans expiration)"
            severity = FindingSeverity.MEDIUM
            rec = "Toujours définir une durée de vie courte via le claim 'exp'."
        } else if (exp < nowSec) {
            val expiredIso = DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochSecond(exp).atOffset(ZoneOffset.UTC))
            issues += "expiré depuis $expiredIso"
            severity = FindingSeverity.MEDIUM
            rec = "Renouveler la session et rejeter tout jeton expiré côté API."
        }

        val expText = exp?.let {
            DateTimeFormatter.ISO_INSTANT.format(Instant.ofEpochSecond(it).atOffset(ZoneOffset.UTC))
        } ?: "absent"

        val metaParts = listOfNotNull(
            "Source: $sourceLabel",
            "typ=$typ",
            "alg=${alg.ifBlank { "?" }}",
            kid?.let { "kid=$it" },
            iss?.let { "iss=$it" },
            "exp=$expText",
            "claims=[${payloadObj.keys.take(8).joinToString(", ")}]"
        )

        val title = if (issues.isEmpty()) {
            "Jeton JWT structurellement conforme ($alg)"
        } else {
            "Anomalie JWT détectée (${issues.joinToString(", ")})"
        }

        return ToolParsedFinding(
            title = title,
            severity = severity,
            details = metaParts.joinToString(" · "),
            recommendation = rec
        )
    }

    private fun decodeBase64UrlJson(segment: String): JsonObject? = runCatching {
        val decoded = Base64.getUrlDecoder().decode(segment)
        val rawText = String(decoded, Charsets.UTF_8)
        jwtJson.parseToJsonElement(rawText) as? JsonObject
    }.getOrNull()

    suspend fun runWebDirectoryEnum(
        context: Context?,
        baseClient: OkHttpClient,
        tool: ToolDefinition,
        params: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean,
        targetValidator: (String, AuditScopePolicy?, Boolean, Boolean) -> ScopeValidationResult,
        appendConsole: (String) -> Unit,
        updateProgress: (Float) -> Unit
    ): NativeDiagnosticJsonPayload = coroutineScope {
        val rawUrl = params["url"].orEmpty().trim().trimEnd('/')
        val customWordlistPath = params["wordlist_path"].orEmpty().trim()
        val timeoutMs = (params["timeout_ms"]?.toLongOrNull() ?: 4000L).coerceIn(500L, 15000L)

        appendConsole("[SCOPE] Validation du périmètre pour $rawUrl…")
        if (tool.requiresScopeAuthorization) {
            val scopeCheck = targetValidator(rawUrl, scopePolicy, authorizationConfirmed, true)
            if (!scopeCheck.allowed) {
                throw SecurityException(scopeCheck.rejectionReason ?: "Cible refusée par la politique de périmètre.")
            }
            appendConsole("[SCOPE] Autorisé (${scopeCheck.matchedRule})")
        }

        val paths = loadWordlistPaths(context, customWordlistPath, appendConsole)
        appendConsole("[DIR] Dictionnaire chargé : ${paths.size} chemin(s) · Concurrence = Semaphore(15)")

        val client = baseClient.newBuilder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        // Calibration soft-404 sur un chemin inexistant
        val baseline404Signature = runCatching {
            val probeReq = Request.Builder()
                .url("$rawUrl/__afro_not_found_probe_94827__")
                .header("User-Agent", "AfroWebServ-DirAudit/1.0")
                .build()
            client.newCall(probeReq).execute().use { resp ->
                val len = resp.body?.string()?.length ?: -1
                if (resp.code == 200) len else -1
            }
        }.getOrDefault(-1)

        if (baseline404Signature >= 0) {
            appendConsole("[DIR] Fallback SPA/Soft-404 détecté (200 OK de taille $baseline404Signature octets) — filtrage actif.")
        }

        val interestingCodes = setOf(200, 204, 301, 302, 401, 403)
        val semaphore = Semaphore(15)
        val completed = AtomicInteger(0)
        val total = paths.size.coerceAtLeast(1)

        data class DirHit(val path: String, val code: Int, val location: String?, val sizeBytes: Int)

        val hits = paths.map { path ->
            async(Dispatchers.IO) {
                semaphore.withPermit {
                    if (!isActive) return@withPermit null
                    val normalizedPath = if (path.startsWith("/")) path else "/$path"
                    val targetUrl = "$rawUrl$normalizedPath"
                    val hit = runCatching {
                        val req = Request.Builder()
                            .url(targetUrl)
                            .header("User-Agent", "AfroWebServ-DirAudit/1.0")
                            .build()
                        client.newCall(req).execute().use { resp ->
                            val code = resp.code
                            if (code !in interestingCodes) {
                                null
                            } else {
                                val location = resp.header("Location")
                                val bodyText = if (code == 200) resp.body?.string().orEmpty() else ""
                                val bodyLen = bodyText.length
                                val isSoft404 = code == 200 && baseline404Signature >= 0 &&
                                    kotlin.math.abs(bodyLen - baseline404Signature) <= 24
                                if (isSoft404) {
                                    null
                                } else {
                                    DirHit(normalizedPath, code, location, bodyLen)
                                }
                            }
                        }
                    }.getOrNull()

                    val done = completed.incrementAndGet()
                    if (done % 25 == 0 || done == total) {
                        updateProgress(0.1f + (0.85f * done.toFloat() / total.toFloat()))
                    }
                    if (hit != null) {
                        appendConsole("[DIR] [${hit.code}] ${hit.path}" + (hit.location?.let { " -> $it" } ?: ""))
                    }
                    hit
                }
            }
        }.awaitAll().filterNotNull()

        val findings = hits.take(100).map { hit ->
            val (sev, rec) = classifyDirectoryHit(hit.path, hit.code)
            val details = buildString {
                append("URL : $rawUrl${hit.path} · Statut HTTP ${hit.code}")
                if (hit.sizeBytes > 0) append(" · Taille : ${hit.sizeBytes} octets")
                if (!hit.location.isNullOrBlank()) append(" · Redirection : ${hit.location}")
            }
            ToolParsedFinding(
                title = "HTTP ${hit.code} — ${hit.path}",
                severity = sev,
                details = details,
                recommendation = rec
            )
        }.toMutableList()

        if (findings.isEmpty()) {
            findings += ToolParsedFinding(
                title = "Aucun chemin sensible ou endpoint actif détecté",
                severity = FindingSeverity.INFO,
                details = "${paths.size} chemins vérifiés sur $rawUrl (codes filtrés : 200, 204, 301, 302, 401, 403)."
            )
        }

        val exposed200Count = hits.count { it.code == 200 || it.code == 204 }
        val restrictedCount = hits.count { it.code == 401 || it.code == 403 }
        val redirectCount = hits.count { it.code == 301 || it.code == 302 }

        NativeDiagnosticJsonPayload(
            toolId = tool.id,
            target = rawUrl,
            status = "${hits.size} ressource(s) détectée(s) sur ${paths.size}",
            summary = "Énumération terminée sur $rawUrl : $exposed200Count accessible(s) (200/204), $redirectCount redirection(s) (301/302), $restrictedCount restreinte(s) (401/403).",
            items = findings
        )
    }

    internal fun classifyDirectoryHit(path: String, code: Int): Pair<FindingSeverity, String> {
        val lower = path.lowercase(Locale.ROOT)
        val highSensitivity = lower.contains("/.env") ||
            lower.contains("/.git") ||
            lower.contains(".sql") ||
            lower.contains(".bak") ||
            lower.contains("backup") ||
            lower.contains("phpinfo") ||
            lower.contains("wp-config") ||
            lower.contains("actuator/env") ||
            lower.contains("/config.") ||
            lower.contains(".htpasswd")

        return when {
            (code == 200 || code == 204) && highSensitivity ->
                FindingSeverity.CRITICAL to "Supprimer ou bloquer immédiatement l'accès public à ce fichier/endpoint sensible ($path)."
            code == 200 && (lower.contains("admin") || lower.contains("phpmyadmin") || lower.contains("swagger") || lower.contains("graphql")) ->
                FindingSeverity.MEDIUM to "Restreindre l'interface d'administration ou documentation API par VPN/IP ou authentification forte."
            code == 200 || code == 204 ->
                FindingSeverity.LOW to "Vérifier que l'exposition publique de $path est attendue."
            code == 401 || code == 403 ->
                FindingSeverity.INFO to "Ressource existante mais protégée par contrôle d'accès ($code)."
            else ->
                FindingSeverity.INFO to "Redirection HTTP $code observée."
        }
    }

    internal fun loadWordlistPaths(
        context: Context?,
        customPath: String,
        appendConsole: (String) -> Unit
    ): List<String> {
        val lines = mutableListOf<String>()

        if (customPath.isNotBlank()) {
            val loadedCustom = runCatching {
                if (customPath.startsWith("content://") && context != null) {
                    context.contentResolver.openInputStream(Uri.parse(customPath))?.bufferedReader(Charsets.UTF_8)?.useLines { seq ->
                        seq.toList()
                    }.orEmpty()
                } else {
                    val f = File(customPath)
                    if (f.exists() && f.isFile) f.readLines(Charsets.UTF_8) else emptyList()
                }
            }.getOrDefault(emptyList())

            if (loadedCustom.isNotEmpty()) {
                appendConsole("[DIR] Dictionnaire personnalisé lu : $customPath")
                lines += loadedCustom
            } else {
                appendConsole("[DIR] Dictionnaire personnalisé introuvable ($customPath), repli sur wordlists/common.txt.")
            }
        }

        if (lines.isEmpty() && context != null) {
            runCatching {
                context.assets.open("wordlists/common.txt").bufferedReader(Charsets.UTF_8).useLines { seq ->
                    lines += seq.toList()
                }
            }
        }

        if (lines.isEmpty()) {
            val localDevFiles = listOf(
                File("src/main/assets/wordlists/common.txt"),
                File("app/src/main/assets/wordlists/common.txt")
            )
            localDevFiles.firstOrNull { it.exists() && it.isFile }?.let { assetFile ->
                lines += assetFile.readLines(Charsets.UTF_8)
            }
        }

        if (lines.isEmpty()) {
            lines += FALLBACK_WORDLIST
        }

        return lines.asSequence()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
            .map { if (it.startsWith("/")) it else "/$it" }
            .distinct()
            .take(500)
            .toList()
    }

    fun runWebDbDiagnostic(
        baseClient: OkHttpClient,
        tool: ToolDefinition,
        params: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean,
        targetValidator: (String, AuditScopePolicy?, Boolean, Boolean) -> ScopeValidationResult,
        appendConsole: (String) -> Unit,
        updateProgress: (Float) -> Unit
    ): NativeDiagnosticJsonPayload {
        val rawUrl = params["url"].orEmpty().trim()
        val paramName = params["param_name"]?.trim()?.takeIf { it.isNotBlank() } ?: "id"
        val timeoutMs = (params["timeout_ms"]?.toLongOrNull() ?: 6000L).coerceIn(1000L, 20000L)

        appendConsole("[SCOPE] Validation du périmètre pour $rawUrl…")
        if (tool.requiresScopeAuthorization) {
            val scopeCheck = targetValidator(rawUrl, scopePolicy, authorizationConfirmed, true)
            if (!scopeCheck.allowed) {
                throw SecurityException(scopeCheck.rejectionReason ?: "Cible refusée par la politique de périmètre.")
            }
            appendConsole("[SCOPE] Autorisé (${scopeCheck.matchedRule})")
        }

        val parsedHttpUrl = rawUrl.toHttpUrlOrNull()
            ?: throw IllegalArgumentException("URL invalide pour le diagnostic paramétrique : $rawUrl")

        val client = baseClient.newBuilder()
            .connectTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .readTimeout(timeoutMs, TimeUnit.MILLISECONDS)
            .followRedirects(false)
            .followSslRedirects(false)
            .build()

        // Requêtes purement diagnostiques de typage et gestion d'erreurs (aucun payload d'exploitation)
        val diagnosticInputs = listOf(
            "Référence nominale (entier)" to "1",
            "Valeur vide" to "",
            "Chaîne alphabétique (type mismatch)" to "afro_diag_type_check",
            "Dépassement de borne numérique" to "99999999999999999999999",
            "Format tableau" to "[]"
        )

        val findings = mutableListOf<ToolParsedFinding>()
        var baselineMs = 0L
        var baselineCode = 0
        val detectedEngines = linkedSetOf<String>()

        diagnosticInputs.forEachIndexed { idx, (label, inputVal) ->
            val probeUrl = parsedHttpUrl.newBuilder()
                .setQueryParameter(paramName, inputVal)
                .build()
            val req = Request.Builder()
                .url(probeUrl)
                .header("User-Agent", "AfroWebServ-DbDiag/1.0")
                .build()

            val t0 = System.currentTimeMillis()
            val responseResult = runCatching {
                client.newCall(req).execute().use { resp ->
                    val bodySample = resp.body?.string().orEmpty().take(65_536)
                    Triple(resp.code, System.currentTimeMillis() - t0, bodySample)
                }
            }
            updateProgress(0.15f + (0.8f * (idx + 1).toFloat() / diagnosticInputs.size.toFloat()))

            responseResult.onSuccess { (code, elapsedMs, bodySample) ->
                if (idx == 0) {
                    baselineMs = elapsedMs.coerceAtLeast(1L)
                    baselineCode = code
                }
                appendConsole("[DB-DIAG] $label ($paramName=${inputVal.ifEmpty { "<vide>" }}) -> HTTP $code (${elapsedMs} ms)")

                val matchedSigs = detectDbErrorSignatures(bodySample)
                matchedSigs.forEach { engine ->
                    if (detectedEngines.add(engine)) {
                        findings += ToolParsedFinding(
                            title = "Signature d'erreur $engine exposée",
                            severity = FindingSeverity.CRITICAL,
                            details = "Le paramètre « $paramName » ($label) a déclenché une trace d'erreur $engine dans la réponse HTTP $code.",
                            recommendation = "Désactiver l'affichage des stack traces/erreurs SQL en production, valider strictement le type attendu et utiliser des requêtes préparées."
                        )
                    }
                }

                if (idx > 0 && code >= 500 && matchedSigs.isEmpty()) {
                    findings += ToolParsedFinding(
                        title = "Erreur serveur HTTP $code sur validation de type ($label)",
                        severity = FindingSeverity.MEDIUM,
                        details = "Référence HTTP $baselineCode vs HTTP $code sur « $paramName » (${elapsedMs} ms).",
                        recommendation = "Ajouter une validation défensive des entrées côté serveur (retourner HTTP 400 sans exception non gérée)."
                    )
                }

                val latencyThresholdMs = maxOf(1500L, baselineMs * 3L)
                if (idx > 0 && elapsedMs > latencyThresholdMs) {
                    findings += ToolParsedFinding(
                        title = "Variation anormale du temps de réponse (${elapsedMs} ms)",
                        severity = FindingSeverity.LOW,
                        details = "Latence de référence : $baselineMs ms vs $elapsedMs ms pour « $label » sur $paramName.",
                        recommendation = "Vérifier les requêtes non indexées, timeouts SGBD et la validation préalable des entrées."
                    )
                }
            }.onFailure { err ->
                appendConsole("[DB-DIAG] Échec requête ($label) : ${err.message}")
            }
        }

        if (findings.isEmpty()) {
            findings += ToolParsedFinding(
                title = "Gestion des erreurs applicatives & SGBD saine",
                severity = FindingSeverity.INFO,
                details = "Aucune trace SQL/NoSQL exposée ni erreur 500 détectée sur le paramètre « $paramName » (latence base : $baselineMs ms, HTTP $baselineCode)."
            )
        }

        val critCount = findings.count { it.severity == FindingSeverity.CRITICAL }
        val medCount = findings.count { it.severity == FindingSeverity.MEDIUM }
        return NativeDiagnosticJsonPayload(
            toolId = tool.id,
            target = rawUrl,
            status = "$critCount signature(s) critique(s), $medCount avertissement(s)",
            summary = "Diagnostic défensif paramétrique terminé sur $rawUrl (paramètre « $paramName »).",
            items = findings
        )
    }

    internal fun detectDbErrorSignatures(responseBody: String): List<String> {
        if (responseBody.isBlank()) return emptyList()
        return DB_ERROR_SIGNATURES
            .filter { it.regex.containsMatchIn(responseBody) }
            .map { it.engine }
            .distinct()
    }
}
