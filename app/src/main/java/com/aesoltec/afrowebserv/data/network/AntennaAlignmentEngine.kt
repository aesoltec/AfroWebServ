package com.aesoltec.afrowebserv.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

enum class SignalSourceMode(val label: String) {
    DEVICE_WIFI("Wi-Fi Appareil"),
    SNMP_CPE("SNMP / IP Universel"),
    MIKROTIK_RADIO("Radio MikroTik")
}

enum class SignalQuality(val label: String) {
    EXCELLENT("Excellent"),
    GOOD("Bon"),
    FAIR("Moyen"),
    WEAK("Faible"),
    CRITICAL("Critique")
}

data class RadioLinkReading(
    val id: String,
    val sourceMode: SignalSourceMode,
    val targetName: String,
    val macOrBssid: String,
    val interfaceName: String,
    val rssiDbm: Int,
    val txRssiDbm: Int? = null,
    val snrDb: Int? = null,
    val noiseFloorDbm: Int? = null,
    val txCcq: Int? = null,
    val rxCcq: Int? = null,
    val txRate: String = "—",
    val rxRate: String = "—",
    val frequencyMhz: Int? = null,
    val channelInfo: String = "—",
    val uptime: String = "—",
    val timestampMs: Long = System.currentTimeMillis()
) {
    val quality: SignalQuality
        get() = AntennaAlignmentEngine.classifySignal(rssiDbm)

    val normalizedStrength: Float
        get() = ((rssiDbm + 100f) / 65f).coerceIn(0f, 1f)

    val effectiveCcq: Int?
        get() = when {
            txCcq != null && rxCcq != null -> ((txCcq + rxCcq) / 2f).roundToInt()
            txCcq != null -> txCcq
            else -> rxCcq
        }
}

data class AlignmentLogEntry(
    val id: String,
    val timestampMs: Long,
    val sourceLabel: String,
    val targetName: String,
    val macOrBssid: String,
    val rssiDbm: Int,
    val peakRssiDbm: Int,
    val snrDb: Int?,
    val ccqPercent: Int?,
    val rateOrFreq: String,
    val azimuthLabel: String,
    val note: String,
    val qualityLabel: String
) {
    fun formattedTime(): String =
        SimpleDateFormat("dd/MM HH:mm:ss", Locale.getDefault()).format(Date(timestampMs))

    fun formattedIso(): String =
        SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date(timestampMs))
}

object AlignmentLogStore {
    private const val PREFS = "afro_antenna_alignment_prefs"
    private const val KEY_LOGS = "alignment_logs_json"
    private const val MAX_LOGS = 200

    fun load(context: Context): List<AlignmentLogEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LOGS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                AlignmentLogEntry(
                    id = o.optString("id", "log_$i"),
                    timestampMs = o.optLong("timestampMs", 0L),
                    sourceLabel = o.optString("sourceLabel", "Radio"),
                    targetName = o.optString("targetName", ""),
                    macOrBssid = o.optString("macOrBssid", ""),
                    rssiDbm = o.optInt("rssiDbm", -80),
                    peakRssiDbm = o.optInt("peakRssiDbm", -80),
                    snrDb = if (o.has("snrDb") && !o.isNull("snrDb")) o.optInt("snrDb") else null,
                    ccqPercent = if (o.has("ccqPercent") && !o.isNull("ccqPercent")) o.optInt("ccqPercent") else null,
                    rateOrFreq = o.optString("rateOrFreq", "—"),
                    azimuthLabel = o.optString("azimuthLabel", ""),
                    note = o.optString("note", ""),
                    qualityLabel = o.optString("qualityLabel", "Moyen")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveAll(context: Context, entries: List<AlignmentLogEntry>) {
        val arr = JSONArray()
        entries.take(MAX_LOGS).forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("timestampMs", e.timestampMs)
                put("sourceLabel", e.sourceLabel)
                put("targetName", e.targetName)
                put("macOrBssid", e.macOrBssid)
                put("rssiDbm", e.rssiDbm)
                put("peakRssiDbm", e.peakRssiDbm)
                if (e.snrDb != null) put("snrDb", e.snrDb) else put("snrDb", JSONObject.NULL)
                if (e.ccqPercent != null) put("ccqPercent", e.ccqPercent) else put("ccqPercent", JSONObject.NULL)
                put("rateOrFreq", e.rateOrFreq)
                put("azimuthLabel", e.azimuthLabel)
                put("note", e.note)
                put("qualityLabel", e.qualityLabel)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LOGS, arr.toString())
            .apply()
    }

