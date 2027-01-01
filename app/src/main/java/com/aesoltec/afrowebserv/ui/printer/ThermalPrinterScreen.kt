package com.aesoltec.afrowebserv.ui.printer

import android.Manifest
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.hardware.usb.UsbDevice
import android.hardware.usb.UsbManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Usb
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aesoltec.afrowebserv.data.printer.EscPosCommandBuilder
import com.aesoltec.afrowebserv.data.printer.EscPosPrinterManager
import com.aesoltec.afrowebserv.data.printer.PaperWidth
import com.aesoltec.afrowebserv.data.printer.PrinterTransport
import com.aesoltec.afrowebserv.data.storage.IpScanSessionWithHosts
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ThermalPrinterScreen(
    initialTab: Int = 0,
    onNavigateBack: () -> Unit,
    viewModel: ThermalPrinterViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val scanSessions by viewModel.scanSessions.collectAsStateWithLifecycle()
    var activeTab by remember(initialTab) { mutableIntStateOf(initialTab.coerceIn(0, 2)) }

    val btPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) {
        viewModel.refreshDevices()
    }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: Context?, intent: Intent?) {
                if (intent?.action == EscPosPrinterManager.ACTION_USB_PERMISSION) {
                    val granted = intent.getBooleanExtra(UsbManager.EXTRA_PERMISSION_GRANTED, false)
                    val device: UsbDevice? = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE, UsbDevice::class.java)
                    } else {
                        @Suppress("DEPRECATION")
                        intent.getParcelableExtra(UsbManager.EXTRA_DEVICE)
                    }
                    viewModel.onUsbPermissionResult(granted, device?.productName ?: device?.deviceName)
                }
            }
        }
        val filter = IntentFilter(EscPosPrinterManager.ACTION_USB_PERMISSION)
        ContextCompat.registerReceiver(
            context,
            receiver,
            filter,
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose {
            runCatching { context.unregisterReceiver(receiver) }
        }
    }

    Scaffold(
        modifier = modifier.fillMaxSize().testTag("thermal_printer_screen"),
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Imprimante Thermique",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "${uiState.config.transport.label} · ${uiState.config.selectedLabel}",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("printer_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(onClick = { viewModel.refreshDevices() }, modifier = Modifier.testTag("printer_refresh_button")) {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualiser imprimantes", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AfroGreenPrimary)
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = activeTab,
                containerColor = Color.White,
                contentColor = AfroGreenPrimary
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Imprimantes", maxLines = 1) },
                    modifier = Modifier.testTag("printer_tab_devices")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Tickets", maxLines = 1) },
                    modifier = Modifier.testTag("printer_tab_vouchers")
                )
                Tab(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    text = { Text("Rapports Scan", maxLines = 1) },
                    modifier = Modifier.testTag("printer_tab_scans")
                )
            }

            if (uiState.statusMessage != null || uiState.errorMessage != null) {
                val isError = uiState.errorMessage != null
                Surface(
                    color = if (isError) AfroErrorContainer else AfroSuccessContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp),
                    border = BorderStroke(1.dp, if (isError) AfroError.copy(alpha = 0.4f) else AfroSuccess.copy(alpha = 0.4f))
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            if (isError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (isError) AfroError else AfroSuccess,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = uiState.errorMessage ?: uiState.statusMessage.orEmpty(),
                            color = AfroTextInk,
                            fontSize = 12.sp,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.clearMessages() }) {
                            Text("OK")
                        }
                    }
                }
            }

            when (activeTab) {
                0 -> DevicesSettingsTab(
                    uiState = uiState,
                    onRequestBtPermissions = {
                        val perms = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
                            arrayOf(Manifest.permission.BLUETOOTH_CONNECT, Manifest.permission.BLUETOOTH_SCAN)
                        } else {
                            emptyArray()
                        }
                        if (perms.isNotEmpty()) btPermissionLauncher.launch(perms)
                        else viewModel.refreshDevices()
                    },
                    onSelectTransport = { viewModel.selectTransport(it) },
                    onSelectPaperWidth = { viewModel.selectPaperWidth(it) },
                    onToggleAutoCut = { viewModel.setAutoCut(it) },
                    onToggleQr = { viewModel.setPrintQr(it) },
                    onUpdateDefaults = { h, s, u -> viewModel.updateDefaults(h, s, u) },
                    onSelectBluetooth = { viewModel.selectBluetoothPrinter(it) },
                    onSelectUsb = { viewModel.selectUsbPrinter(it) },
                    onRequestUsbPermission = { viewModel.requestUsbAccess(it) },
                    onPrintTest = { viewModel.printTestTicket() }
                )
                1 -> VouchersTab(
                    uiState = uiState,
                    onUpdateForm = { p, c, prof, dur, note -> viewModel.updateVoucherForm(p, c, prof, dur, note) },
                    onGenerate = { viewModel.generateVouchers() },
                    onPrint = { viewModel.printVouchers() }
                )
                2 -> ScanReportsTab(
                    uiState = uiState,
                    sessions = scanSessions,
                    toPrintableReport = { viewModel.toPrintableScanReport(it) },
                    onSelectSession = { viewModel.selectScanSession(it) },
                    onPrintReport = { viewModel.printScanReport(it) }
                )
            }
        }
    }
}

