package com.aesoltec.afrowebserv.ui.network

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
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
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.OpenPortService
import com.aesoltec.afrowebserv.data.network.PortCategory
import com.aesoltec.afrowebserv.data.network.PortScanEvent
import com.aesoltec.afrowebserv.data.network.PortScanProfile
import com.aesoltec.afrowebserv.data.network.PortScanSnapshotStore
import com.aesoltec.afrowebserv.data.network.ScanTargetHost
import com.aesoltec.afrowebserv.data.network.SubnetHostPorts
import com.aesoltec.afrowebserv.data.network.SubnetPortScannerEngine
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class HostResultFilter(val label: String) {
    ALL("Tous"),
    ADMIN_NETWORK("Admin / Réseau"),
    WEB("Web HTTP/S"),
    INSECURE("Alertes Telnet/FTP")
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SubnetPortScannerScreen(
    initialTarget: String = "",
    onNavigateBack: () -> Unit,
    onOpenWeb: (String) -> Unit,
    onExportCsv: (csv: String, filename: String) -> Unit = { _, _ -> },
    onExportJson: (json: String, filename: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    val repo = remember { MikhmonRepository(context) }
    val sites = remember { repo.getSites() }
    val selectedSite = remember {
        sites.firstOrNull { it.id == repo.getSelectedSiteId() } ?: sites.firstOrNull()
    }

    var localNets by remember { mutableStateOf(NetsUtil.getLocalNetworks()) }
    val defaultTarget = remember(initialTarget, localNets, selectedSite) {
        initialTarget.trim().ifEmpty {
            localNets.firstOrNull { !it.isVpn }?.subnet
                ?: selectedSite?.ip?.takeIf { it.isNotBlank() }?.let { ip ->
                    val prefix = ip.substringBeforeLast('.', "")
                    if (prefix.isNotEmpty()) "$prefix.0/24" else ""
                }
                ?: NetsUtil.getPrimaryPrefix()?.let { "${it}0/24" }
                ?: ""
        }
    }

    val lastSnapshot = remember { PortScanSnapshotStore.loadLastSnapshot(context) }

    var targetInput by remember { mutableStateOf(defaultTarget) }
    var mikrotikImportedTargets by remember { mutableStateOf<List<ScanTargetHost>?>(null) }
    var selectedProfile by remember { mutableStateOf(PortScanProfile.NETWORK_ADMIN) }
    var customPortsText by remember { mutableStateOf("21,22,23,53,80,443,554,3389,8080,8291,8728-8729") }
    var timeoutMs by remember { mutableIntStateOf(550) }

    var isScanning by remember { mutableStateOf(false) }
    var isImportingRouterHosts by remember { mutableStateOf(false) }
    var progressCompleted by remember { mutableIntStateOf(0) }
    var progressTotal by remember { mutableIntStateOf(0) }
    var scannedHostsCount by remember { mutableIntStateOf(0) }
    var totalHostsCount by remember { mutableIntStateOf(0) }
    var lastDurationLabel by remember {
        mutableStateOf(
            lastSnapshot?.let { (_, ts, _) ->
                "Dernier scan : " + SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(ts))
            } ?: ""
        )
    }
    var errorMessage by remember { mutableStateOf<String?>(null) }

    var discoveredHosts by remember { mutableStateOf(lastSnapshot?.third ?: emptyList()) }
    var searchQuery by remember { mutableStateOf("") }
    var activeFilter by remember { mutableStateOf(HostResultFilter.ALL) }
    var scanJob by remember { mutableStateOf<Job?>(null) }

    DisposableEffect(Unit) {
        onDispose {
            scanJob?.cancel()
        }
    }

    fun startPortScan() {
        errorMessage = null
        val targetsResult = runCatching {
            val imported = mikrotikImportedTargets
            if (imported != null && imported.isNotEmpty() &&
                (targetInput.startsWith("Hôtes MikroTik") || targetInput.startsWith("Hôtes LAN"))
            ) {
                imported
            } else {
                SubnetPortScannerEngine.parseTargetHosts(targetInput)
            }
        }
        val targets = targetsResult.getOrElse {
            errorMessage = it.message ?: "Plage cible invalide."
            return
        }

        val portsResult = runCatching {
            if (selectedProfile == PortScanProfile.CUSTOM) {
                SubnetPortScannerEngine.parseCustomPorts(customPortsText)
            } else {
                selectedProfile.ports
            }
        }
        val ports = portsResult.getOrElse {
            errorMessage = it.message ?: "Liste de ports invalide."
            return
        }

        scanJob?.cancel()
        isScanning = true
        discoveredHosts = emptyList()
        progressCompleted = 0
        progressTotal = targets.size * ports.size
        scannedHostsCount = 0
        totalHostsCount = targets.size
        lastDurationLabel = ""

        scanJob = scope.launch {
            SubnetPortScannerEngine.scanSubnetPortsFlow(
                targets = targets,
                ports = ports,
                timeoutMs = timeoutMs
            ).collect { event ->
                when (event) {
                    is PortScanEvent.Progress -> {
                        progressCompleted = event.completedProbes
                        progressTotal = event.totalProbes
                        scannedHostsCount = event.scannedHosts
                        totalHostsCount = event.totalHosts
                        discoveredHosts = event.hostsWithOpenPorts
                    }
                    is PortScanEvent.Completed -> {
                        isScanning = false
                        discoveredHosts = event.hostsWithOpenPorts
                        val secs = String.format(Locale.ROOT, "%.1f", event.durationMs / 1000.0)
                        lastDurationLabel = "Terminé en ${secs}s · ${event.totalHosts} hôte(s) × ${event.totalPortsTestedPerHost} ports"
                        PortScanSnapshotStore.saveSnapshot(
                            context = context,
                            hosts = event.hostsWithOpenPorts,
                            targetSpec = targetInput,
                            portCount = event.totalPortsTestedPerHost
                        )
                    }
                }
            }
        }
    }

    fun stopPortScan() {
        scanJob?.cancel()
        scanJob = null
        isScanning = false
        lastDurationLabel = "Analyse interrompue ($scannedHostsCount/$totalHostsCount hôtes)"
    }

    val filteredHosts = remember(discoveredHosts, searchQuery, activeFilter) {
        val q = searchQuery.trim().lowercase(Locale.ROOT)
        discoveredHosts.filter { host ->
            val filterMatch = when (activeFilter) {
                HostResultFilter.ALL -> true
                HostResultFilter.ADMIN_NETWORK -> host.openPorts.any { it.category == PortCategory.ADMIN_NETWORK }
                HostResultFilter.WEB -> host.hasWebPort
                HostResultFilter.INSECURE -> host.hasInsecurePort
            }
            val queryMatch = q.isEmpty() ||
                host.ip.contains(q) ||
                host.hostLabel.lowercase(Locale.ROOT).contains(q) ||
                host.mac.lowercase(Locale.ROOT).contains(q) ||
                host.openPorts.any {
                    it.port.toString().contains(q) ||
                        it.serviceName.lowercase(Locale.ROOT).contains(q) ||
                        it.banner.lowercase(Locale.ROOT).contains(q)
                }
            filterMatch && queryMatch
        }
    }

    val totalOpenPorts = remember(discoveredHosts) { discoveredHosts.sumOf { it.openPorts.size } }
    val adminHostsCount = remember(discoveredHosts) {
        discoveredHosts.count { h -> h.openPorts.any { it.category == PortCategory.ADMIN_NETWORK } }
    }
    val insecureCount = remember(discoveredHosts) {
        discoveredHosts.sumOf { h -> h.openPorts.count { it.category == PortCategory.INSECURE_LEGACY } }
    }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Scanner Ports TCP & Services",
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${discoveredHosts.size} hôte(s) · $totalOpenPorts port(s) ouvert(s)",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_port_scanner_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { localNets = NetsUtil.getLocalNetworks() },
                        modifier = Modifier.testTag("btn_port_scanner_refresh_nets")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualiser sous-réseaux", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            onExportCsv(
                                SubnetPortScannerEngine.exportCsv(discoveredHosts, targetInput),
                                "scan-ports-tcp.csv"
                            )
                        },
                        enabled = discoveredHosts.isNotEmpty(),
                        modifier = Modifier.testTag("btn_port_scanner_export_csv")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Exporter CSV", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AfroGreenPrimary)
            )
        },
        modifier = modifier.testTag("subnet_port_scanner_screen")
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Target & Profile Config Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline)
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Cible sous-réseau & profil TCP",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = AfroTextInk
                        )

                        // Quick subnet & MikroTik connected hosts chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            localNets.forEach { net ->
                                val selected = targetInput == net.subnet
                                FilterChip(
                                    selected = selected,
                                    onClick = {
                                        mikrotikImportedTargets = null
                                        targetInput = net.subnet
                                    },
                                    leadingIcon = {
                                        Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                                    },
                                    label = { Text("${net.interfaceName}: ${net.subnet}", fontSize = 12.sp) }
                                )
                            }

                            FilterChip(
                                selected = targetInput.startsWith("Hôtes LAN"),
                                onClick = {
                                    if (!isImportingRouterHosts && !isScanning) {
                                        isImportingRouterHosts = true
                                        errorMessage = null
                                        scope.launch {
                                            val (hosts, err) = SubnetPortScannerEngine.discoverLocalLanHosts()
                                            isImportingRouterHosts = false
                                            if (err != null) {
                                                errorMessage = err
                                            } else {
                                                mikrotikImportedTargets = hosts
                                                targetInput = "Hôtes LAN (${hosts.size})"
                                                Toast.makeText(
                                                    context,
                                                    "${hosts.size} hôte(s) ARP local détectés",
                                                    Toast.LENGTH_SHORT
                                                ).show()
                                            }
                                        }
                                    }
                                },
                                leadingIcon = {
                                    Icon(Icons.Default.Lan, contentDescription = null, modifier = Modifier.size(16.dp))
                                },
                                label = { Text("Hôtes LAN (ARP)", fontSize = 12.sp) }
                            )

                            if (selectedSite != null && selectedSite.ip.isNotBlank()) {
                                FilterChip(
                                    selected = targetInput.startsWith("Hôtes MikroTik"),
                                    onClick = {
                                        if (!isImportingRouterHosts && !isScanning) {
                                            isImportingRouterHosts = true
                                            errorMessage = null
                                            scope.launch {
                                                val (hosts, err) = SubnetPortScannerEngine.fetchMikroTikConnectedHosts(selectedSite)
                                                isImportingRouterHosts = false
                                                if (err != null) {
                                                    errorMessage = err
                                                } else if (hosts.isEmpty()) {
                                                    errorMessage = "Aucun hôte connecté détecté sur ${selectedSite.name}."
                                                } else {
                                                    mikrotikImportedTargets = hosts
                                                    targetInput = "Hôtes MikroTik (${hosts.size})"
                                                    Toast.makeText(
                                                        context,
                                                        "${hosts.size} hôte(s) importés depuis ${selectedSite.name}",
                                                        Toast.LENGTH_SHORT
                                                    ).show()
                                                }
                                            }
                                        }
                                    },
                                    leadingIcon = {
                                        if (isImportingRouterHosts) {
                                            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                                        } else {
                                            Icon(Icons.Default.Router, contentDescription = null, modifier = Modifier.size(16.dp))
                                        }
                                    },
                                    label = { Text("Hôtes ${selectedSite.name}", fontSize = 12.sp) }
                                )
                            }
                        }

                        OutlinedTextField(
                            value = targetInput,
                            onValueChange = {
                                mikrotikImportedTargets = null
                                targetInput = it
                            },
                            label = { Text("Sous-réseau CIDR, plage IP ou hôte", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text("CIDR, plage IP ou hôte libre", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 14.sp),
                            modifier = Modifier.fillMaxWidth().testTag("input_port_scan_target")
                        )

                        // Port profile chips
                        Text(
                            text = "Profil de ports :",
                            style = MaterialTheme.typography.labelLarge,
                            color = AfroTextInk
                        )
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PortScanProfile.entries.forEach { profile ->
                                val active = selectedProfile == profile
                                FilterChip(
                                    selected = active,
                                    onClick = { selectedProfile = profile },
                                    label = { Text(profile.label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AfroGreenPrimary,
                                        selectedLabelColor = Color.White
                                    )
                                )
                            }
                        }
                        Text(
                            text = if (selectedProfile == PortScanProfile.CUSTOM) {
                                selectedProfile.description
                            } else {
                                "${selectedProfile.description} (${selectedProfile.ports.size} ports)"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = AfroTextMuted
                        )

                        if (selectedProfile == PortScanProfile.CUSTOM) {
                            OutlinedTextField(
                                value = customPortsText,
                                onValueChange = { customPortsText = it },
                                label = { Text("Ports ou plages TCP (max 512)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                placeholder = { Text("22,80,443,8000-8090,8291,8728", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                singleLine = true,
                                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                                modifier = Modifier.fillMaxWidth().testTag("input_custom_ports")
                            )
                        }

                        // Timeout profile chips
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Délai :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                            listOf(
                                350 to "Rapide (350 ms)",
                                550 to "Standard (550 ms)",
                                1200 to "VPN/Distant (1.2 s)"
                            ).forEach { (ms, label) ->
                                FilterChip(
                                    selected = timeoutMs == ms,
                                    onClick = { timeoutMs = ms },
                                    label = { Text(label, fontSize = 11.sp) }
                                )
                            }
                        }

                        if (errorMessage != null) {
                            Surface(
                                color = AfroErrorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = errorMessage!!,
                                    color = AfroError,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { if (isScanning) stopPortScan() else startPortScan() },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isScanning) AfroError else AfroGreenPrimary
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_toggle_port_scan")
                            ) {
                                Icon(
                                    imageVector = if (isScanning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (isScanning) "Arrêter le scan" else "Lancer l'analyse TCP",
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    onExportJson(
                                        SubnetPortScannerEngine.exportJson(discoveredHosts, targetInput),
                                        "scan-ports-tcp.json"
                                    )
                                },
                                enabled = discoveredHosts.isNotEmpty(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_port_scanner_export_json")
                            ) {
                                Text("JSON")
                            }
                        }

                        if (isScanning || lastDurationLabel.isNotEmpty()) {
                            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (isScanning && progressTotal > 0) {
                                    val ratio = (progressCompleted.toFloat() / progressTotal.toFloat()).coerceIn(0f, 1f)
                                    LinearProgressIndicator(
                                        progress = { ratio },
                                        color = AfroGreenPrimary,
                                        trackColor = AfroGreenContainer,
                                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(4.dp))
                                    )
                                    Text(
                                        text = "Sondes TCP : $progressCompleted / $progressTotal · Hôtes : $scannedHostsCount / $totalHostsCount",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = AfroTextMuted
                                    )
                                } else if (lastDurationLabel.isNotEmpty()) {
                                    Text(
                                        text = lastDurationLabel,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = AfroGreenDark
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. KPI Strip & Search/Filters
            if (discoveredHosts.isNotEmpty()) {
                item {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PortStatChip("Hôtes actifs", "${discoveredHosts.size}", AfroGreenPrimary, Modifier.weight(1f))
                        PortStatChip("Ports ouverts", "$totalOpenPorts", AfroInfo, Modifier.weight(1f))
                        PortStatChip("Admin/Réseau", "$adminHostsCount", AfroPurple, Modifier.weight(1f))
                        PortStatChip(
                            "Non chiffrés",
                            "$insecureCount",
                            if (insecureCount > 0) AfroError else AfroSuccess,
                            Modifier.weight(1f)
                        )
                    }
                }

                item {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = searchQuery,
                            onValueChange = { searchQuery = it },
                            placeholder = { Text("Filtrer par IP, port (8291), service ou bannière…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("input_port_scan_filter")
                        )

                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            HostResultFilter.entries.forEach { f ->
                                FilterChip(
                                    selected = activeFilter == f,
                                    onClick = { activeFilter = f },
                                    label = { Text(f.label, fontSize = 12.sp) }
                                )
                            }
                        }
                    }
                }
            }

            // 3. Empty state or Host cards
            if (discoveredHosts.isEmpty() && !isScanning) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline)
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Lan,
                                contentDescription = null,
                                tint = AfroTextMuted,
                                modifier = Modifier.size(34.dp)
                            )
                            Text(
                                text = "Prêt pour l'audit des ports TCP",
                                fontWeight = FontWeight.Bold,
                                color = AfroTextInk
                            )
                            Text(
                                text = "Choisissez un sous-réseau local ou découvrez les hôtes LAN actifs (ARP) pour inspecter leurs services ouverts et bannières.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AfroTextMuted
                            )
                        }
                    }
                }
            } else if (filteredHosts.isEmpty() && discoveredHosts.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline)
                    ) {
                        Text(
                            text = "Aucun hôte ne correspond au filtre actuel.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = AfroTextMuted,
                            modifier = Modifier.padding(18.dp)
                        )
                    }
                }
            } else {
                items(filteredHosts, key = { it.ip }) { host ->
                    HostPortResultCard(
                        host = host,
                        onCopy = { text, label ->
                            clipboard.setText(AnnotatedString(text))
                            Toast.makeText(context, "$label copié : $text", Toast.LENGTH_SHORT).show()
                        },
                        onOpenWeb = onOpenWeb
                    )
                }
            }
        }
    }
}

