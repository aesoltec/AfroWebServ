package com.aesoltec.afrowebserv.ui.network

import androidx.compose.foundation.BorderStroke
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
import android.widget.Toast
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.TableChart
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
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.NetworkDiagEngine
import com.aesoltec.afrowebserv.data.network.PortProbeResult
import com.aesoltec.afrowebserv.data.network.ScannerEngine
import com.aesoltec.afrowebserv.data.network.TraceHop
import com.aesoltec.afrowebserv.data.network.WolDevice
import com.aesoltec.afrowebserv.data.network.WolDeviceStore
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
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
import com.aesoltec.afrowebserv.data.telemetry.FieldLogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun NetworkDiagnosticsScreen(
    site: MikhmonSite,
    initialTab: Int = 0,
    onNavigateBack: () -> Unit,
    onExportCsv: (csvText: String, filename: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val scannerEngine = remember { ScannerEngine(context) }

    var selectedTab by remember { mutableIntStateOf(initialTab) }
    val tabs = listOf("Packet Tracer", "Ports & LAN", "Wake-on-LAN")

    // Tab 0: Packet Tracer state
    var traceTarget by remember { mutableStateOf("8.8.8.8") }
    var traceFromRouter by remember { mutableStateOf(false) }
    var isTracing by remember { mutableStateOf(false) }
    var traceHops by remember { mutableStateOf<List<TraceHop>>(emptyList()) }
    var traceInfo by remember { mutableStateOf<String?>(null) }

    val deviceInfo = remember { NetsUtil.getDeviceIpInfo() }
    val dynamicHost = remember(site.ip, deviceInfo) {
        site.ip.ifBlank { deviceInfo?.gatewayIp ?: NetsUtil.getSuggestedRouterIp().orEmpty() }
    }

    // Tab 1: Port matrix & subnet reachability state
    var probeTarget by remember(dynamicHost) { mutableStateOf(dynamicHost) }
    var isProbingPorts by remember { mutableStateOf(false) }
    var portResults by remember { mutableStateOf<List<PortProbeResult>>(emptyList()) }
    var portInsight by remember { mutableStateOf<String?>(null) }
    var subnetResults by remember { mutableStateOf<List<Pair<String, Long?>>>(emptyList()) }
    var isProbingSubnet by remember { mutableStateOf(false) }

    // Tab 2: Wake-on-LAN state
    var wolName by remember { mutableStateOf("") }
    var wolMac by remember { mutableStateOf("") }
    var wolIp by remember { mutableStateOf("") }
    var wolBroadcast by remember(dynamicHost) {
        mutableStateOf(
            if (dynamicHost.isNotBlank()) NetworkDiagEngine.computeSubnetBroadcast(dynamicHost)
            else "255.255.255.255"
        )
    }
    var wolPort by remember { mutableIntStateOf(9) }
    var wolRelayViaRouter by remember { mutableStateOf(false) }
    var wolInterface by remember { mutableStateOf("") }
    var wolStatus by remember { mutableStateOf<String?>(null) }
    var isWaking by remember { mutableStateOf(false) }
    var verifyPingAfterWake by remember { mutableStateOf(true) }
    var savedWol by remember { mutableStateOf(WolDeviceStore.loadDevices(context)) }
    var routerCandidates by remember { mutableStateOf<List<WolDevice>>(emptyList()) }
    var routerIfaces by remember { mutableStateOf<List<String>>(emptyList()) }
    var isLoadingCandidates by remember { mutableStateOf(false) }

    fun sendWolAndOptionallyVerify(device: WolDevice) {
        isWaking = true
        wolStatus = null
        scope.launch {
            val (ok, msg) = if (wolRelayViaRouter) {
                NetworkDiagEngine.sendWolViaMikroTik(
                    host = site.ip,
                    port = site.port,
                    user = site.user,
                    pass = site.pass,
                    mac = device.mac,
                    interfaceName = wolInterface.ifBlank { device.routerInterface }
                )
            } else {
                NetworkDiagEngine.sendMagicPacket(
                    mac = device.mac,
                    broadcastIp = device.broadcastIp,
                    port = device.port
                )
            }
            val nowStr = SimpleDateFormat("dd/MM HH:mm:ss", Locale.FRANCE).format(Date())
            if (ok) {
                val updated = savedWol.map {
                    if (it.mac.equals(device.mac, ignoreCase = true)) it.copy(lastWakeAt = nowStr) else it
                }
                if (updated != savedWol) {
                    savedWol = updated
                    WolDeviceStore.saveDevices(context, updated)
                }
            }
            wolStatus = if (ok) "✓ $msg" else "✗ $msg"

            if (ok && verifyPingAfterWake && device.ip.isNotBlank()) {
                wolStatus = "✓ $msg\nVérification réveil de ${device.ip} (jusqu'à 20 s)…"
                var awake = false
                for (attempt in 1..10) {
                    delay(2000L)
                    val ms = scannerEngine.measurePingLatency(device.ip)
                    if (ms != null) {
                        wolStatus = "✓ $msg\n● ${device.name} (${device.ip}) est EN LIGNE (${String.format(Locale.ROOT, "%.1f", ms)} ms) !"
                        awake = true
                        break
                    }
                }
                if (!awake) {
                    wolStatus = "✓ $msg\nAucune réponse ping de ${device.ip} après 20 s (vérifiez BIOS WoL / lien Ethernet)."
                }
            }
            isWaking = false
        }
    }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Packet Tracer & Wake-on-LAN", color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        val subtitle = listOfNotNull(
                            deviceInfo?.connectionType?.let { "$it · ${deviceInfo.ip}" },
                            dynamicHost.takeIf { it.isNotBlank() }?.let { "GW $it" }
                        ).joinToString(" · ").ifBlank { "Diagnostic universel" }
                        Text(
                            subtitle,
                            color = Color.White.copy(alpha = 0.85f),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
                            if (portResults.isEmpty() && subnetResults.isEmpty() && traceHops.isEmpty()) {
                                Toast.makeText(
                                    context,
                                    "Lancez d'abord un traceroute ou un test ports/sous-réseau",
                                    Toast.LENGTH_SHORT
                                ).show()
                            } else {
                                val csv = NetworkDiagEngine.exportDiagnosticLogsCsv(
                                    probeTarget = probeTarget,
                                    portResults = portResults,
                                    subnetResults = subnetResults,
                                    traceTarget = traceTarget,
                                    traceSource = if (traceFromRouter) "MikroTik ${site.ip}" else "Appareil Mobile",
                                    traceHops = traceHops,
                                    deviceIpInfo = NetsUtil.getDeviceIpInfo()
                                )
                                onExportCsv(csv, "journal-diagnostic-reseau.csv")
                            }
                        },
                        modifier = Modifier.testTag("btn_diag_export_csv")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Exporter journaux diagnostic CSV", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("network_diagnostics_screen")
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = selectedTab, containerColor = Color.White, contentColor = AfroGreenPrimary) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = {
                            Text(
                                label,
                                fontSize = 12.sp,
                                fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Route, contentDescription = null, tint = AfroGreenPrimary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Trace de route (Hop-by-Hop)", fontWeight = FontWeight.Bold, color = AfroTextInk)
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                                    ) {
                                        listOfNotNull(
                                            "8.8.8.8",
                                            "1.1.1.1",
                                            dynamicHost.takeIf { it.isNotBlank() },
                                            "google.com"
                                        ).distinct().forEach { preset ->
                                            FilterChip(
                                                selected = traceTarget == preset,
                                                onClick = { traceTarget = preset },
                                                label = { Text(preset, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) }
                                            )
                                        }
                                    }

                                    OutlinedTextField(
                                        value = traceTarget,
                                        onValueChange = { traceTarget = it },
                                        label = { Text("IP ou domaine cible", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("input_trace_target")
                                    )

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        FilterChip(
                                            selected = !traceFromRouter,
                                            onClick = { traceFromRouter = false },
                                            label = { Text("Depuis Mobile (Universel)", fontSize = 12.sp) },
                                            colors = FilterChipDefaults.filterChipColors(
                                                selectedContainerColor = AfroGreenContainer,
                                                selectedLabelColor = AfroGreenPrimary
                                            )
                                        )
                                        if (site.ip.isNotBlank()) {
                                            FilterChip(
                                                selected = traceFromRouter,
                                                onClick = { traceFromRouter = true },
                                                label = { Text("Depuis ${site.name} (API)", fontSize = 12.sp) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = AfroInfoContainer,
                                                    selectedLabelColor = AfroInfo
                                                )
                                            )
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            isTracing = true
                                            traceHops = emptyList()
                                            traceInfo = null
                                            scope.launch {
                                                if (traceFromRouter) {
                                                    traceInfo = "Exécution /tool/traceroute depuis ${site.ip}…"
                                                    val (ok, hops) = NetworkDiagEngine.traceFromRouter(
                                                        host = site.ip,
                                                        port = site.port,
                                                        user = site.user,
                                                        pass = site.pass,
                                                        target = traceTarget
                                                    )
                                                    traceHops = hops
                                                    traceInfo = if (ok) {
                                                        "Trace MikroTik terminée (${hops.size} sauts)."
                                                    } else {
                                                        "Échec /tool/traceroute via API (routeur injoignable ou timeout)."
                                                    }
                                                } else {
                                                    traceInfo = "Sondage TTL 1..20 vers $traceTarget…"
                                                    val list = mutableListOf<TraceHop>()
                                                    NetworkDiagEngine.traceFromDevice(traceTarget, maxHops = 20) { hop ->
                                                        list.add(hop)
                                                        traceHops = list.toList()
                                                    }
                                                    val reached = list.any { it.status == "REACHED" }
                                                    traceInfo = if (reached) {
                                                        "Destination atteinte en ${list.size} saut(s)."
                                                    } else {
                                                        "Trace arrêtée après ${list.size} saut(s) (filtrage ICMP possible)."
                                                    }
                                                }
                                                val lastHopRtt = traceHops.lastOrNull { it.rttMs != null }?.rttMs
                                                scope.launch(Dispatchers.IO) {
                                                    FieldLogRepository.getInstance(context).logNetworkDiagnostic(
                                                        siteId = site.id,
                                                        siteName = site.name,
                                                        targetHost = traceTarget.trim(),
                                                        latencyMs = lastHopRtt,
                                                        summary = "Traceroute ${if (traceFromRouter) "MikroTik" else "Mobile"} (${traceHops.size} sauts) — ${traceInfo.orEmpty()}"
                                                    )
                                                }
                                                isTracing = false
                                            }
                                        },
                                        enabled = !isTracing && traceTarget.isNotBlank(),
                                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_run_traceroute")
                                    ) {
                                        if (isTracing) {
                                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Trace en cours…")
                                        } else {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Lancer Packet Tracer", fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    if (traceHops.isNotEmpty()) {
                                        OutlinedButton(
                                            onClick = {
                                                val src = if (traceFromRouter) "MikroTik-${site.ip}" else "Mobile"
                                                val csv = NetworkDiagEngine.exportTraceCsv(traceTarget, src, traceHops)
                                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(Date())
                                                onExportCsv(csv, "traceroute_${traceTarget.replace(".", "_")}_$stamp.csv")
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Exporter la trace en CSV")
                                        }
                                    }
                                }
                            }
                        }

                        if (traceInfo != null) {
                            item {
                                Surface(color = AfroInfoContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(traceInfo ?: "", fontSize = 12.sp, color = AfroInfo, modifier = Modifier.padding(10.dp))
                                }
                            }
                        }

                        if (traceHops.isNotEmpty()) {
                            val slowestHop = traceHops.filter { it.rttMs != null }.maxByOrNull { it.rttMs!! }?.hop
                            items(traceHops) { hop ->
                                val isBottleneck = slowestHop != null && hop.hop == slowestHop && (hop.rttMs ?: 0.0) >= 25.0
                                val (bg, fg) = when {
                                    hop.status == "TIMEOUT" -> AfroErrorContainer to AfroError
                                    hop.status == "REACHED" -> AfroSuccessContainer to AfroSuccess
                                    (hop.rttMs ?: 0.0) >= 80.0 -> AfroErrorContainer to AfroError
                                    (hop.rttMs ?: 0.0) >= 20.0 -> AfroWarningBg to AfroWarningText
                                    else -> AfroSuccessContainer to AfroSuccess
                                }
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, if (isBottleneck) AfroError.copy(alpha = 0.6f) else AfroOutline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Surface(color = AfroGreenContainer, shape = CircleShape, modifier = Modifier.size(32.dp)) {
                                            Box(contentAlignment = Alignment.Center) {
                                                Text("${hop.hop}", fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily, color = AfroGreenPrimary, fontSize = 12.sp)
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                text = if (hop.ip == "*") "Timeout (* * *)" else hop.ip,
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 13.sp,
                                                color = if (hop.ip == "*") AfroTextMuted else AfroTextInk
                                            )
                                            if (hop.hostname.isNotBlank()) {
                                                Text(hop.hostname, fontSize = 10.sp, color = AfroTextMuted, maxLines = 1)
                                            }
                                            if (isBottleneck) {
                                                Text("Goulot d'étranglement détecté", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AfroError)
                                            } else if (hop.status == "REACHED") {
                                                Text("Destination atteinte", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = AfroSuccess)
                                            }
                                        }
                                        Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
                                            Text(
                                                text = hop.rttMs?.let { String.format(Locale.ROOT, "%.1f ms", it) } ?: "Perdu",
                                                fontFamily = JetBrainsMonoFontFamily,
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 11.sp,
                                                color = fg,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.Lan, contentDescription = null, tint = AfroGreenPrimary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Matrice Ports TCP & Sous-réseau", fontWeight = FontWeight.Bold, color = AfroTextInk)
                                    }
                                    OutlinedTextField(
                                        value = probeTarget,
                                        onValueChange = { probeTarget = it },
                                        label = { Text("IP équipement à diagnostiquer", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Button(
                                            onClick = {
                                                isProbingPorts = true
                                                portInsight = null
                                                scope.launch {
                                                    val res = NetworkDiagEngine.probePorts(probeTarget)
                                                    portResults = res
                                                    val summary = NetworkDiagEngine.buildPortDiagnosticSummary(probeTarget, res)
                                                    portInsight = summary
                                                    val openList = res.filter { it.open }.joinToString(",") { "${it.port}" }
                                                    launch(Dispatchers.IO) {
                                                        FieldLogRepository.getInstance(context).logNetworkDiagnostic(
                                                            siteId = site.id,
                                                            siteName = site.name,
                                                            targetHost = probeTarget.trim(),
                                                            latencyMs = res.firstOrNull { it.open }?.latencyMs?.toDouble(),
                                                            summary = "Scan Ports ($probeTarget) · Ouverts: ${openList.ifBlank { "aucun" }} — $summary"
                                                        )
                                                    }
                                                    isProbingPorts = false
                                                }
                                            },
                                            enabled = !isProbingPorts && probeTarget.isNotBlank(),
                                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            if (isProbingPorts) {
                                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            } else {
                                                Text("Tester Ports", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                isProbingSubnet = true
                                                scope.launch {
                                                    subnetResults = NetworkDiagEngine.quickSubnetProbe(probeTarget)
                                                    isProbingSubnet = false
                                                }
                                            },
                                            enabled = !isProbingSubnet && probeTarget.isNotBlank(),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            if (isProbingSubnet) {
                                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            } else {
                                                Text("Sonde /24", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                            }
                                        }
                                    }
                                    if (portInsight != null) {
                                        Surface(color = AfroInfoContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            Text(portInsight ?: "", fontSize = 12.sp, color = AfroInfo, modifier = Modifier.padding(10.dp))
                                        }
                                    }
                                }
                            }
                        }

                        if (portResults.isNotEmpty()) {
                            items(portResults) { p ->
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, AfroOutline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            if (p.open) Icons.Default.CheckCircle else Icons.Default.ErrorOutline,
                                            contentDescription = null,
                                            tint = if (p.open) AfroSuccess else AfroError,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text("${p.service} (TCP ${p.port})", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk)
                                            Text(if (p.open) "Ouvert · réponse ${p.latencyMs} ms" else "Fermé ou filtré", fontSize = 11.sp, color = AfroTextMuted)
                                        }
                                        Surface(
                                            color = if (p.open) AfroSuccessContainer else AfroErrorContainer,
                                            shape = RoundedCornerShape(6.dp)
                                        ) {
                                            Text(
                                                if (p.open) "OUVERT" else "FERMÉ",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (p.open) AfroSuccess else AfroError,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (subnetResults.isNotEmpty()) {
                            item {
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, AfroOutline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Text("Résultats sonde rapide sous-réseau", fontWeight = FontWeight.Bold, color = AfroGreenPrimary)
                                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            subnetResults.forEach { (ip, ms) ->
                                                Surface(
                                                    color = if (ms != null) AfroSuccessContainer else AfroErrorContainer,
                                                    shape = RoundedCornerShape(8.dp)
                                                ) {
                                                    Text(
                                                        text = if (ms != null) "$ip (${ms}ms)" else "$ip (KO)",
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = if (ms != null) AfroSuccess else AfroError,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.PowerSettingsNew, contentDescription = null, tint = AfroGreenPrimary)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Wake-on-LAN (Magic Packet IEEE 802.3)", fontWeight = FontWeight.Bold, color = AfroTextInk)
                                    }

                                    OutlinedTextField(
                                        value = wolName,
                                        onValueChange = { wolName = it },
                                        label = { Text("Nom de l'équipement (ex: PC Caisse, NVR)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )
                                    OutlinedTextField(
                                        value = wolMac,
                                        onValueChange = { wolMac = it },
                                        label = { Text("Adresse MAC (AA:BB:CC:DD:EE:FF)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth().testTag("input_wol_mac")
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = wolIp,
                                            onValueChange = {
                                                wolIp = it
                                                if (it.count { c -> c == '.' } == 3) {
                                                    wolBroadcast = NetworkDiagEngine.computeSubnetBroadcast(it)
                                                }
                                            },
                                            label = { Text("IP (vérif. ping)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = wolBroadcast,
                                            onValueChange = { wolBroadcast = it },
                                            label = { Text("Broadcast UDP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }

                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(
                                            selected = !wolRelayViaRouter,
                                            onClick = { wolRelayViaRouter = false },
                                            label = { Text("UDP Direct (Universel)", fontSize = 11.sp) }
                                        )
                                        if (site.ip.isNotBlank()) {
                                            FilterChip(
                                                selected = wolRelayViaRouter,
                                                onClick = { wolRelayViaRouter = true },
                                                label = { Text("Relais ${site.name} (/tool/wol)", fontSize = 11.sp) }
                                            )
                                        }
                                        FilterChip(
                                            selected = wolPort == 9,
                                            onClick = { wolPort = 9 },
                                            label = { Text("Port 9", fontSize = 11.sp) }
                                        )
                                        FilterChip(
                                            selected = wolPort == 7,
                                            onClick = { wolPort = 7 },
                                            label = { Text("Port 7", fontSize = 11.sp) }
                                        )
                                        FilterChip(
                                            selected = verifyPingAfterWake,
                                            onClick = { verifyPingAfterWake = !verifyPingAfterWake },
                                            label = { Text("Vérif. ping 20s", fontSize = 11.sp) }
                                        )
                                    }

                                    if (wolRelayViaRouter) {
                                        OutlinedTextField(
                                            value = wolInterface,
                                            onValueChange = { wolInterface = it },
                                            label = { Text("Interface MikroTik (ex: bridge, ether2)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                        if (routerIfaces.isNotEmpty()) {
                                            Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                routerIfaces.take(8).forEach { inf ->
                                                    FilterChip(selected = wolInterface == inf, onClick = { wolInterface = inf }, label = { Text(inf, fontSize = 10.sp) })
                                                }
                                            }
                                        }
                                    }

                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Button(
                                            onClick = {
                                                val dev = WolDevice(
                                                    id = "wol_${System.currentTimeMillis()}",
                                                    name = wolName.ifBlank { "Équipement" },
                                                    mac = NetworkDiagEngine.normalizeMac(wolMac),
                                                    ip = wolIp.trim(),
                                                    broadcastIp = wolBroadcast.trim(),
                                                    port = wolPort,
                                                    routerInterface = wolInterface.trim()
                                                )
                                                sendWolAndOptionallyVerify(dev)
                                            },
                                            enabled = !isWaking && wolMac.isNotBlank(),
                                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_send_wol")
                                        ) {
                                            if (isWaking) {
                                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            } else {
                                                Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Réveiller", fontWeight = FontWeight.Bold)
                                            }
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                if (NetworkDiagEngine.isValidMac(wolMac)) {
                                                    val clean = NetworkDiagEngine.normalizeMac(wolMac)
                                                    val item = WolDevice(
                                                        id = "wol_${System.currentTimeMillis()}",
                                                        name = wolName.ifBlank { "Hôte $clean" },
                                                        mac = clean,
                                                        ip = wolIp.trim(),
                                                        broadcastIp = wolBroadcast.trim(),
                                                        port = wolPort,
                                                        routerInterface = wolInterface.trim()
                                                    )
                                                    val updated = listOf(item) + savedWol.filterNot { it.mac == clean }
                                                    savedWol = updated
                                                    WolDeviceStore.saveDevices(context, updated)
                                                    wolStatus = "✓ Favori WoL enregistré ($clean)"
                                                } else {
                                                    wolStatus = "✗ Adresse MAC invalide."
                                                }
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.BookmarkAdd, contentDescription = "Enregistrer", modifier = Modifier.size(18.dp))
                                        }
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            isLoadingCandidates = true
                                            scope.launch {
                                                val cands = NetworkDiagEngine.discoverLocalArpDevices(context)
                                                routerCandidates = cands
                                                isLoadingCandidates = false
                                                wolStatus = if (cands.isNotEmpty()) {
                                                    "✓ ${cands.size} équipement(s) trouvé(s) dans la table ARP locale."
                                                } else {
                                                    "Table ARP locale vide. Faites un scan réseau ou un ping sur le LAN d'abord."
                                                }
                                            }
                                        },
                                        enabled = !isLoadingCandidates,
                                        shape = RoundedCornerShape(10.dp),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_discover_local_arp")
                                    ) {
                                        Icon(Icons.Default.Lan, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text(if (isLoadingCandidates) "Lecture ARP locale…" else "Découvrir MAC sur le LAN (ARP)", fontSize = 12.sp)
                                    }

                                    if (site.ip.isNotBlank()) {
                                        OutlinedButton(
                                            onClick = {
                                                isLoadingCandidates = true
                                                scope.launch {
                                                    val (cands, ifaces) = NetworkDiagEngine.fetchRouterWolCandidates(
                                                        site.ip, site.port, site.user, site.pass
                                                    )
                                                    routerCandidates = cands
                                                    routerIfaces = ifaces
                                                    isLoadingCandidates = false
                                                    wolStatus = if (cands.isNotEmpty()) {
                                                        "✓ ${cands.size} équipement(s) importé(s) depuis DHCP/ARP de ${site.name}."
                                                    } else {
                                                        "Aucun bail DHCP/ARP récupéré (vérifiez l'API ${site.ip})."
                                                    }
                                                }
                                            },
                                            enabled = !isLoadingCandidates,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (isLoadingCandidates) "Chargement DHCP/ARP…" else "Importer MAC depuis ${site.name} (API)", fontSize = 12.sp)
                                        }
                                    }

                                    if (wolStatus != null) {
                                        Surface(
                                            color = if (wolStatus!!.startsWith("✓")) AfroSuccessContainer else AfroErrorContainer,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(wolStatus ?: "", fontSize = 11.sp, color = AfroTextInk, modifier = Modifier.padding(10.dp))
                                        }
                                    }
                                }
                            }
                        }

                        if (routerCandidates.isNotEmpty()) {
                            item {
                                Text("Hôtes détectés (toucher pour remplir)", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AfroGreenPrimary)
                            }
                            items(routerCandidates.take(15)) { cand ->
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, AfroOutline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(cand.name, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AfroTextInk)
                                            Text("${cand.mac} · ${cand.ip}", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = AfroTextMuted)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                wolName = cand.name
                                                wolMac = cand.mac
                                                wolIp = cand.ip
                                                wolBroadcast = cand.broadcastIp
                                                if (cand.routerInterface.isNotBlank()) wolInterface = cand.routerInterface
                                            },
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Choisir", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }

                        if (savedWol.isNotEmpty()) {
                            item {
                                Text("Favoris Wake-on-LAN enregistrés", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AfroTextInk)
                            }
                            items(savedWol, key = { it.id }) { dev ->
                                Card(
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, AfroOutline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(dev.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk)
                                            Text("${dev.mac} · ${dev.ip.ifBlank { dev.broadcastIp }}", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = AfroTextMuted)
                                            if (dev.lastWakeAt.isNotBlank()) {
                                                Text("Dernier réveil : ${dev.lastWakeAt}", fontSize = 10.sp, color = AfroSuccess)
                                            }
                                        }
                                        Button(
                                            onClick = { sendWolAndOptionallyVerify(dev) },
                                            enabled = !isWaking,
                                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("WoL", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                        }
                                        IconButton(onClick = {
                                            val updated = savedWol.filterNot { it.id == dev.id }
                                            savedWol = updated
                                            WolDeviceStore.saveDevices(context, updated)
                                        }) {
                                            Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = AfroError)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
