package com.aesoltec.afrowebserv.data.security.assessment

import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

class DiagnosticSocketAndPcapTest {

    @Test
    fun diagnosticSocketPayloadEncodingAndFormattingWork() {
        val utf8 = DiagnosticSocketEngine.encodePayload("PING\\r\\n", hexMode = false, appendCrlf = true)
        assertArrayEquals("PING\r\n".toByteArray(Charsets.UTF_8), utf8)

        val autoCrlf = DiagnosticSocketEngine.encodePayload("GET / HTTP/1.0", hexMode = false, appendCrlf = true)
        assertArrayEquals("GET / HTTP/1.0\r\n".toByteArray(Charsets.UTF_8), autoCrlf)

        val hex = DiagnosticSocketEngine.encodePayload("48 45 4C 4C 4F", hexMode = true, appendCrlf = true)
        assertNotNull(hex)
        assertEquals("HELLO", DiagnosticSocketEngine.toPrintableAscii(hex!!))
        assertEquals("48 45 4C 4C 4F", DiagnosticSocketEngine.toHexString(hex))

        val invalidHex = DiagnosticSocketEngine.encodePayload("48 4", hexMode = true, appendCrlf = false)
        assertNull(invalidHex)
    }

    @Test
    fun diagnosticSocketEnforcesSsrfScopeAndUnprivilegedListenerBounds() = runBlocking {
        val permissiveScope = AuditScopePolicy(
            id = 1L,
            name = "LAN Test",
            organization = "AESOLTEC",
            authorizedCidrsCsv = "192.168.88.0/24",
            authorizedDomainsCsv = "",
            allowedPortsCsv = "80,443,8080",
            approverName = "Admin",
            validUntilMs = 0L,
            allowLocalPrivateNetworks = true
        )

        val tcpBlocked = DiagnosticSocketEngine.probeTcpExchange(
            rawHost = "127.0.0.1",
            port = 80,
            scope = permissiveScope,
            explicitAuthorizationConfirmed = true,
            payloadText = "GET / HTTP/1.0"
        )
        assertFalse(tcpBlocked.success)
        assertFalse(tcpBlocked.error.isNullOrBlank())

        val udpBlocked = DiagnosticSocketEngine.probeUdpExchange(
            rawHost = "127.0.0.1",
            port = 53,
            scope = permissiveScope,
            explicitAuthorizationConfirmed = true,
            payloadText = "00 01",
            hexMode = true
        )
        assertFalse(udpBlocked.success)

        val privilegedListener = DiagnosticSocketEngine.listenSingleTcpConnection(port = 80)
        assertTrue(privilegedListener.isFailure)
    }

    @Test
    fun pcapBuilderAndDissectorRoundtripHttpExchange() {
        val req = "GET /health HTTP/1.1\r\nHost: 192.168.88.1\r\n\r\n".toByteArray(Charsets.US_ASCII)
        val resp = "HTTP/1.1 200 OK\r\nContent-Length: 2\r\n\r\nOK".toByteArray(Charsets.US_ASCII)
        val exchange = SocketExchangeResult(
            success = true,
            protocol = SocketProto.TCP,
            targetHost = "192.168.88.1",
            targetPort = 80,
            latencyMs = 12L,
            bytesSent = req.size,
            bytesReceived = resp.size,
            responseAscii = String(resp, Charsets.US_ASCII),
            responseHex = DiagnosticSocketEngine.toHexString(resp),
            sentBytesRaw = req,
            receivedBytesRaw = resp
        )

        val pcapBytes = PcapInspectorEngine.buildPcapFromSocketExchange(exchange)
        val report = PcapInspectorEngine.parsePcap(pcapBytes)

        assertNull(report.error)
        assertEquals(2, report.totalPackets)
        assertEquals("Ethernet (DLT_EN10MB)", report.linkTypeLabel)
        assertEquals(2, report.protocolCounts["HTTP"])
        assertEquals(2, report.httpTransactions.size)
        assertTrue(report.httpTransactions[0].contains("GET /health HTTP/1.1"))
        assertTrue(report.httpTransactions[1].contains("HTTP/1.1 200 OK"))
        assertEquals(80, report.packets[0].dstPort)
        assertEquals("192.168.88.1", report.packets[1].srcIp)
    }

    @Test
    fun pcapDissectorExtractsDnsQueryAndRejectsMalformedHeaders() {
        val shortReport = PcapInspectorEngine.parsePcap(byteArrayOf(0x01, 0x02, 0x03))
        assertNotNull(shortReport.error)
        assertEquals(0, shortReport.totalPackets)

        val badMagic = ByteArray(24)
        val badMagicReport = PcapInspectorEngine.parsePcap(badMagic)
        assertNotNull(badMagicReport.error)

        // Build minimal DNS query payload for "wifi.zone" (QDCOUNT = 1)
        val dnsOut = ByteArrayOutputStream()
        dnsOut.write(byteArrayOf(0x12, 0x34)) // ID
        dnsOut.write(byteArrayOf(0x01, 0x00)) // Flags: standard query
        dnsOut.write(byteArrayOf(0x00, 0x01)) // QDCOUNT = 1
        dnsOut.write(byteArrayOf(0x00, 0x00, 0x00, 0x00, 0x00, 0x00)) // AN/NS/AR
        dnsOut.write(4)
        dnsOut.write("wifi".toByteArray(Charsets.US_ASCII))
        dnsOut.write(4)
        dnsOut.write("zone".toByteArray(Charsets.US_ASCII))
        dnsOut.write(0)
        dnsOut.write(byteArrayOf(0x00, 0x01, 0x00, 0x01)) // QTYPE=A, QCLASS=IN
        val dnsPayload = dnsOut.toByteArray()

        val dnsExchange = SocketExchangeResult(
            success = true,
            protocol = SocketProto.UDP,
            targetHost = "192.168.88.1",
            targetPort = 53,
            latencyMs = 5L,
            bytesSent = dnsPayload.size,
            bytesReceived = 0,
            responseAscii = "",
            responseHex = "",
            sentBytesRaw = dnsPayload,
            receivedBytesRaw = ByteArray(0)
        )
        val pcap = PcapInspectorEngine.buildPcapFromSocketExchange(dnsExchange)
        // Verify magic bytes are standard libpcap LE
        assertEquals(0xA1B2C3D4.toInt(), ByteBuffer.wrap(pcap, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int)

        val parsed = PcapInspectorEngine.parsePcap(pcap)
        assertNull(parsed.error)
        assertEquals(1, parsed.totalPackets)
        assertEquals(1, parsed.protocolCounts["DNS"])
        assertEquals(listOf("wifi.zone"), parsed.dnsQueries)
    }
}
