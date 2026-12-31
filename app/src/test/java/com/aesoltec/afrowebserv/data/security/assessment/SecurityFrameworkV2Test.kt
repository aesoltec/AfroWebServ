package com.aesoltec.afrowebserv.data.security.assessment

import com.aesoltec.afrowebserv.data.storage.SecurityFindingEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityFrameworkV2Test {

    private val clientScope = AuditScopePolicy(
        id = 1L,
        name = "Client Ouaga",
        organization = "AESOLTEC Client",
        authorizedCidrsCsv = "192.168.88.0/24, 10.20.0.0/16",
        authorizedDomainsCsv = "*.client.bf, portail.client.bf",
        allowedPortsCsv = "22,80,443,8291,8729",
        approverName = "DSI",
        validUntilMs = 0L,
        allowLocalPrivateNetworks = false
    )

    @Test
    fun scopeValidatorBlocksSsrfAndUnauthorizedTargets() {
        assertFalse(
            ScopePolicyValidator.validateTarget("192.168.88.1", clientScope, explicitAuthorizationConfirmed = false, resolveDns = false).allowed
        )
        assertFalse(
            ScopePolicyValidator.validateTarget("http://user:pass@192.168.88.1", clientScope, explicitAuthorizationConfirmed = true, resolveDns = false).allowed
        )
        assertFalse(
            ScopePolicyValidator.validateTarget("127.0.0.1", clientScope, explicitAuthorizationConfirmed = true, resolveDns = false).allowed
        )
        assertFalse(
            ScopePolicyValidator.validateTarget("http://169.254.169.254/latest/meta-data", clientScope, explicitAuthorizationConfirmed = true, resolveDns = false).allowed
        )
        assertFalse(
            ScopePolicyValidator.validateTarget("metadata.google.internal", clientScope, explicitAuthorizationConfirmed = true, resolveDns = false).allowed
        )
        assertFalse(
            ScopePolicyValidator.validateTarget("example.com", null, explicitAuthorizationConfirmed = true, resolveDns = false).allowed
        )

        val validCidr = ScopePolicyValidator.validateTarget("192.168.88.1", clientScope, explicitAuthorizationConfirmed = true, resolveDns = false)
        assertTrue(validCidr.allowed)

        val blockedPort = ScopePolicyValidator.validateTarget("https://portail.client.bf:3306", clientScope, explicitAuthorizationConfirmed = true, resolveDns = false)
        assertFalse(blockedPort.allowed)

        val validWildcard = ScopePolicyValidator.validateTarget("https://wifi.client.bf:443", clientScope, explicitAuthorizationConfirmed = true, resolveDns = false)
        assertTrue(validWildcard.allowed)

        val expiredScope = clientScope.copy(validUntilMs = 1000L)
        assertFalse(
            ScopePolicyValidator.validateTarget("192.168.88.1", expiredScope, explicitAuthorizationConfirmed = true, resolveDns = false, nowMs = 5000L).allowed
        )
    }

    @Test
    fun guardianRscAuditDetectsMisconfigsAndRedactsSecrets() {
        val sampleRsc = """
            /ip dns set allow-remote-requests=yes
            /snmp community set [ find default=yes ] name=public
            /user set admin password="1234"
            /ip service set telnet disabled=no
        """.trimIndent()

        val report = MikroTikSecurityGuardian.auditRscExport(sampleRsc, GuardianProfile.HARDENING)
        assertTrue(report.score < 60)
        assertEquals(GuardianFindingStatus.MISCONFIGURATION, report.checks.first { it.ruleId == "RSC-FW-01" }.status)
        assertEquals(GuardianFindingStatus.MISCONFIGURATION, report.checks.first { it.ruleId == "RSC-DNS-01" }.status)
        assertEquals(GuardianFindingStatus.MISCONFIGURATION, report.checks.first { it.ruleId == "RSC-SNMP-01" }.status)
        assertEquals(GuardianFindingStatus.MISCONFIGURATION, report.checks.first { it.ruleId == "RSC-AUTH-01" }.status)
        assertTrue(report.hardeningPreviewScript.contains("/system backup save"))

        val redacted = MikroTikSecurityGuardian.redactSecrets("password=\"SuperSecret99\" community=public")
        assertFalse(redacted.contains("SuperSecret99"))
        assertTrue(redacted.contains("[EXPURGÉ]"))
    }

    @Test
    fun postureScorerAndSnapshotDiffAreExplainable() {
        val partial = SecurityPostureScorer.compute(
            exposureScore = 80,
            guardianScore = 90,
            infraTlsScore = null,
            httpScore = null,
            checklistScore = 85,
            openCriticalHighCount = 2
        )
        assertEquals(3, partial.evaluatedDomainsCount)
        assertEquals(5, partial.totalDomainsCount)
        assertTrue(partial.confidencePercent in 60..75)
        assertEquals(2, partial.missingControls.size)
        assertTrue(partial.overallScore in 60..90)

        val diff = SecurityPostureScorer.computeSnapshotDiff(
            previousScore = 70,
            previousFindingsCount = 5,
            previousPortsCsv = "192.168.88.1:23,192.168.88.1:80",
            currentScore = 88,
            currentFindingsCount = 2,
            currentPortsCsv = "192.168.88.1:80,192.168.88.1:443"
        )
        assertEquals(18, diff.scoreDelta)
        assertEquals(-3, diff.findingsDelta)
        assertEquals(listOf("192.168.88.1:443"), diff.newlyOpenedPorts)
        assertEquals(listOf("192.168.88.1:23"), diff.closedPorts)
    }

    @Test
    fun sarifRoundtripAndSecretRedactedExportsWork() {
        val findings = listOf(
            SecurityFindingEntity(
                id = 1L,
                fingerprint = "GUARDIAN|ROS-SVC-01|192.168.88.1",
                ruleId = "ROS-SVC-01",
                title = "Telnet actif",
                category = "Services",
                target = "192.168.88.1",
                severity = "CRITICAL",
                workflowState = "CONFIRMED",
                sourceEngine = "MikroTik Security Guardian",
                evidence = "password=monmotdepasse token=abc123xyz",
                remediation = "Désactiver Telnet",
                cweId = "CWE-319"
            )
        )

        val sarif = SarifAndReportExporter.exportSarif210("Client Ouaga", findings)
        assertFalse(sarif.contains("monmotdepasse"))
        assertFalse(sarif.contains("abc123xyz"))
        assertTrue(sarif.contains("2.1.0"))

        val parsed = SarifAndReportExporter.parseSarif210(sarif)
        assertEquals(1, parsed.size)
        assertEquals("ROS-SVC-01", parsed[0].ruleId)
        assertEquals(FindingSeverity.HIGH, parsed[0].severity) // SARIF error -> HIGH

        val score = SecurityPostureScorer.compute(85, 90, 80, 75, 88, 1)
        val md = SarifAndReportExporter.exportMarkdownReport("Client Ouaga", score, findings)
        assertTrue(md.contains("AfroWebServ Security Score"))
        assertFalse(md.contains("monmotdepasse"))

        val csv = SarifAndReportExporter.exportFindingsCsv(findings)
        assertFalse(csv.contains("abc123xyz"))
    }
}
