package com.aesoltec.afrowebserv.ui.scanner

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
import androidx.compose.material.icons.filled.AddCircleOutline
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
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
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aesoltec.afrowebserv.data.network.LatencySource
import com.aesoltec.afrowebserv.data.network.LatencyTier
import com.aesoltec.afrowebserv.data.network.ScannedHost
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScannerScreen(
    onNavigateBack: () -> Unit,
    onOpenWeb: (String) -> Unit,
    onExportFile: (String, String) -> Unit,
    onAddRouterFromScanner: (ip: String, suggestedName: String) -> Unit = { _, _ -> },
    onOpenWizard: ((ip: String, suggestedName: String) -> Unit)? = null,
    onOpenPortScanner: (String) -> Unit = {},
    scannerViewModel: ScannerViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by scannerViewModel.uiState.collectAsStateWithLifecycle()
    val clipboardManager: ClipboardManager = LocalClipboardManager.current

    var selectedHostForAction by remember { mutableStateOf<ScannedHost?>(null) }
    var showExportFormatDialog by remember { mutableStateOf(false) }

    // Keep detail dialog synced if host latency updates after re-ping
    val activeDetailHost = selectedHostForAction?.let { selected ->
        uiState.hosts.firstOrNull { it.key == selected.key } ?: selected
    }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Scanner Réseau IP",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White
                        )
                        Text(
                            text = "${uiState.hosts.size} appareil(s) · ${uiState.hosts.count { it.isMikroTik }} MikroTik",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_scanner_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { onOpenPortScanner("${uiState.startIp}-${uiState.endIp}") },
                        modifier = Modifier.testTag("btn_scanner_open_port_scan")
                    ) {
                        Icon(Icons.Default.Lan, contentDescription = "Scanner Ports TCP", tint = Color.White)
                    }
                    IconButton(
                        onClick = { scannerViewModel.refreshSubnets() },
                        modifier = Modifier.testTag("btn_scanner_refresh_nets")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualiser les sous-réseaux", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("scanner_screen")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = 14.dp, vertical = 10.dp)
        ) {
            // Local subnet selector chips
            if (uiState.subnets.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    uiState.subnets.forEach { net ->
                        val isActive = uiState.startIp.startsWith(net.subnet.removeSuffix("0/24"))
                        FilterChip(
                            selected = isActive,
                            onClick = { scannerViewModel.selectSubnet(net) },
                            label = {
                                Text(
                                    "${net.interfaceName}: ${net.subnet}",
                                    style = MaterialTheme.typography.labelMedium
                                )
                            },
                            leadingIcon = {
                                Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AfroGreenContainer,
                                selectedLabelColor = AfroGreenPrimary
                            )
                        )
                    }
                }
                Spacer(modifier = Modifier.height(6.dp))
            }

            // IP range inputs
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedTextField(
                    value = uiState.startIp,
                    onValueChange = { scannerViewModel.updateStartIp(it) },
                    label = { Text("IP début") },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 14.sp),
                    modifier = Modifier.weight(1f).testTag("input_scan_start")
                )
                OutlinedTextField(
                    value = uiState.endIp,
                    onValueChange = { scannerViewModel.updateEndIp(it) },
                    label = { Text("IP fin") },
                    singleLine = true,
                    textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 14.sp),
                    modifier = Modifier.weight(1f).testTag("input_scan_end")
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                FilterChip(
                    selected = !uiState.extendedPortScan,
                    onClick = { if (uiState.extendedPortScan) scannerViewModel.togglePortScanDepth() },
                    label = { Text("Ports : Rapide (17)", fontSize = 12.sp) },
                    enabled = !uiState.isScanning
                )
                FilterChip(
                    selected = uiState.extendedPortScan,
                    onClick = { if (!uiState.extendedPortScan) scannerViewModel.togglePortScanDepth() },
                    label = { Text("Étendu (32 ports)", fontSize = 12.sp) },
                    enabled = !uiState.isScanning,
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AfroGreenContainer,
                        selectedLabelColor = AfroGreenPrimary
                    )
                )
            }
            Spacer(modifier = Modifier.height(6.dp))

            // Primary actions row (Scan / Stop / Export)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = { scannerViewModel.startScan() },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                    enabled = !uiState.isScanning,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.2f).height(48.dp).testTag("btn_start_scan")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Scanner", maxLines = 1)
                }

                Button(
                    onClick = { scannerViewModel.stopScan() },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroError),
                    enabled = uiState.isScanning,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).height(48.dp).testTag("btn_stop_scan")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Stop", maxLines = 1)
                }

                Button(
                    onClick = { showExportFormatDialog = true },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGoldDark),
                    enabled = uiState.filteredHosts.isNotEmpty(),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1.1f).height(48.dp).testTag("btn_export_scan")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Exporter", maxLines = 1)
                }
            }

            if (uiState.isScanning) {
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    progress = { uiState.progress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(RoundedCornerShape(3.dp)),
                    color = AfroGreenPrimary,
                    trackColor = AfroOutline
                )
            }

            Spacer(modifier = Modifier.height(6.dp))

            Text(
                text = uiState.statusMessage,
                style = MaterialTheme.typography.labelMedium,
                color = AfroTextMuted,
                modifier = Modifier.padding(horizontal = 2.dp)
            )

            // Search + Category Filters (shown once scanning starts or hosts exist)
            if (uiState.hosts.isNotEmpty() || uiState.searchQuery.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = uiState.searchQuery,
                    onValueChange = { scannerViewModel.updateSearchQuery(it) },
                    placeholder = { Text("Filtrer par IP, MAC, nom, fabricant, port…", fontSize = 13.sp) },
                    leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().testTag("input_scan_filter")
                )

                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    ScannerFilter.entries.forEach { filter ->
                        val count = when (filter) {
                            ScannerFilter.ALL -> uiState.hosts.size
                            ScannerFilter.MIKROTIK -> uiState.hosts.count { it.isMikroTik }
                            ScannerFilter.PINGABLE -> uiState.hosts.count { it.ping }
                            ScannerFilter.PORTS -> uiState.hosts.count { it.ports.isNotEmpty() }
                        }
                        FilterChip(
                            selected = uiState.selectedFilter == filter,
                            onClick = { scannerViewModel.updateFilter(filter) },
                            label = { Text("${filter.label} ($count)") },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AfroGreenPrimary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }
            }

            if (uiState.arpRestricted && !uiState.isScanning && uiState.hosts.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Surface(
                    color = AfroWarningBg,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Android limite la lecture directe de la table ARP système : certaines adresses MAC peuvent provenir uniquement de NetBIOS/MNDP.",
                        style = MaterialTheme.typography.labelMedium,
                        color = AfroWarningText,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                    )
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            val displayed = uiState.filteredHosts
            if (displayed.isEmpty() && !uiState.isScanning) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline),
                        shape = RoundedCornerShape(18.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Icon(
                                Icons.Default.Radar,
                                contentDescription = null,
                                tint = AfroGreenPrimary,
                                modifier = Modifier.size(44.dp)
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Text(
                                text = if (uiState.hosts.isEmpty()) "Prêt à explorer le réseau" else "Aucun résultat pour ce filtre",
                                style = MaterialTheme.typography.titleMedium,
                                color = AfroTextInk
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            Text(
                                text = if (uiState.hosts.isEmpty()) {
                                    "Détecte les routeurs MikroTik (MNDP), équipements actifs, adresses MAC, vendeurs OUI, ports ouverts et temps de latence ping."
                                } else {
                                    "Modifiez le filtre actif ou la recherche ci-dessus."
                                },
                                style = MaterialTheme.typography.bodyMedium,
                                color = AfroTextMuted
                            )
                        }
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.weight(1f).fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                    contentPadding = PaddingValues(bottom = 16.dp)
                ) {
                    items(displayed, key = { it.key }) { host ->
                        ScannedHostCard(
                            host = host,
                            onClick = {
                                scannerViewModel.clearRePingText()
                                selectedHostForAction = host
                            },
                            onOpenWeb = onOpenWeb,
                            onOpenWizard = onOpenWizard,
                            onOpenPortScan = { onOpenPortScanner(host.ip) }
                        )
                    }
                }
            }
        }
    }

    // Host Details & Actions Dialog
    activeDetailHost?.let { host ->
        AlertDialog(
            onDismissRequest = { selectedHostForAction = null },
            title = {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (host.isMikroTik) {
                        Icon(Icons.Default.Router, contentDescription = null, tint = AfroGreenPrimary)
                    }
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = host.ip,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            color = AfroTextInk
                        )
                        if (host.name.isNotEmpty()) {
                            Text(host.name, style = MaterialTheme.typography.bodyMedium, color = AfroGreenPrimary)
                        }
                    }
                    LatencyBadge(host = host)
                }
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        color = AfroBackground,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            DetailLine("Adresse MAC", host.mac.ifEmpty { "Non exposée" }, monospace = true)
                            DetailLine("Fabricant", host.vendor.ifEmpty { "Inconnu" })
                            DetailLine("Système", host.os.ifEmpty { "Non identifié" })
                            if (host.ports.isNotEmpty()) {
                                DetailLine("Services", host.formatServices())
                            }
                            if (host.mndpInfo.isNotEmpty()) {
                                DetailLine("MNDP", host.mndpInfo)
                            }
                            if (host.web.isNotEmpty()) {
                                DetailLine("Serveur Web", host.web)
                            }
                        }
                    }

                    // Live Ping Re-Test Row
                    OutlinedButton(
                        onClick = { scannerViewModel.rePingHost(host.ip) },
                        enabled = uiState.pingingHostIp != host.ip,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        if (uiState.pingingHostIp == host.ip) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Mesure RTT en cours…")
                        } else {
                            Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(uiState.lastRePingText ?: "Tester la latence Ping maintenant")
                        }
                    }

                    // Web Interface Actions
                    if (host.hasWeb) {
                        Button(
                            onClick = {
                                selectedHostForAction = null
                                onOpenWeb(host.bestWebUrl())
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (host.isMikroTik) "Ouvrir WebFig (Interface Routeur)" else "Ouvrir l'interface Web",
                                maxLines = 1
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = {
                                selectedHostForAction = null
                                onOpenWeb("http://${host.ip}")
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("HTTP :80", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = {
                                selectedHostForAction = null
                                onOpenWeb("https://${host.ip}")
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("HTTPS :443", maxLines = 1)
                        }
                        if (host.ports.contains(8080) || host.ports.contains(8443)) {
                            val altPort = if (host.ports.contains(8443)) 8443 else 8080
                            val altScheme = if (altPort == 8443) "https" else "http"
                            OutlinedButton(
                                onClick = {
                                    selectedHostForAction = null
                                    onOpenWeb("$altScheme://${host.ip}:$altPort")
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).height(48.dp)
                            ) {
                                Text(":$altPort", maxLines = 1)
                            }
                        }
                    }

                    if (host.isMikroTik || host.ports.contains(8728) || host.ports.contains(8291)) {
                        if (onOpenWizard != null) {
                            Button(
                                onClick = {
                                    val suggested = host.name.ifBlank { "MikroTik ${host.ip.substringAfterLast('.')}" }
                                    selectedHostForAction = null
                                    onOpenWizard(host.ip, suggested)
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().height(48.dp)
                            ) {
                                Text("🪄 Configurer avec le Wizard", fontWeight = FontWeight.Bold)
                            }
                        }

                        OutlinedButton(
                            onClick = {
                                val suggested = host.name.ifBlank { "MikroTik ${host.ip.substringAfterLast('.')}" }
                                selectedHostForAction = null
                                onAddRouterFromScanner(host.ip, suggested)
                            },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Default.AddCircleOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ajouter au Tableau de bord")
                        }
                    }

                    if (host.mac.isNotEmpty()) {
                        TextButton(
                            onClick = { scannerViewModel.sendWakeOnLan(host.mac, host.ip) },
                            modifier = Modifier.fillMaxWidth().height(48.dp)
                        ) {
                            Icon(Icons.Default.PowerSettingsNew, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Réveiller via Wake-on-LAN")
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            selectedHostForAction = null
                            onOpenPortScanner(host.ip)
                        },
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.Lan, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Audit complet Ports TCP & Bannières (${host.ip})")
                    }

                    TextButton(
                        onClick = {
                            clipboardManager.setText(AnnotatedString(host.describe()))
                            selectedHostForAction = null
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Copier la fiche technique")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { selectedHostForAction = null }) {
                    Text("Fermer")
                }
            }
        )
    }

    // Wake-on-LAN Feedback
    uiState.wolFeedback?.let { msg ->
        AlertDialog(
            onDismissRequest = { scannerViewModel.clearWolFeedback() },
            title = { Text("Wake-on-LAN") },
            text = { Text(msg) },
            confirmButton = {
                TextButton(onClick = { scannerViewModel.clearWolFeedback() }) {
                    Text("OK")
                }
            }
        )
    }

    // Export Format Dialog
    if (showExportFormatDialog) {
        AlertDialog(
            onDismissRequest = { showExportFormatDialog = false },
            title = { Text("Exporter (${uiState.filteredHosts.size} hôtes)") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = {
                            showExportFormatDialog = false
                            onExportFile(scannerViewModel.exportData("CSV"), "scan-reseau.csv")
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Tableau CSV (Excel / LibreOffice)")
                    }
                    Button(
                        onClick = {
                            showExportFormatDialog = false
                            onExportFile(scannerViewModel.exportData("TXT"), "scan-reseau.txt")
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Rapport Texte (.txt)")
                    }
                    Button(
                        onClick = {
                            showExportFormatDialog = false
                            onExportFile(scannerViewModel.exportData("XML"), "scan-reseau.xml")
                        },
                        modifier = Modifier.fillMaxWidth().height(48.dp)
                    ) {
                        Text("Données structurées XML (.xml)")
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showExportFormatDialog = false }) {
                    Text("Annuler")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ScannedHostCard(
    host: ScannedHost,
    onClick: () -> Unit,
    onOpenWeb: (String) -> Unit = {},
    onOpenWizard: ((ip: String, suggestedName: String) -> Unit)? = null,
    onOpenPortScan: () -> Unit = {}
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(
            1.dp,
            if (host.isMikroTik) AfroGreenPrimary.copy(alpha = 0.45f) else AfroOutline
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("host_card_${host.ip}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(10.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                host.isMikroTik -> AfroGreenPrimary
                                host.ping -> AfroSuccess
                                else -> AfroInfo
                            }
                        )
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = host.ip,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = AfroTextInk
                )
                if (host.isMikroTik) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Surface(
                        color = AfroGreenContainer,
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = "MIKROTIK",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = AfroGreenPrimary,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.weight(1f))
                LatencyBadge(host = host)
            }

            if (host.name.isNotEmpty() || host.vendor.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    if (host.name.isNotEmpty()) {
                        Text(
                            text = host.name,
                            style = MaterialTheme.typography.labelLarge,
                            color = AfroGreenPrimary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    if (host.vendor.isNotEmpty()) {
                        Text(
                            text = host.vendor,
                            style = MaterialTheme.typography.labelMedium,
                            color = AfroTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(4.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "MAC: ${host.mac.ifEmpty { "—" }}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AfroTextMuted
                )
                if (host.os.isNotEmpty()) {
                    Text(
                        text = host.os,
                        style = MaterialTheme.typography.labelMedium,
                        color = AfroTextMuted
                    )
                }
            }

            if (host.ports.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    host.ports.take(10).forEach { port ->
                        val portLabel = when (port) {
                            21 -> "21 FTP"
                            22 -> "22 SSH"
                            23 -> "23 Telnet"
                            53 -> "53 DNS"
                            80 -> "80 HTTP"
                            443 -> "443 HTTPS"
                            445 -> "445 SMB"
                            554 -> "554 RTSP"
                            3306 -> "3306 MySQL"
                            3389 -> "3389 RDP"
                            5060 -> "5060 SIP"
                            8080 -> "8080 Web"
                            8291 -> "8291 WinBox"
                            8728 -> "8728 API"
                            8729 -> "8729 API-SSL"
                            else -> port.toString()
                        }
                        val isRouterPort = port == 8291 || port == 8728 || port == 8729
                        Surface(
                            color = if (isRouterPort) AfroGreenContainer else AfroBackground,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = portLabel,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = if (isRouterPort) FontWeight.Bold else FontWeight.Normal,
                                color = if (isRouterPort) AfroGreenPrimary else AfroTextInk,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (host.ports.size > 10) {
                        Text(
                            text = "+${host.ports.size - 10}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AfroTextMuted,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }
            }

            if (host.web.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = host.web,
                    style = MaterialTheme.typography.labelMedium,
                    color = AfroTextInk,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                if (host.hasWeb) {
                    OutlinedButton(
                        onClick = { onOpenWeb(host.bestWebUrl()) },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            if (host.isMikroTik) "WebFig" else "Web",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                OutlinedButton(
                    onClick = onOpenPortScan,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Lan, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ports TCP", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                if (host.isMikroTik && onOpenWizard != null) {
                    Button(
                        onClick = {
                            onOpenWizard(host.ip, host.name.ifBlank { "MikroTik ${host.ip.substringAfterLast('.')}" })
                        },
                        modifier = Modifier.weight(1f).height(48.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 4.dp)
                    ) {
                        Text("Wizard", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun LatencyBadge(host: ScannedHost) {
    val (bg, fg) = when {
        host.latencySource == LatencySource.MNDP && host.latencyMs == null -> AfroPurple.copy(alpha = 0.12f) to AfroPurple
        host.latencyTier == LatencyTier.EXCELLENT -> AfroSuccessContainer to AfroSuccess
        host.latencyTier == LatencyTier.GOOD -> AfroWarningBg to AfroWarningText
        host.latencyTier == LatencyTier.SLOW -> AfroErrorContainer to AfroError
        else -> AfroInfoContainer to AfroInfo
    }
    val text = when {
        host.latencySource == LatencySource.MNDP && host.latencyMs == null -> "MNDP"
        host.latencySource == LatencySource.TCP -> "TCP ${host.formattedLatency()}"
        else -> host.formattedLatency()
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
private fun DetailLine(label: String, value: String, monospace: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontFamily = if (monospace) JetBrainsMonoFontFamily else null,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = AfroTextInk,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
