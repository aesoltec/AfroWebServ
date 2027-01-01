package com.aesoltec.afrowebserv.ui.scanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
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
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aesoltec.afrowebserv.data.network.DhcpStatus
import com.aesoltec.afrowebserv.data.network.LatencySource
import com.aesoltec.afrowebserv.data.network.LatencyTier
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.PingTestSummary
import com.aesoltec.afrowebserv.data.network.ScannedHost
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScannerScreen(
    onNavigateBack: () -> Unit,
    onOpenWeb: (String) -> Unit,
    onExportFile: (String, String) -> Unit,
    onAddRouterFromScanner: (ip: String, suggestedName: String) -> Unit = { _, _ -> },
    onOpenWizard: ((ip: String, suggestedName: String) -> Unit)? = null,
    onOpenPortScanner: (String) -> Unit = {},
    onOpenThermalPrinter: () -> Unit = {},
    scannerViewModel: ScannerViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by scannerViewModel.uiState.collectAsStateWithLifecycle()
    val scanHistory by scannerViewModel.scanHistory.collectAsStateWithLifecycle()
    val clipboardManager: ClipboardManager = LocalClipboardManager.current

    var selectedHostForAction by remember { mutableStateOf<ScannedHost?>(null) }
    var showExportFormatDialog by remember { mutableStateOf(false) }
    var showHistoryDialog by remember { mutableStateOf(false) }

    // Keep detail dialog synced if host latency or DHCP classification updates
    val activeDetailHost = selectedHostForAction?.let { selected ->
        uiState.hosts.firstOrNull { it.key == selected.key } ?: selected
    }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Scanner & Carte DHCP",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        val subtitle = buildString {
                            append("${uiState.hosts.size} hôte(s)")
                            if (uiState.rogueDhcpCount > 0) append(" · ${uiState.rogueDhcpCount} ROGUE")
                            else if (uiState.dhcpCapableCount > 0) append(" · ${uiState.dhcpCapableCount} DHCP?")
                            else append(" · ${uiState.hosts.count { it.isMikroTik }} MikroTik")
                        }
                        Text(
                            text = subtitle,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (uiState.rogueDhcpCount > 0) Color(0xFFFFCDD2) else Color.White.copy(alpha = 0.82f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_scanner_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showHistoryDialog = true },
                        modifier = Modifier.testTag("btn_scanner_history")
                    ) {
                        Icon(Icons.Default.History, contentDescription = "Historique des scans IP", tint = Color.White)
                    }
                    IconButton(
                        onClick = { onOpenPortScanner("${uiState.startIp}-${uiState.endIp}") },
                        modifier = Modifier.testTag("btn_scanner_open_port_scan")
                    ) {
                        Icon(Icons.Default.Lan, contentDescription = "Scanner Ports TCP", tint = Color.White)
                    }
                    IconButton(
                        onClick = { scannerViewModel.refreshSubnets() },
                        modifier = Modifier.testTag("btn_scanner_refresh_nets")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualiser les sous-réseaux", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("scanner_screen")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            // 3-Tab Switcher (Carte DHCP | Sous-réseau | Wi-Fi Direct)
            PrimaryTabRow(
                selectedTabIndex = uiState.activeTab.ordinal,
                containerColor = Color.White,
                contentColor = AfroGreenPrimary
            ) {
                ScannerTab.entries.forEach { tab ->
                    val labelText = when (tab) {
                        ScannerTab.MAP -> if (uiState.rogueDhcpCount > 0) "${tab.label} (!)" else tab.label
                        ScannerTab.SUBNET -> if (uiState.hosts.isNotEmpty()) "${tab.label} (${uiState.hosts.size})" else tab.label
                        ScannerTab.WIFI -> if (uiState.wifiSnapshot.accessPoints.isNotEmpty()) "${tab.label} (${uiState.wifiSnapshot.accessPoints.size})" else tab.label
                    }
                    Tab(
                        selected = uiState.activeTab == tab,
                        onClick = { scannerViewModel.selectTab(tab) },
                        modifier = Modifier.testTag("tab_scanner_${tab.name.lowercase()}"),
                        text = {
                            Text(
                                text = labelText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (uiState.activeTab == tab) FontWeight.Bold else FontWeight.Medium,
                                color = if (tab == ScannerTab.MAP && uiState.rogueDhcpCount > 0) AfroError else Color.Unspecified
                            )
                        }
                    )
                }
            }

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 14.dp, vertical = 10.dp)
            ) {
                // Shared Scan Progress Indicator on Map & Subnet tabs
                if (uiState.activeTab != ScannerTab.WIFI) {
                    if (uiState.isScanning) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = uiState.statusMessage,
                                style = MaterialTheme.typography.labelMedium,
                                color = AfroGreenPrimary,
                                fontWeight = FontWeight.SemiBold,
                                modifier = Modifier.weight(1f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            TextButton(
                                onClick = { scannerViewModel.stopScan() },
                                modifier = Modifier.testTag("btn_stop_scan_inline")
                            ) {
                                Text("Stop", color = AfroError, fontWeight = FontWeight.Bold)
                            }
                        }
                        LinearProgressIndicator(
                            progress = { uiState.progress },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = AfroGreenPrimary,
                            trackColor = AfroOutline
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                    }
                }

                when (uiState.activeTab) {
                    ScannerTab.MAP -> {
                        DhcpTopologyMapContent(
                            uiState = uiState,
                            onSelectHost = { host ->
                                scannerViewModel.clearRePingText()
                                selectedHostForAction = host
                            },
                            onStartScan = { scannerViewModel.startScan() },
                            onToggleLayoutMode = { scannerViewModel.toggleLayoutMode() },
                            onFilterRogue = {
                                scannerViewModel.updateFilter(ScannerFilter.ROGUE_DHCP)
                                scannerViewModel.selectTab(ScannerTab.SUBNET)
                            },
                            onFilterCapable = {
                                scannerViewModel.updateFilter(ScannerFilter.DHCP_CAPABLE)
                                scannerViewModel.selectTab(ScannerTab.SUBNET)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }

                    ScannerTab.SUBNET -> {
                        SubnetScannerTabContent(
                            uiState = uiState,
                            onSelectSubnet = { scannerViewModel.selectSubnet(it) },
                            onUpdateStartIp = { scannerViewModel.updateStartIp(it) },
                            onUpdateEndIp = { scannerViewModel.updateEndIp(it) },
                            onToggleDepth = { scannerViewModel.togglePortScanDepth() },
                            onStartScan = { scannerViewModel.startScan() },
                            onStopScan = { scannerViewModel.stopScan() },
                            onOpenExport = { showExportFormatDialog = true },
                            onUpdateSearch = { scannerViewModel.updateSearchQuery(it) },
                            onUpdateFilter = { scannerViewModel.updateFilter(it) },
                            onSelectHost = { host ->
                                scannerViewModel.clearRePingText()
                                selectedHostForAction = host
                            },
                            onQuickPing = { ip -> scannerViewModel.rePingHost(ip, burstCount = 2) },
                            onOpenWeb = onOpenWeb,
                            onOpenWizard = onOpenWizard,
                            onOpenPortScan = onOpenPortScanner,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    ScannerTab.WIFI -> {
                        WifiRealtimeTabContent(
                            uiState = uiState,
                            onRefreshNow = { scannerViewModel.refreshWifiNow(triggerActiveScan = true) },
                            onToggleLive = { scannerViewModel.toggleWifiLive() },
                            onSelectBand = { scannerViewModel.setWifiBandFilter(it) },
                            onPingGateway = { gwIp ->
                                scannerViewModel.clearRePingText()
                                val existing = uiState.hosts.firstOrNull { it.ip == gwIp }
                                    ?: ScannedHost(
                                        key = runCatching { com.aesoltec.afrowebserv.data.network.ScannerEngine.ipToLong(gwIp) }.getOrDefault(0L),
                                        ip = gwIp,
                                        name = "Passerelle active",
                                        isGateway = true,
                                        dhcpStatus = DhcpStatus.NONE
                                    )
                                selectedHostForAction = existing
                                scannerViewModel.rePingHost(gwIp, burstCount = 4)
                            },
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }

    // Host Details, DHCP Classification Override & Multi-Ping Test Dialog
    activeDetailHost?.let { host ->
        val visual = DeviceVisuals.forDevice(host.deviceType, host.dhcpStatus)
        val isManualOverride = uiState.manualAuthorizedDhcpIps.contains(host.ip) ||
            uiState.manualRogueDhcpIps.contains(host.ip)

        AlertDialog(
            onDismissRequest = { selectedHostForAction = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .background(visual.primaryColor),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(visual.icon, contentDescription = host.deviceType.label, tint = Color.White, modifier = Modifier.size(22.dp))
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = host.ip,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = visual.primaryColor
                        )
                        Text(
                            text = host.name.ifBlank { host.deviceType.label },
                            style = MaterialTheme.typography.bodySmall,
                            color = AfroTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    LatencyBadge(host = host)
                }
            },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // DHCP Status Banner inside dialog
                    if (host.dhcpStatus != DhcpStatus.NONE) {
                        Surface(
                            color = visual.containerColor,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, visual.primaryColor.copy(alpha = 0.6f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(
                                    text = host.dhcpStatus.label,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = visual.primaryColor
                                )
                                if (host.dhcpNote.isNotEmpty()) {
                                    Text(
                                        text = host.dhcpNote,
                                        fontSize = 11.sp,
                                        color = AfroTextInk
                                    )
                                }
                            }
                        }
                    }

                    // Tech info card
                    Surface(
                        color = AfroBackground,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DetailLine("Type détecté", host.deviceType.label)
                            DetailLine("Adresse MAC", host.mac.ifEmpty { "Non exposée" }, monospace = true)
                            DetailLine("Fabricant", host.vendor.ifEmpty { "Inconnu" })
                            DetailLine("Système", host.os.ifEmpty { "Non identifié" })
                            if (host.signalDbm != null) {
                                DetailLine("Signal Wi-Fi", "${host.signalDbm} dBm", monospace = true)
                            }
                            if (host.ports.isNotEmpty()) {
                                DetailLine("Services", host.formatServices())
                            }
                            if (host.mndpInfo.isNotEmpty()) {
                                DetailLine("MNDP", host.mndpInfo)
                            }
                            if (host.web.isNotEmpty()) {
                                DetailLine("Serveur Web", host.web)
                            }
                        }
                    }

                    // Manual DHCP Authority Controls for Field Technicians
                    Text(
                        text = "Rôle DHCP (audit terrain)",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        color = AfroTextInk
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedButton(
                            onClick = { scannerViewModel.markDhcpAsAuthorized(host.ip) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AfroGreenPrimary),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_mark_dhcp_ok")
                        ) {
                            Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Autoriser", fontSize = 11.sp, color = AfroGreenPrimary)
                        }
                        OutlinedButton(
                            onClick = { scannerViewModel.markDhcpAsRogue(host.ip) },
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AfroError),
                            contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_mark_dhcp_rogue")
                        ) {
                            Icon(Icons.Default.GppBad, contentDescription = null, tint = AfroError, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Rogue!", fontSize = 11.sp, color = AfroError, fontWeight = FontWeight.Bold)
                        }
                        if (isManualOverride) {
                            TextButton(
                                onClick = { scannerViewModel.resetDhcpOverride(host.ip) },
                                modifier = Modifier.height(48.dp)
                            ) {
                                Text("Auto", fontSize = 11.sp)
                            }
                        }
                    }

                    // Live Multi-Ping Burst Test + Chart
                    OutlinedButton(
                        onClick = { scannerViewModel.rePingHost(host.ip, burstCount = 4) },
                        enabled = uiState.pingingHostIp != host.ip,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_dialog_ping_burst")
                    ) {
                        if (uiState.pingingHostIp == host.ip) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Test Ping x4 en cours…")
                        } else {
                            Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(uiState.lastRePingText ?: "Test Ping x4 (RTT, Jitter & Pertes)", fontSize = 12.sp)
                        }
                    }

                    val summary = uiState.lastPingSummary
                    if (summary != null && summary.ip == host.ip && summary.samplesMs.isNotEmpty()) {
                        PingMiniBarChart(summary = summary)
                    }

                    // Web Interface Actions
                    if (host.hasWeb) {
                        Button(
                            onClick = {
                                selectedHostForAction = null
                                onOpenWeb(host.bestWebUrl())
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (host.isMikroTik) "Ouvrir WebFig (Interface Routeur)" else "Ouvrir l'interface Web",
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                selectedHostForAction = null
                                onOpenWeb("http://${host.ip}")
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("HTTP :80", fontSize = 12.sp, maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                selectedHostForAction = null
                                onOpenWeb("https://${host.ip}")
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(15.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("HTTPS :443", fontSize = 12.sp, maxLines = 1)
                        }
                    }

                    if (host.isMikroTik || host.ports.contains(8728) || host.ports.contains(8291)) {
                        if (onOpenWizard != null) {
                            Button(
                                onClick = {
                                    val suggested = host.name.ifBlank { "MikroTik ${host.ip.substringAfterLast('.')}" }
                                    selectedHostForAction = null
                                    onOpenWizard(host.ip, suggested)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text("Configurer avec le Wizard", fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val suggested = host.name.ifBlank { "MikroTik ${host.ip.substringAfterLast('.')}" }
                                selectedHostForAction = null
                                onAddRouterFromScanner(host.ip, suggested)
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ajouter au Tableau de bord")
                        }
                    }

                    if (host.mac.isNotEmpty()) {
                        TextButton(
                            onClick = { scannerViewModel.sendWakeOnLan(host.mac, host.ip) },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Réveiller via Wake-on-LAN")
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            selectedHostForAction = null
                            onOpenPortScanner(host.ip)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Lan, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Audit Ports TCP (${host.ip})", fontSize = 12.sp)
                    }

                    TextButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(host.describe()))
                            selectedHostForAction = null
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copier la fiche technique")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedHostForAction = null }) {
                    Text("Fermer")
                }
            }
        )
    }

    // Wake-on-LAN Feedback
    uiState.wolFeedback?.let { msg ->
        AlertDialog(
            onDismissRequest = { scannerViewModel.clearWolFeedback() },
            title = { Text("Wake-on-LAN") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { scannerViewModel.clearWolFeedback() }) {
                    Text("OK")
                }
            }
        )
    }

    if (showHistoryDialog) {
        ScannerHistoryDialog(
            scanHistory = scanHistory,
            lastDiffReport = uiState.lastDiffReport,
            hasCurrentHosts = uiState.hosts.isNotEmpty(),
            onDeleteSession = { scannerViewModel.deleteScanSession(it) },
            onRestoreSession = { scannerViewModel.restoreScanSession(it) },
            onCompareSession = { scannerViewModel.compareCurrentWithSession(it) },
            onClearHistory = { scannerViewModel.clearScanHistory() },
            onDismiss = { showHistoryDialog = false }
        )
    }

    // Export Format Dialog
    if (showExportFormatDialog) {
        ScannerExportFormatDialog(
            hostCount = uiState.filteredHosts.size,
            onExportCsv = { onExportFile(scannerViewModel.exportData("CSV"), "scan-reseau-dhcp.csv") },
            onExportTxt = { onExportFile(scannerViewModel.exportData("TXT"), "scan-reseau-dhcp.txt") },
            onExportXml = { onExportFile(scannerViewModel.exportData("XML"), "scan-reseau-dhcp.xml") },
            onOpenThermalPrinter = onOpenThermalPrinter,
            onDismiss = { showExportFormatDialog = false }
        )
    }
}

