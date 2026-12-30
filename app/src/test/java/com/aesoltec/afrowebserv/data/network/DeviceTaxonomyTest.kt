package com.aesoltec.afrowebserv.data.network

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class DeviceTaxonomyTest {

    private fun host(
        ip: String,
        name: String = "",
        vendor: String = "",
        web: String = "",
        ports: List<Int> = emptyList(),
        upnp: String = "",
        os: String = "",
        isMikroTik: Boolean = false
    ) = ScannedHost(
        key = ip.hashCode().toLong(),
        ip = ip,
        name = name,
        vendor = vendor,
        web = web,
        ports = ports,
        upnp = upnp,
        os = os,
        isMikroTik = isMikroTik
    )

    @Test
    fun rogueDhcp_confirmedUnauthorizedIsRed() {
        val target = host(ip = "192.168.1.55", name = "TP-Link Box", ports = listOf(53, 80))
        val (type, status, note) = DeviceTaxonomy.classifyHost(
            host = target,
            authorizedDhcpIps = setOf("192.168.1.1"),
            confirmedActiveDhcpServers = mapOf("192.168.1.55" to "DHCPOFFER détecté"),
            gatewayIp = "192.168.1.1"
        )
        assertEquals(NetworkDeviceType.ROGUE_DHCP, type)
        assertEquals(DhcpStatus.ROGUE_UNAUTHORIZED, status)
        assertEquals(true, note.contains("ILLÉGALE"))
    }

    @Test
    fun authorizedDhcp_isGreen() {
        val gw = host(ip = "192.168.1.1", name = "MikroTik", isMikroTik = true, ports = listOf(53, 80, 8291))
        val (type, status, _) = DeviceTaxonomy.classifyHost(
            host = gw,
            authorizedDhcpIps = setOf("192.168.1.1"),
            confirmedActiveDhcpServers = mapOf("192.168.1.1" to "DHCPOFFER"),
            gatewayIp = "192.168.1.1"
        )
        assertEquals(NetworkDeviceType.ROUTER_GATEWAY, type)
        assertEquals(DhcpStatus.AUTHORIZED, status)
    }

    @Test
    fun dhcpCapable_idleRouterIsOrange() {
        val box = host(ip = "192.168.1.20", vendor = "TP-Link", ports = listOf(53, 80))
        val (type, status, _) = DeviceTaxonomy.classifyHost(
            host = box,
            authorizedDhcpIps = setOf("192.168.1.1"),
            confirmedActiveDhcpServers = emptyMap(),
            gatewayIp = "192.168.1.1"
        )
        assertEquals(NetworkDeviceType.DHCP_CAPABLE, type)
        assertEquals(DhcpStatus.CAPABLE_IDLE, status)
    }

    @Test
    fun manualOverrides_takeAbsolutePriority() {
        val box = host(ip = "192.168.1.55", vendor = "TP-Link", ports = listOf(53, 80))

        // Manual rogue overrides even authorized list
        val (rogueType, rogueStatus, _) = DeviceTaxonomy.classifyHost(
            host = box,
            authorizedDhcpIps = setOf("192.168.1.55"),
            confirmedActiveDhcpServers = emptyMap(),
            gatewayIp = "192.168.1.1",
            manualRogueIps = setOf("192.168.1.55")
        )
        assertEquals(NetworkDeviceType.ROGUE_DHCP, rogueType)
        assertEquals(DhcpStatus.ROGUE_UNAUTHORIZED, rogueStatus)

        // Manual authorized overrides confirmed rogue offer
        val (authType, authStatus, _) = DeviceTaxonomy.classifyHost(
            host = box,
            authorizedDhcpIps = emptySet(),
            confirmedActiveDhcpServers = mapOf("192.168.1.55" to "DHCPOFFER"),
            gatewayIp = "192.168.1.1",
            manualAuthorizedIps = setOf("192.168.1.55")
        )
        assertEquals(NetworkDeviceType.ROUTER_GATEWAY, authType)
        assertEquals(DhcpStatus.AUTHORIZED, authStatus)
    }

    @Test
    fun shortKeywordBoundaries_avoidFalsePositives() {
        val designHost = host(ip = "192.168.1.60", name = "studio-design-pc")
        val (_, designStatus, _) = DeviceTaxonomy.classifyHost(
            host = designHost,
            authorizedDhcpIps = setOf("192.168.1.1"),
            confirmedActiveDhcpServers = emptyMap(),
            gatewayIp = "192.168.1.1"
        )
        // "design" must NOT match "igd"
        assertEquals(DhcpStatus.NONE, designStatus)

        val hospitalHost = host(ip = "192.168.1.61", name = "hospital-display")
        val (hospType, _, _) = DeviceTaxonomy.classifyHost(
            host = hospitalHost,
            authorizedDhcpIps = setOf("192.168.1.1"),
            confirmedActiveDhcpServers = emptyMap(),
            gatewayIp = "192.168.1.1"
        )
        // "hospital" must NOT match "sip"
        assertNotEquals(NetworkDeviceType.VOIP_PHONE, hospType)

        val expressHost = host(ip = "192.168.1.62", name = "express-pos")
        val (exprType, _, _) = DeviceTaxonomy.classifyHost(
            host = expressHost,
            authorizedDhcpIps = setOf("192.168.1.1"),
            confirmedActiveDhcpServers = emptyMap(),
            gatewayIp = "192.168.1.1"
        )
        // "express" must NOT match "esp"
        assertNotEquals(NetworkDeviceType.CAMERA_IOT, exprType)
    }

    @Test
    fun engeniusLowercaseMatchesAccessPointAndPrivateAddressNotForcedToPhone() {
        val ap = host(ip = "192.168.1.70", vendor = "EnGenius Technologies")
        val (apType, _, _) = DeviceTaxonomy.classifyHost(
            host = ap,
            authorizedDhcpIps = setOf("192.168.1.1"),
            confirmedActiveDhcpServers = emptyMap(),
            gatewayIp = "192.168.1.1"
        )
        assertEquals(NetworkDeviceType.ACCESS_POINT, apType)

        val privateAddrHost = host(ip = "192.168.1.71", vendor = "Adresse privée")
        val (privType, _, _) = DeviceTaxonomy.classifyHost(
            host = privateAddrHost,
            authorizedDhcpIps = setOf("192.168.1.1"),
            confirmedActiveDhcpServers = emptyMap(),
            gatewayIp = "192.168.1.1"
        )
        assertNotEquals(NetworkDeviceType.PHONE_TABLET, privType)
    }
}
