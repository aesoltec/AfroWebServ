package com.aesoltec.afrowebserv.data.routeros

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

enum class WifiDualBandMode(val label: String, val description: String) {
    UNIFIED("SSID unifié (Roaming)", "Même nom réseau sur 2.4 GHz et 5 GHz"),
    SEPARATE("SSID séparés (-2.4G / -5G)", "Deux noms distincts pour choisir la bande"),
    STAFF_GUEST("Staff 5G sécurisé + Hotspot 2.4G", "2.4 GHz public Hotspot, 5 GHz privé WPA2")
}

enum class L2tpMode(val label: String) {
    CLIENT("Client L2TP/IPsec (distant)"),
    SERVER("Serveur L2TP/IPsec (local)")
}

enum class MultiWanMode(val label: String, val description: String) {
    DISABLED("Désactivé (WAN unique)", "Une seule sortie Internet active"),
    FAILOVER("Failover (Secours automatique)", "Bascule auto WAN1 → WAN2 (ex: Starlink + 4G/Fibre)"),
    PCC_BALANCING("Load Balancing PCC + Failover", "Cumul et répartition de charge sur WAN1 et WAN2")
}

enum class QosMode(val label: String) {
    NONE("Désactivée"),
    CAKE("CAKE (ROS v7 Anti-lag)"),
    FQ_CODEL("FQ-Codel (Fair Queue)"),
    PCQ("PCQ (Partage équitable v6/v7)")
}

data class WizardConfig(
    // Connexion & Routeur cible (adresse libre et dynamique)
    val ip: String = "",
    val apiPort: Int = 8728,
    val user: String = "admin",
    val pass: String = "",
    val mac: String = "",
    val macPort: String = "ether2",
    val macIp: String = "",
    val routerName: String = "AFRO-ZONE",
    val isRosV7: Boolean = true,

    // Interfaces & Bridge
    val wanPort: String = "ether1",
    val lanPorts: List<String> = listOf("ether2", "ether3", "ether4", "ether5"),
    val bridgeName: String = "bridge1",
    val routerIpWithMask: String = "10.10.10.1/24",
    val newAdminPass: String = "",

    // Horloge & NTP (v6 & v7)
    val gmtOffset: String = "+00:00",
    val timeZoneName: String = "Africa/Abidjan",
    val autoTimezone: Boolean = false,
    val enableNtpClient: Boolean = true,
    val ntpServers: String = "pool.ntp.org,time.google.com,time.cloudflare.com",
    val enableNtpServer: Boolean = false,

    // Serveur DHCP
    val dhcpPoolStart: String = "10.10.10.10",
    val dhcpPoolEnd: String = "10.10.10.250",
    val dhcpLeaseTime: String = "1h",
    val dhcpDnsServers: String = "10.10.10.1,8.8.8.8,1.1.1.1",
    val dhcpDomain: String = "wifi.zone",
    val dhcpAuthoritative: Boolean = true,

    // Wi-Fi Double Bande (2.4 GHz & 5 GHz)
    val enableWifi: Boolean = true,
    val enableDualBand: Boolean = false,
    val wifiMode: WifiDualBandMode = WifiDualBandMode.UNIFIED,
    val wifiDriver: String = "auto", // "auto" | "wireless" | "wifi" | "wifiwave2"
    val wifiSsid: String = "WIFI-ZONE",
    val wifiSsid24: String = "WIFI-ZONE",
    val wifiSsid5: String = "WIFI-ZONE-5G",
    val wifiKey: String = "",
    val wifiStaffKey: String = "",
    val wifiSecurity: String = "wpa2-psk", // "none" | "wpa2-psk" | "wpa3-psk"
    val wifiCountry: String = "ivory coast",

    // Hotspot & 1er Utilisateur par défaut
    val enableHotspot: Boolean = true,
    val hotspotDns: String = "wifi.zone",
    val addressesPerMac: String = "2",
    val httpChap: Boolean = true,
    val httpPap: Boolean = true,
    val cookie: Boolean = true,
    val macCookie: Boolean = true,
    val macAuth: Boolean = false,
    val httpsAuth: Boolean = false,
    val blockSharingTtl: Boolean = false,
    val initialUser: String = "admin",
    val initialPass: String = "1234",
    val initialUserProfile: String = "default",
    val initialUserUptime: String = "0",
    val rateLimit: String = "2M/5M",
    val sharedUsers: String = "1",

    // Sécurité, FastTrack bypass, Walled Garden & API Mikhmon
    val secureFirewall: Boolean = true,
    val fasttrackBypass: Boolean = true,
    val walledGardenDomains: String = "",
    val createMikhmonApiUser: Boolean = true,
    val mikhmonApiUser: String = "mikhmon",
    val mikhmonApiPass: String = "Mikhmon@2026",

    // VPN : WireGuard (ROS v7)
    val enableWireguard: Boolean = false,
    val wireguardName: String = "wg-afro",
    val wireguardPort: String = "13231",
    val wireguardAddress: String = "10.200.200.2/24",
    val wireguardPeerPublicKey: String = "",
    val wireguardPeerEndpoint: String = "",
    val wireguardPeerAllowedIps: String = "10.200.200.0/24",

    // VPN : L2TP / IPsec
    val enableL2tp: Boolean = false,
    val l2tpMode: L2tpMode = L2tpMode.CLIENT,
    val l2tpConnectTo: String = "",
    val l2tpUser: String = "",
    val l2tpPassword: String = "",
    val l2tpIpsecSecret: String = "",

    // VPN : ZeroTier (ROS v7 ARM/ARM64/x86)
    val enableZeroTier: Boolean = false,
    val zeroTierId: String = "",

    // PPPoE & RADIUS
    val enablePppoe: Boolean = false,
    val pppoeService: String = "pppoe",
    val enableRadius: Boolean = false,
    val radiusIp: String = "",
    val radiusSecret: String = "",

    // Portail Captif
    val hotspotName: String = "AES WIFI ZONE",
    val slogan: String = "Internet rapide, simple et abordable",
    val ownerName: String = "",
    val ownerPhone: String = "",
    val tariffPlans: String = "1 heure = 100 F\n24 heures = 200 F\n7 jours = 1000 F",
    val loginTicket: Boolean = true,
    val loginUserPass: Boolean = true,
    val loginQr: Boolean = true,

    // Multi-WAN Failover / PCC & QoS
    val multiWanMode: MultiWanMode = MultiWanMode.DISABLED,
    val wan2Port: String = "ether2",
    val wan1Gateway: String = "",
    val wan2Gateway: String = "",
    val wan1CheckHost: String = "8.8.8.8",
    val wan2CheckHost: String = "1.1.1.1",
    val qosMode: QosMode = QosMode.NONE,
    val qosDownloadLimit: String = "100M",
    val qosUploadLimit: String = "50M",

    val wipeExisting: Boolean = false
)

enum class WizardStepStatus {
    APPLIED,
    UPDATED,
    SKIPPED,
    FAILED
}

data class WizardApplyLog(
    val stepTitle: String,
    val success: Boolean,
    val detail: String,
    val status: WizardStepStatus = if (success) WizardStepStatus.APPLIED else WizardStepStatus.FAILED
)

object RouterOsWizardEngine {

    val COMMON_TIMEZONES = listOf(
        "Africa/Abidjan",
        "Africa/Dakar",
        "Africa/Bamako",
        "Africa/Conakry",
        "Africa/Lome",
        "Africa/Cotonou",
        "Africa/Ouagadougou",
        "Africa/Niamey",
        "Africa/Douala",
        "Africa/Libreville",
        "Africa/Kinshasa",
        "Africa/Brazzaville",
        "Africa/Lagos",
        "Africa/Accra",
        "Africa/Casablanca",
        "Africa/Tunis",
        "Africa/Algiers",
        "Europe/Paris",
        "UTC"
    )

    val DEFAULT_COUNTRIES = listOf(
        "ivory coast", "senegal", "mali", "cameroon", "burkina faso",
        "benin", "togo", "niger", "gabon", "france", "etsi", "no_country_set"
    )

    fun ipWithoutMask(ipWithMask: String): String {
        val raw = ipWithMask.trim().substringBefore("/")
        return if (raw.count { it == '.' } == 3) raw else "10.10.10.1"
    }

    fun maskLength(ipWithMask: String): Int {
        val part = ipWithMask.trim().substringAfter("/", "24").toIntOrNull() ?: 24
        return part.coerceIn(8, 30)
    }

    fun networkCidr(ipWithMask: String): String {
        val ip = ipWithoutMask(ipWithMask)
        val mask = maskLength(ipWithMask)
        val octets = ip.split(".").map { it.toIntOrNull()?.coerceIn(0, 255) ?: 0 }
        if (octets.size != 4) return "10.10.10.0/24"
        val ipInt = (octets[0] shl 24) or (octets[1] shl 16) or (octets[2] shl 8) or octets[3]
        val maskInt = if (mask == 0) 0 else (-1 shl (32 - mask))
        val netInt = ipInt and maskInt
        return "${(netInt ushr 24) and 0xFF}.${(netInt ushr 16) and 0xFF}.${(netInt ushr 8) and 0xFF}.${netInt and 0xFF}/$mask"
    }

    fun suggestPoolForCidr(ipWithMask: String): Pair<String, String> {
        val ip = ipWithoutMask(ipWithMask)
        val mask = maskLength(ipWithMask)
        val prefix = ip.substringBeforeLast(".")
        val lastOctet = ip.substringAfterLast(".").toIntOrNull() ?: 1
        return if (mask >= 24) {
            val start = if (lastOctet <= 10) "$prefix.10" else "$prefix.2"
            val end = if (lastOctet >= 250) "$prefix.240" else "$prefix.250"
            start to end
        } else {
            // Pour /23, /22, etc.
            val octets = ip.split(".").map { it.toIntOrNull()?.coerceIn(0, 255) ?: 0 }
            val third = octets.getOrElse(2) { 10 }
            val span = (1 shl (24 - mask).coerceIn(1, 3)) - 1
            "${octets[0]}.${octets[1]}.$third.10" to "${octets[0]}.${octets[1]}.${(third + span).coerceAtMost(254)}.250"
        }
    }