    fun append(context: Context, entry: AlignmentLogEntry): List<AlignmentLogEntry> {
        val next = (listOf(entry) + load(context)).take(MAX_LOGS)
        saveAll(context, next)
        return next
    }

    fun delete(context: Context, id: String): List<AlignmentLogEntry> {
        val next = load(context).filterNot { it.id == id }
        saveAll(context, next)
        return next
    }

    fun clear(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .remove(KEY_LOGS)
            .apply()
    }

    fun exportCsv(entries: List<AlignmentLogEntry>): String {
        val sb = StringBuilder()
        sb.append("Horodatage,Source,Cible,MAC_BSSID,RSSI_dBm,Pic_dBm,SNR_dB,CCQ_pct,Debit_Freq,Azimut_Secteur,Qualite,Note\n")
        entries.forEach { e ->
            fun esc(v: String) = com.aesoltec.afrowebserv.data.util.CsvUtils.quote(v)
            sb.append(
                listOf(
                    esc(e.formattedIso()),
                    esc(e.sourceLabel),
                    esc(e.targetName),
                    esc(e.macOrBssid),
                    e.rssiDbm.toString(),
                    e.peakRssiDbm.toString(),
                    e.snrDb?.toString() ?: "",
                    e.ccqPercent?.toString() ?: "",
                    esc(e.rateOrFreq),
                    esc(e.azimuthLabel),
                    esc(e.qualityLabel),
                    esc(e.note)
                ).joinToString(",")
            ).append('\n')
        }
        return sb.toString()
    }

    fun exportJson(entries: List<AlignmentLogEntry>): String {
        val root = JSONObject().apply {
            put("generatedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date()))
            put("totalEntries", entries.size)
            put("bestRssiDbm", entries.maxOfOrNull { it.rssiDbm } ?: JSONObject.NULL)
            val arr = JSONArray()
            entries.forEach { e ->
                arr.put(JSONObject().apply {
                    put("timestamp", e.formattedIso())
                    put("source", e.sourceLabel)
                    put("target", e.targetName)
                    put("macOrBssid", e.macOrBssid)
                    put("rssiDbm", e.rssiDbm)
                    put("peakRssiDbm", e.peakRssiDbm)
                    put("snrDb", e.snrDb ?: JSONObject.NULL)
                    put("ccqPercent", e.ccqPercent ?: JSONObject.NULL)
                    put("rateOrFreq", e.rateOrFreq)
                    put("azimuth", e.azimuthLabel)
                    put("quality", e.qualityLabel)
                    put("note", e.note)
                })
            }
            put("entries", arr)
        }
        return root.toString(2)
    }
}

object AntennaAlignmentEngine {

    fun classifySignal(rssiDbm: Int): SignalQuality = when {
        rssiDbm >= -55 -> SignalQuality.EXCELLENT
        rssiDbm >= -65 -> SignalQuality.GOOD
        rssiDbm >= -75 -> SignalQuality.FAIR
        rssiDbm >= -85 -> SignalQuality.WEAK
        else -> SignalQuality.CRITICAL
    }

    fun parseMikrotikDbm(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("""-\d{1,3}""").find(raw) ?: return null
        val value = match.value.toIntOrNull() ?: return null
        return value.takeIf { it in -120..-5 }
    }

    fun parseFirstInt(raw: String?): Int? {
        if (raw.isNullOrBlank()) return null
        val match = Regex("""-?\d+""").find(raw) ?: return null
        return match.value.toIntOrNull()
    }

    fun frequencyToChannelLabel(freqMhz: Int): String {
        if (freqMhz <= 0) return "—"
        val band = when {
            freqMhz in 2400..2500 -> "2.4 GHz"
            freqMhz in 4900..5925 -> "5 GHz"
            freqMhz in 5925..7125 -> "6 GHz"
            else -> "RF"
        }
        val ch = when {
            freqMhz == 2484 -> 14
            freqMhz in 2412..2472 -> ((freqMhz - 2412) / 5) + 1
            freqMhz in 5180..5885 -> (freqMhz - 5000) / 5
            freqMhz in 5955..7115 -> (freqMhz - 5950) / 5
            else -> null
        }
        return if (ch != null) "$band · Ch $ch ($freqMhz MHz)" else "$band ($freqMhz MHz)"
    }

