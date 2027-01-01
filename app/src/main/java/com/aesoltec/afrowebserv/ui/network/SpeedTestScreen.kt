package com.aesoltec.afrowebserv.ui.network

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NetworkPing
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.SpeedTestDirection
import com.aesoltec.afrowebserv.data.network.SpeedTestEngine
import com.aesoltec.afrowebserv.data.network.SpeedTestLogStore
import com.aesoltec.afrowebserv.data.network.SpeedTestPhase
import com.aesoltec.afrowebserv.data.network.SpeedTestPreset
import com.aesoltec.afrowebserv.data.network.SpeedTestProgress
import com.aesoltec.afrowebserv.data.network.SpeedTestRecord
import com.aesoltec.afrowebserv.data.network.ThroughputSample
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDeep
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import com.aesoltec.afrowebserv.data.telemetry.FieldLogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SpeedTestScreen(
    initialHost: String = "",
    onNavigateBack: () -> Unit,
    onExportCsv: (csv: String, filename: String) -> Unit = { _, _ -> },
    onExportJson: (json: String, filename: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val repo = remember { MikhmonRepository(context) }
    val sites = remember { repo.getSites() }
    val selectedSite = remember {
        sites.firstOrNull { it.id == repo.getSelectedSiteId() && it.ip.isNotBlank() }
            ?: sites.firstOrNull { it.ip.isNotBlank() }
    }
    var deviceIpInfo by remember { mutableStateOf(NetsUtil.getDeviceIpInfo()) }
    val dynamicGateway = remember(initialHost, selectedSite, deviceIpInfo) {
        initialHost.trim()
            .ifBlank { selectedSite?.ip.orEmpty() }
            .ifBlank { deviceIpInfo?.gatewayIp.orEmpty() }
    }

    var activePreset by remember {
        mutableStateOf(
            if (initialHost.isNotBlank()) SpeedTestPreset.LAN_GATEWAY
            else SpeedTestPreset.CLOUDFLARE_CDN
        )
    }
    var customHost by remember(dynamicGateway) { mutableStateOf(dynamicGateway) }
    var customDownUrl by remember { mutableStateOf("") }
    var customUpUrl by remember { mutableStateOf("") }
    var lanMeasureHttpToo by remember { mutableStateOf(false) }

    // MikroTik RouterOS API / BTest options
    val validSites = remember(sites) { sites.filter { it.ip.isNotBlank() } }
    var selectedMtSiteId by remember(selectedSite) { mutableStateOf(selectedSite?.id.orEmpty()) }
    val activeMtSite = remember(selectedMtSiteId, validSites) {
        validSites.firstOrNull { it.id == selectedMtSiteId } ?: validSites.firstOrNull()
    }
    var mtBtestTargetIp by remember(activeMtSite) {
        val otherSiteIp = validSites.firstOrNull { it.id != activeMtSite?.id }?.ip
        mutableStateOf(otherSiteIp ?: activeMtSite?.ip.orEmpty())
    }
    var mtProtocol by remember { mutableStateOf("tcp") }
    var mtDirection by remember { mutableStateOf("both") }
    var mtDurationSec by remember { mutableStateOf(8) }
    var mtBtestUser by remember { mutableStateOf("") }
    var mtBtestPass by remember { mutableStateOf("") }
    var mtIncludeThroughput by remember { mutableStateOf(true) }

    var progressState by remember {
        mutableStateOf(SpeedTestProgress(phase = SpeedTestPhase.IDLE, progressFraction = 0f))
    }
    var isRunning by remember { mutableStateOf(false) }
    var testJob by remember { mutableStateOf<Job?>(null) }

    var logs by remember { mutableStateOf(SpeedTestLogStore.loadRecords(context)) }
    var inspectedRecord by remember { mutableStateOf<SpeedTestRecord?>(null) }

    DisposableEffect(Unit) {
        onDispose { testJob?.cancel() }
    }

    fun startTest() {
        deviceIpInfo = NetsUtil.getDeviceIpInfo()
        val info = deviceIpInfo
        val connLabel = info?.connectionType ?: "Hors ligne"
        val ipLabel = info?.ip ?: ""

        if (activePreset == SpeedTestPreset.MIKROTIK_ROUTER) {
            val mtSite = activeMtSite
            if (mtSite == null) {
                Toast.makeText(
                    context,
                    "Ajoutez d'abord un routeur MikroTik dans le tableau de bord.",
                    Toast.LENGTH_SHORT
                ).show()
                return
            }
            inspectedRecord = null
            testJob?.cancel()
            isRunning = true
            progressState = SpeedTestProgress(
                phase = SpeedTestPhase.LATENCY,
                progressFraction = 0.02f,
                statusDetail = "Connexion au routeur ${mtSite.name} (${mtSite.ip})…"
            )
            testJob = scope.launch {
                SpeedTestEngine.runMikroTikBenchmarkFlow(
                    site = mtSite,
                    btestTargetIp = mtBtestTargetIp.trim().ifBlank { mtSite.ip },
                    protocol = mtProtocol,
                    direction = mtDirection,
                    durationSec = mtDurationSec,
                    btestUser = mtBtestUser,
                    btestPass = mtBtestPass,
                    includeThroughput = mtIncludeThroughput,
                    connectionType = connLabel,
                    deviceIp = ipLabel
                ).catch { err ->
                    isRunning = false
                    progressState = progressState.copy(
                        phase = SpeedTestPhase.ERROR,
                        errorMessage = err.message ?: "Erreur pendant le benchmark MikroTik"
                    )
                }.collect { event ->
                    progressState = event
                    if (event.phase == SpeedTestPhase.COMPLETED) {
                        isRunning = false
                        event.completedRecord?.let { rec ->
                            logs = SpeedTestLogStore.saveRecord(context, rec)
                            scope.launch(Dispatchers.IO) {
                                FieldLogRepository.getInstance(context).logSpeedTest(
                                    siteId = mtSite.id,
                                    siteName = mtSite.name,
                                    targetLabel = rec.targetLabel,
                                    downloadMbps = rec.downloadMbps,
                                    uploadMbps = rec.uploadMbps,
                                    pingAvgMs = rec.pingAvgMs,
                                    jitterMs = rec.jitterMs,
                                    packetLossPct = rec.packetLossPct,
                                    connectionType = rec.connectionType
                                )
                            }
                        }
                    } else if (event.phase == SpeedTestPhase.ERROR) {
                        isRunning = false
                    }
                }
            }
            return
        }

        val (targetLabel, host, port, downUrl, upUrl, withThroughput) = when (activePreset) {
            SpeedTestPreset.CLOUDFLARE_CDN -> ConfigSpec(
                label = "Cloudflare CDN",
                host = "1.1.1.1",
                port = 443,
                downUrl = "https://speed.cloudflare.com/__down?bytes=15000000",
                upUrl = "https://speed.cloudflare.com/__up",
                includeThroughput = true
            )
            SpeedTestPreset.FAST_NETFLIX -> ConfigSpec(
                label = "Fast.com (Netflix OCA)",
                host = "fast.com",
                port = 443,
                downUrl = "fast.com",
                upUrl = "https://speed.cloudflare.com/__up",
                includeThroughput = true
            )
            SpeedTestPreset.OVH_BACKUP -> ConfigSpec(
                label = "OVH Proof EU",
                host = "8.8.8.8",
                port = 443,
                downUrl = "https://proof.ovh.net/files/10Mb.dat",
                upUrl = "https://speed.cloudflare.com/__up",
                includeThroughput = true
            )
            SpeedTestPreset.LAN_GATEWAY -> {
                val lanTarget = customHost.trim().ifBlank { dynamicGateway }
                ConfigSpec(
                    label = "Routeur / Passerelle ($lanTarget)",
                    host = lanTarget,
                    port = 80,
                    downUrl = if (lanMeasureHttpToo && customDownUrl.isNotBlank()) customDownUrl.trim() else "",
                    upUrl = if (lanMeasureHttpToo && customUpUrl.isNotBlank()) customUpUrl.trim() else "",
                    includeThroughput = lanMeasureHttpToo && customDownUrl.isNotBlank()
                )
            }
            SpeedTestPreset.CUSTOM -> {
                val h = customHost.trim()
                val rawDown = customDownUrl.trim()
                val rawUp = customUpUrl.trim()
                ConfigSpec(
                    label = "Cible ($h)",
                    host = h,
                    port = 80,
                    downUrl = rawDown,
                    upUrl = rawUp,
                    includeThroughput = rawDown.isNotBlank() || rawUp.isNotBlank()
                )
            }
            SpeedTestPreset.MIKROTIK_ROUTER -> error("Handled above")
        }

        if (host.isBlank()) {
            Toast.makeText(
                context,
                "Saisissez une IP ou un hôte cible pour lancer le test.",
                Toast.LENGTH_SHORT
            ).show()
            return
        }

        inspectedRecord = null
        testJob?.cancel()
        isRunning = true
        progressState = SpeedTestProgress(
            phase = SpeedTestPhase.LATENCY,
            progressFraction = 0.02f,
            statusDetail = "Initialisation vers $host…"
        )

        testJob = scope.launch {
            SpeedTestEngine.runSpeedTestFlow(
                targetLabel = targetLabel,
                pingHost = host,
                pingPort = port,
                downloadUrl = downUrl,
                uploadUrl = upUrl,
                connectionType = connLabel,
                deviceIp = ipLabel,
                includeThroughput = withThroughput
            ).catch { err ->
                isRunning = false
                progressState = progressState.copy(
                    phase = SpeedTestPhase.ERROR,
                    errorMessage = err.message ?: "Erreur pendant le test"
                )
            }.collect { event ->
                progressState = event
                if (event.phase == SpeedTestPhase.COMPLETED) {
                    isRunning = false
                    event.completedRecord?.let { rec ->
                        logs = SpeedTestLogStore.saveRecord(context, rec)
                        scope.launch(Dispatchers.IO) {
                            FieldLogRepository.getInstance(context).logSpeedTest(
                                siteId = selectedSite?.id.orEmpty(),
                                siteName = selectedSite?.name ?: rec.connectionType,
                                targetLabel = rec.targetLabel,
                                downloadMbps = rec.downloadMbps,
                                uploadMbps = rec.uploadMbps,
                                pingAvgMs = rec.pingAvgMs,
                                jitterMs = rec.jitterMs,
                                packetLossPct = rec.packetLossPct,
                                connectionType = rec.connectionType
                            )
                        }
                    }
                } else if (event.phase == SpeedTestPhase.ERROR) {
                    isRunning = false
                }
            }
        }
    }

    val displayedSamples: List<ThroughputSample> =
        inspectedRecord?.samples ?: progressState.samples
    val displayedDown = inspectedRecord?.downloadMbps ?: progressState.downloadMbps
    val displayedUp = inspectedRecord?.uploadMbps ?: progressState.uploadMbps
    val displayedPeakDown = inspectedRecord?.peakDownloadMbps ?: progressState.peakDownloadMbps
    val displayedPeakUp = inspectedRecord?.peakUploadMbps ?: progressState.peakUploadMbps
    val displayedPingAvg = inspectedRecord?.pingAvgMs ?: progressState.pingAvgMs
    val displayedPingMin = inspectedRecord?.pingMinMs ?: progressState.pingMinMs
    val displayedJitter = inspectedRecord?.jitterMs ?: progressState.jitterMs
    val displayedLoss = inspectedRecord?.packetLossPct ?: progressState.packetLossPct
    val displayedNote = inspectedRecord?.note ?: progressState.completedRecord?.note.orEmpty()

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Test de Débit & Jitter",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = deviceIpInfo?.let {
                                "${it.connectionType} · ${it.ip}" +
                                    (it.gatewayIp?.let { gw -> " · GW $gw" } ?: "")
                            } ?: "Aucune interface active détectée",
                            color = Color.White.copy(alpha = 0.85f),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            if (logs.isEmpty()) {
                                Toast.makeText(context, "Aucun test enregistré à exporter", Toast.LENGTH_SHORT).show()
                            } else {
                                onExportCsv(
                                    SpeedTestLogStore.exportCsv(logs),
                                    "tests-debit-jitter.csv"
                                )
                            }
                        },
                        modifier = Modifier.testTag("btn_speedtest_export_csv")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Exporter logs en CSV", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            if (logs.isEmpty()) {
                                Toast.makeText(context, "Aucun test enregistré à exporter", Toast.LENGTH_SHORT).show()
                            } else {
                                onExportJson(
                                    SpeedTestLogStore.exportJson(logs),
                                    "tests-debit-jitter.json"
                                )
                            }
                        },
                        modifier = Modifier.testTag("btn_speedtest_export_json")
                    ) {
                        Icon(Icons.Default.Code, contentDescription = "Exporter logs en JSON", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("speed_test_screen")
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Target Selection Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(
                            text = "Cible du diagnostic",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = AfroTextInk
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SpeedTestPreset.entries.forEach { preset ->
                                val selected = activePreset == preset
                                FilterChip(
                                    selected = selected,
                                    enabled = !isRunning,
                                    onClick = { activePreset = preset },
                                    label = { Text(preset.label, fontSize = 12.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AfroGreenContainer,
                                        selectedLabelColor = AfroGreenDark
                                    ),
                                    modifier = Modifier.testTag("chip_speed_preset_${preset.name.lowercase(Locale.ROOT)}")
                                )
                            }
                        }
                        Text(
                            text = activePreset.subtitle,
                            fontSize = 11.sp,
                            color = AfroTextMuted
                        )

                        AnimatedVisibility(visible = activePreset == SpeedTestPreset.MIKROTIK_ROUTER) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (validSites.isEmpty()) {
                                    Surface(
                                        color = AfroWarningBg,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = "Aucun routeur MikroTik enregistré. Ajoutez-en un sur l'Accueil pour activer /ping et /tool/bandwidth-test.",
                                            fontSize = 11.sp,
                                            color = AfroWarningText,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                } else {
                                    Text("Routeur source (API RouterOS)", fontSize = 11.sp, fontWeight = FontWeight.SemiBold, color = AfroTextMuted)
                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        validSites.forEach { s ->
                                            FilterChip(
                                                selected = activeMtSite?.id == s.id,
                                                enabled = !isRunning,
                                                onClick = { selectedMtSiteId = s.id },
                                                label = { Text("${s.name} (${s.ip})", fontSize = 11.sp) },
                                                modifier = Modifier.testTag("chip_mt_source_${s.id}")
                                            )
                                        }
                                    }
                                    OutlinedTextField(
                                        value = mtBtestTargetIp,
                                        onValueChange = { mtBtestTargetIp = it },
                                        label = { Text("IP cible / serveur BTest (ex: routeur pair ou passerelle)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        enabled = !isRunning,
                                        modifier = Modifier.fillMaxWidth().testTag("input_mt_btest_target")
                                    )
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Mesurer le débit (/tool/bandwidth-test)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk)
                                            Text("Désactivez pour ne lancer que /ping & jitter depuis le routeur", fontSize = 10.sp, color = AfroTextMuted)
                                        }
                                        Switch(
                                            checked = mtIncludeThroughput,
                                            onCheckedChange = { mtIncludeThroughput = it },
                                            enabled = !isRunning,
                                            modifier = Modifier.testTag("switch_mt_btest_enabled")
                                        )
                                    }
                                    if (mtIncludeThroughput) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            listOf("tcp" to "TCP", "udp" to "UDP").forEach { (k, lbl) ->
                                                FilterChip(
                                                    selected = mtProtocol == k,
                                                    enabled = !isRunning,
                                                    onClick = { mtProtocol = k },
                                                    label = { Text(lbl, fontSize = 11.sp) }
                                                )
                                            }
                                            listOf("both" to "Bidirectionnel", "receive" to "Rx (Down)", "transmit" to "Tx (Up)").forEach { (k, lbl) ->
                                                FilterChip(
                                                    selected = mtDirection == k,
                                                    enabled = !isRunning,
                                                    onClick = { mtDirection = k },
                                                    label = { Text(lbl, fontSize = 11.sp) }
                                                )
                                            }
                                            listOf(5, 8, 12).forEach { sec ->
                                                FilterChip(
                                                    selected = mtDurationSec == sec,
                                                    enabled = !isRunning,
                                                    onClick = { mtDurationSec = sec },
                                                    label = { Text("${sec}s", fontSize = 11.sp) }
                                                )
                                            }
                                        }
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                                        ) {
                                            OutlinedTextField(
                                                value = mtBtestUser,
                                                onValueChange = { mtBtestUser = it },
                                                label = { Text("User BTest (opt.)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                singleLine = true,
                                                enabled = !isRunning,
                                                modifier = Modifier.weight(1f)
                                            )
                                            OutlinedTextField(
                                                value = mtBtestPass,
                                                onValueChange = { mtBtestPass = it },
                                                label = { Text("Mot de passe (opt.)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                singleLine = true,
                                                enabled = !isRunning,
                                                modifier = Modifier.weight(1f)
                                            )
                                        }
                                        Text(
                                            text = "Prérequis cible : /tool bandwidth-server set enabled=yes authenticate=no (ou identifiants BTest).",
                                            fontSize = 10.sp,
                                            color = AfroTextMuted
                                        )
                                    }
                                }
                            }
                        }

                        AnimatedVisibility(
                            visible = activePreset == SpeedTestPreset.LAN_GATEWAY || activePreset == SpeedTestPreset.CUSTOM
                        ) {
                            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = customHost,
                                    onValueChange = { customHost = it },
                                    label = { Text("IP / Hôte ping & jitter", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    placeholder = { Text("IP libre (ex: passerelle ou serveur)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    singleLine = true,
                                    enabled = !isRunning,
                                    modifier = Modifier.fillMaxWidth().testTag("input_speedtest_host")
                                )
                                if (activePreset == SpeedTestPreset.LAN_GATEWAY) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("Mesurer aussi un flux HTTP local", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk)
                                            Text("Activez si un serveur de test HTTP tourne sur votre LAN", fontSize = 10.sp, color = AfroTextMuted)
                                        }
                                        Switch(
                                            checked = lanMeasureHttpToo,
                                            onCheckedChange = { lanMeasureHttpToo = it },
                                            enabled = !isRunning
                                        )
                                    }
                                }
                                if (activePreset == SpeedTestPreset.CUSTOM || (activePreset == SpeedTestPreset.LAN_GATEWAY && lanMeasureHttpToo)) {
                                    OutlinedTextField(
                                        value = customDownUrl,
                                        onValueChange = { customDownUrl = it },
                                        label = { Text("URL / Domaine Téléchargement (optionnel)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        placeholder = { Text("fast.com ou https://serveur/fichier.bin", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        enabled = !isRunning,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = customUpUrl,
                                        onValueChange = { customUpUrl = it },
                                        label = { Text("URL Envoi POST HTTP (optionnel)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        placeholder = { Text("https://serveur/upload", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        enabled = !isRunning,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Hero Speedometer Gauge Card
            item {
                Card(
                    shape = RoundedCornerShape(22.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(22.dp))
                        .background(Brush.verticalGradient(listOf(AfroGreenDeep, AfroGreenPrimary)))
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(18.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = Color.White.copy(alpha = 0.18f),
                                shape = RoundedCornerShape(20.dp)
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                ) {
                                    Icon(Icons.Default.Speed, contentDescription = null, tint = Color.White, modifier = Modifier.size(14.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = progressState.phase.label,
                                        color = Color.White,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                            if (progressState.bytesTransferred > 0L) {
                                Text(
                                    text = String.format(
                                        Locale.ROOT,
                                        "%.1f Mo transférés",
                                        progressState.bytesTransferred / (1024.0 * 1024.0)
                                    ),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = Color.White.copy(alpha = 0.85f)
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        val gaugeMbps = when (progressState.phase) {
                            SpeedTestPhase.DOWNLOAD, SpeedTestPhase.UPLOAD -> progressState.currentMbps
                            SpeedTestPhase.COMPLETED -> displayedDown.takeIf { it > 0 } ?: displayedUp
                            else -> 0.0
                        }
                        SpeedometerArcGauge(
                            mbps = gaugeMbps,
                            phase = progressState.phase,
                            pingAvgMs = displayedPingAvg
                        )

                        if (progressState.statusDetail.isNotBlank()) {
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = progressState.statusDetail,
                                fontSize = 12.sp,
                                color = Color.White.copy(alpha = 0.9f),
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }

                        if (progressState.errorMessage != null) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Surface(color = AfroErrorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(
                                    text = progressState.errorMessage ?: "",
                                    color = AfroError,
                                    fontSize = 12.sp,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        if (isRunning) {
                            Spacer(modifier = Modifier.height(10.dp))
                            LinearProgressIndicator(
                                progress = { progressState.progressFraction.coerceIn(0f, 1f) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(6.dp)
                                    .clip(RoundedCornerShape(3.dp)),
                                color = Color(0xFF8CFFBE),
                                trackColor = Color.White.copy(alpha = 0.22f)
                            )
                        }

                        Spacer(modifier = Modifier.height(14.dp))

                        Button(
                            onClick = {
                                if (isRunning) {
                                    testJob?.cancel()
                                    isRunning = false
                                    progressState = progressState.copy(
                                        phase = SpeedTestPhase.IDLE,
                                        statusDetail = "Test interrompu"
                                    )
                                } else {
                                    startTest()
                                }
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = if (isRunning) AfroError else Color.White,
                                contentColor = if (isRunning) Color.White else AfroGreenPrimary
                            ),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_speedtest_start")
                        ) {
                            Icon(
                                imageVector = if (isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                contentDescription = null,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = if (isRunning) "Arrêter le test" else "Lancer le test complet",
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp
                            )
                        }
                    }
                }
            }

            // 3. KPI Grid (Ping, Jitter, Packet Loss, Download, Upload)
            item {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SpeedKpiTile(
                            title = "Ping Moy.",
                            value = displayedPingAvg?.let { formatMs(it) } ?: "—",
                            caption = displayedPingMin?.let { "Min ${formatMs(it)}" } ?: "Latence RTT",
                            accent = pingColor(displayedPingAvg),
                            modifier = Modifier.weight(1f)
                        )
                        SpeedKpiTile(
                            title = "Jitter (RFC)",
                            value = displayedJitter?.let { formatMs(it) } ?: "—",
                            caption = jitterQualityLabel(displayedJitter),
                            accent = jitterColor(displayedJitter),
                            modifier = Modifier.weight(1f)
                        )
                        SpeedKpiTile(
                            title = "Pertes",
                            value = if (displayedPingAvg != null || progressState.latencyProbesMs.isNotEmpty()) {
                                String.format(Locale.ROOT, "%.0f%%", displayedLoss)
                            } else "—",
                            caption = if (displayedLoss > 0.0) "Instable" else "Stabilité",
                            accent = if (displayedLoss > 0.0) AfroError else AfroSuccess,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SpeedKpiTile(
                            title = "Download",
                            value = formatMbps(displayedDown),
                            caption = if (displayedPeakDown > 0) "Pic ${formatMbps(displayedPeakDown)}" else "Réception",
                            accent = AfroGreenPrimary,
                            icon = Icons.Default.ArrowDownward,
                            modifier = Modifier.weight(1f)
                        )
                        SpeedKpiTile(
                            title = "Upload",
                            value = formatMbps(displayedUp),
                            caption = if (displayedPeakUp > 0) "Pic ${formatMbps(displayedPeakUp)}" else "Envoi",
                            accent = AfroGoldDark,
                            icon = Icons.Default.ArrowUpward,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (displayedNote.isNotBlank()) {
                        Surface(
                            color = AfroWarningBg,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AfroWarningText.copy(alpha = 0.25f)),
                            modifier = Modifier.fillMaxWidth().testTag("speedtest_note_pill")
                        ) {
                            Text(
                                text = displayedNote,
                                fontSize = 11.sp,
                                color = AfroWarningText,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                            )
                        }
                    }
                }
            }

            // 4. Latency Probe Micro-Burst Bars
            if (progressState.latencyProbesMs.isNotEmpty()) {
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
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.NetworkPing, contentDescription = null, tint = AfroInfo, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    val expectedProbes = if (activePreset == SpeedTestPreset.MIKROTIK_ROUTER) 8 else 16
                                    Text("Sondes Latence & Jitter (${progressState.latencyProbesMs.size}/$expectedProbes)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk)
                                }
                                Text(
                                    text = displayedJitter?.let { "Δ ${formatMs(it)}" } ?: "",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = jitterColor(displayedJitter)
                                )
                            }
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(38.dp),
                                horizontalArrangement = Arrangement.spacedBy(4.dp),
                                verticalAlignment = Alignment.Bottom
                            ) {
                                val maxProbe = progressState.latencyProbesMs.filterNotNull().maxOrNull()?.coerceAtLeast(25.0) ?: 50.0
                                progressState.latencyProbesMs.forEach { probe ->
                                    val barFrac = if (probe == null) 1f else ((probe / maxProbe).toFloat().coerceIn(0.18f, 1f))
                                    val barColor = if (probe == null) AfroError else pingColor(probe)
                                    Box(
                                        modifier = Modifier
                                            .weight(1f)
                                            .height((34.dp * barFrac).coerceAtLeast(6.dp))
                                            .clip(RoundedCornerShape(topStart = 3.dp, topEnd = 3.dp))
                                            .background(barColor)
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 5. Real-Time Throughput Graph Card
            item {
                ThroughputGraphCard(
                    samples = displayedSamples,
                    inspectedRecord = inspectedRecord,
                    onClearInspection = { inspectedRecord = null },
                    onExportCurveCsv = { rec ->
                        onExportCsv(
                            SpeedTestLogStore.exportRunCurveCsv(rec),
                            "courbe-debit-${rec.id}.csv"
                        )
                    }
                )
            }

            // 6. Historical Logs Section
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.History, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = "Historique enregistré (${logs.size})",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = AfroTextInk
                        )
                    }
                    if (logs.isNotEmpty()) {
                        TextButton(onClick = {
                            SpeedTestLogStore.clearAll(context)
                            logs = emptyList()
                            inspectedRecord = null
                        }) {
                            Text("Vider", color = AfroError, fontSize = 12.sp)
                        }
                    }
                }
            }

            if (logs.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxWidth().padding(24.dp)
                        ) {
                            Icon(Icons.Default.GraphicEq, contentDescription = null, tint = AfroTextMuted, modifier = Modifier.size(30.dp))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Aucun test journalisé pour l'instant",
                                fontWeight = FontWeight.SemiBold,
                                color = AfroTextInk
                            )
                            Text(
                                text = "Chaque test enregistre la latence, le jitter, la courbe de débit et s'exporte en CSV.",
                                fontSize = 12.sp,
                                color = AfroTextMuted
                            )
                        }
                    }
                }
            } else {
                items(logs, key = { it.id }) { rec ->
                    val isSelected = inspectedRecord?.id == rec.id
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (isSelected) AfroGreenContainer.copy(alpha = 0.45f) else Color.White
                        ),
                        border = BorderStroke(
                            width = if (isSelected) 1.5.dp else 1.dp,
                            color = if (isSelected) AfroGreenPrimary else AfroOutline
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable {
                                inspectedRecord = if (isSelected) null else rec
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    Text(
                                        text = rec.targetLabel,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = AfroTextInk,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                        modifier = Modifier.weight(1f, fill = false)
                                    )
                                    Surface(color = AfroInfoContainer, shape = RoundedCornerShape(6.dp)) {
                                        Text(
                                            text = rec.connectionType,
                                            fontSize = 9.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AfroInfo,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }
                                Text(
                                    text = "${rec.formattedTime()} · Ping ${formatMs(rec.pingAvgMs)} · Jitter ${formatMs(rec.jitterMs)} · Pertes ${String.format(Locale.ROOT, "%.0f%%", rec.packetLossPct)}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = AfroTextMuted
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                    Text(
                                        text = "↓ ${formatMbps(rec.downloadMbps)}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AfroGreenPrimary
                                    )
                                    Text(
                                        text = "↑ ${formatMbps(rec.uploadMbps)}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.Bold,
                                        color = AfroGoldDark
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    if (inspectedRecord?.id == rec.id) inspectedRecord = null
                                    logs = SpeedTestLogStore.deleteRecord(context, rec.id)
                                }
                            ) {
                                Icon(
                                    imageVector = Icons.Default.DeleteOutline,
                                    contentDescription = "Supprimer cette mesure",
                                    tint = AfroError
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class ConfigSpec(
    val label: String,
    val host: String,
    val port: Int,
    val downUrl: String,
    val upUrl: String,
    val includeThroughput: Boolean
)

@Composable
private fun SpeedometerArcGauge(
    mbps: Double,
    phase: SpeedTestPhase,
    pingAvgMs: Double?
) {
    // Non-linear scale up to ~200 Mbps so 1-20 Mbps and 50-150 Mbps both look crisp
    val normalizedTarget = if (mbps <= 0.0) 0f else (ln(1.0 + mbps) / ln(1.0 + 200.0)).toFloat().coerceIn(0f, 1f)
    val animatedFrac by animateFloatAsState(
        targetValue = normalizedTarget,
        animationSpec = tween(durationMillis = 240),
        label = "speed_gauge"
    )

    Box(
        contentAlignment = Alignment.Center,
        modifier = Modifier.size(164.dp)
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 12.dp.toPx()
            val pad = stroke / 2f
            val arcSize = Size(size.width - stroke, size.height - stroke)

            drawArc(
                color = Color.White.copy(alpha = 0.2f),
                startAngle = 145f,
                sweepAngle = 250f,
                useCenter = false,
                topLeft = Offset(pad, pad),
                size = arcSize,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            val arcColor = when (phase) {
                SpeedTestPhase.UPLOAD -> Color(0xFFFFD54F)
                else -> Color(0xFF8CFFBE)
            }
            if (animatedFrac > 0.01f) {
                drawArc(
                    color = arcColor,
                    startAngle = 145f,
                    sweepAngle = 250f * animatedFrac,
                    useCenter = false,
                    topLeft = Offset(pad, pad),
                    size = arcSize,
                    style = Stroke(width = stroke, cap = StrokeCap.Round)
                )
            }

            // Indicator dot along arc
            val angleDeg = 145f + 250f * animatedFrac
            val rad = angleDeg * (PI / 180.0)
            val radius = (size.width - stroke) / 2f
            val cx = size.width / 2f + (radius * cos(rad)).toFloat()
            val cy = size.height / 2f + (radius * sin(rad)).toFloat()
            drawCircle(color = Color.White, radius = 6.dp.toPx(), center = Offset(cx, cy))
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (phase == SpeedTestPhase.LATENCY && pingAvgMs != null) {
                Text(
                    text = formatLatencyNum(pingAvgMs),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 28.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text("ms RTT", fontSize = 11.sp, color = Color.White.copy(alpha = 0.8f))
            } else {
                Text(
                    text = if (mbps <= 0.0) "0.0" else String.format(Locale.ROOT, "%.1f", mbps),
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 30.sp,
                    fontWeight = FontWeight.Bold,
                    color = Color.White
                )
                Text("Mbps", fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
            }
        }
    }
}

@Composable
private fun ThroughputGraphCard(
    samples: List<ThroughputSample>,
    inspectedRecord: SpeedTestRecord?,
    onClearInspection: () -> Unit,
    onExportCurveCsv: (SpeedTestRecord) -> Unit
) {
    val downSamples = samples.filter { it.direction == SpeedTestDirection.DOWNLOAD }
    val upSamples = samples.filter { it.direction == SpeedTestDirection.UPLOAD }
    val maxY = (samples.maxOfOrNull { it.mbps } ?: 10.0).coerceAtLeast(5.0) * 1.15

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("throughput_graph_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Graphe de Débit Temps Réel (Mbps)",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = AfroTextInk
                    )
                    if (inspectedRecord != null) {
                        Text(
                            text = "Archive : ${inspectedRecord.targetLabel} (${inspectedRecord.formattedTime()})",
                            fontSize = 10.sp,
                            color = AfroInfo
                        )
                    }
                }
                if (inspectedRecord != null) {
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        IconButton(onClick = { onExportCurveCsv(inspectedRecord) }) {
                            Icon(Icons.Default.Download, contentDescription = "Exporter la courbe CSV", tint = AfroGreenPrimary)
                        }
                        IconButton(onClick = onClearInspection) {
                            Icon(Icons.Default.Close, contentDescription = "Revenir au direct", tint = AfroTextMuted)
                        }
                    }
                }
            }

            // Legend
            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                LegendBadge(color = AfroGreenPrimary, label = "Download (${downSamples.size} pts)")
                LegendBadge(color = AfroGoldDark, label = "Upload (${upSamples.size} pts)")
                Spacer(modifier = Modifier.weight(1f))
                Text(
                    text = "Échelle 0–${String.format(Locale.ROOT, "%.0f", maxY)} Mbps",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 9.sp,
                    color = AfroTextMuted
                )
            }

            if (samples.isEmpty()) {
                Box(
                    contentAlignment = Alignment.Center,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(145.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AfroBackground)
                ) {
                    Text(
                        text = "La courbe de débit Download / Upload s'affichera ici pendant la mesure.",
                        fontSize = 12.sp,
                        color = AfroTextMuted,
                        modifier = Modifier.padding(16.dp)
                    )
                }
            } else {
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(160.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(AfroBackground)
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)

                    // Horizontal reference gridlines (25%, 50%, 75%)
                    listOf(0.25f, 0.5f, 0.75f).forEach { frac ->
                        val y = h * (1f - frac)
                        drawLine(
                            color = AfroOutline,
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1.dp.toPx(),
                            pathEffect = dash
                        )
                    }

                    val totalCount = samples.size.coerceAtLeast(2)
                    val stepX = w / (totalCount - 1).coerceAtLeast(1)

                    fun drawSeries(seriesIndices: List<Int>, lineColor: Color) {
                        if (seriesIndices.isEmpty()) return
                        val path = Path()
                        val fill = Path()
                        seriesIndices.forEachIndexed { pos, sampleIdx ->
                            val s = samples[sampleIdx]
                            val x = sampleIdx * stepX
                            val y = h - ((s.mbps / maxY).toFloat().coerceIn(0f, 1f) * (h - 4f)) - 2f
                            if (pos == 0) {
                                path.moveTo(x, y)
                                fill.moveTo(x, h)
                                fill.lineTo(x, y)
                            } else {
                                path.lineTo(x, y)
                                fill.lineTo(x, y)
                            }
                            if (pos == seriesIndices.lastIndex) {
                                fill.lineTo(x, h)
                                fill.close()
                            }
                        }
                        drawPath(
                            path = fill,
                            brush = Brush.verticalGradient(
                                colors = listOf(lineColor.copy(alpha = 0.28f), Color.Transparent)
                            )
                        )
                        drawPath(
                            path = path,
                            color = lineColor,
                            style = Stroke(width = 2.6.dp.toPx(), cap = StrokeCap.Round)
                        )
                    }

                    val downIdx = samples.indices.filter { samples[it].direction == SpeedTestDirection.DOWNLOAD }
                    val upIdx = samples.indices.filter { samples[it].direction == SpeedTestDirection.UPLOAD }
                    drawSeries(downIdx, AfroGreenPrimary)
                    drawSeries(upIdx, AfroGoldDark)
                }
            }
        }
    }
}

@Composable
private fun LegendBadge(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
        Text(text = label, fontSize = 10.sp, color = AfroTextMuted)
    }
}

@Composable
private fun SpeedKpiTile(
    title: String,
    value: String,
    caption: String,
    accent: Color,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(11.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (icon != null) {
                    Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                }
                Text(text = title, fontSize = 11.sp, color = AfroTextMuted, maxLines = 1)
            }
            Spacer(modifier = Modifier.height(3.dp))
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                color = accent,
                maxLines = 1
            )
            Text(text = caption, fontSize = 10.sp, color = AfroTextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

private fun formatMbps(mbps: Double): String =
    if (mbps <= 0.0) "—" else String.format(Locale.ROOT, "%.1f Mbps", mbps)

private fun formatMs(ms: Double): String =
    if (ms < 1.0) String.format(Locale.ROOT, "%.2f ms", ms)
    else String.format(Locale.ROOT, "%.1f ms", ms)

private fun formatLatencyNum(ms: Double): String =
    if (ms < 10.0) String.format(Locale.ROOT, "%.1f", ms)
    else String.format(Locale.ROOT, "%.0f", ms)

private fun pingColor(ms: Double?): Color = when {
    ms == null -> AfroTextInk
    ms < 25.0 -> AfroSuccess
    ms < 75.0 -> AfroGreenPrimary
    ms < 150.0 -> AfroGoldDark
    else -> AfroError
}

private fun jitterColor(ms: Double?): Color = when {
    ms == null -> AfroTextInk
    ms < 10.0 -> AfroSuccess
    ms < 30.0 -> AfroGoldDark
    else -> AfroError
}

private fun jitterQualityLabel(ms: Double?): String = when {
    ms == null -> "Variation RTT"
    ms < 5.0 -> "Excellent (VoIP/Jeu)"
    ms < 15.0 -> "Bon"
    ms < 35.0 -> "Moyen"
    else -> "Élevé / Instable"
}
