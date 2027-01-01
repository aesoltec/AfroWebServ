package com.aesoltec.afrowebserv.data.telemetry

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class FieldTelemetryHmacSignerTest {

    @Test
    fun `signPayload and verifySignature match deterministic HMAC-SHA256`() {
        val secret = "unit-test-hmac-key"
        val ts = 1_767_225_600L
        val body = """{"records":[{"id":1,"metric":-62.5}]}"""

        val sig = FieldTelemetryHmacSigner.signPayload(secret, ts, body)
        assertTrue(sig.startsWith(FieldTelemetryHmacSigner.SIGNATURE_PREFIX))
        assertEquals(FieldTelemetryHmacSigner.SIGNATURE_PREFIX.length + 64, sig.length)
        assertEquals(sig, FieldTelemetryHmacSigner.signPayload(secret, ts, body))

        assertTrue(FieldTelemetryHmacSigner.verifySignature(secret, ts, body, sig))
        assertTrue(FieldTelemetryHmacSigner.verifySignature(secret, ts, body, "  $sig  "))
        assertFalse(FieldTelemetryHmacSigner.verifySignature("wrong-secret", ts, body, sig))
        assertFalse(FieldTelemetryHmacSigner.verifySignature(secret, ts + 1, body, sig))
        assertFalse(FieldTelemetryHmacSigner.verifySignature(secret, ts, "$body ", sig))
        assertFalse(FieldTelemetryHmacSigner.verifySignature("", ts, body, sig))
        assertFalse(FieldTelemetryHmacSigner.verifySignature(secret, ts, body, ""))
    }

    @Test
    fun `buildIdempotencyKey is order-independent and timestamp-sensitive`() {
        val k1 = FieldTelemetryHmacSigner.buildIdempotencyKey(listOf(3L, 1L, 2L), 1000L)
        val k2 = FieldTelemetryHmacSigner.buildIdempotencyKey(listOf(1L, 2L, 3L), 1000L)
        val k3 = FieldTelemetryHmacSigner.buildIdempotencyKey(listOf(1L, 2L, 3L), 1001L)

        assertEquals(24, k1.length)
        assertEquals(k1, k2)
        assertNotEquals(k1, k3)
    }

    @Test
    fun `only HTTP 200 and 201 confirm sync while timeouts 429 and 5xx retry`() {
        assertTrue(FieldTelemetryHmacSigner.isConfirmedSuccessStatus(200))
        assertTrue(FieldTelemetryHmacSigner.isConfirmedSuccessStatus(201))
        assertFalse(FieldTelemetryHmacSigner.isConfirmedSuccessStatus(202))
        assertFalse(FieldTelemetryHmacSigner.isConfirmedSuccessStatus(204))
        assertFalse(FieldTelemetryHmacSigner.isConfirmedSuccessStatus(302))
        assertFalse(FieldTelemetryHmacSigner.isConfirmedSuccessStatus(400))
        assertFalse(FieldTelemetryHmacSigner.isConfirmedSuccessStatus(401))
        assertFalse(FieldTelemetryHmacSigner.isConfirmedSuccessStatus(500))

        assertTrue(FieldTelemetryHmacSigner.isRetryableStatus(408))
        assertTrue(FieldTelemetryHmacSigner.isRetryableStatus(429))
        assertTrue(FieldTelemetryHmacSigner.isRetryableStatus(500))
        assertTrue(FieldTelemetryHmacSigner.isRetryableStatus(503))
        assertFalse(FieldTelemetryHmacSigner.isRetryableStatus(400))
        assertFalse(FieldTelemetryHmacSigner.isRetryableStatus(401))
        assertFalse(FieldTelemetryHmacSigner.isRetryableStatus(403))
        assertFalse(FieldTelemetryHmacSigner.isRetryableStatus(404))
    }

    @Test
    fun `validateHttpsWebhookUrl enforces HTTPS and blocks embedded credentials and local hosts`() {
        assertNull(FieldTelemetryHmacSigner.validateHttpsWebhookUrl("https://noc.example.org/ingest"))
        assertNull(FieldTelemetryHmacSigner.validateHttpsWebhookUrl("https://telemetry.aesoltec.net:8443/v1/logs"))

        assertNotNull(FieldTelemetryHmacSigner.validateHttpsWebhookUrl(""))
        assertNotNull(FieldTelemetryHmacSigner.validateHttpsWebhookUrl("http://noc.example.org/ingest"))
        assertNotNull(FieldTelemetryHmacSigner.validateHttpsWebhookUrl("https://user:pass@noc.example.org/ingest"))
        assertNotNull(FieldTelemetryHmacSigner.validateHttpsWebhookUrl("https://localhost/ingest"))
        assertNotNull(FieldTelemetryHmacSigner.validateHttpsWebhookUrl("https://sub.localhost/ingest"))
        assertNotNull(FieldTelemetryHmacSigner.validateHttpsWebhookUrl("https://127.0.0.1/ingest"))
        assertNotNull(FieldTelemetryHmacSigner.validateHttpsWebhookUrl("https://0.0.0.0/ingest"))
        assertNotNull(FieldTelemetryHmacSigner.validateHttpsWebhookUrl("https://169.254.169.254/latest/meta-data"))
        assertNotNull(FieldTelemetryHmacSigner.validateHttpsWebhookUrl("https://[::1]/ingest"))
    }

    @Test
    fun `validateHttpsWebhookUrl gates private RFC1918 and CGNAT hosts behind opt-in`() {
        val privateHosts = listOf(
            "https://10.0.0.5/ingest",
            "https://172.16.10.2/ingest",
            "https://192.168.1.250/ingest",
            "https://100.64.0.10/ingest"
        )
        for (url in privateHosts) {
            assertNotNull("Expected blocked by default: $url", FieldTelemetryHmacSigner.validateHttpsWebhookUrl(url, allowPrivateHost = false))
            assertNull("Expected allowed with opt-in: $url", FieldTelemetryHmacSigner.validateHttpsWebhookUrl(url, allowPrivateHost = true))
        }
        // Loopback and cloud metadata stay blocked even with allowPrivateHost = true
        assertNotNull(FieldTelemetryHmacSigner.validateHttpsWebhookUrl("https://127.0.0.1/ingest", allowPrivateHost = true))
        assertNotNull(FieldTelemetryHmacSigner.validateHttpsWebhookUrl("https://169.254.169.254/ingest", allowPrivateHost = true))
        assertNotNull(FieldTelemetryHmacSigner.validateHttpsWebhookUrl("https://localhost/ingest", allowPrivateHost = true))
    }
}
