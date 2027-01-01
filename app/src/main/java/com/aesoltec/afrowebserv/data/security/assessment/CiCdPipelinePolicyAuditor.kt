package com.aesoltec.afrowebserv.data.security.assessment

data class CiCdFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String
)

data class CiCdAuditReport(
    val detectedPlatform: String,
    val linesScanned: Int,
    val findings: List<CiCdFinding>,
    val score: Int
)

/**
 * Auditeur statique hors-ligne de pipelines CI/CD (GitHub Actions, GitLab CI, Jenkinsfile) (`DEF-29`).
 * Détecte les actions non épinglées par SHA, permissions excessives, injections de scripts via
 * expressions d'événements non fiables, exécutions `curl | sh` et fuite de secrets en logs.
 * 100 % hors-ligne : zéro requête réseau.
 */
object CiCdPipelinePolicyAuditor {

    private val GHA_MARKER = Regex("\\b(uses:|runs-on:|on:\\s*(push|pull_request|pull_request_target)|\\$\\{\\{\\s*github\\.)", RegexOption.IGNORE_CASE)
    private val GITLAB_MARKER = Regex("^\\s*(stages:|before_script:|only:|artifacts:|allow_failure:)", RegexOption.IGNORE_CASE)
    private val JENKINS_MARKER = Regex("\\b(pipeline\\s*\\{|agent\\s+any|stages\\s*\\{)", RegexOption.IGNORE_CASE)

    private val UNPINNED_ACTION = Regex("uses:\\s*([A-Za-z0-9_.-]+/[A-Za-z0-9_.-]+(?:/[A-Za-z0-9_.-]+)?)@(?!([0-9a-fA-F]{40})\\b)([^\\s#]+)")
    private val WRITE_ALL_PERM = Regex("permissions:\\s*write-all\\b", RegexOption.IGNORE_CASE)
    private val PR_TARGET = Regex("pull_request_target\\b", RegexOption.IGNORE_CASE)
    private val PR_HEAD_CHECKOUT = Regex("ref:\\s*\\$\\{\\{\\s*github\\.event\\.pull_request\\.head\\.(sha|ref)", RegexOption.IGNORE_CASE)
    private val UNTRUSTED_EXPR = Regex("\\$\\{\\{\\s*github\\.event\\.(issue\\.title|issue\\.body|pull_request\\.title|pull_request\\.body|comment\\.body|head_commit\\.message)", RegexOption.IGNORE_CASE)
    private val CURL_PIPE_SH = Regex("(curl|wget)\\s+[^|\\n]+\\|\\s*(sudo\\s+)?(ba)?sh\\b", RegexOption.IGNORE_CASE)
    private val ECHO_SECRET = Regex("\\b(echo|printf|print)\\b.*secrets\\.", RegexOption.IGNORE_CASE)
    private val SSH_STRICT_NO = Regex("StrictHostKeyChecking\\s*=\\s*no", RegexOption.IGNORE_CASE)
    private val SECURITY_JOB_ALLOW_FAIL = Regex("allow_failure:\\s*true", RegexOption.IGNORE_CASE)

