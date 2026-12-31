package com.aesoltec.afrowebserv.data.security.assessment

data class PostureDomainScore(
    val domain: String,
    val score: Int?, // null = non évalué
    val weight: Int,
    val detail: String
)

data class AfroWebServSecurityScore(
    val overallScore: Int,
    val confidencePercent: Int,
    val evaluatedDomainsCount: Int,
    val totalDomainsCount: Int,
    val domains: List<PostureDomainScore>,
    val missingControls: List<String>,
    val methodologyNote: String
)

/**
 * Calculateur transparent et explicable de l'AfroWebServ Security Score (Section 6.1).
 * Affiche explicitement la méthode, les contrôles manquants, le niveau de confiance
 * et ne présente jamais un score comme une preuve d'absence totale de vulnérabilité.
 */
object SecurityPostureScorer {

    fun compute(
        exposureScore: Int?,
        guardianScore: Int?,
        infraTlsScore: Int?,
        httpScore: Int?,
        checklistScore: Int?,
        openCriticalHighCount: Int = 0
    ): AfroWebServSecurityScore {
        val rawDomains = listOf(
            PostureDomainScore("Exposition réseau & ports", exposureScore, 22, "Surface TCP et services en clair"),
            PostureDomainScore("MikroTik Security Guardian", guardianScore, 22, "Durcissement RouterOS / pare-feu"),
            PostureDomainScore("Infrastructure (DNS/SNMP/TLS)", infraTlsScore, 18, "Récursion DNS, SNMPv3, protocoles TLS"),
            PostureDomainScore("Sécurité Web & En-têtes HTTP", httpScore, 14, "HSTS, CSP, XFO, CORS, TLS web"),
            PostureDomainScore("Conformité & Segmentation LAN", checklistScore, 24, "Checklist terrain (VLAN, Wi-Fi, backups)")
        )

        val evaluated = rawDomains.filter { it.score != null }
        val totalPossibleWeight = rawDomains.sumOf { it.weight }
        val evaluatedWeight = evaluated.sumOf { it.weight }

        val baseScore = if (evaluatedWeight == 0) 0 else {
            (evaluated.sumOf { (it.score ?: 0) * it.weight }.toDouble() / evaluatedWeight.toDouble()).toInt()
        }
        val findingsPenalty = (openCriticalHighCount * 4).coerceAtMost(25)
        val overall = if (evaluated.isEmpty()) 0 else (baseScore - findingsPenalty).coerceIn(0, 100)
        val confidence = ((evaluatedWeight * 100.0) / totalPossibleWeight).toInt().coerceIn(0, 100)
        val missing = rawDomains.filter { it.score == null }.map { "Contrôle non encore exécuté : ${it.domain}" }

        return AfroWebServSecurityScore(
            overallScore = overall,
            confidencePercent = confidence,
            evaluatedDomainsCount = evaluated.size,
            totalDomainsCount = rawDomains.size,
            domains = rawDomains,
            missingControls = missing,
            methodologyNote = "Score pondéré sur ${evaluated.size}/${rawDomains.size} domaines évalués " +
                "(confiance $confidence%, pénalité constats critiques/hauts ouverts : -$findingsPenalty pts). " +
                "Ce score reflète uniquement les contrôles exécutés et ne prouve pas l'absence de vulnérabilité."
        )
    }

    data class SnapshotDiffSummary(
        val scoreDelta: Int,
        val findingsDelta: Int,
        val newlyOpenedPorts: List<String>,
        val closedPorts: List<String>
    )

    fun computeSnapshotDiff(
        previousScore: Int,
        previousFindingsCount: Int,
        previousPortsCsv: String,
        currentScore: Int,
        currentFindingsCount: Int,
        currentPortsCsv: String
    ): SnapshotDiffSummary {
        fun parseSet(csv: String): Set<String> = csv
            .split(',', ';', '\n')
            .map { it.trim() }
            .filter { it.isNotBlank() }
            .toSet()

        val prevSet = parseSet(previousPortsCsv)
        val currSet = parseSet(currentPortsCsv)
        return SnapshotDiffSummary(
            scoreDelta = currentScore - previousScore,
            findingsDelta = currentFindingsCount - previousFindingsCount,
            newlyOpenedPorts = (currSet - prevSet).sorted(),
            closedPorts = (prevSet - currSet).sorted()
        )
    }
}
