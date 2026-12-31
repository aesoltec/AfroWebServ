package com.aesoltec.afrowebserv.data.network

import java.util.Locale

enum class SnmpRadioVendor(val label: String) {
    UBIQUITI_AIRMAX("Ubiquiti airMAX"),
    CAMBIUM_EPMP("Cambium ePMP"),
    MIMOSA("Mimosa"),
    OPENWRT("OpenWrt / Linux Wireless"),
    MIKROTIK("MikroTik RouterOS"),
    GENERIC("SNMP RF Générique")
}

data class SnmpRadioProfile(
    val vendor: SnmpRadioVendor,
    val descriptionHints: List<String>,
    val rssiOids: List<String>,
    val noiseFloorOids: List<String> = emptyList(),
    val snrOids: List<String> = emptyList(),
    val ccqOids: List<String> = emptyList()
) {
    val allSubtreeOids: List<String>
        get() = (rssiOids + noiseFloorOids + snrOids + ccqOids).distinct()
}

data class SnmpRadioTelemetry(
    val vendor: SnmpRadioVendor,
    val rssiDbm: Int? = null,
    val noiseFloorDbm: Int? = null,
    val snrDb: Int? = null,
    val ccqPct: Int? = null,
    val sourceOid: String = ""
) {
    val hasUsefulMetric: Boolean
        get() = rssiDbm != null || noiseFloorDbm != null || snrDb != null || ccqPct != null

    val computedSnrDb: Int?
        get() = snrDb ?: if (rssiDbm != null && noiseFloorDbm != null) (rssiDbm - noiseFloorDbm).coerceIn(0, 80) else null
}

/**
 * Registre partagé et multi-marques des profils OID radio SNMP (`INNOV-18`).
 * Consommé à la fois par `SnmpClient.pollRouter()` et `AntennaAlignmentEngine.fetchSnmpCpeSignal()`.
 */
object SnmpVendorProfiles {

    val UBIQUITI_PROFILE = SnmpRadioProfile(
        vendor = SnmpRadioVendor.UBIQUITI_AIRMAX,
        descriptionHints = listOf("ubiquiti", "ubnt", "airmax", "airos", "unifi", "nanostation", "powerbeam", "litebeam"),
        rssiOids = listOf(
            "1.3.6.1.4.1.41112.1.4.5.1.5", // ubntStaSignal
            "1.3.6.1.4.1.41112.1.4.1.1.7"  // ubntWlRssi
        ),
        noiseFloorOids = listOf("1.3.6.1.4.1.41112.1.4.5.1.8"), // ubntStaNoiseFloor
        ccqOids = listOf("1.3.6.1.4.1.41112.1.4.5.1.7") // ubntStaCcq
    )

    val CAMBIUM_PROFILE = SnmpRadioProfile(
        vendor = SnmpRadioVendor.CAMBIUM_EPMP,
        descriptionHints = listOf("cambium", "epmp", "canopy", "ptp", "pmp"),
        rssiOids = listOf(
            "1.3.6.1.4.1.17713.21.1.2.19", // ePMP STA RSSI
            "1.3.6.1.4.1.17713.21.1.2.3"   // cambiumSTADLRSSI
        ),
        snrOids = listOf("1.3.6.1.4.1.17713.21.1.2.18"), // ePMP DL SNR
        ccqOids = listOf("1.3.6.1.4.1.17713.21.1.2.6")   // ePMP Link Quality
    )

    val MIMOSA_PROFILE = SnmpRadioProfile(
        vendor = SnmpRadioVendor.MIMOSA,
        descriptionHints = listOf("mimosa", "b5", "c5", "a5"),
        rssiOids = listOf(
            "1.3.6.1.4.1.43356.2.1.2.6.1.1.4", // mimosaPerRxPower
            "1.3.6.1.4.1.43356.2.1.2.9.1.1.6"  // mimosaClientRxPower
        ),
        noiseFloorOids = listOf("1.3.6.1.4.1.43356.2.1.2.6.1.1.7"),
        snrOids = listOf("1.3.6.1.4.1.43356.2.1.2.6.1.1.5")
    )

    val OPENWRT_PROFILE = SnmpRadioProfile(
        vendor = SnmpRadioVendor.OPENWRT,
        descriptionHints = listOf("openwrt", "lede", "dd-wrt", "net-snmp", "gl-inet", "linux"),
        rssiOids = listOf(
            "1.3.6.1.4.1.2021.8.1.101", // Net-SNMP extend / OpenWrt wireless script
            "1.2.840.10036.1.1.1.1"     // IEEE802dot11-MIB station/RSSI if exposed
        )
    )

