package com.aesoltec.afrowebserv.ui.noc

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapCalls
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.MultiWanAuditSeverity
import com.aesoltec.afrowebserv.data.routeros.MultiWanEngine
import com.aesoltec.afrowebserv.data.routeros.MultiWanLiveStatus
import com.aesoltec.afrowebserv.data.routeros.MultiWanMonitorEngine
import com.aesoltec.afrowebserv.data.routeros.MultiWanPlan
import com.aesoltec.afrowebserv.data.routeros.MultiWanQosPlan
import com.aesoltec.afrowebserv.data.routeros.MultiWanStepLog
import com.aesoltec.afrowebserv.data.routeros.MultiWanStrategy
import com.aesoltec.afrowebserv.data.routeros.PbrExceptionRule
import com.aesoltec.afrowebserv.data.routeros.PccClassifier
import com.aesoltec.afrowebserv.data.routeros.WanAcquisitionType
import com.aesoltec.afrowebserv.data.routeros.WanAlertEvent
import com.aesoltec.afrowebserv.data.routeros.WanAlertStore
import com.aesoltec.afrowebserv.data.routeros.WanLinkHealthState
import com.aesoltec.afrowebserv.data.routeros.WanMemberConfig
import com.aesoltec.afrowebserv.data.routeros.WanProbeHealthResult
import com.aesoltec.afrowebserv.data.routeros.WanProbeStore
import com.aesoltec.afrowebserv.data.routeros.WanRuntimeMetric
import com.aesoltec.afrowebserv.data.routeros.WanThroughputPoint
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun MultiWanScreen(
    site: MikhmonSite,
    allSites: List<MikhmonSite>,
    onNavigateBack: () -> Unit,
    onExportScript: (String, String) -> Unit,
    onOpenProbeConfig: () -> Unit = {},
    onOpenAlertRules: () -> Unit = {},
    onOpenFailoverLog: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var activeSite by remember(site.id) { mutableStateOf(site) }
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Config & Ports", "QoS & Débit", "Simulation & .rsc", "Analyse & Live")

    var plan by remember { mutableStateOf(MultiWanPlan()) }
    var qosPlan by remember { mutableStateOf(MultiWanQosPlan()) }
    var liveStatus by remember { mutableStateOf<MultiWanLiveStatus?>(null) }
    var isLoadingStatus by remember { mutableStateOf(false) }
    var autoMonitorLive by remember { mutableStateOf(false) }

    val throughputHistory = remember { mutableStateListOf<WanThroughputPoint>() }
    var previousMetrics by remember { mutableStateOf<List<WanRuntimeMetric>>(emptyList()) }
    var latestProbeResults by remember { mutableStateOf<List<WanProbeHealthResult>>(emptyList()) }
    var latestAlertEvents by remember { mutableStateOf(WanAlertStore.getEvents(context).take(3)) }
    var unreadAlertsCount by remember { mutableIntStateOf(WanAlertStore.getEvents(context).count { !it.acknowledged }) }

    val simOnlineState = remember { mutableStateMapOf("wan1" to true, "wan2" to true, "wan3" to true) }
    var isDeploying by remember { mutableStateOf(false) }
    var deployResultOk by remember { mutableStateOf<Boolean?>(null) }
    val deployLogs = remember { mutableStateListOf<MultiWanStepLog>() }

    var showSitePickerDialog by remember { mutableStateOf(false) }
    var showAddPbrDialog by remember { mutableStateOf(false) }

    val wanPalette = listOf(AfroGreenPrimary, AfroInfo, AfroPurple, AfroGoldDark)

    suspend fun pollAndRecord(withProbes: Boolean) {
        val res = MultiWanEngine.fetchLiveStatus(activeSite, plan, pingProbes = withProbes)
        liveStatus = res
        if (res.reachable) {
            plan = plan.copy(isRosV7 = res.isRosV7)
            val probeResultsNow = if (withProbes) {
                WanProbeStore.getProfiles(context)
                    .filter { it.enabled }
                    .map { prof -> MultiWanMonitorEngine.runProbeCheck(activeSite, prof) }
            } else {
                latestProbeResults
            }
            if (withProbes) {
                latestProbeResults = probeResultsNow
            }

            if (res.wanMetrics.isNotEmpty()) {
                val rxMap = mutableMapOf<String, Float>()
                val txMap = mutableMapOf<String, Float>()
                val latMap = mutableMapOf<String, Float>()
                var totalRate = 0f
                res.wanMetrics.forEach { m ->
                    val rx = m.rxBitsPerSecond / 1_000_000f
                    val tx = m.txBitsPerSecond / 1_000_000f
                    rxMap[m.wanName] = rx
                    txMap[m.wanName] = tx
                    totalRate += (rx + tx)
                    val probeRtt = probeResultsNow.firstOrNull {
                        it.wanName.equals(m.wanName, ignoreCase = true)
                    }?.icmpAvgMs?.toFloat()
                    val rtt = probeRtt ?: m.checkHostRttMs?.toFloat()
                    if (rtt != null) {
                        latMap[m.wanName] = rtt
                    }
                }

                val shareMap = mutableMapOf<String, Float>()
                val totalMangle = res.wanMetrics.sumOf { it.mangleBytes }
                val activeCount = res.wanMetrics.count { it.linkUp }.coerceAtLeast(1)
                res.wanMetrics.forEach { m ->
                    val rate = (rxMap[m.wanName] ?: 0f) + (txMap[m.wanName] ?: 0f)
                    shareMap[m.wanName] = when {
                        totalRate > 0.01f -> (rate / totalRate) * 100f
                        totalMangle > 0L -> (m.mangleBytes.toFloat() / totalMangle.toFloat()) * 100f
                        m.linkUp -> 100f / activeCount.toFloat()
                        else -> 0f
                    }
                }

                val tsLabel = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date())
                throughputHistory.add(
                    WanThroughputPoint(
                        timestampMs = System.currentTimeMillis(),
                        timeLabel = tsLabel,
                        rxMbpsByWan = rxMap,
                        txMbpsByWan = txMap,
                        sharePercentByWan = shareMap,
                        latencyMsByWan = latMap
                    )
                )
                while (throughputHistory.size > 30) {
                    throughputHistory.removeAt(0)
                }

                MultiWanMonitorEngine.evaluateAndDispatchAlerts(
                    context = context,
                    site = activeSite,
                    previousMetrics = previousMetrics,
                    currentMetrics = res.wanMetrics,
                    probeResults = probeResultsNow
                )
                previousMetrics = res.wanMetrics
                val allEvents = WanAlertStore.getEvents(context)
                latestAlertEvents = allEvents.take(3)
                unreadAlertsCount = allEvents.count { !it.acknowledged }
            }
        }
    }

    fun refreshLive(withProbes: Boolean = false) {
        if (activeSite.ip.isBlank()) return
        scope.launch {
            isLoadingStatus = true
            pollAndRecord(withProbes = withProbes)
            isLoadingStatus = false
        }
    }

    LaunchedEffect(activeSite.id) {
        if (activeSite.ip.isNotBlank()) {
            refreshLive(withProbes = false)
        }
    }

    LaunchedEffect(autoMonitorLive, selectedTab, activeSite.id) {
        if (autoMonitorLive && selectedTab == 3 && activeSite.ip.isNotBlank()) {
            while (true) {
                if (!isLoadingStatus) {
                    pollAndRecord(withProbes = true)
                }
                kotlinx.coroutines.delay(4500L)
            }
        }
    }

    val detectedPorts = remember(liveStatus) {
        val raw = liveStatus?.availableInterfaces.orEmpty()
        if (raw.isNotEmpty()) raw.filter { !it.startsWith("lo") && !it.startsWith("bridge") }
        else listOf("ether1", "ether2", "ether3", "ether4", "ether5", "sfp1", "lte1", "wlan1")
    }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Studio Multi-WAN & Failover",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = if (activeSite.ip.isNotBlank()) {
                                "${activeSite.name} (${activeSite.ip}) · ${if (plan.isRosV7) "ROS v7" else "ROS v6"}"
                            } else {
                                "Mode hors-ligne (.rsc prêt) · ROS ${if (plan.isRosV7) "v7" else "v6"}"
                            },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.85f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_multiwan_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenFailoverLog,
                        modifier = Modifier.testTag("btn_multiwan_top_logs")
                    ) {
                        Icon(Icons.Default.History, contentDescription = "Journal des bascules failover", tint = Color.White)
                    }
                    IconButton(
                        onClick = onOpenProbeConfig,
                        modifier = Modifier.testTag("btn_multiwan_top_probes")
                    ) {
                        Icon(Icons.Default.Radar, contentDescription = "Sondes ICMP et DNS", tint = Color.White)
                    }
                    IconButton(
                        onClick = onOpenAlertRules,
                        modifier = Modifier.testTag("btn_multiwan_top_alerts")
                    ) {
                        Icon(
                            imageVector = if (unreadAlertsCount > 0) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                            contentDescription = "Règles d'alerte failover",
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = { showSitePickerDialog = true },
                        modifier = Modifier.testTag("btn_multiwan_pick_router")
                    ) {
                        Icon(Icons.Default.Router, contentDescription = "Choisir routeur cible", tint = Color.White)
                    }
                    IconButton(
                        onClick = { refreshLive(withProbes = true) },
                        modifier = Modifier.testTag("btn_multiwan_refresh")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualiser état Multi-WAN", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("multiwan_screen")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.White,
                contentColor = AfroGreenPrimary
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = title,
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium,
                                color = if (selectedTab == index) AfroGreenPrimary else AfroTextMuted
                            )
                        }
                    )
                }
            }

            when (selectedTab) {
                0 -> MultiWanConfigTab(
                    plan = plan,
                    detectedPorts = detectedPorts,
                    unreadAlertsCount = unreadAlertsCount,
                    onPlanChange = { plan = it },
                    onAddPbr = { showAddPbrDialog = true },
                    onOpenProbeConfig = onOpenProbeConfig,
                    onOpenAlertRules = onOpenAlertRules,
                    onGoToSimulation = { selectedTab = 2 }
                )
                1 -> MultiWanQosTab(
                    site = activeSite,
                    plan = plan,
                    qosPlan = qosPlan,
                    onQosPlanChange = { qosPlan = it },
                    onPickRouter = { showSitePickerDialog = true },
                    onExportScript = onExportScript
                )
                2 -> MultiWanSimulationScriptTab(
                    site = activeSite,
                    plan = plan,
                    simOnlineState = simOnlineState,
                    wanPalette = wanPalette,
                    isDeploying = isDeploying,
                    deployResultOk = deployResultOk,
                    deployLogs = deployLogs,
                    onToggleSimWan = { wanId, online -> simOnlineState[wanId] = online },
                    onCopyScript = { script ->
                        clipboard.setText(AnnotatedString(script))
                        Toast.makeText(context, "Script Multi-WAN (.rsc) copié", Toast.LENGTH_SHORT).show()
                    },
                    onExportScript = { script ->
                        onExportScript(script, "multiwan-${plan.strategy.name.lowercase(Locale.ROOT)}.rsc")
                    },
                    onDeployApi = {
                        if (activeSite.ip.isBlank()) {
                            showSitePickerDialog = true
                        } else {
                            isDeploying = true
                            deployResultOk = null
                            deployLogs.clear()
                            scope.launch {
                                val ok = MultiWanEngine.deployViaApi(activeSite, plan) { step ->
                                    deployLogs.add(step)
                                }
                                deployResultOk = ok
                                isDeploying = false
                                if (ok) refreshLive(withProbes = false)
                            }
                        }
                    }
                )
                3 -> MultiWanLiveTab(
                    site = activeSite,
                    liveStatus = liveStatus,
                    throughputHistory = throughputHistory,
                    latestProbeResults = latestProbeResults,
                    latestAlertEvents = latestAlertEvents,
                    unreadAlertsCount = unreadAlertsCount,
                    isLoading = isLoadingStatus,
                    autoRefresh = autoMonitorLive,
                    wanPalette = wanPalette,
                    onToggleAutoRefresh = { autoMonitorLive = it },
                    onPickRouter = { showSitePickerDialog = true },
                    onRefresh = { refreshLive(withProbes = true) },
                    onOpenProbeConfig = onOpenProbeConfig,
                    onOpenAlertRules = onOpenAlertRules,
                    onOpenFailoverLog = onOpenFailoverLog
                )
            }
        }
    }

    if (showSitePickerDialog) {
        var customIp by remember { mutableStateOf(activeSite.ip) }
        var customPort by remember { mutableStateOf(activeSite.port.toString()) }
        var customUser by remember { mutableStateOf(activeSite.user) }
        var customPass by remember { mutableStateOf(activeSite.pass) }

        AlertDialog(
            onDismissRequest = { showSitePickerDialog = false },
            title = { Text("Routeur MikroTik Cible", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (allSites.any { it.ip.isNotBlank() }) {
                        Text("Profils enregistrés :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            allSites.filter { it.ip.isNotBlank() }.forEach { s ->
                                FilterChip(
                                    selected = s.id == activeSite.id && customIp == s.ip,
                                    onClick = {
                                        activeSite = s
                                        customIp = s.ip
                                        customPort = s.port.toString()
                                        customUser = s.user
                                        customPass = s.pass
                                    },
                                    label = { Text("${s.name} (${s.ip})") }
                                )
                            }
                        }
                    }
                    OutlinedTextField(
                        value = customIp,
                        onValueChange = { customIp = it },
                        label = { Text("Adresse IP MikroTik") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customPort,
                            onValueChange = { customPort = it },
                            label = { Text("Port API") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(0.9f)
                        )
                        OutlinedTextField(
                            value = customUser,
                            onValueChange = { customUser = it },
                            label = { Text("Utilisateur") },
                            singleLine = true,
                            modifier = Modifier.weight(1.1f)
                        )
                    }
                    OutlinedTextField(
                        value = customPass,
                        onValueChange = { customPass = it },
                        label = { Text("Mot de passe API") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        activeSite = activeSite.copy(
                            ip = customIp.trim(),
                            port = customPort.toIntOrNull() ?: 8728,
                            user = customUser.trim().ifEmpty { "admin" },
                            pass = customPass
                        )
                        showSitePickerDialog = false
                        refreshLive(withProbes = false)
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Valider")
                }
            },
            dismissButton = {
                TextButton(onClick = { showSitePickerDialog = false }) { Text("Annuler") }
            }
        )
    }

    if (showAddPbrDialog) {
        val enabledWans = plan.wans.filter { it.enabled }
        var label by remember { mutableStateOf("Trafic VIP / Serveur") }
        var srcCidr by remember { mutableStateOf("10.10.10.0/24") }
        var targetWan by remember { mutableStateOf(enabledWans.firstOrNull()?.name ?: "WAN1") }
        var protocol by remember { mutableStateOf("") }
        var dstPort by remember { mutableStateOf("") }

        AlertDialog(
            onDismissRequest = { showAddPbrDialog = false },
            title = { Text("Exception PBR (Routage Ciblé)", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = label,
                        onValueChange = { label = it },
                        label = { Text("Nom de la règle") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = srcCidr,
                        onValueChange = { srcCidr = it },
                        label = { Text("IP Source ou CIDR LAN/VLAN") },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Text("Sortir impérativement par :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        enabledWans.forEach { wan ->
                            FilterChip(
                                selected = targetWan == wan.name,
                                onClick = { targetWan = wan.name },
                                label = { Text("${wan.name} (${wan.interfaceName})") }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = protocol,
                            onValueChange = { protocol = it },
                            label = { Text("Protocole (opt: tcp/udp)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = dstPort,
                            onValueChange = { dstPort = it },
                            label = { Text("Port (opt: 5060)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (srcCidr.isNotBlank()) {
                            val rule = PbrExceptionRule(
                                id = UUID.randomUUID().toString(),
                                label = label.trim().ifEmpty { "Règle PBR" },
                                srcAddressOrCidr = srcCidr.trim(),
                                targetWanName = targetWan,
                                protocol = protocol.trim(),
                                dstPort = dstPort.trim()
                            )
                            plan = plan.copy(pbrExceptions = plan.pbrExceptions + rule)
                        }
                        showAddPbrDialog = false
                    },
                    modifier = Modifier.height(48.dp)
                ) {
                    Text("Ajouter")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddPbrDialog = false }) { Text("Annuler") }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiWanConfigTab(
    plan: MultiWanPlan,
    detectedPorts: List<String>,
    unreadAlertsCount: Int,
    onPlanChange: (MultiWanPlan) -> Unit,
    onAddPbr: () -> Unit,
    onOpenProbeConfig: () -> Unit,
    onOpenAlertRules: () -> Unit,
    onGoToSimulation: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 0. Quick Surveillance & Probe Links
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenProbeConfig,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_open_probe_config")
                ) {
                    Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sondes ICMP/DNS", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onOpenAlertRules,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_open_alert_rules")
                ) {
                    Icon(
                        imageVector = if (unreadAlertsCount > 0) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = if (unreadAlertsCount > 0) AfroError else AfroGreenPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (unreadAlertsCount > 0) "Alertes ($unreadAlertsCount)" else "Règles d'Alerte",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        // 1. Quick Preset Architectures
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.SwapCalls, contentDescription = null, tint = AfroGreenPrimary)
                        Column {
                            Text("Modèles Rapides Multi-FAI", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
                            Text("Configure instantanément vos ports 1, 2 ou 3 en combiné ou backup", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PresetChip("2 FAI Combinés (P1+P2)") {
                            onPlanChange(
                                plan.copy(
                                    strategy = MultiWanStrategy.PCC_WEIGHTED,
                                    wans = plan.wans.mapIndexed { idx, w ->
                                        when (idx) {
                                            0 -> w.copy(enabled = true, isBackupOnly = false, interfaceName = w.interfaceName.ifBlank { "ether1" })
                                            1 -> w.copy(enabled = true, isBackupOnly = false, interfaceName = w.interfaceName.ifBlank { "ether2" })
                                            else -> w.copy(enabled = false)
                                        }
                                    }
                                )
                            )
                        }
                        PresetChip("P1 Principal + P2 Backup") {
                            onPlanChange(
                                plan.copy(
                                    strategy = MultiWanStrategy.FAILOVER_ONLY,
                                    wans = plan.wans.mapIndexed { idx, w ->
                                        when (idx) {
                                            0 -> w.copy(enabled = true, isBackupOnly = false, interfaceName = "ether1")
                                            1 -> w.copy(enabled = true, isBackupOnly = true, interfaceName = "ether2")
                                            else -> w.copy(enabled = false)
                                        }
                                    }
                                )
                            )
                        }
                        PresetChip("P1+P2 Combinés + P3 Secours") {
                            onPlanChange(
                                plan.copy(
                                    strategy = MultiWanStrategy.HYBRID_COMBINE_BACKUP,
                                    wans = plan.wans.mapIndexed { idx, w ->
                                        when (idx) {
                                            0 -> w.copy(enabled = true, isBackupOnly = false, interfaceName = "ether1")
                                            1 -> w.copy(enabled = true, isBackupOnly = false, interfaceName = "ether2")
                                            else -> w.copy(enabled = true, isBackupOnly = true, interfaceName = "ether3")
                                        }
                                    }
                                )
                            )
                        }
                        PresetChip("3 FAI Combinés (P1+P2+P3)") {
                            onPlanChange(
                                plan.copy(
                                    strategy = MultiWanStrategy.PCC_WEIGHTED,
                                    wans = plan.wans.mapIndexed { idx, w ->
                                        w.copy(
                                            enabled = true,
                                            isBackupOnly = false,
                                            interfaceName = when (idx) { 0 -> "ether1"; 1 -> "ether2"; else -> "ether3" }
                                        )
                                    }
                                )
                            )
                        }
                    }
                }
            }
        }

        // 2. Strategy Selection
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Stratégie de Répartition & Failover", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
                    MultiWanStrategy.entries.forEach { strat ->
                        val selected = plan.strategy == strat
                        Surface(
                            color = if (selected) AfroGreenContainer else AfroBackground,
                            border = BorderStroke(1.dp, if (selected) AfroGreenPrimary else AfroOutline),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlanChange(plan.copy(strategy = strat)) }
                                .testTag("strategy_${strat.name}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    strat.title,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (selected) AfroGreenPrimary else AfroTextInk
                                )
                                Text(strat.subtitle, fontSize = 11.sp, color = AfroTextMuted)
                            }
                        }
                    }
                }
            }
        }

        // 3. Per-WAN Ports Configuration
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Interfaces FAI (${plan.wans.count { it.enabled }} actives)",
                    style = MaterialTheme.typography.titleMedium,
                    color = AfroTextInk
                )
                if (plan.wans.size < 4) {
                    TextButton(
                        onClick = {
                            val nextIdx = plan.wans.size + 1
                            val newWan = WanMemberConfig(
                                id = "wan$nextIdx",
                                name = "WAN$nextIdx",
                                interfaceName = "ether$nextIdx",
                                checkHost = "208.67.222.222",
                                enabled = true
                            )
                            onPlanChange(plan.copy(wans = plan.wans + newWan))
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Ajouter WAN 4")
                    }
                }
            }
        }

        items(plan.wans.size) { index ->
            val wan = plan.wans[index]
            WanMemberEditorCard(
                wan = wan,
                availablePorts = detectedPorts,
                onChange = { updated ->
                    val nextList = plan.wans.toMutableList().apply { set(index, updated) }
                    onPlanChange(plan.copy(wans = nextList))
                }
            )
        }

        // 4. Advanced Engineering Hardening & PBR Exceptions
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = AfroGreenPrimary)
                        Text("Optimisations Pro & Exceptions PBR", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Version RouterOS cible", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(if (plan.isRosV7) "RouterOS v7 (/routing/table fib)" else "RouterOS v6 (routing-mark)", fontSize = 11.sp, color = AfroTextMuted)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = plan.isRosV7, onClick = { onPlanChange(plan.copy(isRosV7 = true)) }, label = { Text("v7") })
                            FilterChip(selected = !plan.isRosV7, onClick = { onPlanChange(plan.copy(isRosV7 = false)) }, label = { Text("v6") })
                        }
                    }

                    if (plan.strategy == MultiWanStrategy.PCC_WEIGHTED || plan.strategy == MultiWanStrategy.HYBRID_COMBINE_BACKUP) {
                        Text("Classifieur PCC :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            PccClassifier.entries.forEach { cls ->
                                FilterChip(
                                    selected = plan.pccClassifier == cls,
                                    onClick = { onPlanChange(plan.copy(pccClassifier = cls)) },
                                    label = { Text(cls.label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    OptionToggleRow(
                        title = "Bascule récursive (scope 10/11)",
                        subtitle = "Ping réel vers 1.1.1.1 / 8.8.8.8 : détecte les pannes même si le modem reste allumé",
                        checked = plan.recursiveFailover,
                        onCheckedChange = { onPlanChange(plan.copy(recursiveFailover = it)) }
                    )
                    OptionToggleRow(
                        title = "Persistance HTTPS / Banques (:443)",
                        subtitle = "Évite les déconnexions bancaires, Mobile Money et sessions web sécurisées",
                        checked = plan.stickyHttps443,
                        onCheckedChange = { onPlanChange(plan.copy(stickyHttps443 = it)) }
                    )
                    OptionToggleRow(
                        title = "Compatibilité FastTrack",
                        subtitle = "Restreint FastTrack à connection-mark=no-mark pour ne pas casser le PCC",
                        checked = plan.protectFastTrack,
                        onCheckedChange = { onPlanChange(plan.copy(protectFastTrack = it)) }
                    )
                    OptionToggleRow(
                        title = "Watchdog Netwatch & Logs",
                        subtitle = "Inscrit les coupures et retours FAI dans /log print",
                        checked = plan.enableNetwatchScripts,
                        onCheckedChange = { onPlanChange(plan.copy(enableNetwatchScripts = it)) }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Routage ciblé PBR (${plan.pbrExceptions.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        OutlinedButton(onClick = onAddPbr, modifier = Modifier.height(48.dp)) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Exception")
                        }
                    }

                    plan.pbrExceptions.forEach { rule ->
                        Surface(
                            color = AfroBackground,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${rule.label} -> ${rule.targetWanName}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AfroGreenPrimary)
                                    Text(
                                        buildString {
                                            append("Src: ${rule.srcAddressOrCidr}")
                                            if (rule.protocol.isNotBlank()) append(" · ${rule.protocol}:${rule.dstPort}")
                                        },
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = AfroTextMuted
                                    )
                                }
                                IconButton(onClick = {
                                    onPlanChange(plan.copy(pbrExceptions = plan.pbrExceptions.filterNot { it.id == rule.id }))
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Supprimer exception", tint = AfroError)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = onGoToSimulation,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_multiwan_to_sim")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Simuler Failover & Déployer .rsc", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WanMemberEditorCard(
    wan: WanMemberConfig,
    availablePorts: List<String>,
    onChange: (WanMemberConfig) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (wan.enabled) Color.White else Color(0xFFF7F8F7)),
        border = BorderStroke(1.dp, if (wan.enabled) AfroGreenPrimary.copy(alpha = 0.4f) else AfroOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.SettingsEthernet, contentDescription = null, tint = if (wan.enabled) AfroGreenPrimary else AfroTextMuted)
                    Column {
                        Text(
                            "${wan.name} · ${wan.interfaceName}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (wan.enabled) AfroTextInk else AfroTextMuted
                        )
                        Text(
                            if (wan.isBackupOnly) "Rôle : Backup / Secours" else "Rôle : Actif · Poids ${wan.weight}x (${wan.estimatedMbps} Mbps)",
                            fontSize = 11.sp,
                            color = if (wan.isBackupOnly) AfroWarningText else AfroGreenPrimary
                        )
                    }
                }
                Switch(
                    checked = wan.enabled,
                    onCheckedChange = { onChange(wan.copy(enabled = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AfroGreenPrimary)
                )
            }

            if (wan.enabled) {
                Text("Port / Interface physique :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availablePorts.forEach { portName ->
                        FilterChip(
                            selected = wan.interfaceName == portName,
                            onClick = { onChange(wan.copy(interfaceName = portName)) },
                            label = { Text(portName, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = wan.interfaceName,
                        onValueChange = { onChange(wan.copy(interfaceName = it)) },
                        label = { Text("Nom interface") },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = wan.checkHost,
                        onValueChange = { onChange(wan.copy(checkHost = it)) },
                        label = { Text("IP Sonde Ping") },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                        modifier = Modifier.weight(1f)
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WanAcquisitionType.entries.forEach { type ->
                        FilterChip(
                            selected = wan.linkType == type,
                            onClick = { onChange(wan.copy(linkType = type)) },
                            label = { Text(type.name) }
                        )
                    }
                    FilterChip(
                        selected = wan.isBackupOnly,
                        onClick = { onChange(wan.copy(isBackupOnly = !wan.isBackupOnly)) },
                        label = { Text(if (wan.isBackupOnly) "Mode : Backup Pur ✓" else "Passer en Backup") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroWarningBg,
                            selectedLabelColor = AfroWarningText
                        )
                    )
                }

                when (wan.linkType) {
                    WanAcquisitionType.DHCP -> {
                        OutlinedTextField(
                            value = wan.gatewayIp,
                            onValueChange = { onChange(wan.copy(gatewayIp = it)) },
                            label = { Text("Passerelle FAI (optionnel : auto via script DHCP)") },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    WanAcquisitionType.STATIC -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = wan.staticIpCidr,
                                onValueChange = { onChange(wan.copy(staticIpCidr = it)) },
                                label = { Text("IP / CIDR (ex: 192.168.10.2/24)") },
                                singleLine = true,
                                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = wan.gatewayIp,
                                onValueChange = { onChange(wan.copy(gatewayIp = it)) },
                                label = { Text("Passerelle") },
                                singleLine = true,
                                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    WanAcquisitionType.PPPOE -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = wan.pppoeUser,
                                onValueChange = { onChange(wan.copy(pppoeUser = it)) },
                                label = { Text("Identifiant PPPoE") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = wan.pppoePass,
                                onValueChange = { onChange(wan.copy(pppoePass = it)) },
                                label = { Text("Mot de passe") },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (!wan.isBackupOnly) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Poids PCC : ${wan.weight}x", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                (1..4).forEach { w ->
                                    FilterChip(
                                        selected = wan.weight == w,
                                        onClick = { onChange(wan.copy(weight = w)) },
                                        label = { Text("${w}x") }
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedTextField(
                            value = wan.estimatedMbps.toString(),
                            onValueChange = { txt ->
                                onChange(wan.copy(estimatedMbps = txt.toIntOrNull()?.coerceIn(1, 10000) ?: 10))
                            },
                            label = { Text("Débit FAI (Mbps)") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(120.dp)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MultiWanSimulationScriptTab(
    site: MikhmonSite,
    plan: MultiWanPlan,
    simOnlineState: Map<String, Boolean>,
    wanPalette: List<Color>,
    isDeploying: Boolean,
    deployResultOk: Boolean?,
    deployLogs: List<MultiWanStepLog>,
    onToggleSimWan: (String, Boolean) -> Unit,
    onCopyScript: (String) -> Unit,
    onExportScript: (String) -> Unit,
    onDeployApi: () -> Unit
) {
    val simShares = remember(plan, simOnlineState.toMap()) {
        MultiWanEngine.computeSimulation(plan, simOnlineState)
    }
    val totalAggregatedMbps = simShares.sumOf { it.effectiveMbps.toDouble() }
    val scriptText = remember(plan) { MultiWanEngine.generateRscScript(plan) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Simulateur Coupure FAI & Charge", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
                            Text("Coupez un lien ci-dessous pour vérifier le failover", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                        }
                        Surface(color = AfroGreenContainer, shape = RoundedCornerShape(10.dp)) {
                            Text(
                                text = "${String.format(Locale.ROOT, "%.0f", totalAggregatedMbps)} Mbps dispo",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = AfroGreenPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    // Stacked Traffic Share Bar
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(AfroOutline)
                    ) {
                        simShares.forEachIndexed { idx, share ->
                            if (share.sharePercent > 0f) {
                                Box(
                                    modifier = Modifier
                                        .weight(share.sharePercent)
                                        .fillMaxSize()
                                        .background(wanPalette[idx % wanPalette.size])
                                )
                            }
                        }
                    }

                    simShares.forEachIndexed { idx, share ->
                        val color = wanPalette[idx % wanPalette.size]
                        Surface(
                            color = if (share.online) AfroBackground else AfroErrorContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(if (share.online) color else AfroError))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${share.wan.name} (${share.wan.interfaceName}) · ${String.format(Locale.ROOT, "%.0f", share.sharePercent)}%",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = AfroTextInk
                                    )
                                    Text(share.roleLabel, fontSize = 11.sp, color = if (share.online) AfroTextMuted else AfroError)
                                }
                                Switch(
                                    checked = share.online,
                                    onCheckedChange = { onToggleSimWan(share.wan.id, it) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AfroSuccess)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onDeployApi,
                        enabled = !isDeploying,
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(50.dp).testTag("btn_multiwan_deploy")
                    ) {
                        if (isDeploying) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Déploiement sur ${site.ip}…")
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (site.ip.isNotBlank()) "Déployer sur ${site.name} (${site.ip})"
                                else "Choisir un routeur et Déployer",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onCopyScript(scriptText) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copier .rsc")
                        }
                        OutlinedButton(
                            onClick = { onExportScript(scriptText) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Exporter .rsc")
                        }
                    }

                    if (deployLogs.isNotEmpty()) {
                        Text(
                            text = when (deployResultOk) {
                                true -> "Journal API : Configuration Multi-WAN appliquée ✓"
                                false -> "Journal API : Terminé avec avertissement(s)"
                                null -> "Application en cours…"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (deployResultOk == false) AfroError else AfroGreenPrimary
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            deployLogs.forEach { log ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(
                                        imageVector = if (log.success) Icons.Default.CheckCircle else Icons.Default.Error,
                                        contentDescription = null,
                                        tint = if (log.success) AfroSuccess else AfroError,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        "${log.title} : ${log.detail}",
                                        fontSize = 11.sp,
                                        color = if (log.success) AfroTextInk else AfroError
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Surface(
                color = Color(0xFF141E1A),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        "Aperçu Script RouterOS (.rsc)",
                        color = Color(0xFF76E0AA),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = scriptText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = Color(0xFFE0ECE7)
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MultiWanLiveTab(
    site: MikhmonSite,
    liveStatus: MultiWanLiveStatus?,
    throughputHistory: List<WanThroughputPoint>,
    latestProbeResults: List<WanProbeHealthResult>,
    latestAlertEvents: List<WanAlertEvent>,
    unreadAlertsCount: Int,
    isLoading: Boolean,
    autoRefresh: Boolean,
    wanPalette: List<Color>,
    onToggleAutoRefresh: (Boolean) -> Unit,
    onPickRouter: () -> Unit,
    onRefresh: () -> Unit,
    onOpenProbeConfig: () -> Unit,
    onOpenAlertRules: () -> Unit,
    onOpenFailoverLog: () -> Unit
) {
    val chartWanNames = remember(liveStatus, throughputHistory.size) {
        val fromLive = liveStatus?.wanMetrics?.map { it.wanName }.orEmpty()
        if (fromLive.isNotEmpty()) fromLive
        else throughputHistory.lastOrNull()?.rxMbpsByWan?.keys?.toList().orEmpty()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = if (site.ip.isBlank()) onPickRouter else onRefresh,
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_multiwan_audit")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Analyse & Sondes Multi-WAN…")
                        } else {
                            Icon(Icons.Default.NetworkCheck, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (site.ip.isBlank()) "Sélectionner un routeur MikroTik" else "Analyser Débits, Sondes ICMP/DNS & Failover")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Surveillance Continue (4.5s)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = AfroTextInk)
                            Text("Trace les courbes Mbps, vérifie les sondes et déclenche les alertes", fontSize = 11.sp, color = AfroTextMuted)
                        }
                        Switch(
                            checked = autoRefresh,
                            onCheckedChange = onToggleAutoRefresh,
                            enabled = site.ip.isNotBlank(),
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AfroGreenPrimary)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenProbeConfig,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("btn_live_open_probes")
                        ) {
                            Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sondes", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = onOpenAlertRules,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("btn_live_open_alerts")
                        ) {
                            Icon(
                                imageVector = if (unreadAlertsCount > 0) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (unreadAlertsCount > 0) AfroError else AfroGreenPrimary
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (unreadAlertsCount > 0) "Alertes ($unreadAlertsCount)" else "Alertes", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = onOpenFailoverLog,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("btn_live_open_failover_log")
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Bascules", fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        item {
            MultiWanLinkStatusWidget(
                liveStatus = liveStatus,
                probeResults = latestProbeResults,
                isLoading = isLoading,
                lastUpdated = throughputHistory.lastOrNull()?.timeLabel.orEmpty(),
                routerLabel = site.name,
                onRefresh = if (site.ip.isBlank()) onPickRouter else onRefresh,
                onOpenStudio = { },
                onOpenProbes = onOpenProbeConfig,
                onOpenFailoverLog = onOpenFailoverLog
            )
        }

        if (latestAlertEvents.isNotEmpty()) {
            item {
                val topEvent = latestAlertEvents.first()
                val (bg, fg) = when (topEvent.severity) {
                    "CRITICAL" -> AfroErrorContainer to AfroError
                    "WARNING" -> AfroWarningBg to AfroWarningText
                    else -> AfroSuccessContainer to AfroSuccess
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = bg),
                    border = BorderStroke(1.dp, fg.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenAlertRules)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = fg)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${topEvent.ruleName} · ${topEvent.timestamp}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = fg)
                            Text(topEvent.message, fontSize = 11.sp, color = AfroTextInk)
                        }
                    }
                }
            }
        }

        if (latestProbeResults.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Santé Sondes ICMP & DNS", style = MaterialTheme.typography.titleSmall, color = AfroTextInk)
                            TextButton(onClick = onOpenProbeConfig, modifier = Modifier.height(48.dp)) {
                                Text("Régler")
                            }
                        }
                        latestProbeResults.forEach { pr ->
                            val (bg, fg) = when (pr.state) {
                                WanLinkHealthState.HEALTHY -> AfroSuccessContainer to AfroSuccess
                                WanLinkHealthState.DEGRADED -> AfroWarningBg to AfroWarningText
                                WanLinkHealthState.DOWN -> AfroErrorContainer to AfroError
                            }
                            Surface(color = bg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${pr.wanName} · ${pr.state.label}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = fg)
                                        Text(pr.summary, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextInk)
                                    }
                                    Text(pr.timestampLabel, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = AfroTextMuted)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            MultiWanThroughputChartCard(
                history = throughputHistory,
                wanNames = chartWanNames,
                wanPalette = wanPalette
            )
        }

        item {
            MultiWanDistributionHistoryChartCard(
                history = throughputHistory,
                wanNames = chartWanNames,
                wanPalette = wanPalette,
                latestProbeResults = latestProbeResults
            )
        }

        if (liveStatus?.reachable == false && liveStatus.errorMessage != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = AfroWarningBg), shape = RoundedCornerShape(14.dp)) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = AfroWarningText)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(liveStatus.errorMessage, color = AfroWarningText, fontSize = 13.sp)
                    }
                }
            }
        }

        if (liveStatus?.reachable == true) {
            val report = liveStatus.analysisReport
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${liveStatus.routerIdentity} · ROS ${liveStatus.routerVersion}", fontWeight = FontWeight.Bold, color = AfroTextInk)
                                Text("Détecté : ${report.detectedStrategy}", fontSize = 12.sp, color = AfroGreenPrimary, fontWeight = FontWeight.SemiBold)
                            }
                            Surface(
                                color = when {
                                    report.score >= 80 -> AfroSuccessContainer
                                    report.score >= 50 -> AfroWarningBg
                                    else -> AfroErrorContainer
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "${report.score}/100",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    color = when {
                                        report.score >= 80 -> AfroSuccess
                                        report.score >= 50 -> AfroWarningText
                                        else -> AfroError
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        report.findings.forEach { finding ->
                            val (bg, fg) = when (finding.severity) {
                                MultiWanAuditSeverity.OK -> AfroSuccessContainer to AfroSuccess
                                MultiWanAuditSeverity.WARNING -> AfroWarningBg to AfroWarningText
                                MultiWanAuditSeverity.CRITICAL -> AfroErrorContainer to AfroError
                            }
                            Surface(color = bg.copy(alpha = 0.7f), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(finding.title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = fg)
                                    Text(finding.detail, fontSize = 11.sp, color = AfroTextInk)
                                }
                            }
                        }
                    }
                }
            }

            // Real Mangle Load Distribution Bar
            val totalMangleBytes = liveStatus.wanMetrics.sumOf { it.mangleBytes }
            if (totalMangleBytes > 0L) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Distribution Réelle du Trafic (Compteurs Mangle)", style = MaterialTheme.typography.titleSmall, color = AfroTextInk)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(AfroOutline)
                            ) {
                                liveStatus.wanMetrics.forEachIndexed { idx, m ->
                                    val ratio = m.mangleBytes.toFloat() / totalMangleBytes.toFloat()
                                    if (ratio > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(ratio)
                                                .fillMaxSize()
                                                .background(wanPalette[idx % wanPalette.size])
                                        )
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                liveStatus.wanMetrics.forEachIndexed { idx, m ->
                                    val pct = (m.mangleBytes.toDouble() / totalMangleBytes.toDouble()) * 100.0
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(wanPalette[idx % wanPalette.size]))
                                        Text(
                                            "${m.wanName}: ${String.format(Locale.ROOT, "%.1f", pct)}%",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = AfroTextInk
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            items(liveStatus.wanMetrics.size) { idx ->
                val m = liveStatus.wanMetrics[idx]
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, if (m.linkUp) AfroGreenPrimary.copy(alpha = 0.4f) else AfroError.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${m.wanName} (${m.interfaceName})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
                            Surface(
                                color = if (m.linkUp) AfroSuccessContainer else AfroErrorContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (m.linkUp) "LIEN UP" else "LIEN DOWN",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (m.linkUp) AfroSuccess else AfroError,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Text(
                            "Passerelle : ${m.discoveredGateway.ifBlank { "En attente" }} · Route active : ${if (m.activeDefaultRoute) "OUI ✓" else "Non / Standby"}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = AfroTextMuted
                        )
                        Text(
                            "Débit instantané : ↓ ${formatBps(m.rxBitsPerSecond)} · ↑ ${formatBps(m.txBitsPerSecond)}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = AfroGreenPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Compteurs Mangle : ${m.manglePackets} paquets · ${formatBytes(m.mangleBytes)}",
                            fontSize = 11.sp,
                            color = AfroTextInk
                        )
                        if (m.checkHostReachable != null) {
                            Text(
                                text = if (m.checkHostReachable) {
                                    "Sonde Internet : OK (${String.format(Locale.ROOT, "%.1f", m.checkHostRttMs ?: 0.0)} ms)"
                                } else {
                                    "Sonde Internet : PERTE TOTALE (Failover déclenché)"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (m.checkHostReachable) AfroSuccess else AfroError
                            )
                        }
                    }
                }
            }

            if (report.recentFailoverLogs.isNotEmpty()) {
                item {
                    Surface(
                        color = Color(0xFF141E1A),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Journaux Failover / WAN / Netwatch", color = Color(0xFF76E0AA), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            report.recentFailoverLogs.forEach { logLine ->
                                Text(logLine, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = Color(0xFFE0ECE7))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PresetChip(label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.height(48.dp)
    ) {
        Icon(Icons.AutoMirrored.Filled.AltRoute, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun OptionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = AfroTextInk)
            Text(subtitle, fontSize = 11.sp, color = AfroTextMuted)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AfroGreenPrimary)
        )
    }
}

private fun formatBps(bps: Long): String = when {
    bps >= 1_000_000_000L -> String.format(Locale.ROOT, "%.2f Gbps", bps / 1_000_000_000.0)
    bps >= 1_000_000L -> String.format(Locale.ROOT, "%.1f Mbps", bps / 1_000_000.0)
    bps >= 1_000L -> String.format(Locale.ROOT, "%.0f kbps", bps / 1_000.0)
    else -> "$bps bps"
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> String.format(Locale.ROOT, "%.2f Go", bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> String.format(Locale.ROOT, "%.1f Mo", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.ROOT, "%.0f Ko", bytes / 1024.0)
    else -> "$bytes o"
}
