package com.aesoltec.afrowebserv.ui.health

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Speed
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.routeros.RouterBackupEngine
import com.aesoltec.afrowebserv.data.routeros.RouterPingSample
import com.aesoltec.afrowebserv.data.routeros.SystemResource
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouterHealthScreen(
    site: MikhmonSite,
    onNavigateBack: () -> Unit,
    onExportCsv: (csvText: String, filename: String) -> Unit = { _, _ -> },
    onExportJson: (jsonText: String, filename: String) -> Unit = { _, _ -> },
    healthViewModel: RouterHealthViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    LaunchedEffect(site.id, site.ip) {
        healthViewModel.bindSite(site)
    }

    val uiState by healthViewModel.uiState.collectAsStateWithLifecycle()
    val suggestedGw = androidx.compose.runtime.remember { NetsUtil.getSuggestedRouterIp().orEmpty() }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Santé & Diagnostics",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val hostSubtitle = uiState.targetHost.ifBlank { "Cible libre" }
                        val protoBadge = uiState.activeSourceUsed.takeIf { it.isNotBlank() }?.let { " · $it" } ?: ""
                        Text(
                            text = "$hostSubtitle$protoBadge",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.82f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_health_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { healthViewModel.toggleLiveStreaming() },
                        modifier = Modifier.testTag("btn_health_toggle_live")
                    ) {
                        Icon(
                            imageVector = if (uiState.isLiveStreaming) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (uiState.isLiveStreaming) "Mettre en pause le temps réel" else "Reprendre le temps réel",
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = { healthViewModel.refreshOnce() },
                        modifier = Modifier.testTag("btn_health_refresh")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualiser maintenant", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("router_health_screen")
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 0. Multi-Vendor Target & Telemetry Protocol Selector
            item {
                HealthTargetConfigCard(
                    site = site,
                    suggestedGw = suggestedGw,
                    targetHost = uiState.targetHost,
                    snmpCommunity = uiState.snmpCommunity,
                    telemetrySource = uiState.telemetrySource,
                    onTargetChange = { healthViewModel.updateTargetHost(it) },
                    onCommunityChange = { healthViewModel.updateSnmpCommunity(it) },
                    onSourceChange = { healthViewModel.updateTelemetrySource(it) },
                    onApply = { healthViewModel.applyTargetAndRefresh() },
                    onQuickSelectHost = { healthViewModel.applyTargetAndRefresh(it) }
                )
            }

            // 1. Live Connection & Hardware Header
            item {
                RouterHardwareBanner(
                    uiState = uiState,
                    onRetry = { healthViewModel.refreshOnce() }
                )
            }

            if (uiState.hasSystemTelemetry) {
                // 2. Real-Time CPU Load Graph (SNMP v2c or MikroTik API)
                item {
                    CpuLoadGraphCard(
                        currentCpu = uiState.systemResource.cpuLoad,
                        cpuHistory = uiState.cpuHistory,
                        cpuCount = uiState.systemResource.cpuCount,
                        cpuFreqMhz = uiState.systemResource.cpuFrequencyMhz,
                        isLive = uiState.isLiveStreaming,
                        reachable = uiState.reachable
                    )
                }

                // 3. RAM Usage Metrics Card
                item {
                    RamMetricsCard(
                        res = uiState.systemResource,
                        ramHistory = uiState.ramHistory,
                        reachable = uiState.reachable
                    )
                }

                // 4. Interactive Real-Time Bandwidth & Traffic Dashboard
                item {
                    val ifaceName = uiState.activeInterface?.name ?: "iface"
                    val effectiveLabel = uiState.targetHost.ifBlank { site.name }
                    val safeSite = effectiveLabel.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "equipement" }
                    val safeIface = ifaceName.replace(Regex("[^a-zA-Z0-9._-]"), "_")
                    BandwidthDashboardCard(
                        interfaces = uiState.interfaces,
                        activeInterface = uiState.activeInterface,
                        trafficPoints = uiState.visibleTrafficPoints,
                        windowSize = uiState.chartWindowSize,
                        isLive = uiState.isLiveStreaming,
                        reachable = uiState.reachable,
                        onSelectInterface = { healthViewModel.selectInterface(it) },
                        onSelectWindowSize = { healthViewModel.setChartWindowSize(it) },
                        onClearHistory = { healthViewModel.clearTrafficHistory() },
                        onExportCsv = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(Date())
                            val csv = RouterBackupEngine.exportTrafficSeriesCsv(
                                routerName = effectiveLabel,
                                routerIp = uiState.targetHost,
                                interfaceName = ifaceName,
                                points = uiState.trafficHistory
                            )
                            onExportCsv(csv, "trafic_${safeSite}_${safeIface}_$stamp.csv")
                        },
                        onExportJson = {
                            val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(Date())
                            val json = RouterBackupEngine.exportTrafficSeriesJson(
                                routerName = effectiveLabel,
                                routerIp = uiState.targetHost,
                                interfaceName = ifaceName,
                                points = uiState.trafficHistory
                            )
                            onExportJson(json, "trafic_${safeSite}_${safeIface}_$stamp.json")
                        }
                    )
                }
            } else if (uiState.reachable || uiState.latencyHistoryMs.isNotEmpty()) {
                // Universal IP/TCP RTT Live Graph fallback (works on ANY ISP box, switch, printer, server)
                item {
                    LatencyProbeHistoryCard(
                        targetHost = uiState.targetHost,
                        latencyHistoryMs = uiState.latencyHistoryMs,
                        openPortsSummary = uiState.openPortsSummary,
                        isLive = uiState.isLiveStreaming
                    )
                }
            }

            // 5. Ping Diagnostics Card
            item {
                PingDiagnosticsCard(
                    routerIp = site.ip,
                    suggestedGw = suggestedGw,
                    pingTarget = uiState.pingTarget,
                    pingSourceMode = uiState.pingSourceMode,
                    isPinging = uiState.isPinging,
                    pingResults = uiState.pingResults,
                    pingExecutedFrom = uiState.pingExecutedFrom,
                    onTargetChange = { healthViewModel.updatePingTarget(it) },
                    onModeChange = { healthViewModel.updatePingSourceMode(it) },
                    onRunPing = { healthViewModel.runPingDiagnostic() }
                )
            }
        }
    }
}