@Composable
private fun PortStatChip(label: String, value: String, accent: Color, modifier: Modifier = Modifier) {
    Surface(
        color = Color.White,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp,
                color = accent
            )
            Text(
                text = label,
                fontSize = 10.sp,
                color = AfroTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HostPortResultCard(
    host: SubnetHostPorts,
    onCopy: (text: String, label: String) -> Unit,
    onOpenWeb: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(
            1.dp,
            when {
                host.hasInsecurePort -> AfroError.copy(alpha = 0.45f)
                host.hasMikroTikPort -> AfroGreenPrimary.copy(alpha = 0.55f)
                else -> AfroOutline
            }
        ),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier.fillMaxWidth().testTag("port_host_card_${host.ip}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = host.ip,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 16.sp,
                            color = AfroTextInk
                        )
                        if (host.hasMikroTikPort) {
                            Surface(color = AfroGreenContainer, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "MikroTik",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AfroGreenDark,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        if (host.hasInsecurePort) {
                            Surface(color = AfroErrorContainer, shape = RoundedCornerShape(6.dp)) {
                                Text(
                                    text = "Port clair",
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AfroError,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }

                    val subMeta = listOfNotNull(
                        host.hostLabel.takeIf { it.isNotBlank() },
                        host.mac.takeIf { it.isNotBlank() },
                        host.fastestLatencyMs?.let { "min ${it}ms" }
                    ).joinToString(" · ")
                    if (subMeta.isNotEmpty()) {
                        Text(
                            text = subMeta,
                            fontSize = 11.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = AfroTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }

                host.bestWebUrl()?.let { webUrl ->
                    IconButton(onClick = { onOpenWeb(webUrl) }) {
                        Icon(
                            imageVector = Icons.Default.OpenInBrowser,
                            contentDescription = "Ouvrir l'interface web",
                            tint = AfroInfo
                        )
                    }
                }
                IconButton(
                    onClick = {
                        val summary = "${host.ip} (${host.hostLabel.ifBlank { "Hôte" }}): " +
                            host.openPorts.joinToString(", ") { "${it.port}/${it.serviceName}" }
                        onCopy(summary, "Ports de ${host.ip}")
                    }
                ) {
                    Icon(
                        imageVector = Icons.Default.ContentCopy,
                        contentDescription = "Copier les ports de l'hôte",
                        tint = AfroTextMuted
                    )
                }
            }

            HorizontalDivider(color = AfroOutline.copy(alpha = 0.6f))

            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                host.openPorts.forEach { svc ->
                    OpenPortRow(
                        ip = host.ip,
                        service = svc,
                        onOpenWeb = onOpenWeb,
                        onCopy = onCopy
                    )
                }
            }
        }
    }
}

@Composable
private fun OpenPortRow(
    ip: String,
    service: OpenPortService,
    onOpenWeb: (String) -> Unit,
    onCopy: (String, String) -> Unit
) {
    val (bg, fg) = when (service.category) {
        PortCategory.ADMIN_NETWORK -> AfroGreenContainer to AfroGreenDark
        PortCategory.WEB -> AfroInfoContainer to AfroInfo
        PortCategory.INSECURE_LEGACY -> AfroErrorContainer to AfroError
        PortCategory.REMOTE_ACCESS -> AfroGoldContainer to AfroGoldDark
        PortCategory.FILE_SHARE, PortCategory.DATABASE -> AfroWarningBg to AfroWarningText
        PortCategory.MEDIA_IOT, PortCategory.OTHER -> AfroBackground to AfroTextInk
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(bg.copy(alpha = 0.55f))
            .clickable {
                if (service.isWebUi) {
                    val scheme = if (service.port in setOf(443, 8443, 5001)) "https" else "http"
                    val url = if (service.port == 80 || service.port == 443) "$scheme://$ip" else "$scheme://$ip:${service.port}"
                    onOpenWeb(url)
                } else {
                    onCopy("$ip:${service.port}", "Point d'accès")
                }
            }
            .padding(horizontal = 10.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Surface(color = fg.copy(alpha = 0.14f), shape = RoundedCornerShape(6.dp)) {
            Text(
                text = "${service.port}/tcp",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = fg,
                modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
            )
        }
        Spacer(modifier = Modifier.width(10.dp))
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Text(
                    text = service.serviceName,
                    fontWeight = FontWeight.SemiBold,
                    fontSize = 13.sp,
                    color = AfroTextInk
                )
                if (service.category == PortCategory.INSECURE_LEGACY) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Protocole non chiffré",
                        tint = AfroError,
                        modifier = Modifier.size(14.dp)
                    )
                }
            }
            if (service.banner.isNotBlank()) {
                Text(
                    text = service.banner,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AfroTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        Text(
            text = "${service.latencyMs} ms",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 11.sp,
            color = AfroTextMuted
        )
    }
}