    private fun rosEsc(value: String): String {
        return value.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")
    }

    private fun htmlEsc(value: String): String {
        return value
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
    }

    fun generateScript(c: WizardConfig): String {
        val sb = StringBuilder()
        val ipOnly = ipWithoutMask(c.routerIpWithMask)
        val netCidr = networkCidr(c.routerIpWithMask)
        val (defPoolStart, defPoolEnd) = suggestPoolForCidr(c.routerIpWithMask)
        val poolStart = c.dhcpPoolStart.trim().ifBlank { defPoolStart }
        val poolEnd = c.dhcpPoolEnd.trim().ifBlank { defPoolEnd }
        val leaseTime = c.dhcpLeaseTime.trim().ifBlank { "1h" }
        val dnsList = c.dhcpDnsServers.trim().ifBlank { "$ipOnly,8.8.8.8,1.1.1.1" }
        val hotspotDns = c.hotspotDns.trim().ifBlank { "wifi.zone" }
        val ssid24 = c.wifiSsid24.trim().ifBlank { c.wifiSsid.trim().ifBlank { "WIFI-ZONE" } }
        val ssid5 = when {
            !c.enableDualBand -> ssid24
            c.wifiMode == WifiDualBandMode.UNIFIED -> ssid24
            c.wifiSsid5.isNotBlank() -> c.wifiSsid5.trim()
            else -> "$ssid24-5G"
        }
        val ntpList = c.ntpServers
            .split(",", ";", " ")
            .map { it.trim() }
            .filter { it.isNotEmpty() }
            .ifEmpty { listOf("pool.ntp.org", "time.google.com") }

        sb.append("# ============================================================\n")
        sb.append("# Script de configuration MikroTik RouterOS (v6 / v7)\n")
        sb.append("# Généré par AfroWebServ — Expert Réseau AESOLTEC AFRIQUE\n")
        sb.append("# Routeur cible : ${c.routerName} | LAN : ${c.routerIpWithMask}\n")
        sb.append("# Architecture  : ${if (c.isRosV7) "RouterOS v7" else "RouterOS v6 / Compatible"}\n")
        sb.append("# ============================================================\n\n")

        if (c.wipeExisting) {
            sb.append("# --- 0. NETTOYAGE PRÉALABLE (PRUDENCE) ---\n")
            sb.append(":do { /ip hotspot remove [find] } on-error={}\n")
            sb.append(":do { /ip hotspot profile remove [find name!=default] } on-error={}\n")
            sb.append(":do { /ip hotspot user profile remove [find name!=default] } on-error={}\n")
            sb.append(":do { /ip dhcp-server remove [find] } on-error={}\n")
            sb.append(":do { /ip dhcp-server network remove [find] } on-error={}\n")
            sb.append(":do { /ip pool remove [find name=hs-pool] } on-error={}\n\n")
        }

        // 1. IDENTITE & SERVICES
        sb.append("# --- 1. IDENTITÉ & SERVICES D'ADMINISTRATION ---\n")
        sb.append("/system identity set name=\"${rosEsc(c.routerName)}\"\n")
        sb.append("/ip service set api disabled=no port=${c.apiPort}\n")
        sb.append("/ip service set winbox disabled=no port=8291\n")
        sb.append("/ip service set www disabled=no port=80\n")
        if (c.newAdminPass.isNotEmpty()) {
            sb.append("/user set [find name=\"${rosEsc(c.user)}\"] password=\"${rosEsc(c.newAdminPass)}\"\n")
        }
        if (c.createMikhmonApiUser && c.mikhmonApiUser.isNotBlank() && c.mikhmonApiPass.isNotBlank()) {
            sb.append(":do { /user add name=\"${rosEsc(c.mikhmonApiUser)}\" password=\"${rosEsc(c.mikhmonApiPass)}\" group=full comment=\"Compte API Mikhmon/AfroWebServ\" } on-error={ /user set [find name=\"${rosEsc(c.mikhmonApiUser)}\"] password=\"${rosEsc(c.mikhmonApiPass)}\" }\n")
        }
        sb.append("\n")

        // 2. HORLOGE, FUSEAU HORAIRE & NTP (COMPATIBLE v6 & v7)
        sb.append("# --- 2. HORLOGE SYSTÈME & NTP (CLIENT / SERVEUR) ---\n")
        if (c.autoTimezone) {
            sb.append("/system clock set time-zone-autodetect=yes\n")
        } else {
            sb.append("/system clock set time-zone-autodetect=no time-zone-name=\"${rosEsc(c.timeZoneName)}\"\n")
        }
        if (c.enableNtpClient) {
            val serversCsv = ntpList.joinToString(",")
            sb.append("# Compatibilité automatique RouterOS v7 (servers) et v6 (primary-ntp)\n")
            sb.append(":do { /system ntp client set enabled=yes servers=$serversCsv } on-error={ :do { /system ntp client set enabled=yes server-dns-names=$serversCsv } on-error={} }\n")
        }
        if (c.enableNtpServer) {
            sb.append(":do { /system ntp server set enabled=yes broadcast=yes multicast=yes } on-error={}\n")
        }
        sb.append("\n")

        // 3. PONT LOCAL & INTERFACES
        sb.append("# --- 3. PONT LOCAL (BRIDGE) & PORTS LAN ---\n")
        sb.append(":do { /interface bridge add name=${c.bridgeName} protocol-mode=rstp comment=\"Pont local Hotspot\" } on-error={}\n")
        for (port in c.lanPorts.distinct()) {
            if (port != c.wanPort && port != c.bridgeName) {
                sb.append(":do { /interface bridge port add bridge=${c.bridgeName} interface=$port } on-error={}\n")
            }
        }
        sb.append("\n")

        // 4. ADRESSAGE IP, DHCP SERVER & DNS
        sb.append("# --- 4. ADRESSAGE IP, SERVEUR DHCP & DNS ---\n")
        sb.append(":do { /ip dhcp-client add interface=${c.wanPort} disabled=no comment=\"Acces Internet WAN\" } on-error={}\n")
        sb.append(":do { /ip address add address=${c.routerIpWithMask} interface=${c.bridgeName} comment=\"Passerelle LAN/Hotspot\" } on-error={}\n")
        sb.append("/ip dns set allow-remote-requests=yes servers=8.8.8.8,1.1.1.1 cache-size=4096KiB\n")
        if (c.enableHotspot && hotspotDns.isNotBlank()) {
            sb.append(":do { /ip dns static add name=\"${rosEsc(hotspotDns)}\" address=$ipOnly comment=\"Portail captif Hotspot local\" } on-error={}\n")
        }
        sb.append(":do { /ip pool remove [find name=hs-pool] } on-error={}\n")
        sb.append("/ip pool add name=hs-pool ranges=$poolStart-$poolEnd\n")
        sb.append(":do { /ip dhcp-server add name=dhcp-hs interface=${c.bridgeName} address-pool=hs-pool lease-time=$leaseTime authoritative=${if (c.dhcpAuthoritative) "yes" else "after-2sec-delay"} disabled=no } on-error={ /ip dhcp-server set [find name=dhcp-hs] interface=${c.bridgeName} address-pool=hs-pool lease-time=$leaseTime disabled=no }\n")
        val domainPart = if (c.dhcpDomain.isNotBlank()) " domain=\"${rosEsc(c.dhcpDomain)}\"" else ""
        sb.append(":do { /ip dhcp-server network add address=$netCidr gateway=$ipOnly dns-server=$dnsList$domainPart comment=\"Reseau Hotspot DHCP\" } on-error={}\n\n")

        // 5. WI-FI DOUBLE BANDE (2.4 GHz & 5 GHz)
        if (c.enableWifi) {
            sb.append("# --- 5. WI-FI ${if (c.enableDualBand) "DOUBLE BANDE (2.4 GHz & 5 GHz)" else "INTÉGRÉ"} ---\n")
            sb.append("# Mode : ${c.wifiMode.label}\n")
            val isOpen = c.wifiSecurity == "none" || c.wifiKey.isBlank()
            val staffKey = c.wifiStaffKey.ifBlank { c.wifiKey.ifBlank { "Staff@2026!" } }
            val useClassic = c.wifiDriver == "wireless" || (c.wifiDriver == "auto" && !c.isRosV7)

            if (useClassic) {
                // Classic /interface wireless
                if (isOpen) {
                    sb.append(":do { /interface wireless security-profiles set [find default=yes] mode=none } on-error={}\n")
                } else {
                    sb.append(":do { /interface wireless security-profiles set [find default=yes] mode=dynamic-keys authentication-types=wpa2-psk wpa2-pre-shared-key=\"${rosEsc(c.wifiKey)}\" } on-error={}\n")
                }
                if (c.enableDualBand && c.wifiMode == WifiDualBandMode.STAFF_GUEST) {
                    sb.append(":do { /interface wireless security-profiles add name=sec-staff mode=dynamic-keys authentication-types=wpa2-psk wpa2-pre-shared-key=\"${rosEsc(staffKey)}\" } on-error={}\n")
                }
                sb.append(":do { /interface wireless set [find where band~\"2ghz\" or default-name=wlan1] mode=ap-bridge ssid=\"${rosEsc(ssid24)}\" country=\"${rosEsc(c.wifiCountry)}\" frequency=auto disabled=no } on-error={}\n")
                if (c.enableDualBand) {
                    val sec5 = if (c.wifiMode == WifiDualBandMode.STAFF_GUEST) " security-profile=sec-staff" else ""
                    sb.append(":do { /interface wireless set [find where band~\"5ghz\" or default-name=wlan2] mode=ap-bridge ssid=\"${rosEsc(ssid5)}\" country=\"${rosEsc(c.wifiCountry)}\" frequency=auto$sec5 disabled=no } on-error={}\n")
                }
                sb.append(":foreach w in=[/interface wireless find] do={ :do { /interface bridge port add bridge=${c.bridgeName} interface=\$w } on-error={} }\n")
            } else {
                // ROS v7 /interface wifi (ou wifiwave2)
                val wifiMenu = if (c.wifiDriver == "wifiwave2") "/interface wifiwave2" else "/interface wifi"
                sb.append("# Pilote moderne RouterOS v7 ($wifiMenu)\n")
                if (isOpen) {
                    sb.append(":do { $wifiMenu set [find where default-name~\"wifi1|2g\" or channel.band~\"2g\"] configuration.mode=ap configuration.ssid=\"${rosEsc(ssid24)}\" configuration.country=\"${rosEsc(c.wifiCountry)}\" security.authentication-types=\"\" disabled=no } on-error={}\n")
                } else {
                    val authType = if (c.wifiSecurity == "wpa3-psk") "wpa2-psk,wpa3-psk" else "wpa2-psk"
                    sb.append(":do { $wifiMenu set [find where default-name~\"wifi1|2g\" or channel.band~\"2g\"] configuration.mode=ap configuration.ssid=\"${rosEsc(ssid24)}\" configuration.country=\"${rosEsc(c.wifiCountry)}\" security.authentication-types=$authType security.passphrase=\"${rosEsc(c.wifiKey)}\" disabled=no } on-error={}\n")
                }
                if (c.enableDualBand) {
                    if (c.wifiMode == WifiDualBandMode.STAFF_GUEST) {
                        sb.append(":do { $wifiMenu set [find where default-name~\"wifi2|5g\" or channel.band~\"5g\"] configuration.mode=ap configuration.ssid=\"${rosEsc(ssid5)}\" configuration.country=\"${rosEsc(c.wifiCountry)}\" security.authentication-types=wpa2-psk security.passphrase=\"${rosEsc(staffKey)}\" disabled=no } on-error={}\n")
                    } else if (isOpen) {
                        sb.append(":do { $wifiMenu set [find where default-name~\"wifi2|5g\" or channel.band~\"5g\"] configuration.mode=ap configuration.ssid=\"${rosEsc(ssid5)}\" configuration.country=\"${rosEsc(c.wifiCountry)}\" security.authentication-types=\"\" disabled=no } on-error={}\n")
                    } else {
                        val authType = if (c.wifiSecurity == "wpa3-psk") "wpa2-psk,wpa3-psk" else "wpa2-psk"
                        sb.append(":do { $wifiMenu set [find where default-name~\"wifi2|5g\" or channel.band~\"5g\"] configuration.mode=ap configuration.ssid=\"${rosEsc(ssid5)}\" configuration.country=\"${rosEsc(c.wifiCountry)}\" security.authentication-types=$authType security.passphrase=\"${rosEsc(c.wifiKey)}\" disabled=no } on-error={}\n")
                    }
                }
                // Fallback classic wireless si v7 sans wifi-qcom
                sb.append(":do { /interface wireless set [find where band~\"2ghz\" or default-name=wlan1] mode=ap-bridge ssid=\"${rosEsc(ssid24)}\" disabled=no } on-error={}\n")
                if (c.enableDualBand) {
                    sb.append(":do { /interface wireless set [find where band~\"5ghz\" or default-name=wlan2] mode=ap-bridge ssid=\"${rosEsc(ssid5)}\" disabled=no } on-error={}\n")
                }
                sb.append(":do { :foreach w in=[$wifiMenu find] do={ :do { /interface bridge port add bridge=${c.bridgeName} interface=\$w } on-error={} } } on-error={}\n")
            }
            sb.append("\n")
        }

        // 6. SERVEUR HOTSPOT & 1ER UTILISATEUR
        if (c.enableHotspot) {
            sb.append("# --- 6. SERVEUR HOTSPOT & PREMIER UTILISATEUR ---\n")
            val authMethods = mutableListOf<String>()
            if (c.httpChap) authMethods.add("http-chap")
            if (c.httpPap) authMethods.add("http-pap")
            if (c.cookie) authMethods.add("cookie")
            if (c.macCookie) authMethods.add("mac-cookie")
            if (c.macAuth) authMethods.add("mac")
            if (c.httpsAuth) authMethods.add("https")
            val loginBy = if (authMethods.isEmpty()) "http-chap,cookie" else authMethods.joinToString(",")

            sb.append(":do { /ip hotspot profile add name=hsprof dns-name=\"${rosEsc(hotspotDns)}\" hotspot-address=$ipOnly html-directory=hotspot login-by=\"$loginBy\" } on-error={ /ip hotspot profile set [find name=hsprof] dns-name=\"${rosEsc(hotspotDns)}\" hotspot-address=$ipOnly login-by=\"$loginBy\" }\n")
            sb.append(":do { /ip hotspot add name=hs-server interface=${c.bridgeName} address-pool=hs-pool profile=hsprof addresses-per-mac=${c.addressesPerMac} disabled=no } on-error={}\n")

            sb.append("/ip hotspot user profile set [find default=yes] shared-users=${c.sharedUsers}")
            if (c.rateLimit.isNotBlank()) {
                sb.append(" rate-limit=\"${rosEsc(c.rateLimit)}\"")
            }
            sb.append("\n")

            if (c.initialUser.isNotBlank()) {
                val uptimeClause = if (c.initialUserUptime.isNotBlank() && c.initialUserUptime != "0") {
                    " limit-uptime=${c.initialUserUptime.trim()}"
                } else ""
                sb.append(":do { /ip hotspot user add name=\"${rosEsc(c.initialUser)}\" password=\"${rosEsc(c.initialPass)}\" profile=\"${rosEsc(c.initialUserProfile.ifBlank { "default" })}\"$uptimeClause comment=\"Utilisateur Hotspot initial (Wizard)\" } on-error={ /ip hotspot user set [find name=\"${rosEsc(c.initialUser)}\"] password=\"${rosEsc(c.initialPass)}\" }\n")
            }

            if (c.walledGardenDomains.isNotBlank()) {
                val domains = c.walledGardenDomains.split(",", "\n", ";").map { it.trim() }.filter { it.isNotEmpty() }
                for (d in domains) {
                    sb.append(":do { /ip hotspot walled-garden add dst-host=\"*${rosEsc(d)}*\" action=allow comment=\"Walled Garden\" } on-error={}\n")
                }
            }

            if (c.blockSharingTtl) {
                sb.append("# Anti-partage de connexion Wi-Fi (TTL=1)\n")
                sb.append("/ip firewall mangle add chain=postrouting out-interface=${c.bridgeName} action=change-ttl new-ttl=set:1 passthrough=yes comment=\"Anti-partage Hotspot\"\n")
            }
            sb.append("\n")
        }

        // 7. VPNs : WIREGUARD, L2TP/IPSEC, ZEROTIER
        if (c.enableWireguard) {
            sb.append("# --- 7A. VPN WIREGUARD (RouterOS v7) ---\n")
            val wgName = c.wireguardName.trim().ifBlank { "wg-afro" }
            val wgPort = c.wireguardPort.trim().ifBlank { "13231" }
            sb.append(":do { /interface wireguard add name=$wgName listen-port=$wgPort mtu=1420 comment=\"Tunnel WireGuard AfroWebServ\" } on-error={}\n")
            if (c.wireguardAddress.isNotBlank()) {
                sb.append(":do { /ip address add address=${c.wireguardAddress.trim()} interface=$wgName comment=\"IP WireGuard\" } on-error={}\n")
            }
            if (c.wireguardPeerPublicKey.isNotBlank()) {
                val endpointPart = if (c.wireguardPeerEndpoint.isNotBlank()) {
                    val host = c.wireguardPeerEndpoint.substringBefore(":").trim()
                    val epPort = c.wireguardPeerEndpoint.substringAfter(":", wgPort).trim()
                    " endpoint-address=$host endpoint-port=$epPort"
                } else ""
                val allowed = c.wireguardPeerAllowedIps.trim().ifBlank { "10.200.200.0/24" }
                sb.append(":do { /interface wireguard peers add interface=$wgName public-key=\"${rosEsc(c.wireguardPeerPublicKey)}\" allowed-address=$allowed persistent-keepalive=25s$endpointPart comment=\"Peer WireGuard\" } on-error={}\n")
            }
            if (c.secureFirewall) {
                sb.append("/ip firewall filter add chain=input protocol=udp dst-port=$wgPort action=accept comment=\"Autoriser WireGuard VPN\"\n")
            }
            sb.append("\n")
        }

        if (c.enableL2tp) {
            sb.append("# --- 7B. VPN L2TP / IPsec (${c.l2tpMode.label}) ---\n")
            val ipsecPart = if (c.l2tpIpsecSecret.isNotBlank()) {
                " use-ipsec=yes ipsec-secret=\"${rosEsc(c.l2tpIpsecSecret)}\""
            } else {
                " use-ipsec=no"
            }
            if (c.l2tpMode == L2tpMode.CLIENT) {
                sb.append(":do { /interface l2tp-client add name=l2tp-afro connect-to=\"${rosEsc(c.l2tpConnectTo)}\" user=\"${rosEsc(c.l2tpUser)}\" password=\"${rosEsc(c.l2tpPassword)}\"$ipsecPart disabled=no comment=\"Client L2TP/IPsec distant\" } on-error={}\n")
            } else {
                sb.append(":do { /ip pool add name=l2tp-pool ranges=10.250.250.10-10.250.250.50 } on-error={}\n")
                sb.append(":do { /ppp profile add name=l2tp-prof local-address=10.250.250.1 remote-address=l2tp-pool dns-server=8.8.8.8 } on-error={}\n")
                sb.append("/interface l2tp-server server set enabled=yes default-profile=l2tp-prof$ipsecPart authentication=mschap2\n")
                if (c.l2tpUser.isNotBlank()) {
                    sb.append(":do { /ppp secret add name=\"${rosEsc(c.l2tpUser)}\" password=\"${rosEsc(c.l2tpPassword)}\" service=l2tp profile=l2tp-prof comment=\"Acces admin L2TP\" } on-error={}\n")
                }
                if (c.secureFirewall) {
                    sb.append("/ip firewall filter add chain=input protocol=udp dst-port=500,4500,1701 action=accept comment=\"Autoriser L2TP/IPsec\"\n")
                    sb.append("/ip firewall filter add chain=input protocol=ipsec-esp action=accept comment=\"Autoriser IPsec ESP\"\n")
                }
            }
            sb.append("\n")
        }

        if (c.enableZeroTier && c.zeroTierId.isNotBlank()) {
            sb.append("# --- 7C. VPN ZEROTIER (RouterOS v7 ARM/ARM64/x86) ---\n")
            sb.append(":do { /zerotier enable zt1 } on-error={}\n")
            sb.append(":do { /zerotier interface add network=${c.zeroTierId.trim()} name=zt-afro instance=zt1 disabled=no allow-managed=yes allow-global=no comment=\"Accès distant ZeroTier\" } on-error={}\n\n")
        }

        // 8. PARE-FEU, NAT & FASTTRACK BYPASS
        sb.append("# --- 8. PARE-FEU, NAT & FASTTRACK ---\n")
        sb.append("/ip firewall nat add chain=srcnat out-interface=${c.wanPort} action=masquerade comment=\"Masquerade Internet\"\n")
        if (c.fasttrackBypass && c.enableHotspot) {
            sb.append("# Bypass FastTrack pour garantir le comptage exact des tickets & queues Hotspot\n")
            sb.append("/ip firewall mangle add chain=prerouting in-interface=${c.bridgeName} action=mark-connection new-connection-mark=hotspot-bypass passthrough=yes comment=\"Marquer trafic Hotspot (bypass FastTrack)\"\n")
            sb.append("/ip firewall filter add chain=forward action=fasttrack-connection connection-state=established,related connection-mark=!hotspot-bypass comment=\"FastTrack hors Hotspot\"\n")
        }
        if (c.secureFirewall) {
            sb.append("/ip firewall filter add chain=input connection-state=established,related action=accept comment=\"Autoriser connexions etablies\"\n")
            sb.append("/ip firewall filter add chain=input in-interface=${c.bridgeName} action=accept comment=\"Autoriser admin depuis le pont LAN\"\n")
            sb.append("/ip firewall filter add chain=input protocol=icmp action=accept comment=\"Autoriser ping\"\n")
            sb.append("/ip firewall filter add chain=input in-interface=${c.wanPort} action=drop comment=\"Bloquer acces non sollicites depuis WAN\"\n")
        }
        sb.append("\n")

        // 9. PPPoE & RADIUS
        if (c.enablePppoe) {
            val prefix = ipOnly.substringBeforeLast(".")
            sb.append("# --- 9. SERVEUR PPPoE ---\n")
            sb.append(":do { /ip pool add name=pppoe-pool ranges=$prefix.240-$prefix.254 } on-error={}\n")
            sb.append(":do { /ppp profile add name=pppoe-prof local-address=$ipOnly remote-address=pppoe-pool dns-server=$ipOnly } on-error={}\n")
            sb.append(":do { /interface pppoe-server server add service-name=\"${rosEsc(c.pppoeService)}\" interface=${c.bridgeName} default-profile=pppoe-prof disabled=no } on-error={}\n\n")
        }

        if (c.enableRadius && c.radiusIp.isNotBlank()) {
            sb.append("# --- 10. SERVEUR RADIUS ---\n")
            sb.append(":do { /radius add service=hotspot,login address=${c.radiusIp.trim()} secret=\"${rosEsc(c.radiusSecret)}\" comment=\"Serveur RADIUS\" } on-error={}\n")
            sb.append(":do { /ip hotspot profile set [find name=hsprof] use-radius=yes } on-error={}\n\n")
        }

        // 11. MULTI-WAN FAILOVER / PCC LOAD BALANCING
        if (c.multiWanMode != MultiWanMode.DISABLED && c.wan2Port.isNotBlank()) {
            val gw1 = c.wan1Gateway.trim()
            val gw2 = c.wan2Gateway.trim()
            val chk1 = c.wan1CheckHost.trim().ifBlank { "8.8.8.8" }
            val chk2 = c.wan2CheckHost.trim().ifBlank { "1.1.1.1" }

            sb.append("# --- 11. MULTI-WAN (${c.multiWanMode.label}) ---\n")
            sb.append(":do { /ip dhcp-client add interface=${c.wan2Port} add-default-route=no disabled=no comment=\"WAN2 Secondaire\" } on-error={}\n")
            sb.append("/ip firewall nat add chain=srcnat out-interface=${c.wan2Port} action=masquerade comment=\"Masquerade WAN2\"\n")

            if (c.isRosV7) {
                sb.append(":do { /routing table add name=to_WAN1 fib } on-error={}\n")
                sb.append(":do { /routing table add name=to_WAN2 fib } on-error={}\n")
            }

            // Recursive failover routes (only bind static gateways when provided by user)
            sb.append("# Routage récursif Failover (détection réelle de coupure Internet)\n")
            if (gw1.isNotBlank()) {
                sb.append(":do { /ip route add dst-address=$chk1/32 gateway=$gw1 scope=10 comment=\"Sonde WAN1\" } on-error={}\n")
                sb.append(":do { /ip route add dst-address=0.0.0.0/0 gateway=$chk1 target-scope=11 check-gateway=ping distance=1 comment=\"Default WAN1 Principal\" } on-error={}\n")
            }
            if (gw2.isNotBlank()) {
                sb.append(":do { /ip route add dst-address=$chk2/32 gateway=$gw2 scope=10 comment=\"Sonde WAN2\" } on-error={}\n")
                sb.append(":do { /ip route add dst-address=0.0.0.0/0 gateway=$chk2 target-scope=11 check-gateway=ping distance=2 comment=\"Default WAN2 Secours\" } on-error={}\n")
            }

            if (c.multiWanMode == MultiWanMode.PCC_BALANCING) {
                sb.append("# Load Balancing PCC (répartition 50/50 WAN1 & WAN2)\n")
                sb.append("/ip firewall mangle add chain=prerouting in-interface=${c.wanPort} connection-mark=no-mark action=mark-connection new-connection-mark=WAN1_conn passthrough=yes\n")
                sb.append("/ip firewall mangle add chain=prerouting in-interface=${c.wan2Port} connection-mark=no-mark action=mark-connection new-connection-mark=WAN2_conn passthrough=yes\n")
                sb.append("/ip firewall mangle add chain=prerouting in-interface=${c.bridgeName} dst-address-type=!local connection-mark=no-mark per-connection-classifier=both-addresses-and-ports:2/0 action=mark-connection new-connection-mark=WAN1_conn passthrough=yes\n")
                sb.append("/ip firewall mangle add chain=prerouting in-interface=${c.bridgeName} dst-address-type=!local connection-mark=no-mark per-connection-classifier=both-addresses-and-ports:2/1 action=mark-connection new-connection-mark=WAN2_conn passthrough=yes\n")
                sb.append("/ip firewall mangle add chain=prerouting in-interface=${c.bridgeName} connection-mark=WAN1_conn action=mark-routing new-routing-mark=to_WAN1 passthrough=no\n")
                sb.append("/ip firewall mangle add chain=prerouting in-interface=${c.bridgeName} connection-mark=WAN2_conn action=mark-routing new-routing-mark=to_WAN2 passthrough=no\n")
                val tbl1 = if (c.isRosV7) "routing-table=to_WAN1" else "routing-mark=to_WAN1"
                val tbl2 = if (c.isRosV7) "routing-table=to_WAN2" else "routing-mark=to_WAN2"
                sb.append(":do { /ip route add dst-address=0.0.0.0/0 gateway=$chk1 target-scope=11 check-gateway=ping $tbl1 distance=1 comment=\"PCC WAN1\" } on-error={}\n")
                sb.append(":do { /ip route add dst-address=0.0.0.0/0 gateway=$chk2 target-scope=11 check-gateway=ping $tbl2 distance=1 comment=\"PCC WAN2\" } on-error={}\n")
            }
            sb.append("\n")
        }

        // 12. QoS INTELLIGENTE (CAKE / FQ-CODEL / PCQ)
        if (c.qosMode != QosMode.NONE) {
            val down = c.qosDownloadLimit.trim().ifBlank { "100M" }
            val up = c.qosUploadLimit.trim().ifBlank { "50M" }
            sb.append("# --- 12. QoS INTELLIGENTE (${c.qosMode.label}) ---\n")
            when (c.qosMode) {
                QosMode.CAKE -> {
                    sb.append(":do { /queue type add name=cake-down kind=cake cake-diffserv=besteffort cake-nat=yes } on-error={}\n")
                    sb.append(":do { /queue type add name=cake-up kind=cake cake-diffserv=besteffort cake-nat=yes } on-error={}\n")
                    sb.append(":do { /queue simple add name=\"QoS-CAKE-Global\" target=$netCidr max-limit=$up/$down queue=cake-up/cake-down comment=\"Anti-bufferbloat CAKE\" } on-error={}\n")
                }
                QosMode.FQ_CODEL -> {
                    sb.append(":do { /queue type add name=fqcodel-afro kind=fq-codel } on-error={}\n")
                    sb.append(":do { /queue simple add name=\"QoS-FQ-Codel-Global\" target=$netCidr max-limit=$up/$down queue=fqcodel-afro/fqcodel-afro comment=\"Anti-saturation FQ-Codel\" } on-error={}\n")
                }
                QosMode.PCQ -> {
                    sb.append(":do { /queue type add name=pcq-down kind=pcq pcq-classifier=dst-address } on-error={}\n")
                    sb.append(":do { /queue type add name=pcq-up kind=pcq pcq-classifier=src-address } on-error={}\n")
                    sb.append(":do { /queue simple add name=\"QoS-PCQ-Global\" target=$netCidr max-limit=$up/$down queue=pcq-up/pcq-down comment=\"Partage equitable PCQ\" } on-error={}\n")
                }
                QosMode.NONE -> {}
            }
            sb.append("\n")
        }

        sb.append("# --- FIN DE CONFIGURATION AFROWEBSERV ---\n")
        return sb.toString()
    }

