package com.aesoltec.afrowebserv.data.security.assessment

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.util.Locale

data class HygieneCheckFinding(
    val title: String,
    val severity: FindingSeverity,
    val passed: Boolean,
    val evidence: String,
    val remediation: String
)

data class WebSurfaceHygieneReport(
    val targetUrl: String,
    val detectedCms: String,
    val serverBanner: String,
    val poweredByBanner: String,
    val findings: List<HygieneCheckFinding>,
    val score: Int,
    val error: String? = null
)

/**
 * Auditeur passif d'hygiène Web & fichiers publics standards (équivalent passif Nikto/WPScan — `DEF-11`).
 * Vérifie uniquement `/robots.txt`, `/sitemap.xml`, `/.well-known/security.txt`, les en-têtes
 * `Server`/`X-Powered-By` et la balise `<meta name="generator">`.
 * Zéro fuzzing, zéro dictionnaire, zéro test d'injection ou d'exploitation.
 */
object WebSurfaceHygieneAuditor {

    private val GENERATOR_REGEX = Regex(
        """<meta[^>]+name=["']generator["'][^>]+content=["']([^"']{1,120})["']""",
        RegexOption.IGNORE_CASE
    )
    private val GENERATOR_REV_REGEX = Regex(
        """<meta[^>]+content=["']([^"']{1,120})["'][^>]+name=["']generator["']""",
        RegexOption.IGNORE_CASE
    )

    suspend fun auditSiteHygiene(
        rawUrl: String,
        scope: AuditScopePolicy?,
        explicitAuthorizationConfirmed: Boolean
    ): WebSurfaceHygieneReport = withContext(Dispatchers.IO) {
        val baseInput = rawUrl.trim().let {
            if (it.startsWith("http://", true) || it.startsWith("https://", true)) it else "https://$it"
        }
        val validation = ScopePolicyValidator.validateTarget(
            rawTarget = baseInput,
            scope = scope,
            explicitAuthorizationConfirmed = explicitAuthorizationConfirmed,
            resolveDns = true
        )
        if (!validation.allowed) {
            return@withContext WebSurfaceHygieneReport(
                targetUrl = baseInput,
                detectedCms = "—",
                serverBanner = "",
                poweredByBanner = "",
                findings = emptyList(),
                score = 0,
                error = validation.rejectionReason ?: "URL hors périmètre autorisé."
            )
        }

        val parsed = runCatching { URL(baseInput) }.getOrNull()
            ?: return@withContext WebSurfaceHygieneReport(baseInput, "—", "", "", emptyList(), 0, "URL invalide.")
        val origin = buildString {
            append(parsed.protocol).append("://").append(parsed.host)
            if (parsed.port != -1) append(':').append(parsed.port)
        }

        val home = fetchPassiveGet(origin, readBody = true)
        if (home.error != null) {
            return@withContext WebSurfaceHygieneReport(origin, "—", "", "", emptyList(), 0, home.error)
        }

        val robots = fetchPassiveGet("$origin/robots.txt", readBody = true)
        val securityTxt = fetchPassiveGet("$origin/.well-known/security.txt", readBody = true)
        val sitemap = fetchPassiveGet("$origin/sitemap.xml", readBody = false)

        val findings = evaluateHygieneSignals(
            serverBanner = home.serverHeader,
            poweredByBanner = home.poweredByHeader,
            htmlBody = home.body,
            robotsStatus = robots.statusCode,
            robotsBody = robots.body,
            securityTxtStatus = securityTxt.statusCode,
            securityTxtBody = securityTxt.body,
            sitemapStatus = sitemap.statusCode
        )

        val detectedCms = detectCmsHint(home.body, home.poweredByHeader)
        val score = computeScore(findings)

        WebSurfaceHygieneReport(
            targetUrl = origin,
            detectedCms = detectedCms,
            serverBanner = home.serverHeader,
            poweredByBanner = home.poweredByHeader,
            findings = findings,
            score = score
        )
    }

