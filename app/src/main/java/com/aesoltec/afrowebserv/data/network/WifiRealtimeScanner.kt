package com.aesoltec.afrowebserv.data.network

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.net.wifi.ScanResult
import android.net.wifi.WifiManager
import android.os.Build
import androidx.core.content.ContextCompat
import java.util.Locale

enum class WifiBand(val label: String) {
    ALL("Toutes"),
    BAND_24("2.4 GHz"),
    BAND_5("5 GHz"),
    BAND_6("6 GHz")
}

data class ConnectedWifiInfo(
    val isConnected: Boolean = false,
    val ssid: String = "",
    val bssid: String = "",
    val rssiDbm: Int = -100,
    val signalPercent: Int = 0,
    val signalLevel: Int = 0, // 0..4
    val frequencyMhz: Int = 0,
    val channel: Int = 0,
    val band: String = "",
    val linkSpeedMbps: Int = 0,
    val rxLinkSpeedMbps: Int? = null,
    val txLinkSpeedMbps: Int? = null,
    val localIp: String = "",
    val gatewayIp: String = "",
    val dhcpServerIp: String = "",
    val dnsServers: List<String> = emptyList(),
    val leaseDurationSec: Int = 0
)

data class WifiAccessPointItem(
    val bssid: String,
    val ssid: String,
    val isHidden: Boolean,
    val rssiDbm: Int,
    val signalPercent: Int,
    val signalLevel: Int, // 0..4
    val frequencyMhz: Int,
    val channel: Int,
    val band: WifiBand,
    val channelWidthMhz: Int,
    val security: String,
    val isOpen: Boolean,
    val isConnected: Boolean,
    val vendorHint: String = "",
    val isDuplicateSsidWarning: Boolean = false
)

data class WifiScanSnapshot(
    val connected: ConnectedWifiInfo = ConnectedWifiInfo(),
    val accessPoints: List<WifiAccessPointItem> = emptyList(),
    val hasLocationPermission: Boolean = false,
    val hasNearbyPermission: Boolean = false,
    val isWifiEnabled: Boolean = false,
    val lastScanTimestampMs: Long = 0L,
    val scanThrottledOrNotice: String? = null
)

/**
 * Real-time Wi-Fi signal strength & AP scanner backed by Android WifiManager.
 * Handles Android 12/13+ permission checks gracefully without crashing or inventing fake APs.
 */
class WifiRealtimeScanner(private val context: Context) {

    private val wifiManager: WifiManager? =
        context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager

    fun hasFineLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_FINE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasCoarseLocationPermission(): Boolean {
        return ContextCompat.checkSelfPermission(
            context,
            Manifest.permission.ACCESS_COARSE_LOCATION
        ) == PackageManager.PERMISSION_GRANTED
    }