    /**
     * Applique la configuration directement via l'API binaire RouterOS (port 8728 ou personnalisé)
     * avec un journal étape par étape compatible RouterOS v6 et v7.
     */
    suspend fun applyViaApi(
        config: WizardConfig,
        caps: RouterCapabilities?,
        onStep: (WizardApplyLog) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val client = RouterOsApiClient(config.ip.trim(), config.apiPort, timeoutMs = 5000, useTls = (config.apiPort == 8729))
        val logged = client.connectAndLogin(config.user.trim(), config.pass)
        if (!logged) {
            client.close()
            withContext(Dispatchers.Main) {
                onStep(
                    WizardApplyLog(
                        stepTitle = "Connexion API",
                        success = false,
                        detail = "Échec de connexion à ${config.ip}:${config.apiPort}",
                        status = WizardStepStatus.FAILED
                    )
                )
            }
            return@withContext false
        }

        var allOk = true

        suspend fun emitLog(title: String, status: WizardStepStatus, detail: String) {
            val isOk = status != WizardStepStatus.FAILED
            if (!isOk) allOk = false
            withContext(Dispatchers.Main) {
                onStep(
                    WizardApplyLog(
                        stepTitle = title,
                        success = isOk,
                        detail = detail,
                        status = status
                    )
                )
            }
        }

        suspend fun runStep(
            title: String,
            words: List<String>,
            successStatus: WizardStepStatus = WizardStepStatus.APPLIED,
            successDetail: String = if (successStatus == WizardStepStatus.UPDATED) "Mis à jour" else "Appliqué"
        ): Boolean {
            val (ok, msg) = client.executeRawSentence(words)
            if (ok) {
                emitLog(title, successStatus, successDetail)
            } else {
                emitLog(title, WizardStepStatus.FAILED, msg)
            }
            return ok
        }

        try {
            val ipOnly = ipWithoutMask(config.routerIpWithMask)
            val netCidr = networkCidr(config.routerIpWithMask)
            val (defStart, defEnd) = suggestPoolForCidr(config.routerIpWithMask)
            val poolStart = config.dhcpPoolStart.trim().ifBlank { defStart }
            val poolEnd = config.dhcpPoolEnd.trim().ifBlank { defEnd }
            val isV7 = caps?.isRosV7 ?: config.isRosV7
            val dnsList = config.dhcpDnsServers.trim().ifBlank { "$ipOnly,8.8.8.8,1.1.1.1" }
            val leaseTime = config.dhcpLeaseTime.trim().ifBlank { "1h" }

            // 1. Identity
            runStep(
                "Identité routeur",
                listOf("/system/identity/set", "=name=${config.routerName}")
            )

            // 2. Clock & NTP
            if (config.autoTimezone) {
                runStep(
                    "Horloge (Auto TZ)",
                    listOf("/system/clock/set", "=time-zone-autodetect=yes")
                )
            } else {
                runStep(
                    "Fuseau horaire (${config.timeZoneName})",
                    listOf("/system/clock/set", "=time-zone-autodetect=no", "=time-zone-name=${config.timeZoneName}")
                )
            }
            if (config.enableNtpClient) {
                val ntpServers = config.ntpServers
                    .split(",", ";", " ")
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString(",")
                if (ntpServers.isNotBlank()) {
                    if (isV7) {
                        runStep(
                            "NTP Client (v7)",
                            listOf("/system/ntp/client/set", "=enabled=yes", "=servers=$ntpServers")
                        )
                    } else {
                        runStep(
                            "NTP Client (v6)",
                            listOf("/system/ntp/client/set", "=enabled=yes", "=server-dns-names=$ntpServers")
                        )
                    }
                }
            }
            if (config.enableNtpServer) {
                runStep(
                    "NTP Server",
                    listOf("/system/ntp/server/set", "=enabled=yes", "=broadcast=yes")
                )
            }

            // 3. Mikhmon dedicated API user (idempotent)
            if (config.createMikhmonApiUser && config.mikhmonApiUser.isNotBlank() && config.mikhmonApiPass.isNotBlank()) {
                val existingUsers = client.queryMaps("/user/print")
                val existing = existingUsers.firstOrNull { it["name"] == config.mikhmonApiUser }
                val existingId = existing?.get(".id")
                if (existingId != null) {
                    runStep(
                        "Utilisateur API (${config.mikhmonApiUser})",
                        listOf(
                            "/user/set",
                            "=.id=$existingId",
                            "=password=${config.mikhmonApiPass}",
                            "=group=full",
                            "=comment=Compte API Mikhmon/AfroWebServ"
                        ),
                        successStatus = WizardStepStatus.UPDATED,
                        successDetail = "Déjà existant — mot de passe & droits mis à jour"
                    )
                } else {
                    runStep(
                        "Utilisateur API (${config.mikhmonApiUser})",
                        listOf(
                            "/user/add",
                            "=name=${config.mikhmonApiUser}",
                            "=password=${config.mikhmonApiPass}",
                            "=group=full",
                            "=comment=Compte API Mikhmon/AfroWebServ"
                        )
                    )
                }
            }

            // 4. Bridge & Ports (idempotent)
            val existingBridges = client.queryMaps("/interface/bridge/print")
            val bridgeExists = existingBridges.any { it["name"] == config.bridgeName }
            if (bridgeExists) {
                emitLog("Bridge (${config.bridgeName})", WizardStepStatus.SKIPPED, "Déjà existant")
            } else {
                runStep(
                    "Bridge (${config.bridgeName})",
                    listOf(
                        "/interface/bridge/add",
                        "=name=${config.bridgeName}",
                        "=protocol-mode=rstp",
                        "=comment=Pont local Hotspot"
                    )
                )
            }

            val existingBridgePorts = client.queryMaps("/interface/bridge/port/print").toMutableList()
            for (p in config.lanPorts.distinct()) {
                if (p == config.wanPort || p == config.bridgeName) continue
                val existingPort = existingBridgePorts.firstOrNull { it["interface"] == p }
                when {
                    existingPort == null -> {
                        val added = runStep(
                            "Port LAN $p → ${config.bridgeName}",
                            listOf("/interface/bridge/port/add", "=bridge=${config.bridgeName}", "=interface=$p")
                        )
                        if (added) {
                            existingBridgePorts.add(mapOf("interface" to p, "bridge" to config.bridgeName))
                        }
                    }
                    existingPort["bridge"] == config.bridgeName -> {
                        emitLog(
                            "Port LAN $p → ${config.bridgeName}",
                            WizardStepStatus.SKIPPED,
                            "Déjà membre de ${config.bridgeName}"
                        )
                    }
                    !existingPort[".id"].isNullOrBlank() -> {
                        runStep(
                            "Port LAN $p → ${config.bridgeName}",
                            listOf(
                                "/interface/bridge/port/set",
                                "=.id=${existingPort[".id"]}",
                                "=bridge=${config.bridgeName}"
                            ),
                            successStatus = WizardStepStatus.UPDATED,
                            successDetail = "Déplacé depuis ${existingPort["bridge"] ?: "autre bridge"}"
                        )
                    }
                }
            }

            // 5. IP LAN, DNS & DHCP (idempotent)
            val existingAddresses = client.queryMaps("/ip/address/print")
            val sameIpEntry = existingAddresses.firstOrNull { it["address"] == config.routerIpWithMask }
            when {
                sameIpEntry != null && sameIpEntry["interface"] == config.bridgeName -> {
                    emitLog(
                        "IP LAN (${config.routerIpWithMask})",
                        WizardStepStatus.SKIPPED,
                        "Déjà configurée sur ${config.bridgeName}"
                    )
                }
                sameIpEntry != null && !sameIpEntry[".id"].isNullOrBlank() -> {
                    runStep(
                        "IP LAN (${config.routerIpWithMask})",
                        listOf(
                            "/ip/address/set",
                            "=.id=${sameIpEntry[".id"]}",
                            "=interface=${config.bridgeName}",
                            "=comment=Passerelle Hotspot"
                        ),
                        successStatus = WizardStepStatus.UPDATED,
                        successDetail = "Réaffectée à ${config.bridgeName}"
                    )
                }
                else -> {
                    runStep(
                        "IP LAN (${config.routerIpWithMask})",
                        listOf(
                            "/ip/address/add",
                            "=address=${config.routerIpWithMask}",
                            "=interface=${config.bridgeName}",
                            "=comment=Passerelle Hotspot"
                        )
                    )
                }
            }

            runStep(
                "DNS Cache",
                listOf(
                    "/ip/dns/set",
                    "=allow-remote-requests=yes",
                    "=servers=8.8.8.8,1.1.1.1",
                    "=cache-size=4096KiB"
                )
            )

            val hsDns = config.hotspotDns.trim().ifBlank { "wifi.zone" }
            if (config.enableHotspot) {
                val existingStaticDns = client.queryMaps("/ip/dns/static/print")
                val sameDns = existingStaticDns.firstOrNull { it["name"] == hsDns }
                when {
                    sameDns != null && sameDns["address"] == ipOnly -> {
                        emitLog(
                            "DNS Statique ($hsDns → $ipOnly)",
                            WizardStepStatus.SKIPPED,
                            "Déjà configuré"
                        )
                    }
                    sameDns != null && !sameDns[".id"].isNullOrBlank() -> {
                        runStep(
                            "DNS Statique ($hsDns → $ipOnly)",
                            listOf(
                                "/ip/dns/static/set",
                                "=.id=${sameDns[".id"]}",
                                "=address=$ipOnly",
                                "=comment=Portail Hotspot"
                            ),
                            successStatus = WizardStepStatus.UPDATED,
                            successDetail = "Adresse mise à jour ($ipOnly)"
                        )
                    }
                    else -> {
                        runStep(
                            "DNS Statique ($hsDns → $ipOnly)",
                            listOf(
                                "/ip/dns/static/add",
                                "=name=$hsDns",
                                "=address=$ipOnly",
                                "=comment=Portail Hotspot"
                            )
                        )
                    }
                }
            }

            val targetRange = "$poolStart-$poolEnd"
            val existingPools = client.queryMaps("/ip/pool/print")
            val samePool = existingPools.firstOrNull { it["name"] == "hs-pool" }
            when {
                samePool != null && samePool["ranges"] == targetRange -> {
                    emitLog("Pool DHCP ($targetRange)", WizardStepStatus.SKIPPED, "Déjà configuré")
                }
                samePool != null && !samePool[".id"].isNullOrBlank() -> {
                    runStep(
                        "Pool DHCP ($targetRange)",
                        listOf("/ip/pool/set", "=.id=${samePool[".id"]}", "=ranges=$targetRange"),
                        successStatus = WizardStepStatus.UPDATED,
                        successDetail = "Plage mise à jour"
                    )
                }
                else -> {
                    runStep(
                        "Pool DHCP ($targetRange)",
                        listOf("/ip/pool/add", "=name=hs-pool", "=ranges=$targetRange")
                    )
                }
            }

            val existingDhcpServers = client.queryMaps("/ip/dhcp-server/print")
            val existingDhcp = existingDhcpServers.firstOrNull { it["name"] == "dhcp-hs" }
                ?: existingDhcpServers.firstOrNull { it["interface"] == config.bridgeName }
            if (existingDhcp != null && !existingDhcp[".id"].isNullOrBlank()) {
                val dhcpName = existingDhcp["name"] ?: "dhcp-hs"
                runStep(
                    "Serveur DHCP ($dhcpName)",
                    listOf(
                        "/ip/dhcp-server/set",
                        "=.id=${existingDhcp[".id"]}",
                        "=interface=${config.bridgeName}",
                        "=address-pool=hs-pool",
                        "=lease-time=$leaseTime",
                        "=disabled=no"
                    ),
                    successStatus = WizardStepStatus.UPDATED,
                    successDetail = "Serveur DHCP existant mis à jour"
                )
            } else {
                runStep(
                    "Serveur DHCP (dhcp-hs)",
                    listOf(
                        "/ip/dhcp-server/add",
                        "=name=dhcp-hs",
                        "=interface=${config.bridgeName}",
                        "=address-pool=hs-pool",
                        "=lease-time=$leaseTime",
                        "=authoritative=${if (config.dhcpAuthoritative) "yes" else "after-2sec-delay"}",
                        "=disabled=no"
                    )
                )
            }

            val existingDhcpNets = client.queryMaps("/ip/dhcp-server/network/print")
            val existingNet = existingDhcpNets.firstOrNull { it["address"] == netCidr }
            if (existingNet != null && !existingNet[".id"].isNullOrBlank()) {
                val setWords = mutableListOf(
                    "/ip/dhcp-server/network/set",
                    "=.id=${existingNet[".id"]}",
                    "=gateway=$ipOnly",
                    "=dns-server=$dnsList",
                    "=comment=Reseau Hotspot"
                )
                if (config.dhcpDomain.isNotBlank()) setWords.add("=domain=${config.dhcpDomain}")
                runStep(
                    "Réseau DHCP ($netCidr)",
                    setWords,
                    successStatus = WizardStepStatus.UPDATED,
                    successDetail = "Passerelle & DNS mis à jour"
                )
            } else {
                val addWords = mutableListOf(
                    "/ip/dhcp-server/network/add",
                    "=address=$netCidr",
                    "=gateway=$ipOnly",
                    "=dns-server=$dnsList",
                    "=comment=Reseau Hotspot"
                )
                if (config.dhcpDomain.isNotBlank()) addWords.add("=domain=${config.dhcpDomain}")
                runStep("Réseau DHCP ($netCidr)", addWords)
            }

            // 6. Dual-band Wi-Fi if detected (with security profile & bridge port!)
            if (config.enableWifi && caps != null && caps.wifiInterfaces.isNotEmpty()) {
                val ssid24 = config.wifiSsid24.ifBlank { config.wifiSsid.ifBlank { "WIFI-ZONE" } }
                val ssid5 = when {
                    !config.enableDualBand || config.wifiMode == WifiDualBandMode.UNIFIED -> ssid24
                    else -> config.wifiSsid5.ifBlank { "$ssid24-5G" }
                }
                val isOpen = config.wifiSecurity == "none" || config.wifiKey.isBlank()
                val staffKey = config.wifiStaffKey.ifBlank { config.wifiKey }

                // Configure security profiles once for classic wireless driver
                val hasClassic = caps.wifiInterfaces.any { it.driver == "wireless" }
                if (hasClassic) {
                    val secProfiles = client.queryMaps("/interface/wireless/security-profiles/print")
                    val defSec = secProfiles.firstOrNull { it["default"] == "true" || it["name"] == "default" }
                    if (defSec != null && !defSec[".id"].isNullOrBlank()) {
                        val secWords = mutableListOf(
                            "/interface/wireless/security-profiles/set",
                            "=.id=${defSec[".id"]}"
                        )
                        if (isOpen) {
                            secWords.add("=mode=none")
                        } else {
                            secWords.add("=mode=dynamic-keys")
                            secWords.add("=authentication-types=wpa2-psk")
                            secWords.add("=wpa2-pre-shared-key=${config.wifiKey}")
                        }
                        runStep(
                            "Sécurité Wi-Fi (default)",
                            secWords,
                            successStatus = WizardStepStatus.UPDATED,
                            successDetail = if (isOpen) "Réseau ouvert (Hotspot)" else "WPA2-PSK configuré"
                        )
                    }
                    if (config.enableDualBand && config.wifiMode == WifiDualBandMode.STAFF_GUEST && staffKey.isNotBlank()) {
                        val staffSec = secProfiles.firstOrNull { it["name"] == "sec-staff" }
                        if (staffSec != null && !staffSec[".id"].isNullOrBlank()) {
                            runStep(
                                "Sécurité Wi-Fi Staff (sec-staff)",
                                listOf(
                                    "/interface/wireless/security-profiles/set",
                                    "=.id=${staffSec[".id"]}",
                                    "=mode=dynamic-keys",
                                    "=authentication-types=wpa2-psk",
                                    "=wpa2-pre-shared-key=$staffKey"
                                ),
                                successStatus = WizardStepStatus.UPDATED,
                                successDetail = "Profil Staff mis à jour"
                            )
                        } else {
                            runStep(
                                "Sécurité Wi-Fi Staff (sec-staff)",
                                listOf(
                                    "/interface/wireless/security-profiles/add",
                                    "=name=sec-staff",
                                    "=mode=dynamic-keys",
                                    "=authentication-types=wpa2-psk",
                                    "=wpa2-pre-shared-key=$staffKey"
                                )
                            )
                        }
                    }
                }

                val classicMap = if (hasClassic) {
                    client.queryMaps("/interface/wireless/print").associateBy { it["name"] ?: "" }
                } else emptyMap()
                val wifiV7Map = if (caps.wifiInterfaces.any { it.driver == "wifi" }) {
                    client.queryMaps("/interface/wifi/print").associateBy { it["name"] ?: "" }
                } else emptyMap()
                val wave2Map = if (caps.wifiInterfaces.any { it.driver == "wifiwave2" }) {
                    client.queryMaps("/interface/wifiwave2/print").associateBy { it["name"] ?: "" }
                } else emptyMap()

                for (wi in caps.wifiInterfaces) {
                    val targetSsid = if (wi.is5Ghz) ssid5 else ssid24
                    val targetKey = if (wi.is5Ghz && config.wifiMode == WifiDualBandMode.STAFF_GUEST) {
                        staffKey
                    } else config.wifiKey

                    when (wi.driver) {
                        "wifi", "wifiwave2" -> {
                            val isWave2 = wi.driver == "wifiwave2"
                            val menu = if (isWave2) "/interface/wifiwave2/set" else "/interface/wifi/set"
                            val ifaceId = (if (isWave2) wave2Map else wifiV7Map)[wi.name]?.get(".id")
                            val cmd = mutableListOf(
                                menu,
                                if (!ifaceId.isNullOrBlank()) "=.id=$ifaceId" else "=numbers=${wi.name}",
                                "=configuration.mode=ap",
                                "=configuration.ssid=$targetSsid",
                                "=disabled=no"
                            )
                            if (config.wifiCountry.isNotBlank()) {
                                cmd.add("=configuration.country=${config.wifiCountry}")
                            }
                            if (!isOpen && targetKey.isNotBlank()) {
                                val authType = if (config.wifiSecurity == "wpa3-psk") "wpa2-psk,wpa3-psk" else "wpa2-psk"
                                cmd.add("=security.authentication-types=$authType")
                                cmd.add("=security.passphrase=$targetKey")
                            }
                            runStep("Wi-Fi ${wi.name} ($targetSsid)", cmd)
                        }
                        else -> {
                            val ifaceId = classicMap[wi.name]?.get(".id")
                            val cmd = mutableListOf(
                                "/interface/wireless/set",
                                if (!ifaceId.isNullOrBlank()) "=.id=$ifaceId" else "=numbers=${wi.name}",
                                "=mode=ap-bridge",
                                "=ssid=$targetSsid",
                                "=disabled=no"
                            )
                            if (config.wifiCountry.isNotBlank()) {
                                cmd.add("=country=${config.wifiCountry}")
                            }
                            if (wi.is5Ghz && config.wifiMode == WifiDualBandMode.STAFF_GUEST) {
                                cmd.add("=security-profile=sec-staff")
                            } else {
                                cmd.add("=security-profile=default")
                            }
                            runStep("Wireless ${wi.name} ($targetSsid)", cmd)
                        }
                    }

                    // Ensure Wi-Fi interface is bridged to LAN/Hotspot bridge
                    val shouldBridge = !(wi.is5Ghz && config.wifiMode == WifiDualBandMode.STAFF_GUEST)
                    if (shouldBridge && wi.name != config.wanPort) {
                        val existingWifiPort = existingBridgePorts.firstOrNull { it["interface"] == wi.name }
                        when {
                            existingWifiPort == null -> {
                                runStep(
                                    "Port Wi-Fi ${wi.name} → ${config.bridgeName}",
                                    listOf("/interface/bridge/port/add", "=bridge=${config.bridgeName}", "=interface=${wi.name}")
                                )
                            }
                            existingWifiPort["bridge"] == config.bridgeName -> {
                                emitLog(
                                    "Port Wi-Fi ${wi.name} → ${config.bridgeName}",
                                    WizardStepStatus.SKIPPED,
                                    "Déjà membre de ${config.bridgeName}"
                                )
                            }
                            !existingWifiPort[".id"].isNullOrBlank() -> {
                                runStep(
                                    "Port Wi-Fi ${wi.name} → ${config.bridgeName}",
                                    listOf(
                                        "/interface/bridge/port/set",
                                        "=.id=${existingWifiPort[".id"]}",
                                        "=bridge=${config.bridgeName}"
                                    ),
                                    successStatus = WizardStepStatus.UPDATED,
                                    successDetail = "Déplacé vers ${config.bridgeName}"
                                )
                            }
                        }
                    }
                }
            }

            // 7. Hotspot & First User (idempotent)
            if (config.enableHotspot) {
                val authMethods = mutableListOf<String>()
                if (config.httpChap) authMethods.add("http-chap")
                if (config.httpPap) authMethods.add("http-pap")
                if (config.cookie) authMethods.add("cookie")
                if (config.macCookie) authMethods.add("mac-cookie")
                if (config.macAuth) authMethods.add("mac")
                if (config.httpsAuth) authMethods.add("https")
                val loginBy = if (authMethods.isEmpty()) "http-chap,cookie" else authMethods.joinToString(",")

                val existingProfiles = client.queryMaps("/ip/hotspot/profile/print")
                val existingProf = existingProfiles.firstOrNull { it["name"] == "hsprof" }
                if (existingProf != null && !existingProf[".id"].isNullOrBlank()) {
                    runStep(
                        "Profil Hotspot (hsprof)",
                        listOf(
                            "/ip/hotspot/profile/set",
                            "=.id=${existingProf[".id"]}",
                            "=dns-name=$hsDns",
                            "=hotspot-address=$ipOnly",
                            "=login-by=$loginBy"
                        ),
                        successStatus = WizardStepStatus.UPDATED,
                        successDetail = "Profil existant mis à jour"
                    )
                } else {
                    runStep(
                        "Profil Hotspot (hsprof)",
                        listOf(
                            "/ip/hotspot/profile/add",
                            "=name=hsprof",
                            "=dns-name=$hsDns",
                            "=hotspot-address=$ipOnly",
                            "=html-directory=hotspot",
                            "=login-by=$loginBy"
                        )
                    )
                }

                val existingHotspots = client.queryMaps("/ip/hotspot/print")
                val existingHs = existingHotspots.firstOrNull { it["name"] == "hs-server" }
                    ?: existingHotspots.firstOrNull { it["interface"] == config.bridgeName }
                if (existingHs != null && !existingHs[".id"].isNullOrBlank()) {
                    val hsName = existingHs["name"] ?: "hs-server"
                    runStep(
                        "Serveur Hotspot ($hsName)",
                        listOf(
                            "/ip/hotspot/set",
                            "=.id=${existingHs[".id"]}",
                            "=interface=${config.bridgeName}",
                            "=address-pool=hs-pool",
                            "=profile=hsprof",
                            "=addresses-per-mac=${config.addressesPerMac}",
                            "=disabled=no"
                        ),
                        successStatus = WizardStepStatus.UPDATED,
                        successDetail = "Serveur Hotspot existant mis à jour"
                    )
                } else {
                    runStep(
                        "Serveur Hotspot (hs-server)",
                        listOf(
                            "/ip/hotspot/add",
                            "=name=hs-server",
                            "=interface=${config.bridgeName}",
                            "=address-pool=hs-pool",
                            "=profile=hsprof",
                            "=addresses-per-mac=${config.addressesPerMac}",
                            "=disabled=no"
                        )
                    )
                }

                // Update default Hotspot user profile (shared-users & rate-limit)
                val hsUserProfiles = client.queryMaps("/ip/hotspot/user/profile/print")
                val defUserProf = hsUserProfiles.firstOrNull { it["default"] == "true" || it["name"] == "default" }
                if (defUserProf != null && !defUserProf[".id"].isNullOrBlank()) {
                    val upWords = mutableListOf(
                        "/ip/hotspot/user/profile/set",
                        "=.id=${defUserProf[".id"]}",
                        "=shared-users=${config.sharedUsers.ifBlank { "1" }}"
                    )
                    if (config.rateLimit.isNotBlank()) {
                        upWords.add("=rate-limit=${config.rateLimit.trim()}")
                    }
                    runStep(
                        "Profil utilisateur Hotspot (default)",
                        upWords,
                        successStatus = WizardStepStatus.UPDATED,
                        successDetail = "Partage & débit mis à jour"
                    )
                }

                if (config.initialUser.isNotBlank()) {
                    val existingHsUsers = client.queryMaps("/ip/hotspot/user/print")
                    val existingU = existingHsUsers.firstOrNull { it["name"] == config.initialUser }
                    val targetProfile = config.initialUserProfile.ifBlank { "default" }
                    if (existingU != null && !existingU[".id"].isNullOrBlank()) {
                        val uWords = mutableListOf(
                            "/ip/hotspot/user/set",
                            "=.id=${existingU[".id"]}",
                            "=password=${config.initialPass}",
                            "=profile=$targetProfile",
                            "=comment=Utilisateur initial Wizard"
                        )
                        if (config.initialUserUptime.isNotBlank() && config.initialUserUptime != "0") {
                            uWords.add("=limit-uptime=${config.initialUserUptime.trim()}")
                        }
                        runStep(
                            "1er utilisateur Hotspot (${config.initialUser})",
                            uWords,
                            successStatus = WizardStepStatus.UPDATED,
                            successDetail = "Déjà existant — mot de passe mis à jour"
                        )
                    } else {
                        val uWords = mutableListOf(
                            "/ip/hotspot/user/add",
                            "=name=${config.initialUser}",
                            "=password=${config.initialPass}",
                            "=profile=$targetProfile",
                            "=comment=Utilisateur initial Wizard"
                        )
                        if (config.initialUserUptime.isNotBlank() && config.initialUserUptime != "0") {
                            uWords.add("=limit-uptime=${config.initialUserUptime.trim()}")
                        }
                        runStep("1er utilisateur Hotspot (${config.initialUser})", uWords)
                    }
                }
            }

            // 8. VPNs (idempotent)
            if (config.enableWireguard && isV7) {
                val wgName = config.wireguardName.ifBlank { "wg-afro" }
                val existingWg = client.queryMaps("/interface/wireguard/print")
                val sameWg = existingWg.firstOrNull { it["name"] == wgName }
                if (sameWg != null) {
                    emitLog("Interface WireGuard ($wgName)", WizardStepStatus.SKIPPED, "Déjà existante")
                } else {
                    runStep(
                        "Interface WireGuard ($wgName)",
                        listOf(
                            "/interface/wireguard/add",
                            "=name=$wgName",
                            "=listen-port=${config.wireguardPort.ifBlank { "13231" }}",
                            "=mtu=1420"
                        )
                    )
                }
                if (config.wireguardAddress.isNotBlank()) {
                    val wgAddrs = client.queryMaps("/ip/address/print")
                    val sameWgIp = wgAddrs.firstOrNull {
                        it["address"] == config.wireguardAddress || it["interface"] == wgName
                    }
                    if (sameWgIp != null && sameWgIp["address"] == config.wireguardAddress) {
                        emitLog("IP WireGuard (${config.wireguardAddress})", WizardStepStatus.SKIPPED, "Déjà configurée")
                    } else {
                        runStep(
                            "IP WireGuard (${config.wireguardAddress})",
                            listOf("/ip/address/add", "=address=${config.wireguardAddress}", "=interface=$wgName")
                        )
                    }
                }
            }

            if (config.enableL2tp && config.l2tpMode == L2tpMode.CLIENT && config.l2tpConnectTo.isNotBlank()) {
                val existingL2tp = client.queryMaps("/interface/l2tp-client/print")
                    .firstOrNull { it["name"] == "l2tp-afro" }
                val cmd = mutableListOf<String>()
                if (existingL2tp != null && !existingL2tp[".id"].isNullOrBlank()) {
                    cmd.add("/interface/l2tp-client/set")
                    cmd.add("=.id=${existingL2tp[".id"]}")
                } else {
                    cmd.add("/interface/l2tp-client/add")
                    cmd.add("=name=l2tp-afro")
                }
                cmd.add("=connect-to=${config.l2tpConnectTo}")
                cmd.add("=user=${config.l2tpUser}")
                cmd.add("=password=${config.l2tpPassword}")
                cmd.add("=disabled=no")
                if (config.l2tpIpsecSecret.isNotBlank()) {
                    cmd.add("=use-ipsec=yes")
                    cmd.add("=ipsec-secret=${config.l2tpIpsecSecret}")
                } else {
                    cmd.add("=use-ipsec=no")
                }
                runStep(
                    "Client L2TP/IPsec",
                    cmd,
                    successStatus = if (existingL2tp != null) WizardStepStatus.UPDATED else WizardStepStatus.APPLIED
                )
            }

            if (config.enableZeroTier && config.zeroTierId.isNotBlank() && isV7) {
                val ztNet = config.zeroTierId.trim()
                val existingZt = client.queryMaps("/zerotier/interface/print")
                if (existingZt.any { it["name"] == "zt-afro" || it["network"] == ztNet }) {
                    emitLog("Interface ZeroTier", WizardStepStatus.SKIPPED, "Déjà configurée")
                } else {
                    runStep(
                        "Interface ZeroTier",
                        listOf(
                            "/zerotier/interface/add",
                            "=network=$ztNet",
                            "=name=zt-afro",
                            "=instance=zt1",
                            "=disabled=no"
                        )
                    )
                }
            }

            // 9. NAT & FastTrack bypass (idempotent)
            val existingNat = client.queryMaps("/ip/firewall/nat/print")
            val hasMasq = existingNat.any {
                it["chain"] == "srcnat" && it["action"] == "masquerade" && it["out-interface"] == config.wanPort
            }
            if (hasMasq) {
                emitLog(
                    "NAT Masquerade (${config.wanPort})",
                    WizardStepStatus.SKIPPED,
                    "Déjà configuré sur ${config.wanPort}"
                )
            } else {
                runStep(
                    "NAT Masquerade (${config.wanPort})",
                    listOf(
                        "/ip/firewall/nat/add",
                        "=chain=srcnat",
                        "=out-interface=${config.wanPort}",
                        "=action=masquerade",
                        "=comment=Masquerade Internet"
                    )
                )
            }

            if (config.fasttrackBypass && config.enableHotspot) {
                val existingMangle = client.queryMaps("/ip/firewall/mangle/print")
                val hasBypass = existingMangle.any {
                    it["new-connection-mark"] == "hotspot-bypass" ||
                        (it["comment"]?.contains("Bypass FastTrack", ignoreCase = true) == true)
                }
                if (hasBypass) {
                    emitLog("Bypass FastTrack Hotspot", WizardStepStatus.SKIPPED, "Déjà configuré")
                } else {
                    runStep(
                        "Bypass FastTrack Hotspot",
                        listOf(
                            "/ip/firewall/mangle/add",
                            "=chain=prerouting",
                            "=in-interface=${config.bridgeName}",
                            "=action=mark-connection",
                            "=new-connection-mark=hotspot-bypass",
                            "=passthrough=yes",
                            "=comment=Bypass FastTrack Hotspot"
                        )
                    )
                }
            }

            // 10. Optional new admin password last so we don't lock out our session
            if (config.newAdminPass.isNotEmpty()) {
                val adminUser = client.queryMaps("/user/print").firstOrNull { it["name"] == config.user }
                val adminId = adminUser?.get(".id")
                runStep(
                    "Changement mot de passe admin",
                    listOf(
                        "/user/set",
                        if (!adminId.isNullOrBlank()) "=.id=$adminId" else "=numbers=${config.user}",
                        "=password=${config.newAdminPass}"
                    ),
                    successStatus = WizardStepStatus.UPDATED,
                    successDetail = "Mot de passe modifié"
                )
            }
        } catch (e: Exception) {
            emitLog("Erreur inattendue", WizardStepStatus.FAILED, e.message ?: "Échec")
        } finally {
            client.close()
        }
        allOk
    }

