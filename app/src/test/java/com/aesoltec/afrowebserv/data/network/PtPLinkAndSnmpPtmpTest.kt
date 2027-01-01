package com.aesoltec.afrowebserv.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PtPLinkAndSnmpPtmpTest {

    @Test
    fun parseAllRadioStations_ubiquitiPtmp_extractsAllStationsWithNamesMacAndSnr() {
        val values = mapOf(
            "1.3.6.1.4.1.41112.1.4.5.1.5.5.0.21.109.1.2.10" to -68L,
            "1.3.6.1.4.1.41112.1.4.5.1.8.5.0.21.109.1.2.10" to -96L,
            "1.3.6.1.4.1.41112.1.4.5.1.7.5.0.21.109.1.2.10" to 92L,
            "1.3.6.1.4.1.41112.1.4.5.1.5.5.0.21.109.1.2.20" to -54L,
            "1.3.6.1.4.1.41112.1.4.5.1.8.5.0.21.109.1.2.20" to -94L,
            "1.3.6.1.4.1.41112.1.4.5.1.7.5.0.21.109.1.2.20" to 99L,
            "1.3.6.1.4.1.41112.1.4.5.1.5.5.0.21.109.1.2.30" to -76L
        )
        val strings = mapOf(
            "1.3.6.1.4.1.41112.1.4.5.1.2.5.0.21.109.1.2.10" to "CPE-Nord",
            "1.3.6.1.4.1.41112.1.4.5.1.2.5.0.21.109.1.2.20" to "CPE-Centre"
        )

        val stations = SnmpVendorProfiles.parseAllRadioStations(
            valuesByOid = values,
            stringsByOid = strings,
            sysDescr = "Ubiquiti airOS LiteAP 5AC",
            sysName = "Secteur-Est"
        )

        assertEquals(3, stations.size)
        // Sorted by RSSI descending (strongest first)
        assertEquals("CPE-Centre", stations[0].stationName)
        assertEquals(-54, stations[0].rssiDbm)
        assertEquals(40, stations[0].computedSnrDb)
        assertEquals(99, stations[0].ccqPct)
        assertEquals("00:15:6D:01:02:14", stations[0].macAddress)

        assertEquals("CPE-Nord", stations[1].stationName)
        assertEquals(-68, stations[1].rssiDbm)
        assertEquals(28, stations[1].computedSnrDb)
        assertEquals(92, stations[1].ccqPct)
        assertEquals("00:15:6D:01:02:0A", stations[1].macAddress)

        // Third station has no name OID, falls back to formatted MAC
        assertEquals("00:15:6D:01:02:1E", stations[2].stationName)
        assertEquals(-76, stations[2].rssiDbm)
        assertNull(stations[2].computedSnrDb)
    }

    @Test
    fun parseAllRadioStations_nonRfOids_returnsEmptyList() {
        val stations = SnmpVendorProfiles.parseAllRadioStations(
            valuesByOid = mapOf("1.3.6.1.2.1.2.2.1.10.1" to 123456L),
            sysDescr = "Linux Generic Switch",
            sysName = "SW-01"
        )
        assertTrue(stations.isEmpty())
    }

    @Test
    fun formatMacFromOidSuffix_supportsSixAndSevenOctets() {
        assertEquals("00:15:6D:01:02:03", SnmpVendorProfiles.formatMacFromOidSuffix("0.21.109.1.2.3"))
        assertEquals("00:15:6D:01:02:03", SnmpVendorProfiles.formatMacFromOidSuffix("5.0.21.109.1.2.3"))
        assertNull(SnmpVendorProfiles.formatMacFromOidSuffix("42"))
    }

    @Test
    fun ptpCalculator_computesAccurateDistanceAzimuthFresnelAndFspl() {
        // ~11.12 km straight North along meridian 1.0°E from 6.0°N to 6.1°N
        val siteA = GeoAntennaPoint(latDeg = 6.0, lonDeg = 1.0, groundAltitudeM = 10.0, mastHeightM = 15.0)
        val siteB = GeoAntennaPoint(latDeg = 6.1, lonDeg = 1.0, groundAltitudeM = 10.0, mastHeightM = 15.0)
        val result = PtPLinkCalculator.calculate(
            siteA,
            siteB,
            LinkBudgetParams(frequencyGhz = 5.5, txPowerDbm = 20.0, txGainDbi = 23.0, rxGainDbi = 23.0, cableLossDb = 1.0)
        )

        assertNotNull(result)
        val r = result!!
        assertEquals(11.12, r.distanceKm, 0.05)
        assertEquals(0.0, r.forwardAzimuthDeg, 0.1)
        assertEquals(180.0, r.reverseAzimuthDeg, 0.1)
        assertEquals("N", r.cardinalDirection)
        assertTrue(r.elevationTiltDeg < 0.0) // slightly negative due to Earth curvature
        assertTrue(r.fresnelRadiusMidM in 11.5..13.0)
        assertEquals(r.fresnelRadiusMidM * 0.6, r.fresnelClearance60M, 0.001)
        assertTrue(r.earthBulgeMidM > 1.5)
        assertTrue(r.fsplDb in 127.0..129.0)
        assertTrue(r.estimatedRssiDbm in -64.0..-61.0)
    }

    @Test
    fun parseCoordinatePair_andCompassAngles_handleEdgeCases() {
        val p1 = PtPLinkCalculator.parseCoordinatePair("6.1319, 1.2228")
        assertNotNull(p1)
        assertEquals(6.1319, p1!!.first, 0.0001)
        assertEquals(1.2228, p1.second, 0.0001)

        val p2 = PtPLinkCalculator.parseCoordinatePair("6,1319 1,2228")
        assertNotNull(p2)
        assertEquals(6.1319, p2!!.first, 0.0001)

        assertNull(PtPLinkCalculator.parseCoordinatePair("99.0, 1.0"))
        assertEquals(3.0, PtPLinkCalculator.angularDeltaDeg(359.0, 2.0), 0.001)
        assertEquals(-4.0, PtPLinkCalculator.angularDeltaDeg(2.0, 358.0), 0.001)

        // Smoothing across North (359° -> 3°) moves clockwise through 0°, not backwards through 180°
        val smoothed = PtPLinkCalculator.smoothHeadingDeg(previousDeg = 359.0, newDeg = 3.0, alpha = 0.5)
        assertEquals(1.0, smoothed, 0.001)
    }
}
