package com.aesoltec.afrowebserv.data.security.assessment

import com.aesoltec.afrowebserv.data.storage.IpScanHostEntity

enum class CorrelationStepStatus(val label: String) {
    PENDING("En attente"),
    RUNNING("En cours"),
    DONE("Terminé"),
    SKIPPED("Ignoré"),
    FAILED("Erreur")
}

data class CorrelationStepItem(
    val id: String,
    val label: String,
    val status: CorrelationStepStatus = CorrelationStepStatus.PENDING,
    val detail: String = ""
)

data class UniversalCorrelationRunState(
    val isRunning: Boolean = false,
    val targetLabel: String = "",
    val steps: List<CorrelationStepItem> = UniversalPostureCorrelationEngine.defaultSteps(),
    val progressFraction: Float = 0f,
    val completedAtMs: Long? = null,
    val consolidatedSummary: String = ""
)

/**
 * Orchestrateur universel de corrélation multi-contrôles (`DEF-09`).
 * Totalement agnostique (Linux, Windows, BSD, Cisco, Ubiquiti, pfSense, OpenWrt, MikroTik, serveurs Web/API) :
 * Inventaire LAN -> Exposition TCP -> Infrastructure TLS/DNS/SNMP -> En-têtes HTTP -> Snapshot Room & PDF A4.
 */
object UniversalPostureCorrelationEngine {

    const val STEP_LAN = "lan"
    const val STEP_PORTS = "ports"
    const val STEP_INFRA = "infra"
    const val STEP_HTTP = "http"
    const val STEP_SNAPSHOT = "snapshot"

    fun defaultSteps(): List<CorrelationStepItem> = listOf(
        CorrelationStepItem(STEP_LAN, "1. Inventaire LAN universel (Room / Snapshot)"),
        CorrelationStepItem(STEP_PORTS, "2. Exposition TCP & Bannières (Multi-OS)"),
        CorrelationStepItem(STEP_INFRA, "3. Infrastructure TLS / DNS / SNMP MIB-II"),
        CorrelationStepItem(STEP_HTTP, "4. Sécurité Web & En-têtes HTTP/HTTPS"),
        CorrelationStepItem(STEP_SNAPSHOT, "5. Score Unifié, Snapshot Room & PDF A4")
    )

    fun resolveTargetHost(
        explicitHost: String,
        latestScanHosts: List<IpScanHostEntity>,
        fallbackHost: String = ""
    ): String {
        val cleanExplicit = explicitHost.trim()
        if (cleanExplicit.isNotBlank()) return cleanExplicit
        val gw = latestScanHosts.firstOrNull { it.isGateway }?.ipAddress?.trim().orEmpty()
        if (gw.isNotBlank()) return gw
        val firstScanned = latestScanHosts.firstOrNull()?.ipAddress?.trim().orEmpty()
        if (firstScanned.isNotBlank()) return firstScanned
        return fallbackHost.trim()
    }

    fun computeProgressFraction(steps: List<CorrelationStepItem>): Float {
        if (steps.isEmpty()) return 0f
        val finished = steps.count {
            it.status == CorrelationStepStatus.DONE ||
                it.status == CorrelationStepStatus.SKIPPED ||
                it.status == CorrelationStepStatus.FAILED
        }
        return (finished.toFloat() / steps.size.toFloat()).coerceIn(0f, 1f)
    }

    fun buildConsolidatedSummary(
        target: String,
        score: AfroWebServSecurityScore,
        steps: List<CorrelationStepItem>,
        openFindingsCount: Int
    ): String {
        val doneCount = steps.count { it.status == CorrelationStepStatus.DONE }
        val failedCount = steps.count { it.status == CorrelationStepStatus.FAILED }
        return buildString {
            append("Audit universel « ")
            append(target.ifBlank { "Hôte LAN" })
            append(" » : Score ")
            append(score.overallScore)
            append("/100 (confiance ")
            append(score.confidencePercent)
            append("%) · ")
            append(doneCount)
            append("/")
            append(steps.size)
            append(" étapes validées")
            if (failedCount > 0) {
                append(", ")
                append(failedCount)
                append(" en alerte")
            }
            append(" · ")
            append(openFindingsCount)
            append(" constat(s) ouvert(s). Prêt pour export PDF A4.")
        }
    }
}
