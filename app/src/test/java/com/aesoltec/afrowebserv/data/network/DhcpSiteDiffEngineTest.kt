package com.aesoltec.afrowebserv.data.network

import com.aesoltec.afrowebserv.data.storage.IpScanHostEntity
import com.aesoltec.afrowebserv.data.storage.IpScanSessionEntity
import com.aesoltec.afrowebserv.data.storage.IpScanSessionWithHosts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DhcpSiteDiffEngineTest {

    private fun baseline(hosts: List<IpScanHostEntity>) = IpScanSessionWithHosts(
        session = IpScanSessionEntity(
            id = 42L,
            scannedAtMs = 1700000000000L,
            startIp = "192.168.10.1",
            endIp = "192.168.10.254",
            subnetCidr = "192.168.10.0/24",
            gatewayIp = "192.168.10.1",
            hostCount = hosts.size,
            summary = "Baseline"
        ),
        hosts = hosts
    )

    @Test
    fun detectsNewMissingRogueChangesAndMacSpoof() {
        val base = baseline(
            listOf(
                IpScanHostEntity(sessionId = 42L, ipAddress = "192.168.10.1", macAddress = "AA:BB:CC:DD:EE:01", hostName = "gw", dhcpStatus = DhcpStatus.AUTHORIZED.name),
                IpScanHostEntity(sessionId = 42L, ipAddress = "192.168.10.20", macAddress = "AA:BB:CC:DD:EE:20", hostName = "old-rogue", dhcpStatus = DhcpStatus.ROGUE_UNAUTHORIZED.name),
                IpScanHostEntity(sessionId = 42L, ipAddress = "192.168.10.50", macAddress = "AA:BB:CC:DD:EE:50", hostName = "nas", dhcpStatus = DhcpStatus.NONE.name)
            )
        )

        val current = listOf(
            ScannedHost(key = 1L, ip = "192.168.10.1", mac = "AA:BB:CC:DD:EE:99", name = "gw", dhcpStatus = DhcpStatus.AUTHORIZED),
            ScannedHost(key = 2L, ip = "192.168.10.77", mac = "11:22:33:44:55:66", name = "rogue-box", dhcpStatus = DhcpStatus.ROGUE_UNAUTHORIZED)
        )

        val report = DhcpSiteDiffEngine.computeDiff(base, current)
        assertTrue(report.hasChanges)
        assertEquals(listOf("192.168.10.77"), report.newHosts)
        assertEquals(listOf("192.168.10.20", "192.168.10.50"), report.missingHosts)
        assertEquals(listOf("192.168.10.77"), report.newRogueDhcpIps)
        assertEquals(listOf("192.168.10.20"), report.resolvedRogueDhcpIps)
        assertEquals(1, report.macChanges.size)
        assertEquals("192.168.10.1", report.macChanges[0].ip)
        assertEquals("AA:BB:CC:DD:EE:01", report.macChanges[0].previousMac)
        assertEquals("AA:BB:CC:DD:EE:99", report.macChanges[0].currentMac)
        assertTrue(report.summaryLine.contains("+1 Rogue DHCP"))
        assertTrue(report.summaryLine.contains("1 changement(s) MAC"))
    }

    @Test
    fun reportsNoChangesWhenSnapshotMatchesBaseline() {
        val base = baseline(
            listOf(
                IpScanHostEntity(sessionId = 42L, ipAddress = "10.0.0.1", macAddress = "00:11:22:33:44:55", dhcpStatus = DhcpStatus.AUTHORIZED.name)
            )
        )
        val current = listOf(
            ScannedHost(key = 1L, ip = "10.0.0.1", mac = "00:11:22:33:44:55", dhcpStatus = DhcpStatus.AUTHORIZED)
        )
        val report = DhcpSiteDiffEngine.computeDiff(base, current)
        assertFalse(report.hasChanges)
        assertTrue(report.summaryLine.contains("Aucun changement"))
    }
}