    fun generateHotspotPortalZip(c: WizardConfig): ByteArray {
        val out = ByteArrayOutputStream()
        ZipOutputStream(out).use { zip ->
            zip.putNextEntry(ZipEntry("login.html"))
            zip.write(buildLoginHtml(c).toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("alogin.html"))
            zip.write(buildAloginHtml(c).toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("status.html"))
            zip.write(buildStatusHtml(c).toByteArray(Charsets.UTF_8))
            zip.closeEntry()

            zip.putNextEntry(ZipEntry("style.css"))
            zip.write(buildStyleCss().toByteArray(Charsets.UTF_8))
            zip.closeEntry()
        }
        return out.toByteArray()
    }

    private fun buildLoginHtml(c: WizardConfig): String {
        val plansHtml = c.tariffPlans.lines().filter { it.isNotBlank() }.joinToString("\n") { line ->
            val parts = line.split("=")
            val dur = htmlEsc(parts[0].trim())
            val price = htmlEsc(parts.getOrNull(1)?.trim() ?: "")
            """<div class="plan-card"><span>$dur</span><strong>$price</strong></div>"""
        }

        return """<!DOCTYPE html>
<html lang="fr">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <title>${htmlEsc(c.hotspotName)}</title>
    <link rel="stylesheet" href="style.css">
</head>
<body>
    <div class="container">
        <div class="card">
            <div class="logo">
                <div class="badge">WIFI</div>
                <h1>${htmlEsc(c.hotspotName)}</h1>
                <p class="slogan">${htmlEsc(c.slogan)}</p>
            </div>

            <form name="login" action="${"$"}(link-login-only)" method="post">
                <input type="hidden" name="dst" value="${"$"}(link-orig)">
                <input type="hidden" name="popup" value="true">

                ${if (c.loginTicket) """
                <div class="input-group">
                    <label for="username">Code du Ticket :</label>
                    <input type="text" id="username" name="username" placeholder="Entrez le code" required autocomplete="off">
                </div>
                """ else ""}

                ${if (c.loginUserPass) """
                <div class="input-group">
                    <label for="password">Mot de passe (si demandé) :</label>
                    <input type="password" id="password" name="password" placeholder="Mot de passe">
                </div>
                """ else ""}

                <button type="submit" class="btn">Se connecter</button>
            </form>

            <div class="plans-section">
                <h3>Nos Forfaits Disponibles</h3>
                <div class="plans-grid">
                    $plansHtml
                </div>
            </div>

            <div class="footer">
                ${if (c.ownerName.isNotEmpty()) "<p>Gérant : <strong>${htmlEsc(c.ownerName)}</strong></p>" else ""}
                ${if (c.ownerPhone.isNotEmpty()) "<p>Assistance : <strong>${htmlEsc(c.ownerPhone)}</strong></p>" else ""}
                <p class="copy">Propulsé par AfroWebServ · AESOLTEC</p>
            </div>
        </div>
    </div>
</body>
</html>"""
    }

