package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.Radar
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.MainViewModel
import com.example.ScanState
import com.example.data.RouterEntity
import com.example.network.DiscoveryMode
import com.example.network.NetworkScanner
import com.example.network.ScannedHost
import com.example.ui.components.AfroTopBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald700
import com.example.ui.theme.Gold100
import com.example.ui.theme.Gold700
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.InfoBlueContainer
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.RoseStatus

@Composable
fun ScannerScreen(
    viewModel: MainViewModel,
    state: ScanState,
    onBack: () -> Unit,
    onOpenInBrowser: (String) -> Unit,
    onAddRouter: (RouterEntity) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var mode by remember { mutableStateOf(DiscoveryMode.IP_SCAN) }
    var pendingFormat by remember { mutableStateOf("csv") }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri ->
        if (uri != null) {
            val data = when (pendingFormat) {
                "txt" -> NetworkScanner.exportTxt(state.hosts)
                "xml" -> NetworkScanner.exportXml(state.hosts)
                else -> NetworkScanner.exportCsv(state.hosts)
            }
            viewModel.writeUriText(context, uri, data) { ok ->
                viewModel.notify(if (ok) "Export ${pendingFormat.uppercase()} enregistré" else "Échec de l’export")
            }
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AfroTopBar(
            title = "Scanner IP & Ping",
            subtitle = "Découverte • Test Ping • MNDP • API",
            onBack = {
                viewModel.stopScan()
                onBack()
            },
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Single-row mode selector: IP | Ping | MNDP | API | RoMON
            item {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    DiscoveryMode.entries.forEach { m ->
                        FilterChip(
                            selected = mode == m,
                            onClick = { mode = m },
                            label = {
                                Text(
                                    text = m.label,
                                    maxLines = 1,
                                    style = MaterialTheme.typography.labelMedium,
                                )
                            },
                            modifier = Modifier.testTag("scan_mode_${m.name.lowercase()}"),
                        )
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        when (mode) {
                            DiscoveryMode.IP_SCAN, DiscoveryMode.API -> {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        value = state.startIp,
                                        onValueChange = { viewModel.updateScanRange(it, state.endIp) },
                                        label = { Text("IP début") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedTextField(
                                        value = state.endIp,
                                        onValueChange = { viewModel.updateScanRange(state.startIp, it) },
                                        label = { Text("IP fin") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Text(
                                    if (mode == DiscoveryMode.API) "Recherche les routeurs MikroTik avec les ports API (8728) ou WinBox (8291) ouverts (compatible VPN/ZeroTier)."
                                    else "Analyse Ping + ports TCP (21, 22, 23, 53, 80, 139, 443, 445, 5000, 7000, 8080, 8291, 8728, 62078). Max 1024 hôtes.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            DiscoveryMode.PING -> {
                                OutlinedTextField(
                                    value = state.ping.target,
                                    onValueChange = { viewModel.updatePingConfig(it, state.ping.count) },
                                    label = { Text("IP ou nom d’hôte (ex: 192.168.0.53 ou 8.8.8.8)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("ping_target_input"),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text("Paquets :", style = MaterialTheme.typography.labelMedium)
                                    listOf(4, 6, 10).forEach { c ->
                                        FilterChip(
                                            selected = state.ping.count == c,
                                            onClick = { viewModel.updatePingConfig(state.ping.target, c) },
                                            label = { Text("$c") },
                                        )
                                    }
                                }
                                Text(
                                    "Envoie des requêtes ICMP avec repli TCP automatique (ports 80, 443, 8291, 8728, 53, 22) si l’ICMP est bloqué.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            DiscoveryMode.MNDP -> {
                                Text(
                                    "Écoute les annonces MNDP MikroTik (UDP 5678) sur le Wi-Fi local pendant 8 secondes pour trouver plusieurs routeurs simultanément (MAC, identité, modèle, version).",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            DiscoveryMode.ROMON -> {
                                Surface(
                                    color = Gold100,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        "RoMON est un protocole propriétaire WinBox (L2) non routable par l’API directe. Pour atteindre un routeur distant, utilisez son adresse IP VPN / ZeroTier dans l’onglet API.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = Gold700,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            }
                        }

                        if (mode != DiscoveryMode.ROMON) {
                            val activeBusy = if (mode == DiscoveryMode.PING) state.ping.isRunning else state.isScanning
                            Button(
                                onClick = {
                                    when {
                                        activeBusy -> viewModel.stopScan()
                                        mode == DiscoveryMode.PING -> viewModel.startPingTest()
                                        mode == DiscoveryMode.MNDP -> viewModel.startMndpScan()
                                        else -> viewModel.startIpScan(apiOnly = mode == DiscoveryMode.API)
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (activeBusy) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.fillMaxWidth().testTag("scan_start_stop_button"),
                            ) {
                                Icon(
                                    when {
                                        activeBusy -> Icons.Rounded.Stop
                                        mode == DiscoveryMode.PING -> Icons.Rounded.NetworkPing
                                        else -> Icons.Rounded.Radar
                                    },
                                    null,
                                )
                                Spacer(Modifier.width(6.dp))
                                Text(
                                    when {
                                        activeBusy -> "Arrêter"
                                        mode == DiscoveryMode.PING -> "Lancer le Ping"
                                        else -> "Lancer la recherche"
                                    }
                                )
                            }
                        }

                        if (state.isScanning && state.progressTotal > 1) {
                            LinearProgressIndicator(
                                progress = { state.progressDone.toFloat() / state.progressTotal.coerceAtLeast(1) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        if (state.ping.isRunning) {
                            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                        }
                        Text(state.statusText, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (mode == DiscoveryMode.PING) {
                val samples = state.ping.samples
                if (samples.isNotEmpty()) {
                    item {
                        val okCount = samples.count { it.success }
                        val lossPct = (((samples.size - okCount) * 100) / samples.size)
                        val lats = samples.mapNotNull { it.latencyMs }
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth().padding(12.dp),
                                horizontalArrangement = Arrangement.SpaceEvenly,
                            ) {
                                PingMetric("Min", lats.minOrNull()?.let { "${it} ms" } ?: "—", Emerald700)
                                PingMetric("Moy", lats.takeIf { it.isNotEmpty() }?.average()?.toInt()?.let { "${it} ms" } ?: "—", InfoBlue)
                                PingMetric("Max", lats.maxOrNull()?.let { "${it} ms" } ?: "—", Gold700)
                                PingMetric("Perte", "$lossPct%", if (lossPct > 0) RoseStatus else Emerald700)
                            }
                        }
                    }
                    items(samples, key = { it.seq }) { s ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "#${s.seq} • ${s.host}",
                                        fontFamily = JetBrainsMono,
                                        style = MaterialTheme.typography.titleSmall,
                                    )
                                    Text(
                                        "${s.method} — ${s.detail}",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                StatusPill(
                                    label = if (s.success) "${s.latencyMs ?: 1} ms" else "Échec",
                                    color = if (s.success) Emerald700 else RoseStatus,
                                    containerColor = if (s.success) Emerald100 else RoseContainer,
                                )
                            }
                        }
                    }
                } else if (!state.ping.isRunning) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.NetworkPing,
                            title = "Prêt pour un test Ping",
                            message = "Saisissez une adresse IP (ex: routeur MikroTik ou passerelle) puis lancez le test.",
                        )
                    }
                }
            } else if (state.hosts.isNotEmpty()) {
                item {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(onClick = { pendingFormat = "csv"; exportLauncher.launch("scan-afrowebserv.csv") }, modifier = Modifier.weight(1f)) { Text("CSV") }
                        OutlinedButton(onClick = { pendingFormat = "txt"; exportLauncher.launch("scan-afrowebserv.txt") }, modifier = Modifier.weight(1f)) { Text("TXT") }
                        OutlinedButton(onClick = { pendingFormat = "xml"; exportLauncher.launch("scan-afrowebserv.xml") }, modifier = Modifier.weight(1f)) { Text("XML") }
                    }
                }
                items(state.hosts, key = { it.ip + it.macAddress }) { host ->
                    ScannedHostCard(
                        host = host,
                        onOpenWeb = { onOpenInBrowser("http://${host.ip}") },
                        onPingHost = {
                            mode = DiscoveryMode.PING
                            viewModel.startPingTest(host.ip)
                        },
                        onAddAsRouter = {
                            onAddRouter(
                                RouterEntity(
                                    sessionName = host.mikrotikIdentity.ifBlank { host.ip },
                                    hotspotName = host.mikrotikIdentity.ifBlank { "Hotspot ${host.ip.substringAfterLast('.')}" },
                                    host = host.ip,
                                    apiPort = 8728,
                                    username = "admin",
                                )
                            )
                        },
                    )
                }
            } else if (!state.isScanning) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.Radar,
                        title = "Aucun résultat pour le moment",
                        message = "Lancez un scan IP, API ou MNDP pour cartographier les équipements du réseau.",
                    )
                }
            }
        }
    }
}

@Composable
private fun PingMetric(label: String, value: String, color: Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontFamily = JetBrainsMono, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = color)
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun ScannedHostCard(
    host: ScannedHost,
    onOpenWeb: () -> Unit,
    onPingHost: () -> Unit,
    onAddAsRouter: () -> Unit,
) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpenWeb),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(12.dp)
                        .clip(CircleShape)
                        .background(if (host.pingOk) Emerald700 else InfoBlue),
                )
                Spacer(Modifier.width(8.dp))
                Text(host.ip, fontFamily = JetBrainsMono, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                StatusPill(
                    label = if (host.pingOk) "${host.latencyMs ?: 1} ms" else "TCP",
                    color = if (host.pingOk) Emerald700 else InfoBlue,
                    containerColor = if (host.pingOk) Emerald100 else InfoBlueContainer,
                )
            }
            Text(
                text = buildString {
                    append("Fabricant : ${host.vendor}")
                    if (host.vendorHintSource.isNotBlank()) append(" (${host.vendorHintSource})")
                },
                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Medium),
            )
            if (host.hostname.isNotBlank() || host.osGuess.isNotBlank()) {
                Text(
                    "${host.hostname.ifBlank { "Hôte sans nom" }} • ${host.osGuess}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (host.mikrotikBoard.isNotBlank() || host.mikrotikVersion.isNotBlank()) {
                Text(
                    "MikroTik ${host.mikrotikBoard} • RouterOS ${host.mikrotikVersion} • MAC ${host.macAddress}",
                    fontFamily = JetBrainsMono,
                    style = MaterialTheme.typography.labelSmall,
                    color = Emerald700,
                )
            } else {
                Text("MAC : ${host.macAddress}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (host.openPorts.isNotEmpty()) {
                Text(
                    text = "Ports : " + host.openPorts.joinToString(" · ") { NetworkScanner.friendlyPortLabel(it) },
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFF284639),
                )
            }
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onOpenWeb, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Icon(Icons.Rounded.Language, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Web", maxLines = 1)
                }
                OutlinedButton(onClick = onPingHost, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                    Icon(Icons.Rounded.NetworkPing, null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Ping", maxLines = 1)
                }
                if (host.isMikroTik || host.openPorts.contains(8728) || host.openPorts.contains(8291)) {
                    Button(onClick = onAddAsRouter, modifier = Modifier.weight(1f), contentPadding = PaddingValues(horizontal = 6.dp)) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ajouter", maxLines = 1)
                    }
                }
            }
        }
    }
}
