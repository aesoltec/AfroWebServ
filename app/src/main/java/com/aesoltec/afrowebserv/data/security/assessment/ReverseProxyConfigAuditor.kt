package com.aesoltec.afrowebserv.data.security.assessment

data class ReverseProxyFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String
)

data class ReverseProxyAuditReport(
    val detectedServer: String,
    val linesScanned: Int,
    val findings: List<ReverseProxyFinding>,
    val score: Int
)

/**
 * Auditeur statique hors-ligne de configurations NGINX / Apache / Caddy (`DEF-26`).
 * Vérifie les mauvaises pratiques courantes (exposition de version, autoindex, TLS obsolète,
 * CORS ouvert, fichiers sensibles non bloqués, en-têtes manquants).
 * 100 % hors-ligne : zéro requête réseau, zéro test intrusif.
 */
object ReverseProxyConfigAuditor {

    private val NGINX_MARKERS = Regex("\\b(server_name|proxy_pass|ssl_protocols|server_tokens|location\\s+/)", RegexOption.IGNORE_CASE)
    private val APACHE_MARKERS = Regex("(<VirtualHost|ServerTokens|Options\\s+[+-]?Indexes|SSLProtocol|Header\\s+(always\\s+)?set)", RegexOption.IGNORE_CASE)
    private val CADDY_MARKERS = Regex("\\b(reverse_proxy|file_server\\s+browse|tls\\s+protocols|encode\\s+gzip)", RegexOption.IGNORE_CASE)

    private val SERVER_TOKENS_ON = Regex("^\\s*server_tokens\\s+on\\b", RegexOption.IGNORE_CASE)
    private val APACHE_TOKENS_VERBOSE = Regex("^\\s*ServerTokens\\s+(Full|OS|Minor|Minimal|Major)\\b", RegexOption.IGNORE_CASE)
    private val AUTOINDEX_ON = Regex("^\\s*(autoindex\\s+on|Options\\s+[^#\\n]*\\+?Indexes\\b|file_server\\s+browse)", RegexOption.IGNORE_CASE)
    private val WEAK_TLS = Regex("(ssl_protocols|SSLProtocol|protocols).*\\b(SSLv2|SSLv3|TLSv1\\.0|TLSv1\\.1|TLSv1(?![.\\w]))\\b", RegexOption.IGNORE_CASE)
    private val WEAK_CIPHER = Regex("(ssl_ciphers|SSLCipherSuite).*\\b(RC4|DES|3DES|MD5|EXPORT|NULL|aNULL)\\b", RegexOption.IGNORE_CASE)
    private val WILDCARD_CORS = Regex("(Access-Control-Allow-Origin[\"']?\\s+[\"']?\\*|header\\s+Access-Control-Allow-Origin\\s+\"?\\*\"?)", RegexOption.IGNORE_CASE)
    private val PROXY_SSL_OFF = Regex("^\\s*proxy_ssl_verify\\s+off\\b", RegexOption.IGNORE_CASE)
    private val SERVER_STATUS_OPEN = Regex("(location\\s+/(server-status|server-info|stub_status)|SetHandler\\s+server-status)", RegexOption.IGNORE_CASE)
    private val DENY_RULE = Regex("\\b(deny\\s+all|Require\\s+local|Require\\s+ip)\\b", RegexOption.IGNORE_CASE)
    private val DOTFILE_DENY = Regex("location\\s+~\\s+\\\\?/\\\\?\\.", RegexOption.IGNORE_CASE)
    private val HSTS_HEADER = Regex("Strict-Transport-Security", RegexOption.IGNORE_CASE)
    private val XFO_HEADER = Regex("X-Frame-Options", RegexOption.IGNORE_CASE)
    private val XCTO_HEADER = Regex("X-Content-Type-Options", RegexOption.IGNORE_CASE)

    fun analyzeConfig(rawConfig: String): ReverseProxyAuditReport {
        val activeLines = rawConfig.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }

        val joined = activeLines.joinToString("\n")
        val detectedServer = when {
            NGINX_MARKERS.containsMatchIn(joined) -> "NGINX"
            APACHE_MARKERS.containsMatchIn(joined) -> "Apache HTTPD"
            CADDY_MARKERS.containsMatchIn(joined) -> "Caddy"
            else -> "Générique Web"
        }

        val findings = mutableListOf<ReverseProxyFinding>()
        val hasDenyRule = DENY_RULE.containsMatchIn(joined)

        activeLines.firstOrNull { SERVER_TOKENS_ON.containsMatchIn(it) || APACHE_TOKENS_VERBOSE.containsMatchIn(it) }?.let { line ->
            findings += ReverseProxyFinding(
                ruleId = "PROXY-VERSION-EXPOSED",
                title = "Version du serveur web exposée",
                severity = FindingSeverity.LOW,
                evidence = line.take(120),
                remediation = "Configurez `server_tokens off;` (NGINX) ou `ServerTokens Prod` + `ServerSignature Off` (Apache)."
            )
        }

