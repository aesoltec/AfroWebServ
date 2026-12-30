package com.aesoltec.afrowebserv.data.network

import java.util.Locale

/**
 * Rich taxonomy of network equipment discovered on a LAN/WLAN subnet.
 * Drives distinct colors, logos/icons, and DHCP risk highlighting across
 * the virtual topology map and device scanner list.
 */
enum class NetworkDeviceType(
    val label: String,
    val shortLabel: String
) {
    ROGUE_DHCP("DHCP Rogue / Illégal", "ROGUE"),
    DHCP_CAPABLE("Peut diffuser DHCP", "DHCP?"),
    ROUTER_GATEWAY("Routeur / Passerelle", "Routeur"),
    ACCESS_POINT("Point d'accès / Antenne", "AP Wi-Fi"),
    SWITCH("Switch / PoE", "Switch"),
    SERVER_NAS("Serveur / NAS", "Serveur"),
    CAMERA_IOT("Caméra IP / IoT", "Cam/IoT"),
    PRINTER("Imprimante / Scanner", "Impr."),
    VOIP_PHONE("Téléphone VoIP / SIP", "VoIP"),
    COMPUTER_PC("Ordinateur / Poste", "PC"),
    PHONE_TABLET("Smartphone / Tablette", "Mobile"),
    UNKNOWN("Équipement réseau", "Hôte")
}

/**
 * DHCP authority status for each host on the subnet.
 * - AUTHORIZED: confirmed primary/whitelisted DHCP server (Green)
 * - CAPABLE_IDLE: router/box/AP/DNS capable of broadcasting DHCP (Orange)
 * - ROGUE_UNAUTHORIZED: different/unauthorized/illegal DHCP server detected (Red)
 * - NONE: normal DHCP client or static host
 */
enum class DhcpStatus(
    val label: String,
    val badgeText: String
) {
    NONE("Client", ""),
    AUTHORIZED("DHCP Autorisé", "DHCP OK"),
    CAPABLE_IDLE("DHCP possible (à vérifier)", "DHCP?"),
    ROGUE_UNAUTHORIZED("DHCP Non Autorisé / Rogue", "ROGUE DHCP")
}

/**
 * Deterministic device classification and DHCP risk analysis.
 */
object DeviceTaxonomy {

    private val routerOrDhcpBrands = listOf(
        "mikrotik", "routerboard", "tp-link", "tplink", "tenda", "d-link", "dlink",
        "netgear", "linksys", "cudy", "wavlink", "comfast", "asus", "zyxel",
        "draytek", "cisco", "fortinet", "pfsense", "opnsense", "openwrt", "dd-wrt",
        "livebox", "freebox", "bbox", "sfr", "orange", "zte", "huawei", "nokia",
        "sagemcom", "technicolor", "fiberhome", "alcatel", "mercury", "mercusys",
        "totolink", "gl.inet", "keenetic", "ruijie", "reyee", "aruba", "peplink"
    )

    private val apAndAntennaKeywords = listOf(
        "ubiquiti", "ubnt", "unifi", "airos", "airmax", "nanostation", "powerbeam",
        "litebeam", "rocket", "cambium", "epmp", "mimosa", "eap", "omada",
        "cap", "wap", "wac", "engenius", "ruckus", "access point",
        "repeater", "répéteur", "extender", "mesh", "decos", "deco"
    )

    private val switchKeywords = listOf(
        "switch", "catalyst", "procurve", "powerconnect", "edgeswitch", "usw-",
        "crs", "css", "managed switch", "poe switch", "smart switch", "sg3", "gs1"
    )

    private val cameraKeywords = listOf(
        "hikvision", "dahua", "ezviz", "imou", "reolink", "axis", "hanwha",
        "uniview", "foscam", "amcrest", "nvr", "dvr", "ipcam", "camera", "caméra",
        "rtsp", "onvif", "tuya", "esp", "espressif", "shelly", "sonoff"
    )

    private val printerKeywords = listOf(
        "canon", "epson", "brother", "lexmark", "xerox", "ricoh", "kyocera",
        "hp laser", "officejet", "deskjet", "printer", "imprimante", "mfp", "pantum"
    )

    private val voipKeywords = listOf(
        "grandstream", "yealink", "polycom", "snom", "fanvil", "sip", "voip",
        "asterisk", "freepbx", "issabel", "3cx"
    )