    private fun buildAloginHtml(c: WizardConfig): String {
        return """<!DOCTYPE html>
<html lang="fr">
<head>
    <meta charset="UTF-8">
    <meta http-equiv="refresh" content="2; url=${"$"}(link-status)">
    <title>Connexion réussie</title>
    <link rel="stylesheet" href="style.css">
</head>
<body>
    <div class="container">
        <div class="card success">
            <h2>✓ Connexion réussie !</h2>
            <p>Bienvenue sur <strong>${htmlEsc(c.hotspotName)}</strong></p>
            <p>Redirection en cours vers Internet…</p>
            <a href="${"$"}(link-status)" class="btn">Accéder maintenant</a>
        </div>
    </div>
</body>
</html>"""
    }

    private fun buildStatusHtml(c: WizardConfig): String {
        return """<!DOCTYPE html>
<html lang="fr">
<head>
    <meta charset="UTF-8">
    <title>État de connexion - ${htmlEsc(c.hotspotName)}</title>
    <link rel="stylesheet" href="style.css">
</head>
<body>
    <div class="container">
        <div class="card">
            <h2>Statut de votre connexion</h2>
            <div class="status-table">
                <div class="row"><span>IP :</span><strong>${"$"}(ip)</strong></div>
                <div class="row"><span>MAC :</span><strong>${"$"}(mac)</strong></div>
                <div class="row"><span>Temps connecté :</span><strong>${"$"}(uptime)</strong></div>
                <div class="row"><span>Données reçues :</span><strong>${"$"}(bytes-in-nice)</strong></div>
                <div class="row"><span>Données envoyées :</span><strong>${"$"}(bytes-out-nice)</strong></div>
            </div>
            <form action="${"$"}(link-logout)" method="post">
                <button type="submit" class="btn danger">Se déconnecter</button>
            </form>
        </div>
    </div>
</body>
</html>"""
    }

