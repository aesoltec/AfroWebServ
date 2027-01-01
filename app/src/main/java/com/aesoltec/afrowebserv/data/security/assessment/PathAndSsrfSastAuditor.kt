package com.aesoltec.afrowebserv.data.security.assessment

data class PathSsrfSastFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String,
    val owaspRef: String
)

data class PathSsrfSastReport(
    val linesScanned: Int,
    val findings: List<PathSsrfSastFinding>,
    val score: Int
)

/**
 * Analyseur statique SAST hors-ligne des accès fichiers, redirections, XML & appels HTTP sortants (`DEF-36`).
 * Détecte les risques de Path Traversal, Open Redirect, SSRF et XXE dans le code source.
 * 100 % hors-ligne : zéro requête réseau, zéro payload d'attaque.
 */
object PathAndSsrfSastAuditor {

    private val FILE_SINK_WITH_INPUT = Regex(
        "\\b(readFile(Sync)?|createReadStream|fopen|file_get_contents|send_file|sendFile|new\\s+File)\\s*\\([^\\n]*(req\\.|request\\.|\\\$_(GET|POST|REQUEST))",
        RegexOption.IGNORE_CASE
    )
    private val PATH_GUARD = Regex("\\b(realpath|canonicalPath|normalize|startsWith|basename|secure_filename)\\b", RegexOption.IGNORE_CASE)

    private val REDIRECT_WITH_INPUT = Regex(
        "(res\\.redirect\\([^\\n]*req\\.|header\\s*\\(\\s*['\"]Location:\\s*['\"]\\s*\\.\\s*\\\$_(GET|POST|REQUEST)|\\bredirect\\s*\\([^\\n]*request\\.)",
        RegexOption.IGNORE_CASE
    )

    private val OUTBOUND_FETCH_INPUT = Regex(
        "\\b(fetch|axios\\.(get|post|request)|requests\\.(get|post)|http\\.Get|curl_setopt[^\\n]*CURLOPT_URL)\\s*\\(?[^\\n]*(req\\.|request\\.|\\\$_(GET|POST|REQUEST))",
        RegexOption.IGNORE_CASE
    )

    private val XXE_UNSAFE = Regex(
        "(LIBXML_NOENT|resolve_entities\\s*=\\s*True|disallow-doctype-decl[\"']?\\s*,\\s*false|XMLInputFactory\\.IS_SUPPORTING_EXTERNAL_ENTITIES[\"']?\\s*,\\s*true)",
        RegexOption.IGNORE_CASE
    )

    fun analyzeCode(rawCode: String): PathSsrfSastReport {
        val activeLines = rawCode.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("//") && !it.startsWith("#") }
        val joined = activeLines.joinToString("\n")
        val hasPathGuard = PATH_GUARD.containsMatchIn(joined)

        val findings = mutableListOf<PathSsrfSastFinding>()
        val seen = mutableSetOf<String>()

        activeLines.forEachIndexed { idx, line ->
            val ev = "L${idx + 1}: ${line.take(110)}"

            if ("SAST-PATH-TRAVERSAL" !in seen && FILE_SINK_WITH_INPUT.containsMatchIn(line) && !hasPathGuard) {
                seen += "SAST-PATH-TRAVERSAL"
                findings += PathSsrfSastFinding(
                    ruleId = "SAST-PATH-TRAVERSAL",
                    title = "Accès fichier utilisant directement une entrée utilisateur sans canonisation",
                    severity = FindingSeverity.CRITICAL,
                    evidence = ev,
                    remediation = "Résolvez le chemin canonique (`realpath`/`canonicalPath`) et vérifiez qu'il commence strictement par le répertoire racine autorisé (ou mappez par ID).",
                    owaspRef = "OWASP A01:2021 (Path Traversal)"
                )
            }

            if ("SAST-OPEN-REDIRECT" !in seen && REDIRECT_WITH_INPUT.containsMatchIn(line)) {
                seen += "SAST-OPEN-REDIRECT"
                findings += PathSsrfSastFinding(
                    ruleId = "SAST-OPEN-REDIRECT",
                    title = "Redirection HTTP utilisant une URL ou un paramètre de requête non validé",
                    severity = FindingSeverity.MEDIUM,
                    evidence = ev,
                    remediation = "N'acceptez que des chemins relatifs internes commençant par `/` (sans `//`) ou une liste blanche stricte de domaines autorisés.",
                    owaspRef = "OWASP A01:2021 (Open Redirect)"
                )
            }

            if ("SAST-SSRF-RAW-URL" !in seen && OUTBOUND_FETCH_INPUT.containsMatchIn(line)) {
                seen += "SAST-SSRF-RAW-URL"
                findings += PathSsrfSastFinding(
                    ruleId = "SAST-SSRF-RAW-URL",
                    title = "Requête HTTP sortante côté serveur construite depuis une entrée utilisateur (risque SSRF)",
                    severity = FindingSeverity.HIGH,
                    evidence = ev,
                    remediation = "Validez le schéma (`https` uniquement), imposez une liste blanche de domaines, bloquez les IP privées/loopback/link-local (`169.254.169.254`) après résolution DNS et désactivez les redirections automatiques.",
                    owaspRef = "OWASP A10:2021 (SSRF)"
                )
            }

            if ("SAST-XXE-UNSAFE" !in seen && XXE_UNSAFE.containsMatchIn(line)) {
                seen += "SAST-XXE-UNSAFE"
                findings += PathSsrfSastFinding(
                    ruleId = "SAST-XXE-UNSAFE",
                    title = "Parseur XML autorisant les entités externes / DTD (risque XXE)",
                    severity = FindingSeverity.HIGH,
                    evidence = ev,
                    remediation = "Désactivez complètement DOCTYPE et la résolution d'entités externes dans votre parseur XML (ou privilégiez JSON).",
                    owaspRef = "OWASP A05:2021 (XXE)"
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
        return PathSsrfSastReport(
            linesScanned = activeLines.size,
            findings = findings,
            score = score.coerceIn(0, 100)
        )
    }
}
