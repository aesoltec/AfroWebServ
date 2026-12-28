package com.example.network

data class RouterDiagnostic(
    val identity: String = "",
    val boardName: String = "",
    val version: String = "",
    val architecture: String = "",
    val cpuLoad: String = "",
    val freeMemoryBytes: Long = 0L,
    val totalMemoryBytes: Long = 0L,
    val uptime: String = "",
    val interfaces: List<RouterInterface> = emptyList(),
    val wirelessInterfaces: List<String> = emptyList(),
    val hasZeroTierPackage: Boolean = false,
    val deviceModeSummary: String = "Non vérifié",
    val schedulerAllowed: Boolean = true,
    val hotspotAllowed: Boolean = true,
    val deviceModeRaw: Map<String, String> = emptyMap(),
) {
    val isRouterOs710OrNewer: Boolean
        get() {
            val cleaned = version.substringBefore(" ")
            val parts = cleaned.split(".")
            val major = parts.getOrNull(0)?.toIntOrNull() ?: return false
            val minor = parts.getOrNull(1)?.toIntOrNull() ?: 0
            return major > 7 || (major == 7 && minor >= 10)
        }

    fun deviceModeBlockerMessage(requiresHotspot: Boolean): String? {
        val blocked = buildList {
            if (!schedulerAllowed) add("Planificateur (scheduler)")
            if (requiresHotspot && !hotspotAllowed) add("Hotspot")
        }
        if (blocked.isEmpty()) return null
        return "RouterOS bloque ${blocked.joinToString(" et ")} dans le Device Mode (${deviceModeSummary}). " +
            "Activez le mode avancé, confirmez physiquement le changement par coupure/rétablissement de l’alimentation " +
            "(ou bouton Mode/Reset) dans les 5 minutes, puis relancez le diagnostic et l’application."
    }
}

data class RouterInterface(
    val name: String,
    val type: String,
    val macAddress: String = "",
    val running: Boolean = false,
    val disabled: Boolean = false,
    val rxBytes: Long = 0L,
    val txBytes: Long = 0L,
)

data class DhcpLease(
    val id: String,
    val address: String,
    val macAddress: String,
    val hostName: String,
    val server: String,
    val status: String,
    val expiresAfter: String,
    val dynamic: Boolean,
    val comment: String = "",
)

data class HotspotUser(
    val id: String,
    val name: String,
    val password: String,
    val profile: String,
    val uptime: String,
    val limitUptime: String,
    val bytesIn: Long,
    val bytesOut: Long,
    val comment: String,
    val disabled: Boolean,
)

data class HotspotActive(
    val id: String,
    val user: String,
    val address: String,
    val macAddress: String,
    val uptime: String,
    val bytesIn: Long,
    val bytesOut: Long,
)

data class PppActiveSession(
    val id: String,
    val name: String,
    val service: String,
    val callerId: String,
    val address: String,
    val uptime: String,
    val encoding: String = "",
    val sessionId: String = "",
    val interfaceName: String = "",
    val bytesIn: Long = 0L,
    val bytesOut: Long = 0L,
    val limitBytesIn: Long = 0L,
    val limitBytesOut: Long = 0L,
) {
    val totalBytes: Long get() = bytesIn + bytesOut
}

data class PppSecret(
    val id: String,
    val name: String,
    val password: String,
    val profile: String,
    val service: String,
    val remoteAddress: String,
    val comment: String,
    val disabled: Boolean,
    val expireDate: String = "",
    val phone: String = "",
    val autoExpire: Boolean = false,
    val isActive: Boolean = false,
    val isExpired: Boolean = false,
    val expiresSoon: Boolean = false,
    val quotaGb: Double = 0.0,
    val limitBytesOut: Long = 0L,
    val lastLoggedOut: String = "",
    val lastCallerId: String = "",
) {
    val quotaBytes: Long get() = (quotaGb * 1024.0 * 1024.0 * 1024.0).toLong()
}

