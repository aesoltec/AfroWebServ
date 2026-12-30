package com.aesoltec.afrowebserv.ui.home

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.mikhmon.VoucherTemplate
import com.aesoltec.afrowebserv.data.network.DeviceIpInfo
import com.aesoltec.afrowebserv.data.network.SnmpConfig
import com.aesoltec.afrowebserv.data.routeros.RouterTelemetry
import com.aesoltec.afrowebserv.data.server.LocalServerStatus
import com.aesoltec.afrowebserv.ui.noc.MultiWanLinkStatusWidget
import com.aesoltec.afrowebserv.ui.telemetry.RoomSyncStatusCard
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDeep
import com.aesoltec.afrowebserv.ui.theme.AfroGreenLight
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily

@Composable
fun HomeScreen(
    uiState: DashboardUiState,
    localServerStatus: LocalServerStatus,
    onToggleLocalServer: (Boolean) -> Unit,
    onOpenLocalWeb: (String) -> Unit,
    onOpenLocalMikhmon: (MikhmonSite) -> Unit,
    onOpenServerManager: () -> Unit,
    onSelectSite: (MikhmonSite) -> Unit,
    onRefreshTelemetry: () -> Unit,
    onDiscoverMndp: () -> Unit,
    onDismissMndpDialog: () -> Unit,
    onOpenAfroBox: (MikhmonSite) -> Unit,
    onOpenWebFig: (String) -> Unit,
    onOpenScanner: () -> Unit,
    onOpenWizard: () -> Unit,
    onOpenHealth: (MikhmonSite) -> Unit,
    onAddZip: () -> Unit,
    onBackupVault: (String) -> Unit,
    onRestoreVault: (String) -> Unit,
    onKeepAlive: () -> Unit,
    onSaveSite: (MikhmonSite) -> Unit,
    onRenameSite: (String, String) -> Unit,
    onDeleteSite: (String) -> Unit,
    onLoadExistingTickets: () -> Unit,
    onGenerateAndPrintBatch: (String, Int, String, String, String, VoucherTemplate, Boolean) -> Unit,
    onPrintExistingTickets: (String, VoucherTemplate) -> Unit,
    onClearBanner: () -> Unit,
    onRefreshLocalIp: () -> Unit = {},
    onRunHeatmapProbe: () -> Unit = {},
    onToggleHeatmapLive: () -> Unit = {},
    onHeatmapVisibilityChanged: (Boolean) -> Unit = {},
    onAddCustomHeatmapNode: (String, String) -> Unit = { _, _ -> },
    onRemoveCustomHeatmapNode: (String) -> Unit = {},
    onPollSnmpNow: () -> Unit = {},
    onToggleSnmpLive: () -> Unit = {},
    onSaveSnmpConfig: (SnmpConfig) -> Unit = {},
    onOpenSubnetVlan: () -> Unit = {},
    onOpenSpeedTest: () -> Unit = {},
    onOpenMultiWan: () -> Unit = {},
    onRefreshMultiWanWidget: () -> Unit = {},
    onOpenWanProbes: () -> Unit = {},
    onOpenFailoverLog: () -> Unit = {},
    onOpenPortScanner: () -> Unit = {},
    onOpenSwissKnife: () -> Unit = {},
    onExportHeatmapCsv: () -> Unit = {},
    onOpenFieldLog: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    onRefreshLocalIp()
                    onHeatmapVisibilityChanged(true)
                }
                Lifecycle.Event.ON_PAUSE -> {
                    onHeatmapVisibilityChanged(false)
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            onHeatmapVisibilityChanged(false)
            lifecycleOwner.lifecycle.removeObserver(observer)
        }
    }

    var showBackupDialog by remember { mutableStateOf(false) }
    var showRestoreDialog by remember { mutableStateOf(false) }
    var editingSite by remember { mutableStateOf<MikhmonSite?>(null) }
    var isCreatingSite by remember { mutableStateOf(false) }
    var showVoucherDialog by remember { mutableStateOf(false) }

    val selectedSite = uiState.selectedSite
    val telemetry = uiState.telemetry
    val hasDefaultPassword = uiState.sites.any { it.isDefaultPassword }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .testTag("home_screen"),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // 1. Edge-to-Edge Hero Header + Embedded Server Control + Live Router Selector
        item {
            DashboardHeroHeader(
                sites = uiState.sites,
                selectedSite = selectedSite,
                telemetry = telemetry,
                localServerStatus = localServerStatus,
                deviceIpInfo = uiState.deviceIpInfo,
                isRefreshing = uiState.isRefreshing,
                isDiscoveringMndp = uiState.isDiscoveringMndp,
                lastSyncedAt = uiState.lastSyncedAt,
                onSelectSite = onSelectSite,
                onRefresh = onRefreshTelemetry,
                onRefreshLocalIp = onRefreshLocalIp,
                onDiscoverMndp = onDiscoverMndp,
                onToggleServer = onToggleLocalServer,
                onOpenLocalWeb = { onOpenLocalWeb(localServerStatus.baseUrl) },
                onOpenServerManager = onOpenServerManager
            )
        }

        // Status Feedback Banner
        if (uiState.statusBannerMessage != null) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = AfroInfoContainer),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .clickable { onClearBanner() }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AfroInfo, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(
                            text = uiState.statusBannerMessage,
                            color = AfroTextInk,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }

        // Background Offline Sync Status Card (Room DB & Telemetry)
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                RoomSyncStatusCard(
                    onOpenJournal = onOpenFieldLog
                )
            }
        }

        // 2. MikroTik Hotspot Status Card
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                MikroTikStatusCard(
                    site = selectedSite,
                    telemetry = telemetry,
                    isRefreshing = uiState.isRefreshing,
                    localSubnet = uiState.localNetworks.firstOrNull { !it.isVpn }?.subnet ?: "Non connecté",
                    onConfigureRouter = {
                        if (selectedSite != null) {
                            editingSite = selectedSite
                            isCreatingSite = false
                        } else {
                            editingSite = MikhmonSite(
                                id = "site_${System.currentTimeMillis()}",
                                name = "",
                                ip = uiState.deviceIpInfo?.gatewayIp.orEmpty(),
                                port = 8728,
                                user = "admin",
                                pass = ""
                            )
                            isCreatingSite = true
                        }
                    },
                    onOpenAfroBox = {
                        val targetSite = selectedSite ?: MikhmonSite(
                            id = "default",
                            name = "Passerelle / Équipement",
                            ip = uiState.deviceIpInfo?.gatewayIp.orEmpty()
                        )
                        onOpenAfroBox(targetSite)
                    },
                    onRefresh = onRefreshTelemetry
                )
            }
        }

        // 3. Connected Device Counts Grid (Adaptive 2x2 or 4-column)
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                ConnectedDeviceMetricsGrid(telemetry = telemetry)
            }
        }

        // 3b. Visual Ping Latency & Packet Loss Heatmap
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                PingHeatmapCard(
                    nodes = uiState.heatmapNodes,
                    isProbing = uiState.isHeatmapProbing,
                    isLive = uiState.isHeatmapLive,
                    lastUpdated = uiState.heatmapLastUpdated,
                    onRunProbeNow = onRunHeatmapProbe,
                    onToggleLive = onToggleHeatmapLive,
                    onAddCustomNode = onAddCustomHeatmapNode,
                    onRemoveCustomNode = onRemoveCustomHeatmapNode,
                    onOpenNodeWeb = onOpenWebFig,
                    onExportCsv = onExportHeatmapCsv
                )
            }
        }

        // 3c. Real-Time SNMPv2c Router Health & Interface Error Rates
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                SnmpMonitorCard(
                    config = uiState.snmpConfig,
                    snapshot = uiState.snmpSnapshot,
                    cpuHistory = uiState.snmpCpuHistory,
                    memHistory = uiState.snmpMemHistory,
                    isPolling = uiState.isSnmpPolling,
                    isLive = uiState.isSnmpLive,
                    defaultHost = selectedSite?.ip.orEmpty(),
                    suggestedGateway = uiState.deviceIpInfo?.gatewayIp.orEmpty(),
                    onPollNow = onPollSnmpNow,
                    onToggleLive = onToggleSnmpLive,
                    onSaveConfig = onSaveSnmpConfig
                )
            }
        }

        // 3d. Interactive Real-Time Multi-WAN Link Status & Distribution Gauges
        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                MultiWanLinkStatusWidget(
                    liveStatus = uiState.multiWanLiveStatus,
                    isLoading = uiState.isMultiWanLoading,
                    lastUpdated = uiState.multiWanLastUpdated,
                    routerLabel = selectedSite?.name.orEmpty(),
                    onRefresh = onRefreshMultiWanWidget,
                    onOpenStudio = onOpenMultiWan,
                    onOpenProbes = onOpenWanProbes,
                    onOpenFailoverLog = onOpenFailoverLog
                )
            }
        }

        // 4. Primary Quick Actions: Voucher Printing & Network Scanner
        item {
            Column(modifier = Modifier.padding(horizontal = 16.dp)) {
                Text(
                    text = "Actions Rapides",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(bottom = 10.dp)
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    PrimaryActionTile(
                        title = "Imprimer Tickets",
                        subtitle = "Générer & PDF / Thermique",
                        icon = Icons.Default.Print,
                        gradientColors = listOf(AfroGoldSecondary, AfroGoldDark),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_quick_voucher_print"),
                        onClick = {
                            if (selectedSite == null) {
                                Toast.makeText(context, "Configurez d'abord un routeur pour générer des tickets.", Toast.LENGTH_SHORT).show()
                                editingSite = MikhmonSite(
                                    id = "site_${System.currentTimeMillis()}",
                                    name = "",
                                    ip = uiState.deviceIpInfo?.gatewayIp.orEmpty(),
                                    port = 8728,
                                    user = "admin",
                                    pass = ""
                                )
                                isCreatingSite = true
                            } else {
                                onLoadExistingTickets()
                                showVoucherDialog = true
                            }
                        }
                    )
                    PrimaryActionTile(
                        title = "Scanner Réseau",
                        subtitle = "IP, MAC & Latence Ping",
                        icon = Icons.Default.Radar,
                        gradientColors = listOf(AfroGreenPrimary, AfroGreenDark),
                        modifier = Modifier
                            .weight(1f)
                            .testTag("btn_quick_network_scanner"),
                        onClick = onOpenScanner
                    )
                }

                Spacer(modifier = Modifier.height(10.dp))

                // Secondary quick actions grid (2x2 for generous label legibility)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CompactToolChip(
                        title = "Santé & Diag",
                        icon = Icons.Default.NetworkCheck,
                        color = AfroSuccess,
                        modifier = Modifier.weight(1f).testTag("btn_quick_health"),
                        onClick = {
                            val targetSite = selectedSite ?: MikhmonSite(
                                id = "default",
                                name = "Passerelle / Équipement",
                                ip = uiState.deviceIpInfo?.gatewayIp.orEmpty()
                            )
                            onOpenHealth(targetSite)
                        }
                    )
                    CompactToolChip(
                        title = "Wizard",
                        icon = Icons.Default.Settings,
                        color = AfroGreenPrimary,
                        modifier = Modifier.weight(1f).testTag("btn_quick_wizard"),
                        onClick = onOpenWizard
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CompactToolChip(
                        title = "AfroBox",
                        icon = Icons.Default.TableChart,
                        color = AfroPurple,
                        modifier = Modifier.weight(1f).testTag("btn_quick_afrobox"),
                        onClick = {
                            val targetSite = selectedSite ?: MikhmonSite(
                                id = "default",
                                name = "Passerelle / Équipement",
                                ip = uiState.deviceIpInfo?.gatewayIp.orEmpty()
                            )
                            onOpenAfroBox(targetSite)
                        }
                    )
                    CompactToolChip(
                        title = "WebFig",
                        icon = Icons.Default.Language,
                        color = AfroInfo,
                        modifier = Modifier.weight(1f).testTag("btn_quick_webfig"),
                        onClick = {
                            val target = selectedSite?.ip?.takeIf { it.isNotBlank() }
                                ?: uiState.deviceIpInfo?.gatewayIp.orEmpty()
                            onOpenWebFig(target)
                        }
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CompactToolChip(
                        title = "VLAN & CIDR",
                        icon = Icons.Default.AccountTree,
                        color = AfroGreenPrimary,
                        modifier = Modifier.weight(1f).testTag("btn_quick_subnet_vlan"),
                        onClick = onOpenSubnetVlan
                    )
                    CompactToolChip(
                        title = "Test Débit",
                        icon = Icons.Default.Speed,
                        color = AfroInfo,
                        modifier = Modifier.weight(1f).testTag("btn_quick_speed_test"),
                        onClick = onOpenSpeedTest
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    CompactToolChip(
                        title = "Multi-WAN FAI",
                        icon = Icons.AutoMirrored.Filled.AltRoute,
                        color = Color(0xFF0E7490),
                        modifier = Modifier.weight(1f).testTag("btn_quick_multi_wan"),
                        onClick = onOpenMultiWan
                    )
                    CompactToolChip(
                        title = "Ports TCP",
                        icon = Icons.Default.Lan,
                        color = AfroPurple,
                        modifier = Modifier.weight(1f).testTag("btn_quick_port_scanner"),
                        onClick = onOpenPortScanner
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                CompactToolChip(
                    title = "Couteau Suisse IT (DNS · SSL · TCP · WHOIS · ARP · Mémento)",
                    icon = Icons.Default.Build,
                    color = AfroGreenPrimary,
                    modifier = Modifier.fillMaxWidth().testTag("btn_quick_swiss_knife"),
                    onClick = onOpenSwissKnife
                )
            }
        }

        // Security Warning if default password
        if (hasDefaultPassword) {
            item {
                Card(
                    colors = CardDefaults.cardColors(containerColor = AfroWarningBg),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .testTag("warning_card")
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Warning,
                            contentDescription = "Avertissement",
                            tint = AfroWarningText,
                            modifier = Modifier.size(22.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Text(
                            text = "Un profil utilise encore le mot de passe 1234. Touchez ⋮ sur la fiche du routeur pour définir vos identifiants API réels.",
                            color = AfroWarningText,
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // 5. "Mes Routeurs Mikhmon" section header
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 16.dp, end = 8.dp, top = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Mes Routeurs Mikhmon",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground
                )
                TextButton(
                    onClick = {
                        editingSite = MikhmonSite(
                            id = "site_${System.currentTimeMillis()}",
                            name = "",
                            ip = uiState.deviceIpInfo?.gatewayIp.orEmpty(),
                            port = 8728,
                            user = "admin",
                            pass = ""
                        )
                        isCreatingSite = true
                    },
                    modifier = Modifier.testTag("btn_add_site_quick")
                ) {
                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ajouter", fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Sites list
        items(uiState.sites, key = { it.id }) { site ->
            val isSelected = site.id == selectedSite?.id
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                MikhmonCard(
                    site = site,
                    isSelected = isSelected,
                    isOnline = if (isSelected) (telemetry?.reachable == true) else null,
                    onSelect = { onSelectSite(site) },
                    onOpenLocalMikhmon = { onOpenLocalMikhmon(site) },
                    onOpenAfroBox = { onOpenAfroBox(site) },
                    onOpenWebFig = { onOpenWebFig(site.ip) },
                    onEdit = {
                        editingSite = site
                        isCreatingSite = false
                    },
                    onRename = { newName -> onRenameSite(site.id, newName) },
                    onDelete = { onDeleteSite(site.id) }
                )
            }
        }

        // 6. Backup & Maintenance Tools
        item {
            Column(
                modifier = Modifier.padding(horizontal = 16.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Sauvegarde & Système",
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.padding(top = 6.dp)
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickToolButton(
                        title = "Importer ZIP",
                        icon = Icons.Default.Add,
                        color = AfroGreenPrimary,
                        modifier = Modifier.weight(1f).testTag("btn_import_zip"),
                        onClick = onAddZip
                    )
                    QuickToolButton(
                        title = "Sauvegarder",
                        icon = Icons.Default.Upload,
                        color = AfroGreenPrimary,
                        modifier = Modifier.weight(1f).testTag("btn_save_vault"),
                        onClick = { showBackupDialog = true }
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickToolButton(
                        title = "Restaurer (.aws)",
                        icon = Icons.Default.Download,
                        color = AfroGoldSecondary,
                        modifier = Modifier.weight(1f).testTag("btn_restore_vault"),
                        onClick = { showRestoreDialog = true }
                    )
                    QuickToolButton(
                        title = "Garder actif",
                        icon = Icons.Default.Bolt,
                        color = AfroGoldSecondary,
                        modifier = Modifier.weight(1f).testTag("btn_keep_alive"),
                        onClick = onKeepAlive
                    )
                }
            }
        }
    }

    // Voucher Print & Batch Generator Dialog
    if (showVoucherDialog && selectedSite != null) {
        VoucherPrintDialog(
            site = selectedSite,
            profiles = telemetry?.profiles ?: listOf("default"),
            existingTicketsCount = uiState.routerTickets.size,
            isLoading = uiState.voucherLoading,
            onDismiss = { showVoucherDialog = false },
            onGenerateAndPrint = { prefix, count, uptime, profile, price, template, push ->
                showVoucherDialog = false
                onGenerateAndPrintBatch(prefix, count, uptime, profile, price, template, push)
            },
            onPrintExisting = { price, template ->
                showVoucherDialog = false
                onPrintExistingTickets(price, template)
            }
        )
    }

    // Add/Edit Router Dialog
    editingSite?.let { siteToEdit ->
        EditRouterDialog(
            initialSite = siteToEdit,
            isNew = isCreatingSite,
            suggestedGateway = uiState.deviceIpInfo?.gatewayIp.orEmpty(),
            onDismiss = { editingSite = null },
            onSave = { updated ->
                onSaveSite(updated)
                editingSite = null
            }
        )
    }

    // MNDP Discovery Dialog
    if (uiState.showMndpDialog) {
        AlertDialog(
            onDismissRequest = onDismissMndpDialog,
            title = { Text("Routeurs MikroTik (MNDP)") },
            text = {
                if (uiState.discoveredRouters.isEmpty()) {
                    Text(
                        "Aucun routeur MikroTik détecté en diffusion MNDP (UDP 5678). Vérifiez que le téléphone est connecté au Wi-Fi du routeur.",
                        style = MaterialTheme.typography.bodyMedium
                    )
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        uiState.discoveredRouters.forEach { router ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = AfroGreenContainer.copy(alpha = 0.4f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        onDismissMndpDialog()
                                        editingSite = MikhmonSite(
                                            id = "mndp_${router.mac.replace(":", "")}",
                                            name = router.identity,
                                            ip = router.ip,
                                            port = 8728,
                                            user = "admin",
                                            pass = ""
                                        )
                                        isCreatingSite = true
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(router.identity, fontWeight = FontWeight.Bold, color = AfroGreenPrimary)
                                    Text(
                                        "${router.ip} · ${router.mac}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        color = AfroTextInk
                                    )
                                    if (router.boardName.isNotEmpty()) {
                                        Text("${router.boardName} (${router.version})", fontSize = 11.sp, color = AfroTextMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = onDismissMndpDialog) { Text("Fermer") }
            }
        )
    }

    // Backup Dialog
    if (showBackupDialog) {
        var backupPassword by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showBackupDialog = false },
            title = { Text("Sauvegarde Chiffrée (.aws)") },
            text = {
                Column {
                    Text(
                        "Définissez un mot de passe (8 caractères minimum) pour protéger vos identifiants routeurs en AES-256-GCM :",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = backupPassword,
                        onValueChange = { backupPassword = it },
                        label = { Text("Mot de passe") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("input_backup_password")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (backupPassword.length >= 8) {
                            showBackupDialog = false
                            onBackupVault(backupPassword)
                        }
                    },
                    enabled = backupPassword.length >= 8,
                    modifier = Modifier.testTag("btn_confirm_backup")
                ) {
                    Text("Sauvegarder")
                }
            },
            dismissButton = {
                TextButton(onClick = { showBackupDialog = false }) { Text("Annuler") }
            }
        )
    }

    // Restore Dialog
    if (showRestoreDialog) {
        var restorePassword by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showRestoreDialog = false },
            title = { Text("Restaurer une Sauvegarde") },
            text = {
                Column {
                    Text(
                        "Entrez le mot de passe de votre fichier .aws (laisser vide pour un export JSON non chiffré) :",
                        style = MaterialTheme.typography.bodyMedium
                    )
                    Spacer(modifier = Modifier.height(10.dp))
                    OutlinedTextField(
                        value = restorePassword,
                        onValueChange = { restorePassword = it },
                        label = { Text("Mot de passe") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("input_restore_password")
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showRestoreDialog = false
                        onRestoreVault(restorePassword)
                    },
                    modifier = Modifier.testTag("btn_confirm_restore")
                ) {
                    Text("Choisir le fichier")
                }
            },
            dismissButton = {
                TextButton(onClick = { showRestoreDialog = false }) { Text("Annuler") }
            }
        )
    }
}

@Composable
private fun DashboardHeroHeader(
    sites: List<MikhmonSite>,
    selectedSite: MikhmonSite?,
    telemetry: RouterTelemetry?,
    localServerStatus: LocalServerStatus,
    deviceIpInfo: DeviceIpInfo?,
    isRefreshing: Boolean,
    isDiscoveringMndp: Boolean,
    lastSyncedAt: String,
    onSelectSite: (MikhmonSite) -> Unit,
    onRefresh: () -> Unit,
    onRefreshLocalIp: () -> Unit,
    onDiscoverMndp: () -> Unit,
    onToggleServer: (Boolean) -> Unit,
    onOpenLocalWeb: () -> Unit,
    onOpenServerManager: () -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.verticalGradient(
                    listOf(AfroGreenDeep, AfroGreenPrimary, AfroGreenLight)
                ),
                shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
            )
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("hero_card")
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(Color.White.copy(alpha = 0.18f)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Router,
                        contentDescription = "AfroWebServ",
                        tint = Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AfroWebServ",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Couteau Suisse Réseaux & MikroTik · par AESOLTEC",
                        style = MaterialTheme.typography.labelMedium,
                        color = Color.White.copy(alpha = 0.85f)
                    )
                }
                IconButton(
                    onClick = onDiscoverMndp,
                    modifier = Modifier.testTag("btn_hero_mndp")
                ) {
                    if (isDiscoveringMndp) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Wifi, contentDescription = "Découvrir MNDP", tint = Color.White)
                    }
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("btn_hero_refresh")
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualiser", tint = Color.White)
                    }
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Local Server Status & 127.0.0.1:8080 Bar (matching AfroWebServ classic Hero)
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        localServerStatus.isRunning -> Color(0xFF8CFFBE)
                                        localServerStatus.isStarting -> Color(0xFFFFE082)
                                        else -> Color(0xFFFF8A65)
                                    }
                                )
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = when {
                                localServerStatus.isRunning -> {
                                    val engine = if (localServerStatus.engineMode == com.aesoltec.afrowebserv.data.server.ServerEngineMode.NATIVE_PHP) {
                                        "PHP 7.4"
                                    } else {
                                        "Mikhmon intégré"
                                    }
                                    "Serveur actif · $engine"
                                }
                                localServerStatus.isStarting -> "Démarrage du serveur PHP…"
                                else -> localServerStatus.lastError ?: "Serveur arrêté"
                            },
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "${localServerStatus.baseUrl}/",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 14.sp,
                        color = Color.White.copy(alpha = 0.94f),
                        modifier = Modifier
                            .clickable(enabled = localServerStatus.isRunning, onClick = onOpenLocalWeb)
                            .padding(top = 2.dp)
                    )
                }

                IconButton(
                    onClick = {
                        val url = "${localServerStatus.baseUrl}/"
                        clipboard.setText(AnnotatedString(url))
                        Toast.makeText(context, "URL copiée : $url", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("btn_copy_local_url")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copier URL 127.0.0.1", tint = Color.White)
                }
                IconButton(
                    onClick = onOpenServerManager,
                    modifier = Modifier.testTag("btn_open_server_manager")
                ) {
                    Icon(Icons.Default.Dns, contentDescription = "Gestionnaire Serveur (htdocs)", tint = Color.White)
                }
                IconButton(
                    onClick = onOpenLocalWeb,
                    enabled = localServerStatus.isRunning,
                    modifier = Modifier.testTag("btn_open_local_127")
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = "Ouvrir 127.0.0.1", tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Device Own IP Address Card (one-tap copy & refresh)
            Surface(
                color = Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onRefreshLocalIp()
                        if (deviceIpInfo != null) {
                            Toast.makeText(
                                context,
                                "IP actualisée : ${deviceIpInfo.ip} (${deviceIpInfo.connectionType})",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(context, "Aucune adresse IP détectée", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .testTag("device_ip_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Devices,
                        contentDescription = "Adresse IP de l'appareil",
                        tint = Color(0xFF8CFFBE),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (deviceIpInfo != null) {
                                "IP de l'appareil · ${deviceIpInfo.connectionType} (${deviceIpInfo.interfaceName})"
                            } else {
                                "IP de l'appareil · Hors ligne"
                            },
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = deviceIpInfo?.ip ?: "Non connecté",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.testTag("device_ip_value")
                            )
                            if (deviceIpInfo?.vpnIp != null && deviceIpInfo.vpnIp != deviceIpInfo.ip) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "VPN ${deviceIpInfo.vpnIp}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = Color(0xFFFFE082),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (deviceIpInfo != null) {
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(deviceIpInfo.ip))
                                Toast.makeText(
                                    context,
                                    "IP appareil copiée : ${deviceIpInfo.ip}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier.testTag("btn_copy_device_ip")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copier l'adresse IP de l'appareil",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.height(48.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = { onToggleServer(!localServerStatus.isRunning) },
                enabled = !localServerStatus.isStarting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = if (localServerStatus.isRunning) AfroGreenDark else AfroGreenPrimary
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .height(48.dp)
                    .testTag("btn_toggle_local_server")
            ) {
                Text(
                    text = when {
                        localServerStatus.isStarting -> "Démarrage en cours…"
                        localServerStatus.isRunning -> "Arrêter le serveur"
                        else -> "Démarrer le serveur"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            if (sites.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sites.forEach { site ->
                        val active = site.id == selectedSite?.id
                        FilterChip(
                            selected = active,
                            onClick = { onSelectSite(site) },
                            label = {
                                Text(
                                    text = site.name,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color.White,
                                selectedLabelColor = AfroGreenPrimary,
                                containerColor = Color.White.copy(alpha = 0.16f),
                                labelColor = Color.White
                            ),
                            border = null
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // MikroTik Router API Connection Status Pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = 0.22f))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                val isOnline = telemetry?.reachable == true
                val hasIp = !selectedSite?.ip.isNullOrBlank()
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isRefreshing -> Color(0xFFFFD54F)
                                isOnline -> Color(0xFF00E676)
                                !hasIp -> Color(0xFFFFD54F)
                                else -> Color(0xFFFF8A65)
                            }
                        )
                )
                Spacer(modifier = Modifier.width(8.dp))
                val statusLabel = when {
                    isRefreshing -> "Connexion à ${selectedSite?.ip ?: "..."}…"
                    isOnline -> "Routeur en ligne · ${selectedSite?.ip} (${telemetry?.latencyMs ?: 0} ms)"
                    !hasIp -> "Adresse IP routeur libre à définir"
                    else -> "Routeur hors ligne · ${selectedSite?.ip}"
                }
                Text(
                    text = statusLabel,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (lastSyncedAt.isNotEmpty() && !isRefreshing) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = lastSyncedAt,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}

@Composable
private fun MikroTikStatusCard(
    site: MikhmonSite?,
    telemetry: RouterTelemetry?,
    isRefreshing: Boolean,
    localSubnet: String,
    onConfigureRouter: () -> Unit,
    onOpenAfroBox: () -> Unit,
    onRefresh: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mikrotik_status_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (telemetry?.reachable == true) AfroSuccessContainer else AfroErrorContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (telemetry?.reachable == true) Icons.Default.NetworkCheck else Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = if (telemetry?.reachable == true) AfroSuccess else AfroError,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (telemetry?.reachable == true) {
                                telemetry.systemResource.identity
                            } else {
                                site?.hotspotName ?: "Statut Hotspot MikroTik"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (telemetry?.reachable == true) {
                                "${telemetry.systemResource.boardName} · ROS ${telemetry.systemResource.version}"
                            } else {
                                "Sous-réseau local : $localSubnet"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Hotspot Server status badge
                val hsServer = telemetry?.hotspotServers?.firstOrNull()
                val hasIp = !site?.ip.isNullOrBlank()
                Surface(
                    color = when {
                        telemetry?.reachable == true && hsServer != null && !hsServer.disabled -> AfroSuccessContainer
                        telemetry?.reachable == true -> AfroGoldContainer
                        !hasIp -> AfroGoldContainer
                        else -> AfroErrorContainer
                    },
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(
                        text = when {
                            telemetry?.reachable == true && hsServer != null && !hsServer.disabled -> "Hotspot Actif"
                            telemetry?.reachable == true -> "API Prête"
                            !hasIp -> "IP à définir"
                            else -> "Déconnecté"
                        },
                        color = when {
                            telemetry?.reachable == true && hsServer != null && !hsServer.disabled -> AfroGreenDark
                            telemetry?.reachable == true -> AfroGoldDark
                            !hasIp -> AfroGoldDark
                            else -> AfroError
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            if (telemetry?.reachable == true) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // CPU Bar
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("CPU", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                            Text(
                                "${telemetry.systemResource.cpuLoad}%",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = AfroTextInk
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (telemetry.systemResource.cpuLoad / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = if (telemetry.systemResource.cpuLoad > 80) AfroError else AfroGreenPrimary,
                            trackColor = AfroGreenContainer
                        )
                    }

                    // RAM Bar
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("RAM", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                            Text(
                                "${telemetry.systemResource.memoryUsedPercent}%",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = AfroTextInk
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (telemetry.systemResource.memoryUsedPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = AfroGoldSecondary,
                            trackColor = AfroGoldContainer
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Uptime : ${telemetry.systemResource.uptime} · Libre : ${telemetry.systemResource.freeMemory}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AfroTextMuted
                    )
                    TextButton(onClick = onOpenAfroBox) {
                        Text("Gérer →", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = when {
                        site == null || site.ip.isBlank() ->
                            "Aucune adresse IP routeur figée : touchez « Configurer IP / API » pour saisir librement l'IP de votre MikroTik ou utilisez la découverte MNDP."
                        telemetry?.errorMessage != null -> telemetry.errorMessage
                        else -> "Activez le service API (port ${site.port}) sur ${site.ip} ou vérifiez la connexion Wi-Fi."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = AfroTextMuted
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onConfigureRouter,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Configurer IP / API", fontSize = 13.sp)
                    }
                    Button(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Tester la connexion", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun ConnectedDeviceMetricsGrid(telemetry: RouterTelemetry?) {
    val reachable = telemetry?.reachable == true
    val activeHotspot = if (reachable) "${telemetry?.activeHotspotCount ?: 0}" else "—"
    val hostsCount = if (reachable) "${telemetry?.hotspotHostCount ?: 0}" else "—"
    val dhcpCount = if (reachable) "${telemetry?.dhcpLeaseCount ?: 0}" else "—"
    val ticketsCount = if (reachable) "${telemetry?.totalVouchersCount ?: 0}" else "—"

    BoxWithConstraints(modifier = Modifier.fillMaxWidth().testTag("connected_devices_grid")) {
        val isWide = maxWidth >= 560.dp
        if (isWide) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                DeviceMetricCard("Connectés", activeHotspot, "Hotspot actifs", Icons.Default.Wifi, AfroSuccess, Modifier.weight(1f))
                DeviceMetricCard("Appareils", hostsCount, "Hôtes détectés", Icons.Default.Devices, AfroInfo, Modifier.weight(1f))
                DeviceMetricCard("Baux DHCP", dhcpCount, "IP attribuées", Icons.Default.Memory, AfroPurple, Modifier.weight(1f))
                DeviceMetricCard("Tickets", ticketsCount, "Codes générés", Icons.Default.ConfirmationNumber, AfroGoldDark, Modifier.weight(1f))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DeviceMetricCard("Connectés", activeHotspot, "Hotspot actifs", Icons.Default.Wifi, AfroSuccess, Modifier.weight(1f))
                    DeviceMetricCard("Appareils", hostsCount, "Hôtes détectés", Icons.Default.Devices, AfroInfo, Modifier.weight(1f))
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    DeviceMetricCard("Baux DHCP", dhcpCount, "IP attribuées", Icons.Default.Memory, AfroPurple, Modifier.weight(1f))
                    DeviceMetricCard("Tickets", ticketsCount, "Codes générés", Icons.Default.ConfirmationNumber, AfroGoldDark, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DeviceMetricCard(
    title: String,
    count: String,
    caption: String,
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(accent.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column {
                Text(
                    text = count,
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun PrimaryActionTile(
    title: String,
    subtitle: String,
    icon: ImageVector,
    gradientColors: List<Color>,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        elevation = CardDefaults.cardElevation(defaultElevation = 3.dp),
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(Brush.linearGradient(gradientColors))
            .clickable(onClick = onClick)
    ) {
        Column(
            modifier = Modifier.padding(16.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(40.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(Color.White.copy(alpha = 0.22f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = Color.White, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.height(12.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = Color.White
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelMedium,
                color = Color.White.copy(alpha = 0.88f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun CompactToolChip(
    title: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .height(54.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(18.dp))
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1
            )
        }
    }
}

@Composable
fun MikhmonCard(
    site: MikhmonSite,
    isSelected: Boolean,
    isOnline: Boolean?,
    onSelect: () -> Unit,
    onOpenLocalMikhmon: () -> Unit,
    onOpenAfroBox: () -> Unit,
    onOpenWebFig: () -> Unit,
    onEdit: () -> Unit,
    onRename: (String) -> Unit,
    onDelete: () -> Unit
) {
    var menuExpanded by remember { mutableStateOf(false) }
    var showRenameDialog by remember { mutableStateOf(false) }
    var renameText by remember { mutableStateOf(site.name) }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (isSelected) AfroGreenContainer.copy(alpha = 0.35f) else MaterialTheme.colorScheme.surface
        ),
        border = BorderStroke(
            width = if (isSelected) 1.5.dp else 1.dp,
            color = if (isSelected) AfroGreenPrimary else MaterialTheme.colorScheme.outline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = {
                onSelect()
                onOpenLocalMikhmon()
            })
            .testTag("site_card_${site.id}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Brush.linearGradient(listOf(AfroGreenPrimary, AfroGoldSecondary))),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = site.name.take(1).uppercase().ifEmpty { "M" },
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 20.sp
                )
            }

            Spacer(modifier = Modifier.width(14.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = site.name,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (isOnline != null) {
                        Spacer(modifier = Modifier.width(8.dp))
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (isOnline) AfroSuccess else AfroError)
                        )
                    }
                }
                Text(
                    text = if (site.ip.isBlank()) {
                        "Toucher pour ouvrir · IP libre à configurer"
                    } else {
                        "Toucher pour ouvrir · ${site.ip}:${site.port}"
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Box {
                IconButton(
                    onClick = { menuExpanded = true },
                    modifier = Modifier.testTag("btn_menu_${site.id}")
                ) {
                    Icon(
                        imageVector = Icons.Default.MoreVert,
                        contentDescription = "Options",
                        tint = AfroGoldSecondary
                    )
                }

                DropdownMenu(
                    expanded = menuExpanded,
                    onDismissRequest = { menuExpanded = false }
                ) {
                    DropdownMenuItem(
                        text = { Text("Ouvrir Mikhmon (127.0.0.1)") },
                        onClick = {
                            menuExpanded = false
                            onOpenLocalMikhmon()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Sélectionner pour le tableau de bord") },
                        onClick = {
                            menuExpanded = false
                            onSelect()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Ouvrir AfroBox (Gestion Rapide)") },
                        onClick = {
                            menuExpanded = false
                            onOpenAfroBox()
                        }
                    )
                    DropdownMenuItem(
                        text = {
                            Text(
                                if (site.ip.isBlank()) "Ouvrir WebFig (IP libre)"
                                else "Ouvrir WebFig (${site.ip})"
                            )
                        },
                        onClick = {
                            menuExpanded = false
                            onOpenWebFig()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Modifier IP & Identifiants API") },
                        onClick = {
                            menuExpanded = false
                            onEdit()
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Renommer") },
                        onClick = {
                            menuExpanded = false
                            renameText = site.name
                            showRenameDialog = true
                        }
                    )
                    DropdownMenuItem(
                        text = { Text("Supprimer", color = AfroError) },
                        onClick = {
                            menuExpanded = false
                            onDelete()
                        }
                    )
                }
            }
        }
    }

    if (showRenameDialog) {
        AlertDialog(
            onDismissRequest = { showRenameDialog = false },
            title = { Text("Renommer") },
            text = {
                OutlinedTextField(
                    value = renameText,
                    onValueChange = { renameText = it },
                    label = { Text("Nouveau nom") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    if (renameText.isNotBlank()) {
                        onRename(renameText.trim())
                        showRenameDialog = false
                    }
                }) { Text("Valider") }
            },
            dismissButton = {
                TextButton(onClick = { showRenameDialog = false }) { Text("Annuler") }
            }
        )
    }
}

@Composable
fun QuickToolButton(
    title: String,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        modifier = modifier
            .height(64.dp)
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(color.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(20.dp))
            }
            Spacer(modifier = Modifier.width(10.dp))
            Text(
                text = title,
                style = MaterialTheme.typography.labelLarge,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun EditRouterDialog(
    initialSite: MikhmonSite,
    isNew: Boolean,
    suggestedGateway: String = "",
    onDismiss: () -> Unit,
    onSave: (MikhmonSite) -> Unit
) {
    var name by remember { mutableStateOf(initialSite.name) }
    var ip by remember { mutableStateOf(initialSite.ip) }
    var port by remember { mutableStateOf(initialSite.port.toString()) }
    var useTls by remember { mutableStateOf(initialSite.useTls || initialSite.port == 8729) }
    var user by remember { mutableStateOf(initialSite.user) }
    var pass by remember { mutableStateOf(if (initialSite.isDefaultPassword) "" else initialSite.pass) }
    var hotspotName by remember { mutableStateOf(initialSite.hotspotName) }
    var dnsName by remember { mutableStateOf(initialSite.dnsName) }
    var currency by remember { mutableStateOf(initialSite.currency) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Ajouter un routeur MikroTik" else "Configurer ${initialSite.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nom du site") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ip,
                        onValueChange = { ip = it },
                        label = { Text("IP / Hôte libre") },
                        placeholder = { Text("ex: 10.0.3.1 ou hôte") },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(value = port, onValueChange = { port = it.filter { c -> c.isDigit() } }, label = { Text("Port API") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                FilterChip(
                    selected = useTls,
                    onClick = {
                        val next = !useTls
                        useTls = next
                        if (next && (port == "8728" || port.isBlank())) port = "8729"
                        else if (!next && port == "8729") port = "8728"
                    },
                    label = { Text(if (useTls) "API-SSL TLS activé (port 8729)" else "Activer API-SSL (TLS · 8729)", fontSize = 11.sp) }
                )
                if (suggestedGateway.isNotBlank() && ip.trim() != suggestedGateway) {
                    FilterChip(
                        selected = false,
                        onClick = { ip = suggestedGateway },
                        label = { Text("Utiliser passerelle détectée : $suggestedGateway", fontSize = 11.sp) }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Utilisateur API") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("Mot de passe") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(value = hotspotName, onValueChange = { hotspotName = it }, label = { Text("Nom du Hotspot") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = dnsName, onValueChange = { dnsName = it }, label = { Text("DNS Portail") }, singleLine = true, modifier = Modifier.weight(2f))
                    OutlinedTextField(value = currency, onValueChange = { currency = it }, label = { Text("Devise") }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && ip.isNotBlank()) {
                        val parsedPort = port.toIntOrNull() ?: if (useTls) 8729 else 8728
                        onSave(
                            initialSite.copy(
                                name = name.trim(),
                                ip = ip.trim(),
                                port = parsedPort,
                                user = user.trim().ifEmpty { "admin" },
                                pass = pass,
                                hotspotName = hotspotName.trim().ifEmpty { "AES WIFI ZONE" },
                                dnsName = dnsName.trim().ifEmpty { "wifi.zone" },
                                currency = currency.trim().ifEmpty { "FCFA" },
                                isDefaultPassword = pass == "1234" || pass.isEmpty(),
                                useTls = useTls || parsedPort == 8729
                            )
                        )
                    }
                },
                enabled = name.isNotBlank() && ip.isNotBlank()
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
private fun VoucherPrintDialog(
    site: MikhmonSite,
    profiles: List<String>,
    existingTicketsCount: Int,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onGenerateAndPrint: (String, Int, String, String, String, VoucherTemplate, Boolean) -> Unit,
    onPrintExisting: (String, VoucherTemplate) -> Unit
) {
    var prefix by remember { mutableStateOf("wf") }
    var countText by remember { mutableStateOf("12") }
    var uptime by remember { mutableStateOf("24h") }
    var profile by remember { mutableStateOf(profiles.firstOrNull() ?: "default") }
    var priceLabel by remember { mutableStateOf("200 ${site.currency}") }
    var template by remember { mutableStateOf(VoucherTemplate.A4_STANDARD) }
    var pushToRouter by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Impression de Tickets Wi-Fi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Routeur : ${site.name} (${site.ip})",
                    style = MaterialTheme.typography.labelMedium,
                    color = AfroGreenPrimary
                )
                if (existingTicketsCount > 0) {
                    OutlinedButton(
                        onClick = { onPrintExisting(priceLabel, template) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Imprimer les $existingTicketsCount tickets existants")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = prefix, onValueChange = { prefix = it }, label = { Text("Préfixe") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = countText, onValueChange = { countText = it }, label = { Text("Quantité") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = uptime, onValueChange = { uptime = it }, label = { Text("Validité") }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = priceLabel, onValueChange = { priceLabel = it }, label = { Text("Tarif affiché") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = profile, onValueChange = { profile = it }, label = { Text("Profil Hotspot") }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Format d'impression :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VoucherTemplate.entries.forEach { t ->
                        FilterChip(
                            selected = template == t,
                            onClick = { template = t },
                            label = { Text(t.label, fontSize = 11.sp) }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { pushToRouter = !pushToRouter }
                ) {
                    Checkbox(checked = pushToRouter, onCheckedChange = { pushToRouter = it })
                    Text("Créer les tickets sur le MikroTik via API", fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val count = (countText.toIntOrNull() ?: 12).coerceIn(1, 100)
                    onGenerateAndPrint(prefix, count, uptime, profile, priceLabel, template, pushToRouter)
                },
                enabled = !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Générer & Imprimer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Fermer") }
        }
    )
}