    @Suppress("DEPRECATION")
    fun readDeviceWifiSignal(context: Context): RadioLinkReading? {
        val appCtx = context.applicationContext
        val wm = appCtx.getSystemService(Context.WIFI_SERVICE) as? WifiManager ?: return null
        if (!wm.isWifiEnabled) return null

        val info = runCatching { wm.connectionInfo }.getOrNull()
        var rssi = info?.rssi ?: -127
        if (rssi <= -120 || rssi >= 0) {
            // Fallback to NetworkCapabilities on Android Q+
            val cm = appCtx.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
            if (cm != null && Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                val caps = cm.getNetworkCapabilities(cm.activeNetwork)
                if (caps != null && caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) {
                    val capRssi = caps.signalStrength
                    if (capRssi in -119..-1) rssi = capRssi
                }
            }
        }
        if (rssi !in -119..-1) return null

        val rawSsid = info?.ssid?.trim('"').orEmpty()
        val ssid = if (rawSsid.isBlank() || rawSsid.equals("<unknown ssid>", ignoreCase = true)) {
            "Wi-Fi Connecté"
        } else {
            rawSsid
        }
        val bssid = info?.bssid?.takeIf { !it.equals("02:00:00:00:00:00", ignoreCase = true) } ?: "Local WLAN"
        val linkSpeed = info?.linkSpeed ?: -1
        val rxSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info?.rxLinkSpeedMbps ?: -1 else -1
        val txSpeed = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) info?.txLinkSpeedMbps ?: -1 else -1
        val freq = info?.frequency ?: 0

        val txStr = when {
            txSpeed > 0 -> "$txSpeed Mbps"
            linkSpeed > 0 -> "$linkSpeed Mbps"
            else -> "—"
        }
        val rxStr = when {
            rxSpeed > 0 -> "$rxSpeed Mbps"
            linkSpeed > 0 -> "$linkSpeed Mbps"
            else -> "—"
        }

        return RadioLinkReading(
            id = "device_wifi_$bssid",
            sourceMode = SignalSourceMode.DEVICE_WIFI,
            targetName = ssid,
            macOrBssid = bssid,
            interfaceName = "wlan0",
            rssiDbm = rssi,
            txRssiDbm = null,
            snrDb = null,
            noiseFloorDbm = null,
            txCcq = null,
            rxCcq = null,
            txRate = txStr,
            rxRate = rxStr,
            frequencyMhz = freq.takeIf { it > 0 },
            channelInfo = frequencyToChannelLabel(freq),
            uptime = "Actif",
            timestampMs = System.currentTimeMillis()
        )
    }

    suspend fun fetchMikrotikRadioLinks(
        client: RouterOsApiClient,
        routerLabel: String
    ): List<RadioLinkReading> = withContext(Dispatchers.IO) {
        val classic = client.queryMaps("/interface/wireless/registration-table/print")
        val rows = when {
            classic.isNotEmpty() -> classic
            else -> {
                val wifi = client.queryMaps("/interface/wifi/registration-table/print")
                if (wifi.isNotEmpty()) wifi else client.queryMaps("/interface/wifiwave2/registration-table/print")
            }
        }
        if (rows.isEmpty()) return@withContext emptyList()

        val now = System.currentTimeMillis()
        rows.mapIndexedNotNull { idx, row ->
            val rssi = parseMikrotikDbm(row["signal-strength"] ?: row["signal"])
                ?: parseMikrotikDbm(row["tx-signal-strength"])
                ?: return@mapIndexedNotNull null
            val mac = row["mac-address"] ?: row["mac"] ?: "station_$idx"
            val iface = row["interface"] ?: "wlan"
            val radioName = row["radio-name"]?.takeIf { it.isNotBlank() }
                ?: row["comment"]?.takeIf { it.isNotBlank() }
                ?: routerLabel
            val freqMhz = parseFirstInt(row["frequency"] ?: row["band"])?.takeIf { it in 900..7500 }

            RadioLinkReading(
                id = "${iface}_$mac",
                sourceMode = SignalSourceMode.MIKROTIK_RADIO,
                targetName = radioName,
                macOrBssid = mac,
                interfaceName = iface,
                rssiDbm = rssi,
                txRssiDbm = parseMikrotikDbm(row["tx-signal-strength"]),
                snrDb = parseFirstInt(row["signal-to-noise"]),
                noiseFloorDbm = parseMikrotikDbm(row["noise-floor"]),
                txCcq = parseFirstInt(row["tx-ccq"] ?: row["ccq"]),
                rxCcq = parseFirstInt(row["rx-ccq"]),
                txRate = row["tx-rate"] ?: "—",
                rxRate = row["rx-rate"] ?: "—",
                frequencyMhz = freqMhz,
                channelInfo = if (freqMhz != null) frequencyToChannelLabel(freqMhz) else (row["band"] ?: iface),
                uptime = row["uptime"] ?: "—",
                timestampMs = now
            )
        }
    }

