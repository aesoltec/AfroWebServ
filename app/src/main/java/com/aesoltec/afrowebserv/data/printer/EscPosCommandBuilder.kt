package com.aesoltec.afrowebserv.data.printer

import java.io.ByteArrayOutputStream
import java.text.Normalizer
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PaperWidth(val mm: Int, val columns: Int, val label: String) {
    MM_58(58, 32, "58 mm (32 col)"),
    MM_80(80, 48, "80 mm (48 col)");

    companion object {
        fun fromMm(mm: Int): PaperWidth = entries.firstOrNull { it.mm == mm } ?: MM_58
    }
}

data class PrintableVoucher(
    val code: String,
    val password: String = "",
    val profile: String = "",
    val duration: String = "",
    val ssid: String = "",
    val portalUrl: String = "",
    val note: String = ""
)

data class PrintableScanHost(
    val ip: String,
    val hostname: String = "",
    val mac: String = "",
    val vendor: String = "",
    val deviceType: String = "",
    val dhcpRole: String = ""
)

data class PrintableScanReport(
    val subnet: String,
    val timestampLabel: String,
    val totalHosts: Int,
    val rogueDhcpCount: Int,
    val gatewayIp: String = "",
    val hosts: List<PrintableScanHost>
)

/**
 * Constructeur natif de commandes thermiques ESC/POS (sans dépendance tierce).
 * Supporte papier 58 mm (32 colonnes) et 80 mm (48 colonnes), texte gras/centré/double taille,
 * codes QR natifs (GS ( k, Modèle 2), avance papier et coupe partielle.
 */
object EscPosCommandBuilder {

    private val CMD_INIT = byteArrayOf(0x1B, 0x40) // ESC @
    private val CMD_ALIGN_LEFT = byteArrayOf(0x1B, 0x61, 0x00) // ESC a 0
    private val CMD_ALIGN_CENTER = byteArrayOf(0x1B, 0x61, 0x01) // ESC a 1
    private val CMD_BOLD_ON = byteArrayOf(0x1B, 0x45, 0x01) // ESC E 1
    private val CMD_BOLD_OFF = byteArrayOf(0x1B, 0x45, 0x00) // ESC E 0
    private val CMD_SIZE_NORMAL = byteArrayOf(0x1D, 0x21, 0x00) // GS ! 0
    private val CMD_SIZE_DOUBLE_H = byteArrayOf(0x1D, 0x21, 0x01) // GS ! 1
    private val CMD_SIZE_DOUBLE_WH = byteArrayOf(0x1D, 0x21, 0x11) // GS ! 17
    private val CMD_PARTIAL_CUT = byteArrayOf(0x1D, 0x56, 0x42, 0x00) // GS V 66 0

    private val DIACRITICS_REGEX = Regex("\\p{InCombiningDiacriticalMarks}+")

