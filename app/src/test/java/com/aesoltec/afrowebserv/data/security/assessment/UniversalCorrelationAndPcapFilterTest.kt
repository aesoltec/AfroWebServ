package com.aesoltec.afrowebserv.data.security.assessment

import com.aesoltec.afrowebserv.data.storage.IpScanHostEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class UniversalCorrelationAndPcapFilterTest {

    @Test
    fun pcapFilterPacketsFiltersByProtocolPortIpAndSummary() {
        val packets = listOf(
            DissectedPacket(1, 1700000001L, 100L, 64, "HTTP", "10.0.2.15", 51234, "93.184.216.34", 80, "PSH ACK", "GET /api/health HTTP/1.1"),
            DissectedPacket(2, 1700000002L, 200L, 78, "DNS", "10.0.2.15", 53000, "1.1.1.1", 53, "", "intranet.example.org"),
            DissectedPacket(3, 1700000003L, 300L, 60, "SSH", "192.168.1.50", 49152, "192.168.1.10", 22, "SYN", ""),
            DissectedPacket(4, 1700000004L, 400L, 92, "TLS", "10.0.2.15", 51235, "192.168.1.10", 443, "PSH ACK", "")
        )

        val dnsOnly = PcapInspectorEngine.filterPackets(packets, protocolFilter = "DNS", queryFilter = "")
        assertEquals(1, dnsOnly.size)
        assertEquals(2, dnsOnly[0].index)

        val host10 = PcapInspectorEngine.filterPackets(packets, protocolFilter = "ALL", queryFilter = "192.168.1.10")
        assertEquals(2, host10.size)
        assertEquals(listOf(3, 4), host10.map { it.index })

        val port22Ssh = PcapInspectorEngine.filterPackets(packets, protocolFilter = "SSH", queryFilter = "22")
        assertEquals(1, port22Ssh.size)
        assertEquals(22, port22Ssh[0].dstPort)

        val healthQuery = PcapInspectorEngine.filterPackets(packets, protocolFilter = "HTTP", queryFilter = "health")
        assertEquals(1, healthQuery.size)
        assertEquals("HTTP", healthQuery[0].protocol)
    }

    @Test
    fun pcapCsvExportAppliesFiltersAndNeutralizesFormulaInjection() {
        val packets = listOf(
            DissectedPacket(1, 1700000001L, 0L, 74, "HTTP", "10.0.0.5", 40001, "10.0.0.10", 80, "PSH", "=CMD('calc')"),
            DissectedPacket(2, 1700000002L, 0L, 60, "DNS", "10.0.0.5", 40002, "8.8.8.8", 53, "", "example.com")
        )
        val report = PcapSummaryReport(
            totalPackets = 2,
            totalBytes = 134L,
            linkTypeLabel = "Ethernet (DLT_EN10MB)",
            protocolCounts = mapOf("HTTP" to 1, "DNS" to 1),
            topTalkers = listOf("10.0.0.5" to 2),
            dnsQueries = listOf("example.com"),
            httpTransactions = listOf("10.0.0.5 -> 10.0.0.10: =CMD('calc')"),
            packets = packets
        )

        val csv = PcapInspectorEngine.exportDissectedPacketsCsv(report, protocolFilter = "HTTP", queryFilter = "")
        val lines = csv.trim().lines()
        assertEquals(2, lines.size)
        assertTrue(lines[0].startsWith("index,timestamp_sec,protocol,src_ip"))
        assertTrue(lines[1].contains("\"'=CMD('calc')\""))
        assertFalse(lines[1].contains("example.com"))
    }

    @Test
    fun universalCorrelationEngineResolvesTargetsProgressAndSummaryWithoutVendorLock() {
        val hosts = listOf(
            IpScanHostEntity(sessionId = 1L, ipAddress = "10.20.30.15", hostName = "web-01", isGateway = false),
            IpScanHostEntity(sessionId = 1L, ipAddress = "10.20.30.1", hostName = "core-fw", isGateway = true)
        )

        assertEquals(
            "api.internal.local",
            UniversalPostureCorrelationEngine.resolveTargetHost(" api.internal.local ", hosts, "10.20.30.254")
        )
        assertEquals(
            "10.20.30.1",
            UniversalPostureCorrelationEngine.resolveTargetHost("", hosts, "10.20.30.254")
        )
        assertEquals(
            "10.20.30.15",
            UniversalPostureCorrelationEngine.resolveTargetHost("", listOf(hosts[0]), "10.20.30.254")
        )
        assertEquals(
            "10.20.30.254",
            UniversalPostureCorrelationEngine.resolveTargetHost("", emptyList(), "10.20.30.254")
        )

        val steps = UniversalPostureCorrelationEngine.defaultSteps().mapIndexed { idx, step ->
            when (idx) {
                0, 1 -> step.copy(status = CorrelationStepStatus.DONE)
                2 -> step.copy(status = CorrelationStepStatus.FAILED)
                3 -> step.copy(status = CorrelationStepStatus.RUNNING)
                else -> step
            }
        }
        assertEquals(0.6f, UniversalPostureCorrelationEngine.computeProgressFraction(steps), 0.001f)

        val score = AfroWebServSecurityScore(
            overallScore = 82,
            confidencePercent = 80,
            evaluatedDomainsCount = 4,
            totalDomainsCount = 5,
            domains = emptyList(),
            missingControls = emptyList(),
            methodologyNote = "Test"
        )
        val summary = UniversalPostureCorrelationEngine.buildConsolidatedSummary(
            target = "10.20.30.1",
            score = score,
            steps = steps,
            openFindingsCount = 3
        )
        assertTrue(summary.contains("Audit universel"))
        assertTrue(summary.contains("10.20.30.1"))
        assertTrue(summary.contains("82/100"))
        assertTrue(summary.contains("2/5 étapes validées"))
        assertTrue(summary.contains("1 en alerte"))
        assertTrue(summary.contains("3 constat(s) ouvert(s)"))
    }
}
