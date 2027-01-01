package com.aesoltec.afrowebserv.data.security.assessment

data class WebAppConfigFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String
)

data class WebAppConfigAuditReport(
    val detectedStack: String,
    val linesScanned: Int,
    val findings: List<WebAppConfigFinding>,
    val score: Int
)

/**
 * Auditeur statique hors-ligne de configurations d'applications Web (`DEF-32`).
 * Couvre `php.ini`, ASP.NET `web.config`, Django/Flask/Node configs, cookies de session et CSP.
 * 100 % hors-ligne : zéro requête HTTP, zéro test intrusif.
 */
object WebAppConfigPolicyAuditor {

    private data class WebRule(
        val id: String,
        val title: String,
        val severity: FindingSeverity,
        val regex: Regex,
        val remediation: String
    )

    private val PHP_MARKER = Regex("\\b(display_errors|expose_php|allow_url_include|session\\.cookie_httponly)\\b", RegexOption.IGNORE_CASE)
    private val DOTNET_MARKER = Regex("(<customErrors|<compilation\\s+debug|httpCookies)", RegexOption.IGNORE_CASE)
    private val PY_JS_MARKER = Regex("\\b(DEBUG\\s*=|ALLOWED_HOSTS|SESSION_COOKIE_SECURE|CSRF_COOKIE_SECURE|Content-Security-Policy)\\b", RegexOption.IGNORE_CASE)

    private val RULES = listOf(
        WebRule(
            id = "WEB-DISPLAY-ERRORS",
            title = "Affichage détaillé des erreurs activé en production (`display_errors` / `DEBUG`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("^\\s*(display_errors\\s*=\\s*(on|1|true)|debug\\s*=\\s*true|compilation\\s+debug\\s*=\\s*\"true\"|customerrors\\s+mode\\s*=\\s*\"off\")", RegexOption.IGNORE_CASE),
            remediation = "Désactivez les modes debug/erreurs détaillées en production et journalisez uniquement côté serveur."
        ),
        WebRule(
            id = "WEB-EXPOSE-PHP",
            title = "Version du moteur exposée (`expose_php = On`)",
            severity = FindingSeverity.LOW,
            regex = Regex("^\\s*expose_php\\s*=\\s*(on|1|true)\\b", RegexOption.IGNORE_CASE),
            remediation = "Définissez `expose_php = Off` dans `php.ini`."
        ),
        WebRule(
            id = "WEB-ALLOW-URL-INCLUDE",
            title = "Inclusion de fichiers distants activée (`allow_url_include = On`)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("^\\s*allow_url_include\\s*=\\s*(on|1|true)\\b", RegexOption.IGNORE_CASE),
            remediation = "Définissez `allow_url_include = Off` (et `allow_url_fopen = Off` si inutile)."
        ),
        WebRule(
            id = "WEB-COOKIE-NO-HTTPONLY",
            title = "Cookie de session sans drapeau `HttpOnly`",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(session\\.cookie_httponly\\s*=\\s*(0|off|false)|httponly\\s*[:=]\\s*false)\\b", RegexOption.IGNORE_CASE),
            remediation = "Activez `HttpOnly = true` pour empêcher l'accès aux cookies de session depuis JavaScript."
        ),
        WebRule(
            id = "WEB-COOKIE-NO-SECURE",
            title = "Cookie de session sans drapeau `Secure`",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(session\\.cookie_secure\\s*=\\s*(0|off|false)|session_cookie_secure\\s*=\\s*false|requiressl\\s*=\\s*\"false\")\\b", RegexOption.IGNORE_CASE),
            remediation = "Imposez `Secure = true` et `SameSite=Lax` ou `Strict` sur tous les cookies de session."
        ),
        WebRule(
            id = "WEB-ALLOWED-HOSTS-WILDCARD",
            title = "`ALLOWED_HOSTS = ['*']` (validation de l'en-tête `Host` contournée)",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("allowed_hosts\\s*=\\s*\\[\\s*['\"]\\*['\"]\\s*\\]", RegexOption.IGNORE_CASE),
            remediation = "Listez explicitement les noms de domaine autorisés en production."
        ),
        WebRule(
            id = "WEB-CSP-WEAK",
            title = "Politique CSP permissive (`unsafe-inline` / `unsafe-eval` / `default-src *`)",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("('unsafe-inline'|'unsafe-eval'|default-src\\s+\\*)", RegexOption.IGNORE_CASE),
            remediation = "Retirez `unsafe-inline`/`unsafe-eval` et utilisez des nonces ou hashes SHA-256 stricts."
        ),
        WebRule(
            id = "WEB-CSRF-DISABLED",
            title = "Protection CSRF désactivée dans la configuration",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(csrf_?enabled|wtf_csrf_enabled|disable_csrf)\\s*[:=]\\s*(false|0|true)\\b", RegexOption.IGNORE_CASE),
            remediation = "Conservez la protection CSRF active sur toutes les routes modifiant l'état authentifié par cookie."
        ),
        WebRule(
            id = "WEB-REGISTER-GLOBALS",
            title = "Option obsolète `register_globals = On` détectée",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("^\\s*register_globals\\s*=\\s*(on|1|true)\\b", RegexOption.IGNORE_CASE),
            remediation = "Désactivez `register_globals` et mettez à jour vers une version PHP supportée (8.2+)."
        )
    )

    fun analyzeConfig(rawConfig: String): WebAppConfigAuditReport {
        val activeLines = rawConfig.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith(";") }
        val joined = activeLines.joinToString("\n")
        val stack = when {
            PHP_MARKER.containsMatchIn(joined) -> "PHP (php.ini)"
            DOTNET_MARKER.containsMatchIn(joined) -> "ASP.NET (web.config)"
            PY_JS_MARKER.containsMatchIn(joined) -> "Web App (Python / JS / CSP)"
            else -> "Configuration Web générique"
        }

        val findings = mutableListOf<WebAppConfigFinding>()
        val seenIds = mutableSetOf<String>()

        activeLines.forEachIndexed { idx, line ->
            RULES.forEach { rule ->
                if (rule.id == "WEB-CSRF-DISABLED") {
                    val isDisableTrue = Regex("disable_csrf\\s*[:=]\\s*true", RegexOption.IGNORE_CASE).containsMatchIn(line)
                    val isEnableFalse = Regex("(csrf_?enabled|wtf_csrf_enabled)\\s*[:=]\\s*(false|0)", RegexOption.IGNORE_CASE).containsMatchIn(line)
                    if (!isDisableTrue && !isEnableFalse) return@forEach
                }
                if (rule.id !in seenIds && rule.regex.containsMatchIn(line)) {
                    seenIds += rule.id
                    findings += WebAppConfigFinding(
                        ruleId = rule.id,
                        title = rule.title,
                        severity = rule.severity,
                        evidence = "L${idx + 1}: ${line.take(110)}",
                        remediation = rule.remediation
                    )
                }
            }
        }

        var score = 100
        findings.forEach { f ->
            score -= when (f.severity) {
                FindingSeverity.CRITICAL -> 25
                FindingSeverity.HIGH -> 18
                FindingSeverity.MEDIUM -> 10
                FindingSeverity.LOW -> 5
                FindingSeverity.INFO -> 0
            }
        }
        return WebAppConfigAuditReport(
            detectedStack = stack,
            linesScanned = activeLines.size,
            findings = findings,
            score = score.coerceIn(0, 100)
        )
    }
}