    private val serverKeywords = listOf(
        "synology", "qnap", "truenas", "freenas", "proxmox", "vmware", "esxi",
        "ubuntu", "debian", "centos", "redhat", "server", "serveur", "nas",
        "raspberry", "dell", "supermicro", "apache", "nginx", "docker", "linux"
    )

    private val phoneKeywords = listOf(
        "iphone", "ipad", "android", "samsung", "xiaomi", "redmi", "poco", "oppo",
        "vivo", "realme", "tecno", "infinix", "itel", "oneplus", "pixel", "honor",
        "motorola", "phone", "tablet"
    )

    private val pcKeywords = listOf(
        "windows", "desktop-", "laptop-", "macbook", "imac", "pc-", "workstation",
        "thinkpad", "latitude", "inspiron", "pavilion", "elitebook", "lenovo", "acer",
        "msi", "gigabyte", "apple", "macos"
    )

    private val shortBoundaryRegexCache = mutableMapOf<String, Regex>()

    private fun containsKeyword(text: String, keyword: String): Boolean {
        val k = keyword.lowercase(Locale.ROOT)
        return if (k.length <= 4 && k.all { it.isLetterOrDigit() }) {
            val regex = synchronized(shortBoundaryRegexCache) {
                shortBoundaryRegexCache.getOrPut(k) { Regex("""\b${Regex.escape(k)}\b""") }
            }
            regex.containsMatchIn(text)
        } else {
            text.contains(k)
        }
    }

    /**
     * Evaluates whether a host has DHCP-broadcasting capability based on
     * ports, UPnP IGD advertisements, web banners, vendor OUI, and TTL.
     */
    fun isDhcpCapableHint(host: ScannedHost): String? {
        val text = "${host.name} ${host.vendor} ${host.web} ${host.upnp} ${host.os} ${host.mndpInfo}"
            .lowercase(Locale.ROOT)
        val reasons = mutableListOf<String>()

        if (host.ports.contains(67) || host.ports.contains(68)) {
            reasons.add("Port DHCP 67/68 exposé")
        }
        if (text.contains("internetgatewaydevice") || text.contains("wanconnectiondevice") || containsKeyword(text, "igd")) {
            reasons.add("UPnP passerelle (IGD)")
        }
        if (host.ports.contains(53) && (host.ports.contains(80) || host.ports.contains(443) || host.ports.contains(8080))) {
            reasons.add("DNS :53 + Admin Web")
        }
        if (text.contains("dhcp") || text.contains("dnsmasq") || text.contains("openwrt") || text.contains("dd-wrt")) {
            reasons.add("Service DHCP/dnsmasq détecté")
        }
        if (host.isMikroTik || host.ports.contains(8291) || host.ports.contains(8728)) {
            reasons.add("Routeur MikroTik (RouterOS)")
        }
        val matchedBrand = routerOrDhcpBrands.firstOrNull { containsKeyword(text, it) }
        if (matchedBrand != null && reasons.isEmpty() && (host.hasWeb || host.ports.contains(53) || host.ports.contains(22) || host.ports.contains(23))) {
            reasons.add("Équipement routeur/box (${matchedBrand.uppercase(Locale.ROOT)})")
        }
        if (host.ip.endsWith(".1") || host.ip.endsWith(".254")) {
            if (reasons.isEmpty() && (host.hasWeb || host.ports.contains(53))) {
                reasons.add("IP typique passerelle/box")
            }
        }
        if (containsKeyword(text, "router") || containsKeyword(text, "routeur") || containsKeyword(text, "gateway") || containsKeyword(text, "box")) {
            if (reasons.isEmpty()) reasons.add("Signature routeur/box")
        }
        return if (reasons.isEmpty()) null else reasons.distinct().take(2).joinToString(" · ")
    }

