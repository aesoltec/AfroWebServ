package com.aesoltec.afrowebserv.data.security.assessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DefensiveBatchTwoTest {

    @Test
    fun databasePolicyAuditor_detectsRisksAndRedactsUriSecrets() {
        val sample = """
            # commented trust line
            host all all 0.0.0.0/0 trust
            bind-address = 0.0.0.0
            ssl = off
            DATABASE_URL=postgres://admin:SuperSecretPass99@db.internal:5432/prod
        """.trimIndent()

        val report = DatabaseExposurePolicyAuditor.analyzeConfig(sample)
        val ids = report.findings.map { it.ruleId }.toSet()

        assertEquals(4, report.linesAnalyzed)
        assertTrue("PG-TRUST-AUTH" in ids)
        assertTrue("DB-BIND-ALL" in ids)
        assertTrue("PG-SSL-OFF" in ids)
        assertTrue("DB-URI-CREDS" in ids)
        assertTrue(report.detectedEngines.contains("PostgreSQL"))
        val uriFinding = report.findings.first { it.ruleId == "DB-URI-CREDS" }
        assertFalse(uriFinding.evidence.contains("SuperSecretPass99"))
        assertTrue(uriFinding.evidence.contains("***"))
    }

    @Test
    fun databasePolicyAuditor_flagsRedisMissingRequirepass() {
        val redis = """
            bind 0.0.0.0
            protected-mode no
        """.trimIndent()
        val report = DatabaseExposurePolicyAuditor.analyzeConfig(redis)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertTrue("REDIS-PROTECTED-OFF" in ids)
        assertTrue("REDIS-NO-AUTH" in ids)
    }

    @Test
    fun openApiAuditor_detectsHttpUnauthAdminAndSecretInQuery() {
        val spec = """
            {
              "openapi": "3.0.3",
              "info": { "title": "Orders API" },
              "servers": [{ "url": "http://api.example.org/v1" }],
              "paths": {
                "/admin/users": {
                  "get": {
                    "parameters": [
                      { "name": "api_key", "in": "query" }
                    ],
                    "responses": { "200": { "description": "OK" } }
                  }
                }
              }
            }
        """.trimIndent()

        val report = ApiAndOpenApiPolicyAuditor.analyzeOpenApiJson(spec)
        assertNull(report.error)
        assertEquals("Orders API", report.specTitle)
        assertEquals(1, report.endpointsCount)
        val ids = report.findings.map { it.ruleId }
        assertTrue(ids.contains("API-CLEARTEXT-SERVER"))
        assertTrue(ids.contains("API-NO-SEC-SCHEMES"))
        assertTrue(ids.any { it.startsWith("API-UNAUTH-SENSITIVE") })
        assertTrue(ids.any { it.startsWith("API-SECRET-IN-URL") })
        assertTrue(ids.contains("API-NO-RATE-LIMIT-DOC"))
    }

    @Test
    fun openApiAuditor_passesHardenedSpec() {
        val spec = """
            {
              "openapi": "3.1.0",
              "info": { "title": "Hardened API" },
              "servers": [{ "url": "https://api.example.org/v1" }],
              "security": [{ "bearerAuth": [] }],
              "components": {
                "securitySchemes": {
                  "bearerAuth": { "type": "http", "scheme": "bearer" }
                }
              },
              "paths": {
                "/items": {
                  "get": {
                    "responses": {
                      "200": { "description": "OK" },
                      "429": { "description": "Rate limited" }
                    }
                  }
                }
              }
            }
        """.trimIndent()

        val report = ApiAndOpenApiPolicyAuditor.analyzeOpenApiJson(spec)
        assertNull(report.error)
        assertTrue(report.findings.isEmpty())
        assertEquals(100, report.score)
    }

    @Test
    fun wifiLanPolicyAuditor_flagsWepWpsLlmnrAndDaiOff() {
        val sample = """
            # AP audit summary
            encryption = WEP
            WPS = enabled
            LLMNR = yes
            DHCP Snooping = disabled
        """.trimIndent()

        val report = WifiSecurityPolicyAuditor.auditPolicyText(sample)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertEquals(4, report.entriesEvaluated)
        assertTrue("WIFI-WEP" in ids)
        assertTrue("WIFI-WPS-ON" in ids)
        assertTrue("LAN-LLMNR-ON" in ids)
        assertTrue("LAN-DAI-SNOOP-OFF" in ids)
        assertTrue(report.score < 40)
    }

    @Test
    fun authPolicyAuditor_flagsShortPasswordsNoMfaNoLockoutAndLegacyKerberos() {
        val sample = """
            MinimumPasswordLength = 8
            LockoutThreshold = 0
            MFA = optional
            LmCompatibilityLevel = 2
            encTypes = rc4-hmac
            fail2ban = disabled
            ClientAliveInterval = 0
        """.trimIndent()

        val report = SshAndAuthPolicyAuditor.auditPolicyText(sample)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertEquals(7, report.linesAnalyzed)
        assertTrue("AUTH-MIN-LEN" in ids)
        assertTrue("AUTH-LOCKOUT-OFF" in ids)
        assertTrue("AUTH-MFA-OFF" in ids)
        assertTrue("AD-LM-NTLM-WEAK" in ids)
        assertTrue("AD-KERB-WEAK" in ids)
        assertTrue("AUTH-BRUTEFORCE-DEF-OFF" in ids)
        assertTrue("AUTH-NO-TIMEOUT" in ids)
        assertEquals(0, report.score)
    }
}
