package com.aesoltec.afrowebserv.data.security.assessment

data class DnsServerFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String
)

data class DnsServerAuditReport(
    val detectedServer: String,
    val linesScanned: Int,
    val findings: List<DnsServerFinding>,
    val score: Int
)

/**
 * Auditeur statique hors-ligne de politiques DNS (`named.conf` BIND, `unbound.conf`, `dnsmasq.conf`, MikroTik `/ip dns`) (`DEF-28`).
 * Prévient l'amplification DNS (récursion ouverte), les transferts de zone AXFR non restreints
 * et la désactivation de DNSSEC.
 * 100 % hors-ligne : zéro requête réseau.
 */
object DnsServerPolicyAuditor {

    private val BIND_MARKER = Regex("\\b(allow-recursion|allow-transfer|dnssec-validation|recursion\\s+yes|options\\s*\\{)", RegexOption.IGNORE_CASE)
    private val UNBOUND_MARKER = Regex("\\b(access-control:|hide-identity:|hide-version:|auto-trust-anchor-file:)", RegexOption.IGNORE_CASE)
    private val MIKROTIK_MARKER = Regex("(/ip\\s+dns|allow-remote-requests)", RegexOption.IGNORE_CASE)
    private val DNSMASQ_MARKER = Regex("\\b(dhcp-range=|server=|bogus-priv|domain-needed)", RegexOption.IGNORE_CASE)

    private val OPEN_RECURSION = Regex("(allow-recursion\\s*\\{\\s*any\\s*;|access-control:\\s*0\\.0\\.0\\.0/0\\s+allow|access-control:\\s*::/0\\s+allow)", RegexOption.IGNORE_CASE)
    private val MIKROTIK_REMOTE_REQ = Regex("allow-remote-requests\\s*=\\s*yes", RegexOption.IGNORE_CASE)
    private val OPEN_AXFR = Regex("allow-transfer\\s*\\{\\s*any\\s*;", RegexOption.IGNORE_CASE)
    private val DNSSEC_OFF = Regex("dnssec-validation\\s+no\\b", RegexOption.IGNORE_CASE)
    private val VERSION_NOT_HIDDEN = Regex("version\\s+\"(?!none|not disclosed)[^\"]+\"", RegexOption.IGNORE_CASE)
    private val RATE_LIMIT_PRESENT = Regex("\\b(rate-limit|ratelimit)\\b", RegexOption.IGNORE_CASE)
    private val BIND_HIDE_VERSION = Regex("(version\\s+\"none\"|hide-version:\\s*yes)", RegexOption.IGNORE_CASE)
    private val LARGE_EDNS = Regex("(edns-udp-size|max-udp-size)\\s*[:=]?\\s*(\\d+)", RegexOption.IGNORE_CASE)

    fun analyzeConfig(rawConfig: String): DnsServerAuditReport {
        val activeLines = rawConfig.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("//") && !it.startsWith(";") }
        val joined = activeLines.joinToString("\n")

        val server = when {
            BIND_MARKER.containsMatchIn(joined) -> "BIND9"
            UNBOUND_MARKER.containsMatchIn(joined) -> "Unbound"
            MIKROTIK_MARKER.containsMatchIn(joined) -> "MikroTik RouterOS DNS"
            DNSMASQ_MARKER.containsMatchIn(joined) -> "dnsmasq"
            else -> "DNS générique"
        }

        val findings = mutableListOf<DnsServerFinding>()

        activeLines.firstOrNull { OPEN_RECURSION.containsMatchIn(it) }?.let { line ->
            findings += DnsServerFinding(
                ruleId = "DNS-OPEN-RECURSION",
                title = "Récursion DNS ouverte à Internet (`any` / `0.0.0.0/0`)",
                severity = FindingSeverity.CRITICAL,
                evidence = line.take(120),
                remediation = "Restreignez `allow-recursion` / `access-control` aux seuls sous-réseaux clients internes."
            )
        }

        activeLines.firstOrNull { MIKROTIK_REMOTE_REQ.containsMatchIn(it) }?.let { line ->
            findings += DnsServerFinding(
                ruleId = "DNS-MIKROTIK-REMOTE",
                title = "MikroTik `allow-remote-requests=yes` actif (risque d'open resolver si WAN non filtré)",
                severity = FindingSeverity.HIGH,
                evidence = line.take(120),
                remediation = "Ajoutez des règles firewall `drop` sur TCP/UDP 53 en entrée depuis l'interface `WAN` (`in-interface-list=WAN`)."
            )
        }

        activeLines.firstOrNull { OPEN_AXFR.containsMatchIn(it) }?.let { line ->
            findings += DnsServerFinding(
                ruleId = "DNS-OPEN-AXFR",
                title = "Transfert de zone AXFR ouvert (`allow-transfer { any; }`)",
                severity = FindingSeverity.HIGH,
                evidence = line.take(120),
                remediation = "Remplacez `any` par `none;` ou listez uniquement les IP des serveurs secondaires avec clé TSIG."
            )
        }

        activeLines.firstOrNull { DNSSEC_OFF.containsMatchIn(it) }?.let { line ->
            findings += DnsServerFinding(
                ruleId = "DNS-DNSSEC-DISABLED",
                title = "Validation DNSSEC désactivée",
                severity = FindingSeverity.MEDIUM,
                evidence = line.take(120),
                remediation = "Activez `dnssec-validation auto;` pour protéger vos résolveurs contre l'empoisonnement de cache."
            )
        }

        if ((server == "BIND9" || server == "Unbound") && !BIND_HIDE_VERSION.containsMatchIn(joined)) {
            val evidence = activeLines.firstOrNull { VERSION_NOT_HIDDEN.containsMatchIn(it) }?.take(120)
                ?: "Directive de masquage version absente"
            findings += DnsServerFinding(
                ruleId = "DNS-VERSION-EXPOSED",
                title = "Version du serveur DNS potentiellement exposée (`CHAOS TXT version.bind`)",
                severity = FindingSeverity.LOW,
                evidence = evidence,
                remediation = "Configurez `version \"none\";` (BIND) ou `hide-version: yes` / `hide-identity: yes` (Unbound)."
            )
        }

        activeLines.firstOrNull {
            val m = LARGE_EDNS.find(it)
            m != null && (m.groupValues[2].toIntOrNull() ?: 0) > 1232
        }?.let { line ->
            findings += DnsServerFinding(
                ruleId = "DNS-EDNS-AMPLIFICATION",
                title = "Taille de paquet EDNS UDP > 1232 octets (risque de fragmentation/amplification)",
                severity = FindingSeverity.LOW,
                evidence = line.take(120),
                remediation = "Limitez `edns-udp-size` / `max-udp-size` à `1232` conformément au DNS Flag Day."
            )
        }

        if (server == "BIND9" && !RATE_LIMIT_PRESENT.containsMatchIn(joined)) {
            findings += DnsServerFinding(
                ruleId = "DNS-NO-RRL",
                title = "Limitation de débit de réponses DNS (RRL) absente",
                severity = FindingSeverity.INFO,
                evidence = "Bloc `rate-limit { ... }` non détecté",
                remediation = "Activez `rate-limit { responses-per-second 10; };` pour limiter l'abus en amplification DDoS."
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
        return DnsServerAuditReport(
            detectedServer = server,
            linesScanned = activeLines.size,
            findings = findings,
            score = score.coerceIn(0, 100)
        )
    }
}
