package com.aesoltec.afrowebserv.data.printer

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream

class EscPosCommandBuilderTest {

    @Test
    fun `sanitizeAscii transliterates French accents and smart punctuation`() {
        val input = "Réseau prête · débit → 100% — «Cœur»"
        val clean = EscPosCommandBuilder.sanitizeAscii(input)
        assertEquals("Reseau prete - debit -> 100% - \"Coeur\"", clean)
        assertTrue(clean.all { it.code in 0x20..0x7E })
    }

    @Test
    fun `buildTestTicket starts with ESC init and ends with partial cut when enabled`() {
        val bytes = EscPosCommandBuilder.buildTestTicket(
            paperWidth = PaperWidth.MM_58,
            autoCut = true,
            printQr = true,
            printerLabel = "Xprinter-58"
        )
        assertTrue(bytes.size > 40)
        // Starts with ESC @ (0x1B 0x40)
        assertEquals(0x1B.toByte(), bytes[0])
        assertEquals(0x40.toByte(), bytes[1])
        // Ends with GS V 66 0 (0x1D 0x56 0x42 0x00)
        assertEquals(0x1D.toByte(), bytes[bytes.size - 4])
        assertEquals(0x56.toByte(), bytes[bytes.size - 3])
        assertEquals(0x42.toByte(), bytes[bytes.size - 2])
        assertEquals(0x00.toByte(), bytes[bytes.size - 1])
        // Contains GS ( k QR command (0x1D 0x28 0x6B)
        assertTrue(containsSequence(bytes, byteArrayOf(0x1D, 0x28, 0x6B)))
    }

    @Test
    fun `buildVoucherTicket omits cut and QR when disabled`() {
        val voucher = PrintableVoucher(
            code = "WIFI-9K2M",
            password = "PASS123",
            profile = "Invité 24h",
            duration = "24h",
            ssid = "AESOLTEC-GUEST",
            portalUrl = "http://wifi.zone"
        )
        val bytes = EscPosCommandBuilder.buildVoucherTicket(
            voucher = voucher,
            paperWidth = PaperWidth.MM_80,
            autoCut = false,
            printQr = false,
            headerTitle = "ACCES RESEAU"
        )
        assertFalse(containsSequence(bytes, byteArrayOf(0x1D, 0x56, 0x42, 0x00)))
        assertFalse(containsSequence(bytes, byteArrayOf(0x1D, 0x28, 0x6B)))
        val ascii = String(bytes, Charsets.US_ASCII)
        assertTrue(ascii.contains("WIFI-9K2M"))
        assertTrue(ascii.contains("PASS123"))
        assertTrue(ascii.contains("Invite 24h"))
    }

    @Test
    fun `buildVoucherBatch handles empty and multi voucher batches`() {
        assertEquals(0, EscPosCommandBuilder.buildVoucherBatch(emptyList()).size)
        val list = listOf(
            PrintableVoucher(code = "CODE-01", duration = "1h"),
            PrintableVoucher(code = "CODE-02", duration = "2h")
        )
        val bytes = EscPosCommandBuilder.buildVoucherBatch(list, PaperWidth.MM_58, autoCut = true, printQr = true)
        val ascii = String(bytes, Charsets.US_ASCII)
        assertTrue(ascii.contains("CODE-01"))
        assertTrue(ascii.contains("CODE-02"))
        assertTrue(ascii.contains("- - - - -"))
    }

    @Test
    fun `buildScanReportTicket highlights rogue DHCP hosts`() {
        val report = PrintableScanReport(
            subnet = "192.168.1.1 -> 192.168.1.254",
            timestampLabel = "30/12/2026 11:00",
            totalHosts = 2,
            rogueDhcpCount = 1,
            gatewayIp = "192.168.1.1",
            hosts = listOf(
                PrintableScanHost("192.168.1.1", "gw-main", "AA:BB:CC:DD:EE:01", "MikroTik", "Routeur", "AUTH_DHCP"),
                PrintableScanHost("192.168.1.250", "routeur-pirate", "11:22:33:44:55:66", "TP-Link", "Routeur", "ROGUE_DHCP")
            )
        )
        val bytes = EscPosCommandBuilder.buildScanReportTicket(report, PaperWidth.MM_58, autoCut = true)
        val ascii = String(bytes, Charsets.US_ASCII)
        assertTrue(ascii.contains("ALERTE DHCP ROGUE"))
        assertTrue(ascii.contains("[!ROGUE]"))
        assertTrue(ascii.contains("[DHCP]"))
        assertTrue(ascii.contains("192.168.1.250"))
    }

    @Test
    fun `wrapText and padBetween obey exact paper column width`() {
        val wrapped = EscPosCommandBuilder.wrapText("Ceci est une phrase longue pour ticket 58mm", PaperWidth.MM_58.columns)
        assertTrue(wrapped.all { it.length <= PaperWidth.MM_58.columns })
        val padded = EscPosCommandBuilder.padBetween("Hotes", "42", PaperWidth.MM_80)
        assertEquals(PaperWidth.MM_80.columns, padded.length)
        assertTrue(padded.startsWith("Hotes") && padded.endsWith("42"))
    }

    @Test
    fun `writeQrCode encodes correct store length header`() {
        val out = ByteArrayOutputStream()
        EscPosCommandBuilder.writeQrCode(out, "HELLO", moduleSize = 5)
        val bytes = out.toByteArray()
        assertTrue(containsSequence(bytes, byteArrayOf(0x1D, 0x28, 0x6B, 0x08, 0x00, 0x31, 0x50, 0x30)))
    }

    private fun containsSequence(haystack: ByteArray, needle: ByteArray): Boolean {
        if (needle.isEmpty() || haystack.size < needle.size) return false
        for (i in 0..(haystack.size - needle.size)) {
            var match = true
            for (j in needle.indices) {
                if (haystack[i + j] != needle[j]) {
                    match = false
                    break
                }
            }
            if (match) return true
        }
        return false
    }
}
