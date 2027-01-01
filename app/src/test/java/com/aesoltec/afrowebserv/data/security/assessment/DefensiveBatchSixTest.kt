package com.aesoltec.afrowebserv.data.security.assessment

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class DefensiveBatchSixTest {

    @Test
    fun adGpo_detectsCriticalAndHighHardeningGaps() {
        val export = """
            Enable-SMB1Protocol = true
            RequireSecuritySignature = 0
            LDAPServerIntegrity = 1
            DONT_REQ_PREAUTH = true
            PasswordNeverExpires = true
            RestrictAnonymous = 0
            Spooler = Running
            UserAuthentication = 0
            TrustedForDelegation = true
            EnableScriptBlockLogging = 0
            EnableMulticast = 1
            Domain Admins MemberCount = 9
        """.trimIndent()

        val report = ActiveDirectoryGpoAuditor.analyzeExport(export)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertTrue(ids.contains("AD-SMBV1-ENABLED"))
        assertTrue(ids.contains("AD-SMB-SIGNING-OFF"))
        assertTrue(ids.contains("AD-LDAP-SIGNING-OFF"))
        assertTrue(ids.contains("AD-KERB-NO-PREAUTH"))
        assertTrue(ids.contains("AD-PWD-NEVER-EXPIRES"))
        assertTrue(ids.contains("AD-ANON-SAM-ENUM"))
        assertTrue(ids.contains("AD-SPOOLER-DC"))
        assertTrue(ids.contains("AD-RDP-NLA-OFF"))
        assertTrue(ids.contains("AD-UNCONSTRAINED-DELEG"))
        assertTrue(ids.contains("AD-PS-LOGGING-OFF"))
        assertTrue(ids.contains("AD-WEC-SYSLOG-OFF"))
        assertTrue(ids.contains("AD-ADMIN-SPRAWL"))
        assertEquals(0, report.score)
    }

    @Test
    fun adGpo_hardenedExportScores100() {
        val export = """
            Enable-SMB1Protocol = false
            RequireSecuritySignature = 1
            LDAPServerIntegrity = 2
            RestrictAnonymous = 1
            UserAuthentication = 1
            EnableScriptBlockLogging = 1
        """.trimIndent()
        val report = ActiveDirectoryGpoAuditor.analyzeExport(export)
        assertEquals(100, report.score)
        assertTrue(report.findings.isEmpty())
    }

    @Test
    fun sqlPolicy_detectsAntiPatternsAndRedactsPasswords() {
        val snippet = """
            val q = "SELECT * FROM users WHERE name = " + userInput
            EXEC(@sql)
            GRANT ALL PRIVILEGES ON db.* TO 'app'@'%';
            CREATE USER 'svc'@'localhost' IDENTIFIED BY 'SuperSecret123!';
            EXEC xp_cmdshell 'whoami';
            DELETE FROM logs;
            secure_file_priv = ""
            user = "sa"
        """.trimIndent()

        val report = SqlCodePolicyAuditor.analyzeSnippet(snippet)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertTrue(ids.contains("SQL-DYNAMIC-CONCAT"))
        assertTrue(ids.contains("SQL-EXEC-DYNAMIC"))
        assertTrue(ids.contains("SQL-GRANT-ALL"))
        assertTrue(ids.contains("SQL-GRANT-PUBLIC"))
        assertTrue(ids.contains("SQL-HARDCODED-PWD"))
        assertTrue(ids.contains("SQL-XP-CMDSHELL"))
        assertTrue(ids.contains("SQL-DESTRUCTIVE-NO-WHERE"))
        assertTrue(ids.contains("SQL-SECURE-FILE-PRIV"))
        assertTrue(ids.contains("SQL-SUPERUSER-APP"))

        val pwdFinding = report.findings.first { it.ruleId == "SQL-HARDCODED-PWD" }
        assertFalse(pwdFinding.evidence.contains("SuperSecret123"))
    }

    @Test
    fun webAppConfig_detectsPhpAndCsrfAndCspIssues() {
        val php = """
            display_errors = On
            expose_php = On
            allow_url_include = On
            session.cookie_httponly = 0
            session.cookie_secure = 0
            ALLOWED_HOSTS = ['*']
            Content-Security-Policy: default-src * 'unsafe-inline'
            disable_csrf = true
            register_globals = On
        """.trimIndent()

        val report = WebAppConfigPolicyAuditor.analyzeConfig(php)
        assertEquals("PHP (php.ini)", report.detectedStack)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertTrue(ids.contains("WEB-DISPLAY-ERRORS"))
        assertTrue(ids.contains("WEB-EXPOSE-PHP"))
        assertTrue(ids.contains("WEB-ALLOW-URL-INCLUDE"))
        assertTrue(ids.contains("WEB-COOKIE-NO-HTTPONLY"))
        assertTrue(ids.contains("WEB-COOKIE-NO-SECURE"))
        assertTrue(ids.contains("WEB-ALLOWED-HOSTS-WILDCARD"))
        assertTrue(ids.contains("WEB-CSP-WEAK"))
        assertTrue(ids.contains("WEB-CSRF-DISABLED"))
        assertTrue(ids.contains("WEB-REGISTER-GLOBALS"))

        val clean = """
            display_errors = Off
            expose_php = Off
            allow_url_include = Off
            session.cookie_httponly = 1
            session.cookie_secure = 1
            csrf_enabled = true
        """.trimIndent()
        val cleanReport = WebAppConfigPolicyAuditor.analyzeConfig(clean)
        assertEquals(100, cleanReport.score)
        assertTrue(cleanReport.findings.isEmpty())
    }

    @Test
    fun backupScript_detectsUnencryptedDumpAndRedactsInlinePassword() {
        val script = """
            #!/bin/bash
            mysqldump -u root -pMyDbPass123 appdb > /backups/app.sql
            chmod 777 /backups/app.sql
            md5sum /backups/app.sql > /backups/app.md5
            curl -k https://backup.internal/upload
        """.trimIndent()

        val report = BackupAndCryptoPolicyAuditor.analyzeScript(script)
        val ids = report.findings.map { it.ruleId }.toSet()
        assertTrue(ids.contains("BKP-INLINE-PASSWORD"))
        assertTrue(ids.contains("BKP-WORLD-READABLE"))
        assertTrue(ids.contains("BKP-UNENCRYPTED-DUMP"))
        assertTrue(ids.contains("BKP-NO-CHECKSUM"))
        assertTrue(ids.contains("BKP-WEAK-MD5"))
        assertTrue(ids.contains("BKP-TLS-INSECURE"))
        assertTrue(ids.contains("BKP-NO-FAIL-FAST"))

        val pwdFinding = report.findings.first { it.ruleId == "BKP-INLINE-PASSWORD" }
        assertFalse(pwdFinding.evidence.contains("MyDbPass123"))

        val clean = """
            #!/bin/bash
            set -euo pipefail
            pg_dump appdb | age -r age1example > /backups/app.sql.age
            chmod 600 /backups/app.sql.age
            sha256sum /backups/app.sql.age > /backups/app.sql.age.sha256
        """.trimIndent()
        val cleanReport = BackupAndCryptoPolicyAuditor.analyzeScript(clean)
        assertEquals(100, cleanReport.score)
        assertTrue(cleanReport.findings.isEmpty())
    }
}
