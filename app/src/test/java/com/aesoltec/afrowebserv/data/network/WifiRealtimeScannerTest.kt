package com.aesoltec.afrowebserv.data.network

import org.junit.Assert.assertEquals
import org.junit.Test

class WifiRealtimeScannerTest {

    @Test
    fun rssiToPercent_clampsAndScalesLinearly() {
        assertEquals(100, WifiRealtimeScanner.rssiToPercent(-30))
        assertEquals(100, WifiRealtimeScanner.rssiToPercent(-50))
        assertEquals(60, WifiRealtimeScanner.rssiToPercent(-70))
        assertEquals(0, WifiRealtimeScanner.rssiToPercent(-100))
        assertEquals(0, WifiRealtimeScanner.rssiToPercent(-120))
    }

    @Test
    fun rssiToLevel_andQualityLabelsMatchThresholds() {
        assertEquals(4, WifiRealtimeScanner.rssiToLevel(-50))
        assertEquals("Excellent", WifiRealtimeScanner.rssiQualityLabel(-55))
        assertEquals(3, WifiRealtimeScanner.rssiToLevel(-67))
        assertEquals("Très bon", WifiRealtimeScanner.rssiQualityLabel(-60))
        assertEquals(2, WifiRealtimeScanner.rssiToLevel(-75))
        assertEquals("Moyen", WifiRealtimeScanner.rssiQualityLabel(-75))
        assertEquals(1, WifiRealtimeScanner.rssiToLevel(-85))
        assertEquals("Faible", WifiRealtimeScanner.rssiQualityLabel(-85))
        assertEquals(0, WifiRealtimeScanner.rssiToLevel(-92))
        assertEquals("Critique", WifiRealtimeScanner.rssiQualityLabel(-92))
    }

    @Test
    fun frequencyToBand_andChannelMapStandardWifiFrequencies() {
        assertEquals(WifiBand.BAND_24, WifiRealtimeScanner.frequencyToBand(2412))
        assertEquals(1, WifiRealtimeScanner.frequencyToChannel(2412))
        assertEquals(6, WifiRealtimeScanner.frequencyToChannel(2437))
        assertEquals(11, WifiRealtimeScanner.frequencyToChannel(2462))
        assertEquals(14, WifiRealtimeScanner.frequencyToChannel(2484))

        assertEquals(WifiBand.BAND_5, WifiRealtimeScanner.frequencyToBand(5180))
        assertEquals(36, WifiRealtimeScanner.frequencyToChannel(5180))
        assertEquals(149, WifiRealtimeScanner.frequencyToChannel(5745))

        assertEquals(WifiBand.BAND_6, WifiRealtimeScanner.frequencyToBand(5955))
        assertEquals(1, WifiRealtimeScanner.frequencyToChannel(5955))
        assertEquals(0, WifiRealtimeScanner.frequencyToChannel(900))
    }
}
