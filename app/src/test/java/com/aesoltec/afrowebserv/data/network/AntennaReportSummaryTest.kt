package com.aesoltec.afrowebserv.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class AntennaReportSummaryTest {

    @Test
    fun compute_thresholdMetWithSamplesAndPtp_marksConformeAndComputesDelta() {
        val ptp = PtPLinkCalculator.calculate(
            GeoAntennaPoint(6.0, 1.0, 10.0, 12.0),
            GeoAntennaPoint(6.05, 1.0, 10.0, 12.0),
            LinkBudgetParams(frequencyGhz = 5.5, txPowerDbm = 20.0, txGainDbi = 23.0, rxGainDbi = 23.0, cableLossDb = 1.0)
        )
        assertNotNull(ptp)

        val input = AntennaReportInput(
            clientOrSiteName = "Clinique Soleil",
            technicianName = "Koffi",
            equipmentLabel = "CPE-Sud",
            vendorOrSourceLabel = "Ubiquiti airMAX",
            targetMacOrIp = "00:15:6D:01:02:03",
            channelInfo = "5 GHz",
            azimuthLabel = "135.5° SE",
            note = "Mât haubané",
            targetThresholdDbm = -60,
            peakRssiDbm = -54,
            latestReading = null,
            samples = listOf(
                SignalSampleSnapshot(-62, snrDb = 26, ccqPercent = 88),
                SignalSampleSnapshot(-58, snrDb = 30, ccqPercent = 94),
                SignalSampleSnapshot(-54, snrDb = 34, ccqPercent = 98)
            ),
            logs = emptyList(),
            ptpLinkResult = ptp
        )

        val summary = AntennaReportSummary.compute(input)
        assertTrue(summary.isThresholdMet)
        assertEquals("CONFORME", summary.validationLabel)
        assertEquals("Excellent", summary.qualityLabel)
        assertEquals(-54, summary.bestRssiDbm)
        assertEquals(-62, summary.minRssiDbm)
        assertEquals(-58.0, summary.avgRssiDbm!!, 0.01)
        assertEquals(30.0, summary.avgSnrDb!!, 0.01)
        assertEquals(93.33, summary.avgCcqPct!!, 0.05)
        assertNotNull(summary.deltaVsEstimatedDb)
    }

    @Test
    fun compute_belowThreshold_marksAOptimiser() {
        val input = AntennaReportInput(
            clientOrSiteName = "Boutique Port",
            technicianName = "Ali",
            equipmentLabel = "CPE-Ouest",
            vendorOrSourceLabel = "SNMP",
            targetMacOrIp = "192.168.1.20",
            channelInfo = "5 GHz",
            azimuthLabel = "270° O",
            note = "",
            targetThresholdDbm = -58,
            peakRssiDbm = -71,
            latestReading = null,
            samples = emptyList(),
            logs = listOf(
                AlignmentLogEntry("1", 1000L, "SNMP", "CPE-Ouest", "192.168.1.20", -72, -71, 18, 76, "5 GHz", "270° O", "", "Moyen")
            )
        )

        val summary = AntennaReportSummary.compute(input)
        assertFalse(summary.isThresholdMet)
        assertEquals("À OPTIMISER", summary.validationLabel)
        assertEquals(-71, summary.bestRssiDbm)
        assertEquals(18.0, summary.avgSnrDb!!, 0.01)
        assertEquals(76.0, summary.avgCcqPct!!, 0.01)
    }

    @Test
    fun extractAzimuthDegrees_andSuggestedFilename_handleFrenchAndEdgeInputs() {
        assertEquals(135.5, AntennaInstallationPdfGenerator.extractAzimuthDegrees("135,5° SE · Tilt -0.2°")!!, 0.001)
        assertEquals(42.0, AntennaInstallationPdfGenerator.extractAzimuthDegrees("42°")!!, 0.001)
        assertNull(AntennaInstallationPdfGenerator.extractAzimuthDegrees("Secteur Nord"))

        val name = AntennaInstallationPdfGenerator.buildSuggestedFilename("Client École #1 / Lomé!", 1_700_000_000_000L)
        assertTrue(name.startsWith("rapport-antenne-client-"))
        assertTrue(name.endsWith(".pdf"))
        assertFalse(name.contains(" "))
        assertFalse(name.contains("/"))
    }
}
