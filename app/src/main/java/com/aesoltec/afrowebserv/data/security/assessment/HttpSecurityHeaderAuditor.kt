package com.aesoltec.afrowebserv.data.security.assessment

import com.aesoltec.afrowebserv.data.network.NetworkToolboxEngine
import com.aesoltec.afrowebserv.data.network.SslCertificateReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.security.SecureRandom
import java.security.cert.X509Certificate
import java.util.Locale
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SSLContext
import javax.net.ssl.TrustManager
import javax.net.ssl.X509TrustManager

data class HeaderCheckResult(
    val headerName: String,
    val present: Boolean,
    val value: String,
    val severity: FindingSeverity,
    val passed: Boolean,
    val recommendation: String
)

data class HttpSecurityAuditReport(
    val targetUrl: String,
    val statusCode: Int,
    val grade: String, // A+, A, B, C, D, F
    val score: Int, // 0..100
    val usesHttps: Boolean,
    val checks: List<HeaderCheckResult>,
    val sslReport: SslCertificateReport? = null,
    val serverDisclosure: String = "",
    val error: String? = null
)

/**
 * Inspecteur défensif des en-têtes de sécurité HTTP et de la posture TLS/SSL.
 * Effectue uniquement une requête standard HEAD/GET sans aucune injection ni payload.
 */
object HttpSecurityHeaderAuditor {

    suspend fun auditUrl(
        rawInput: String,
        scope: AuditScopePolicy? = null,
        explicitAuthorizationConfirmed: Boolean = true
    ): HttpSecurityAuditReport = withContext(Dispatchers.IO) {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) {
            return@withContext errorReport(trimmed, "Veuillez saisir une URL ou une IP.")
        }
        val normalized = if (trimmed.startsWith("http://", true) || trimmed.startsWith("https://", true)) {
            trimmed
        } else {
            "https://$trimmed"
        }
        val validation = ScopePolicyValidator.validateTarget(
            rawTarget = normalized,
            scope = scope,
            explicitAuthorizationConfirmed = explicitAuthorizationConfirmed,
            resolveDns = true
        )
        if (!validation.allowed) {
            return@withContext errorReport(normalized, validation.rejectionReason ?: "Cible hors périmètre autorisé.")
        }
        val parsed = runCatching { URL(normalized) }.getOrNull()
            ?: return@withContext errorReport(normalized, "URL invalide.")
        if (parsed.protocol != "http" && parsed.protocol != "https") {
            return@withContext errorReport(normalized, "Seuls HTTP et HTTPS sont supportés.")
        }

        val isLocal = ScopePolicyValidator.isPrivateIpv4(parsed.host) || isPrivateOrLocal(parsed.host)
        var statusCode = -1
        val headersMap = linkedMapOf<String, String>()
        var errorMsg: String? = null

        var conn: HttpURLConnection? = null
        try {
            conn = openConnection(parsed, allowSelfSignedForLocal = isLocal)
            statusCode = conn.responseCode
            conn.headerFields.forEach { (key, values) ->
                if (!key.isNullOrBlank() && values.isNotEmpty()) {
                    headersMap[key.lowercase(Locale.ROOT)] = values.joinToString("; ")
                }
            }
        } catch (e: Exception) {
            errorMsg = e.message ?: "Hôte injoignable."
        } finally {
            runCatching { conn?.disconnect() }
        }

        if (statusCode < 0 && errorMsg != null) {
            return@withContext errorReport(normalized, errorMsg)
        }

        val sslReport = if (parsed.protocol.equals("https", ignoreCase = true)) {
            runCatching {
                NetworkToolboxEngine.inspectSslAndHttp(normalized).sslReport
            }.getOrNull()
        } else null