        activeLines.firstOrNull { AUTOINDEX_ON.containsMatchIn(it) }?.let { line ->
            findings += ReverseProxyFinding(
                ruleId = "PROXY-AUTOINDEX",
                title = "Listage automatique de répertoires activé",
                severity = FindingSeverity.MEDIUM,
                evidence = line.take(120),
                remediation = "Désactivez `autoindex off;` / `Options -Indexes` / retirez `browse` de `file_server`."
            )
        }

        activeLines.firstOrNull { WEAK_TLS.containsMatchIn(it) }?.let { line ->
            findings += ReverseProxyFinding(
                ruleId = "PROXY-WEAK-TLS",
                title = "Protocoles TLS/SSL obsolètes autorisés (SSLv3 / TLS 1.0 / 1.1)",
                severity = FindingSeverity.HIGH,
                evidence = line.take(120),
                remediation = "Restreignez à `TLSv1.2 TLSv1.3` uniquement."
            )
        }

        activeLines.firstOrNull { WEAK_CIPHER.containsMatchIn(it) }?.let { line ->
            findings += ReverseProxyFinding(
                ruleId = "PROXY-WEAK-CIPHER",
                title = "Suites cryptographiques faibles détectées (RC4 / 3DES / MD5 / EXPORT)",
                severity = FindingSeverity.HIGH,
                evidence = line.take(120),
                remediation = "Utilisez des suites AEAD modernes (AES-GCM / CHACHA20-POLY1305) avec PFS (ECDHE)."
            )
        }

        activeLines.firstOrNull { PROXY_SSL_OFF.containsMatchIn(it) }?.let { line ->
            findings += ReverseProxyFinding(
                ruleId = "PROXY-TLS-VERIFY-OFF",
                title = "Vérification TLS backend désactivée (`proxy_ssl_verify off`)",
                severity = FindingSeverity.HIGH,
                evidence = line.take(120),
                remediation = "Activez `proxy_ssl_verify on;` et configurez `proxy_ssl_trusted_certificate`."
            )
        }

        activeLines.firstOrNull { WILDCARD_CORS.containsMatchIn(it) }?.let { line ->
            findings += ReverseProxyFinding(
                ruleId = "PROXY-CORS-WILDCARD",
                title = "Politique CORS permissive (`Access-Control-Allow-Origin: *`)",
                severity = FindingSeverity.MEDIUM,
                evidence = line.take(120),
                remediation = "Limitez l'origine CORS aux domaines explicitement autorisés (ne combinez jamais `*` avec credentials)."
            )
        }

        activeLines.firstOrNull { SERVER_STATUS_OPEN.containsMatchIn(it) }?.let { line ->
            if (!hasDenyRule) {
                findings += ReverseProxyFinding(
                    ruleId = "PROXY-STATUS-EXPOSED",
                    title = "Endpoint de diagnostic (`/server-status` ou `stub_status`) sans restriction d'accès",
                    severity = FindingSeverity.MEDIUM,
                    evidence = line.take(120),
                    remediation = "Restreignez ces endpoints aux adresses internes (`allow 127.0.0.1; deny all;` ou `Require local`)."
                )
            }
        }

        if (activeLines.isNotEmpty() && detectedServer == "NGINX" && !DOTFILE_DENY.containsMatchIn(joined)) {
            findings += ReverseProxyFinding(
                ruleId = "PROXY-DOTFILES",
                title = "Aucune règle explicite bloquant les fichiers cachés (`.env`, `.git`)",
                severity = FindingSeverity.MEDIUM,
                evidence = "Bloc `location ~ /\\.` absent",
                remediation = "Ajoutez `location ~ /\\.(?!well-known) { deny all; }` pour empêcher toute fuite de `.env` ou `.git`."
            )
        }

        if (activeLines.isNotEmpty()) {
            val missingHeaders = buildList {
                if (!HSTS_HEADER.containsMatchIn(joined)) add("Strict-Transport-Security")
                if (!XFO_HEADER.containsMatchIn(joined)) add("X-Frame-Options")
                if (!XCTO_HEADER.containsMatchIn(joined)) add("X-Content-Type-Options")
            }
            if (missingHeaders.isNotEmpty()) {
                findings += ReverseProxyFinding(
                    ruleId = "PROXY-SEC-HEADERS",
                    title = "En-têtes de sécurité HTTP manquants dans la configuration",
                    severity = FindingSeverity.LOW,
                    evidence = "Absents : ${missingHeaders.joinToString(", ")}",
                    remediation = "Ajoutez HSTS, `X-Frame-Options: DENY` (ou CSP `frame-ancestors`) et `X-Content-Type-Options: nosniff`."
                )
            }
        }

        return ReverseProxyAuditReport(
            detectedServer = detectedServer,
            linesScanned = activeLines.size,
            findings = findings,
            score = computeScore(findings.map { it.severity })
        )
    }

    private fun computeScore(severities: List<FindingSeverity>): Int {
        var score = 100
        severities.forEach { sev ->
            score -= when (sev) {
                FindingSeverity.CRITICAL -> 25
                FindingSeverity.HIGH -> 18
                FindingSeverity.MEDIUM -> 10
                FindingSeverity.LOW -> 5
                FindingSeverity.INFO -> 0
            }
        }
        return score.coerceIn(0, 100)
    }
}
