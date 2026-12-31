package com.aesoltec.afrowebserv.data.security.assessment

data class FirewallFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String
)

data class FirewallPolicyAuditReport(
    val rulesAnalyzed: Int,
    val findings: List<FirewallFinding>,
    val score: Int
)

/**
 * Auditeur hors-ligne de règles pare-feu multi-constructeurs (`DEF-21`).
 * Universel : `iptables` / `nftables`, `UFW`, BSD `pf` (pfSense/OPNsense), ACL Cisco, exports texte.
 * Zéro connexion active, zéro contournement : analyse défensive 100 % locale.
 */
object FirewallRulePolicyAuditor {

    private data class FwRule(
        val id: String,
        val title: String,
        val severity: FindingSeverity,
        val regex: Regex,
        val remediation: String
    )

    private val RULES = listOf(
        FwRule(
            id = "FW-DEFAULT-ACCEPT",
            title = "Politique pare-feu par défaut permissive (`ACCEPT` / `ALLOW INCOMING`)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("(-P\\s+(INPUT|FORWARD)\\s+ACCEPT|ufw\\s+default\\s+allow\\s+incoming|policy\\s+accept)", RegexOption.IGNORE_CASE),
            remediation = "Appliquez le principe du moindre privilège : politique par défaut `DROP` / `deny incoming` puis ouvrez uniquement les flux requis."
        ),
        FwRule(
            id = "FW-ALLOW-ANY-ANY",
            title = "Règle permissive Any-to-Any détectée",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("(permit\\s+(ip|any)\\s+any\\s+any|pass\\s+(in\\s+)?(quick\\s+)?from\\s+any\\s+to\\s+any|allow\\s+from\\s+any\\s+to\\s+any|-s\\s+0\\.0\\.0\\.0/0\\s+-d\\s+0\\.0\\.0\\.0/0\\s+-j\\s+ACCEPT)", RegexOption.IGNORE_CASE),
            remediation = "Supprimez cette règle générique et remplacez-la par des règles filtrées par IP source, destination et port."
        ),
        FwRule(
            id = "FW-EXPOSE-TELNET-FTP",
            title = "Port en clair critique exposé (Telnet 23 / FTP 21 / TFTP 69)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("(\\b(ALLOW|ACCEPT|PASS|PERMIT)\\b.*\\b(dport|port|eq|to)\\s+(21|23|69|ftp|telnet|tftp)\\b|\\b(dport|port|eq)\\s+(21|23|69|ftp|telnet|tftp)\\b.*\\b(ACCEPT|ALLOW|PASS|PERMIT)\\b)", RegexOption.IGNORE_CASE),
            remediation = "Fermez ces protocoles en clair et migrez vers SSH (22) / SFTP."
        ),
        FwRule(
            id = "FW-EXPOSE-ADMIN-ANY",
            title = "Port d'administration exposé à tous (SSH/RDP/Winbox/SMB)",
            severity = FindingSeverity.HIGH,
            regex = Regex("(0\\.0\\.0\\.0/0|any|anywhere).*\\b(ACCEPT|ALLOW|PASS|PERMIT)\\b.*\\b(22|3389|445|8291|161|ssh|rdp|smb|snmp)\\b|\\b(ALLOW|ACCEPT|PASS|PERMIT)\\b.*(0\\.0\\.0\\.0/0|any|anywhere).*\\b(22|3389|445|8291|161|ssh|rdp|smb|snmp)\\b", RegexOption.IGNORE_CASE),
            remediation = "Restreignez l'accès admin aux IP de bastion/VPN uniquement (jamais `0.0.0.0/0` ou `any`)."
        ),
        FwRule(
            id = "FW-EXPOSE-DB-ANY",
            title = "Port base de données exposé publiquement (3306 / 5432 / 27017 / 6379 / 1433)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("(\\b(ALLOW|ACCEPT|PASS|PERMIT)\\b.*\\b(3306|5432|27017|6379|1433|9200)\\b|\\b(dport|port|eq)\\s+(3306|5432|27017|6379|1433|9200)\\b.*\\b(ACCEPT|ALLOW|PASS|PERMIT)\\b)", RegexOption.IGNORE_CASE),
            remediation = "Isolez les bases de données dans un sous-réseau privé accessible uniquement depuis le backend applicatif."
        ),
        FwRule(
            id = "FW-NO-LOGGING",
            title = "Journalisation explicite absente sur règle de blocage",
            severity = FindingSeverity.LOW,
            regex = Regex("^\\s*(iptables.*-j\\s+DROP|ufw\\s+deny\\s+)(?!.*log)", RegexOption.IGNORE_CASE),
            remediation = "Activez une journalisation limitée en débit (`-m limit` / `log`) sur les règles critiques pour faciliter l'investigation."
        )
    )

    fun analyzeRules(rawText: String): FirewallPolicyAuditReport {
        val lines = rawText.lines()
        val findings = mutableListOf<FirewallFinding>()
        val seenIds = mutableSetOf<String>()
        var count = 0

        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";") || trimmed.startsWith("!")) {
                return@forEachIndexed
            }
            count++
            RULES.forEach { rule ->
                if (rule.id !in seenIds && rule.regex.containsMatchIn(trimmed)) {
                    seenIds += rule.id
                    findings += FirewallFinding(
                        ruleId = rule.id,
                        title = rule.title,
                        severity = rule.severity,
                        evidence = "L${idx + 1}: ${trimmed.take(110)}",
                        remediation = rule.remediation
                    )
                }
            }
        }

        var score = 100
        findings.forEach { f ->
            score -= when (f.severity) {
                FindingSeverity.CRITICAL -> 25
                FindingSeverity.HIGH -> 16
                FindingSeverity.MEDIUM -> 10
                FindingSeverity.LOW -> 5
                FindingSeverity.INFO -> 0
            }
        }

        return FirewallPolicyAuditReport(
            rulesAnalyzed = count,
            findings = findings.sortedByDescending { it.severity.weight },
            score = score.coerceIn(0, 100)
        )
    }
}
