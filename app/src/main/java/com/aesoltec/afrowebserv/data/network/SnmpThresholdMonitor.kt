package com.aesoltec.afrowebserv.data.network

import java.util.Locale

enum class SnmpAlertSeverity(val label: String) {
    WARNING("Alerte"),
    CRITICAL("Critique")
}

enum class SnmpAlertMetric(val label: String) {
    OFFLINE("Hors ligne"),
    CPU("CPU"),
    MEMORY("Mémoire RAM"),
    LINK_UTILIZATION("Saturation lien"),
    ERROR_RATE("Erreurs / CRC"),
    DISCARD_RATE("Paquets rejetés"),
    RADIO_SIGNAL("Signal radio")
}

data class SnmpThresholdConfig(
    val cpuWarnPct: Int = 80,
    val cpuCritPct: Int = 90,
    val memWarnPct: Int = 85,
    val memCritPct: Int = 94,
    val utilizationWarnPct: Double = 85.0,
    val utilizationCritPct: Double = 95.0,
    val errorRateWarnPerSec: Double = 1.0,
    val discardRateWarnPerSec: Double = 2.0,
    val rssiWarnDbm: Int = -78,
    val consecutiveCyclesRequired: Int = 2
)

data class SnmpThresholdAlert(
    val id: String,
    val host: String,
    val deviceLabel: String,
    val metric: SnmpAlertMetric,
    val severity: SnmpAlertSeverity,
    val interfaceName: String? = null,
    val valueText: String,
    val message: String,
    val consecutiveCycles: Int,
    val timestampMs: Long = System.currentTimeMillis()
)

data class SnmpThresholdEvaluation(
    val activeAlerts: List<SnmpThresholdAlert>,
    val newlyTriggeredAlerts: List<SnmpThresholdAlert>,
    val updatedStreaks: Map<String, Int>
)

/**
 * Évaluateur universel de seuils SNMP avec hystérésis (`INNOV-17`).
 * Ne déclenche une alerte (et son écriture Room) qu'après [SnmpThresholdConfig.consecutiveCyclesRequired]
 * cycles consécutifs hors seuil (2 par défaut) afin d'éliminer les faux positifs ponctuels.
 */
object SnmpThresholdMonitor {

    private data class CandidateBreach(
        val key: String,
        val metric: SnmpAlertMetric,
        val severity: SnmpAlertSeverity,
        val interfaceName: String? = null,
        val valueText: String,
        val message: String
    )

