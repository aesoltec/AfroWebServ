package com.aesoltec.afrowebserv.data.security.assessment

import com.aesoltec.afrowebserv.data.network.OpenPortService
import com.aesoltec.afrowebserv.data.network.PortCategory
import com.aesoltec.afrowebserv.data.network.SubnetHostPorts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityAssessmentEngineTest {

    @Test
    fun `password analyzer flags weak defaults and rewards strong entropy`() {
        val weak = PasswordStrengthEngine.analyze("admin")
        assertEquals(PasswordRating.VERY_WEAK, weak.rating)
        assertTrue(weak.warnings.isNotEmpty())

        val repeat = PasswordStrengthEngine.analyze("aaaa1111")
        assertTrue(repeat.warnings.any { it.contains("répétés", ignoreCase = true) })

        val strong = PasswordStrengthEngine.analyze("K9#mP2\$vR7!xQ4&z")
        assertTrue(strong.entropyBits >= 80.0)
        assertEquals(PasswordRating.EXCELLENT, strong.rating)
        assertTrue(strong.hasLower && strong.hasUpper && strong.hasDigits && strong.hasSymbols)
    }

    @Test
    fun `generated password respects requested length and character diversity`() {
        val generated = PasswordStrengthEngine.generateStrongPassword(length = 20, includeSymbols = true)
        assertEquals(20, generated.length)
        assertTrue(generated.any { it.isLowerCase() })
        assertTrue(generated.any { it.isUpperCase() })
        assertTrue(generated.any { it.isDigit() })
        assertTrue(generated.any { !it.isLetterOrDigit() })
    }

    @Test
    fun `http header auditor grades hardened HTTPS A+ and plain HTTP low`() {
        val hardened = HttpSecurityHeaderAuditor.evaluateHeaders(
            targetUrl = "https://portal.example.org",
            statusCode = 200,
            headersLowerCase = mapOf(
                "strict-transport-security" to "max-age=31536000; includeSubDomains",
                "content-security-policy" to "default-src 'self'",
                "x-frame-options" to "DENY",
                "x-content-type-options" to "nosniff",
                "referrer-policy" to "strict-origin-when-cross-origin",
                "permissions-policy" to "camera=(), geolocation=()"
            )
        )
        assertEquals("A+", hardened.grade)
        assertEquals(100, hardened.score)

        val insecure = HttpSecurityHeaderAuditor.evaluateHeaders(
            targetUrl = "http://router.example.org",
            statusCode = 200,
            headersLowerCase = mapOf(
                "server" to "Apache/2.4.41",
                "access-control-allow-origin" to "*"
            )
        )
        assertFalse(insecure.usesHttps)
        assertTrue(insecure.score < 50)
        assertTrue(insecure.grade == "D" || insecure.grade == "F")
    }

    @Test
    fun `exposure engine scores critical ports lower than hardened host`() {
        val hosts = listOf(
            SubnetHostPorts(
                ip = "192.168.10.1",
                ipOrder = 1L,
                hostLabel = "gw-lab",
                mac = "AA:BB:CC:DD:EE:01",
                openPorts = listOf(
                    OpenPortService(23, "Telnet", PortCategory.REMOTE_ACCESS, 5L),
                    OpenPortService(445, "SMB", PortCategory.FILE_SHARE, 6L),
                    OpenPortService(443, "HTTPS", PortCategory.WEB, 4L)
                )
            )
        )
        val report = ServiceExposureEngine.assessFromPortScanSnapshot("192.168.10.0/24", hosts)
        assertEquals(1, report.analyzedHosts)
        assertEquals(3, report.findings.size)
        assertEquals(50, report.postureScore) // 100 - 25 (Telnet) - 25 (SMB) - 0 (HTTPS)
        assertEquals(FindingSeverity.CRITICAL, report.findings.first().severity)
    }

    @Test
    fun `compliance checklist computes weighted score and neutralizes CSV formulas`() {
        val items = ComplianceChecklistEngine.defaultChecklist().map {
            when (it.id) {
                "MT-01" -> it.copy(status = CheckStatus.PASS, note = "=SUM(A1)") // weight 10
                "MT-02" -> it.copy(status = CheckStatus.FAIL) // weight 10
                "BK-02" -> it.copy(status = CheckStatus.NA)
                else -> it.copy(status = CheckStatus.PENDING)
            }
        }
        val summary = ComplianceChecklistEngine.computeScore(items)
        assertEquals(50, summary.scorePercent)
        assertEquals(1, summary.passedCount)
        assertEquals(1, summary.failedCount)
        assertEquals(1, summary.naCount)

        val csv = ComplianceChecklistEngine.exportCsv("=Lab", "Alice", items, summary)
        assertTrue(csv.contains("\"'=Lab\""))
        assertTrue(csv.contains("\"'=SUM(A1)\""))

        val txt = ComplianceChecklistEngine.exportTextReport("Lab", "Alice", items, summary)
        assertTrue(txt.contains("POINTS NON CONFORMES PRIORITAIRES"))
        assertTrue(txt.contains("MT-02"))
    }
}
