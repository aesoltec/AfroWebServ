package com.aesoltec.afrowebserv.data.network

import com.aesoltec.afrowebserv.data.storage.IpScanSessionWithHosts
import java.util.Locale

data class MacChangeAlert(
    val ip: String,
    val previousMac: String,
    val currentMac: String,
    val hostName: String
)

data class DhcpSiteDiffReport(
    val baselineSessionId: Long,
    val baselineTimestampMs: Long,
    val newHosts: List<String>,
    val missingHosts: List<String>,
    val newRogueDhcpIps: List<String>,
    val resolvedRogueDhcpIps: List<String>,
    val macChanges: List<MacChangeAlert>
) {
    val hasChanges: Boolean
        get() = newHosts.isNotEmpty() ||
            missingHosts.isNotEmpty() ||
            newRogueDhcpIps.isNotEmpty() ||
            resolvedRogueDhcpIps.isNotEmpty() ||
            macChanges.isNotEmpty()

    val summaryLine: String
        get() {
            if (!hasChanges) return "Aucun changement majeur par rapport à la session de référence."
            return buildList {
                if (newHosts.isNotEmpty()) add("+${newHosts.size} nouveau(x)")
                if (missingHosts.isNotEmpty()) add("-${missingHosts.size} disparu(s)")
                if (newRogueDhcpIps.isNotEmpty()) add("+${newRogueDhcpIps.size} Rogue DHCP")
                if (resolvedRogueDhcpIps.isNotEmpty()) add("${resolvedRogueDhcpIps.size} Rogue résolu(s)")
                if (macChanges.isNotEmpty()) add("${macChanges.size} changement(s) MAC")
            }.joinToString(" · ")
        }
}

/**
 * Comparateur universel Avant / Après entre deux scans réseau IP (`INNOV-15`).
 * Fonctionne sur tout LAN / Wi-Fi sans dépendance constructeur : détecte apparitions/disparitions,
 * nouveaux serveurs Rogue DHCP, résolutions et changements d'adresse MAC sur une même IP.
 */
object DhcpSiteDiffEngine {

    fun computeDiff(
        baseline: IpScanSessionWithHosts,
        currentHosts: List<ScannedHost>
    ): DhcpSiteDiffReport {
        val baseByIp = baseline.hosts.associateBy { it.ipAddress.trim() }
        val currByIp = currentHosts.associateBy { it.ip.trim() }

        val newHosts = currByIp.keys.filter { it.isNotBlank() && it !in baseByIp }.sorted()
        val missingHosts = baseByIp.keys.filter { it.isNotBlank() && it !in currByIp }.sorted()

        val baseRogues = baseline.hosts
            .filter { it.dhcpStatus == DhcpStatus.ROGUE_UNAUTHORIZED.name }
            .map { it.ipAddress.trim() }
            .toSet()
        val currRogues = currentHosts
            .filter { it.dhcpStatus == DhcpStatus.ROGUE_UNAUTHORIZED }
            .map { it.ip.trim() }
            .toSet()

        val newRogues = (currRogues - baseRogues).sorted()
        val resolvedRogues = (baseRogues - currRogues).sorted()

        val macChanges = mutableListOf<MacChangeAlert>()
        currByIp.forEach { (ip, curr) ->
            val prev = baseByIp[ip] ?: return@forEach
            val prevMac = prev.macAddress.trim().uppercase(Locale.ROOT)
            val currMac = curr.mac.trim().uppercase(Locale.ROOT)
            if (prevMac.length >= 11 && currMac.length >= 11 && prevMac != currMac) {
                macChanges += MacChangeAlert(
                    ip = ip,
                    previousMac = prevMac,
                    currentMac = currMac,
                    hostName = curr.name.ifBlank { prev.hostName.ifBlank { ip } }
                )
            }
        }

        return DhcpSiteDiffReport(
            baselineSessionId = baseline.session.id,
            baselineTimestampMs = baseline.session.scannedAtMs,
            newHosts = newHosts,
            missingHosts = missingHosts,
            newRogueDhcpIps = newRogues,
            resolvedRogueDhcpIps = resolvedRogues,
            macChanges = macChanges.sortedBy { it.ip }
        )
    }
}