    fun analyzePipeline(rawYaml: String): CiCdAuditReport {
        val activeLines = rawYaml.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
        val joined = activeLines.joinToString("\n")

        val platform = when {
            GHA_MARKER.containsMatchIn(joined) -> "GitHub Actions"
            activeLines.any { GITLAB_MARKER.containsMatchIn(it) } -> "GitLab CI"
            JENKINS_MARKER.containsMatchIn(joined) -> "Jenkinsfile"
            else -> "Pipeline CI/CD générique"
        }

        val findings = mutableListOf<CiCdFinding>()

        if (WRITE_ALL_PERM.containsMatchIn(joined)) {
            findings += CiCdFinding(
                ruleId = "CICD-WRITE-ALL",
                title = "Permission globale `permissions: write-all` détectée",
                severity = FindingSeverity.HIGH,
                evidence = activeLines.firstOrNull { WRITE_ALL_PERM.containsMatchIn(it) }?.take(120) ?: "write-all",
                remediation = "Appliquez le principe du moindre privilège (`permissions: { contents: read }`)."
            )
        } else if (platform == "GitHub Actions" && !Regex("^\\s*permissions:", RegexOption.MULTILINE).containsMatchIn(joined)) {
            findings += CiCdFinding(
                ruleId = "CICD-NO-PERMISSIONS",
                title = "Bloc `permissions:` explicite absent du workflow GitHub Actions",
                severity = FindingSeverity.LOW,
                evidence = "Aucune déclaration `permissions:` trouvée",
                remediation = "Déclarez explicitement `permissions: contents: read` au sommet du workflow."
            )
        }

        if (PR_TARGET.containsMatchIn(joined) && PR_HEAD_CHECKOUT.containsMatchIn(joined)) {
            findings += CiCdFinding(
                ruleId = "CICD-PR-TARGET-CHECKOUT",
                title = "Combinaison dangereuse `pull_request_target` + checkout du fork PR",
                severity = FindingSeverity.CRITICAL,
                evidence = activeLines.firstOrNull { PR_HEAD_CHECKOUT.containsMatchIn(it) }?.take(120) ?: "pull_request_target",
                remediation = "Évitez d'exécuter du code issu d'un fork dans un contexte privilégié `pull_request_target`."
            )
        }

        activeLines.firstOrNull { UNTRUSTED_EXPR.containsMatchIn(it) }?.let { line ->
            findings += CiCdFinding(
                ruleId = "CICD-SCRIPT-INJECTION",
                title = "Expression événementielle non fiable interpolée dans une commande",
                severity = FindingSeverity.HIGH,
                evidence = line.take(120),
                remediation = "Passez la valeur via une variable d'environnement `env:` plutôt que `\${{ github.event.* }}` directement dans `run:`."
            )
        }

        activeLines.firstOrNull { UNPINNED_ACTION.containsMatchIn(it) }?.let { line ->
            val count = activeLines.count { UNPINNED_ACTION.containsMatchIn(it) }
            findings += CiCdFinding(
                ruleId = "CICD-UNPINNED-ACTION",
                title = "$count action(s) tierce(s) non épinglée(s) par SHA de commit complet",
                severity = FindingSeverity.MEDIUM,
                evidence = line.take(120),
                remediation = "Épinglez chaque action `uses: owner/repo@<commit-sha-40>` pour prévenir les compromissions supply-chain."
            )
        }

        activeLines.firstOrNull { CURL_PIPE_SH.containsMatchIn(it) }?.let { line ->
            findings += CiCdFinding(
                ruleId = "CICD-CURL-PIPE-SH",
                title = "Téléchargement et exécution directe (`curl/wget | sh`)",
                severity = FindingSeverity.HIGH,
                evidence = line.take(120),
                remediation = "Téléchargez l'artefact, vérifiez son empreinte SHA-256 ou sa signature avant exécution."
            )
        }

        activeLines.firstOrNull { ECHO_SECRET.containsMatchIn(it) }?.let { line ->
            findings += CiCdFinding(
                ruleId = "CICD-SECRET-ECHO",
                title = "Affichage potentiel d'un secret CI/CD dans la sortie",
                severity = FindingSeverity.HIGH,
                evidence = line.take(120),
                remediation = "N'affichez jamais de `\${{ secrets.* }}` avec `echo`/`printf` ; utilisez les masques et variables `env:`."
            )
        }

        activeLines.firstOrNull { SSH_STRICT_NO.containsMatchIn(it) }?.let { line ->
            findings += CiCdFinding(
                ruleId = "CICD-SSH-STRICT-NO",
                title = "Vérification de clé d'hôte SSH désactivée (`StrictHostKeyChecking=no`)",
                severity = FindingSeverity.MEDIUM,
                evidence = line.take(120),
                remediation = "Chargez l'empreinte serveur via `known_hosts` épinglé dans les secrets CI."
            )
        }

        if (platform == "GitLab CI" && SECURITY_JOB_ALLOW_FAIL.containsMatchIn(joined)) {
            findings += CiCdFinding(
                ruleId = "CICD-ALLOW-FAILURE",
                title = "Directive `allow_failure: true` détectée (vérifiez qu'elle ne neutralise pas les contrôles sécurité)",
                severity = FindingSeverity.LOW,
                evidence = "allow_failure: true",
                remediation = "Rendez bloquants les jobs de sécurité (SAST, audit de dépendances, tests)."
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
        return CiCdAuditReport(
            detectedPlatform = platform,
            linesScanned = activeLines.size,
            findings = findings,
            score = score.coerceIn(0, 100)
        )
    }
}