    internal fun evaluateHygieneSignals(
        serverBanner: String,
        poweredByBanner: String,
        htmlBody: String,
        robotsStatus: Int,
        robotsBody: String,
        securityTxtStatus: Int,
        securityTxtBody: String,
        sitemapStatus: Int
    ): List<HygieneCheckFinding> {
        val out = mutableListOf<HygieneCheckFinding>()

        val serverHasVersion = serverBanner.contains(Regex("/\\d"))
        out += HygieneCheckFinding(
            title = "Exposition de version serveur (Server)",
            severity = if (serverHasVersion) FindingSeverity.LOW else FindingSeverity.INFO,
            passed = !serverHasVersion,
            evidence = serverBanner.ifBlank { "En-tête absent" },
            remediation = "Masquez le numéro de version (ex: server_tokens off sur Nginx, ServerTokens Prod sur Apache)."
        )

        val hasPoweredBy = poweredByBanner.isNotBlank()
        out += HygieneCheckFinding(
            title = "Exposition technologique (X-Powered-By)",
            severity = if (hasPoweredBy) FindingSeverity.LOW else FindingSeverity.INFO,
            passed = !hasPoweredBy,
            evidence = poweredByBanner.ifBlank { "En-tête absent" },
            remediation = "Désactivez X-Powered-By (expose_php=Off ou suppression au reverse-proxy)."
        )

        val generator = extractGeneratorMeta(htmlBody)
        out += HygieneCheckFinding(
            title = "Balise HTML meta generator",
            severity = if (generator != null) FindingSeverity.LOW else FindingSeverity.INFO,
            passed = generator == null,
            evidence = generator ?: "Aucune balise generator exposée",
            remediation = "Retirez la balise <meta name=\"generator\"> pour limiter l'empreinte passive du CMS."
        )

        val hasSecurityTxt = securityTxtStatus in 200..299 && securityTxtBody.contains("contact:", ignoreCase = true)
        out += HygieneCheckFinding(
            title = "Politique /.well-known/security.txt (RFC 9116)",
            severity = FindingSeverity.INFO,
            passed = hasSecurityTxt,
            evidence = if (hasSecurityTxt) "Présent avec Contact:" else "Absent (HTTP $securityTxtStatus)",
            remediation = "Publiez /.well-known/security.txt afin de faciliter le signalement responsable de failles."
        )

        val sensitiveRobots = robotsBody.lineSequence()
            .filter { it.trimStart().startsWith("Disallow:", ignoreCase = true) }
            .map { it.substringAfter(":").trim() }
            .filter { path ->
                val l = path.lowercase(Locale.ROOT)
                l.contains("admin") || l.contains("backup") || l.contains("config") || l.contains("private")
            }
            .take(5)
            .toList()
        out += HygieneCheckFinding(
            title = "Chemins sensibles listés dans robots.txt",
            severity = if (sensitiveRobots.isNotEmpty()) FindingSeverity.LOW else FindingSeverity.INFO,
            passed = sensitiveRobots.isEmpty(),
            evidence = when {
                robotsStatus !in 200..299 -> "robots.txt absent (HTTP $robotsStatus)"
                sensitiveRobots.isNotEmpty() -> sensitiveRobots.joinToString(", ")
                else -> "Aucun chemin sensible évident"
            },
            remediation = "Ne comptez pas sur robots.txt pour protéger des pages privées : exigez une authentification côté serveur."
        )

        out += HygieneCheckFinding(
            title = "Index sitemap.xml",
            severity = FindingSeverity.INFO,
            passed = true,
            evidence = if (sitemapStatus in 200..299) "Disponible (HTTP $sitemapStatus)" else "Absent (HTTP $sitemapStatus)",
            remediation = "Vérifiez qu'aucune URL d'administration ou de pré-production n'est référencée dans sitemap.xml."
        )

        return out
    }

    internal fun extractGeneratorMeta(html: String): String? {
        if (html.isBlank()) return null
        return (GENERATOR_REGEX.find(html) ?: GENERATOR_REV_REGEX.find(html))?.groupValues?.getOrNull(1)?.trim()
    }

    internal fun detectCmsHint(html: String, poweredBy: String): String {
        val gen = extractGeneratorMeta(html)
        if (!gen.isNullOrBlank()) return gen
        val lower = html.lowercase(Locale.ROOT)
        return when {
            lower.contains("wp-content/") || lower.contains("wp-includes/") -> "WordPress (indice passif HTML)"
            lower.contains("drupal-settings-json") || lower.contains("/sites/default/files") -> "Drupal (indice passif HTML)"
            lower.contains("joomla") -> "Joomla (indice passif HTML)"
            lower.contains("__next_data__") -> "Next.js"
            poweredBy.contains("php", ignoreCase = true) -> "Application PHP"
            else -> "Non identifié passivement"
        }
    }

    private fun computeScore(findings: List<HygieneCheckFinding>): Int {
        var score = 100
        findings.forEach { f ->
            if (!f.passed) {
                score -= when (f.severity) {
                    FindingSeverity.CRITICAL -> 25
                    FindingSeverity.HIGH -> 18
                    FindingSeverity.MEDIUM -> 12
                    FindingSeverity.LOW -> 8
                    FindingSeverity.INFO -> 4
                }
            }
        }
        return score.coerceIn(0, 100)
    }

    private data class FetchResult(
        val statusCode: Int,
        val serverHeader: String = "",
        val poweredByHeader: String = "",
        val body: String = "",
        val error: String? = null
    )

    private fun fetchPassiveGet(urlString: String, readBody: Boolean): FetchResult {
        var conn: HttpURLConnection? = null
        return try {
            conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                instanceFollowRedirects = true
                connectTimeout = 5000
                readTimeout = 6000
                setRequestProperty("User-Agent", "AfroWebServ-WebHygieneAudit/1.0")
            }
            val code = conn.responseCode
            val server = conn.getHeaderField("Server").orEmpty().trim()
            val powered = conn.getHeaderField("X-Powered-By").orEmpty().trim()
            val body = if (readBody && code in 200..299) {
                val stream = conn.inputStream
                stream.bufferedReader(Charsets.UTF_8).use { reader ->
                    val buf = CharArray(16 * 1024)
                    val read = reader.read(buf)
                    if (read > 0) String(buf, 0, read) else ""
                }
            } else ""
            FetchResult(code, server, powered, body)
        } catch (e: Exception) {
            FetchResult(0, error = "Impossible de joindre $urlString : ${e.message ?: "timeout"}")
        } finally {
            conn?.disconnect()
        }
    }
}
