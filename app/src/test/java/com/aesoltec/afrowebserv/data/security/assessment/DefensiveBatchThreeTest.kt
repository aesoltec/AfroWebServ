package com.aesoltec.afrowebserv.data.security.assessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefensiveBatchThreeTest {

    @Test
    fun dnsEmailAuditor_flagsPermissiveSpfMissingDmarcAndParsesDoh() {
        val dohJson = """
            {"Status":0,"Answer":[{"name":"example.org.","type":16,"data":"\"v=spf1 +all\""}]}
        """.trimIndent()
        val parsed = DnsEmailSecurityAuditor.parseDohJsonAnswers(dohJson)
        assertEquals(listOf("v=spf1 +all"), parsed)

        val report = DnsEmailSecurityAuditor.evaluateRecords(
            domain = "example.org",
            rootTxtRecords = parsed,
            dmarcTxtRecords = emptyList(),
            caaRecords = emptyList(),
            dkimSelector = "default",
            dkimTxtRecords = emptyList()
        )
        assertTrue(report.findings.any { it.recordType == "SPF" && it.severity == FindingSeverity.CRITICAL })
        assertTrue(report.findings.any { it.recordType == "DMARC" && !it.passed })
        assertTrue(report.findings.any { it.recordType == "CAA" && !it.passed })
        assertTrue(report.findings.any { it.recordType == "DKIM" && !it.passed })
        assertTrue(report.score < 50)
    }

    @Test
    fun dnsEmailAuditor_passesStrictSpfDmarcCaaAndDkim() {
        val report = DnsEmailSecurityAuditor.evaluateRecords(
            domain = "example.org",
            rootTxtRecords = listOf("v=spf1 include:_spf.example.org -all"),
            dmarcTxtRecords = listOf("v=DMARC1; p=reject; rua=mailto:dmarc@example.org"),
            caaRecords = listOf("0 issue \"letsencrypt.org\""),
            dkimSelector = "selector1",
            dkimTxtRecords = listOf("v=DKIM1; k=rsa; p=MIIBIjANBgkqhkiG9w0BAQEFAAOCAQ8A")
        )
        assertTrue(report.findings.all { it.passed })
        assertEquals(100, report.score)
    }

    @Test
    fun tlsCertAuditor_rejectsPrivateKeysAndInvalidPem() {
        val keyAttempt = TlsCertificateFileAuditor.auditPemCertificate("-----BEGIN PRIVATE KEY-----\nMIIE\n-----END PRIVATE KEY-----")
        assertNotNull(keyAttempt.error)
        assertTrue(keyAttempt.error!!.contains("JAMAIS", ignoreCase = true))

        val badPem = TlsCertificateFileAuditor.auditPemCertificate("not a certificate")
        assertNotNull(badPem.error)
    }

    @Test
    fun secretLeakAuditor_detectsAndMasksTokensWithoutLeakingRawValues() {
        val sampleAws = "AKIAIOSFODNN7EXAMPLE"
        val sampleGhp = "ghp_1234567890abcdefghijklmnopqrstuvwx"
        val sample = """
            # AWS_ACCESS_KEY_ID=ignored_placeholder
            AWS_KEY=$sampleAws
            GITHUB_TOKEN=$sampleGhp
            JWT_SECRET=short123
            DB_PASSWORD=${'$'}{ENV_SECRET}
            APP_SECRET=changeme
        """.trimIndent()

        val report = SecretLeakAndEnvAuditor.scanText(sample)
        val ids = report.findings.map { it.ruleId }.toSet()

        assertTrue("SEC-AWS-KEY" in ids)
        assertTrue("SEC-GITHUB-PAT" in ids)
        assertTrue("SEC-WEAK-JWT-SECRET" in ids)
        assertFalse(report.findings.any { it.maskedPreview.contains(sampleAws) })
        assertFalse(report.findings.any { it.maskedPreview.contains(sampleGhp) })
        assertFalse(report.findings.any { it.maskedPreview.contains("changeme") })
    }

    @Test
    fun firewallAuditor_flagsDefaultAcceptAnyAnyAdminAndDbExposure() {
        val rules = """
            # Linux & Cisco firewall export
            -P INPUT ACCEPT
            permit ip any any
            ufw allow from any to any port 22
            iptables -A INPUT -p tcp --dport 5432 -j ACCEPT
            iptables -A INPUT -p tcp --dport 23 -j ACCEPT
        """.trimIndent()

        val report = FirewallRulePolicyAuditor.analyzeRules(rules)
        val ids = report.findings.map { it.ruleId }.toSet()

        assertEquals(5, report.rulesAnalyzed)
        assertTrue("FW-DEFAULT-ACCEPT" in ids)
        assertTrue("FW-ALLOW-ANY-ANY" in ids)
        assertTrue("FW-EXPOSE-ADMIN-ANY" in ids)
        assertTrue("FW-EXPOSE-DB-ANY" in ids)
        assertTrue("FW-EXPOSE-TELNET-FTP" in ids)
        assertEquals(0, report.score)
    }

    @Test
    fun firewallAuditor_returnsFullScoreForRestrictedDropRules() {
        val rules = """
            -P INPUT DROP
            -A INPUT -s 10.0.0.0/24 -p tcp --dport 443 -j ACCEPT
            -A INPUT -m limit --limit 5/min -j LOG --log-prefix "DROP:"
        """.trimIndent()

        val report = FirewallRulePolicyAuditor.analyzeRules(rules)
        assertTrue(report.findings.isEmpty())
        assertEquals(100, report.score)
    }
}
