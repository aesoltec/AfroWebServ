package com.aesoltec.afrowebserv.data.report

import com.aesoltec.afrowebserv.data.telemetry.FieldMetricCategory
import com.aesoltec.afrowebserv.data.telemetry.FieldMetricEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteHandoverReportGeneratorTest {

    private fun sampleMetrics() = listOf(
        FieldMetricEntity(
            id = 1L,
            siteId = "s1",
            siteName = "Relais Plateau",
            category = FieldMetricCategory.ANTENNA_ALIGNMENT,
            targetHost = "192.0.2.10",
            rssiDbm = -58,
            snrDb = 32,
            ccqPercent = 96,
            summary = "Lien PtP stable"
        ),
        FieldMetricEntity(
            id = 2L,
            siteId = "s1",
            siteName = "Relais Plateau",
            category = FieldMetricCategory.SPEED_TEST,
            targetHost = "192.0.2.1",
            downloadMbps = 82.4,
            uploadMbps = 34.2,
            latencyMs = 14.5,
            jitterMs = 2.1,
            packetLossPct = 0,
            summary = "Débit validé"
        )
    )

    @Test
    fun summary_returnsCompliantForHealthyMetrics() {
        val summary = SiteHandoverSummary.compute(sampleMetrics())
        assertEquals(2, summary.totalRecords)
        assertEquals(-58, summary.bestRssiDbm)
        assertEquals(82.4, summary.bestDownloadMbps ?: 0.0, 0.01)
        assertEquals(0, summary.alertAndSecurityCount)
        assertEquals(HandoverValidationStatus.COMPLIANT, summary.status)
    }

    @Test
    fun summary_returnsInsufficientDataWhenEmpty() {
        val summary = SiteHandoverSummary.compute(emptyList())
        assertEquals(0, summary.totalRecords)
        assertEquals(HandoverValidationStatus.INSUFFICIENT_DATA, summary.status)
    }

    @Test
    fun summary_flagsAttentionWhenAlertsOrHighLossPresent() {
        val withAlert = sampleMetrics() + FieldMetricEntity(
            id = 3L,
            siteId = "s1",
            siteName = "Relais Plateau",
            category = FieldMetricCategory.SNMP_ALERT,
            targetHost = "192.0.2.2",
            packetLossPct = 15,
            summary = "Erreurs CRC sur eth1"
        )
        val summary = SiteHandoverSummary.compute(withAlert)
        assertEquals(1, summary.alertAndSecurityCount)
        assertEquals(15, summary.maxPacketLossPct)
        assertEquals(HandoverValidationStatus.ATTENTION, summary.status)
    }

    @Test
    fun buildHandoverHtml_escapesUntrustedFieldsAndIncludesBackupHash() {
        val html = SiteHandoverReportGenerator.buildHandoverHtml(
            SiteHandoverInput(
                siteName = "Site <script>alert(1)</script>",
                clientName = "Client & Cie",
                technicianName = "Tech \"Pro\"",
                equipmentLabel = "FortiGate / Ubiquiti",
                remarks = "RAS\n<b>note</b>",
                metrics = sampleMetrics(),
                backupFileName = "snapshot_20270101.rsc",
                backupSizeBytes = 4096L,
                backupSha256 = "abcdef0123456789abcdef0123456789abcdef"
            )
        )
        assertFalse(html.contains("<script>alert(1)</script>"))
        assertTrue(html.contains("&lt;script&gt;alert(1)&lt;/script&gt;"))
        assertTrue(html.contains("Client &amp; Cie"))
        assertTrue(html.contains("snapshot_20270101.rsc"))
        assertTrue(html.contains("SHA-256"))
    }

    @Test
    fun buildSummaryCsv_neutralizesFormulaInjection() {
        val csv = SiteHandoverReportGenerator.buildSummaryCsv(
            SiteHandoverInput(
                siteName = "Site A",
                clientName = "Client",
                technicianName = "Tech",
                equipmentLabel = "Switch",
                remarks = "",
                metrics = listOf(
                    FieldMetricEntity(
                        id = 9L,
                        siteId = "s9",
                        siteName = "=SUM(A1:A2)",
                        category = FieldMetricCategory.NET_DIAG,
                        targetHost = "198.51.100.1",
                        summary = "+CMD|' /C calc'!A0"
                    )
                )
            )
        )
        assertTrue(csv.contains("'=SUM(A1:A2)"))
        assertTrue(csv.contains("'+CMD|' /C calc'!A0"))
    }

    @Test
    fun sha256Hex_producesExpectedDigest() {
        assertEquals(
            "2cf24dba5fb0a30e26e83b2ac5b9e29e1b161e5c1fa7425e73043362938b9824",
            SiteHandoverReportGenerator.sha256Hex("hello".toByteArray(Charsets.UTF_8))
        )
    }
}
