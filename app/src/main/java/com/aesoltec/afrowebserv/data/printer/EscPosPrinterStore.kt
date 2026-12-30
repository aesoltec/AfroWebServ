package com.aesoltec.afrowebserv.data.printer

import android.content.Context

enum class PrinterTransport(val label: String) {
    BLUETOOTH("Bluetooth"),
    USB("USB OTG");

    companion object {
        fun fromName(raw: String?): PrinterTransport =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: BLUETOOTH
    }
}

data class EscPosPrinterConfig(
    val transport: PrinterTransport = PrinterTransport.BLUETOOTH,
    val btAddress: String = "",
    val btName: String = "",
    val usbVendorId: Int = -1,
    val usbProductId: Int = -1,
    val usbName: String = "",
    val paperWidth: PaperWidth = PaperWidth.MM_58,
    val autoCut: Boolean = true,
    val printQr: Boolean = true,
    val defaultSsid: String = "",
    val defaultPortalUrl: String = "",
    val defaultHeader: String = "ACCES RESEAU",
    val lastStatus: String = ""
) {
    val hasSelectedPrinter: Boolean
        get() = when (transport) {
            PrinterTransport.BLUETOOTH -> btAddress.isNotBlank()
            PrinterTransport.USB -> usbVendorId > 0 && usbProductId > 0
        }

    val selectedLabel: String
        get() = when (transport) {
            PrinterTransport.BLUETOOTH -> btName.ifBlank { btAddress }.ifBlank { "Aucune (Bluetooth)" }
            PrinterTransport.USB -> usbName.ifBlank {
                if (usbVendorId > 0) "USB %04X:%04X".format(usbVendorId, usbProductId) else "Aucune (USB)"
            }
        }
}

class EscPosPrinterStore(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): EscPosPrinterConfig = EscPosPrinterConfig(
        transport = PrinterTransport.fromName(prefs.getString(KEY_TRANSPORT, null)),
        btAddress = prefs.getString(KEY_BT_ADDRESS, "").orEmpty(),
        btName = prefs.getString(KEY_BT_NAME, "").orEmpty(),
        usbVendorId = prefs.getInt(KEY_USB_VID, -1),
        usbProductId = prefs.getInt(KEY_USB_PID, -1),
        usbName = prefs.getString(KEY_USB_NAME, "").orEmpty(),
        paperWidth = PaperWidth.fromMm(prefs.getInt(KEY_PAPER_MM, 58)),
        autoCut = prefs.getBoolean(KEY_AUTO_CUT, true),
        printQr = prefs.getBoolean(KEY_PRINT_QR, true),
        defaultSsid = prefs.getString(KEY_SSID, "").orEmpty(),
        defaultPortalUrl = prefs.getString(KEY_PORTAL_URL, "").orEmpty(),
        defaultHeader = prefs.getString(KEY_HEADER, "ACCES RESEAU").orEmpty().ifBlank { "ACCES RESEAU" },
        lastStatus = prefs.getString(KEY_LAST_STATUS, "").orEmpty()
    )

    fun save(config: EscPosPrinterConfig) {
        prefs.edit()
            .putString(KEY_TRANSPORT, config.transport.name)
            .putString(KEY_BT_ADDRESS, config.btAddress)
            .putString(KEY_BT_NAME, config.btName)
            .putInt(KEY_USB_VID, config.usbVendorId)
            .putInt(KEY_USB_PID, config.usbProductId)
            .putString(KEY_USB_NAME, config.usbName)
            .putInt(KEY_PAPER_MM, config.paperWidth.mm)
            .putBoolean(KEY_AUTO_CUT, config.autoCut)
            .putBoolean(KEY_PRINT_QR, config.printQr)
            .putString(KEY_SSID, config.defaultSsid)
            .putString(KEY_PORTAL_URL, config.defaultPortalUrl)
            .putString(KEY_HEADER, config.defaultHeader)
            .putString(KEY_LAST_STATUS, config.lastStatus)
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "afrowebserv_escpos_printer_prefs"
        private const val KEY_TRANSPORT = "transport"
        private const val KEY_BT_ADDRESS = "bt_address"
        private const val KEY_BT_NAME = "bt_name"
        private const val KEY_USB_VID = "usb_vid"
        private const val KEY_USB_PID = "usb_pid"
        private const val KEY_USB_NAME = "usb_name"
        private const val KEY_PAPER_MM = "paper_mm"
        private const val KEY_AUTO_CUT = "auto_cut"
        private const val KEY_PRINT_QR = "print_qr"
        private const val KEY_SSID = "default_ssid"
        private const val KEY_PORTAL_URL = "default_portal_url"
        private const val KEY_HEADER = "default_header"
        private const val KEY_LAST_STATUS = "last_status"
    }
}
