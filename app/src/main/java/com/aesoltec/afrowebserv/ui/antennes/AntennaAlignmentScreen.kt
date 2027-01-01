package com.aesoltec.afrowebserv.ui.antennes

import android.widget.Toast
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.VolumeOff
import androidx.compose.material.icons.automirrored.filled.VolumeUp
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GraphicEq
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.network.AcousticAlignmentBeeper
import com.aesoltec.afrowebserv.data.network.AlignmentLogEntry
import com.aesoltec.afrowebserv.data.network.AlignmentLogStore
import com.aesoltec.afrowebserv.data.network.AntennaAlignmentEngine
import com.aesoltec.afrowebserv.data.network.AntennaInstallationPdfGenerator
import com.aesoltec.afrowebserv.data.network.AntennaReportInput
import com.aesoltec.afrowebserv.data.network.AntennaReportSummary
import com.aesoltec.afrowebserv.data.network.PtPLinkResult
import com.aesoltec.afrowebserv.data.network.RadioLinkReading
import com.aesoltec.afrowebserv.data.network.SignalSampleSnapshot
import com.aesoltec.afrowebserv.data.network.SignalSourceMode
import androidx.compose.runtime.rememberCoroutineScope
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import com.aesoltec.afrowebserv.data.telemetry.FieldLogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette
import com.aesoltec.afrowebserv.ui.theme.ThemeController
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AntennaAlignmentScreen(
    initialSiteId: String = "",
    onNavigateBack: () -> Unit,
    onExportCsv: (csv: String, filename: String) -> Unit = { _, _ -> },
    onExportJson: (json: String, filename: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val repo = remember { MikhmonRepository(context) }
    val sites = remember { repo.getSites().filter { it.ip.isNotBlank() } }
    val beeper = remember { AcousticAlignmentBeeper() }

    var sourceMode by remember {
        mutableStateOf(
            if (sites.isNotEmpty() && initialSiteId.isNotBlank()) SignalSourceMode.MIKROTIK_RADIO else SignalSourceMode.DEVICE_WIFI
        )
    }
    var selectedSite by remember {
        mutableStateOf(
            sites.firstOrNull { it.id == initialSiteId }
                ?: sites.firstOrNull { it.id == repo.getSelectedSiteId() }
                ?: sites.firstOrNull()
        )
    }
    var snmpHost by remember {
        mutableStateOf(com.aesoltec.afrowebserv.data.network.NetsUtil.getSuggestedRouterIp().orEmpty())
    }
    var snmpCommunity by remember { mutableStateOf("public") }

    var isLive by remember { mutableStateOf(true) }
    var isScreenVisible by remember { mutableStateOf(true) }
    var isAudioEnabled by remember { mutableStateOf(false) }
    var peakChimeEnabled by remember { mutableStateOf(true) }
    var autoLogOnPeak by remember { mutableStateOf(false) }
    var targetThresholdDbm by remember { mutableIntStateOf(-58) }

    var availableStations by remember { mutableStateOf<List<RadioLinkReading>>(emptyList()) }
    var selectedStationId by remember { mutableStateOf<String?>(null) }
    var currentReading by remember { mutableStateOf<RadioLinkReading?>(null) }
    var statusError by remember { mutableStateOf<String?>(null) }

    val scope = rememberCoroutineScope()
    val fieldLogRepo = remember { FieldLogRepository.getInstance(context) }

    val signalHistory = remember { mutableStateListOf<Int>() }
    val sampleHistory = remember { mutableStateListOf<RadioSamplePoint>() }
    var peakRssiDbm by remember { mutableStateOf<Int?>(null) }

    var azimuthText by remember { mutableStateOf("") }
    var noteText by remember { mutableStateOf("") }
    var logs by remember { mutableStateOf(AlignmentLogStore.load(context)) }
    var showClearConfirm by remember { mutableStateOf(false) }
    var refreshNonce by remember { mutableIntStateOf(0) }

    // PDF installation report state
    var latestPtpResult by remember { mutableStateOf<PtPLinkResult?>(null) }
    var lockedTargetAzimuthDeg by remember { mutableStateOf<Double?>(null) }
    var showPdfReportDialog by remember { mutableStateOf(false) }
    var reportClientName by remember { mutableStateOf("") }
    var reportTechName by remember { mutableStateOf("Technicien Installateur") }
    var reportNote by remember { mutableStateOf("") }
    var isGeneratingPdf by remember { mutableStateOf(false) }

    fun buildCurrentPdfInput(): AntennaReportInput {
        val reading = currentReading
        val fallbackSite = selectedSite?.name ?: reading?.targetName ?: logs.firstOrNull()?.targetName.orEmpty()
        val effectiveAzimuth = azimuthText.trim().ifBlank {
            logs.firstOrNull()?.azimuthLabel.orEmpty()
        }
        return AntennaReportInput(
            clientOrSiteName = reportClientName.trim().ifBlank { fallbackSite },
            technicianName = reportTechName.trim().ifBlank { "Technicien Installateur" },
            equipmentLabel = reading?.targetName ?: logs.firstOrNull()?.targetName.orEmpty(),
            vendorOrSourceLabel = reading?.interfaceName?.ifBlank { reading.sourceMode.label }
                ?: logs.firstOrNull()?.sourceLabel.orEmpty(),
            targetMacOrIp = reading?.macOrBssid ?: logs.firstOrNull()?.macOrBssid.orEmpty(),
            channelInfo = reading?.channelInfo ?: logs.firstOrNull()?.rateOrFreq.orEmpty(),
            azimuthLabel = effectiveAzimuth,
            note = reportNote.trim().ifBlank { noteText.trim() },
            targetThresholdDbm = targetThresholdDbm,
            peakRssiDbm = peakRssiDbm,
            latestReading = reading,
            samples = sampleHistory.map {
                SignalSampleSnapshot(
                    rssiDbm = it.rssiDbm,
                    snrDb = it.snrDb,
                    ccqPercent = it.ccqPercent,
                    timestampMs = it.timestampMs
                )
            },
            logs = logs,
            ptpLinkResult = latestPtpResult,
            targetAzimuthDeg = lockedTargetAzimuthDeg
        )
    }

    val canExportPdf = currentReading != null || sampleHistory.isNotEmpty() || logs.isNotEmpty()

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isGeneratingPdf = true
        scope.launch {
            val result = runCatching {
                val input = buildCurrentPdfInput()
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        AntennaInstallationPdfGenerator.writePdfToStream(out, input)
                    } ?: error("Flux de sortie PDF indisponible")
                }
            }
            isGeneratingPdf = false
            showPdfReportDialog = false
            result.onSuccess {
                Toast.makeText(context, "Rapport PDF enregistré avec succès.", Toast.LENGTH_SHORT).show()
            }.onFailure { e ->
                Toast.makeText(context, "Erreur PDF : ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    fun openPdfDialog() {
        if (reportClientName.isBlank()) {
            reportClientName = selectedSite?.name ?: currentReading?.targetName ?: logs.firstOrNull()?.targetName.orEmpty()
        }
        reportNote = noteText
        showPdfReportDialog = true
    }

    fun resetSessionStats() {
        signalHistory.clear()
        sampleHistory.clear()
        peakRssiDbm = currentReading?.rssiDbm
    }

    fun recordMeasurement(reading: RadioLinkReading, autoLabel: String? = null) {
        val peak = maxOf(peakRssiDbm ?: reading.rssiDbm, reading.rssiDbm)
        val noteVal = autoLabel ?: noteText.trim()
        val azimuthVal = azimuthText.trim()
        val entry = AlignmentLogEntry(
            id = "align_${System.currentTimeMillis()}",
            timestampMs = System.currentTimeMillis(),
            sourceLabel = reading.sourceMode.label,
            targetName = reading.targetName,
            macOrBssid = reading.macOrBssid,
            rssiDbm = reading.rssiDbm,
            peakRssiDbm = peak,
            snrDb = reading.snrDb,
            ccqPercent = reading.effectiveCcq,
            rateOrFreq = if (reading.sourceMode == SignalSourceMode.DEVICE_WIFI) {
                reading.channelInfo
            } else {
                "${reading.txRate} / ${reading.rxRate}"
            },
            azimuthLabel = azimuthVal,
            note = noteVal,
            qualityLabel = reading.quality.label
        )
        logs = AlignmentLogStore.append(context, entry)
        scope.launch(Dispatchers.IO) {
            fieldLogRepo.logAntennaMeasurement(
                siteId = selectedSite?.id.orEmpty(),
                siteName = selectedSite?.name ?: reading.targetName,
                targetHost = reading.macOrBssid.ifBlank { reading.targetName },
                rssiDbm = reading.rssiDbm,
                snrDb = reading.snrDb,
                ccqPercent = reading.effectiveCcq,
                azimuthLabel = azimuthVal,
                note = noteVal,
                qualityLabel = reading.quality.label
            )
        }
    }

    // Lifecycle cleanup so audio and sockets stop cleanly when navigating away or backgrounding
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> isScreenVisible = true
                Lifecycle.Event.ON_PAUSE -> {
                    isScreenVisible = false
                    beeper.updateState(
                        enabled = false,
                        rssiDbm = null,
                        targetThresholdDbm = targetThresholdDbm,
                        peakChimeEnabled = peakChimeEnabled
                    )
                }
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            beeper.release()
        }
    }

    // Update acoustic feedback whenever state changes
    LaunchedEffect(isAudioEnabled, isScreenVisible, isLive, currentReading?.rssiDbm, targetThresholdDbm, peakChimeEnabled) {
        beeper.updateState(
            enabled = isAudioEnabled && isScreenVisible && isLive,
            rssiDbm = currentReading?.rssiDbm,
            targetThresholdDbm = targetThresholdDbm,
            peakChimeEnabled = peakChimeEnabled
        )
    }

    // Continuous live polling loop (device Wi-Fi, universal SNMP CPE, or MikroTik API)
    LaunchedEffect(sourceMode, selectedSite?.id, snmpHost, snmpCommunity, isLive, isScreenVisible, refreshNonce) {
        if (!isLive || !isScreenVisible) return@LaunchedEffect
        var client: RouterOsApiClient? = null
        try {
            while (isActive && isLive && isScreenVisible) {
                var nextReading: RadioLinkReading? = null
                when (sourceMode) {
                    SignalSourceMode.DEVICE_WIFI -> {
                        client?.close()
                        client = null
                        val wifi = AntennaAlignmentEngine.readDeviceWifiSignal(context)
                        if (wifi == null) {
                            statusError = "Wi-Fi appareil désactivé ou non connecté à un point d'accès."
                            availableStations = emptyList()
                        } else {
                            statusError = null
                            availableStations = listOf(wifi)
                            nextReading = wifi
                        }
                    }
                    SignalSourceMode.SNMP_CPE -> {
                        client?.close()
                        client = null
                        val (stations, err) = AntennaAlignmentEngine.fetchSnmpCpeStations(
                            host = snmpHost,
                            community = snmpCommunity
                        )
                        if (stations.isEmpty()) {
                            statusError = err
                            availableStations = emptyList()
                        } else {
                            statusError = null
                            availableStations = stations
                            nextReading = stations.firstOrNull { it.id == selectedStationId } ?: stations.first()
                            if (selectedStationId != nextReading.id) {
                                selectedStationId = nextReading.id
                            }
                        }
                    }
                    SignalSourceMode.MIKROTIK_RADIO -> {
                        val site = selectedSite
                        if (site == null || site.ip.isBlank()) {
                            statusError = "Aucun routeur MikroTik avec IP renseignée. Utilisez « Wi-Fi Appareil » ou « SNMP / IP Universel »."
                            availableStations = emptyList()
                        } else {
                            val activeClient = client ?: RouterOsApiClient(
                                host = site.ip,
                                port = site.port,
                                timeoutMs = 2500,
                                useTls = site.useTls || site.port == 8729
                            ).also {
                                client = it
                            }
                            val ok = activeClient.connectAndLogin(site.user, site.pass)
                            if (!ok) {
                                activeClient.close()
                                client = null
                                statusError = "Connexion impossible à ${site.name} (${site.ip}:${site.port}). Vérifiez la liaison LAN/VPN."
                                availableStations = emptyList()
                            } else {
                                val links = AntennaAlignmentEngine.fetchMikrotikRadioLinks(activeClient, site.name)
                                availableStations = links
                                if (links.isEmpty()) {
                                    statusError = "${site.name} joignable, mais aucune station radio active dans registration-table."
                                } else {
                                    statusError = null
                                    nextReading = links.firstOrNull { it.id == selectedStationId } ?: links.first()
                                    if (selectedStationId != nextReading.id) {
                                        selectedStationId = nextReading.id
                                    }
                                }
                            }
                        }
                    }
                }

                if (nextReading != null) {
                    currentReading = nextReading
                    signalHistory.add(nextReading.rssiDbm)
                    while (signalHistory.size > 40) {
                        signalHistory.removeAt(0)
                    }
                    sampleHistory.add(
                        RadioSamplePoint(
                            rssiDbm = nextReading.rssiDbm,
                            snrDb = nextReading.snrDb,
                            ccqPercent = nextReading.effectiveCcq
                        )
                    )
                    while (sampleHistory.size > 60) {
                        sampleHistory.removeAt(0)
                    }
                    val prevPeak = peakRssiDbm
                    if (prevPeak == null || nextReading.rssiDbm > prevPeak) {
                        peakRssiDbm = nextReading.rssiDbm
                        if (prevPeak != null && isAudioEnabled) {
                            beeper.playPeakChime()
                        }
                        if (prevPeak != null && autoLogOnPeak) {
                            recordMeasurement(nextReading, autoLabel = "Nouveau pic auto (${nextReading.rssiDbm} dBm)")
                        }
                    }
                } else {
                    currentReading = null
                }

                delay(if (sourceMode == SignalSourceMode.DEVICE_WIFI) 650L else 1000L)
            }
        } finally {
            client?.close()
        }
    }

    val palette = LocalAfroPalette.current

    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Alignement & Signal Radio",
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1
                        )
                        Text(
                            text = if (isLive) "Mesure temps réel · Bip acoustique & journal" else "Mesure en pause",
                            color = if (palette.isAmoledSunlight) palette.textMuted else Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelMedium
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_alignment_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            val next = ThemeController.toggleAmoledSunlight(context)
                            Toast.makeText(
                                context,
                                if (next.name == "AMOLED_SUNLIGHT") "Mode AMOLED Plein Soleil activé" else "Thème clair restauré",
                                Toast.LENGTH_SHORT
                            ).show()
                        },
                        modifier = Modifier.testTag("btn_topbar_amoled_toggle")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Contrast,
                            contentDescription = if (palette.isAmoledSunlight) "Désactiver AMOLED plein soleil" else "Activer AMOLED plein soleil",
                            tint = if (palette.isAmoledSunlight) palette.secondary else Color.White
                        )
                    }
                    IconButton(
                        onClick = { isAudioEnabled = !isAudioEnabled },
                        modifier = Modifier.testTag("btn_topbar_audio_toggle")
                    ) {
                        Icon(
                            imageVector = if (isAudioEnabled) Icons.AutoMirrored.Filled.VolumeUp else Icons.AutoMirrored.Filled.VolumeOff,
                            contentDescription = if (isAudioEnabled) "Couper le bip" else "Activer le bip",
                            tint = if (isAudioEnabled) Color(0xFFFFE082) else Color.White
                        )
                    }
                    IconButton(
                        onClick = { isLive = !isLive },
                        modifier = Modifier.testTag("btn_topbar_live_toggle")
                    ) {
                        Icon(
                            imageVector = if (isLive) Icons.Default.Pause else Icons.Default.PlayArrow,
                            contentDescription = if (isLive) "Mettre en pause" else "Reprendre",
                            tint = Color.White
                        )
                    }
                    IconButton(
                        onClick = { openPdfDialog() },
                        enabled = canExportPdf,
                        modifier = Modifier.testTag("btn_topbar_export_pdf")
                    ) {
                        Icon(
                            imageVector = Icons.Default.PictureAsPdf,
                            contentDescription = "Générer le rapport PDF client",
                            tint = if (canExportPdf) Color.White else Color.White.copy(alpha = 0.45f)
                        )
                    }
                    IconButton(
                        onClick = { refreshNonce++ },
                        modifier = Modifier.testTag("btn_topbar_refresh_signal")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Rafraîchir", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.topBarContainer)
            )
        },
        modifier = modifier.testTag("antenna_alignment_screen")
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Source Selection Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = palette.surface),
                    border = BorderStroke(palette.cardBorderWidth, palette.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Source de mesure RF (Multi-marques)",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textInk
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = sourceMode == SignalSourceMode.DEVICE_WIFI,
                                onClick = {
                                    sourceMode = SignalSourceMode.DEVICE_WIFI
                                    signalHistory.clear()
                                    sampleHistory.clear()
                                    peakRssiDbm = null
                                    currentReading = null
                                    refreshNonce++
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Wifi, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Wi-Fi Appareil", fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AfroInfo,
                                    selectedLabelColor = Color.White,
                                    selectedLeadingIconColor = Color.White
                                ),
                                modifier = Modifier.testTag("chip_source_wifi")
                            )

                            FilterChip(
                                selected = sourceMode == SignalSourceMode.SNMP_CPE,
                                onClick = {
                                    sourceMode = SignalSourceMode.SNMP_CPE
                                    selectedStationId = null
                                    signalHistory.clear()
                                    sampleHistory.clear()
                                    peakRssiDbm = null
                                    currentReading = null
                                    refreshNonce++
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("SNMP / IP Universel", fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AfroGreenPrimary,
                                    selectedLabelColor = Color.White,
                                    selectedLeadingIconColor = Color.White
                                ),
                                modifier = Modifier.testTag("chip_source_snmp_cpe")
                            )

                            FilterChip(
                                selected = sourceMode == SignalSourceMode.MIKROTIK_RADIO,
                                onClick = {
                                    sourceMode = SignalSourceMode.MIKROTIK_RADIO
                                    signalHistory.clear()
                                    sampleHistory.clear()
                                    peakRssiDbm = null
                                    currentReading = null
                                    refreshNonce++
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Router, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Radio MikroTik", fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AfroGreenPrimary,
                                    selectedLabelColor = Color.White,
                                    selectedLeadingIconColor = Color.White
                                ),
                                modifier = Modifier.testTag("chip_source_mikrotik")
                            )
                        }

                        if (sourceMode == SignalSourceMode.SNMP_CPE) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedTextField(
                                    value = snmpHost,
                                    onValueChange = { snmpHost = it },
                                    label = { Text("IP Antenne / CPE / AP") },
                                    placeholder = { Text("Ubiquiti, Cambium, TP-Link…") },
                                    singleLine = true,
                                    modifier = Modifier.weight(1.4f).testTag("input_align_snmp_host")
                                )
                                OutlinedTextField(
                                    value = snmpCommunity,
                                    onValueChange = { snmpCommunity = it },
                                    label = { Text("SNMP") },
                                    singleLine = true,
                                    modifier = Modifier.weight(0.75f).testTag("input_align_snmp_comm")
                                )
                            }
                        }

                        if (sourceMode == SignalSourceMode.MIKROTIK_RADIO && sites.isNotEmpty()) {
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
                                        onClick = {
                                            selectedSite = site
                                            selectedStationId = null
                                            signalHistory.clear()
                                            peakRssiDbm = null
                                            currentReading = null
                                            refreshNonce++
                                        },
                                        label = { Text("${site.name} (${site.ip})", fontSize = 12.sp) }
                                    )
                                }
                            }
                        }

                        if ((sourceMode == SignalSourceMode.MIKROTIK_RADIO || sourceMode == SignalSourceMode.SNMP_CPE) && availableStations.isNotEmpty()) {
                            if (availableStations.size > 1) {
                                val vendorLabel = availableStations.firstOrNull()?.interfaceName.orEmpty()
                                Text(
                                    text = if (sourceMode == SignalSourceMode.SNMP_CPE && vendorLabel.isNotBlank()) {
                                        "Stations PtMP détectées · $vendorLabel (${availableStations.size}) :"
                                    } else {
                                        "Station / Liaison cible (${availableStations.size}) :"
                                    },
                                    style = MaterialTheme.typography.labelMedium,
                                    color = AfroTextMuted
                                )
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    availableStations.forEach { station ->
                                        val active = station.id == currentReading?.id
                                        FilterChip(
                                            selected = active,
                                            onClick = {
                                                selectedStationId = station.id
                                                currentReading = station
                                                signalHistory.clear()
                                                sampleHistory.clear()
                                                peakRssiDbm = station.rssiDbm
                                            },
                                            label = {
                                                Text(
                                                    "${station.targetName} (${station.rssiDbm} dBm)",
                                                    fontSize = 12.sp,
                                                    fontFamily = JetBrainsMonoFontFamily
                                                )
                                            },
                                            modifier = Modifier.testTag("chip_station_${station.targetName}")
                                        )
                                    }
                                }
                            } else if (sourceMode == SignalSourceMode.SNMP_CPE) {
                                val only = availableStations.first()
                                Text(
                                    text = "Profil détecté : ${only.interfaceName} · Station unique (${only.targetName})",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = AfroGreenDark
                                )
                            }
                        }

                        if (statusError != null) {
                            Surface(
                                color = AfroErrorContainer,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = statusError!!,
                                    color = AfroError,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }

            // 2. Hero High-Contrast RF Gauge & Live Signal History Card
            item {
                SignalGaugeHeroCard(
                    reading = currentReading,
                    peakRssiDbm = peakRssiDbm,
                    targetThresholdDbm = targetThresholdDbm,
                    history = signalHistory,
                    onResetPeak = { resetSessionStats() }
                )
            }

            // 2b. Dedicated Real-Time Canvas Signal Strength Chart
            item {
                RealTimeSignalStrengthChart(
                    samples = sampleHistory,
                    targetThresholdDbm = targetThresholdDbm,
                    peakRssiDbm = peakRssiDbm
                )
            }

            // 2c. Live Compass & PtP/PtMP Geometry Calculator (GPS, azimuth, tilt, Fresnel, FSPL)
            item {
                PtPCompassAndCalculatorCard(
                    isScreenVisible = isScreenVisible,
                    onApplyAzimuthLabel = { azLabel ->
                        azimuthText = azLabel
                        Toast.makeText(context, "Azimut reporté : $azLabel", Toast.LENGTH_SHORT).show()
                    },
                    onLinkResultChanged = { latestPtpResult = it },
                    onTargetAzimuthChanged = { lockedTargetAzimuthDeg = it }
                )
            }

            // 3. Acoustic Signal Feedback Card
            item {
                val rssi = currentReading?.rssiDbm
                val profile = remember(rssi, targetThresholdDbm) {
                    rssi?.let { AcousticAlignmentBeeper.profileForRssi(it, targetThresholdDbm) }
                }

                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = palette.surface),
                    border = BorderStroke(
                        palette.cardBorderWidth,
                        if (isAudioEnabled) palette.secondary else palette.outline
                    )
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(44.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (isAudioEnabled) palette.secondaryContainer else palette.primaryContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = Icons.Default.GraphicEq,
                                    contentDescription = null,
                                    tint = if (isAudioEnabled) palette.secondary else palette.primary
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "Retour Acoustique d'Alignement",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = palette.textInk
                                )
                                Text(
                                    text = if (isAudioEnabled && profile != null) {
                                        "${profile.frequencyHz} Hz · ${profile.cadenceLabel}"
                                    } else if (isAudioEnabled) {
                                        "En attente de signal RF…"
                                    } else {
                                        "Bips sonores progressifs selon la puissance (dBm)"
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isAudioEnabled) AfroGoldDark else AfroTextMuted
                                )
                            }
                            Switch(
                                checked = isAudioEnabled,
                                onCheckedChange = { isAudioEnabled = it },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Color.White,
                                    checkedTrackColor = AfroGreenPrimary
                                ),
                                modifier = Modifier.testTag("switch_acoustic_feedback")
                            )
                        }

                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = "Seuil cible de verrouillage",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = AfroTextInk
                                )
                                Text(
                                    text = "$targetThresholdDbm dBm",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    color = AfroGreenPrimary
                                )
                            }
                            Slider(
                                value = targetThresholdDbm.toFloat(),
                                onValueChange = { targetThresholdDbm = it.roundToInt() },
                                valueRange = -78f..-42f,
                                colors = SliderDefaults.colors(
                                    thumbColor = AfroGreenPrimary,
                                    activeTrackColor = AfroGreenPrimary
                                ),
                                modifier = Modifier.testTag("slider_target_dbm")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = peakChimeEnabled,
                                onCheckedChange = { peakChimeEnabled = it }
                            )
                            Text(
                                text = "Carillon double-ton lorsqu'un nouveau pic est atteint",
                                style = MaterialTheme.typography.bodySmall,
                                color = AfroTextInk,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            // 4. Capture & Alignment Logging Controls
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = palette.surface),
                    border = BorderStroke(palette.cardBorderWidth, palette.outline)
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Enregistrement & Journal d'Alignement",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = palette.textInk
                        )

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedTextField(
                                value = azimuthText,
                                onValueChange = { azimuthText = it },
                                label = { Text("Azimut / Secteur") },
                                placeholder = { Text("ex: 135° SE") },
                                singleLine = true,
                                modifier = Modifier.weight(0.9f).testTag("input_alignment_azimuth")
                            )
                            OutlinedTextField(
                                value = noteText,
                                onValueChange = { noteText = it },
                                label = { Text("Note technicien") },
                                placeholder = { Text("Mât 12m, tilt +1°") },
                                singleLine = true,
                                modifier = Modifier.weight(1.2f).testTag("input_alignment_note")
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Checkbox(
                                checked = autoLogOnPeak,
                                onCheckedChange = { autoLogOnPeak = it }
                            )
                            Text(
                                text = "Journaliser automatiquement chaque nouveau record de signal",
                                style = MaterialTheme.typography.bodySmall,
                                color = AfroTextInk,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Button(
                                onClick = {
                                    val r = currentReading
                                    if (r != null) {
                                        recordMeasurement(r)
                                        Toast.makeText(
                                            context,
                                            "Point enregistré (${r.rssiDbm} dBm)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                },
                                enabled = currentReading != null,
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.weight(1f).height(48.dp).testTag("btn_save_alignment_point")
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Enregistrer point", fontWeight = FontWeight.Bold)
                            }

                            OutlinedButton(
                                onClick = {
                                    onExportCsv(
                                        AlignmentLogStore.exportCsv(logs),
                                        "alignement-antenne.csv"
                                    )
                                },
                                enabled = logs.isNotEmpty(),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(48.dp).testTag("btn_export_alignment_csv")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("CSV")
                            }

                            OutlinedButton(
                                onClick = {
                                    onExportJson(
                                        AlignmentLogStore.exportJson(logs),
                                        "alignement-antenne.json"
                                    )
                                },
                                enabled = logs.isNotEmpty(),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.height(48.dp).testTag("btn_export_alignment_json")
                            ) {
                                Text("JSON")
                            }
                        }

                        Button(
                            onClick = { openPdfDialog() },
                            enabled = canExportPdf,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGoldDark),
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(48.dp)
                                .testTag("btn_export_alignment_pdf")
                        ) {
                            Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Générer rapport PDF client (graphique + azimut)", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            // 5. Logbook Header
            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Mesures enregistrées (${logs.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.textInk
                    )
                    if (logs.isNotEmpty()) {
                        TextButton(onClick = { showClearConfirm = true }) {
                            Text("Tout effacer", color = palette.error, fontWeight = FontWeight.SemiBold)
                        }
                    }
                }
            }

            if (logs.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = palette.surface),
                        border = BorderStroke(palette.cardBorderWidth, palette.outline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(20.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.GraphicEq,
                                contentDescription = null,
                                tint = palette.textMuted,
                                modifier = Modifier.size(32.dp)
                            )
                            Text(
                                text = "Aucune mesure d'alignement enregistrée",
                                fontWeight = FontWeight.SemiBold,
                                color = palette.textInk
                            )
                            Text(
                                text = "Ajustez l'orientation de l'antenne, écoutez le bip de crête puis appuyez sur « Enregistrer point ».",
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textMuted
                            )
                        }
                    }
                }
            } else {
                items(logs, key = { it.id }) { entry ->
                    AlignmentLogCard(
                        entry = entry,
                        onDelete = {
                            logs = AlignmentLogStore.delete(context, entry.id)
                        }
                    )
                }
            }
        }
    }

    if (showClearConfirm) {
        AlertDialog(
            onDismissRequest = { showClearConfirm = false },
            title = { Text("Effacer le journal ?") },
            text = { Text("Toutes les mesures d'alignement enregistrées (${logs.size}) seront supprimées de cet appareil.") },
            confirmButton = {
                Button(
                    onClick = {
                        AlignmentLogStore.clear(context)
                        logs = emptyList()
                        showClearConfirm = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroError)
                ) {
                    Text("Effacer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showClearConfirm = false }) { Text("Annuler") }
            }
        )
    }

    if (showPdfReportDialog) {
        val previewSummary = remember(
            currentReading, peakRssiDbm, targetThresholdDbm, sampleHistory.size, logs.size, latestPtpResult
        ) {
            AntennaReportSummary.compute(buildCurrentPdfInput())
        }
        AlertDialog(
            onDismissRequest = { if (!isGeneratingPdf) showPdfReportDialog = false },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = AfroGreenPrimary)
                    Text("Rapport PDF client", fontWeight = FontWeight.Bold)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = if (previewSummary.isThresholdMet) AfroSuccessContainer else AfroGoldContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = buildString {
                                append("Statut : ${previewSummary.validationLabel}")
                                previewSummary.bestRssiDbm?.let { append(" · Pic $it dBm") }
                                append(" · ${previewSummary.sampleCount} éch. / ${previewSummary.logCount} pt(s)")
                                if (latestPtpResult != null) append(" · Fresnel inclus")
                            },
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold,
                            color = if (previewSummary.isThresholdMet) AfroSuccess else AfroGoldDark,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                    OutlinedTextField(
                        value = reportClientName,
                        onValueChange = { reportClientName = it },
                        label = { Text("Client / Nom du site") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("input_pdf_client_name")
                    )
                    OutlinedTextField(
                        value = reportTechName,
                        onValueChange = { reportTechName = it },
                        label = { Text("Technicien installateur") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("input_pdf_tech_name")
                    )
                    OutlinedTextField(
                        value = reportNote,
                        onValueChange = { reportNote = it },
                        label = { Text("Observations de recette") },
                        maxLines = 2,
                        modifier = Modifier.fillMaxWidth().testTag("input_pdf_notes")
                    )
                    Text(
                        text = "Le PDF A4 inclut le graphique RSSI/CCQ, la boussole d'azimut, le profil Fresnel (si calculé), les relevés validés et le bloc signature.",
                        style = MaterialTheme.typography.labelSmall,
                        color = AfroTextMuted
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        isGeneratingPdf = true
                        scope.launch {
                            val result = runCatching {
                                AntennaInstallationPdfGenerator.generateToCacheAndGetShareIntent(
                                    context = context,
                                    input = buildCurrentPdfInput()
                                )
                            }
                            isGeneratingPdf = false
                            showPdfReportDialog = false
                            result.onSuccess { shareIntent ->
                                context.startActivity(
                                    android.content.Intent.createChooser(shareIntent, "Partager le rapport PDF")
                                )
                            }.onFailure { e ->
                                Toast.makeText(context, "Erreur PDF : ${e.message}", Toast.LENGTH_LONG).show()
                            }
                        }
                    },
                    enabled = !isGeneratingPdf,
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                    modifier = Modifier.testTag("btn_pdf_share")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(if (isGeneratingPdf) "Génération…" else "Partager PDF")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    TextButton(
                        onClick = {
                            val suggested = AntennaInstallationPdfGenerator.buildSuggestedFilename(reportClientName)
                            savePdfLauncher.launch(suggested)
                        },
                        enabled = !isGeneratingPdf,
                        modifier = Modifier.testTag("btn_pdf_save_saf")
                    ) {
                        Text("Enregistrer")
                    }
                    TextButton(
                        onClick = { showPdfReportDialog = false },
                        enabled = !isGeneratingPdf
                    ) {
                        Text("Fermer")
                    }
                }
            }
        )
    }
}

