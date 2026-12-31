package com.aesoltec.afrowebserv.data.security.assessment

data class ContainerFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String
)

data class ContainerPolicyAuditReport(
    val linesAnalyzed: Int,
    val formatDetected: String,
    val findings: List<ContainerFinding>,
    val score: Int
)

/**
 * Auditeur hors-ligne de durcissement Conteneurs & Kubernetes (`DEF-22`).
 * Couvre `Dockerfile`, `docker-compose.yml` et manifestes Kubernetes YAML.
 * 100 % local : zéro connexion démon Docker ni cluster API.
 */
object ContainerAndK8sPolicyAuditor {

    private data class Rule(
        val id: String,
        val title: String,
        val severity: FindingSeverity,
        val regex: Regex,
        val remediation: String
    )

    private val RULES = listOf(
        Rule(
            id = "CTR-PRIVILEGED",
            title = "Conteneur exécuté en mode `privileged: true`",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\bprivileged\\s*:\\s*true\\b", RegexOption.IGNORE_CASE),
            remediation = "Passez `privileged: false` et accordez uniquement les capacités Linux strictement nécessaires."
        ),
        Rule(
            id = "CTR-DOCKER-SOCK",
            title = "Montage du socket Docker hôte (`/var/run/docker.sock`)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("/var/run/docker\\.sock", RegexOption.IGNORE_CASE),
            remediation = "Évitez de monter le socket Docker (équivaut à un accès root hôte) ; utilisez un proxy API restreint."
        ),
        Rule(
            id = "CTR-HOST-NS",
            title = "Partage d'espace de noms hôte (`hostNetwork` / `hostPID` / `hostIPC`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(hostNetwork|hostPID|hostIPC)\\s*:\\s*true\\b|\\bnetwork_mode\\s*:\\s*['\"]?host['\"]?", RegexOption.IGNORE_CASE),
            remediation = "Désactivez le partage de namespaces hôte et isolez les conteneurs sur un réseau dédié."
        ),
        Rule(
            id = "CTR-RUN-AS-ROOT",
            title = "Exécution explicite en utilisateur `root` (UID 0)",
            severity = FindingSeverity.HIGH,
            regex = Regex("(^\\s*USER\\s+(root|0)\\s*$|\\brunAsUser\\s*:\\s*0\\b|\\brunAsNonRoot\\s*:\\s*false\\b)", RegexOption.IGNORE_CASE),
            remediation = "Créez et utilisez un utilisateur non privilégié (`USER appuser`, `runAsNonRoot: true`, `runAsUser: 10001`)."
        ),
        Rule(
            id = "CTR-PRIV-ESC",
            title = "Escalade de privilèges autorisée (`allowPrivilegeEscalation: true`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\ballowPrivilegeEscalation\\s*:\\s*true\\b", RegexOption.IGNORE_CASE),
            remediation = "Définissez `allowPrivilegeEscalation: false` dans `securityContext`."
        ),
        Rule(
            id = "CTR-DANGEROUS-CAPS",
            title = "Capacité Linux dangereuse ajoutée (`SYS_ADMIN` / `NET_ADMIN` / `ALL`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(SYS_ADMIN|NET_ADMIN|SYS_PTRACE|DAC_OVERRIDE)\\b|-\\s*['\"]?ALL['\"]?\\s*$", RegexOption.IGNORE_CASE),
            remediation = "Faites `drop: [ALL]` et n'ajoutez que des capacités minimales justifiées."
        ),
        Rule(
            id = "CTR-RO-FS-OFF",
            title = "Système de fichiers racine non verrouillé en lecture seule",
            severity = FindingSeverity.LOW,
            regex = Regex("\\b(readOnlyRootFilesystem|read_only)\\s*:\\s*false\\b", RegexOption.IGNORE_CASE),
            remediation = "Activez `readOnlyRootFilesystem: true` / `read_only: true` et montez un volume temporaire pour `/tmp`."
        ),
        Rule(
            id = "CTR-LATEST-TAG",
            title = "Image non épinglée (tag `:latest` ou absence de digest)",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("(^\\s*FROM\\s+[^\\s]+:latest\\b|\\bimage\\s*:\\s*['\"]?[^\\s'\"]+:latest['\"]?)", RegexOption.IGNORE_CASE),
            remediation = "Épinglez une version exacte ou un digest SHA-256 pour des déploiements reproductibles et auditables."
        ),
        Rule(
            id = "CTR-ADD-REMOTE",
            title = "Instruction Dockerfile `ADD` avec URL distante (préférer `COPY` + vérif checksum)",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("^\\s*ADD\\s+https?://", RegexOption.IGNORE_CASE),
            remediation = "Téléchargez avec `curl`/`wget` + vérification SHA-256 puis utilisez `COPY` pour les fichiers locaux."
        )
    )

    fun analyzeManifest(rawText: String): ContainerPolicyAuditReport {
        val lines = rawText.lines()
        val findings = mutableListOf<ContainerFinding>()
        val seenIds = mutableSetOf<String>()
        var analyzed = 0
        var hasFrom = false
        var hasNonRootUser = false

        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#")) return@forEachIndexed
            analyzed++
            if (trimmed.startsWith("FROM ", ignoreCase = true)) hasFrom = true
            if (Regex("^USER\\s+(?!root\\b|0\\b)\\S+", RegexOption.IGNORE_CASE).matches(trimmed)) {
                hasNonRootUser = true
            }

            RULES.forEach { rule ->
                if (rule.id !in seenIds && rule.regex.containsMatchIn(trimmed)) {
                    seenIds += rule.id
                    findings += ContainerFinding(
                        ruleId = rule.id,
                        title = rule.title,
                        severity = rule.severity,
                        evidence = "L${idx + 1}: ${trimmed.take(110)}",
                        remediation = rule.remediation
                    )
                }
            }
        }

        if (hasFrom && !hasNonRootUser && "CTR-RUN-AS-ROOT" !in seenIds) {
            findings += ContainerFinding(
                ruleId = "CTR-NO-USER-DIRECTIVE",
                title = "Aucune directive `USER` non-root détectée dans le Dockerfile",
                severity = FindingSeverity.MEDIUM,
                evidence = "Exécution par défaut en root si l'image de base ne définit pas USER",
                remediation = "Ajoutez un utilisateur dédié et terminez par `USER appuser`."
            )
        }

        val format = when {
            hasFrom -> "Dockerfile"
            rawText.contains("apiVersion:", ignoreCase = true) && rawText.contains("kind:", ignoreCase = true) -> "Kubernetes YAML"
            rawText.contains("services:", ignoreCase = true) -> "Docker Compose"
            else -> "Manifeste Conteneur"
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

        return ContainerPolicyAuditReport(
            linesAnalyzed = analyzed,
            formatDetected = format,
            findings = findings.sortedByDescending { it.severity.weight },
            score = score.coerceIn(0, 100)
        )
    }
}
