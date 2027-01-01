package com.aesoltec.afrowebserv.data.mikhmon

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class SiteTransferBundleTest {

    private val validSha256 = "a".repeat(64)

    private fun sampleSite() = MikhmonSite(
        id = "site_dakar_01",
        name = "Pylône Dakar Nord",
        ip = "192.168.88.1",
        port = 8729,
        user = "tech_ops",
        pass = "Sup3rS3cret!",
        hotspotName = "DAKAR WIFI",
        dnsName = "dakar.wifi",
        currency = "FCFA",
        useTls = true
    )

    @Test
    fun sealAndOpenBundle_roundTripsAllFieldsAndPin() {
        val payload = SiteTransferBundle.fromSite(
            site = sampleSite(),
            tlsPinSha256 = validSha256,
            referenceAzimuthDeg = "142°",
            vlans = "10,20",
            notes = "Aligné +3 dB",
            includePassword = true
        )

        val sealed = SiteTransferBundle.sealBundle(payload, "CléTerrain#2027").getOrThrow()
        val opened = SiteTransferBundle.openBundle(sealed, "CléTerrain#2027").getOrThrow()

        assertEquals("site_dakar_01", opened.id)
        assertEquals("Pylône Dakar Nord", opened.name)
        assertEquals("192.168.88.1", opened.ip)
        assertEquals(8729, opened.port)
        assertTrue(opened.useTls)
        assertEquals("Sup3rS3cret!", opened.pass)
        assertEquals(validSha256, opened.tlsPinSha256)
        assertEquals("142°", opened.referenceAzimuthDeg)
        assertEquals("10,20", opened.vlans)
        assertEquals("Aligné +3 dB", opened.notes)
    }

    @Test
    fun openBundle_rejectsWrongPassphrase() {
        val payload = SiteTransferBundle.fromSite(sampleSite(), tlsPinSha256 = validSha256)
        val sealed = SiteTransferBundle.sealBundle(payload, "BonneCle123").getOrThrow()
        val reopened = SiteTransferBundle.openBundle(sealed, "MauvaiseCle")
        assertTrue(reopened.isFailure)
    }

    @Test
    fun secretFreeShareUri_neverIncludesPasswordAndStripsInjectedPassword() {
        val payload = SiteTransferBundle.fromSite(
            site = sampleSite(),
            tlsPinSha256 = validSha256,
            referenceAzimuthDeg = "88°",
            vlans = "100",
            notes = "Relais Est",
            includePassword = true
        )
        val uri = SiteTransferBundle.toSecretFreeShareUri(payload)
        assertFalse(uri.contains("Sup3rS3cret"))
        assertFalse(uri.contains("pass="))

        // Even if someone appends pass=..., parser must discard it
        val injectedUri = "$uri&pass=InjectedSecret&password=Bad"
        val parsed = SiteTransferBundle.parseSecretFreeShareUri(injectedUri).getOrThrow()
        assertEquals("", parsed.pass)
        assertEquals("192.168.88.1", parsed.ip)
        assertEquals(8729, parsed.port)
        assertTrue(parsed.useTls)
        assertEquals(validSha256, parsed.tlsPinSha256)
        assertEquals("88°", parsed.referenceAzimuthDeg)
    }

    @Test
    fun parseSecretFreeShareUri_rejectsInvalidPinAndInvalidPort() {
        val badPin = "afrosite://v1?name=Site&ip=10.0.0.1&port=8729&pin=not_hex"
        assertTrue(SiteTransferBundle.parseSecretFreeShareUri(badPin).isFailure)

        val badPort = "afrosite://v1?name=Site&ip=10.0.0.1&port=99999"
        assertTrue(SiteTransferBundle.parseSecretFreeShareUri(badPort).isFailure)
    }

    @Test
    fun safeBundleFileName_stripsPathTraversalCharacters() {
        assertEquals("etc_passwd.afrosite", SiteTransferBundle.safeBundleFileName("../../etc/passwd"))
        assertEquals("site.afrosite", SiteTransferBundle.safeBundleFileName("   "))
    }
}
