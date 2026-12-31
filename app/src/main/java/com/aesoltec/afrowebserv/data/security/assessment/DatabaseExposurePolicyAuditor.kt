package com.aesoltec.afrowebserv.data.security.assessment

data class DbPolicyFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val engineHint: String,
    val evidence: String,
    val remediation: String
)

data class DatabasePolicyAuditReport(
    val linesAnalyzed: Int,
    val detectedEngines: List<String>,
    val findings: List<DbPolicyFinding>,
    val score: Int
)

/**
 * Auditeur défensif hors-ligne d'exposition & durcissement Bases de Données (`DEF-14`).
 * Couvre PostgreSQL (`pg_hba.conf`, `postgresql.conf`), MySQL/MariaDB (`my.cnf`),
 * MongoDB (`mongod.conf`), Redis (`redis.conf`), MSSQL et chaînes de connexion URI.
 * 100 % local : zéro requête réseau, zéro injection, zéro test offensif.
 */
object DatabaseExposurePolicyAuditor {

    private data class DbRule(
        val id: String,
        val engine: String,
        val title: String,
        val severity: FindingSeverity,
        val regex: Regex,
        val remediation: String,
        val redactEvidence: Boolean = false
    )

    private val RULES = listOf(
        DbRule(
            id = "DB-BIND-ALL",
            engine = "Multi-SGBD",
            title = "Écoute réseau ouverte sur toutes les interfaces (0.0.0.0 / *)",
            severity = FindingSeverity.HIGH,
            regex = Regex("^\\s*(bind-address|bindip|bind|listen_addresses)\\s*[:=]?\\s*['\"]?(0\\.0\\.0\\.0|\\*|::)['\"]?(\\s|$)", RegexOption.IGNORE_CASE),
            remediation = "Restreignez l'écoute à `127.0.0.1` ou au sous-réseau applicatif privé, puis filtrez par pare-feu."
        ),
        DbRule(
            id = "PG-TRUST-AUTH",
            engine = "PostgreSQL",
            title = "Authentification PostgreSQL `trust` sans mot de passe",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("^\\s*(host|hostssl|hostnossl|local)\\s+.*\\btrust\\b\\s*$", RegexOption.IGNORE_CASE),
            remediation = "Remplacez `trust` par `scram-sha-256` dans `pg_hba.conf` et rechargez PostgreSQL."
        ),
        DbRule(
            id = "PG-MD5-AUTH",
            engine = "PostgreSQL",
            title = "Authentification PostgreSQL `md5` obsolète",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("^\\s*(host|hostssl|hostnossl|local)\\s+.*\\bmd5\\b\\s*$", RegexOption.IGNORE_CASE),
            remediation = "Migrez vers `scram-sha-256` (et définissez `password_encryption = scram-sha-256`)."
        ),
        DbRule(
            id = "PG-SSL-OFF",
            engine = "PostgreSQL",
            title = "Chiffrement TLS désactivé sur PostgreSQL (`ssl = off`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(ssl\\s*=\\s*off|sslmode\\s*=\\s*disable)\\b", RegexOption.IGNORE_CASE),
            remediation = "Activez `ssl = on` côté serveur et `sslmode=verify-full` côté client."
        ),
        DbRule(
            id = "MYSQL-SKIP-GRANT",
            engine = "MySQL / MariaDB",
            title = "Option dangereuse `skip-grant-tables` active",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\bskip-grant-tables\\b", RegexOption.IGNORE_CASE),
            remediation = "Retirez immédiatement `skip-grant-tables` de `my.cnf` et redémarrez le service."
        ),
        DbRule(
            id = "MYSQL-NO-LOCAL-INFILE",
            engine = "MySQL / MariaDB",
            title = "Lecture de fichiers locaux `local-infile` activée",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("\\blocal[_-]infile\\s*[:=]\\s*(1|on|true)\\b", RegexOption.IGNORE_CASE),
            remediation = "Définissez `local-infile=0` dans `[mysqld]` et `[client]` si non requis."
        ),
        DbRule(
            id = "MONGO-AUTH-OFF",
            engine = "MongoDB",
            title = "Contrôle d'accès MongoDB désactivé (`authorization: disabled`)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\bauthorization\\s*[:=]\\s*['\"]?disabled['\"]?\\b", RegexOption.IGNORE_CASE),
            remediation = "Définissez `security.authorization: enabled` et créez des rôles à moindre privilège."
        ),
        DbRule(
            id = "REDIS-PROTECTED-OFF",
            engine = "Redis",
            title = "Mode protégé Redis désactivé (`protected-mode no`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("^\\s*protected-mode\\s+no\\b", RegexOption.IGNORE_CASE),
            remediation = "Activez `protected-mode yes`, configurez des ACL (`user ...`) et TLS."
        ),
        DbRule(
            id = "REDIS-DANGEROUS-CMD",
            engine = "Redis",
            title = "Commande Redis critique non restreinte (FLUSHALL / CONFIG / EVAL)",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("^\\s*rename-command\\s+(FLUSHALL|FLUSHDB|CONFIG|DEBUG)\\s+\"(?!\")", RegexOption.IGNORE_CASE),
            remediation = "Désactivez les commandes d'administration sensibles via `acl` ou `rename-command CMD \"\"`."
        ),
        DbRule(
            id = "DB-TLS-OFF-URI",
            engine = "Multi-SGBD",
            title = "Connexion base de données sans TLS (`tls=false` / `Encrypt=False` / `ssl=false`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(tls\\s*[:=]\\s*false|ssl\\s*[:=]\\s*false|encrypt\\s*[:=]\\s*false|trustservercertificate\\s*[:=]\\s*true)\\b", RegexOption.IGNORE_CASE),
            remediation = "Activez TLS avec vérification stricte du certificat (`Encrypt=True;TrustServerCertificate=False`)."
        ),
        DbRule(
            id = "DB-URI-CREDS",
            engine = "Multi-SGBD",
            title = "Identifiants intégrés en clair dans une chaîne de connexion URI",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(postgres|postgresql|mysql|mariadb|mongodb|mongodb\\+srv|redis|rediss|sqlserver)://[^/\\s:@]+:[^@\\s]+@", RegexOption.IGNORE_CASE),
            remediation = "Sortez les identifiants du code/config et injectez-les via un gestionnaire de secrets ou variables chiffrées.",
            redactEvidence = true
        ),
        DbRule(
            id = "DB-DEFAULT-USER",
            engine = "Multi-SGBD",
            title = "Compte administrateur par défaut référencé (`sa` / `root` sans mot de passe ou vide)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\b(password|pwd|pass)\\s*[:=]\\s*['\"]?(['\"]|\\s*$|root|admin|password|123456)\\b", RegexOption.IGNORE_CASE),
            remediation = "Utilisez des comptes applicatifs nominatifs à privilèges minimaux avec mots de passe forts et uniques.",
            redactEvidence = true
        )
    )

    private val URI_SECRET_REGEX = Regex("(://[^/\\s:@]+:)[^@\\s]+(@)")
    private val KV_SECRET_REGEX = Regex("((?:password|pwd|pass|requirepass)\\s*[:=]\\s*)['\"]?[^\\s;'\",]+['\"]?", RegexOption.IGNORE_CASE)

    fun analyzeConfig(rawText: String): DatabasePolicyAuditReport {
        val lines = rawText.lines()
        val findings = mutableListOf<DbPolicyFinding>()
        val seenIds = mutableSetOf<String>()
        val engines = linkedSetOf<String>()
        var analyzedLines = 0

        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";") || trimmed.startsWith("--")) {
                return@forEachIndexed
            }
            analyzedLines++
            detectEngineHint(trimmed)?.let { engines += it }

            RULES.forEach { rule ->
                if (rule.id !in seenIds && rule.regex.containsMatchIn(trimmed)) {
                    seenIds += rule.id
                    if (rule.engine != "Multi-SGBD") engines += rule.engine
                    val safeEvidence = if (rule.redactEvidence) redactSecrets(trimmed) else trimmed
                    findings += DbPolicyFinding(
                        ruleId = rule.id,
                        title = rule.title,
                        severity = rule.severity,
                        engineHint = rule.engine,
                        evidence = "L${idx + 1}: ${safeEvidence.take(110)}",
                        remediation = rule.remediation
                    )
                }
            }
        }

        // Check Redis requirepass absence only if Redis config was detected
        if ("Redis" in engines && !lines.any { l ->
                val t = l.trim()
                !t.startsWith("#") && (t.startsWith("requirepass ", ignoreCase = true) || t.startsWith("user ", ignoreCase = true))
            }
        ) {
            findings += DbPolicyFinding(
                ruleId = "REDIS-NO-AUTH",
                title = "Aucune directive `requirepass` ni ACL détectée dans cet extrait Redis",
                severity = FindingSeverity.HIGH,
                engineHint = "Redis",
                evidence = "Absence de requirepass / user ACL",
                remediation = "Configurez des ACL Redis (v6+) ou a minima un `requirepass` robuste."
            )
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

        return DatabasePolicyAuditReport(
            linesAnalyzed = analyzedLines,
            detectedEngines = if (engines.isEmpty()) listOf("Générique / SQL-NoSQL") else engines.toList(),
            findings = findings.sortedByDescending { it.severity.weight },
            score = score.coerceIn(0, 100)
        )
    }

    private fun detectEngineHint(line: String): String? {
        val l = line.lowercase()
        return when {
            l.contains("pg_hba") || l.contains("postgresql") || l.contains("postgres://") || l.startsWith("listen_addresses") -> "PostgreSQL"
            l.contains("[mysqld]") || l.contains("mysql://") || l.contains("mariadb") || l.contains("skip-grant-tables") -> "MySQL / MariaDB"
            l.contains("mongodb") || l.contains("bindip") || l.contains("security:") -> "MongoDB"
            l.contains("protected-mode") || l.contains("requirepass") || l.contains("redis://") || l.contains("rediss://") -> "Redis"
            l.contains("sqlserver") || l.contains("trustservercertificate") -> "MSSQL"
            else -> null
        }
    }

    internal fun redactSecrets(input: String): String {
        val step1 = URI_SECRET_REGEX.replace(input) { m -> "${m.groupValues[1]}***${m.groupValues[2]}" }
        return KV_SECRET_REGEX.replace(step1) { m -> "${m.groupValues[1]}***" }
    }
}