data class PppProfile(
    val id: String,
    val name: String,
    val localAddress: String,
    val remoteAddress: String,
    val rateLimit: String,
    val onlyOne: String,
)

data class PppoeServer(
    val id: String,
    val serviceName: String,
    val iface: String,
    val defaultProfile: String,
    val disabled: Boolean,
)

data class AuditCheck(
    val label: String,
    val ok: Boolean,
    val detail: String,
    val isWarning: Boolean = false,
)

data class SetupConfig(
    val routerHost: String = "192.168.88.1",
    val routerPort: Int = 8728,
    val routerUser: String = "admin",
    val routerPassword: String = "",
    val wipeExistingConfig: Boolean = false, // Never wipe without explicit consent
    val createBackupFirst: Boolean = true,
    val hostname: String = "AESOLTEC-GW",
    val wanInterface: String = "ether1",
    val bridgeName: String = "bridge1",
    val lanPorts: List<String> = listOf("ether2", "ether3", "ether4", "ether5"),
    val wifiPorts: List<String> = emptyList(),
    val wifiSsid: String = "AESOLTEC Wi-Fi Zone",
    val wifiWpa2Password: String = "", // Optional; open Wi-Fi is standard for ticket hotspots
    val gatewayIp: String = "10.10.10.1",
    val subnetMaskBits: Int = 24,
    val dnsPrimary: String = "10.10.10.1",
    val dnsSecondary: String = "8.8.8.8",
    val timezone: String = "GMT+00:00",
    val enableNtpClientAndServer: Boolean = true,
    // Hotspot
    val enableHotspot: Boolean = true,
    val hotspotDnsName: String = "wifi.zone",
    val addressesPerMac: Int = 2,
    val loginByHttpPap: Boolean = true,
    val loginByHttpChap: Boolean = true,
    val loginByCookie: Boolean = true,
    val loginByMac: Boolean = false,
    val loginByMacCookie: Boolean = true,
    val loginByHttps: Boolean = false,
    val firstHotspotUser: String = "client1",
    val firstHotspotPassword: String = "client1",
    val enableAntiShareTtl: Boolean = true,
    val hotspotDefaultRateLimit: String = "5M/5M",
    val hotspotSharedUsers: Int = 1,
    val walledGardenHosts: String = "",
    val enableDailyReboot: Boolean = false,
    // PPPoE
    val enablePppoe: Boolean = true,
    val pppoeServiceName: String = "AESOLTEC-PPPoE",
    val pppoePoolStart: String = "10.20.20.10",
    val pppoePoolEnd: String = "10.20.20.250",
    val pppoeGateway: String = "10.20.20.1",
    val pppoeRateLimit: String = "10M/10M",
    val enablePppAutoExpireScheduler: Boolean = true,
    // Advanced / VPN
    val enableRadius: Boolean = false,
    val radiusAddress: String = "",
    val radiusSecret: String = "",
    val enableZeroTier: Boolean = false,
    val zeroTierNetworkId: String = "",
    val enableL2tp: Boolean = false,
    val l2tpServerHost: String = "",
    val l2tpUser: String = "",
    val l2tpPassword: String = "",
    val hardenServices: Boolean = true,
)

enum class DiscoveryMode(val label: String) {
    IP_SCAN("IP"),
    PING("Ping"),
    MNDP("MNDP"),
    API("API"),
    ROMON("RoMON"),
}

data class PingSample(
    val seq: Int,
    val host: String,
    val success: Boolean,
    val latencyMs: Int?,
    val method: String,
    val detail: String = "",
)

data class ScannedHost(
    val ip: String,
    val pingOk: Boolean,
    val latencyMs: Int?,
    val openPorts: List<Int>,
    val hostname: String = "",
    val macAddress: String = "",
    val vendor: String = "Inconnu",
    val vendorHintSource: String = "",
    val osGuess: String = "",
    val mikrotikIdentity: String = "",
    val mikrotikVersion: String = "",
    val mikrotikBoard: String = "",
    val httpTitle: String = "",
    val isMikroTik: Boolean = false,
)
