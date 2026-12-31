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
                            color = if (uiState.rogueDhcpCount > 0) Color(0xFFFFCDD2) else Color.White.copy(alpha = 0.82f)
                        )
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
                            modifier = Modifier.weight(1f).height(48.dp).testTag("btn_mark_dhcp_ok")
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
                            modifier = Modifier.weight(1f).height(48.dp).testTag("btn_mark_dhcp_rogue")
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
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_dialog_ping_burst")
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
                            modifier = Modifier.fillMaxWidth().height(48.dp)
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
                            modifier = Modifier.weight(1f).height(48.dp)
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
                            modifier = Modifier.weight(1f).height(48.dp)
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
                                modifier = Modifier.fillMaxWidth().height(48.dp)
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
                            modifier = Modifier.fillMaxWidth().height(48.dp)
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
                        modifier = Modifier.fillMaxWidth().height(48.dp)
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
        val dateFmt = remember { java.text.SimpleDateFormat("dd/MM/yyyy HH:mm", java.util.Locale.FRANCE) }
        AlertDialog(
            onDismissRequest = { showHistoryDialog = false },
            title = { Text("Historique Scans IP (${scanHistory.size})", fontWeight = FontWeight.Bold) },
            text = {
                Column(
                    modifier = Modifier.verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.lastDiffReport?.let { diff ->
                        Surface(
                            color = if (diff.newRogueDhcpIps.isNotEmpty() || diff.macChanges.isNotEmpty()) AfroErrorContainer else AfroGreenContainer,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(
                                1.dp,
                                if (diff.newRogueDhcpIps.isNotEmpty() || diff.macChanges.isNotEmpty()) AfroError else AfroGreenPrimary
                            ),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("scanner_diff_report_card")
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(
                                    text = "Comparatif Avant / Après (${dateFmt.format(java.util.Date(diff.baselineTimestampMs))})",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.5.sp,
                                    color = AfroTextInk
                                )
                                Text(
                                    text = diff.summaryLine,
                                    fontSize = 11.sp,
                                    color = AfroTextInk
                                )
                                if (diff.newRogueDhcpIps.isNotEmpty()) {
                                    Text(
                                        text = "Nouveaux Rogue : ${diff.newRogueDhcpIps.joinToString(", ")}",
                                        fontSize = 10.sp,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = AfroError
                                    )
                                }
                                if (diff.macChanges.isNotEmpty()) {
                                    Text(
                                        text = "MAC modifiée : ${diff.macChanges.joinToString(", ") { "${it.ip} (${it.previousMac} → ${it.currentMac})" }}",
                                        fontSize = 10.sp,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = AfroError
                                    )
                                }
                            }
                        }
                    }
                    if (scanHistory.isEmpty()) {
                        Text(
                            "Aucun scan archivé pour le moment. Chaque scan IP terminé est sauvegardé automatiquement dans Room.",
                            fontSize = 12.sp,
                            color = AfroTextMuted
                        )
                    } else {
                        scanHistory.forEach { item ->
                            val s = item.session
                            Surface(
                                color = AfroBackground,
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "${s.startIp} → ${s.endIp}",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                color = AfroTextInk
                                            )
                                            Text(
                                                dateFmt.format(java.util.Date(s.scannedAtMs)),
                                                fontSize = 11.sp,
                                                color = AfroTextMuted
                                            )
                                        }
                                        IconButton(onClick = { scannerViewModel.deleteScanSession(s.id) }) {
                                            Icon(Icons.Default.DeleteOutline, contentDescription = "Supprimer archive", tint = AfroError)
                                        }
                                    }
                                    Text(
                                        s.summary.ifBlank { "${s.hostCount} hôte(s)" },
                                        fontSize = 11.sp,
                                        color = AfroTextInk
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        TextButton(
                                            onClick = {
                                                scannerViewModel.restoreScanSession(item)
                                                showHistoryDialog = false
                                            },
                                            modifier = Modifier.weight(1f)
                                        ) {
                                            Text("Charger", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                        }
                                        if (uiState.hosts.isNotEmpty()) {
                                            TextButton(
                                                onClick = { scannerViewModel.compareCurrentWithSession(item) },
                                                modifier = Modifier
                                                    .weight(1f)
                                                    .testTag("btn_diff_session_${s.id}")
                                            ) {
                                                Text("Comparer", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showHistoryDialog = false }) { Text("Fermer") }
            },
            dismissButton = {
                if (scanHistory.isNotEmpty()) {
                    TextButton(onClick = { scannerViewModel.clearScanHistory() }) {
                        Text("Purger", color = AfroError)
                    }
                }
            }
        )
    }

    // Export Format Dialog
    if (showExportFormatDialog) {
        AlertDialog(
            onDismissRequest = { showExportFormatDialog = false },
            title = { Text("Exporter (${uiState.filteredHosts.size} hôtes)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            showExportFormatDialog = false
                            onExportFile(scannerViewModel.exportData("CSV"), "scan-reseau-dhcp.csv")
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Tableau CSV (Excel / LibreOffice)")
                    }
                    Button(
                        onClick = {
                            showExportFormatDialog = false
                            onExportFile(scannerViewModel.exportData("TXT"), "scan-reseau-dhcp.txt")
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Rapport Texte (.txt)")
                    }
                    Button(
                        onClick = {
                            showExportFormatDialog = false
                            onExportFile(scannerViewModel.exportData("XML"), "scan-reseau-dhcp.xml")
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Données structurées XML (.xml)")
                    }
                    OutlinedButton(
                        onClick = {
                            showExportFormatDialog = false
                            onOpenThermalPrinter()
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_scanner_print_escpos")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Imprimer rapport thermique (ESC/POS)")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportFormatDialog = false }) {
                    Text("Annuler")
                }
            }
        )
    }
}

@Composable
private fun SubnetScannerTabContent(
    uiState: ScannerUiState,
    onSelectSubnet: (com.aesoltec.afrowebserv.data.network.NetworkInfo) -> Unit,
    onUpdateStartIp: (String) -> Unit,
    onUpdateEndIp: (String) -> Unit,
    onToggleDepth: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onOpenExport: () -> Unit,
    onUpdateSearch: (String) -> Unit,
    onUpdateFilter: (ScannerFilter) -> Unit,
    onSelectHost: (ScannedHost) -> Unit,
    onQuickPing: (String) -> Unit,
    onOpenWeb: (String) -> Unit,
    onOpenWizard: ((ip: String, suggestedName: String) -> Unit)?,
    onOpenPortScan: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Local subnet selector chips
        if (uiState.subnets.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.subnets.forEach { net ->
                    val isActive = NetsUtil.isIpInCidr(uiState.startIp, net.subnet)
                    FilterChip(
                        selected = isActive,
                        onClick = { onSelectSubnet(net) },
                        label = {
                            Text(
                                "${net.interfaceName}: ${net.subnet}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroGreenContainer,
                            selectedLabelColor = AfroGreenPrimary
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        // IP range inputs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = uiState.startIp,
                onValueChange = onUpdateStartIp,
                label = { Text("IP début") },
                singleLine = true,
                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 14.sp),
                modifier = Modifier.weight(1f).testTag("input_scan_start")
            )
            OutlinedTextField(
                value = uiState.endIp,
                onValueChange = onUpdateEndIp,
                label = { Text("IP fin") },
                singleLine = true,
                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 14.sp),
                modifier = Modifier.weight(1f).testTag("input_scan_end")
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = !uiState.extendedPortScan,
                onClick = { if (uiState.extendedPortScan) onToggleDepth() },
                label = { Text("Ports : Rapide (17)", fontSize = 12.sp) },
                enabled = !uiState.isScanning
            )
            FilterChip(
                selected = uiState.extendedPortScan,
                onClick = { if (!uiState.extendedPortScan) onToggleDepth() },
                label = { Text("Étendu (32 ports)", fontSize = 12.sp) },
                enabled = !uiState.isScanning,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AfroGreenContainer,
                    selectedLabelColor = AfroGreenPrimary
                )
            )
        }
        Spacer(modifier = Modifier.height(6.dp))

        // Primary actions row (Scan / Stop / Export)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onStartScan,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                enabled = !uiState.isScanning,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1.2f).height(48.dp).testTag("btn_start_scan")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Scanner", maxLines = 1)
            }

            Button(
                onClick = onStopScan,
                colors = ButtonDefaults.buttonColors(containerColor = AfroError),
                enabled = uiState.isScanning,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).height(48.dp).testTag("btn_stop_scan")
            ) {
                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Stop", maxLines = 1)
            }

            Button(
                onClick = onOpenExport,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGoldDark),
                enabled = uiState.filteredHosts.isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1.1f).height(48.dp).testTag("btn_export_scan")
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Exporter", maxLines = 1)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = uiState.statusMessage,
            style = MaterialTheme.typography.labelMedium,
            color = if (uiState.rogueDhcpCount > 0) AfroError else AfroTextMuted,
            fontWeight = if (uiState.rogueDhcpCount > 0) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 2.dp)
        )

        // Search + Category Filters
        if (uiState.hosts.isNotEmpty() || uiState.searchQuery.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onUpdateSearch,
                placeholder = { Text("Filtrer par IP, MAC, type, fabricant, DHCP…", fontSize = 13.sp) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("input_scan_filter")
            )

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScannerFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        ScannerFilter.ALL -> uiState.hosts.size
                        ScannerFilter.ROGUE_DHCP -> uiState.rogueDhcpCount
                        ScannerFilter.DHCP_CAPABLE -> uiState.dhcpCapableCount
                        ScannerFilter.MIKROTIK -> uiState.hosts.count { it.isMikroTik }
                        ScannerFilter.PINGABLE -> uiState.hosts.count { it.ping }
                        ScannerFilter.PORTS -> uiState.hosts.count { it.ports.isNotEmpty() }
                    }
                    val selectedColor = when (filter) {
                        ScannerFilter.ROGUE_DHCP -> AfroError
                        ScannerFilter.DHCP_CAPABLE -> AfroOrange
                        else -> AfroGreenPrimary
                    }
                    FilterChip(
                        selected = uiState.selectedFilter == filter,
                        onClick = { onUpdateFilter(filter) },
                        label = { Text("${filter.label} ($count)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = selectedColor,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }

        if (uiState.arpRestricted && !uiState.isScanning && uiState.hosts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                color = AfroWarningBg,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Android limite la lecture directe de la table ARP : certaines MAC proviennent de NetBIOS/MNDP.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AfroWarningText,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val displayed = uiState.filteredHosts
        if (displayed.isEmpty() && !uiState.isScanning) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Radar,
                            contentDescription = null,
                            tint = AfroGreenPrimary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (uiState.hosts.isEmpty()) "Prêt à explorer le sous-réseau" else "Aucun résultat pour ce filtre",
                            style = MaterialTheme.typography.titleMedium,
                            color = AfroTextInk
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (uiState.hosts.isEmpty()) {
                                "Détecte les équipements actifs, types (Routeur, AP, PC, Caméra, Imprimante), serveurs DHCP possibles (orange) et DHCP non autorisés/rogue (rouge)."
                            } else {
                                "Modifiez le filtre actif ou la recherche ci-dessus."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = AfroTextMuted
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(displayed, key = { it.key }) { host ->
                    ScannedHostCard(
                        host = host,
                        isPinging = uiState.pingingHostIp == host.ip,
                        onClick = { onSelectHost(host) },
                        onQuickPing = { onQuickPing(host.ip) },
                        onOpenWeb = onOpenWeb,
                        onOpenWizard = onOpenWizard,
                        onOpenPortScan = { onOpenPortScan(host.ip) }
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScannedHostCard(
    host: ScannedHost,
    isPinging: Boolean,
    onClick: () -> Unit,
    onQuickPing: () -> Unit,
    onOpenWeb: (String) -> Unit = {},
    onOpenWizard: ((ip: String, suggestedName: String) -> Unit)? = null,
    onOpenPortScan: () -> Unit = {}
) {
    val visual = DeviceVisuals.forDevice(host.deviceType, host.dhcpStatus)
    val isRogue = host.dhcpStatus == DhcpStatus.ROGUE_UNAUTHORIZED
    val isCapable = host.dhcpStatus == DhcpStatus.CAPABLE_IDLE

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isRogue -> AfroErrorContainer.copy(alpha = 0.45f)
                isCapable -> AfroWarningBg.copy(alpha = 0.35f)
                else -> Color.White
            }
        ),
        border = BorderStroke(
            width = if (isRogue) 2.dp else if (isCapable) 1.5.dp else 1.dp,
            color = when {
                isRogue -> AfroError
                isCapable -> AfroOrange
                host.isMikroTik -> AfroGreenPrimary.copy(alpha = 0.45f)
                else -> AfroOutline
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("host_card_${host.ip}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Distinct device type logo avatar & color
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (isRogue || isCapable) visual.primaryColor else visual.containerColor)
                        .border(1.5.dp, visual.primaryColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = host.deviceType.label,
                        tint = if (isRogue || isCapable) Color.White else visual.primaryColor,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = host.ip,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (isRogue) AfroError else if (isCapable) AfroWarningText else AfroTextInk
                        )
                        if (host.dhcpStatus != DhcpStatus.NONE) {
                            Surface(
                                color = visual.primaryColor,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = host.dhcpStatus.badgeText,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        } else {
                            Surface(
                                color = visual.containerColor,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = visual.shortBadge,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = visual.primaryColor,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append(host.name.ifEmpty { host.deviceType.label })
                            if (host.vendor.isNotEmpty() && !host.name.contains(host.vendor, ignoreCase = true)) {
                                append(" · ${host.vendor}")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = AfroTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    LatencyBadge(host = host)
                    host.signalDbm?.let { dbm ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(
                                Icons.Default.Wifi,
                                contentDescription = "Signal Wi-Fi",
                                tint = DeviceVisuals.signalColor(dbm),
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "$dbm dBm",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = DeviceVisuals.signalColor(dbm)
                            )
                        }
                    }
                }
            }

            if (host.dhcpNote.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = host.dhcpNote,
                    fontSize = 11.sp,
                    fontWeight = if (isRogue) FontWeight.Bold else FontWeight.Medium,
                    color = visual.primaryColor
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "MAC: ${host.mac.ifEmpty { "—" }}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AfroTextMuted
                )
                if (host.os.isNotEmpty()) {
                    Text(
                        text = host.os,
                        style = MaterialTheme.typography.labelSmall,
                        color = AfroTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (host.ports.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    host.ports.take(8).forEach { port ->
                        val portLabel = when (port) {
                            21 -> "21 FTP"
                            22 -> "22 SSH"
                            23 -> "23 Telnet"
                            53 -> "53 DNS"
                            80 -> "80 HTTP"
                            443 -> "443 HTTPS"
                            445 -> "445 SMB"
                            554 -> "554 RTSP"
                            3306 -> "3306 MySQL"
                            3389 -> "3389 RDP"
                            5060 -> "5060 SIP"
                            8080 -> "8080 Web"
                            8291 -> "8291 WinBox"
                            8728 -> "8728 API"
                            8729 -> "8729 API-SSL"
                            else -> port.toString()
                        }
                        val isRouterPort = port == 8291 || port == 8728 || port == 8729 || port == 53
                        Surface(
                            color = if (isRouterPort) visual.containerColor else AfroBackground,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = portLabel,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = if (isRouterPort) FontWeight.Bold else FontWeight.Normal,
                                color = if (isRouterPort) visual.primaryColor else AfroTextInk,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (host.ports.size > 8) {
                        Text(
                            text = "+${host.ports.size - 8}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AfroTextMuted,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onQuickPing,
                    enabled = !isPinging,
                    modifier = Modifier.weight(0.95f).height(48.dp),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    if (isPinging) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Ping", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (host.hasWeb) {
                    OutlinedButton(
                        onClick = { onOpenWeb(host.bestWebUrl()) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            if (host.isMikroTik) "WebFig" else "Web",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenPortScan,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Lan, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ports", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                if (host.isMikroTik && onOpenWizard != null) {
                    Button(
                        onClick = {
                            onOpenWizard(host.ip, host.name.ifBlank { "MikroTik ${host.ip.substringAfterLast('.')}" })
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text("Wizard", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun PingMiniBarChart(summary: PingTestSummary) {
    Surface(
        color = AfroBackground,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Paquets ${summary.receivedCount}/${summary.sentCount}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = AfroTextInk
                )
                Text(
                    "Min ${summary.minMs?.let { String.format(java.util.Locale.ROOT, "%.1f", it) } ?: "—"} · Max ${summary.maxMs?.let { String.format(java.util.Locale.ROOT, "%.1f", it) } ?: "—"} ms",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = AfroTextMuted
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
            ) {
                val maxVal = (summary.samplesMs.maxOrNull() ?: 50.0).coerceAtLeast(10.0)
                val barCount = summary.samplesMs.size.coerceAtLeast(1)
                val gap = 8f
                val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(8f)
                summary.samplesMs.forEachIndexed { idx, ms ->
                    val frac = (ms / maxVal).toFloat().coerceIn(0.18f, 1f)
                    val h = size.height * frac
                    val color = when {
                        ms < 15.0 -> AfroSuccess
                        ms < 60.0 -> AfroOrange
                        else -> AfroError
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(idx * (barW + gap), size.height - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
            }
        }
    }
}

@Composable
private fun LatencyBadge(host: ScannedHost) {
    val (bg, fg) = when {
        host.latencySource == LatencySource.MNDP && host.latencyMs == null -> AfroPurple.copy(alpha = 0.12f) to AfroPurple
        host.latencyTier == LatencyTier.EXCELLENT -> AfroSuccessContainer to AfroSuccess
        host.latencyTier == LatencyTier.GOOD -> AfroWarningBg to AfroWarningText
        host.latencyTier == LatencyTier.SLOW -> AfroErrorContainer to AfroError
        else -> AfroInfoContainer to AfroInfo
    }
    val text = when {
        host.latencySource == LatencySource.MNDP && host.latencyMs == null -> "MNDP"
        host.latencySource == LatencySource.TCP -> "TCP ${host.formattedLatency()}"
        else -> host.formattedLatency()
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String, monospace: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontFamily = if (monospace) JetBrainsMonoFontFamily else null,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = AfroTextInk,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
