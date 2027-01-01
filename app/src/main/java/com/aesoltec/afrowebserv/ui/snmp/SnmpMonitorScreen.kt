package com.aesoltec.afrowebserv.ui.snmp

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aesoltec.afrowebserv.data.network.SnmpAlertSeverity
import com.aesoltec.afrowebserv.data.network.SnmpClient
import com.aesoltec.afrowebserv.data.network.SnmpDeviceRole
import com.aesoltec.afrowebserv.data.network.SnmpInterfaceMetric
import com.aesoltec.afrowebserv.data.network.SnmpMonitorStore
import com.aesoltec.afrowebserv.data.network.SnmpRadioTelemetry
import com.aesoltec.afrowebserv.data.network.SnmpSnapshot
import com.aesoltec.afrowebserv.data.network.SnmpThresholdAlert
import com.aesoltec.afrowebserv.data.network.SnmpVersion
import com.aesoltec.afrowebserv.data.network.SnmpWatchedDevice
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SnmpMonitorScreen(
    initialHost: String = "",
    onNavigateBack: () -> Unit,
    onExportCsv: (csv: String, filename: String) -> Unit = { _, _ -> },
    viewModel: SnmpMonitorViewModel = viewModel()
) {
    val state by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current

    var activeTab by remember { mutableIntStateOf(0) }
    var editingDevice by remember { mutableStateOf<SnmpWatchedDevice?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }
    var showDiscoverDialog by remember { mutableStateOf(false) }

    LaunchedEffect(initialHost) {
        if (initialHost.isNotBlank()) {
            viewModel.initializeWithHost(initialHost)
            activeTab = 1
        }
    }

    LaunchedEffect(state.statusNotice) {
        state.statusNotice?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.clearNotice()
        }
    }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) viewModel.setScreenVisible(true)
            if (event == Lifecycle.Event.ON_STOP) viewModel.setScreenVisible(false)
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.setScreenVisible(false)
        }
    }

    val selectedDevice = remember(state.selectedHost, state.devices) {
        state.devices.firstOrNull { it.host == state.selectedHost } ?: state.devices.firstOrNull()
    }

    var showTopBarMenu by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Supervision SNMP",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${state.onlineCount}/${state.devices.size} en ligne · Cycle ${state.pollIntervalSec}s",
                            color = Color.White.copy(alpha = 0.85f),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.toggleLivePolling() },
                        modifier = Modifier.testTag("btn_snmp_fleet_live")
                    ) {
                        Icon(
                            imageVector = if (state.isLive) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (state.isLive) "Mettre en pause" else "Activer temps réel",
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = { viewModel.pollAll() },
                        enabled = !state.isPolling,
                        modifier = Modifier.testTag("btn_snmp_fleet_refresh")
                    ) {
                        if (state.isPolling) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Rafraîchir tout", tint = Color.White)
                        }
                    }
                    Box {
                        IconButton(
                            onClick = { showTopBarMenu = true },
                            modifier = Modifier.testTag("btn_snmp_more_menu")
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Plus d'actions", tint = Color.White)
                        }
                        DropdownMenu(
                            expanded = showTopBarMenu,
                            onDismissRequest = { showTopBarMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Découvrir équipements SNMP") },
                                leadingIcon = { Icon(Icons.Default.Radar, contentDescription = null) },
                                onClick = {
                                    showTopBarMenu = false
                                    showDiscoverDialog = true
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Exporter en CSV") },
                                leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                                onClick = {
                                    showTopBarMenu = false
                                    if (state.devices.isEmpty()) {
                                        Toast.makeText(context, "Aucun équipement à exporter", Toast.LENGTH_SHORT).show()
                                    } else {
                                        onExportCsv(
                                            SnmpMonitorStore.exportCsv(state.devices, state.snapshots),
                                            "supervision-snmp.csv"
                                        )
                                    }
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AfroGreenPrimary)
            )
        },
        floatingActionButton = {
            FloatingActionButton(
                onClick = { showAddDialog = true },
                containerColor = AfroGreenPrimary,
                contentColor = Color.White,
                modifier = Modifier.testTag("fab_snmp_add_device")
            ) {
                Icon(Icons.Default.Add, contentDescription = "Ajouter un équipement SNMP")
            }
        },
        modifier = Modifier.testTag("snmp_monitor_screen")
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
                    text = { Text("Parc SNMP (${state.devices.size})", fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier.testTag("tab_snmp_fleet")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("Détail & Flux", fontWeight = FontWeight.SemiBold) },
                    modifier = Modifier.testTag("tab_snmp_detail")
                )
            }

            if (activeTab == 0) {
                SnmpFleetTab(
                    state = state,
                    onSelectDevice = { host ->
                        viewModel.selectDevice(host)
                        activeTab = 1
                    },
                    onEditDevice = { editingDevice = it },
                    onDeleteDevice = { viewModel.removeDevice(it.host) },
                    onImportSites = { viewModel.importSavedSites() },
                    onOpenDiscover = { showDiscoverDialog = true },
                    onPollIntervalChange = { viewModel.setPollInterval(it) },
                    onToggleAutoLogAlerts = { viewModel.toggleAutoLogAlerts() }
                )
            } else {
                SnmpDetailTab(
                    device = selectedDevice,
                    snapshot = selectedDevice?.let { state.snapshots[it.host] },
                    history = selectedDevice?.let { state.histories[it.host] } ?: SnmpDeviceSeries(),
                    deviceAlerts = selectedDevice?.let { d -> state.activeAlerts.filter { it.host == d.host } }.orEmpty(),
                    onPollSingle = { selectedDevice?.let { viewModel.pollSingle(it) } },
                    onPickDevice = { activeTab = 0 }
                )
            }
        }
    }

    if (showAddDialog || editingDevice != null) {
        SnmpDeviceEditorDialog(
            initial = editingDevice,
            onDismiss = {
                showAddDialog = false
                editingDevice = null
            },
            onSave = { dev ->
                viewModel.addOrUpdateDevice(dev)
                showAddDialog = false
                editingDevice = null
            }
        )
    }

    if (showDiscoverDialog) {
        SnmpDiscoverDialog(
            state = state,
            onDismiss = { showDiscoverDialog = false },
            onStartDiscovery = { comm, ver, port, fullSweep ->
                viewModel.discoverSnmpDevices(comm, ver, port, fullSweep)
            },
            onAddHit = { viewModel.addDiscoveredHit(it) },
            onAddAll = {
                viewModel.addAllDiscoveredHits()
                showDiscoverDialog = false
            }
        )
    }
}

