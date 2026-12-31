package com.aesoltec.afrowebserv.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SnmpProfilesAndAlertsTest {

    @Test
    fun parsesMultiVendorRadioOidProfilesProperly() {
        // Ubiquiti airMAX
        val ubnt = SnmpVendorProfiles.parseRadioTelemetry(
            valuesByOid = mapOf(
                "1.3.6.1.4.1.41112.1.4.5.1.5.1" to -62L,
                "1.3.6.1.4.1.41112.1.4.5.1.8.1" to -94L,
                "1.3.6.1.4.1.41112.1.4.5.1.7.1" to 96L
            ),
            sysDescr = "Ubiquiti airOS XM v6.3"
        )
        assertNotNull(ubnt)
        assertEquals(SnmpRadioVendor.UBIQUITI_AIRMAX, ubnt!!.vendor)
        assertEquals(-62, ubnt.rssiDbm)
        assertEquals(-94, ubnt.noiseFloorDbm)
        assertEquals(32, ubnt.computedSnrDb)
        assertEquals(96, ubnt.ccqPct)

        // Cambium ePMP
        val cambium = SnmpVendorProfiles.parseRadioTelemetry(
            valuesByOid = mapOf(
                "1.3.6.1.4.1.17713.21.1.2.19.0" to -58L,
                "1.3.6.1.4.1.17713.21.1.2.18.0" to 34L
            ),
            sysDescr = "Cambium Networks ePMP 3000"
        )
        assertNotNull(cambium)
        assertEquals(SnmpRadioVendor.CAMBIUM_EPMP, cambium!!.vendor)
        assertEquals(-58, cambium.rssiDbm)
        assertEquals(34, cambium.computedSnrDb)

        // Mimosa
        val mimosa = SnmpVendorProfiles.parseRadioTelemetry(
            valuesByOid = mapOf(
                "1.3.6.1.4.1.43356.2.1.2.6.1.1.4.1" to -51L,
                "1.3.6.1.4.1.43356.2.1.2.6.1.1.7.1" to -91L
            ),
            sysDescr = "Mimosa B5c Backhaul"
        )
        assertNotNull(mimosa)
        assertEquals(SnmpRadioVendor.MIMOSA, mimosa!!.vendor)
        assertEquals(-51, mimosa.rssiDbm)
        assertEquals(40, mimosa.computedSnrDb)

        // Empty / non-RF map
        assertNull(SnmpVendorProfiles.parseRadioTelemetry(emptyMap(), "Linux server"))
        assertNull(SnmpVendorProfiles.parseRadioTelemetry(mapOf("1.3.6.1.2.1.1.3.0" to 999L), "Debian 12"))
    }

    @Test
    fun enforcesTwoCycleHysteresisAndClearsRecoveredSnmpAlerts() {
        val hotSnap = SnmpSnapshot(
            host = "10.0.0.10",
            sysName = "core-gw",
            reachable = true,
            cpuLoadAvg = 93,
            memTotalBytes = 1024L * 1024L * 1024L,
            memUsedPct = 90,
            interfaces = listOf(
                SnmpInterfaceMetric(
                    index = 1,
                    name = "eth0",
                    operUp = true,
                    inErrors = 20L,
                    outErrors = 5L,
                    inDiscards = 40L,
                    outDiscards = 0L,
                    inOctets = 1000L,
                    outOctets = 2000L,
                    errorRatePerSec = 3.5,
                    discardRatePerSec = 4.0,
                    utilizationPct = 88.5
                )
            ),
            radioTelemetry = SnmpRadioTelemetry(
                vendor = SnmpRadioVendor.CAMBIUM_EPMP,
                rssiDbm = -82
            )
        )

        // Cycle 1: streaks incremented, ZERO alerts triggered yet
        val c1 = SnmpThresholdMonitor.evaluate("10.0.0.10", "Core GW", hotSnap, emptyMap())
        assertTrue(c1.activeAlerts.isEmpty())
        assertTrue(c1.newlyTriggeredAlerts.isEmpty())
        assertTrue(c1.updatedStreaks.isNotEmpty())

        // Cycle 2: alerts triggered & marked as newlyTriggered (for Room log)
        val c2 = SnmpThresholdMonitor.evaluate("10.0.0.10", "Core GW", hotSnap, c1.updatedStreaks)
        assertEquals(6, c2.activeAlerts.size) // CPU, MEM, UTIL, ERR, DISC, RSSI
        assertEquals(6, c2.newlyTriggeredAlerts.size)
        assertTrue(c2.activeAlerts.any { it.metric == SnmpAlertMetric.CPU && it.severity == SnmpAlertSeverity.CRITICAL })
        assertTrue(c2.activeAlerts.any { it.metric == SnmpAlertMetric.LINK_UTILIZATION && it.interfaceName == "eth0" })
        assertTrue(c2.activeAlerts.any { it.metric == SnmpAlertMetric.ERROR_RATE })
        assertTrue(c2.activeAlerts.any { it.metric == SnmpAlertMetric.RADIO_SIGNAL })

        // Cycle 3: stays active, NOT re-triggered (prevents Room log spam)
        val c3 = SnmpThresholdMonitor.evaluate("10.0.0.10", "Core GW", hotSnap, c2.updatedStreaks)
        assertEquals(6, c3.activeAlerts.size)
        assertTrue(c3.newlyTriggeredAlerts.isEmpty())

        // Cycle 4: recovered -> alerts cleared
        val coolSnap = hotSnap.copy(
            cpuLoadAvg = 22,
            memUsedPct = 40,
            interfaces = hotSnap.interfaces.map {
                it.copy(errorRatePerSec = 0.0, discardRatePerSec = 0.0, utilizationPct = 15.0)
            },
            radioTelemetry = SnmpRadioTelemetry(vendor = SnmpRadioVendor.CAMBIUM_EPMP, rssiDbm = -60)
        )
        val c4 = SnmpThresholdMonitor.evaluate("10.0.0.10", "Core GW", coolSnap, c3.updatedStreaks)
        assertTrue(c4.activeAlerts.isEmpty())
        assertTrue(c4.updatedStreaks.isEmpty())
    }

    @Test
    fun offlineHostTriggersCriticalAlertOnlyAfterTwoCyclesAndPreservesOtherHosts() {
        val otherStreaks = mapOf("10.0.0.99|CPU|" to 2)
        val downSnap = SnmpSnapshot(host = "10.0.0.20", reachable = false, errorMessage = "Timeout")

        val e1 = SnmpThresholdMonitor.evaluate("10.0.0.20", "Switch B", downSnap, otherStreaks)
        assertTrue(e1.activeAlerts.isEmpty())
        assertEquals(2, e1.updatedStreaks["10.0.0.99|CPU|"])

        val e2 = SnmpThresholdMonitor.evaluate("10.0.0.20", "Switch B", downSnap, e1.updatedStreaks)
        assertEquals(1, e2.activeAlerts.size)
        assertEquals(SnmpAlertMetric.OFFLINE, e2.activeAlerts[0].metric)
        assertEquals(SnmpAlertSeverity.CRITICAL, e2.activeAlerts[0].severity)
        assertEquals(2, e2.updatedStreaks["10.0.0.99|CPU|"])
    }
}