    /**
     * Classifies a [ScannedHost] into its DHCP status + visual [NetworkDeviceType].
     *
     * Rules strictly matching field requirements:
     * 1. Manual technician override (whitelist or rogue flag) takes absolute priority.
     * 2. Active confirmed DHCP server NOT in authorized set -> ROGUE_UNAUTHORIZED (RED).
     * 3. Active DHCP server matching authorized set / primary Wi-Fi DHCP -> AUTHORIZED (GREEN).
     * 4. Other device capable of broadcasting DHCP (box/router/AP/DNS/IGD) -> CAPABLE_IDLE (ORANGE).
     * 5. Otherwise standard device type classification with distinct icon & color.
     */
    fun classifyHost(
        host: ScannedHost,
        authorizedDhcpIps: Set<String>,
        confirmedActiveDhcpServers: Map<String, String>,
        gatewayIp: String?,
        manualRogueIps: Set<String> = emptySet(),
        manualAuthorizedIps: Set<String> = emptySet()
    ): Triple<NetworkDeviceType, DhcpStatus, String> {
        val text = "${host.name} ${host.vendor} ${host.web} ${host.upnp} ${host.os} ${host.mndpInfo}"
            .lowercase(Locale.ROOT)
        val isGateway = !gatewayIp.isNullOrBlank() && host.ip == gatewayIp
        val allAuthorized = authorizedDhcpIps + manualAuthorizedIps
        val isAuthorized = allAuthorized.contains(host.ip)
        val confirmedReason = confirmedActiveDhcpServers[host.ip]
        val capableReason = isDhcpCapableHint(host)

        // Determine DHCP status
        val (dhcpStatus, dhcpNote) = when {
            manualRogueIps.contains(host.ip) ->
                DhcpStatus.ROGUE_UNAUTHORIZED to (confirmedReason ?: "Marqué manuellement comme DHCP non autorisé")
            manualAuthorizedIps.contains(host.ip) ->
                DhcpStatus.AUTHORIZED to "Autorisé manuellement par le technicien"
            confirmedReason != null && !isAuthorized ->
                DhcpStatus.ROGUE_UNAUTHORIZED to "OFFRE DHCP ILLÉGALE : $confirmedReason"
            isAuthorized ->
                DhcpStatus.AUTHORIZED to (confirmedReason ?: if (isGateway) "Serveur DHCP principal (Passerelle active)" else "Serveur DHCP autorisé")
            capableReason != null ->
                DhcpStatus.CAPABLE_IDLE to capableReason
            else ->
                DhcpStatus.NONE to ""
        }

        // Visual type prioritizes Rogue (RED) and DHCP-capable (ORANGE) for immediate spotting on the map
        val type = when {
            dhcpStatus == DhcpStatus.ROGUE_UNAUTHORIZED -> NetworkDeviceType.ROGUE_DHCP
            dhcpStatus == DhcpStatus.AUTHORIZED -> NetworkDeviceType.ROUTER_GATEWAY
            dhcpStatus == DhcpStatus.CAPABLE_IDLE -> NetworkDeviceType.DHCP_CAPABLE
            isGateway -> NetworkDeviceType.ROUTER_GATEWAY
            switchKeywords.any { containsKeyword(text, it) } -> NetworkDeviceType.SWITCH
            host.ports.contains(554) || cameraKeywords.any { containsKeyword(text, it) } -> NetworkDeviceType.CAMERA_IOT
            host.ports.contains(9100) || host.ports.contains(631) || printerKeywords.any { containsKeyword(text, it) } -> NetworkDeviceType.PRINTER
            host.ports.contains(5060) || voipKeywords.any { containsKeyword(text, it) } -> NetworkDeviceType.VOIP_PHONE
            apAndAntennaKeywords.any { containsKeyword(text, it) } -> NetworkDeviceType.ACCESS_POINT
            host.ports.contains(3306) || host.ports.contains(5432) || host.ports.contains(6379) || serverKeywords.any { containsKeyword(text, it) } -> NetworkDeviceType.SERVER_NAS
            host.ports.contains(62078) || host.ports.contains(5555) || phoneKeywords.any { containsKeyword(text, it) } -> NetworkDeviceType.PHONE_TABLET
            host.ports.contains(445) || host.ports.contains(3389) || host.ports.contains(139) || host.ports.contains(5900) || pcKeywords.any { containsKeyword(text, it) } -> NetworkDeviceType.COMPUTER_PC
            host.isMikroTik -> NetworkDeviceType.ROUTER_GATEWAY
            host.ttl in 65..128 -> NetworkDeviceType.COMPUTER_PC
            else -> NetworkDeviceType.UNKNOWN
        }

        return Triple(type, dhcpStatus, dhcpNote)
    }
}
