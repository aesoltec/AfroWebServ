package com.aesoltec.afrowebserv.data.network

import org.junit.Assert.assertEquals
import org.junit.Test

class SnmpClientTest {

    @Test
    fun computeCounterDelta_normalIncrement_returnsDifference() {
        assertEquals(1500L, SnmpClient.computeCounterDelta(prev = 1000L, curr = 2500L, is64Bit = false))
        assertEquals(500L, SnmpClient.computeCounterDelta(prev = 10_000_000_000L, curr = 10_000_000_500L, is64Bit = true))
    }

    @Test
    fun computeCounterDelta_32BitWraparound_computesWrappedDelta() {
        val prev = 0xFFFF_FFF0L // 16 below 2^32
        val curr = 100L
        assertEquals(116L, SnmpClient.computeCounterDelta(prev = prev, curr = curr, is64Bit = false))
    }

    @Test
    fun computeCounterDelta_64BitReset_returnsZero() {
        assertEquals(0L, SnmpClient.computeCounterDelta(prev = 50_000_000_000L, curr = 1024L, is64Bit = true))
    }

    @Test
    fun computeBandwidthUtilizationPct_normalClampedAndZeroSpeed() {
        assertEquals(25.0, SnmpClient.computeBandwidthUtilizationPct(rxBps = 25_000_000.0, txBps = 10_000_000.0, speedMbps = 100L), 0.001)
        assertEquals(100.0, SnmpClient.computeBandwidthUtilizationPct(rxBps = 2_000_000_000.0, txBps = 0.0, speedMbps = 1000L), 0.001)
        assertEquals(0.0, SnmpClient.computeBandwidthUtilizationPct(rxBps = 50_000_000.0, txBps = 50_000_000.0, speedMbps = 0L), 0.001)
        assertEquals(0.0, SnmpClient.computeBandwidthUtilizationPct(rxBps = -10.0, txBps = -5.0, speedMbps = 100L), 0.001)
    }

    @Test
    fun classifyDeviceRole_identifiesVendorsAndRoles() {
        assertEquals(SnmpDeviceRole.ROUTER, SnmpClient.classifyDeviceRole("RouterOS RB4011iGS+", "Core-GW"))
        assertEquals(SnmpDeviceRole.ROUTER, SnmpClient.classifyDeviceRole("Cisco IOS Software, C2900", "R1"))
        assertEquals(SnmpDeviceRole.SWITCH, SnmpClient.classifyDeviceRole("Cisco Catalyst 2960-X Switch", "SW-ACCESS"))
        assertEquals(SnmpDeviceRole.SWITCH, SnmpClient.classifyDeviceRole("EdgeSwitch 24-Port", "USW-Core"))
        assertEquals(SnmpDeviceRole.ACCESS_POINT, SnmpClient.classifyDeviceRole("Ubiquiti airOS LiteBeam 5AC", "AP-Nord"))
        assertEquals(SnmpDeviceRole.PRINTER, SnmpClient.classifyDeviceRole("HP LaserJet Pro M404", "PRN-Bureau"))
        assertEquals(SnmpDeviceRole.SERVER, SnmpClient.classifyDeviceRole("Linux 6.1 Ubuntu 22.04 x86_64", "srv-db"))
        assertEquals(SnmpDeviceRole.OTHER, SnmpClient.classifyDeviceRole("Unknown Embedded Box", "dev-01"))
    }

    @Test
    fun formatBps_scalesAcrossUnits() {
        assertEquals("0 bps", SnmpClient.formatBps(-5.0))
        assertEquals("850 bps", SnmpClient.formatBps(850.0))
        assertEquals("42.5 kbps", SnmpClient.formatBps(42_500.0))
        assertEquals("12.34 Mbps", SnmpClient.formatBps(12_340_000.0))
        assertEquals("1.50 Gbps", SnmpClient.formatBps(1_500_000_000.0))
    }
}