@Composable
private fun HealthTargetConfigCard(
    site: MikhmonSite,
    suggestedGw: String,
    targetHost: String,
    snmpCommunity: String,
    telemetrySource: HealthTelemetrySource,
    onTargetChange: (String) -> Unit,
    onCommunityChange: (String) -> Unit,
    onSourceChange: (HealthTelemetrySource) -> Unit,
    onApply: () -> Unit,
    onQuickSelectHost: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier.fillMaxWidth().testTag("card_health_target_config")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text(
                text = "Cible & Protocole de Supervision",
                style = MaterialTheme.typography.titleMedium,
                color = AfroTextInk
            )

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (suggestedGw.isNotBlank()) {
                    FilterChip(
                        selected = targetHost.trim() == suggestedGw,
                        onClick = { onQuickSelectHost(suggestedGw) },
                        label = { Text("Passerelle ($suggestedGw)", fontSize = 11.sp) }
                    )
                }
                if (site.ip.isNotBlank() && site.ip.trim() != suggestedGw) {
                    FilterChip(
                        selected = targetHost.trim() == site.ip.trim(),
                        onClick = { onQuickSelectHost(site.ip.trim()) },
                        label = { Text("${site.name} (${site.ip})", fontSize = 11.sp) }
                    )
                }
                FilterChip(
                    selected = targetHost.trim() == "1.1.1.1",
                    onClick = { onQuickSelectHost("1.1.1.1") },
                    label = { Text("Cloudflare 1.1.1.1", fontSize = 11.sp) }
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = targetHost,
                    onValueChange = onTargetChange,
                    label = { Text("IP ou domaine cible", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    placeholder = { Text("Routeur, Switch, Box, Serveur…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                    modifier = Modifier.weight(1.4f).testTag("input_health_target_host")
                )
                if (telemetrySource == HealthTelemetrySource.AUTO || telemetrySource == HealthTelemetrySource.SNMP_V2C) {
                    OutlinedTextField(
                        value = snmpCommunity,
                        onValueChange = onCommunityChange,
                        label = { Text("SNMP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                        modifier = Modifier.weight(0.75f).testTag("input_health_snmp_community")
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HealthTelemetrySource.entries.forEach { src ->
                    FilterChip(
                        selected = telemetrySource == src,
                        onClick = { onSourceChange(src) },
                        label = { Text(src.label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroGreenContainer,
                            selectedLabelColor = AfroGreenPrimary
                        )
                    )
                }
            }

            Button(
                onClick = onApply,
                enabled = targetHost.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_apply_health_target")
            ) {
                Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Appliquer & Analyser", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun RouterHardwareBanner(
    uiState: RouterHealthUiState,
    onRetry: () -> Unit
) {
    val res = uiState.systemResource
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(
            containerColor = if (uiState.reachable || uiState.isLoading) Color.White else AfroErrorContainer
        ),
        border = BorderStroke(1.dp, if (uiState.reachable || uiState.isLoading) AfroOutline else AfroError.copy(alpha = 0.3f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .background(
                            if (uiState.reachable) AfroGreenContainer else AfroError.copy(alpha = 0.12f),
                            RoundedCornerShape(12.dp)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = if (uiState.reachable) Icons.Default.Router else Icons.Default.ErrorOutline,
                        contentDescription = null,
                        tint = if (uiState.reachable) AfroGreenPrimary else AfroError,
                        modifier = Modifier.size(24.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = if (uiState.reachable) res.identity.ifBlank { uiState.targetHost } else uiState.targetHost.ifBlank { "Équipement cible" },
                        style = MaterialTheme.typography.titleMedium,
                        color = AfroTextInk
                    )
                    Text(
                        text = when {
                            uiState.isLoading -> "Sondage multi-protocole en cours…"
                            uiState.reachable -> listOf(
                                uiState.activeSourceUsed,
                                res.boardName.ifBlank { res.platform }
                            ).filter { it.isNotBlank() }.joinToString(" · ")
                            else -> uiState.errorMessage ?: "Hôte injoignable"
                        },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (uiState.reachable) AfroTextMuted else AfroError,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Surface(
                    color = when {
                        uiState.isLoading -> AfroInfoContainer
                        uiState.reachable -> AfroSuccessContainer
                        else -> AfroError.copy(alpha = 0.14f)
                    },
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        if (uiState.isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(12.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(4.dp))
                        } else {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (uiState.reachable) AfroSuccess else AfroError)
                            )
                            Spacer(modifier = Modifier.width(5.dp))
                        }
                        Text(
                            text = when {
                                uiState.isLoading -> "SYNC"
                                uiState.reachable -> "${uiState.apiLatencyMs} ms"
                                else -> "HORS LIGNE"
                            },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = when {
                                uiState.isLoading -> AfroInfo
                                uiState.reachable -> AfroSuccess
                                else -> AfroError
                            }
                        )
                    }
                }
            }

            if (uiState.reachable) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    HardwareMetaChip("Uptime", res.uptime.ifBlank { "En ligne" })
                    HardwareMetaChip(
                        "Système / Ports",
                        res.architectureName.ifEmpty { res.platform }.ifBlank { "Actif" }
                    )
                    HardwareMetaChip(
                        "Flux",
                        if (uiState.isLiveStreaming) "Direct (${uiState.lastUpdatedAt})" else "En pause"
                    )
                }
            } else if (!uiState.isLoading) {
                OutlinedButton(
                    onClick = onRetry,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Réessayer la sonde")
                }
            }
        }
    }
}

@Composable
private fun HardwareMetaChip(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelSmall, color = AfroTextMuted)
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.SemiBold,
            fontSize = 12.sp,
            color = AfroTextInk
        )
    }
}

@Composable
private fun CpuLoadGraphCard(
    currentCpu: Int,
    cpuHistory: List<Int>,
    cpuCount: Int,
    cpuFreqMhz: Int,
    isLive: Boolean,
    reachable: Boolean
) {
    val peak = cpuHistory.maxOrNull() ?: currentCpu
    val avg = if (cpuHistory.isNotEmpty()) cpuHistory.average().toInt() else currentCpu
    val lineColor = when {
        currentCpu >= 85 -> AfroError
        currentCpu >= 60 -> AfroGoldDark
        else -> AfroGreenPrimary
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier.fillMaxWidth().testTag("card_cpu_graph")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Speed, contentDescription = null, tint = lineColor, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Charge CPU en temps réel", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
                    val specText = if (cpuFreqMhz > 0) "$cpuCount cœur(s) · $cpuFreqMhz MHz" else "$cpuCount cœur(s)"
                    Text(specText, style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                }
                Text(
                    text = if (reachable) "$currentCpu%" else "—",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 24.sp,
                    color = if (reachable) lineColor else AfroTextMuted
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Real-time Canvas Area Graph (0..100%)
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(130.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AfroBackground)
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                if (cpuHistory.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text(
                            text = if (reachable) "Collecte des points CPU…" else "En attente de télémétrie CPU",
                            style = MaterialTheme.typography.labelMedium,
                            color = AfroTextMuted
                        )
                    }
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                        // Horizontal reference gridlines (25%, 50%, 75%)
                        listOf(0.25f, 0.5f, 0.75f).forEach { ratio ->
                            val y = h * (1f - ratio)
                            drawLine(
                                color = Color(0xFFC8D6CF),
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1.5f,
                                pathEffect = dash
                            )
                        }

                        val samples = if (cpuHistory.size == 1) listOf(cpuHistory[0], cpuHistory[0]) else cpuHistory
                        val stepX = w / (samples.size - 1).coerceAtLeast(1)
                        val linePath = Path()
                        val fillPath = Path()

                        samples.forEachIndexed { idx, value ->
                            val x = idx * stepX
                            val y = h - (value.coerceIn(0, 100) / 100f) * h
                            if (idx == 0) {
                                linePath.moveTo(x, y)
                                fillPath.moveTo(x, h)
                                fillPath.lineTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                fillPath.lineTo(x, y)
                            }
                        }
                        fillPath.lineTo(w, h)
                        fillPath.close()

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(lineColor.copy(alpha = 0.28f), lineColor.copy(alpha = 0.02f))
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = lineColor,
                            style = Stroke(width = 4.5f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )

                        val lastVal = samples.last().coerceIn(0, 100)
                        val lastY = h - (lastVal / 100f) * h
                        drawCircle(color = lineColor.copy(alpha = 0.25f), radius = 12f, center = Offset(w, lastY))
                        drawCircle(color = lineColor, radius = 6f, center = Offset(w, lastY))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Moy: $avg%  ·  Pic: $peak%",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AfroTextMuted
                )
                Text(
                    text = if (isLive) "Échelle 0–100% · 2s" else "En pause",
                    style = MaterialTheme.typography.labelSmall,
                    color = AfroTextMuted
                )
            }
        }
    }
}

