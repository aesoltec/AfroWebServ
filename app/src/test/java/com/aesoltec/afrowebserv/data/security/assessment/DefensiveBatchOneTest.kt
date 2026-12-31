package com.aesoltec.afrowebserv.data.security.assessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefensiveBatchOneTest {

    @Test
    fun passiveDnsParser_stripsWildcardsDeduplicatesAndRejectsOutOfScope() {
        val sampleJson = """
            [
              {"name_value": "*.api.example.org\nwww.example.org"},
              {"name_value": "API.example.org\nevil-other.net\nportal.example.org"},
              {"name_value": "invalid host name.example.org"}
            ]
        """.trimIndent()

        val (hosts, rawCount) = PassiveDnsReconEngine.parseCrtShJson(sampleJson, "example.org")
        assertEquals(3, rawCount)
        assertEquals(listOf("api.example.org", "portal.example.org", "www.example.org"), hosts)
    }

    @Test
    fun webHygieneEvaluator_flagsVersionsGeneratorAndSensitiveRobots() {
        val html = """<html><head><meta name="generator" content="WordPress 6.5"></head><body></body></html>"""
        val robots = """
            User-agent: *
            Disallow: /wp-admin/
            Disallow: /backup/
            Disallow: /public-assets/
        """.trimIndent()

        val findings = WebSurfaceHygieneAuditor.evaluateHygieneSignals(
            serverBanner = "nginx/1.24.0",
            poweredByBanner = "PHP/8.2",
            htmlBody = html,
            robotsStatus = 200,
            robotsBody = robots,
            securityTxtStatus = 404,
            securityTxtBody = "",
            sitemapStatus = 200
        )

        val serverFinding = findings.first { it.title.contains("Server") }
        val poweredFinding = findings.first { it.title.contains("X-Powered-By") }
        val genFinding = findings.first { it.title.contains("generator") }
        val robotsFinding = findings.first { it.title.contains("robots.txt") }
        val securityTxtFinding = findings.first { it.title.contains("security.txt") }

        assertFalse(serverFinding.passed)
        assertFalse(poweredFinding.passed)
        assertFalse(genFinding.passed)
        assertTrue(genFinding.evidence.contains("WordPress"))
        assertFalse(robotsFinding.passed)
        assertTrue(robotsFinding.evidence.contains("/wp-admin/"))
        assertFalse(securityTxtFinding.passed)
        assertEquals("WordPress 6.5", WebSurfaceHygieneAuditor.detectCmsHint(html, "PHP/8.2"))
    }

    @Test
    fun webHygieneEvaluator_passesHardenedSiteSignals() {
        val findings = WebSurfaceHygieneAuditor.evaluateHygieneSignals(
            serverBanner = "nginx",
            poweredByBanner = "",
            htmlBody = "<html><body>Clean static page</body></html>",
            robotsStatus = 200,
            robotsBody = "User-agent: *\nDisallow: /search/",
            securityTxtStatus = 200,
            securityTxtBody = "Contact: mailto:security@example.org",
            sitemapStatus = 200
        )
        assertTrue(findings.all { it.passed })
        assertEquals("Non identifié passivement", WebSurfaceHygieneAuditor.detectCmsHint("<html></html>", ""))
    }

    @Test
    fun configHardeningParser_detectsWeakSshSmbAndFirewallIgnoringComments() {
        val sampleConfig = """
            # PermitRootLogin yes
            ; SMB1Protocol = true
            PermitRootLogin yes
            PasswordAuthentication yes
            min protocol = NT1
            ufw inactive
            TLS 1.0 enabled
        """.trimIndent()

        val report = ConfigHardeningReportParser.analyzeConfigText(sampleConfig)
        val ids = report.findings.map { it.ruleId }.toSet()

        assertEquals(5, report.linesAnalyzed)
        assertTrue("SSH-ROOT-LOGIN" in ids)
        assertTrue("SSH-PASS-AUTH" in ids)
        assertTrue("SMB-V1-ENABLED" in ids)
        assertTrue("FIREWALL-OFF" in ids)
        assertTrue("LEGACY-TLS" in ids)
        assertTrue(report.score < 50)
    }

    @Test
    fun configHardeningParser_returnsFullScoreWhenClean() {
        val clean = """
            # Hardened SSH configuration
            PermitRootLogin no
            PasswordAuthentication no
            PermitEmptyPasswords no
        """.trimIndent()

        val report = ConfigHardeningReportParser.analyzeConfigText(clean)
        assertTrue(report.findings.isEmpty())
        assertEquals(100, report.score)
    }

    @Test
    fun hashAuditInspector_classifiesWeakAndModernFormatsAccurately() {
        val md5 = HashAuditInspector.inspect("d41d8cd98f00b204e9800998ecf8427e")
        assertEquals(HashStrengthRating.CRITICAL, md5.rating)
        assertFalse(md5.isSaltedFormat)

        val sha1 = HashAuditInspector.inspect("da39a3ee5e6b4b0d3255bfef95601890afd80709")
        assertEquals(HashStrengthRating.CRITICAL, sha1.rating)

        val rawSha256 = HashAuditInspector.inspect("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855")
        assertEquals(HashStrengthRating.WEAK, rawSha256.rating)

        val bcryptStrong = HashAuditInspector.inspect("\$2y\$12\$abcdefghijklmnopqrstuuABCDEFGHIJKLMNOPQRSTUVWXYZ012")
        assertEquals(HashStrengthRating.STRONG, bcryptStrong.rating)
        assertTrue(bcryptStrong.isSaltedFormat)

        val argon = HashAuditInspector.inspect("\$argon2id\$v=19\$m=65536,t=3,p=1\$c29tZXNhbHQ\$hash")
        assertEquals(HashStrengthRating.STRONG, argon.rating)
        assertTrue(argon.isSaltedFormat)
    }
}