    fun hasNearbyWifiPermission(): Boolean {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.NEARBY_WIFI_DEVICES
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }
    }

    @Suppress("DEPRECATION")
    @SuppressLint("MissingPermission")
    fun readSnapshot(triggerActiveScan: Boolean = false): WifiScanSnapshot {
        val wm = wifiManager ?: return WifiScanSnapshot(
            scanThrottledOrNotice = "Service Wi-Fi indisponible sur cet appareil."
        )

        val fineOk = hasFineLocationPermission()
        val coarseOk = hasCoarseLocationPermission()
        val nearbyOk = hasNearbyWifiPermission()
        val enabled = runCatching { wm.isWifiEnabled }.getOrDefault(false)
        val dhcpCtx = DhcpRogueDetector.readActiveDhcpContext(context)

        // Read connected Wi-Fi metrics (RSSI / link speed / freq work even without fine location on most devices)
        var connected = ConnectedWifiInfo(
            localIp = dhcpCtx.localIp.orEmpty(),
            gatewayIp = dhcpCtx.gatewayIp.orEmpty(),
            dhcpServerIp = dhcpCtx.dhcpServerIp.orEmpty(),
            dnsServers = dhcpCtx.dnsServers,
            leaseDurationSec = dhcpCtx.leaseDurationSec
        )

        runCatching {
            val info = wm.connectionInfo
            if (info != null && (info.networkId != -1 || info.rssi > -126)) {
                val rawSsid = info.ssid?.removePrefix("\"")?.removeSuffix("\"").orEmpty()
                val cleanSsid = if (rawSsid == "<unknown ssid>" || rawSsid == "0x") "" else rawSsid
                val bssid = info.bssid?.takeIf { it != "02:00:00:00:00:00" }.orEmpty()
                val rssi = info.rssi.coerceIn(-105, -20)
                val freq = info.frequency
                val band = frequencyToBand(freq)
                val ch = frequencyToChannel(freq)
                val pct = rssiToPercent(rssi)
                val level = rssiToLevel(rssi)
                val rxSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.rxLinkSpeedMbps.takeIf { it > 0 }
                } else null
                val txSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    info.txLinkSpeedMbps.takeIf { it > 0 }
                } else null
                connected = connected.copy(
                    isConnected = enabled && (freq > 0 || info.linkSpeed > 0 || !dhcpCtx.localIp.isNullOrBlank()),
                    ssid = cleanSsid.ifEmpty { if (fineOk || nearbyOk) "Réseau Wi-Fi" else "SSID masqué (permission)" },
                    bssid = bssid,
                    rssiDbm = rssi,
                    signalPercent = pct,
                    signalLevel = level,
                    frequencyMhz = freq,
                    channel = ch,
                    band = band.label,
                    linkSpeedMbps = info.linkSpeed.coerceAtLeast(0),
                    rxLinkSpeedMbps = rxSpeed,
                    txLinkSpeedMbps = txSpeed
                )
            }
        }

        var notice: String? = null
        if (!enabled) {
            notice = "Activez le Wi-Fi de l'appareil pour mesurer les réseaux environnants."
        } else if (!fineOk && !coarseOk) {
            notice = "Autorisez la localisation (exigée par Android) pour afficher tous les points d'accès Wi-Fi environnants."
        }

        if (enabled && (fineOk || nearbyOk) && triggerActiveScan) {
            val started = runCatching { wm.startScan() }.getOrDefault(false)
            if (!started) {
                notice = "Scan Wi-Fi limité temporairement par Android (anti-throttle) — résultats en cache affichés."
            }
        }

        val rawResults: List<ScanResult> = if (enabled && (fineOk || coarseOk)) {
            runCatching { wm.scanResults.orEmpty() }.getOrDefault(emptyList())
        } else {
            emptyList()
        }

        val connectedBssid = connected.bssid.uppercase(Locale.ROOT)
        val connectedSsid = connected.ssid

        // Group SSIDs to detect possible rogue AP / Evil-Twin (same SSID with open vs encrypted mix)
        val securityBySsid = mutableMapOf<String, MutableSet<Boolean>>()
        rawResults.forEach { sr ->
            val name = extractSsid(sr)
            if (name.isNotBlank()) {
                val isOpen = isOpenNetwork(sr.capabilities.orEmpty())
                securityBySsid.getOrPut(name) { mutableSetOf() }.add(isOpen)
            }
        }

        val items = rawResults
            .filter { !it.BSSID.isNullOrBlank() }
            .distinctBy { it.BSSID.uppercase(Locale.ROOT) }
            .map { sr ->
                val ssid = extractSsid(sr)
                val bssid = sr.BSSID.uppercase(Locale.ROOT)
                val rssi = sr.level.coerceIn(-105, -20)
                val freq = sr.frequency
                val caps = sr.capabilities.orEmpty()
                val isOpen = isOpenNetwork(caps)
                val mixedSecurity = ssid.isNotBlank() && (securityBySsid[ssid]?.size ?: 0) > 1
                WifiAccessPointItem(
                    bssid = bssid,
                    ssid = ssid.ifBlank { "(Réseau masqué)" },
                    isHidden = ssid.isBlank(),
                    rssiDbm = rssi,
                    signalPercent = rssiToPercent(rssi),
                    signalLevel = rssiToLevel(rssi),
                    frequencyMhz = freq,
                    channel = frequencyToChannel(freq),
                    band = frequencyToBand(freq),
                    channelWidthMhz = channelWidthToMhz(sr),
                    security = formatSecurity(caps),
                    isOpen = isOpen,
                    isConnected = (connectedBssid.isNotEmpty() && bssid == connectedBssid) ||
                        (connectedBssid.isEmpty() && ssid.isNotBlank() && ssid == connectedSsid && connected.isConnected),
                    vendorHint = guessWifiBrand(ssid, bssid),
                    isDuplicateSsidWarning = mixedSecurity
                )
            }
            .sortedWith(compareByDescending<WifiAccessPointItem> { it.isConnected }.thenByDescending { it.rssiDbm })

        return WifiScanSnapshot(
            connected = connected,
            accessPoints = items,
            hasLocationPermission = fineOk || coarseOk,
            hasNearbyPermission = nearbyOk,
            isWifiEnabled = enabled,
            lastScanTimestampMs = System.currentTimeMillis(),
            scanThrottledOrNotice = notice
        )
    }

    @Suppress("DEPRECATION")
    private fun extractSsid(sr: ScanResult): String {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            sr.wifiSsid?.toString()?.removePrefix("\"")?.removeSuffix("\"").orEmpty()
        } else {
            sr.SSID.orEmpty()
        }.trim()
    }

    private fun channelWidthToMhz(sr: ScanResult): Int {
        return when (sr.channelWidth) {
            ScanResult.CHANNEL_WIDTH_40MHZ -> 40
            ScanResult.CHANNEL_WIDTH_80MHZ, ScanResult.CHANNEL_WIDTH_80MHZ_PLUS_MHZ -> 80
            ScanResult.CHANNEL_WIDTH_160MHZ -> 160
            else -> 20
        }
    }

    private fun isOpenNetwork(caps: String): Boolean {
        val c = caps.uppercase(Locale.ROOT)
        return !c.contains("WPA") && !c.contains("WEP") && !c.contains("SAE") && !c.contains("EAP") && !c.contains("OWE")
    }

    private fun formatSecurity(caps: String): String {
        val c = caps.uppercase(Locale.ROOT)
        return when {
            c.contains("SAE") && c.contains("PSK") -> "WPA2/WPA3"
            c.contains("SAE") -> "WPA3"
            c.contains("EAP") -> "Enterprise"
            c.contains("WPA2") -> "WPA2"
            c.contains("WPA") -> "WPA"
            c.contains("WEP") -> "WEP (Faible)"
            c.contains("OWE") -> "OWE"
            else -> "Ouvert"
        }
    }

    private fun guessWifiBrand(ssid: String, bssid: String): String {
        val s = ssid.lowercase(Locale.ROOT)
        return when {
            s.contains("mikrotik") || s.contains("hAP") || s.contains("sxt") -> "MikroTik"
            s.contains("unifi") || s.contains("ubiquiti") || s.contains("ubnt") -> "Ubiquiti"
            s.contains("tp-link") || s.contains("tplink") || s.contains("deco") || s.contains("omada") -> "TP-Link"
            s.contains("orange") || s.contains("livebox") || s.contains("flybox") -> "Orange"
            s.contains("mtn") -> "MTN"
            s.contains("moov") -> "Moov"
            s.contains("freebox") -> "Freebox"
            s.contains("huawei") -> "Huawei"
            s.contains("tenda") -> "Tenda"
            s.contains("dlink") || s.contains("d-link") -> "D-Link"
            s.contains("netgear") -> "Netgear"
            s.contains("starlink") -> "Starlink"
            s.contains("cudy") -> "Cudy"
            bssid.startsWith("D4:CA:6D") || bssid.startsWith("CC:2D:E0") || bssid.startsWith("48:8F:5A") ||
                bssid.startsWith("6C:3B:6B") || bssid.startsWith("B8:69:F4") || bssid.startsWith("DC:2C:6E") -> "MikroTik"
            bssid.startsWith("F0:9F:C2") || bssid.startsWith("78:8A:20") || bssid.startsWith("24:A4:3C") ||
                bssid.startsWith("80:2A:A8") || bssid.startsWith("68:D7:9A") -> "Ubiquiti"
            else -> ""
        }
    }

    companion object {
        fun rssiToPercent(rssi: Int): Int {
            return when {
                rssi >= -50 -> 100
                rssi <= -100 -> 0
                else -> 2 * (rssi + 100)
            }.coerceIn(0, 100)
        }

        fun rssiToLevel(rssi: Int): Int {
            return when {
                rssi >= -55 -> 4
                rssi >= -67 -> 3
                rssi >= -77 -> 2
                rssi >= -87 -> 1
                else -> 0
            }
        }

        fun rssiQualityLabel(rssi: Int): String = when {
            rssi >= -55 -> "Excellent"
            rssi >= -67 -> "Très bon"
            rssi >= -77 -> "Moyen"
            rssi >= -87 -> "Faible"
            else -> "Critique"
        }

        fun frequencyToBand(freqMhz: Int): WifiBand = when {
            freqMhz in 2400..2500 -> WifiBand.BAND_24
            freqMhz in 5100..5900 -> WifiBand.BAND_5
            freqMhz in 5925..7125 -> WifiBand.BAND_6
            else -> WifiBand.BAND_24
        }

        fun frequencyToChannel(freqMhz: Int): Int = when {
            freqMhz == 2484 -> 14
            freqMhz in 2412..2472 -> (freqMhz - 2407) / 5
            freqMhz in 5170..5895 -> (freqMhz - 5000) / 5
            freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
            else -> 0
        }
    }
}
