package com.aesoltec.afrowebserv.data.security.assessment

data class CmdDeserSastFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String,
    val owaspRef: String
)

data class CmdDeserSastReport(
    val linesScanned: Int,
    val findings: List<CmdDeserSastFinding>,
    val score: Int
)

/**
 * Analyseur statique SAST hors-ligne d'exécution système, désérialisation & aléa (`DEF-37`).
 * Détecte `shell_exec`, `subprocess(..., shell=True)`, `Runtime.exec`, `unserialize`,
 * `pickle.loads`, `yaml.load` sans `SafeLoader`, et générateurs non cryptographiques.
 * 100 % hors-ligne : zéro exécution, zéro payload.
 */
object CommandAndDeserSastAuditor {

    private val SHELL_EXEC_CALL = Regex(
        "\\b(shell_exec|passthru|proc_open|popen|os\\.system|child_process\\.exec(Sync)?|Runtime\\.getRuntime\\(\\)\\.exec)\\s*\\(",
        RegexOption.IGNORE_CASE
    )
    private val SUBPROCESS_SHELL_TRUE = Regex("subprocess\\.(run|Popen|call|check_output)\\([^\\n]*shell\\s*=\\s*True", RegexOption.IGNORE_CASE)
    private val PHP_EXEC_DYNAMIC = Regex("\\b(exec|system)\\s*\\([^\\n]*(\\\$|\\.|\\+)", RegexOption.IGNORE_CASE)
    private val UNSAFE_DESER = Regex(
        "(\\bunserialize\\s*\\(|\\bpickle\\.loads?\\s*\\(|\\bMarshal\\.load\\s*\\(|\\bObjectInputStream\\s*\\(|\\byaml\\.load\\s*\\((?!.*SafeLoader))",
        RegexOption.IGNORE_CASE
    )
    private val WEAK_PRNG_SECURITY = Regex(
        "(token|secret|otp|session|csrf|password|nonce).*\\b(Math\\.random|random\\.random|random\\.randint|mt_rand|rand)\\s*\\(",
        RegexOption.IGNORE_CASE
    )

    fun analyzeCode(rawCode: String): CmdDeserSastReport {
        val activeLines = rawCode.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("//") && !it.startsWith("#") }
        val findings = mutableListOf<CmdDeserSastFinding>()
        val seen = mutableSetOf<String>()

        activeLines.forEachIndexed { idx, line ->
            val ev = "L${idx + 1}: ${line.take(110)}"

            if ("SAST-CMD-SHELL" !in seen &&
                (SHELL_EXEC_CALL.containsMatchIn(line) || SUBPROCESS_SHELL_TRUE.containsMatchIn(line) || PHP_EXEC_DYNAMIC.containsMatchIn(line))
            ) {
                seen += "SAST-CMD-SHELL"
                findings += CmdDeserSastFinding(
                    ruleId = "SAST-CMD-SHELL",
                    title = "Exécution de commande système via shell ou chaîne concaténée",
                    severity = FindingSeverity.CRITICAL,
                    evidence = ev,
                    remediation = "Remplacez par des API natives du langage ; si un binaire est indispensable, passez les arguments sous forme de tableau (`shell = false` / `ProcessBuilder`) avec validation stricte.",
                    owaspRef = "OWASP A03:2021 (Command Injection)"
                )
            }

            if ("SAST-UNSAFE-DESER" !in seen && UNSAFE_DESER.containsMatchIn(line)) {
                seen += "SAST-UNSAFE-DESER"
                findings += CmdDeserSastFinding(
                    ruleId = "SAST-UNSAFE-DESER",
                    title = "Désérialisation non sûre (`unserialize` / `pickle` / `yaml.load` / `ObjectInputStream`)",
                    severity = FindingSeverity.CRITICAL,
                    evidence = ev,
                    remediation = "Utilisez des formats de données purs sans exécution d'objets (JSON, `yaml.safe_load`, `json_decode`) ou un filtre strict de classes autorisées.",
                    owaspRef = "OWASP A08:2021"
                )
            }

            if ("SAST-WEAK-PRNG" !in seen && WEAK_PRNG_SECURITY.containsMatchIn(line)) {
                seen += "SAST-WEAK-PRNG"
                findings += CmdDeserSastFinding(
                    ruleId = "SAST-WEAK-PRNG",
                    title = "Générateur aléatoire non cryptographique utilisé pour un jeton / secret",
                    severity = FindingSeverity.HIGH,
                    evidence = ev,
                    remediation = "Remplacez par un CSPRNG : `crypto.randomBytes()`, `secrets.token_urlsafe()`, `random_bytes()` ou `java.security.SecureRandom`.",
                    owaspRef = "OWASP A02:2021"
                )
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
        return CmdDeserSastReport(
            linesScanned = activeLines.size,
            findings = findings,
            score = score.coerceIn(0, 100)
        )
    }
}