@Composable
private fun RamMetricsCard(
    res: SystemResource,
    ramHistory: List<Int>,
    reachable: Boolean
) {
    val usedPct = res.memoryUsedPercent
    val usedLabel = formatMemoryBytes(res.memoryUsedBytes)
    val gaugeColor = when {
        usedPct >= 85 -> AfroError
        usedPct >= 65 -> AfroGoldDark
        else -> AfroInfo
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier.fillMaxWidth().testTag("card_ram_metrics")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Memory, contentDescription = null, tint = gaugeColor, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Mémoire Vive (RAM)", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // Circular Donut Ring
                Box(
                    modifier = Modifier.size(88.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val strokePx = 14f
                        val diameter = size.minDimension - strokePx
                        val topLeft = Offset((size.width - diameter) / 2f, (size.height - diameter) / 2f)
                        drawArc(
                            color = AfroOutline,
                            startAngle = -90f,
                            sweepAngle = 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(diameter, diameter),
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                        drawArc(
                            color = if (reachable) gaugeColor else AfroTextMuted.copy(alpha = 0.3f),
                            startAngle = -90f,
                            sweepAngle = (usedPct.coerceIn(0, 100) / 100f) * 360f,
                            useCenter = false,
                            topLeft = topLeft,
                            size = Size(diameter, diameter),
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )
                    }
                    Text(
                        text = if (reachable) "$usedPct%" else "—",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 18.sp,
                        color = AfroTextInk
                    )
                }

                Spacer(modifier = Modifier.width(16.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    RamBreakdownRow("Utilisée", if (reachable) usedLabel else "—", gaugeColor)
                    RamBreakdownRow("Libre", if (reachable) res.freeMemory else "—", AfroSuccess)
                    RamBreakdownRow("Totale", if (reachable) res.totalMemory else "—", AfroTextInk)

                    Spacer(modifier = Modifier.height(2.dp))
                    LinearProgressIndicator(
                        progress = { if (reachable) usedPct / 100f else 0f },
                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                        color = gaugeColor,
                        trackColor = AfroOutline
                    )
                }
            }

            if (ramHistory.size >= 2) {
                Text(
                    text = "Tendance RAM (${ramHistory.minOrNull()}% – ${ramHistory.maxOrNull()}%)",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AfroTextMuted
                )
            }
        }
    }
}

