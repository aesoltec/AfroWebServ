package com.aesoltec.afrowebserv.data.routeros

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ApiSslProvisionerTest {

    @Test
    fun sanitizeCertName_removesUnsafeCharacters() {
        val clean = ApiSslProvisioner.sanitizeCertName("afro cert; /system reboot")
        assertTrue(ApiSslProvisioner.isValidCertName(clean))
        assertFalse(clean.contains(";"))
        assertFalse(clean.contains(" "))
        assertFalse(clean.contains("/"))
    }

    @Test
    fun isValidCidr_validatesIpv4Ranges() {
        assertTrue(ApiSslProvisioner.isValidCidr("192.168.88.0/24"))
        assertTrue(ApiSslProvisioner.isValidCidr("10.0.0.0/8"))
        assertFalse(ApiSslProvisioner.isValidCidr("999.0.0.1/24"))
        assertFalse(ApiSslProvisioner.isValidCidr("192.168.88.0/40"))
        assertFalse(ApiSslProvisioner.isValidCidr("192.168.88.0/0"))
        assertFalse(ApiSslProvisioner.isValidCidr("not-a-cidr"))
    }

    @Test
    fun buildEnableApiSslScript_includesCertAndRestrictionWhenRequested() {
        val script = ApiSslProvisioner.buildEnableApiSslScript(
            certName = "site-a-tls",
            createNewCert = true,
            restrictPlaintextApi = true,
            allowedPlaintextSubnet = "10.10.0.0/16",
            apiSslPort = 8729
        )
        assertTrue(script.contains("/certificate add name=site-a-tls"))
        assertTrue(script.contains("/certificate sign site-a-tls"))
        assertTrue(script.contains("/ip service set api-ssl disabled=no port=8729 certificate=site-a-tls"))
        assertTrue(script.contains("/ip service set api address=10.10.0.0/16"))
    }

    @Test
    fun buildEnableApiSslScript_skipsCertCreationWhenReusingExisting() {
        val script = ApiSslProvisioner.buildEnableApiSslScript(
            certName = "existing-cert",
            createNewCert = false,
            restrictPlaintextApi = false,
            allowedPlaintextSubnet = "192.168.88.0/24"
        )
        assertFalse(script.contains("/certificate add"))
        assertFalse(script.contains("/ip service set api address="))
        assertTrue(script.contains("certificate=existing-cert"))
    }
}
