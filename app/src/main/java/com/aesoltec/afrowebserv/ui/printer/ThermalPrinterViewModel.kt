package com.aesoltec.afrowebserv.ui.printer

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.printer.DiscoveredBluetoothPrinter
import com.aesoltec.afrowebserv.data.printer.DiscoveredUsbPrinter
import com.aesoltec.afrowebserv.data.printer.EscPosCommandBuilder
import com.aesoltec.afrowebserv.data.printer.EscPosPrinterConfig
import com.aesoltec.afrowebserv.data.printer.EscPosPrinterManager
import com.aesoltec.afrowebserv.data.printer.PaperWidth
import com.aesoltec.afrowebserv.data.printer.PrintableScanHost
import com.aesoltec.afrowebserv.data.printer.PrintableScanReport
import com.aesoltec.afrowebserv.data.printer.PrintableVoucher
import com.aesoltec.afrowebserv.data.printer.PrinterTransport
import com.aesoltec.afrowebserv.data.storage.IpScanSessionWithHosts
import com.aesoltec.afrowebserv.data.storage.SecureLocalStorageRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ThermalPrinterUiState(
    val config: EscPosPrinterConfig = EscPosPrinterConfig(),
    val pairedBluetooth: List<DiscoveredBluetoothPrinter> = emptyList(),
    val usbDevices: List<DiscoveredUsbPrinter> = emptyList(),
    val hasBtConnectPermission: Boolean = false,
    val isBluetoothEnabled: Boolean = false,
    val isBusy: Boolean = false,
    val statusMessage: String? = null,
    val errorMessage: String? = null,
    val voucherPrefix: String = "WIFI-",
    val voucherCount: Int = 1,
    val voucherProfile: String = "Invité 24h",
    val voucherDuration: String = "24h",
    val voucherNote: String = "Support technique AESOLTEC",
    val generatedVouchers: List<PrintableVoucher> = emptyList(),
    val selectedScanSessionId: Long? = null
)

class ThermalPrinterViewModel(application: Application) : AndroidViewModel(application) {

