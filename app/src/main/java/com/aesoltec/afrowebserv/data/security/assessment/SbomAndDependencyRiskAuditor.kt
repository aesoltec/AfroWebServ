package com.aesoltec.afrowebserv.data.security.assessment

data class DependencyRiskFinding(
    val packageName: String,
    val version: String,
    val severity: FindingSeverity,
    val issue: String,
    val remediation: String
)

data class SbomRiskAuditReport(
    val dependenciesCount: Int,
    val findings: List<DependencyRiskFinding>,
    val score: Int
)

/**
 * Auditeur hors-ligne de dépendances / SBOM & hygiène supply-chain (`DEF-24`).
 * Analyse `requirements.txt`, `package.json`, `composer.json`, `build.gradle.kts` ou listes texte.
 * Détecte versions flottantes/non épinglées, dépôts `http://` et branches legacy/EOL connues.
 * 100 % local : zéro requête réseau, zéro exploitation.
 */
object SbomAndDependencyRiskAuditor {

    private val PACKAGE_JSON_DEP_REGEX = Regex("^\\s*\"([@a-zA-Z0-9._/-]+)\"\\s*:\\s*\"([^\"]+)\"")
    private val REQ_TXT_REGEX = Regex("^\\s*([a-zA-Z0-9._-]+)\\s*(==|>=|<=|~=|!=|>|<)?\\s*([0-9a-zA-Z.*+-]*)")
    private val INSECURE_REPO_REGEX = Regex("http://(?!localhost|127\\.0\\.0\\.1)[^\\s'\"]+", RegexOption.IGNORE_CASE)

    private data class EolRule(
        val pkgMatch: String,
        val badVersionRegex: Regex,
        val severity: FindingSeverity,
        val note: String
    )

    private val EOL_RULES = listOf(
        EolRule("log4j", Regex("^2\\.(0|1|2|3|4|5|6|7|8|9|10|11|12|13|14)(\\.|$)"), FindingSeverity.CRITICAL, "Branche Log4j2 obsolète (expositions critiques connues <= 2.14)."),
        EolRule("openssl", Regex("^(0\\.|1\\.0\\.|1\\.1\\.0)"), FindingSeverity.CRITICAL, "Branche OpenSSL en fin de vie (EOL)."),
        EolRule("php", Regex("^(5\\.|7\\.[0-3])"), FindingSeverity.HIGH, "Version PHP en fin de vie sans correctifs de sécurité."),
        EolRule("python", Regex("^2\\."), FindingSeverity.HIGH, "Python 2 est obsolète (EOL depuis 2020)."),
        EolRule("jquery", Regex("^(1\\.|2\\.)"), FindingSeverity.MEDIUM, "jQuery 1.x / 2.x obsolète (privilégier 3.7+ ou JS natif)."),
        EolRule("struts", Regex("^2\\.[0-3]\\."), FindingSeverity.CRITICAL, "Branche Apache Struts 2 legacy à risque élevé."),
        EolRule("spring-core", Regex("^(4\\.|5\\.[0-2]\\.)"), FindingSeverity.HIGH, "Branche Spring legacy sans support actif."),
        EolRule("apache", Regex("^2\\.2\\."), FindingSeverity.HIGH, "Apache HTTPD 2.2 est en fin de vie."),
        EolRule("nginx", Regex("^1\\.(1[0-4]|[0-9])\\."), FindingSeverity.MEDIUM, "Branche Nginx ancienne — vérifiez les correctifs LTS.")
    )

    fun analyzeDependencies(rawText: String): SbomRiskAuditReport {
        val lines = rawText.lines()
        val findings = mutableListOf<DependencyRiskFinding>()
        var depsCount = 0

        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith("//")) return@forEachIndexed

            if (INSECURE_REPO_REGEX.containsMatchIn(trimmed)) {
                findings += DependencyRiskFinding(
                    packageName = "Dépôt / URL",
                    version = "L${idx + 1}",
                    severity = FindingSeverity.HIGH,
                    issue = "Source de téléchargement en HTTP non chiffré",
                    remediation = "Migrez vers HTTPS avec vérification de signature/checksum."
                )
            }

            // Try JSON key-value ("pkg": "ver")
            PACKAGE_JSON_DEP_REGEX.find(trimmed)?.let { m ->
                val pkg = m.groupValues[1]
                val ver = m.groupValues[2]
                if (pkg.lowercase() in setOf("name", "version", "description", "main", "license", "author", "type")) return@forEachIndexed
                depsCount++
                evaluatePackage(pkg, ver, findings)
                return@forEachIndexed
            }

            // Try requirements.txt style (ignore obvious JSON braces/prose)
            if (!trimmed.startsWith("{") && !trimmed.startsWith("}") && !trimmed.startsWith("[") && !trimmed.contains(": ")) {
                REQ_TXT_REGEX.find(trimmed)?.let { m ->
                    val pkg = m.groupValues[1]
                    val op = m.groupValues[2]
                    val ver = m.groupValues[3]
                    if (pkg.contains(".") || pkg.contains("-")) {
                        // ok
                    } else if (op.isEmpty() && ver.isEmpty()) {
                        return@forEachIndexed
                    }
                    depsCount++
                    val effectiveVer = if (op == "==") ver else "$op$ver"
                    evaluatePackage(pkg, effectiveVer, findings)
                }
            }
        }

        var score = 100
        findings.forEach { f ->
            score -= when (f.severity) {
                FindingSeverity.CRITICAL -> 26
                FindingSeverity.HIGH -> 16
                FindingSeverity.MEDIUM -> 8
                FindingSeverity.LOW -> 4
                FindingSeverity.INFO -> 0
            }
        }

        return SbomRiskAuditReport(
            dependenciesCount = depsCount,
            findings = findings.sortedByDescending { it.severity.weight },
            score = score.coerceIn(0, 100)
        )
    }

    private fun evaluatePackage(pkg: String, rawVersion: String, out: MutableList<DependencyRiskFinding>) {
        val cleanVer = rawVersion.trim()
        val normPkg = pkg.lowercase()
        val normalizedNum = cleanVer.removePrefix("^").removePrefix("~").removePrefix(">=").removePrefix("<=")
            .removePrefix("==").removePrefix("=").removePrefix("v").trim()

        if (cleanVer.isEmpty() || cleanVer == "*" || cleanVer.equals("latest", ignoreCase = true) ||
            cleanVer.startsWith(">=") || cleanVer == "x"
        ) {
            out += DependencyRiskFinding(
                packageName = pkg,
                version = cleanVer.ifEmpty { "(non épinglée)" },
                severity = FindingSeverity.MEDIUM,
                issue = "Version flottante ou non épinglée",
                remediation = "Épinglez une version exacte et maintenez un fichier lock (`package-lock.json`, `composer.lock`, hashes pip)."
            )
        }

        EOL_RULES.forEach { rule ->
            if (normPkg.contains(rule.pkgMatch) && rule.badVersionRegex.containsMatchIn(normalizedNum)) {
                out += DependencyRiskFinding(
                    packageName = pkg,
                    version = cleanVer,
                    severity = rule.severity,
                    issue = rule.note,
                    remediation = "Planifiez la mise à niveau vers une branche officiellement supportée et vérifiez les avis CVE."
                )
            }
        }
    }
}