        evaluateHeaders(
            targetUrl = normalized,
            statusCode = statusCode,
            headersLowerCase = headersMap,
            sslReport = sslReport
        )
    }

    fun evaluateHeaders(
        targetUrl: String,
        statusCode: Int,
        headersLowerCase: Map<String, String>,
        sslReport: SslCertificateReport? = null
    ): HttpSecurityAuditReport {
        val usesHttps = targetUrl.startsWith("https://", ignoreCase = true)
        val checks = mutableListOf<HeaderCheckResult>()
        var score = 100

        // 1. HTTPS transport check
        if (!usesHttps) {
            score -= 30
            checks += HeaderCheckResult(
                headerName = "Transport HTTPS",
                present = false,
                value = "HTTP en clair",
                severity = FindingSeverity.CRITICAL,
                passed = false,
                recommendation = "Activez HTTPS (TLS 1.2/1.3) et redirigez tout le trafic HTTP vers HTTPS."
            )
        } else {
            checks += HeaderCheckResult(
                headerName = "Transport HTTPS",
                present = true,
                value = sslReport?.protocol?.ifBlank { "TLS" } ?: "HTTPS",
                severity = FindingSeverity.INFO,
                passed = true,
                recommendation = "Transport chiffré actif."
            )
        }

        // 2. HSTS
        val hsts = headersLowerCase["strict-transport-security"].orEmpty()
        val hstsOk = hsts.isNotBlank() && hsts.contains("max-age=", ignoreCase = true)
        if (usesHttps && !hstsOk) score -= 15
        checks += HeaderCheckResult(
            headerName = "Strict-Transport-Security",
            present = hsts.isNotBlank(),
            value = hsts.ifBlank { "Absent" },
            severity = if (usesHttps) FindingSeverity.HIGH else FindingSeverity.LOW,
            passed = hstsOk,
            recommendation = "Ajoutez : Strict-Transport-Security: max-age=31536000; includeSubDomains"
        )

        // 3. Content-Security-Policy
        val csp = headersLowerCase["content-security-policy"].orEmpty()
        if (csp.isBlank()) score -= 15
        checks += HeaderCheckResult(
            headerName = "Content-Security-Policy",
            present = csp.isNotBlank(),
            value = csp.take(80).ifBlank { "Absent" },
            severity = FindingSeverity.HIGH,
            passed = csp.isNotBlank(),
            recommendation = "Définissez une politique CSP restrictive (default-src 'self') contre l'injection XSS."
        )

        // 4. X-Frame-Options
        val xfo = headersLowerCase["x-frame-options"].orEmpty()
        val xfoOk = xfo.equals("DENY", true) || xfo.equals("SAMEORIGIN", true) ||
            csp.contains("frame-ancestors", ignoreCase = true)
        if (!xfoOk) score -= 10
        checks += HeaderCheckResult(
            headerName = "X-Frame-Options",
            present = xfo.isNotBlank(),
            value = xfo.ifBlank { "Absent" },
            severity = FindingSeverity.MEDIUM,
            passed = xfoOk,
            recommendation = "Ajoutez X-Frame-Options: DENY ou SAMEORIGIN pour bloquer le clickjacking."
        )

        // 5. X-Content-Type-Options
        val xcto = headersLowerCase["x-content-type-options"].orEmpty()
        val xctoOk = xcto.contains("nosniff", ignoreCase = true)
        if (!xctoOk) score -= 8
        checks += HeaderCheckResult(
            headerName = "X-Content-Type-Options",
            present = xcto.isNotBlank(),
            value = xcto.ifBlank { "Absent" },
            severity = FindingSeverity.MEDIUM,
            passed = xctoOk,
            recommendation = "Ajoutez X-Content-Type-Options: nosniff."
        )

        // 6. Referrer-Policy
        val refPolicy = headersLowerCase["referrer-policy"].orEmpty()
        if (refPolicy.isBlank()) score -= 5
        checks += HeaderCheckResult(
            headerName = "Referrer-Policy",
            present = refPolicy.isNotBlank(),
            value = refPolicy.ifBlank { "Absent" },
            severity = FindingSeverity.LOW,
            passed = refPolicy.isNotBlank(),
            recommendation = "Ajoutez Referrer-Policy: strict-origin-when-cross-origin."
        )

        // 7. Permissions-Policy
        val permPolicy = headersLowerCase["permissions-policy"].orEmpty()
        if (permPolicy.isBlank()) score -= 5
        checks += HeaderCheckResult(
            headerName = "Permissions-Policy",
            present = permPolicy.isNotBlank(),
            value = permPolicy.take(60).ifBlank { "Absent" },
            severity = FindingSeverity.LOW,
            passed = permPolicy.isNotBlank(),
            recommendation = "Restreignez les API sensibles via Permissions-Policy (camera=(), geolocation=())."
        )

        // 8. Server / X-Powered-By disclosure
        val server = headersLowerCase["server"].orEmpty()
        val powered = headersLowerCase["x-powered-by"].orEmpty()
        val disclosure = listOf(server, powered).filter { it.isNotBlank() }.joinToString(" | ")
        val leaksVersion = Regex("\\d+\\.\\d+").containsMatchIn(disclosure)
        if (leaksVersion) score -= 7
        checks += HeaderCheckResult(
            headerName = "Masquage version serveur",
            present = disclosure.isNotBlank(),
            value = disclosure.ifBlank { "Masqué" },
            severity = FindingSeverity.LOW,
            passed = !leaksVersion,
            recommendation = "Masquez les numéros de version dans les en-têtes Server et X-Powered-By."
        )

        // 9. Permissive CORS check
        val acao = headersLowerCase["access-control-allow-origin"].orEmpty()
        if (acao.trim() == "*") {
            score -= 8
            checks += HeaderCheckResult(
                headerName = "CORS (Access-Control-Allow-Origin)",
                present = true,
                value = "*",
                severity = FindingSeverity.MEDIUM,
                passed = false,
                recommendation = "Évitez le joker '*' sur des endpoints authentifiés ou d'administration."
            )
        }

        // 10. TLS Certificate trust/expiry
        if (sslReport != null) {
            if (sslReport.isExpired) {
                score -= 25
                checks += HeaderCheckResult(
                    headerName = "Certificat TLS (Expiration)",
                    present = true,
                    value = "Expiré (${sslReport.validUntil})",
                    severity = FindingSeverity.CRITICAL,
                    passed = false,
                    recommendation = "Renouvelez immédiatement le certificat TLS."
                )
            } else if (!sslReport.isTrustedBySystem) {
                score -= 10
                checks += HeaderCheckResult(
                    headerName = "Chaîne de confiance TLS",
                    present = true,
                    value = "Auto-signé / non fiable",
                    severity = FindingSeverity.MEDIUM,
                    passed = false,
                    recommendation = "Déployez un certificat émis par une AC reconnue (ex. Let's Encrypt) pour les portails exposés."
                )
            }
            if (sslReport.protocol.contains("TLSv1.0", true) || sslReport.protocol.contains("TLSv1.1", true)) {
                score -= 20
                checks += HeaderCheckResult(
                    headerName = "Version protocole TLS",
                    present = true,
                    value = sslReport.protocol,
                    severity = FindingSeverity.HIGH,
                    passed = false,
                    recommendation = "Désactivez TLS 1.0/1.1 et imposez TLS 1.2 minimum (idéalement TLS 1.3)."
                )
            }
        }

        val clamped = score.coerceIn(0, 100)
        val grade = when {
            clamped >= 92 -> "A+"
            clamped >= 80 -> "A"
            clamped >= 65 -> "B"
            clamped >= 50 -> "C"
            clamped >= 35 -> "D"
            else -> "F"
        }

        return HttpSecurityAuditReport(
            targetUrl = targetUrl,
            statusCode = statusCode,
            grade = grade,
            score = clamped,
            usesHttps = usesHttps,
            checks = checks,
            sslReport = sslReport,
            serverDisclosure = disclosure
        )
    }

    private fun openConnection(url: URL, allowSelfSignedForLocal: Boolean): HttpURLConnection {
        val conn = (url.openConnection() as HttpURLConnection).apply {
            requestMethod = "GET"
            connectTimeout = 4500
            readTimeout = 4500
            instanceFollowRedirects = false
            setRequestProperty("User-Agent", "AfroWebServ-SecAudit/1.0")
        }
        if (conn is HttpsURLConnection && allowSelfSignedForLocal) {
            val tm = arrayOf<TrustManager>(object : X509TrustManager {
                override fun checkClientTrusted(c: Array<X509Certificate>?, a: String?) {}
                override fun checkServerTrusted(c: Array<X509Certificate>?, a: String?) {}
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            })
            val sc = SSLContext.getInstance("TLS")
            sc.init(null, tm, SecureRandom())
            conn.sslSocketFactory = sc.socketFactory
            conn.hostnameVerifier = HostnameVerifier { _, _ -> true }
        }
        return conn
    }

    private fun isPrivateOrLocal(host: String): Boolean {
        val h = host.lowercase(Locale.ROOT).trim()
        if (h == "localhost" || h == "127.0.0.1" || h.endsWith(".local")) return true
        if (h.startsWith("192.168.") || h.startsWith("10.") || h.startsWith("169.254.")) return true
        if (h.startsWith("172.")) {
            val second = h.substringAfter("172.").substringBefore(".").toIntOrNull()
            if (second != null && second in 16..31) return true
        }
        return false
    }

    private fun errorReport(url: String, message: String) = HttpSecurityAuditReport(
        targetUrl = url,
        statusCode = -1,
        grade = "—",
        score = 0,
        usesHttps = url.startsWith("https://", true),
        checks = emptyList(),
        error = message
    )
}