    val MIKROTIK_PROFILE = SnmpRadioProfile(
        vendor = SnmpRadioVendor.MIKROTIK,
        descriptionHints = listOf("mikrotik", "routeros", "rb", "crs", "sxt", "lhg", "hap"),
        rssiOids = listOf(
            "1.3.6.1.4.1.14988.1.1.1.1.1.4", // mtxrWlStatStrength
            "1.3.6.1.4.1.14988.1.1.1.2.1.3"  // mtxrWlRtabStrength
        ),
        noiseFloorOids = listOf("1.3.6.1.4.1.14988.1.1.1.2.1.12"),
        snrOids = listOf("1.3.6.1.4.1.14988.1.1.1.2.1.4")
    )

    val ALL_PROFILES: List<SnmpRadioProfile> = listOf(
        UBIQUITI_PROFILE,
        CAMBIUM_PROFILE,
        MIMOSA_PROFILE,
        MIKROTIK_PROFILE,
        OPENWRT_PROFILE
    )

    fun allRadioSubtreeOids(): List<String> =
        ALL_PROFILES.flatMap { it.allSubtreeOids }.distinct()

    fun matchProfile(sysDescr: String, sysName: String = ""): SnmpRadioProfile? {
        val text = "$sysDescr $sysName".lowercase(Locale.ROOT)
        // Prefer dedicated wireless OEM profiles before generic OpenWrt/Linux hints
        val ordered = listOf(UBIQUITI_PROFILE, CAMBIUM_PROFILE, MIMOSA_PROFILE, MIKROTIK_PROFILE, OPENWRT_PROFILE)
        return ordered.firstOrNull { profile ->
            profile.descriptionHints.any { hint ->
                if (hint.length <= 3) Regex("\\b${Regex.escape(hint)}\\b").containsMatchIn(text)
                else text.contains(hint)
            }
        }
    }

    fun candidateSubtreeOids(sysDescr: String, sysName: String = ""): List<String> {
        val matched = matchProfile(sysDescr, sysName)
        return if (matched != null && matched.vendor != SnmpRadioVendor.OPENWRT) {
            matched.allSubtreeOids
        } else {
            // Probe multi-vendor RF OIDs for APs/unknown wireless equipment
            listOf(
                UBIQUITI_PROFILE.rssiOids.first(),
                UBIQUITI_PROFILE.noiseFloorOids.first(),
                UBIQUITI_PROFILE.ccqOids.first(),
                CAMBIUM_PROFILE.rssiOids.first(),
                CAMBIUM_PROFILE.snrOids.first(),
                MIMOSA_PROFILE.rssiOids.first(),
                MIKROTIK_PROFILE.rssiOids.first(),
                MIKROTIK_PROFILE.rssiOids.last()
            ).distinct()
        }
    }

    fun parseRadioTelemetry(
        valuesByOid: Map<String, Long>,
        sysDescr: String = "",
        sysName: String = ""
    ): SnmpRadioTelemetry? {
        if (valuesByOid.isEmpty()) return null

        val matchedProfile = matchProfile(sysDescr, sysName)
        val probeOrder = if (matchedProfile != null) {
            listOf(matchedProfile) + ALL_PROFILES.filterNot { it.vendor == matchedProfile.vendor }
        } else {
            ALL_PROFILES
        }

        for (profile in probeOrder) {
            val rssiEntry = valuesByOid.entries.firstOrNull { (oid, v) ->
                profile.rssiOids.any { oid.startsWith(it) } && v in -120L..-10L
            }
            val noiseEntry = valuesByOid.entries.firstOrNull { (oid, v) ->
                profile.noiseFloorOids.any { oid.startsWith(it) } && v in -130L..-50L
            }
            val snrEntry = valuesByOid.entries.firstOrNull { (oid, v) ->
                profile.snrOids.any { oid.startsWith(it) } && v in 0L..80L
            }
            val ccqEntry = valuesByOid.entries.firstOrNull { (oid, v) ->
                profile.ccqOids.any { oid.startsWith(it) } && v in 0L..100L
            }

            if (rssiEntry != null || noiseEntry != null || snrEntry != null || ccqEntry != null) {
                val telemetry = SnmpRadioTelemetry(
                    vendor = profile.vendor,
                    rssiDbm = rssiEntry?.value?.toInt(),
                    noiseFloorDbm = noiseEntry?.value?.toInt(),
                    snrDb = snrEntry?.value?.toInt(),
                    ccqPct = ccqEntry?.value?.toInt(),
                    sourceOid = (rssiEntry ?: snrEntry ?: ccqEntry ?: noiseEntry)?.key.orEmpty()
                )
                if (telemetry.hasUsefulMetric) return telemetry
            }
        }

        return null
    }
}