@Composable
private fun RamBreakdownRow(label: String, value: String, color: Color) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 12.sp,
            color = color
        )
    }
}

@Composable
private fun LatencyProbeHistoryCard(
    targetHost: String,
    latencyHistoryMs: List<Long>,
    openPortsSummary: String,
    isLive: Boolean
) {
    val currentMs = latencyHistoryMs.lastOrNull() ?: 0L
    val avgMs = if (latencyHistoryMs.isNotEmpty()) latencyHistoryMs.average().toLong() else 0L
    val maxMs = (latencyHistoryMs.maxOrNull() ?: 50L).coerceAtLeast(20L)
    val lineColor = when {
        currentMs >= 120L -> AfroError
        currentMs >= 50L -> AfroGoldDark
        else -> AfroGreenPrimary
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier.fillMaxWidth().testTag("card_latency_probe_graph")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Speed, contentDescription = null, tint = lineColor, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text("Latence RTT temps réel (Sonde IP / TCP)", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
                    Text(
                        text = if (openPortsSummary.isNotBlank()) openPortsSummary else targetHost,
                        style = MaterialTheme.typography.labelMedium,
                        color = AfroTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                Text(
                    text = if (currentMs > 0L) "$currentMs ms" else "—",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 22.sp,
                    color = lineColor
                )
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(120.dp)
                    .clip(RoundedCornerShape(12.dp))
                    .background(AfroBackground)
                    .padding(horizontal = 8.dp, vertical = 10.dp)
            ) {
                if (latencyHistoryMs.isEmpty()) {
                    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                        Text("Mesure de latence en cours…", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                    }
                } else {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val samples = if (latencyHistoryMs.size == 1) listOf(latencyHistoryMs[0], latencyHistoryMs[0]) else latencyHistoryMs
                        val stepX = w / (samples.size - 1).coerceAtLeast(1)
                        val scaleMax = (maxMs * 1.25f).coerceAtLeast(25f)
                        val linePath = Path()
                        val fillPath = Path()
                        samples.forEachIndexed { idx, value ->
                            val x = idx * stepX
                            val y = h - ((value.toFloat() / scaleMax).coerceIn(0.02f, 1f) * h)
                            if (idx == 0) {
                                linePath.moveTo(x, y)
                                fillPath.moveTo(x, h)
                                fillPath.lineTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                fillPath.lineTo(x, y)
                            }
                        }
                        fillPath.lineTo(w, h)
                        fillPath.close()
                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(listOf(lineColor.copy(alpha = 0.25f), lineColor.copy(alpha = 0.02f)))
                        )
                        drawPath(
                            path = linePath,
                            color = lineColor,
                            style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )
                    }
                }
            }

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("Moy: $avgMs ms · Pic: ${latencyHistoryMs.maxOrNull() ?: 0L} ms", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                Text(if (isLive) "Sonde directe · 2s" else "En pause", style = MaterialTheme.typography.labelSmall, color = AfroTextMuted)
            }
            Text(
                text = "Astuce : activez SNMP v2c (port 161, communauté 'public') sur cet équipement pour débloquer CPU, RAM et débits par interface.",
                style = MaterialTheme.typography.labelSmall,
                color = AfroTextMuted
            )
        }
    }
}

