package com.aesoltec.afrowebserv.ui.noc

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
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
import androidx.compose.ui.Modifier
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
import com.aesoltec.afrowebserv.data.routeros.MultiWanEngine
import com.aesoltec.afrowebserv.data.routeros.MultiWanLiveStatus
import com.aesoltec.afrowebserv.data.routeros.MultiWanMonitorEngine
import com.aesoltec.afrowebserv.data.routeros.MultiWanPlan
import com.aesoltec.afrowebserv.data.routeros.MultiWanQosPlan
import com.aesoltec.afrowebserv.data.routeros.MultiWanStepLog
import com.aesoltec.afrowebserv.data.routeros.PbrExceptionRule
import com.aesoltec.afrowebserv.data.routeros.WanAlertStore
import com.aesoltec.afrowebserv.data.routeros.WanProbeHealthResult
import com.aesoltec.afrowebserv.data.routeros.WanProbeStore
import com.aesoltec.afrowebserv.data.routeros.WanRuntimeMetric
import com.aesoltec.afrowebserv.data.routeros.WanThroughputPoint
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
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
            if (withProbes) latestProbeResults = probeResultsNow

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
                    if (rtt != null) latMap[m.wanName] = rtt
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
                while (throughputHistory.size > 30) throughputHistory.removeAt(0)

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
        if (activeSite.ip.isNotBlank()) refreshLive(withProbes = false)
    }

    LaunchedEffect(autoMonitorLive, selectedTab, activeSite.id) {
        if (autoMonitorLive && selectedTab == 3 && activeSite.ip.isNotBlank()) {
            while (true) {
                if (!isLoadingStatus) pollAndRecord(withProbes = true)
                delay(4500L)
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
                    IconButton(onClick = onOpenFailoverLog, modifier = Modifier.testTag("btn_multiwan_top_logs")) {
                        Icon(Icons.Default.History, contentDescription = "Journal des bascules failover", tint = Color.White)
                    }
                    IconButton(onClick = onOpenProbeConfig, modifier = Modifier.testTag("btn_multiwan_top_probes")) {
                        Icon(Icons.Default.Radar, contentDescription = "Sondes ICMP et DNS", tint = Color.White)
                    }
                    IconButton(onClick = onOpenAlertRules, modifier = Modifier.testTag("btn_multiwan_top_alerts")) {
                        Icon(
                            imageVector = if (unreadAlertsCount > 0) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                            contentDescription = "Règles d'alerte failover",
                            tint = Color.White
                        )
                    }
                    IconButton(onClick = { showSitePickerDialog = true }, modifier = Modifier.testTag("btn_multiwan_pick_router")) {
                        Icon(Icons.Default.Router, contentDescription = "Choisir routeur cible", tint = Color.White)
                    }
                    IconButton(onClick = { refreshLive(withProbes = true) }, modifier = Modifier.testTag("btn_multiwan_refresh")) {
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
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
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
                                val ok = MultiWanEngine.deployViaApi(activeSite, plan) { step -> deployLogs.add(step) }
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
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
                    OutlinedTextField(value = customIp, onValueChange = { customIp = it }, label = { Text("Adresse IP MikroTik") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = customPort,
                            onValueChange = { customPort = it },
                            label = { Text("Port API") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(0.9f)
                        )
                        OutlinedTextField(value = customUser, onValueChange = { customUser = it }, label = { Text("Utilisateur") }, singleLine = true, modifier = Modifier.weight(1.1f))
                    }
                    OutlinedTextField(value = customPass, onValueChange = { customPass = it }, label = { Text("Mot de passe API") }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
                ) { Text("Valider") }
            },
            dismissButton = { TextButton(onClick = { showSitePickerDialog = false }) { Text("Annuler") } }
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
                    OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Nom de la règle") }, singleLine = true, modifier = Modifier.fillMaxWidth())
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
                            FilterChip(selected = targetWan == wan.name, onClick = { targetWan = wan.name }, label = { Text("${wan.name} (${wan.interfaceName})") })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(value = protocol, onValueChange = { protocol = it }, label = { Text("Protocole (opt: tcp/udp)") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(value = dstPort, onValueChange = { dstPort = it }, label = { Text("Port (opt: 5060)") }, singleLine = true, modifier = Modifier.weight(1f))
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
                ) { Text("Ajouter") }
            },
            dismissButton = { TextButton(onClick = { showAddPbrDialog = false }) { Text("Annuler") } }
        )
    }
}