    fun buildTestTicket(
        paperWidth: PaperWidth = PaperWidth.MM_58,
        autoCut: Boolean = true,
        printQr: Boolean = true,
        printerLabel: String = "Imprimante ESC/POS"
    ): ByteArray {
        val out = ByteArrayOutputStream()
        val now = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date())
        out.write(CMD_INIT)
        out.write(CMD_ALIGN_CENTER)
        out.write(CMD_BOLD_ON)
        out.write(CMD_SIZE_DOUBLE_H)
        writeLine(out, "AFROWEBSERV")
        out.write(CMD_SIZE_NORMAL)
        out.write(CMD_BOLD_OFF)
        writeLine(out, "Test Impression Thermique")
        writeRule(out, paperWidth, '=')
        out.write(CMD_ALIGN_LEFT)
        writeWrapped(out, "Peripherique : $printerLabel", paperWidth)
        writeLine(out, padBetween("Largeur", paperWidth.label, paperWidth))
        writeLine(out, padBetween("Date", now, paperWidth))
        writeLine(out, padBetween("Coupe auto", if (autoCut) "OUI" else "NON", paperWidth))
        writeLine(out, padBetween("QR Code", if (printQr) "OUI" else "NON", paperWidth))
        writeRule(out, paperWidth, '-')
        out.write(CMD_ALIGN_CENTER)
        writeWrapped(out, "Accents test : e a c o u", paperWidth)
        writeWrapped(out, sanitizeAscii("Réseau OK · Prêt terrain"), paperWidth)
        if (printQr) {
            writeFeed(out, 1)
            writeQrCode(out, "https://aesoltec.com/afrowebserv", moduleSize = if (paperWidth == PaperWidth.MM_80) 6 else 5)
            writeLine(out, "AESOLTEC AFRIQUE")
        }
        writeFeed(out, 3)
        if (autoCut) out.write(CMD_PARTIAL_CUT)
        return out.toByteArray()
    }

    fun buildVoucherTicket(
        voucher: PrintableVoucher,
        paperWidth: PaperWidth = PaperWidth.MM_58,
        autoCut: Boolean = true,
        printQr: Boolean = true,
        headerTitle: String = "ACCES RESEAU"
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(CMD_INIT)
        appendVoucherBody(out, voucher, paperWidth, printQr, headerTitle)
        writeFeed(out, 3)
        if (autoCut) out.write(CMD_PARTIAL_CUT)
        return out.toByteArray()
    }

    fun buildVoucherBatch(
        vouchers: List<PrintableVoucher>,
        paperWidth: PaperWidth = PaperWidth.MM_58,
        autoCut: Boolean = true,
        printQr: Boolean = true,
        headerTitle: String = "ACCES RESEAU"
    ): ByteArray {
        if (vouchers.isEmpty()) return ByteArray(0)
        val out = ByteArrayOutputStream()
        out.write(CMD_INIT)
        vouchers.forEachIndexed { index, voucher ->
            appendVoucherBody(out, voucher, paperWidth, printQr, headerTitle)
            if (index < vouchers.lastIndex) {
                writeFeed(out, 1)
                out.write(CMD_ALIGN_CENTER)
                writeLine(out, "- - - - - - - - - -")
                writeFeed(out, 1)
            }
        }
        writeFeed(out, 3)
        if (autoCut) out.write(CMD_PARTIAL_CUT)
        return out.toByteArray()
    }

    fun buildScanReportTicket(
        report: PrintableScanReport,
        paperWidth: PaperWidth = PaperWidth.MM_58,
        autoCut: Boolean = true,
        maxHosts: Int = 25
    ): ByteArray {
        val out = ByteArrayOutputStream()
        out.write(CMD_INIT)
        out.write(CMD_ALIGN_CENTER)
        out.write(CMD_BOLD_ON)
        out.write(CMD_SIZE_DOUBLE_H)
        writeLine(out, "RAPPORT SCAN IP")
        out.write(CMD_SIZE_NORMAL)
        out.write(CMD_BOLD_OFF)
        writeLine(out, "AfroWebServ Diagnostic")
        writeRule(out, paperWidth, '=')

        out.write(CMD_ALIGN_LEFT)
        writeLine(out, padBetween("Sous-reseau", report.subnet, paperWidth))
        writeLine(out, padBetween("Date", report.timestampLabel, paperWidth))
        if (report.gatewayIp.isNotBlank()) {
            writeLine(out, padBetween("Passerelle", report.gatewayIp, paperWidth))
        }
        writeLine(out, padBetween("Hotes actifs", report.totalHosts.toString(), paperWidth))
        if (report.rogueDhcpCount > 0) {
            out.write(CMD_BOLD_ON)
            writeLine(out, padBetween("ALERTE DHCP ROGUE", report.rogueDhcpCount.toString(), paperWidth))
            out.write(CMD_BOLD_OFF)
        } else {
            writeLine(out, padBetween("DHCP Rogue", "Aucun (0)", paperWidth))
        }

        writeRule(out, paperWidth, '-')
        val shownHosts = report.hosts.take(maxHosts)
        if (shownHosts.isEmpty()) {
            out.write(CMD_ALIGN_CENTER)
            writeLine(out, "Aucun hote enregistre.")
        } else {
            shownHosts.forEach { host ->
                val isRogue = host.dhcpRole.contains("ROGUE", ignoreCase = true) ||
                    host.dhcpRole.contains("NON AUTORISE", ignoreCase = true)
                val isDhcp = host.dhcpRole.contains("DHCP", ignoreCase = true)
                val badge = when {
                    isRogue -> "[!ROGUE]"
                    isDhcp -> "[DHCP]"
                    else -> ""
                }
                if (isRogue) out.write(CMD_BOLD_ON)
                writeLine(out, padBetween(host.ip, badge, paperWidth))
                if (isRogue) out.write(CMD_BOLD_OFF)

                val detailParts = buildList {
                    if (host.hostname.isNotBlank()) add(host.hostname)
                    if (host.vendor.isNotBlank()) add(host.vendor)
                    else if (host.deviceType.isNotBlank()) add(host.deviceType)
                }
                if (detailParts.isNotEmpty()) {
                    writeWrapped(out, "  " + detailParts.joinToString(" | "), paperWidth)
                }
                if (host.mac.isNotBlank() && host.mac != "00:00:00:00:00:00") {
                    writeLine(out, "  MAC: ${host.mac.uppercase(Locale.ROOT)}")
                }
            }
            if (report.hosts.size > maxHosts) {
                writeFeed(out, 1)
                out.write(CMD_ALIGN_CENTER)
                writeLine(out, "... +${report.hosts.size - maxHosts} autre(s) hote(s)")
            }
        }

        writeRule(out, paperWidth, '=')
        out.write(CMD_ALIGN_CENTER)
        writeLine(out, "AESOLTEC AFRIQUE")
        writeFeed(out, 3)
        if (autoCut) out.write(CMD_PARTIAL_CUT)
        return out.toByteArray()
    }

    fun renderVoucherPreview(
        voucher: PrintableVoucher,
        paperWidth: PaperWidth,
        printQr: Boolean,
        headerTitle: String = "ACCES RESEAU"
    ): String {
        val w = paperWidth.columns
        val lines = mutableListOf<String>()
        lines += centerText(headerTitle.uppercase(Locale.ROOT), w)
        if (voucher.ssid.isNotBlank()) {
            lines += centerText("Wi-Fi : ${sanitizeAscii(voucher.ssid)}", w)
        }
        lines += "=".repeat(w)
        lines += centerText("CODE / IDENTIFIANT", w)
        lines += centerText(sanitizeAscii(voucher.code), w)
        if (voucher.password.isNotBlank() && voucher.password != voucher.code) {
            lines += padBetween("Mot de passe", voucher.password, paperWidth)
        }
        lines += "-".repeat(w)
        if (voucher.profile.isNotBlank()) lines += padBetween("Profil", voucher.profile, paperWidth)
        if (voucher.duration.isNotBlank()) lines += padBetween("Duree", voucher.duration, paperWidth)
        if (voucher.note.isNotBlank()) lines.addAll(wrapText(voucher.note, w))
        if (printQr) {
            lines += ""
            lines += centerText("[ QR AUTO-LOGIN ]", w)
            lines += centerText(buildVoucherQrPayload(voucher).take(w), w)
        }
        lines += "=".repeat(w)
        lines += centerText("AfroWebServ - AESOLTEC", w)
        return lines.joinToString("\n")
    }

    fun renderScanReportPreview(
        report: PrintableScanReport,
        paperWidth: PaperWidth,
        maxHosts: Int = 10
    ): String {
        val w = paperWidth.columns
        val lines = mutableListOf<String>()
        lines += centerText("RAPPORT SCAN IP", w)
        lines += "=".repeat(w)
        lines += padBetween("Sous-reseau", report.subnet, paperWidth)
        lines += padBetween("Date", report.timestampLabel, paperWidth)
        lines += padBetween("Hotes actifs", report.totalHosts.toString(), paperWidth)
        lines += padBetween(
            if (report.rogueDhcpCount > 0) "ALERTE ROGUE" else "DHCP Rogue",
            report.rogueDhcpCount.toString(),
            paperWidth
        )
        lines += "-".repeat(w)
        report.hosts.take(maxHosts).forEach { h ->
            val tag = when {
                h.dhcpRole.contains("ROGUE", true) -> "[!ROGUE]"
                h.dhcpRole.contains("DHCP", true) -> "[DHCP]"
                else -> ""
            }
            lines += padBetween(h.ip, tag, paperWidth)
            val meta = listOf(h.hostname, h.vendor.ifBlank { h.deviceType })
                .filter { it.isNotBlank() }
                .joinToString(" | ")
            if (meta.isNotBlank()) lines.addAll(wrapText("  $meta", w))
        }
        if (report.hosts.size > maxHosts) {
            lines += centerText("... +${report.hosts.size - maxHosts} hote(s)", w)
        }
        lines += "=".repeat(w)
        lines += centerText("AESOLTEC AFRIQUE", w)
        return lines.joinToString("\n")
    }

    fun buildVoucherQrPayload(voucher: PrintableVoucher): String {
        val base = voucher.portalUrl.trim().trimEnd('/')
        return if (base.isNotBlank()) {
            val pwd = voucher.password.ifBlank { voucher.code }
            "$base/login?username=${voucher.code}&password=$pwd"
        } else if (voucher.ssid.isNotBlank() && voucher.password.isNotBlank()) {
            "WIFI:T:WPA;S:${voucher.ssid};P:${voucher.password};;"
        } else {
            voucher.code
        }
    }

    fun sanitizeAscii(input: String): String {
        if (input.isEmpty()) return ""
        val pre = input
            .replace("œ", "oe")
            .replace("Œ", "OE")
            .replace("æ", "ae")
            .replace("Æ", "AE")
            .replace("·", "-")
            .replace("•", "-")
            .replace("–", "-")
            .replace("—", "-")
            .replace("→", "->")
            .replace("←", "<-")
            .replace("’", "'")
            .replace("‘", "'")
            .replace("“", "\"")
            .replace("”", "\"")
            .replace("«", "\"")
            .replace("»", "\"")
            .replace("°", "deg")
            .replace("…", "...")
        val normalized = Normalizer.normalize(pre, Normalizer.Form.NFD)
        val stripped = DIACRITICS_REGEX.replace(normalized, "")
        val sb = StringBuilder(stripped.length)
        for (ch in stripped) {
            if (ch.code in 0x20..0x7E) sb.append(ch)
            else if (ch == '\t') sb.append(' ')
        }
        return sb.toString()
    }

    private fun appendVoucherBody(
        out: ByteArrayOutputStream,
        voucher: PrintableVoucher,
        paperWidth: PaperWidth,
        printQr: Boolean,
        headerTitle: String
    ) {
        out.write(CMD_ALIGN_CENTER)
        out.write(CMD_BOLD_ON)
        writeLine(out, headerTitle.uppercase(Locale.ROOT))
        out.write(CMD_BOLD_OFF)
        if (voucher.ssid.isNotBlank()) {
            writeWrapped(out, "Wi-Fi : ${voucher.ssid}", paperWidth)
        }
        writeRule(out, paperWidth, '=')
        writeLine(out, "CODE / IDENTIFIANT")
        out.write(CMD_BOLD_ON)
        out.write(CMD_SIZE_DOUBLE_WH)
        writeLine(out, voucher.code.take(paperWidth.columns / 2))
        out.write(CMD_SIZE_NORMAL)
        out.write(CMD_BOLD_OFF)

        out.write(CMD_ALIGN_LEFT)
        if (voucher.password.isNotBlank() && voucher.password != voucher.code) {
            writeLine(out, padBetween("Mot de passe", voucher.password, paperWidth))
        }
        writeRule(out, paperWidth, '-')
        if (voucher.profile.isNotBlank()) {
            writeLine(out, padBetween("Profil", voucher.profile, paperWidth))
        }
        if (voucher.duration.isNotBlank()) {
            writeLine(out, padBetween("Duree", voucher.duration, paperWidth))
        }
        if (voucher.note.isNotBlank()) {
            writeWrapped(out, voucher.note, paperWidth)
        }
        if (printQr) {
            writeFeed(out, 1)
            out.write(CMD_ALIGN_CENTER)
            val qrPayload = buildVoucherQrPayload(voucher)
            writeQrCode(out, qrPayload, moduleSize = if (paperWidth == PaperWidth.MM_80) 6 else 5)
            writeLine(out, "Scanner pour se connecter")
        }
        writeRule(out, paperWidth, '=')
        out.write(CMD_ALIGN_CENTER)
        writeLine(out, "AfroWebServ - AESOLTEC")
    }

    /**
     * Génère les séquences standard ESC/POS QR Code Modèle 2 (GS ( k).
     */
    fun writeQrCode(out: ByteArrayOutputStream, data: String, moduleSize: Int = 5) {
        val clean = sanitizeAscii(data).take(250)
        if (clean.isEmpty()) return
        val bytes = clean.toByteArray(Charsets.US_ASCII)
        val clampedSize = moduleSize.coerceIn(3, 8).toByte()

        // Function 165: Select model 2
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x04, 0x00, 0x31, 0x41, 0x32, 0x00))
        // Function 167: Module size
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x43, clampedSize))
        // Function 169: Error correction level M (49 = 0x31)
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x45, 0x31))
        // Function 180: Store data in symbol storage area
        val storeLen = bytes.size + 3
        val pL = (storeLen and 0xFF).toByte()
        val pH = ((storeLen shr 8) and 0xFF).toByte()
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, pL, pH, 0x31, 0x50, 0x30))
        out.write(bytes)
        // Function 181: Print symbol
        out.write(byteArrayOf(0x1D, 0x28, 0x6B, 0x03, 0x00, 0x31, 0x51, 0x30))
    }

    private fun writeLine(out: ByteArrayOutputStream, text: String) {
        val clean = sanitizeAscii(text)
        out.write(clean.toByteArray(Charsets.US_ASCII))
        out.write(0x0A)
    }

    private fun writeRule(out: ByteArrayOutputStream, paperWidth: PaperWidth, ch: Char) {
        writeLine(out, ch.toString().repeat(paperWidth.columns))
    }

    private fun writeWrapped(out: ByteArrayOutputStream, text: String, paperWidth: PaperWidth) {
        wrapText(text, paperWidth.columns).forEach { writeLine(out, it) }
    }

    private fun writeFeed(out: ByteArrayOutputStream, lines: Int) {
        out.write(byteArrayOf(0x1B, 0x64, lines.coerceIn(0, 10).toByte()))
    }

    fun padBetween(left: String, right: String, paperWidth: PaperWidth): String {
        val l = sanitizeAscii(left)
        val r = sanitizeAscii(right)
        val w = paperWidth.columns
        if (l.length + r.length + 1 <= w) {
            return l + " ".repeat(w - l.length - r.length) + r
        }
        val maxLeft = (w - r.length - 1).coerceAtLeast(1)
        return l.take(maxLeft) + " " + r.take(w - maxLeft - 1)
    }

    fun wrapText(text: String, width: Int): List<String> {
        val clean = sanitizeAscii(text)
        if (clean.length <= width) return listOf(clean)
        val words = clean.split(" ")
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        for (word in words) {
            if (word.isEmpty()) continue
            if (current.isEmpty()) {
                if (word.length <= width) current.append(word)
                else {
                    word.chunked(width).forEachIndexed { idx, chunk ->
                        if (idx < (word.length - 1) / width) lines += chunk
                        else current = StringBuilder(chunk)
                    }
                }
            } else if (current.length + 1 + word.length <= width) {
                current.append(' ').append(word)
            } else {
                lines += current.toString()
                current = StringBuilder(word.take(width))
            }
        }
        if (current.isNotEmpty()) lines += current.toString()
        return lines
    }

    private fun centerText(text: String, width: Int): String {
        val clean = sanitizeAscii(text).take(width)
        val leftPad = ((width - clean.length) / 2).coerceAtLeast(0)
        return " ".repeat(leftPad) + clean
    }
}
