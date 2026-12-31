package com.aesoltec.afrowebserv.data.security.assessment

data class SecretLeakFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val lineNumber: Int,
    val maskedPreview: String,
    val remediation: String
)

data class SecretLeakAuditReport(
    val linesScanned: Int,
    val findings: List<SecretLeakFinding>,
    val score: Int
)

/**
 * Détecteur hors-ligne de fuites de secrets dans fichiers `.env`, configs, YAML/JSON & logs (`DEF-20`).
 * 100 % local : les valeurs sensibles détectées sont SYSTÉMATIQUEMENT masquées avant affichage.
 */
object SecretLeakAndEnvAuditor {

    private data class PatternRule(
        val id: String,
        val title: String,
        val severity: FindingSeverity,
        val regex: Regex,
        val remediation: String
    )

    private val TOKEN_RULES = listOf(
        PatternRule(
            id = "SEC-PRIVATE-KEY",
            title = "Clé privée cryptographique exposée",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("-----BEGIN\\s+(?:RSA |EC |DSA |OPENSSH |ENCRYPTED )?PRIVATE KEY-----"),
            remediation = "Révoquez immédiatement la clé, purgez l'historique Git et stockez la nouvelle clé dans un coffre sécurisé."
        ),
        PatternRule(
            id = "SEC-AWS-KEY",
            title = "Identifiant AWS Access Key détecté (`AKIA...`)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\bAKIA[0-9A-Z]{16}\\b"),
            remediation = "Désactivez/révoquez la clé dans IAM et utilisez des rôles temporaires (STS/OIDC)."
        ),
        PatternRule(
            id = "SEC-GITHUB-PAT",
            title = "Jeton personnel GitHub détecté (`ghp_` / `github_pat_`)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\b(ghp_[0-9A-Za-z]{20,}|github_pat_[0-9A-Za-z_]{20,})\\b"),
            remediation = "Révoquez ce jeton dans GitHub Settings et passez par des secrets CI/CD à durée limitée."
        ),
        PatternRule(
            id = "SEC-GOOGLE-KEY",
            title = "Clé API Google détectée (`AIza...`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\bAIza[0-9A-Za-z\\-_]{35}\\b"),
            remediation = "Restreignez ou renouvelez la clé dans la console Cloud (restrictions domaine/API/SHA-1)."
        ),
        PatternRule(
            id = "SEC-STRIPE-LIVE",
            title = "Clé secrète Stripe LIVE exposée (`sk_live_...`)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\bsk_live_[0-9A-Za-z]{12,}\\b"),
            remediation = "Faites pivoter immédiatement la clé dans le tableau de bord Stripe."
        ),
        PatternRule(
            id = "SEC-SLACK-TOKEN",
            title = "Jeton Slack détecté (`xox...`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\bxox[baprs]-[0-9A-Za-z\\-]{10,}\\b"),
            remediation = "Révoquez le jeton Slack et remplacez-le par une variable d'environnement sécurisée."
        )
    )

    private val GENERIC_SECRET_KV_REGEX = Regex(
        "^\\s*(?:export\\s+)?([A-Za-z0-9_.-]*(?:SECRET|PASSWORD|PASSWD|API_KEY|APIKEY|PRIVATE_TOKEN|ACCESS_TOKEN|JWT_SECRET|DB_PASS)[A-Za-z0-9_.-]*)\\s*[:=]\\s*['\"]?([^'\"\\s#;]{4,})['\"]?",
        RegexOption.IGNORE_CASE
    )
    private val PLACEHOLDER_VALUES = setOf(
        "changeme", "your_key_here", "your_secret", "example", "placeholder", "todo", "xxx", "****", "none", "null"
    )

    fun scanText(rawText: String): SecretLeakAuditReport {
        val lines = rawText.lines()
        val findings = mutableListOf<SecretLeakFinding>()
        var scanned = 0

        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty()) return@forEachIndexed
            scanned++

            var matchedToken = false
            TOKEN_RULES.forEach { rule ->
                rule.regex.find(trimmed)?.let { m ->
                    matchedToken = true
                    findings += SecretLeakFinding(
                        ruleId = rule.id,
                        title = rule.title,
                        severity = rule.severity,
                        lineNumber = idx + 1,
                        maskedPreview = maskValue(m.value),
                        remediation = rule.remediation
                    )
                }
            }

            if (!matchedToken && !trimmed.startsWith("#") && !trimmed.startsWith("//")) {
                GENERIC_SECRET_KV_REGEX.find(trimmed)?.let { m ->
                    val key = m.groupValues[1]
                    val value = m.groupValues[2]
                    val isPlaceholder = value.lowercase() in PLACEHOLDER_VALUES ||
                        value.startsWith("\${") || value.startsWith("ENV[") || value.contains("<")
                    if (!isPlaceholder) {
                        val weakJwt = key.contains("jwt", ignoreCase = true) && value.length < 24
                        findings += SecretLeakFinding(
                            ruleId = if (weakJwt) "SEC-WEAK-JWT-SECRET" else "SEC-HARDCODED-ENV",
                            title = if (weakJwt) "Secret JWT potentiellement trop court ($key)" else "Secret potentiellement codé en dur ($key)",
                            severity = if (weakJwt) FindingSeverity.HIGH else FindingSeverity.MEDIUM,
                            lineNumber = idx + 1,
                            maskedPreview = "$key=${maskValue(value)}",
                            remediation = "Sortez `$key` du dépôt/fichier et utilisez un gestionnaire de secrets (aléa >= 32 octets pour JWT)."
                        )
                    }
                }
            }
        }

        var score = 100
        findings.forEach { f ->
            score -= when (f.severity) {
                FindingSeverity.CRITICAL -> 28
                FindingSeverity.HIGH -> 18
                FindingSeverity.MEDIUM -> 10
                FindingSeverity.LOW -> 5
                FindingSeverity.INFO -> 0
            }
        }

        return SecretLeakAuditReport(
            linesScanned = scanned,
            findings = findings.sortedByDescending { it.severity.weight },
            score = score.coerceIn(0, 100)
        )
    }

    internal fun maskValue(raw: String): String {
        if (raw.contains("BEGIN ")) return "-----BEGIN [CLÉ PRIVÉE MASQUÉE]-----"
        return when {
            raw.length <= 6 -> "****"
            raw.length <= 12 -> "${raw.take(2)}****${raw.takeLast(2)}"
            else -> "${raw.take(4)}****${raw.takeLast(4)}"
        }
    }
}
