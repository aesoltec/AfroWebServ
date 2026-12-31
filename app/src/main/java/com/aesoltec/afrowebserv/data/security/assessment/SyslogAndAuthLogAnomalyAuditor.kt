package com.aesoltec.afrowebserv.data.security.assessment

data class LogAnomalyFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val occurrences: Int,
    val remediation: String
)

data class LogAuditSummaryReport(
    val linesScanned: Int,
    val topSourceIps: List<Pair<String, Int>>,
    val findings: List<LogAnomalyFinding>,
    val score: Int
)

/**
 * Analyseur défensif hors-ligne de journaux Auth / Syslog / Web (`DEF-25`).
 * Outil Blue-Team de triage d'incidents : agrège les tentatives d'authentification échouées,
 * les connexions root, les erreurs 401/403 et les motifs de sondage web dans les logs locaux.
 * 100 % hors-ligne : zéro requête réseau, zéro attaque.
 */
object SyslogAndAuthLogAnomalyAuditor {

    private val IPV4_REGEX = Regex("\\b(?:\\d{1,3}\\.){3}\\d{1,3}\\b")
    private val AUTH_FAIL_REGEX = Regex("(failed password|invalid user|authentication failure|logon failure|failed publickey)", RegexOption.IGNORE_CASE)
    private val ROOT_LOGIN_OK_REGEX = Regex("accepted\\s+(password|publickey)\\s+for\\s+root\\b", RegexOption.IGNORE_CASE)
    private val SUDO_FAIL_REGEX = Regex("(sudo:.*incorrect password|not in sudoers|authentication failure.*sudo)", RegexOption.IGNORE_CASE)
    private val WEB_401_403_REGEX = Regex("\"\\s+(401|403)\\s+\\d+")
    private val WEB_PROBE_REGEX = Regex("(\\.\\./|wp-login\\.php|xmlrpc\\.php|/\\.env|/\\.git/config|union\\s+select|%27\\s*or|<script)", RegexOption.IGNORE_CASE)

    fun analyzeLogs(rawLogs: String): LogAuditSummaryReport {
        val lines = rawLogs.lines()
        val ipCounts = mutableMapOf<String, Int>()
        var scanned = 0
        var authFails = 0
        var rootLogins = 0
        var sudoFails = 0
        var webDenied = 0
        var webProbes = 0

        lines.forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEach
            scanned++

            val isAnomaly = when {
                AUTH_FAIL_REGEX.containsMatchIn(trimmed) -> { authFails++; true }
                ROOT_LOGIN_OK_REGEX.containsMatchIn(trimmed) -> { rootLogins++; true }
                SUDO_FAIL_REGEX.containsMatchIn(trimmed) -> { sudoFails++; true }
                WEB_PROBE_REGEX.containsMatchIn(trimmed) -> { webProbes++; true }
                WEB_401_403_REGEX.containsMatchIn(trimmed) -> { webDenied++; true }
                else -> false
            }

            if (isAnomaly) {
                IPV4_REGEX.find(trimmed)?.value?.let { ip ->
                    ipCounts[ip] = (ipCounts[ip] ?: 0) + 1
                }
            }
        }

        val findings = mutableListOf<LogAnomalyFinding>()
        if (authFails > 0) {
            findings += LogAnomalyFinding(
                ruleId = "LOG-AUTH-FAILS",
                title = "Échecs d'authentification / tentatives par force brute",
                severity = if (authFails >= 10) FindingSeverity.HIGH else FindingSeverity.MEDIUM,
                occurrences = authFails,
                remediation = "Activez `fail2ban` / `pam_faillock`, limitez les IP autorisées et migrez vers clés SSH + MFA."
            )
        }
        if (rootLogins > 0) {
            findings += LogAnomalyFinding(
                ruleId = "LOG-ROOT-LOGIN",
                title = "Connexions SSH directes sur le compte `root` réussies",
                severity = FindingSeverity.HIGH,
                occurrences = rootLogins,
                remediation = "Désactivez `PermitRootLogin` et imposez un compte nommé avec élévation `sudo` tracée."
            )
        }
        if (sudoFails > 0) {
            findings += LogAnomalyFinding(
                ruleId = "LOG-SUDO-FAIL",
                title = "Tentatives `sudo` échouées ou non autorisées",
                severity = FindingSeverity.MEDIUM,
                occurrences = sudoFails,
                remediation = "Vérifiez l'identité des utilisateurs concernés et contrôlez les membres du groupe `sudo` / `wheel`."
            )
        }
        if (webProbes > 0) {
            findings += LogAnomalyFinding(
                ruleId = "LOG-WEB-PROBES",
                title = "Motifs de sondage / requêtes suspectes détectés dans les logs Web",
                severity = if (webProbes >= 5) FindingSeverity.HIGH else FindingSeverity.MEDIUM,
                occurrences = webProbes,
                remediation = "Vérifiez les règles WAF/reverse-proxy, bloquez l'exposition de `.env`/`.git` et bannissez les IP récidivistes."
            )
        }
        if (webDenied >= 5) {
            findings += LogAnomalyFinding(
                ruleId = "LOG-WEB-401-403",
                title = "Rafale de réponses HTTP 401/403 (accès refusés)",
                severity = FindingSeverity.LOW,
                occurrences = webDenied,
                remediation = "Surveillez les IP sources et appliquez un rate-limiting sur les endpoints d'authentification."
            )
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

        return LogAuditSummaryReport(
            linesScanned = scanned,
            topSourceIps = ipCounts.entries.sortedByDescending { it.value }.take(8).map { it.key to it.value },
            findings = findings.sortedByDescending { it.severity.weight },
            score = score.coerceIn(0, 100)
        )
    }
}
