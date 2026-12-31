package com.aesoltec.afrowebserv.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class WifiChannelAnalyzerTest {

    private fun fakeAp(
        bssid: String,
        channel: Int,
        rssiDbm: Int,
        band: WifiBand = WifiBand.BAND_24,
        widthMhz: Int = 20,
        isConnected: Boolean = false
    ) = WifiAccessPointItem(
        bssid = bssid,
        ssid = "AP_$bssid",
        isHidden = false,
        rssiDbm = rssiDbm,
        signalPercent = WifiRealtimeScanner.rssiToPercent(rssiDbm),
        signalLevel = WifiRealtimeScanner.rssiToLevel(rssiDbm),
        frequencyMhz = WifiChannelAnalyzer.channelToFrequencyMhz(band, channel),
        channel = channel,
        band = band,
        channelWidthMhz = widthMhz,
        security = "WPA2",
        isOpen = false,
        isConnected = isConnected
    )

    @Test
    fun recommendsLeastCongestedNonOverlapping24GhzChannel() {
        val aps = listOf(
            fakeAp("AA:01", channel = 1, rssiDbm = -48),
            fakeAp("AA:02", channel = 2, rssiDbm = -55),
            fakeAp("AA:03", channel = 6, rssiDbm = -45),
            fakeAp("AA:04", channel = 7, rssiDbm = -60),
            fakeAp("AA:05", channel = 11, rssiDbm = -88)
        )
        val connected = ConnectedWifiInfo(
            isConnected = true,
            ssid = "Office",
            bssid = "AA:03",
            frequencyMhz = 2437,
            channel = 6
        )

        val report = WifiChannelAnalyzer.analyze(
            accessPoints = aps,
            band = WifiBand.BAND_24,
            connectedInfo = connected,
            excludeConnectedAp = true
        )

        assertEquals(WifiBand.BAND_24, report.band)
        assertEquals(11, report.bestPrimaryChannel)
        val ch1Score = report.channelMetrics.first { it.channel == 1 }.congestionScore
        val ch11Score = report.channelMetrics.first { it.channel == 11 }.congestionScore
        assertTrue("Channel 11 ($ch11Score) should be cleaner than Channel 1 ($ch1Score)", ch11Score < ch1Score)
        assertEquals(6, report.currentChannel)
        assertTrue(report.recommendationText.contains("11"))
    }

    @Test
    fun wide40MhzChannelPenalizesAdjacentChannels() {
        val aps = listOf(
            fakeAp("BB:01", channel = 6, rssiDbm = -45, widthMhz = 40)
        )

        val report = WifiChannelAnalyzer.analyze(aps, WifiBand.BAND_24, excludeConnectedAp = false)
        val ch3 = report.channelMetrics.first { it.channel == 3 }
        val ch13 = report.channelMetrics.first { it.channel == 13 }

        assertTrue("40MHz on CH6 should overlap CH3", ch3.overlappingCount == 1 && ch3.congestionScore > 0f)
        assertEquals(0, ch13.overlappingCount)
        assertEquals(0f, ch13.congestionScore, 0.001f)
    }

    @Test
    fun distinguishesNonDfsAndDfsRecommendationsOn5Ghz() {
        val aps = listOf(
            fakeAp("CC:01", channel = 36, rssiDbm = -48, band = WifiBand.BAND_5, widthMhz = 80),
            fakeAp("CC:02", channel = 40, rssiDbm = -50, band = WifiBand.BAND_5, widthMhz = 80),
            fakeAp("CC:03", channel = 149, rssiDbm = -58, band = WifiBand.BAND_5, widthMhz = 40),
            fakeAp("CC:04", channel = 153, rssiDbm = -60, band = WifiBand.BAND_5, widthMhz = 40),
            fakeAp("CC:05", channel = 165, rssiDbm = -72, band = WifiBand.BAND_5, widthMhz = 20)
        )

        val report = WifiChannelAnalyzer.analyze(aps, WifiBand.BAND_5, excludeConnectedAp = false)
        assertEquals(WifiBand.BAND_5, report.band)
        assertNotNull(report.bestPrimaryChannel)
        assertTrue(report.bestPrimaryChannel in WifiChannelAnalyzer.CHANNELS_5_NON_DFS)
        assertNotNull(report.bestDfsChannel)
        assertTrue(report.bestDfsChannel in WifiChannelAnalyzer.CHANNELS_5_DFS)
        assertEquals(0f, report.bestDfsScore ?: -1f, 0.01f)
        assertTrue(report.recommendationText.contains("DFS"))
    }

    @Test
    fun handlesEmptyAccessPointListSafelyOnAllBands() {
        val r24 = WifiChannelAnalyzer.analyze(emptyList(), WifiBand.BAND_24)
        assertEquals(1, r24.bestPrimaryChannel)
        assertEquals(0f, r24.bestPrimaryScore, 0.001f)
        assertEquals(0, r24.apCountInBand)

        val r6 = WifiChannelAnalyzer.analyze(emptyList(), WifiBand.BAND_6)
        assertEquals(5, r6.bestPrimaryChannel)
        assertEquals(0, r6.apCountInBand)
        assertTrue(r6.channelMetrics.isNotEmpty())
    }
}