    val printerManager = EscPosPrinterManager(application)
    private val storageRepo = SecureLocalStorageRepository.getInstance(application)
    private val rng = SecureRandom()
    private val dateFmt = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE)

    val scanSessions: StateFlow<List<IpScanSessionWithHosts>> =
        storageRepo.observeScanSessions(limit = 15)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _uiState = MutableStateFlow(
        ThermalPrinterUiState(
            config = printerManager.store.load(),
            generatedVouchers = listOf(
                PrintableVoucher(
                    code = "WIFI-A7K2",
                    password = "WIFI-A7K2",
                    profile = "Invité 24h",
                    duration = "24h",
                    ssid = printerManager.store.load().defaultSsid,
                    portalUrl = printerManager.store.load().defaultPortalUrl,
                    note = "Support technique AESOLTEC"
                )
            )
        )
    )
    val uiState: StateFlow<ThermalPrinterUiState> = _uiState.asStateFlow()

    init {
        refreshDevices()
    }

    fun refreshDevices() {
        val hasPerm = printerManager.hasBluetoothConnectPermission()
        val btEnabled = printerManager.isBluetoothEnabled()
        val btList = if (hasPerm && btEnabled) printerManager.listPairedBluetoothDevices() else emptyList()
        val usbList = printerManager.listUsbDevices()
        _uiState.update {
            it.copy(
                hasBtConnectPermission = hasPerm,
                isBluetoothEnabled = btEnabled,
                pairedBluetooth = btList,
                usbDevices = usbList
            )
        }
    }

    fun selectTransport(transport: PrinterTransport) {
        updateConfig { it.copy(transport = transport) }
    }

    fun selectPaperWidth(width: PaperWidth) {
        updateConfig { it.copy(paperWidth = width) }
    }

    fun setAutoCut(enabled: Boolean) {
        updateConfig { it.copy(autoCut = enabled) }
    }

    fun setPrintQr(enabled: Boolean) {
        updateConfig { it.copy(printQr = enabled) }
    }

    fun updateDefaults(header: String, ssid: String, portalUrl: String) {
        updateConfig {
            it.copy(
                defaultHeader = header.ifBlank { "ACCES RESEAU" },
                defaultSsid = ssid,
                defaultPortalUrl = portalUrl
            )
        }
    }

    fun selectBluetoothPrinter(device: DiscoveredBluetoothPrinter) {
        updateConfig {
            it.copy(
                transport = PrinterTransport.BLUETOOTH,
                btAddress = device.address,
                btName = device.name,
                lastStatus = "Imprimante Bluetooth sélectionnée : ${device.name}"
            )
        }
        _uiState.update { it.copy(statusMessage = "Bluetooth par défaut : ${device.name}", errorMessage = null) }
    }

    fun selectUsbPrinter(device: DiscoveredUsbPrinter) {
        if (!device.hasPermission) {
            printerManager.requestUsbPermission(device.deviceName)
            _uiState.update {
                it.copy(
                    statusMessage = "Demande d'autorisation USB envoyée pour ${device.displayName}.",
                    errorMessage = null
                )
            }
            return
        }
        updateConfig {
            it.copy(
                transport = PrinterTransport.USB,
                usbVendorId = device.vendorId,
                usbProductId = device.productId,
                usbName = device.displayName,
                lastStatus = "Imprimante USB sélectionnée : ${device.displayName}"
            )
        }
        _uiState.update { it.copy(statusMessage = "USB par défaut : ${device.displayName}", errorMessage = null) }
    }

    fun requestUsbAccess(deviceName: String) {
        val alreadyGranted = printerManager.requestUsbPermission(deviceName)
        if (alreadyGranted) {
            refreshDevices()
            _uiState.update { it.copy(statusMessage = "Autorisation USB déjà accordée.", errorMessage = null) }
        }
    }

    fun onUsbPermissionResult(granted: Boolean, displayName: String?) {
        refreshDevices()
        if (granted) {
            _uiState.update {
                it.copy(
                    statusMessage = "Autorisation USB accordée pour ${displayName ?: "l'imprimante"}.",
                    errorMessage = null
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    errorMessage = "Autorisation USB refusée par l'utilisateur.",
                    statusMessage = null
                )
            }
        }
    }

    fun updateVoucherForm(
        prefix: String = _uiState.value.voucherPrefix,
        count: Int = _uiState.value.voucherCount,
        profile: String = _uiState.value.voucherProfile,
        duration: String = _uiState.value.voucherDuration,
        note: String = _uiState.value.voucherNote
    ) {
        _uiState.update {
            it.copy(
                voucherPrefix = prefix.take(10),
                voucherCount = count.coerceIn(1, 20),
                voucherProfile = profile.take(28),
                voucherDuration = duration.take(18),
                voucherNote = note.take(64)
            )
        }
    }

    fun generateVouchers() {
        val state = _uiState.value
        val cfg = state.config
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val list = (1..state.voucherCount).map {
            val suffix = buildString {
                repeat(4) { append(alphabet[rng.nextInt(alphabet.length)]) }
            }
            val code = "${state.voucherPrefix.trim()}$suffix"
            PrintableVoucher(
                code = code,
                password = code,
                profile = state.voucherProfile.trim(),
                duration = state.voucherDuration.trim(),
                ssid = cfg.defaultSsid.trim(),
                portalUrl = cfg.defaultPortalUrl.trim(),
                note = state.voucherNote.trim()
            )
        }
        _uiState.update {
            it.copy(
                generatedVouchers = list,
                statusMessage = "${list.size} ticket(s) prêt(s) pour l'impression thermique.",
                errorMessage = null
            )
        }
    }

    fun selectScanSession(sessionId: Long) {
        _uiState.update { it.copy(selectedScanSessionId = sessionId) }
    }

    fun toPrintableScanReport(item: IpScanSessionWithHosts): PrintableScanReport {
        val s = item.session
        val hosts = item.hosts.map { h ->
            PrintableScanHost(
                ip = h.ipAddress,
                hostname = h.hostName,
                mac = h.macAddress,
                vendor = h.vendor,
                deviceType = h.deviceType,
                dhcpRole = h.dhcpStatus
            )
        }
        return PrintableScanReport(
            subnet = "${s.startIp} -> ${s.endIp}",
            timestampLabel = dateFmt.format(Date(s.scannedAtMs)),
            totalHosts = s.hostCount,
            rogueDhcpCount = s.rogueDhcpCount,
            gatewayIp = s.gatewayIp,
            hosts = hosts
        )
    }

    fun printTestTicket() {
        val cfg = _uiState.value.config
        val bytes = EscPosCommandBuilder.buildTestTicket(
            paperWidth = cfg.paperWidth,
            autoCut = cfg.autoCut,
            printQr = cfg.printQr,
            printerLabel = cfg.selectedLabel
        )
        sendPrintJob(bytes)
    }

    fun printVouchers() {
        val state = _uiState.value
        val cfg = state.config
        if (state.generatedVouchers.isEmpty()) {
            _uiState.update { it.copy(errorMessage = "Générez d'abord au moins un ticket.") }
            return
        }
        val bytes = EscPosCommandBuilder.buildVoucherBatch(
            vouchers = state.generatedVouchers.map {
                it.copy(ssid = cfg.defaultSsid.trim(), portalUrl = cfg.defaultPortalUrl.trim())
            },
            paperWidth = cfg.paperWidth,
            autoCut = cfg.autoCut,
            printQr = cfg.printQr,
            headerTitle = cfg.defaultHeader
        )
        sendPrintJob(bytes)
    }

    fun printScanReport(item: IpScanSessionWithHosts) {
        val cfg = _uiState.value.config
        val report = toPrintableScanReport(item)
        val bytes = EscPosCommandBuilder.buildScanReportTicket(
            report = report,
            paperWidth = cfg.paperWidth,
            autoCut = cfg.autoCut
        )
        sendPrintJob(bytes)
    }

    fun clearMessages() {
        _uiState.update { it.copy(statusMessage = null, errorMessage = null) }
    }

    private fun sendPrintJob(bytes: ByteArray) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, statusMessage = null, errorMessage = null) }
            val result = printerManager.printUsingSavedDefault(bytes)
            result.fold(
                onSuccess = { msg ->
                    updateConfig { it.copy(lastStatus = msg) }
                    _uiState.update { it.copy(isBusy = false, statusMessage = msg, errorMessage = null) }
                },
                onFailure = { err ->
                    val errText = err.message ?: "Erreur d'impression thermique."
                    updateConfig { it.copy(lastStatus = "Échec : $errText") }
                    _uiState.update { it.copy(isBusy = false, errorMessage = errText, statusMessage = null) }
                }
            )
        }
    }

    private fun updateConfig(transform: (EscPosPrinterConfig) -> EscPosPrinterConfig) {
        val updated = transform(_uiState.value.config)
        printerManager.store.save(updated)
        _uiState.update { it.copy(config = updated) }
    }
}