    private fun buildStyleCss(): String {
        return """* { box-sizing: border-box; margin: 0; padding: 0; font-family: -apple-system, BlinkMacSystemFont, 'Segoe UI', Roboto, sans-serif; }
body { background: #f4f8f6; color: #16352a; display: flex; align-items: center; justify-content: center; min-height: 100vh; padding: 16px; }
.container { width: 100%; max-width: 440px; }
.card { background: #ffffff; border-radius: 24px; padding: 28px 24px; box-shadow: 0 10px 25px rgba(11, 110, 79, 0.1); border: 1px solid #dfe9e4; }
.logo { text-align: center; margin-bottom: 24px; }
.badge { display: inline-block; background: #0B6E4F; color: #ffffff; font-weight: bold; font-size: 14px; padding: 6px 16px; border-radius: 20px; margin-bottom: 12px; }
h1 { font-size: 24px; color: #0B6E4F; font-weight: 800; }
.slogan { font-size: 13px; color: #5b6f66; margin-top: 4px; }
.input-group { margin-bottom: 16px; }
label { display: block; font-size: 13px; font-weight: 600; color: #16352a; margin-bottom: 6px; }
input { width: 100%; padding: 14px 16px; border: 2px solid #dfe9e4; border-radius: 14px; font-size: 16px; outline: none; transition: 0.2s; }
input:focus { border-color: #0B6E4F; }
.btn { display: block; width: 100%; padding: 15px; background: #0B6E4F; color: #ffffff; border: none; border-radius: 14px; font-size: 16px; font-weight: bold; cursor: pointer; text-align: center; text-decoration: none; margin-top: 10px; }
.btn:hover { background: #095940; }
.btn.danger { background: #c62828; }
.plans-section { margin-top: 24px; border-top: 1px dashed #dfe9e4; padding-top: 18px; }
.plans-section h3 { font-size: 15px; color: #0B6E4F; margin-bottom: 12px; }
.plans-grid { display: flex; flex-direction: column; gap: 8px; }
.plan-card { display: flex; justify-content: space-between; align-items: center; background: #f4f8f6; padding: 12px 16px; border-radius: 12px; font-size: 14px; border: 1px solid #dfe9e4; }
.plan-card strong { color: #0B6E4F; font-size: 15px; }
.status-table { margin: 18px 0; background: #f4f8f6; padding: 14px; border-radius: 14px; }
.status-table .row { display: flex; justify-content: space-between; padding: 6px 0; font-size: 14px; border-bottom: 1px solid #e1ebe6; }
.status-table .row:last-child { border-bottom: none; }
.footer { text-align: center; margin-top: 24px; font-size: 12px; color: #5b6f66; line-height: 1.6; }
.footer strong { color: #16352a; }
.copy { margin-top: 8px; font-size: 11px; color: #8fa098; }
"""
    }
}