@Composable
private fun SnmpFleetTab(
    state: SnmpMonitorUiState,
    onSelectDevice: (String) -> Unit,
    onEditDevice: (SnmpWatchedDevice) -> Unit,
    onDeleteDevice: (SnmpWatchedDevice) -> Unit,
    onImportSites: () -> Unit,
    onOpenDiscover: () -> Unit,
    onPollIntervalChange: (Int) -> Unit,
    onToggleAutoLogAlerts: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FleetKpiTile("En ligne", "${state.onlineCount}/${state.devices.size}", AfroSuccess, Modifier.weight(1f))
                FleetKpiTile("CPU Moy.", "${state.avgCpuPct}%", cpuColor(state.avgCpuPct), Modifier.weight(1f))
                FleetKpiTile("RAM Moy.", "${state.avgMemPct}%", cpuColor(state.avgMemPct), Modifier.weight(1f))
                FleetKpiTile(
                    "Rx/Tx",
                    String.format(Locale.ROOT, "%.1f/%.1f", state.aggregateRxMbps, state.aggregateTxMbps),
                    AfroInfo,
                    Modifier.weight(1.2f)
                )
            }
        }

        if (state.activeAlerts.isNotEmpty()) {
            item {
                SnmpAlertsSummaryBanner(
                    alerts = state.activeAlerts,
                    loggedCount = state.loggedAlertsCount,
                    onOpenAlertDevice = onSelectDevice
                )
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedButton(onClick = onOpenDiscover, modifier = Modifier.testTag("btn_snmp_open_discover_inline")) {
                    Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Découvrir", fontSize = 12.sp)
                }
                OutlinedButton(onClick = onImportSites, modifier = Modifier.testTag("btn_snmp_import_sites")) {
                    Icon(Icons.Default.Router, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Importer sites", fontSize = 12.sp)
                }
                FilterChip(
                    selected = state.autoLogAlertsToRoom,
                    onClick = onToggleAutoLogAlerts,
                    label = { Text(if (state.autoLogAlertsToRoom) "Alertes Room ON" else "Alertes Room OFF", fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AfroGreenContainer,
                        selectedLabelColor = AfroGreenDark
                    ),
                    modifier = Modifier.testTag("chip_snmp_autolog_room")
                )
                listOf(3, 5, 10, 30).forEach { sec ->
                    FilterChip(
                        selected = state.pollIntervalSec == sec,
                        onClick = { onPollIntervalChange(sec) },
                        label = { Text("${sec}s", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroGreenContainer,
                            selectedLabelColor = AfroGreenDark
                        )
                    )
                }
            }
        }

        if (state.devices.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp).fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.Hub, contentDescription = null, tint = AfroInfo, modifier = Modifier.size(40.dp))
                        Text("Aucun équipement SNMP surveillé", fontWeight = FontWeight.Bold, color = AfroTextInk)
                        Text(
                            "Lancez une découverte sur votre réseau local, importez vos routeurs MikroTik ou ajoutez manuellement un switch/routeur via le bouton +.",
                            fontSize = 12.sp,
                            color = AfroTextMuted
                        )
                    }
                }
            }
        } else {
            items(state.devices, key = { it.host }) { device ->
                val snap = state.snapshots[device.host]
                SnmpDeviceCard(
                    device = device,
                    snapshot = snap,
                    onClick = { onSelectDevice(device.host) },
                    onEdit = { onEditDevice(device) },
                    onDelete = { onDeleteDevice(device) }
                )
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun SnmpDeviceCard(
    device: SnmpWatchedDevice,
    snapshot: SnmpSnapshot?,
    onClick: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    val reachable = snapshot?.reachable == true
    val role = snapshot?.deviceRole ?: device.roleHint
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, if (reachable) AfroOutline else AfroError.copy(alpha = 0.25f)),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("snmp_device_card_${device.host}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(if (reachable) AfroGreenContainer else AfroInfoContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = roleIcon(role),
                        contentDescription = role.label,
                        tint = if (reachable) AfroGreenDark else AfroInfo,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        reachable -> AfroSuccess
                                        snapshot != null -> AfroError
                                        else -> AfroTextMuted
                                    }
                                )
                        )
                        Text(
                            text = snapshot?.sysName?.ifBlank { device.label } ?: device.label,
                            fontWeight = FontWeight.Bold,
                            color = AfroTextInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Text(
                        text = "${device.host}:${device.port} · ${device.version.label} · ${role.label}" +
                            if (reachable) " · ${snapshot?.responseMs ?: 0} ms" else "",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = AfroTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(onClick = onEdit) {
                    Icon(Icons.Default.Edit, contentDescription = "Modifier ${device.label}", tint = AfroTextMuted, modifier = Modifier.size(18.dp))
                }
                IconButton(onClick = onDelete) {
                    Icon(Icons.Default.DeleteOutline, contentDescription = "Supprimer ${device.label}", tint = AfroError, modifier = Modifier.size(18.dp))
                }
            }

            if (reachable && snapshot != null) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    MiniMetricBar("CPU", "${snapshot.cpuLoadAvg}%", snapshot.cpuLoadAvg / 100f, cpuColor(snapshot.cpuLoadAvg), Modifier.weight(1f))
                    MiniMetricBar("RAM", "${snapshot.memUsedPct}%", snapshot.memUsedPct / 100f, cpuColor(snapshot.memUsedPct), Modifier.weight(1f))
                    MiniMetricBar(
                        "Util. pic",
                        String.format(Locale.ROOT, "%.0f%%", snapshot.peakUtilizationPct),
                        (snapshot.peakUtilizationPct / 100.0).toFloat(),
                        AfroInfo,
                        Modifier.weight(1f)
                    )
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "↓ ${SnmpClient.formatBps(snapshot.totalRxBps)}   ↑ ${SnmpClient.formatBps(snapshot.totalTxBps)}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AfroGreenPrimary
                    )
                    Text(
                        text = "Uptime ${snapshot.formattedUptime()}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = AfroTextMuted
                    )
                }
            } else if (snapshot != null && !snapshot.errorMessage.isNullOrBlank()) {
                Text(
                    text = snapshot.errorMessage,
                    fontSize = 11.sp,
                    color = AfroError,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun SnmpDetailTab(
    device: SnmpWatchedDevice?,
    snapshot: SnmpSnapshot?,
    history: SnmpDeviceSeries,
    deviceAlerts: List<SnmpThresholdAlert>,
    onPollSingle: () -> Unit,
    onPickDevice: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val context = LocalContext.current

    if (device == null) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Sélectionnez un équipement dans le parc SNMP.", color = AfroTextMuted)
                Button(onClick = onPickDevice) { Text("Voir le parc") }
            }
        }
        return
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = snapshot?.sysName?.ifBlank { device.label } ?: device.label,
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = AfroTextInk
                            )
                            Text(
                                text = "${device.host}:${device.port} · ${device.version.label} · communauté '${device.community}'",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = AfroTextMuted
                            )
                        }
                        IconButton(onClick = onPollSingle) {
                            Icon(Icons.Default.Refresh, contentDescription = "Interroger cet équipement", tint = AfroGreenPrimary)
                        }
                    }
                    if (!snapshot?.sysDescr.isNullOrBlank()) {
                        Text(
                            text = snapshot?.sysDescr.orEmpty(),
                            fontSize = 11.sp,
                            color = AfroTextMuted,
                            maxLines = 3,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    if (snapshot != null && !snapshot.reachable) {
                        Surface(color = AfroErrorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Text(snapshot.errorMessage ?: "Injoignable", fontSize = 11.sp, color = AfroError)
                                Text(
                                    text = "Vérifiez UDP/161, le pare-feu et la communauté sur l'équipement (Linux snmpd, Cisco, pfSense, Ubiquiti, switch ou routeur).",
                                    fontSize = 10.5.sp,
                                    color = AfroError.copy(alpha = 0.85f)
                                )
                                val rosCmd = "/snmp set enabled=yes\n/snmp community set [find default=yes] name=${device.community}"
                                OutlinedButton(
                                    onClick = {
                                        clipboard.setText(AnnotatedString(rosCmd))
                                        Toast.makeText(context, "Exemple RouterOS SNMP copié", Toast.LENGTH_SHORT).show()
                                    }
                                ) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(15.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Copier ex. MikroTik (optionnel)", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        if (deviceAlerts.isNotEmpty()) {
            item {
                SnmpAlertsSummaryBanner(
                    alerts = deviceAlerts,
                    loggedCount = 0,
                    onOpenAlertDevice = null
                )
            }
        }

        snapshot?.radioTelemetry?.let { radio ->
            if (radio.hasUsefulMetric) {
                item {
                    SnmpRadioTelemetryCard(radio = radio)
                }
            }
        }

        if (snapshot?.reachable == true) {
            // CPU & RAM Sparklines
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    SnmpSparklineCard(
                        title = "CPU",
                        valueText = "${snapshot.cpuLoadAvg}%",
                        values = history.cpuPct.map { it.toDouble() },
                        maxValue = 100.0,
                        lineColor = cpuColor(snapshot.cpuLoadAvg),
                        modifier = Modifier.weight(1f)
                    )
                    SnmpSparklineCard(
                        title = "Mémoire RAM",
                        valueText = "${snapshot.memUsedPct}%",
                        values = history.memPct.map { it.toDouble() },
                        maxValue = 100.0,
                        lineColor = AfroInfo,
                        modifier = Modifier.weight(1f)
                    )
                }
            }

            // Dual Rx/Tx Bandwidth History Chart
            item {
                SnmpBandwidthChartCard(
                    rxHistory = history.rxMbps,
                    txHistory = history.txMbps,
                    currentRxBps = snapshot.totalRxBps,
                    currentTxBps = snapshot.totalTxBps
                )
            }

            if (snapshot.cpuCores.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Charge par cœur CPU (${snapshot.cpuCores.size})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AfroTextInk)
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                snapshot.cpuCores.forEachIndexed { idx, load ->
                                    Surface(
                                        color = cpuColor(load).copy(alpha = 0.14f),
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Text(
                                            text = "C${idx + 1}: $load%",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = cpuColor(load),
                                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item {
                Text(
                    text = "Interfaces & Bande passante (${snapshot.interfaces.size})",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = AfroTextInk
                )
            }

            items(snapshot.interfaces, key = { it.index }) { iface ->
                SnmpInterfaceRow(iface)
            }
        }
        item { Spacer(Modifier.height(72.dp)) }
    }
}

@Composable
private fun SnmpAlertsSummaryBanner(
    alerts: List<SnmpThresholdAlert>,
    loggedCount: Int,
    onOpenAlertDevice: ((String) -> Unit)? = null
) {
    val hasCritical = alerts.any { it.severity == SnmpAlertSeverity.CRITICAL }
    val bg = if (hasCritical) AfroErrorContainer else AfroOrange.copy(alpha = 0.14f)
    val fg = if (hasCritical) AfroError else AfroOrange
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = bg),
        border = BorderStroke(1.dp, fg.copy(alpha = 0.5f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("snmp_alerts_banner")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                    Text(
                        text = "${alerts.size} alerte(s) de seuil SNMP (≥ 2 cycles)",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                        color = fg
                    )
                }
                if (loggedCount > 0) {
                    Text(
                        text = "Room: $loggedCount",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = fg
                    )
                }
            }
            alerts.take(4).forEach { alert ->
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = Color.White.copy(alpha = 0.72f),
                    modifier = Modifier
                        .fillMaxWidth()
                        .then(
                            if (onOpenAlertDevice != null) {
                                Modifier.clickable { onOpenAlertDevice(alert.host) }
                            } else {
                                Modifier
                            }
                        )
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = alert.message,
                            fontSize = 11.sp,
                            color = AfroTextInk,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = alert.valueText,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (alert.severity == SnmpAlertSeverity.CRITICAL) AfroError else AfroOrange
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun SnmpRadioTelemetryCard(radio: SnmpRadioTelemetry) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroGreenPrimary.copy(alpha = 0.4f)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("snmp_radio_telemetry_card")
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Icon(Icons.Default.Wifi, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(18.dp))
                    Text("Télémétrie Radio SNMP", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = AfroTextInk)
                }
                Surface(color = AfroGreenContainer, shape = RoundedCornerShape(6.dp)) {
                    Text(
                        text = radio.vendor.label,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AfroGreenDark,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                    )
                }
            }
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                radio.rssiDbm?.let {
                    FleetKpiTile("RSSI", "$it dBm", if (it >= -70) AfroSuccess else if (it >= -78) AfroOrange else AfroError, Modifier.weight(1f))
                }
                radio.noiseFloorDbm?.let {
                    FleetKpiTile("Bruit", "$it dBm", AfroInfo, Modifier.weight(1f))
                }
                radio.computedSnrDb?.let {
                    FleetKpiTile("SNR", "$it dB", if (it >= 20) AfroSuccess else AfroOrange, Modifier.weight(1f))
                }
                radio.ccqPct?.let {
                    FleetKpiTile("CCQ", "$it%", if (it >= 80) AfroSuccess else AfroOrange, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun SnmpInterfaceRow(iface: SnmpInterfaceMetric) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.weight(1f)) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(if (iface.operUp) AfroSuccess else AfroError)
                    )
                    Text(iface.name, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = AfroTextInk, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (iface.used64BitCounters) {
                        Surface(color = AfroInfoContainer, shape = RoundedCornerShape(4.dp)) {
                            Text("64b", fontSize = 9.sp, fontFamily = JetBrainsMonoFontFamily, color = AfroInfo, modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp))
                        }
                    }
                }
                Text(
                    text = if (iface.speedMbps >= 1000L) "${iface.speedMbps / 1000L} Gbps" else if (iface.speedMbps > 0L) "${iface.speedMbps} Mbps" else "—",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AfroTextMuted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "↓ ${SnmpClient.formatBps(iface.rxBps)}  ↑ ${SnmpClient.formatBps(iface.txBps)}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AfroGreenPrimary,
                    fontWeight = FontWeight.Medium
                )
                Text(
                    text = String.format(Locale.ROOT, "%.1f%% util.", iface.utilizationPct),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = if (iface.utilizationPct > 80.0) AfroError else AfroTextMuted
                )
            }

            LinearProgressIndicator(
                progress = { (iface.utilizationPct / 100.0).toFloat().coerceIn(0f, 1f) },
                modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                color = if (iface.utilizationPct > 80.0) AfroError else if (iface.utilizationPct > 55.0) AfroGoldDark else AfroInfo,
                trackColor = AfroBackground
            )

            if (iface.totalErrors > 0L || iface.totalDiscards > 0L) {
                Text(
                    text = "Erreurs: ${iface.totalErrors} (${String.format(Locale.ROOT, "%.1f", iface.errorRatePerSec)}/s) · Pertes: ${iface.totalDiscards}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = AfroWarningText
                )
            }
        }
    }
}

