package com.aesoltec.afrowebserv.ui.home

import android.widget.Toast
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Upload
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.mikhmon.VoucherTemplate
import com.aesoltec.afrowebserv.data.network.SnmpConfig
import com.aesoltec.afrowebserv.data.server.LocalServerStatus
import com.aesoltec.afrowebserv.ui.noc.MultiWanLinkStatusWidget
import com.aesoltec.afrowebserv.ui.telemetry.RoomSyncStatusCard
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette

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
    onOpenToolPlugins: () -> Unit = {},
    onOpenSecurityAssessment: () -> Unit = {},
    onOpenDeploymentProvisioning: () -> Unit = {},
    onOpenSecureStorage: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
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
    val palette = LocalAfroPalette.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .testTag("home_screen"),
        contentPadding = PaddingValues(bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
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
                onOpenServerManager = onOpenServerManager,
                onOpenSettings = onOpenSettings
            )
        }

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

        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                RoomSyncStatusCard(onOpenJournal = onOpenFieldLog)
            }
        }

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

        item {
            Box(modifier = Modifier.padding(horizontal = 16.dp)) {
                ConnectedDeviceMetricsGrid(telemetry = telemetry)
            }
        }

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

        item {
            HomeQuickActionsSection(
                selectedSite = selectedSite,
                gatewayIp = uiState.deviceIpInfo?.gatewayIp.orEmpty(),
                onPrintVouchers = {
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
                },
                onOpenScanner = onOpenScanner,
                onOpenHealth = onOpenHealth,
                onOpenWizard = onOpenWizard,
                onOpenAfroBox = onOpenAfroBox,
                onOpenWebFig = onOpenWebFig,
                onOpenSubnetVlan = onOpenSubnetVlan,
                onOpenSpeedTest = onOpenSpeedTest,
                onOpenMultiWan = onOpenMultiWan,
                onOpenPortScanner = onOpenPortScanner,
                onOpenSwissKnife = onOpenSwissKnife,
                onOpenToolPlugins = onOpenToolPlugins,
                onOpenSecurityAssessment = onOpenSecurityAssessment
            )
        }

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
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    QuickToolButton(
                        title = "Déploiement & SSH",
                        icon = Icons.Default.CloudUpload,
                        color = Color(0xFF0E7490),
                        modifier = Modifier.weight(1f).testTag("btn_quick_deployment_provisioning"),
                        onClick = onOpenDeploymentProvisioning
                    )
                    QuickToolButton(
                        title = "Coffre-Fort Room",
                        icon = Icons.Default.EnhancedEncryption,
                        color = AfroGreenPrimary,
                        modifier = Modifier.weight(1f).testTag("btn_quick_secure_storage"),
                        onClick = onOpenSecureStorage
                    )
                }
            }
        }
    }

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

    if (uiState.showMndpDialog) {
        MndpDiscoveryDialog(
            discoveredRouters = uiState.discoveredRouters,
            onDismiss = onDismissMndpDialog,
            onSelectRouter = { router ->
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
        )
    }

    if (showBackupDialog) {
        BackupVaultDialog(
            onDismiss = { showBackupDialog = false },
            onConfirm = { password ->
                showBackupDialog = false
                onBackupVault(password)
            }
        )
    }

    if (showRestoreDialog) {
        RestoreVaultDialog(
            onDismiss = { showRestoreDialog = false },
            onConfirm = { password ->
                showRestoreDialog = false
                onRestoreVault(password)
            }
        )
    }
}

@Composable
private fun HomeQuickActionsSection(
    selectedSite: MikhmonSite?,
    gatewayIp: String,
    onPrintVouchers: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenHealth: (MikhmonSite) -> Unit,
    onOpenWizard: () -> Unit,
    onOpenAfroBox: (MikhmonSite) -> Unit,
    onOpenWebFig: (String) -> Unit,
    onOpenSubnetVlan: () -> Unit,
    onOpenSpeedTest: () -> Unit,
    onOpenMultiWan: () -> Unit,
    onOpenPortScanner: () -> Unit,
    onOpenSwissKnife: () -> Unit,
    onOpenToolPlugins: () -> Unit,
    onOpenSecurityAssessment: () -> Unit
) {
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
                modifier = Modifier.weight(1f).testTag("btn_quick_voucher_print"),
                onClick = onPrintVouchers
            )
            PrimaryActionTile(
                title = "Scanner Réseau",
                subtitle = "IP, MAC & Latence Ping",
                icon = Icons.Default.Radar,
                gradientColors = listOf(AfroGreenPrimary, AfroGreenDark),
                modifier = Modifier.weight(1f).testTag("btn_quick_network_scanner"),
                onClick = onOpenScanner
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CompactToolChip(
                title = "Santé & Diag",
                icon = Icons.Default.NetworkCheck,
                color = AfroSuccess,
                modifier = Modifier.weight(1f).testTag("btn_quick_health"),
                onClick = {
                    val targetSite = selectedSite ?: MikhmonSite(
                        id = "default",
                        name = "Passerelle / Équipement",
                        ip = gatewayIp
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CompactToolChip(
                title = "AfroBox",
                icon = Icons.Default.TableChart,
                color = AfroPurple,
                modifier = Modifier.weight(1f).testTag("btn_quick_afrobox"),
                onClick = {
                    val targetSite = selectedSite ?: MikhmonSite(
                        id = "default",
                        name = "Passerelle / Équipement",
                        ip = gatewayIp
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
                    val target = selectedSite?.ip?.takeIf { it.isNotBlank() } ?: gatewayIp
                    onOpenWebFig(target)
                }
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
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
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CompactToolChip(
                title = "Profils d'Outils",
                icon = Icons.Default.Terminal,
                color = Color(0xFF0E7490),
                modifier = Modifier.weight(1f).testTag("btn_quick_tool_plugins"),
                onClick = onOpenToolPlugins
            )
            CompactToolChip(
                title = "SecOps & Audit",
                icon = Icons.Default.Security,
                color = Color(0xFFAD1457),
                modifier = Modifier.weight(1f).testTag("btn_quick_security_assessment"),
                onClick = onOpenSecurityAssessment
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
