package com.aesoltec.afrowebserv.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class NetsUtilTest {

    @Test
    fun ipv4ToInt_parsesValidAndRejectsInvalid() {
        assertEquals(0xC0A80101.toInt(), NetsUtil.ipv4ToInt("192.168.1.1"))
        assertEquals(0x0A000001, NetsUtil.ipv4ToInt("10.0.0.1"))
        assertNull(NetsUtil.ipv4ToInt("256.0.0.1"))
        assertNull(NetsUtil.ipv4ToInt("192.168.1"))
        assertNull(NetsUtil.ipv4ToInt("not-an-ip"))
    }

    @Test
    fun netmaskToPrefixLength_handlesContiguousAndRejectsNonContiguous() {
        assertEquals(24, NetsUtil.netmaskToPrefixLength("255.255.255.0"))
        assertEquals(22, NetsUtil.netmaskToPrefixLength("255.255.252.0"))
        assertEquals(16, NetsUtil.netmaskToPrefixLength("255.255.0.0"))
        assertEquals(30, NetsUtil.netmaskToPrefixLength("255.255.255.252"))
        assertEquals(32, NetsUtil.netmaskToPrefixLength("255.255.255.255"))
        assertNull(NetsUtil.netmaskToPrefixLength("255.0.255.0"))
        assertNull(NetsUtil.netmaskToPrefixLength("invalid"))
    }

    @Test
    fun isIpInSubnet_respectsCidrPrefix() {
        assertTrue(NetsUtil.isIpInSubnet("192.168.1.42", "192.168.1.1", "255.255.255.0"))
        assertFalse(NetsUtil.isIpInSubnet("192.168.2.42", "192.168.1.1", "255.255.255.0"))

        // /22 spans 192.168.0.0 .. 192.168.3.255
        assertTrue(NetsUtil.isIpInSubnet("192.168.3.10", "192.168.1.1", "255.255.252.0"))
        assertFalse(NetsUtil.isIpInSubnet("192.168.4.10", "192.168.1.1", "255.255.252.0"))

        // /16
        assertTrue(NetsUtil.isIpInSubnet("10.20.99.5", "10.20.1.1", "255.255.0.0"))
        assertFalse(NetsUtil.isIpInSubnet("10.21.1.5", "10.20.1.1", "255.255.0.0"))

        // /30
        assertTrue(NetsUtil.isIpInSubnet("172.16.0.2", "172.16.0.1", "255.255.255.252"))
        assertFalse(NetsUtil.isIpInSubnet("172.16.0.5", "172.16.0.1", "255.255.255.252"))
    }

    @Test
    fun computeBroadcastAddress_calculatesCorrectBroadcast() {
        assertEquals("192.168.1.255", NetsUtil.computeBroadcastAddress("192.168.1.42", "255.255.255.0"))
        assertEquals("192.168.3.255", NetsUtil.computeBroadcastAddress("192.168.1.42", "255.255.252.0"))
        assertEquals("172.16.0.3", NetsUtil.computeBroadcastAddress("172.16.0.1", "255.255.255.252"))
        assertNull(NetsUtil.computeBroadcastAddress("bad", "255.255.255.0"))
    }

    @Test
    fun isSafeHostOrIp_validatesStrictIpv4Ipv6AndHostnames() {
        // Valid IPv4
        assertTrue(NetsUtil.isSafeHostOrIp("192.168.1.1"))
        assertTrue(NetsUtil.isSafeHostOrIp("8.8.8.8"))
        assertFalse(NetsUtil.isSafeHostOrIp("999.168.1.1"))

        // Valid IPv6
        assertTrue(NetsUtil.isSafeHostOrIp("::1"))
        assertTrue(NetsUtil.isSafeHostOrIp("2001:db8::1"))
        assertTrue(NetsUtil.isSafeHostOrIp("[2001:db8::1]"))
        assertTrue(NetsUtil.isSafeHostOrIp("fe80::1%wlan0"))
        assertTrue(NetsUtil.isSafeHostOrIp("2001:0db8:0000:0000:0000:ff00:0042:8329"))

        // Invalid IPv6 / injection / flags
        assertFalse(NetsUtil.isSafeHostOrIp("::::"))
        assertFalse(NetsUtil.isSafeHostOrIp("2001::1::2"))
        assertFalse(NetsUtil.isSafeHostOrIp("[2001:db8::1"))
        assertFalse(NetsUtil.isSafeHostOrIp("2001:db8::1]"))
        assertFalse(NetsUtil.isSafeHostOrIp("2001:db8:1:2:3:4:5:6:7"))
        assertFalse(NetsUtil.isSafeHostOrIp("-c 4 8.8.8.8"))
        assertFalse(NetsUtil.isSafeHostOrIp("8.8.8.8;id"))

        // Valid / invalid hostnames
        assertTrue(NetsUtil.isSafeHostOrIp("router.lan"))
        assertTrue(NetsUtil.isSafeHostOrIp("dns.google"))
        assertFalse(NetsUtil.isSafeHostOrIp("-badhost"))
        assertFalse(NetsUtil.isSafeHostOrIp(""))
    }

    @Test
    fun isPrivateOrLocalAddress_detectsRfc1918AndCgnat() {
        assertTrue(NetsUtil.isPrivateOrLocalAddress("192.168.1.1"))
        assertTrue(NetsUtil.isPrivateOrLocalAddress("10.0.0.5"))
        assertTrue(NetsUtil.isPrivateOrLocalAddress("172.16.10.2"))
        assertTrue(NetsUtil.isPrivateOrLocalAddress("100.64.0.1"))
        assertTrue(NetsUtil.isPrivateOrLocalAddress("localhost"))
        assertFalse(NetsUtil.isPrivateOrLocalAddress("8.8.8.8"))
        assertFalse(NetsUtil.isPrivateOrLocalAddress("172.32.0.1"))
    }

    @Test
    fun cidrHelpers_handleArbitraryPrefixes() {
        assertTrue(NetsUtil.isIpInCidr("192.168.3.10", "192.168.0.0/22"))
        assertFalse(NetsUtil.isIpInCidr("192.168.4.1", "192.168.0.0/22"))
        assertTrue(NetsUtil.isIpInCidr("10.0.0.70", "10.0.0.64/26"))
        assertFalse(NetsUtil.isIpInCidr("10.0.0.130", "10.0.0.64/26"))
        assertEquals("192.168.10.", NetsUtil.slash24Prefix("192.168.10.0/24"))
        assertEquals("10.5.2.", NetsUtil.slash24Prefix("10.5.2.0/22"))

        val s26 = NetsUtil.enumerateCidrHosts("10.0.0.64/26", maxHosts = 254)
        assertEquals(62, s26.size)
        assertEquals("10.0.0.65", s26.first())
        assertEquals("10.0.0.126", s26.last())

        val s22 = NetsUtil.enumerateCidrHosts("192.168.1.50/22", maxHosts = 254)
        assertEquals(254, s22.size)
    }
}