@Composable
private fun SnmpSparklineCard(
    title: String,
    valueText: String,
    values: List<Double>,
    maxValue: Double,
    lineColor: Color,
    modifier: Modifier = Modifier
) {
    val linePath = remember { Path() }
    val fillPath = remember { Path() }
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(title, fontSize = 11.sp, color = AfroTextMuted)
                Text(valueText, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = lineColor)
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(54.dp)
                    .semantics { contentDescription = "$title actuel $valueText, ${values.size} échantillons" }
            ) {
                if (values.size >= 2) {
                    linePath.reset()
                    fillPath.reset()
                    val step = size.width / (values.size - 1)
                    values.forEachIndexed { idx, v ->
                        val x = idx * step
                        val y = size.height * (1f - (v / maxValue).toFloat().coerceIn(0f, 1f))
                        if (idx == 0) {
                            linePath.moveTo(x, y)
                            fillPath.moveTo(x, size.height)
                            fillPath.lineTo(x, y)
                        } else {
                            linePath.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(size.width, size.height)
                    fillPath.close()
                    drawPath(fillPath, brush = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)))
                    drawPath(linePath, color = lineColor, style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round))
                }
            }
        }
    }
}

@Composable
private fun SnmpBandwidthChartCard(
    rxHistory: List<Double>,
    txHistory: List<Double>,
    currentRxBps: Double,
    currentTxBps: Double
) {
    val rxPath = remember { Path() }
    val txPath = remember { Path() }
    val maxVal = remember(rxHistory, txHistory) {
        maxOf(rxHistory.maxOrNull() ?: 0.0, txHistory.maxOrNull() ?: 0.0, 1.0)
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Bande passante cumulée (Mbps)", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AfroTextInk)
                Text(
                    text = "↓ ${SnmpClient.formatBps(currentRxBps)} · ↑ ${SnmpClient.formatBps(currentTxBps)}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = AfroGreenPrimary
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(84.dp)
                    .semantics {
                        contentDescription = "Bande passante Rx ${SnmpClient.formatBps(currentRxBps)}, Tx ${SnmpClient.formatBps(currentTxBps)}"
                    }
            ) {
                fun plot(series: List<Double>, path: Path, color: Color) {
                    if (series.size < 2) return
                    path.reset()
                    val step = size.width / (series.size - 1)
                    series.forEachIndexed { i, v ->
                        val x = i * step
                        val y = size.height * (1f - (v / maxVal).toFloat().coerceIn(0f, 1f))
                        if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
                    }
                    drawPath(path, color = color, style = Stroke(width = 2.2.dp.toPx(), cap = StrokeCap.Round))
                }
                plot(rxHistory, rxPath, AfroGreenPrimary)
                plot(txHistory, txPath, AfroGoldDark)
            }
            if (rxHistory.size < 2) {
                Text(
                    "Attendez un second relevé SNMP (ou activez le mode Live) pour tracer le débit delta.",
                    fontSize = 10.sp,
                    color = AfroTextMuted
                )
            }
        }
    }
}