@Composable
private fun PingDiagnosticsCard(
    routerIp: String,
    suggestedGw: String,
    pingTarget: String,
    pingSourceMode: PingSourceMode,
    isPinging: Boolean,
    pingResults: List<RouterPingSample>,
    pingExecutedFrom: String,
    onTargetChange: (String) -> Unit,
    onModeChange: (PingSourceMode) -> Unit,
    onRunPing: () -> Unit
) {
    val validRtts = pingResults.mapNotNull { it.timeMs }
    val minRtt = validRtts.minOrNull()
    val avgRtt = if (validRtts.isNotEmpty()) validRtts.average() else null
    val maxRtt = validRtts.maxOrNull()
    val lossPct = if (pingResults.isNotEmpty()) {
        (((pingResults.size - validRtts.size).toDouble() / pingResults.size) * 100).toInt()
    } else 0

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier.fillMaxWidth().testTag("card_ping_diagnostics")
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.NetworkCheck, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(22.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Diagnostics Ping & Latence", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
            }

            // Preset target chips
            val presets = buildList {
                if (suggestedGw.isNotBlank()) add("Passerelle ($suggestedGw)" to suggestedGw)
                if (routerIp.isNotBlank() && routerIp.trim() != suggestedGw) add("Routeur ($routerIp)" to routerIp.trim())
                add("Google DNS (8.8.8.8)" to "8.8.8.8")
                add("Cloudflare (1.1.1.1)" to "1.1.1.1")
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                presets.forEach { (label, ip) ->
                    FilterChip(
                        selected = pingTarget.trim() == ip,
                        onClick = { onTargetChange(ip) },
                        label = { Text(label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroGreenContainer,
                            selectedLabelColor = AfroGreenPrimary
                        )
                    )
                }
            }

            OutlinedTextField(
                value = pingTarget,
                onValueChange = onTargetChange,
                label = { Text("Cible IP ou nom d'hôte", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 14.sp),
                modifier = Modifier.fillMaxWidth().testTag("input_diag_ping_target")
            )

            // Source mode selector
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                PingSourceMode.entries.forEach { mode ->
                    val enabled = mode == PingSourceMode.DEVICE || routerIp.isNotBlank()
                    FilterChip(
                        selected = pingSourceMode == mode,
                        enabled = enabled,
                        onClick = { onModeChange(mode) },
                        label = { Text(mode.label, style = MaterialTheme.typography.labelMedium) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroInfoContainer,
                            selectedLabelColor = AfroInfo
                        )
                    )
                }
            }

            Button(
                onClick = onRunPing,
                enabled = !isPinging && pingTarget.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_run_diag_ping")
            ) {
                if (isPinging) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Sondage en cours (4 paquets)…")
                } else {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Lancer le diagnostic Ping (4x)")
                }
            }

            if (pingExecutedFrom.isNotEmpty()) {
                Text(
                    text = pingExecutedFrom,
                    style = MaterialTheme.typography.labelMedium,
                    color = AfroTextMuted
                )
            }

            if (pingResults.isNotEmpty()) {
                // Min / Avg / Max / Loss Summary Bar
                Surface(
                    color = AfroBackground,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        PingStatColumn("Min", formatMs(minRtt))
                        PingStatColumn("Moy", formatMs(avgRtt))
                        PingStatColumn("Max", formatMs(maxRtt))
                        PingStatColumn("Perte", "$lossPct%", isAlert = lossPct > 0)
                    }
                }

                // Individual sequence rows
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    pingResults.forEach { sample ->
                        val ok = sample.timeMs != null
                        val (badgeBg, badgeFg) = when {
                            !ok -> AfroErrorContainer to AfroError
                            sample.timeMs!! < 15.0 -> AfroSuccessContainer to AfroSuccess
                            sample.timeMs < 60.0 -> AfroWarningBg to AfroWarningText
                            else -> AfroErrorContainer to AfroError
                        }
                        Surface(
                            color = AfroBackground,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                    contentDescription = null,
                                    tint = if (ok) AfroSuccess else AfroError,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "#${sample.seq + 1} · ${sample.host}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = AfroTextInk,
                                    modifier = Modifier.weight(1f)
                                )
                                if (sample.ttl > 0) {
                                    Text(
                                        text = "TTL ${sample.ttl}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = AfroTextMuted
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                }
                                Surface(color = badgeBg, shape = RoundedCornerShape(6.dp)) {
                                    Text(
                                        text = if (ok) formatMs(sample.timeMs) else sample.status.ifEmpty { "Timeout" },
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 11.sp,
                                        color = badgeFg,
                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PingStatColumn(label: String, value: String, isAlert: Boolean = false) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = AfroTextMuted)
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 13.sp,
            color = if (isAlert) AfroError else AfroTextInk
        )
    }
}

private fun formatMs(ms: Double?): String {
    if (ms == null) return "—"
    return when {
        ms < 1.0 -> String.format(Locale.ROOT, "%.2f ms", ms)
        ms < 10.0 -> String.format(Locale.ROOT, "%.1f ms", ms)
        else -> String.format(Locale.ROOT, "%.0f ms", ms)
    }
}

private fun formatMemoryBytes(bytes: Long): String {
    return when {
        bytes >= 1_000_000_000L -> String.format(Locale.ROOT, "%.2f Go", bytes / 1_000_000_000.0)
        bytes >= 1_000_000L -> String.format(Locale.ROOT, "%.1f Mo", bytes / 1_000_000.0)
        bytes >= 1_000L -> String.format(Locale.ROOT, "%.1f Ko", bytes / 1_000.0)
        else -> "$bytes o"
    }
}