@Composable
private fun DevicesSettingsTab(
    uiState: ThermalPrinterUiState,
    onRequestBtPermissions: () -> Unit,
    onSelectTransport: (PrinterTransport) -> Unit,
    onSelectPaperWidth: (PaperWidth) -> Unit,
    onToggleAutoCut: (Boolean) -> Unit,
    onToggleQr: (Boolean) -> Unit,
    onUpdateDefaults: (header: String, ssid: String, portalUrl: String) -> Unit,
    onSelectBluetooth: (com.aesoltec.afrowebserv.data.printer.DiscoveredBluetoothPrinter) -> Unit,
    onSelectUsb: (com.aesoltec.afrowebserv.data.printer.DiscoveredUsbPrinter) -> Unit,
    onRequestUsbPermission: (String) -> Unit,
    onPrintTest: () -> Unit
) {
    val cfg = uiState.config
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // Transport & Test Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Mode de connexion ESC/POS", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PrinterTransport.entries.forEach { t ->
                            FilterChip(
                                selected = cfg.transport == t,
                                onClick = { onSelectTransport(t) },
                                leadingIcon = {
                                    Icon(
                                        if (t == PrinterTransport.BLUETOOTH) Icons.Default.Bluetooth else Icons.Default.Usb,
                                        contentDescription = null,
                                        modifier = Modifier.size(18.dp)
                                    )
                                },
                                label = { Text(t.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AfroGreenContainer,
                                    selectedLabelColor = AfroGreenPrimary
                                ),
                                modifier = Modifier.testTag("printer_transport_${t.name.lowercase()}")
                            )
                        }
                    }
                    Button(
                        onClick = onPrintTest,
                        enabled = !uiState.isBusy && cfg.hasSelectedPrinter,
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_printer_test")
                    ) {
                        if (uiState.isBusy) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("Imprimer un ticket de test")
                    }
                }
            }
        }

        // Bluetooth Section
        if (cfg.transport == PrinterTransport.BLUETOOTH) {
            item {
                Text("Imprimantes Bluetooth appairées", fontWeight = FontWeight.Bold, color = AfroTextInk)
            }
            if (!uiState.hasBtConnectPermission) {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOrange.copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text(
                                "Permission Bluetooth requise pour détecter et imprimer vers vos imprimantes thermiques appairées (58/80 mm).",
                                fontSize = 13.sp,
                                color = AfroTextInk
                            )
                            Button(
                                onClick = onRequestBtPermissions,
                                colors = ButtonDefaults.buttonColors(containerColor = AfroOrange),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_bt_request_perm")
                            ) {
                                Text("Autoriser Bluetooth")
                            }
                        }
                    }
                }
            } else if (!uiState.isBluetoothEnabled) {
                item {
                    Text(
                        "Le Bluetooth est désactivé. Activez-le dans les paramètres Android puis appuyez sur Actualiser.",
                        fontSize = 13.sp,
                        color = AfroError
                    )
                }
            } else if (uiState.pairedBluetooth.isEmpty()) {
                item {
                    Text(
                        "Aucun périphérique Bluetooth appairé. Appairez d'abord votre imprimante (ex: MTP-II, RPP02N, Xprinter) dans les réglages Bluetooth du téléphone.",
                        fontSize = 13.sp,
                        color = AfroTextMuted
                    )
                }
            } else {
                items(uiState.pairedBluetooth, key = { it.address }) { dev ->
                    val selected = cfg.transport == PrinterTransport.BLUETOOTH && cfg.btAddress == dev.address
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = if (selected) AfroGreenContainer else Color.White),
                        border = BorderStroke(1.dp, if (selected) AfroGreenPrimary else AfroOutline),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectBluetooth(dev) }
                    ) {
                        Row(
                            modifier = Modifier.padding(14.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Bluetooth, contentDescription = null, tint = if (selected) AfroGreenPrimary else AfroInfo)
                            Spacer(Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(dev.name, fontWeight = FontWeight.Bold, color = AfroTextInk)
                                Text(dev.address, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily, color = AfroTextMuted)
                            }
                            if (selected) {
                                Icon(Icons.Default.CheckCircle, contentDescription = "Sélectionnée", tint = AfroGreenPrimary)
                            }
                        }
                    }
                }
            }
        }

        // USB OTG Section
        if (cfg.transport == PrinterTransport.USB) {
            item {
                Text("Imprimantes USB OTG détectées", fontWeight = FontWeight.Bold, color = AfroTextInk)
            }
            if (uiState.usbDevices.isEmpty()) {
                item {
                    Text(
                        "Aucun périphérique USB branché. Connectez votre imprimante ESC/POS via un adaptateur USB OTG puis appuyez sur Actualiser.",
                        fontSize = 13.sp,
                        color = AfroTextMuted
                    )
                }
            } else {
                items(uiState.usbDevices, key = { it.deviceName }) { dev ->
                    val selected = cfg.transport == PrinterTransport.USB &&
                        cfg.usbVendorId == dev.vendorId &&
                        cfg.usbProductId == dev.productId
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = if (selected) AfroGreenContainer else Color.White),
                        border = BorderStroke(1.dp, if (selected) AfroGreenPrimary else AfroOutline),
                        modifier = Modifier.fillMaxWidth().clickable { onSelectUsb(dev) }
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Usb, contentDescription = null, tint = if (selected) AfroGreenPrimary else AfroInfo)
                                Spacer(Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(dev.displayName, fontWeight = FontWeight.Bold, color = AfroTextInk)
                                    Text(
                                        "VID:PID %04X:%04X · %s".format(
                                            dev.vendorId,
                                            dev.productId,
                                            when {
                                                dev.isPrinterClass -> "Classe Imprimante"
                                                dev.hasBulkOutEndpoint -> "Bulk OUT compatible"
                                                else -> "Incompatible ESC/POS"
                                            }
                                        ),
                                        fontSize = 11.sp,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = AfroTextMuted
                                    )
                                }
                                if (selected) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = "Sélectionnée", tint = AfroGreenPrimary)
                                }
                            }
                            if (!dev.hasPermission && dev.hasBulkOutEndpoint) {
                                OutlinedButton(
                                    onClick = { onRequestUsbPermission(dev.deviceName) },
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Text("Autoriser USB")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Paper & Format Settings
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Format papier & options", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        PaperWidth.entries.forEach { pw ->
                            FilterChip(
                                selected = cfg.paperWidth == pw,
                                onClick = { onSelectPaperWidth(pw) },
                                label = { Text(pw.label) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AfroInfoContainer,
                                    selectedLabelColor = AfroInfo
                                )
                            )
                        }
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Coupe papier automatique", modifier = Modifier.weight(1f), color = AfroTextInk)
                        Switch(
                            checked = cfg.autoCut,
                            onCheckedChange = onToggleAutoCut,
                            colors = SwitchDefaults.colors(checkedTrackColor = AfroGreenPrimary)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Imprimer QR Code auto-login", modifier = Modifier.weight(1f), color = AfroTextInk)
                        Switch(
                            checked = cfg.printQr,
                            onCheckedChange = onToggleQr,
                            colors = SwitchDefaults.colors(checkedTrackColor = AfroGreenPrimary)
                        )
                    }
                    OutlinedTextField(
                        value = cfg.defaultHeader,
                        onValueChange = { onUpdateDefaults(it, cfg.defaultSsid, cfg.defaultPortalUrl) },
                        label = { Text("En-tête des tickets", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cfg.defaultSsid,
                        onValueChange = { onUpdateDefaults(cfg.defaultHeader, it, cfg.defaultPortalUrl) },
                        label = { Text("SSID Wi-Fi (optionnel)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = cfg.defaultPortalUrl,
                        onValueChange = { onUpdateDefaults(cfg.defaultHeader, cfg.defaultSsid, it) },
                        label = { Text("URL portail captif (ex: http://wifi.zone)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun VouchersTab(
    uiState: ThermalPrinterUiState,
    onUpdateForm: (prefix: String, count: Int, profile: String, duration: String, note: String) -> Unit,
    onGenerate: () -> Unit,
    onPrint: () -> Unit
) {
    val cfg = uiState.config
    val sampleVoucher = uiState.generatedVouchers.firstOrNull()
    val preview = remember(sampleVoucher, cfg.paperWidth, cfg.printQr, cfg.defaultHeader, cfg.defaultSsid, cfg.defaultPortalUrl) {
        sampleVoucher?.let {
            EscPosCommandBuilder.renderVoucherPreview(
                voucher = it.copy(ssid = cfg.defaultSsid, portalUrl = cfg.defaultPortalUrl),
                paperWidth = cfg.paperWidth,
                printQr = cfg.printQr,
                headerTitle = cfg.defaultHeader
            )
        }.orEmpty()
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Générateur de tickets d'accès réseau", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = uiState.voucherPrefix,
                            onValueChange = { onUpdateForm(it, uiState.voucherCount, uiState.voucherProfile, uiState.voucherDuration, uiState.voucherNote) },
                            label = { Text("Préfixe", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = uiState.voucherCount.toString(),
                            onValueChange = {
                                val parsed = it.filter(Char::isDigit).toIntOrNull() ?: 1
                                onUpdateForm(uiState.voucherPrefix, parsed, uiState.voucherProfile, uiState.voucherDuration, uiState.voucherNote)
                            },
                            label = { Text("Qté (1-20)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.width(110.dp)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = uiState.voucherProfile,
                            onValueChange = { onUpdateForm(uiState.voucherPrefix, uiState.voucherCount, it, uiState.voucherDuration, uiState.voucherNote) },
                            label = { Text("Profil", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = uiState.voucherDuration,
                            onValueChange = { onUpdateForm(uiState.voucherPrefix, uiState.voucherCount, uiState.voucherProfile, it, uiState.voucherNote) },
                            label = { Text("Durée", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.width(110.dp)
                        )
                    }
                    OutlinedTextField(
                        value = uiState.voucherNote,
                        onValueChange = { onUpdateForm(uiState.voucherPrefix, uiState.voucherCount, uiState.voucherProfile, uiState.voucherDuration, it) },
                        label = { Text("Mention technique", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedButton(
                        onClick = onGenerate,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_voucher_generate")
                    ) {
                        Icon(Icons.Default.ConfirmationNumber, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Générer ${uiState.voucherCount} code(s)")
                    }
                }
            }
        }

        if (preview.isNotBlank()) {
            item {
                Text("Aperçu (${cfg.paperWidth.label} · ${uiState.generatedVouchers.size} ticket(s))", fontWeight = FontWeight.Bold, color = AfroTextInk)
            }
            item {
                ThermalPaperPreview(text = preview)
            }
        }

        item {
            Button(
                onClick = onPrint,
                enabled = !uiState.isBusy && uiState.generatedVouchers.isNotEmpty() && cfg.hasSelectedPrinter,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_voucher_print_escpos")
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Imprimer ${uiState.generatedVouchers.size} ticket(s) ESC/POS")
            }
        }
    }
}

@Composable
private fun ScanReportsTab(
    uiState: ThermalPrinterUiState,
    sessions: List<IpScanSessionWithHosts>,
    toPrintableReport: (IpScanSessionWithHosts) -> com.aesoltec.afrowebserv.data.printer.PrintableScanReport,
    onSelectSession: (Long) -> Unit,
    onPrintReport: (IpScanSessionWithHosts) -> Unit
) {
    val cfg = uiState.config
    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE) }
    val selectedSession = sessions.firstOrNull { it.session.id == uiState.selectedScanSessionId } ?: sessions.firstOrNull()

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (sessions.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(18.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        Icon(Icons.Default.Radar, contentDescription = null, tint = AfroTextMuted, modifier = Modifier.size(36.dp))
                        Spacer(Modifier.height(8.dp))
                        Text("Aucun scan IP archivé", fontWeight = FontWeight.Bold, color = AfroTextInk)
                        Text(
                            "Effectuez un scan IP dans le Scanner & Carte DHCP : il sera automatiquement archivé dans Room et imprimable ici.",
                            fontSize = 12.sp,
                            color = AfroTextMuted
                        )
                    }
                }
            }
        } else {
            item {
                Text("Sélectionnez une capture Room", fontWeight = FontWeight.Bold, color = AfroTextInk)
            }
            items(sessions, key = { it.session.id }) { item ->
                val s = item.session
                val isSelected = selectedSession?.session?.id == s.id
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = if (isSelected) AfroGreenContainer else Color.White),
                    border = BorderStroke(1.dp, if (isSelected) AfroGreenPrimary else AfroOutline),
                    modifier = Modifier.fillMaxWidth().clickable { onSelectSession(s.id) }
                ) {
                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "${s.startIp} -> ${s.endIp}",
                                fontWeight = FontWeight.Bold,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp,
                                color = AfroTextInk
                            )
                            Text(
                                "${dateFmt.format(Date(s.scannedAtMs))} · ${s.hostCount} hôte(s)" +
                                    if (s.rogueDhcpCount > 0) " · ${s.rogueDhcpCount} ROGUE" else "",
                                fontSize = 11.sp,
                                color = if (s.rogueDhcpCount > 0) AfroError else AfroTextMuted
                            )
                        }
                        if (isSelected) {
                            Icon(Icons.Default.CheckCircle, contentDescription = "Sélectionné", tint = AfroGreenPrimary)
                        }
                    }
                }
            }

            selectedSession?.let { chosen ->
                val preview = EscPosCommandBuilder.renderScanReportPreview(
                    report = toPrintableReport(chosen),
                    paperWidth = cfg.paperWidth
                )
                item {
                    Text("Aperçu du ticket de diagnostic", fontWeight = FontWeight.Bold, color = AfroTextInk)
                }
                item {
                    ThermalPaperPreview(text = preview)
                }
                item {
                    Button(
                        onClick = { onPrintReport(chosen) },
                        enabled = !uiState.isBusy && cfg.hasSelectedPrinter,
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_scan_print_escpos")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Imprimer rapport thermique (${chosen.session.hostCount} hôtes)")
                    }
                }
            }
        }
    }
}

@Composable
private fun ThermalPaperPreview(text: String) {
    Surface(
        color = Color(0xFFFFFDF7),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, Color(0xFFD7D2C6)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Box(modifier = Modifier.padding(14.dp)) {
            Text(
                text = text,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                lineHeight = 14.sp,
                color = Color(0xFF1F2421)
            )
        }
    }
}
