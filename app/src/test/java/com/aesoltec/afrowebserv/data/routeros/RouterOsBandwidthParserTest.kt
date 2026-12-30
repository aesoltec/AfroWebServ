package com.aesoltec.afrowebserv.data.routeros

import org.junit.Assert.assertEquals
import org.junit.Test

class RouterOsBandwidthParserTest {

    @Test
    fun parseRouterOsBps_handlesPlainNumbersAndSuffixes() {
        assertEquals(0.0, RouterOsApiClient.parseRouterOsBps("0"), 0.001)
        assertEquals(0.0, RouterOsApiClient.parseRouterOsBps("0bps"), 0.001)
        assertEquals(500_000.0, RouterOsApiClient.parseRouterOsBps("500000"), 0.001)
        assertEquals(850_000.0, RouterOsApiClient.parseRouterOsBps("850kbps"), 0.001)
        assertEquals(12_400_000.0, RouterOsApiClient.parseRouterOsBps("12.4Mbps"), 0.001)
        assertEquals(1_200_000_000.0, RouterOsApiClient.parseRouterOsBps("1.2Gbps"), 0.001)
        assertEquals(45_600.0, RouterOsApiClient.parseRouterOsBps("45.6K"), 0.001)
        assertEquals(10_500_000.0, RouterOsApiClient.parseRouterOsBps("10.5 Mb/s"), 0.001)
    }

    @Test
    fun parseRouterOsBps_handlesNullBlankAndInvalid() {
        assertEquals(0.0, RouterOsApiClient.parseRouterOsBps(null), 0.001)
        assertEquals(0.0, RouterOsApiClient.parseRouterOsBps(""), 0.001)
        assertEquals(0.0, RouterOsApiClient.parseRouterOsBps("not-a-rate"), 0.001)
        assertEquals(0.0, RouterOsApiClient.parseRouterOsBps("-100"), 0.001)
    }
}