@Composable
private fun SignalGaugeHeroCard(
    reading: RadioLinkReading?,
    peakRssiDbm: Int?,
    targetThresholdDbm: Int,
    history: List<Int>,
    onResetPeak: () -> Unit
) {
    val rssi = reading?.rssiDbm
    val normalizedTarget = remember(rssi) {
        if (rssi != null) ((rssi + 100f) / 65f).coerceIn(0f, 1f) else 0f
    }
    val animatedFraction by animateFloatAsState(
        targetValue = normalizedTarget,
        animationSpec = tween(durationMillis = 320),
        label = "rssiGauge"
    )

    val signalColor = when {
        rssi == null -> Color(0xFF94A3B8)
        rssi >= -55 -> Color(0xFF00E676)
        rssi >= -65 -> Color(0xFF69F0AE)
        rssi >= -75 -> Color(0xFFFFD54F)
        rssi >= -85 -> Color(0xFFFF9800)
        else -> Color(0xFFFF5252)
    }

    val avgDbm = remember(history.size, history.lastOrNull()) {
        if (history.isEmpty()) null else history.average().roundToInt()
    }
    val deltaFromPeak = if (rssi != null && peakRssiDbm != null) rssi - peakRssiDbm else null

    Card(
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth().testTag("rf_signal_hero_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0B231B), Color(0xFF123629))
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = reading?.targetName ?: "En attente de télémétrie RF",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (reading != null) {
                            "${reading.macOrBssid} · ${reading.channelInfo}"
                        } else {
                            "Sélectionnez un routeur MikroTik ou le Wi-Fi appareil"
                        },
                        color = Color.White.copy(alpha = 0.72f),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onResetPeak,
                    modifier = Modifier.testTag("btn_reset_peak_rssi")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Réinitialiser le pic",
                        tint = Color(0xFFFFE082)
                    )
                }
            }

            // Radial Gauge + Peak Stats
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(164.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                        val strokePx = 15.dp.toPx()
                        val startAngle = 140f
                        val sweepMax = 260f

                        // Background track
                        drawArc(
                            color = Color.White.copy(alpha = 0.14f),
                            startAngle = startAngle,
                            sweepAngle = sweepMax,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )

                        // Active arc
                        if (rssi != null) {
                            drawArc(
                                color = signalColor,
                                startAngle = startAngle,
                                sweepAngle = sweepMax * animatedFraction,
                                useCenter = false,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }

                        // Target threshold marker tick
                        val targetNorm = ((targetThresholdDbm + 100f) / 65f).coerceIn(0f, 1f)
                        val targetRad = (startAngle + sweepMax * targetNorm) * (PI / 180.0)
                        val radius = size.minDimension / 2f
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawCircle(
                            color = Color.White,
                            radius = 4.dp.toPx(),
                            center = Offset(
                                x = cx + (radius * cos(targetRad)).toFloat(),
                                y = cy + (radius * sin(targetRad)).toFloat()
                            )
                        )

                        // Peak marker tick (gold)
                        if (peakRssiDbm != null) {
                            val peakNorm = ((peakRssiDbm + 100f) / 65f).coerceIn(0f, 1f)
                            val peakRad = (startAngle + sweepMax * peakNorm) * (PI / 180.0)
                            drawCircle(
                                color = Color(0xFFFFD54F),
                                radius = 5.5.dp.toPx(),
                                center = Offset(
                                    x = cx + (radius * cos(peakRad)).toFloat(),
                                    y = cy + (radius * sin(peakRad)).toFloat()
                                )
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (rssi != null) "$rssi" else "--",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 34.sp,
                            color = signalColor,
                            modifier = Modifier.testTag("rf_rssi_value")
                        )
                        Text(
                            text = "dBm",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            color = signalColor.copy(alpha = 0.20f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = reading?.quality?.label ?: "Hors ligne",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = signalColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroMetricPill(
                        label = "Pic session",
                        value = peakRssiDbm?.let { "$it dBm" } ?: "—",
                        accent = Color(0xFFFFD54F)
                    )
                    HeroMetricPill(
                        label = "Écart au pic",
                        value = deltaFromPeak?.let { if (it == 0) "AU PIC" else "$it dB" } ?: "—",
                        accent = if (deltaFromPeak == 0) Color(0xFF00E676) else Color.White
                    )
                    HeroMetricPill(
                        label = "Moyenne (${history.size})",
                        value = avgDbm?.let { "$it dBm" } ?: "—",
                        accent = Color(0xFF80CBC4)
                    )
                }
            }

            // Secondary RF metrics row (SNR / CCQ / TX-RX)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SubMetricTile(
                    label = "SNR",
                    value = reading?.snrDb?.let { "$it dB" } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                SubMetricTile(
                    label = "CCQ",
                    value = reading?.effectiveCcq?.let { "$it %" } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                SubMetricTile(
                    label = "TX / RX",
                    value = if (reading != null) "${reading.txRate}" else "—",
                    modifier = Modifier.weight(1.3f)
                )
            }

            // Rolling Signal Waveform (40 samples)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Tendance RSSI (40 derniers échantillons)",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = "Cible $targetThresholdDbm dBm",
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = Color(0xFFFFE082)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(78.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.28f))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val minDbm = -95f
                        val maxDbm = -30f
                        fun yFor(dbm: Float): Float {
                            val norm = ((dbm - minDbm) / (maxDbm - minDbm)).coerceIn(0f, 1f)
                            return size.height * (1f - norm)
                        }

                        // Target threshold dashed line
                        val ty = yFor(targetThresholdDbm.toFloat())
                        drawLine(
                            color = Color(0xFFFFE082).copy(alpha = 0.65f),
                            start = Offset(0f, ty),
                            end = Offset(size.width, ty),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                        )

                        if (history.size >= 2) {
                            val stepX = size.width / (history.size - 1).coerceAtLeast(1)
                            val linePath = Path()
                            val fillPath = Path()

                            history.forEachIndexed { index, value ->
                                val x = index * stepX
                                val y = yFor(value.toFloat())
                                if (index == 0) {
                                    linePath.moveTo(x, y)
                                    fillPath.moveTo(x, size.height)
                                    fillPath.lineTo(x, y)
                                } else {
                                    linePath.lineTo(x, y)
                                    fillPath.lineTo(x, y)
                                }
                            }
                            fillPath.lineTo((history.size - 1) * stepX, size.height)
                            fillPath.close()

                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    listOf(signalColor.copy(alpha = 0.35f), Color.Transparent)
                                )
                            )
                            drawPath(
                                path = linePath,
                                color = signalColor,
                                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetricPill(label: String, value: String, accent: Color) {
    Surface(
        color = Color.White.copy(alpha = 0.08f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.72f))
            Text(
                value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = accent
            )
        }
    }
}

