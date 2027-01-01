package com.aesoltec.afrowebserv.data.security.assessment

data class SqlPolicyFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String
)

data class SqlPolicyAuditReport(
    val linesScanned: Int,
    val findings: List<SqlPolicyFinding>,
    val score: Int
)

/**
 * Auditeur statique hors-ligne de requêtes SQL et schémas (`DEF-31`).
 * Revue de code défensive (SAST) pour repérer les anti-patrons risqués dans des extraits
 * `.sql`, PHP, Python, JS ou Kotlin/Java afin de les corriger (requêtes préparées, moindre privilège).
 * 100 % hors-ligne : ne génère aucun payload et n'envoie aucune requête.
 */
object SqlCodePolicyAuditor {

    private data class SqlRule(
        val id: String,
        val title: String,
        val severity: FindingSeverity,
        val regex: Regex,
        val remediation: String,
        val redactEvidence: Boolean = false
    )

    private val RULES = listOf(
        SqlRule(
            id = "SQL-DYNAMIC-CONCAT",
            title = "Construction dynamique de requête SQL par concaténation / interpolation",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("[\"'].*\\b(SELECT|INSERT|UPDATE|DELETE)\\b[^\"']*([\"']\\s*(\\+|\\.)|\\\$\\{?|%s|\\.format\\()", RegexOption.IGNORE_CASE),
            remediation = "Remplacez la concaténation par des requêtes paramétrées / préparées (PDO, PreparedStatement, Room `@Query`, paramètres SQL)."
        ),
        SqlRule(
            id = "SQL-EXEC-DYNAMIC",
            title = "Exécution de chaîne SQL dynamique (`EXEC(@sql)` / `EXECUTE IMMEDIATE`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(exec(ute)?\\s*\\(\\s*@|execute\\s+immediate|sp_executesql\\s+@)", RegexOption.IGNORE_CASE),
            remediation = "Évitez le SQL dynamique ou passez strictement les valeurs en paramètres typés avec liste blanche des identifiants."
        ),
        SqlRule(
            id = "SQL-GRANT-ALL",
            title = "Octroi de privilèges excessifs (`GRANT ALL` / `WITH GRANT OPTION`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(grant\\s+all(\\s+privileges)?|with\\s+grant\\s+option)\\b", RegexOption.IGNORE_CASE),
            remediation = "Appliquez le principe du moindre privilège : n'accordez que `SELECT`/`INSERT`/`UPDATE`/`DELETE` sur les tables nécessaires."
        ),
        SqlRule(
            id = "SQL-GRANT-PUBLIC",
            title = "Permissions accordées au rôle global `PUBLIC` ou hôte `%`",
            severity = FindingSeverity.HIGH,
            regex = Regex("(\\bgrant\\b.*\\bto\\s+public\\b|@['\"]%['\"])", RegexOption.IGNORE_CASE),
            remediation = "Ciblez des rôles applicatifs dédiés et restreignez l'hôte d'origine aux adresses IP internes connues."
        ),
        SqlRule(
            id = "SQL-XP-CMDSHELL",
            title = "Activation de `xp_cmdshell` ou `sp_configure` à risque",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\b(xp_cmdshell|openrowset|opendatasource)\\b", RegexOption.IGNORE_CASE),
            remediation = "Désactivez `xp_cmdshell` et les accès ad-hoc distribués (`Ad Hoc Distributed Queries = 0`)."
        ),
        SqlRule(
            id = "SQL-HARDCODED-PWD",
            title = "Mot de passe écrit en dur dans un script SQL (`IDENTIFIED BY`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\bidentified\\s+by\\s+['\"][^'\"]+['\"]", RegexOption.IGNORE_CASE),
            remediation = "Injectez les secrets au déploiement depuis un coffre-fort (Vault / Secrets Manager) et changez ce mot de passe.",
            redactEvidence = true
        ),
        SqlRule(
            id = "SQL-DESTRUCTIVE-NO-WHERE",
            title = "Instruction `DELETE FROM` ou `UPDATE` potentiellement sans clause `WHERE`",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("^\\s*(delete\\s+from\\s+\\w+\\s*;|update\\s+\\w+\\s+set\\s+[^;]+;)\\s*$", RegexOption.IGNORE_CASE),
            remediation = "Vérifiez la présence d'une clause `WHERE` précise et testez toujours en transaction avant validation."
        ),
        SqlRule(
            id = "SQL-SECURE-FILE-PRIV",
            title = "`secure_file_priv` vide ou lecture/écriture fichier SQL (`INTO OUTFILE`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(secure_file_priv\\s*=\\s*['\"]{2}|into\\s+outfile|load_file\\s*\\()", RegexOption.IGNORE_CASE),
            remediation = "Fixez `secure_file_priv` à un répertoire dédié ou `NULL` pour empêcher les lectures/écritures arbitraires."
        ),
        SqlRule(
            id = "SQL-SUPERUSER-APP",
            title = "Référence à un compte super-administrateur BDD (`root` / `sa` / `postgres`) dans du code applicatif",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("(user(name)?|uid)\\s*[:=]\\s*['\"]?(root|sa|postgres)['\"]?\\b", RegexOption.IGNORE_CASE),
            remediation = "Créez un compte applicatif dédié sans privilèges administrateur ni création de schéma."
        )
    )

    fun analyzeSnippet(rawCode: String): SqlPolicyAuditReport {
        val activeLines = rawCode.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("--") && !it.startsWith("//") && !it.startsWith("#") }
        val findings = mutableListOf<SqlPolicyFinding>()
        val seenIds = mutableSetOf<String>()

        activeLines.forEachIndexed { idx, line ->
            RULES.forEach { rule ->
                if (rule.id !in seenIds && rule.regex.containsMatchIn(line)) {
                    seenIds += rule.id
                    val evidence = if (rule.redactEvidence) {
                        "L${idx + 1}: [mot de passe masqué]"
                    } else {
                        "L${idx + 1}: ${line.take(110)}"
                    }
                    findings += SqlPolicyFinding(
                        ruleId = rule.id,
                        title = rule.title,
                        severity = rule.severity,
                        evidence = evidence,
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
        return SqlPolicyAuditReport(
            linesScanned = activeLines.size,
            findings = findings,
            score = score.coerceIn(0, 100)
        )
    }
}