@Composable
private fun FleetKpiTile(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = Color.White,
        border = BorderStroke(1.dp, AfroOutline),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(title, fontSize = 10.sp, color = AfroTextMuted, maxLines = 1)
            Text(value, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = color, maxLines = 1)
        }
    }
}

@Composable
private fun MiniMetricBar(label: String, value: String, fraction: Float, color: Color, modifier: Modifier = Modifier) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, fontSize = 10.sp, color = AfroTextMuted)
            Text(value, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = color)
        }
        LinearProgressIndicator(
            progress = { fraction.coerceIn(0f, 1f) },
            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
            color = color,
            trackColor = AfroBackground
        )
    }
}

@Composable
private fun SnmpDeviceEditorDialog(
    initial: SnmpWatchedDevice?,
    onDismiss: () -> Unit,
    onSave: (SnmpWatchedDevice) -> Unit
) {
    var label by remember { mutableStateOf(initial?.label.orEmpty()) }
    var host by remember { mutableStateOf(initial?.host.orEmpty()) }
    var port by remember { mutableStateOf((initial?.port ?: 161).toString()) }
    var community by remember { mutableStateOf(initial?.community ?: "public") }
    var version by remember { mutableStateOf(initial?.version ?: SnmpVersion.V2C) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null) "Ajouter équipement SNMP" else "Modifier équipement") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Nom / libellé", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                OutlinedTextField(value = host, onValueChange = { host = it }, label = { Text("Adresse IP / hôte", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = community, onValueChange = { community = it }, label = { Text("Communauté", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1.4f))
                    OutlinedTextField(value = port, onValueChange = { port = it.filter(Char::isDigit) }, label = { Text("Port", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(0.8f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SnmpVersion.entries.forEach { v ->
                        FilterChip(
                            selected = version == v,
                            onClick = { version = v },
                            label = { Text(v.label) }
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (host.isNotBlank()) {
                        onSave(
                            SnmpWatchedDevice(
                                id = initial?.id ?: "snmp_${UUID.randomUUID().toString().take(8)}",
                                label = label,
                                host = host,
                                port = port.toIntOrNull() ?: 161,
                                community = community,
                                version = version,
                                roleHint = initial?.roleHint ?: SnmpDeviceRole.OTHER
                            )
                        )
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary)
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } }
    )
}

@Composable
private fun SnmpDiscoverDialog(
    state: SnmpMonitorUiState,
    onDismiss: () -> Unit,
    onStartDiscovery: (String, SnmpVersion, Int, Boolean) -> Unit,
    onAddHit: (com.aesoltec.afrowebserv.data.network.SnmpDiscoveryHit) -> Unit,
    onAddAll: () -> Unit
) {
    var community by remember { mutableStateOf("public") }
    var version by remember { mutableStateOf(SnmpVersion.V2C) }
    var fullSweep by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Découverte SNMP réseau") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = community, onValueChange = { community = it }, label = { Text("Communauté (RO)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SnmpVersion.entries.forEach { v ->
                        FilterChip(selected = version == v, onClick = { version = v }, label = { Text(v.label) })
                    }
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                    Text("Balayer tout le sous-réseau (/24)", fontSize = 12.sp, modifier = Modifier.weight(1f))
                    Switch(checked = fullSweep, onCheckedChange = { fullSweep = it })
                }
                if (state.isDiscovering || state.discoveryProgressText.isNotBlank()) {
                    Text(state.discoveryProgressText, fontSize = 11.sp, color = AfroInfo, fontFamily = JetBrainsMonoFontFamily)
                }
                if (state.discoveryHits.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        state.discoveryHits.take(6).forEach { hit ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = AfroSuccessContainer,
                                modifier = Modifier.fillMaxWidth().clickable { onAddHit(hit) }
                            ) {
                                Row(modifier = Modifier.padding(8.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${hit.sysName} (${hit.role.label})", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AfroTextInk, maxLines = 1)
                                        Text("${hit.host} · ${hit.responseMs} ms", fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily, color = AfroTextMuted)
                                    }
                                    Text("+ Ajouter", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AfroGreenDark)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.discoveryHits.isNotEmpty() && !state.isDiscovering) {
                    OutlinedButton(onClick = onAddAll) { Text("Tout ajouter") }
                }
                Button(
                    enabled = !state.isDiscovering,
                    onClick = { onStartDiscovery(community, version, 161, fullSweep) },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary)
                ) {
                    Text(if (state.isDiscovering) "Scan…" else "Scanner")
                }
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Fermer") } }
    )
}

private fun roleIcon(role: SnmpDeviceRole): ImageVector = when (role) {
    SnmpDeviceRole.ROUTER -> Icons.Default.Router
    SnmpDeviceRole.SWITCH -> Icons.Default.Hub
    SnmpDeviceRole.ACCESS_POINT -> Icons.Default.Wifi
    SnmpDeviceRole.SERVER -> Icons.Default.Storage
    SnmpDeviceRole.PRINTER -> Icons.Default.Print
    SnmpDeviceRole.OTHER -> Icons.Default.Memory
}

private fun cpuColor(pct: Int): Color = when {
    pct >= 85 -> AfroError
    pct >= 65 -> AfroOrange
    pct >= 40 -> AfroGoldDark
    else -> AfroSuccess
}