    fun evaluate(
        host: String,
        deviceLabel: String,
        snapshot: SnmpSnapshot,
        previousStreaks: Map<String, Int>,
        config: SnmpThresholdConfig = SnmpThresholdConfig()
    ): SnmpThresholdEvaluation {
        val label = deviceLabel.ifBlank { snapshot.sysName.ifBlank { host } }
        val hostPrefix = "$host|"
        val candidates = mutableListOf<CandidateBreach>()

        if (!snapshot.reachable) {
            candidates += CandidateBreach(
                key = "${host}|OFFLINE|",
                metric = SnmpAlertMetric.OFFLINE,
                severity = SnmpAlertSeverity.CRITICAL,
                valueText = "Injoignable",
                message = "$label ($host) ne répond plus en SNMP."
            )
        } else {
            // CPU
            if (snapshot.cpuLoadAvg >= config.cpuCritPct) {
                candidates += CandidateBreach(
                    key = "${host}|CPU|",
                    metric = SnmpAlertMetric.CPU,
                    severity = SnmpAlertSeverity.CRITICAL,
                    valueText = "${snapshot.cpuLoadAvg}%",
                    message = "CPU critique sur $label : ${snapshot.cpuLoadAvg}% (seuil ${config.cpuCritPct}%)."
                )
            } else if (snapshot.cpuLoadAvg >= config.cpuWarnPct) {
                candidates += CandidateBreach(
                    key = "${host}|CPU|",
                    metric = SnmpAlertMetric.CPU,
                    severity = SnmpAlertSeverity.WARNING,
                    valueText = "${snapshot.cpuLoadAvg}%",
                    message = "Charge CPU élevée sur $label : ${snapshot.cpuLoadAvg}%."
                )
            }

            // RAM
            if (snapshot.memTotalBytes > 0L) {
                if (snapshot.memUsedPct >= config.memCritPct) {
                    candidates += CandidateBreach(
                        key = "${host}|MEM|",
                        metric = SnmpAlertMetric.MEMORY,
                        severity = SnmpAlertSeverity.CRITICAL,
                        valueText = "${snapshot.memUsedPct}%",
                        message = "Mémoire RAM critique sur $label : ${snapshot.memUsedPct}%."
                    )
                } else if (snapshot.memUsedPct >= config.memWarnPct) {
                    candidates += CandidateBreach(
                        key = "${host}|MEM|",
                        metric = SnmpAlertMetric.MEMORY,
                        severity = SnmpAlertSeverity.WARNING,
                        valueText = "${snapshot.memUsedPct}%",
                        message = "Mémoire RAM élevée sur $label : ${snapshot.memUsedPct}%."
                    )
                }
            }

            // Interfaces: saturation, CRC/errors/s, discards/s
            snapshot.interfaces.filter { it.operUp }.forEach { iface ->
                if (iface.utilizationPct >= config.utilizationWarnPct) {
                    val isCrit = iface.utilizationPct >= config.utilizationCritPct
                    val pctTxt = String.format(Locale.ROOT, "%.1f%%", iface.utilizationPct)
                    candidates += CandidateBreach(
                        key = "${host}|UTIL|${iface.name}",
                        metric = SnmpAlertMetric.LINK_UTILIZATION,
                        severity = if (isCrit) SnmpAlertSeverity.CRITICAL else SnmpAlertSeverity.WARNING,
                        interfaceName = iface.name,
                        valueText = pctTxt,
                        message = "Saturation ${iface.name} sur $label : $pctTxt (↓${SnmpClient.formatBps(iface.rxBps)} / ↑${SnmpClient.formatBps(iface.txBps)})."
                    )
                }
                if (iface.errorRatePerSec >= config.errorRateWarnPerSec) {
                    val errTxt = String.format(Locale.ROOT, "%.1f err/s", iface.errorRatePerSec)
                    candidates += CandidateBreach(
                        key = "${host}|ERR|${iface.name}",
                        metric = SnmpAlertMetric.ERROR_RATE,
                        severity = if (iface.errorRatePerSec >= 10.0) SnmpAlertSeverity.CRITICAL else SnmpAlertSeverity.WARNING,
                        interfaceName = iface.name,
                        valueText = errTxt,
                        message = "Erreurs/CRC sur ${iface.name} ($label) : $errTxt."
                    )
                }
                if (iface.discardRatePerSec >= config.discardRateWarnPerSec) {
                    val discTxt = String.format(Locale.ROOT, "%.1f drop/s", iface.discardRatePerSec)
                    candidates += CandidateBreach(
                        key = "${host}|DISC|${iface.name}",
                        metric = SnmpAlertMetric.DISCARD_RATE,
                        severity = SnmpAlertSeverity.WARNING,
                        interfaceName = iface.name,
                        valueText = discTxt,
                        message = "Paquets rejetés (discards) sur ${iface.name} ($label) : $discTxt."
                    )
                }
            }

            // Optional multi-vendor radio RSSI alert
            snapshot.radioTelemetry?.rssiDbm?.let { rssi ->
                if (rssi <= config.rssiWarnDbm) {
                    candidates += CandidateBreach(
                        key = "${host}|RSSI|",
                        metric = SnmpAlertMetric.RADIO_SIGNAL,
                        severity = if (rssi <= -84) SnmpAlertSeverity.CRITICAL else SnmpAlertSeverity.WARNING,
                        valueText = "$rssi dBm",
                        message = "Signal radio faible sur $label (${snapshot.radioTelemetry.vendor.label}) : $rssi dBm."
                    )
                }
            }
        }

        // Rebuild streak map keeping other hosts intact and resetting recovered keys on this host
        val newStreaks = previousStreaks.filterKeys { !it.startsWith(hostPrefix) }.toMutableMap()
        val active = mutableListOf<SnmpThresholdAlert>()
        val newlyTriggered = mutableListOf<SnmpThresholdAlert>()
        val reqCycles = config.consecutiveCyclesRequired.coerceAtLeast(1)

        candidates.forEach { c ->
            val prevCount = previousStreaks[c.key] ?: 0
            val nextCount = prevCount + 1
            newStreaks[c.key] = nextCount
            if (nextCount >= reqCycles) {
                val alert = SnmpThresholdAlert(
                    id = c.key,
                    host = host,
                    deviceLabel = label,
                    metric = c.metric,
                    severity = c.severity,
                    interfaceName = c.interfaceName,
                    valueText = c.valueText,
                    message = c.message,
                    consecutiveCycles = nextCount,
                    timestampMs = snapshot.timestampMs
                )
                active += alert
                if (prevCount < reqCycles) {
                    newlyTriggered += alert
                }
            }
        }

        return SnmpThresholdEvaluation(
            activeAlerts = active.sortedByDescending { it.severity == SnmpAlertSeverity.CRITICAL },
            newlyTriggeredAlerts = newlyTriggered,
            updatedStreaks = newStreaks
        )
    }
}
