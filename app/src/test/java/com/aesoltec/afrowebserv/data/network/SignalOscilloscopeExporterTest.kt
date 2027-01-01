package com.aesoltec.afrowebserv.data.network

import com.aesoltec.afrowebserv.ui.antennes.RadioSamplePoint
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class SignalOscilloscopeExporterTest {

    @Test
    fun computeCorrelationStats_emptyListReturnsSafeDefaults() {
        val stats = SignalOscilloscopeExporter.computeCorrelationStats(emptyList())
        assertEquals(0, stats.sampleCount)
        assertEquals(0, stats.probeCount)
        assertNull(stats.avgRttMs)
        assertNull(stats.lossPercent)
        assertFalse(stats.interferenceSuspected)
    }

    @Test
    fun computeCorrelationStats_flagsInterferenceWhenStrongSignalHasLoss() {
        val samples = listOf(
            RadioSamplePoint(rssiDbm = -54, rttMs = 12.0, packetLost = false),
            RadioSamplePoint(rssiDbm = -55, rttMs = 18.0, packetLost = false),
            RadioSamplePoint(rssiDbm = -53, rttMs = null, packetLost = true),
            RadioSamplePoint(rssiDbm = -56, rttMs = 24.0, packetLost = false)
        )
        val stats = SignalOscilloscopeExporter.computeCorrelationStats(samples)
        assertEquals(4, stats.sampleCount)
        assertEquals(4, stats.probeCount)
        assertEquals(1, stats.lostCount)
        assertEquals(18.0, stats.avgRttMs ?: 0.0, 0.01)
        assertEquals(24.0, stats.maxRttMs ?: 0.0, 0.01)
        assertEquals(25.0, stats.lossPercent ?: 0.0, 0.01)
        assertTrue(stats.interferenceSuspected)
    }

    @Test
    fun computeCorrelationStats_healthyStrongLinkDoesNotFlagInterference() {
        val samples = listOf(
            RadioSamplePoint(rssiDbm = -56, rttMs = 8.4, packetLost = false),
            RadioSamplePoint(rssiDbm = -57, rttMs = 10.2, packetLost = false),
            RadioSamplePoint(rssiDbm = -55, rttMs = 9.0, packetLost = false)
        )
        val stats = SignalOscilloscopeExporter.computeCorrelationStats(samples)
        assertEquals(0, stats.lostCount)
        assertFalse(stats.interferenceSuspected)
    }

    @Test
    fun safeSnapshotFileName_sanitizesPathTraversalCharacters() {
        val name = SignalOscilloscopeExporter.safeSnapshotFileName("../../CPE Secteur#1", timestampMs = 1700000000000L)
        assertTrue(name.startsWith("oscillo-"))
        assertTrue(name.endsWith(".png"))
        assertFalse(name.contains("/"))
        assertFalse(name.contains(".."))
    }
}