    suspend fun fetchSnmpCpeStations(
        host: String,
        community: String = "public"
    ): Pair<List<RadioLinkReading>, String?> = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) {
            return@withContext emptyList<RadioLinkReading>() to "Saisissez l'IP de l'antenne, borne Wi-Fi ou secteur AP."
        }
        // Multi-vendor RF OID profiles (Ubiquiti airMAX, Cambium ePMP, Mimosa, OpenWrt, MikroTik)
        val probe = SnmpClient.probeCustomOids(
            host = cleanHost,
            community = community.ifBlank { "public" },
            subtreeOids = SnmpVendorProfiles.allRadioSubtreeOids(),
            maxItemsPerSubtree = 32,
            preferMatchedVendorProfile = true
        )
        if (!probe.reachable) {
            return@withContext emptyList<RadioLinkReading>() to "SNMP injoignable sur $cleanHost:161 (communauté '${community.ifBlank { "public" }}'). Basculez sur « Wi-Fi Appareil » ou activez SNMP sur la CPE/AP."
        }

        val stations = SnmpVendorProfiles.parseAllRadioStations(
            valuesByOid = probe.valuesByOid,
            stringsByOid = probe.stringsByOid,
            sysDescr = probe.sysDescr,
            sysName = probe.sysName
        )
        if (stations.isEmpty()) {
            return@withContext emptyList<RadioLinkReading>() to "${probe.sysName} joignable en SNMP (${probe.responseMs} ms), mais aucune OID RSSI radio exposée. Aucun repli sur le Wi-Fi du téléphone pour éviter toute mesure trompeuse."
        }

        val now = System.currentTimeMillis()
        val descrShort = probe.sysDescr.lineSequence().firstOrNull()?.take(36) ?: "SNMP v2c"
        val readings = stations.map { sta ->
            val displayTarget = sta.stationName?.takeIf { it.isNotBlank() }
                ?: sta.macAddress
                ?: probe.sysName.ifBlank { cleanHost }
            RadioLinkReading(
                id = "snmp_${cleanHost}_${sta.stationKey}",
                sourceMode = SignalSourceMode.SNMP_CPE,
                targetName = displayTarget,
                macOrBssid = sta.macAddress ?: cleanHost,
                interfaceName = sta.vendor.label,
                rssiDbm = sta.rssiDbm,
                snrDb = sta.computedSnrDb,
                noiseFloorDbm = sta.noiseFloorDbm,
                txCcq = sta.ccqPct,
                txRate = if (stations.size > 1) "PtMP · ${stations.size} sta." else "MIB RF",
                rxRate = "${probe.responseMs} ms RTT",
                channelInfo = descrShort,
                uptime = "En ligne",
                timestampMs = now
            )
        }
        readings to null
    }

    suspend fun fetchSnmpCpeSignal(
        host: String,
        community: String = "public",
        @Suppress("UNUSED_PARAMETER") context: Context? = null
    ): Pair<RadioLinkReading?, String?> {
        val (stations, err) = fetchSnmpCpeStations(host = host, community = community)
        return stations.firstOrNull() to err
    }
}
