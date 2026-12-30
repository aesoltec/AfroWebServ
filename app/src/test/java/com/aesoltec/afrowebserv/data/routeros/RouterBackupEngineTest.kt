package com.aesoltec.afrowebserv.data.routeros

import org.junit.Assert.assertEquals
import org.junit.Test

class RouterBackupEngineTest {

    @Test
    fun sanitizeValue_masksExpandedSensitiveKeysAndSuffixes() {
        assertEquals("***MASKED***", RouterBackupEngine.sanitizeValue("password", "s3cr3t"))
        assertEquals("***MASKED***", RouterBackupEngine.sanitizeValue("authentication-password", "abc"))
        assertEquals("***MASKED***", RouterBackupEngine.sanitizeValue("encryption-password", "def"))
        assertEquals("***MASKED***", RouterBackupEngine.sanitizeValue("snmp-community", "private"))
        assertEquals("***MASKED***", RouterBackupEngine.sanitizeValue("community", "corp-ro"))
        assertEquals("***MASKED***", RouterBackupEngine.sanitizeValue("api-key", "tok_123"))
        assertEquals("***MASKED***", RouterBackupEngine.sanitizeValue("auth-key", "k1"))
        assertEquals("***MASKED***", RouterBackupEngine.sanitizeValue("custom-device-token", "xyz"))
        assertEquals("***MASKED***", RouterBackupEngine.sanitizeValue("wireless-secret", "wpa"))
    }

    @Test
    fun sanitizeValue_preservesEmptyOrNonSensitiveValues() {
        assertEquals("", RouterBackupEngine.sanitizeValue("password", ""))
        assertEquals("ether1", RouterBackupEngine.sanitizeValue("interface", "ether1"))
        assertEquals("192.168.1.1", RouterBackupEngine.sanitizeValue("address", "192.168.1.1"))
    }
}
