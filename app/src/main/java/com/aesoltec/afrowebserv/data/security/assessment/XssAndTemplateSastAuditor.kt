package com.aesoltec.afrowebserv.data.security.assessment

data class XssSastFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String,
    val owaspRef: String
)

data class XssSastReport(
    val linesScanned: Int,
    val findings: List<XssSastFinding>,
    val score: Int
)

/**
 * Analyseur statique SAST hors-ligne d'encodage de sortie, DOM XSS & templates (`DEF-35`).
 * Repère les puits HTML non échappés (`innerHTML`, `dangerouslySetInnerHTML`, `echo $_GET`,
 * `|safe`, `{!! !!}`, `eval`, `render_template_string`) pour appliquer l'encodage contextuel.
 * 100 % hors-ligne : zéro payload, zéro requête.
 */
object XssAndTemplateSastAuditor {

    private data class XssRule(
        val id: String,
        val title: String,
        val severity: FindingSeverity,
        val regex: Regex,
        val remediation: String,
        val owaspRef: String
    )

    private val RULES = listOf(
        XssRule(
            id = "SAST-DOM-INNERHTML",
            title = "Affectation directe au DOM HTML (`innerHTML` / `outerHTML` / `document.write`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("(\\.innerHTML\\s*=|\\.outerHTML\\s*=|document\\.write(ln)?\\s*\\(|insertAdjacentHTML\\s*\\()", RegexOption.IGNORE_CASE),
            remediation = "Utilisez `textContent` / `innerText` pour le texte brut ou assainissez strictement via DOMPurify avant insertion HTML.",
            owaspRef = "OWASP A03:2021 (DOM XSS)"
        ),
        XssRule(
            id = "SAST-FRAMEWORK-RAW-HTML",
            title = "Rendu HTML brut contournant l'échappement du framework (`dangerouslySetInnerHTML` / `v-html` / `{!! !!}` / `|safe`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("(dangerouslySetInnerHTML|v-html\\s*=|\\[innerHTML\\]\\s*=|\\{!!.*!!\\}|\\|\\s*(safe|raw)\\b|<%-)", RegexOption.IGNORE_CASE),
            remediation = "Conservez l'échappement automatique du moteur de templates ; si du HTML riche est requis, passez-le par un sanitizer strict côté serveur et client.",
            owaspRef = "OWASP A03:2021"
        ),
        XssRule(
            id = "SAST-PHP-UNESCAPED-ECHO",
            title = "Sortie PHP directe d'une variable superglobale (`\$_GET`/`\$_POST`/`\$_REQUEST`)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\b(echo|print)\\b[^;\\n]*\\\$_(GET|POST|REQUEST|COOKIE)\\b", RegexOption.IGNORE_CASE),
            remediation = "Échappez systématiquement avec `htmlspecialchars(\$val, ENT_QUOTES | ENT_SUBSTITUTE, 'UTF-8')`.",
            owaspRef = "OWASP A03:2021"
        ),
        XssRule(
            id = "SAST-SSTI-DYNAMIC-TEMPLATE",
            title = "Rendu dynamique de chaîne comme template (`render_template_string` / `Template(...)`)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\b(render_template_string|jinja2\\.Template|Twig\\\\Loader\\\\ArrayLoader|Handlebars\\.compile)\\s*\\(", RegexOption.IGNORE_CASE),
            remediation = "Chargez uniquement des fichiers de templates statiques pré-compilés et passez les données en variables de contexte.",
            owaspRef = "OWASP A03:2021 (SSTI)"
        ),
        XssRule(
            id = "SAST-JS-EVAL",
            title = "Évaluation dynamique de code JavaScript (`eval` / `new Function` / `setTimeout(string)`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("(\\beval\\s*\\(|\\bnew\\s+Function\\s*\\(|set(Timeout|Interval)\\s*\\(\\s*['\"])", RegexOption.IGNORE_CASE),
            remediation = "Supprimez `eval()` et `new Function()`, utilisez `JSON.parse()` pour les données et activez une CSP sans `'unsafe-eval'`.",
            owaspRef = "OWASP A03:2021"
        )
    )

    fun analyzeCode(rawCode: String): XssSastReport {
        val activeLines = rawCode.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("//") && !it.startsWith("#") }
        val findings = mutableListOf<XssSastFinding>()
        val seen = mutableSetOf<String>()

        activeLines.forEachIndexed { idx, line ->
            val ev = "L${idx + 1}: ${line.take(110)}"
            RULES.forEach { rule ->
                if (rule.id !in seen && rule.regex.containsMatchIn(line)) {
                    seen += rule.id
                    findings += XssSastFinding(
                        ruleId = rule.id,
                        title = rule.title,
                        severity = rule.severity,
                        evidence = ev,
                        remediation = rule.remediation,
                        owaspRef = rule.owaspRef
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
        return XssSastReport(
            linesScanned = activeLines.size,
            findings = findings,
            score = score.coerceIn(0, 100)
        )
    }
}