@Composable
private fun SubMetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = Color.White.copy(alpha = 0.08f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Text(label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.68f))
            Text(
                value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun AlignmentLogCard(
    entry: AlignmentLogEntry,
    onDelete: () -> Unit
) {
    val palette = LocalAfroPalette.current
    val badgeBg = when {
        entry.rssiDbm >= -55 -> palette.successContainer
        entry.rssiDbm >= -68 -> palette.primaryContainer
        entry.rssiDbm >= -78 -> palette.secondaryContainer
        else -> palette.errorContainer
    }
    val badgeFg = when {
        entry.rssiDbm >= -55 -> palette.success
        entry.rssiDbm >= -68 -> palette.primary
        entry.rssiDbm >= -78 -> palette.secondary
        else -> palette.error
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(palette.cardBorderWidth, palette.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 4.dp, top = 12.dp, bottom = 12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Surface(
                color = badgeBg,
                shape = RoundedCornerShape(10.dp)
            ) {
                Column(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "${entry.rssiDbm}",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 16.sp,
                        color = badgeFg
                    )
                    Text(
                        text = "dBm",
                        fontSize = 10.sp,
                        color = badgeFg
                    )
                }
            }

            Spacer(modifier = Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Row(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = entry.targetName.ifBlank { entry.sourceLabel },
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = AfroTextInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (entry.azimuthLabel.isNotBlank()) {
                        Surface(color = AfroInfoContainer, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = entry.azimuthLabel,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                color = AfroInfo,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                val metaParts = buildList {
                    add(entry.formattedTime())
                    entry.snrDb?.let { add("SNR ${it}dB") }
                    entry.ccqPercent?.let { add("CCQ $it%") }
                    add("Pic ${entry.peakRssiDbm} dBm")
                }
                Text(
                    text = metaParts.joinToString(" · "),
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = AfroTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )

                if (entry.note.isNotBlank()) {
                    Text(
                        text = entry.note,
                        fontSize = 12.sp,
                        color = AfroTextInk
                    )
                }
            }

            IconButton(onClick = onDelete) {
                Icon(
                    imageVector = Icons.Default.DeleteOutline,
                    contentDescription = "Supprimer cette mesure",
                    tint = AfroTextMuted
                )
            }
        }
    }
}
