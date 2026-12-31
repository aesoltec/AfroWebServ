package com.aesoltec.afrowebserv.data.security.assessment

data class WifiLanFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String
)

data class WifiLanPolicyReport(
    val entriesEvaluated: Int,
    val findings: List<WifiLanFinding>,
    val score: Int
)

/**
 * Auditeur défensif hors-ligne des politiques de chiffrement Wi-Fi & hygiène LAN (`DEF-16`).
 * Équivalent défensif remplaçant l'approche offensive Aircrack-ng / Wifite2 / Responder :
 * vérifie WPA3/WPA2-AES vs WEP/TKIP/Open/WPS et la protection contre LLMNR/NBT-NS/WPAD/DAI/DHCP Snooping.
 * Zéro injection de paquets, zéro capture de handshake, zéro cassage, zéro empoisonnement.
 */
object WifiSecurityPolicyAuditor {

    private data class PolicyRule(
        val id: String,
        val title: String,
        val severity: FindingSeverity,
        val regex: Regex,
        val remediation: String
    )

    private val RULES = listOf(
        PolicyRule(
            id = "WIFI-WEP",
            title = "Chiffrement Wi-Fi WEP obsolète détecté",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\bWEP\\b", RegexOption.IGNORE_CASE),
            remediation = "Désactivez WEP immédiatement et migrez vers WPA3-SAE ou WPA2-AES (CCMP)."
        ),
        PolicyRule(
            id = "WIFI-OPEN",
            title = "Réseau Wi-Fi ouvert sans chiffrement (sauf portail isolé)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(OPEN|NONE|UNENCRYPTED|SANS\\s+CHIFFREMENT)\\b", RegexOption.IGNORE_CASE),
            remediation = "Activez OWE (Enhanced Open) ou WPA2/WPA3, et isolez impérativement le VLAN invité."
        ),
        PolicyRule(
            id = "WIFI-TKIP",
            title = "Protocole WPA1 / TKIP vulnérable actif",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(TKIP|WPA1|WPA-PSK\\b(?!.*AES|.*CCMP))\\b", RegexOption.IGNORE_CASE),
            remediation = "Désactivez TKIP et imposez AES/CCMP (WPA2 minimum, idéalement WPA3-SAE)."
        ),
        PolicyRule(
            id = "WIFI-WPS-ON",
            title = "WPS (Wi-Fi Protected Setup) activé",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\bWPS\\s*[:=]?\\s*(on|enabled|active|yes|1|true)\\b", RegexOption.IGNORE_CASE),
            remediation = "Désactivez définitivement WPS sur tous les points d'accès et routeurs."
        ),
        PolicyRule(
            id = "WIFI-PMF-OFF",
            title = "Protection des trames de gestion (PMF / 802.11w) désactivée",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("\\b(PMF|802\\.11w|IEEE80211W)\\s*[:=]?\\s*(off|disabled|no|0|false)\\b", RegexOption.IGNORE_CASE),
            remediation = "Activez PMF (optional sur parc mixte, required sur WPA3) pour protéger contre les déconnexions forgées."
        ),
        PolicyRule(
            id = "LAN-LLMNR-ON",
            title = "Résolution multicast LLMNR active (risque d'usurpation LAN)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(LLMNR\\s*[:=]?\\s*(enabled|on|yes|1|true)|EnableMulticast\\s*[:=]\\s*1)\\b", RegexOption.IGNORE_CASE),
            remediation = "Désactivez LLMNR via GPO (`Turn off multicast name resolution = Enabled`) ou `systemd-resolved` (`LLMNR=no`)."
        ),
        PolicyRule(
            id = "LAN-NBTNS-ON",
            title = "NetBIOS over TCP/IP (NBT-NS) actif",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(NBT-?NS|NetBIOS)\\s*[:=]?\\s*(enabled|on|yes|1|true)\\b", RegexOption.IGNORE_CASE),
            remediation = "Désactivez NetBIOS sur TCP/IP sur les postes Windows/AD (option DHCP ou GPO) et appuyez-vous sur DNS."
        ),
        PolicyRule(
            id = "LAN-WPAD-ON",
            title = "Auto-découverte proxy WPAD activée",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("\\bWPAD\\s*[:=]?\\s*(enabled|on|yes|1|true)\\b", RegexOption.IGNORE_CASE),
            remediation = "Désactivez WPAD si inutile ou verrouillez la résolution DNS interne contre l'enregistrement `wpad`."
        ),
        PolicyRule(
            id = "LAN-DAI-SNOOP-OFF",
            title = "DHCP Snooping ou Dynamic ARP Inspection (DAI) désactivé",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("\\b(dhcp\\s+snooping|arp\\s+inspection|dai)\\s*[:=]?\\s*(off|disabled|no|0|false)\\b", RegexOption.IGNORE_CASE),
            remediation = "Activez DHCP Snooping + DAI sur les switches d'accès pour bloquer Rogue DHCP et ARP spoofing."
        ),
        PolicyRule(
            id = "LAN-8021X-OFF",
            title = "Contrôle d'accès port 802.1X / RADIUS désactivé",
            severity = FindingSeverity.LOW,
            regex = Regex("\\b(802\\.1x|dot1x)\\s*[:=]?\\s*(off|disabled|no|0|false)\\b", RegexOption.IGNORE_CASE),
            remediation = "Envisagez 802.1X (WPA2/WPA3-Enterprise ou filaire) pour authentifier chaque poste/utilisateur."
        )
    )

    fun auditPolicyText(rawText: String): WifiLanPolicyReport {
        val lines = rawText.lines()
        val findings = mutableListOf<WifiLanFinding>()
        val seenIds = mutableSetOf<String>()
        var evaluated = 0

        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) return@forEachIndexed
            evaluated++
            RULES.forEach { rule ->
                if (rule.id !in seenIds && rule.regex.containsMatchIn(trimmed)) {
                    seenIds += rule.id
                    findings += WifiLanFinding(
                        ruleId = rule.id,
                        title = rule.title,
                        severity = rule.severity,
                        evidence = "L${idx + 1}: ${trimmed.take(110)}",
                        remediation = rule.remediation
                    )
                }
            }
        }

        var score = 100
        findings.forEach { f ->
            score -= when (f.severity) {
                FindingSeverity.CRITICAL -> 28
                FindingSeverity.HIGH -> 16
                FindingSeverity.MEDIUM -> 10
                FindingSeverity.LOW -> 5
                FindingSeverity.INFO -> 0
            }
        }

        return WifiLanPolicyReport(
            entriesEvaluated = evaluated,
            findings = findings.sortedByDescending { it.severity.weight },
            score = score.coerceIn(0, 100)
        )
    }
}
