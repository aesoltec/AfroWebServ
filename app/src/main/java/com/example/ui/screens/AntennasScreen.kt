package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Explore
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.SignalCellularAlt
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.MainViewModel
import com.example.data.AntennaEntity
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

private data class BrandPreset(
    val brand: String,
    val models: String,
    val defaultUrl: String,
    val creds: String,
    val note: String,
)

private val BRAND_PRESETS = listOf(
    BrandPreset("MikroTik", "SXTsq, LHG, Disc, mANTBox, cAP", "http://192.168.88.1", "admin / (étiquette)", "Utilisez aussi AfroBox ou WebFig."),
    BrandPreset("Ubiquiti", "LiteBeam, NanoStation, PowerBeam, Rocket 5AC, UniFi", "https://192.168.1.20", "ubnt / ubnt ou ui / ui", "Certificat auto-signé : confirmez l’accès. Gateways : 192.168.1.1."),
    BrandPreset("Grandstream", "GWN76xx, ELR76xx", "http://192.168.1.2", "admin / (étiquette)", "Aussi accessible via https://gwn_<MAC_sans_deux_points>.local/"),
    BrandPreset("Cudy", "AP / Routeurs / Ponts Wi-Fi", "http://192.168.10.1", "admin / admin", "Modèles récents parfois en 192.168.1.1."),
    BrandPreset("Comfast", "CF-E314N, CF-E110N, CPE", "http://192.168.10.1", "admin / admin", "Vérifiez l’étiquette selon le firmware."),
    BrandPreset("Tenda", "O3, O6, O9, F3, AC", "http://192.168.0.1", "admin / admin", "Ponts CPE parfois en 192.168.2.1."),
    BrandPreset("Wavlink", "WL-WN572HP3, Aeriel", "http://192.168.10.1", "admin / admin", "Ou http://wifi.wavlink.com sur le Wi-Fi de l’antenne."),
)

private val INVENTORY_STATUSES = listOf("Toutes", "En service", "En stock", "Maintenance", "Hors service")
private val NODE_ROLES = listOf("AP / Secteur", "Pont PtP", "CPE", "Relais")

@Composable
fun AntennasScreen(
    viewModel: MainViewModel,
    antennas: List<AntennaEntity>,
    onBack: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var tab by remember { mutableIntStateOf(0) }
    var statusFilter by remember { mutableStateOf("Toutes") }
    var search by remember { mutableStateOf("") }
    var showAddDialog by remember { mutableStateOf(false) }
    var signalDialogTarget by remember { mutableStateOf<AntennaEntity?>(null) }
    var selectedForAlign by remember { mutableStateOf<AntennaEntity?>(null) }
    var gwnMac by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AfroTopBar(
            title = "Parc d’antennes",
            subtitle = "Inventaire, signal dBm & alignement",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { viewModel.analyzeAntennasWithAi() },
                    modifier = Modifier.testTag("antenna_ai_button"),
                ) {
                    Icon(Icons.Rounded.AutoAwesome, contentDescription = "Diagnostic IA du parc")
                }
                IconButton(
                    onClick = { viewModel.checkAllAntennas() },
                    modifier = Modifier.testTag("antenna_refresh_button"),
                ) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Tester tout le parc")
                }
            },
        )

        val tabs = listOf("Inventaire", "Alignement", "Marques")
        PrimaryTabRow(selectedTabIndex = tab) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = tab == idx,
                    onClick = { tab = idx },
                    text = { Text(label) },
                    modifier = Modifier.testTag("antenna_tab_$idx"),
                )
            }
        }

        when (tab) {
            // 0. Inventory & Signal Tracking
            0 -> {
                val filtered = antennas.filter { a ->
                    val statusOk = statusFilter == "Toutes" || a.inventoryStatus.equals(statusFilter, true)
                    val queryOk = search.isBlank() ||
                        a.name.contains(search, true) ||
                        a.brand.contains(search, true) ||
                        a.ipAddress.contains(search, true) ||
                        a.siteLocation.contains(search, true) ||
                        a.role.contains(search, true)
                    statusOk && queryOk
                }
                val inService = antennas.count { it.inventoryStatus == "En service" }
                val stockOrMaint = antennas.count { it.inventoryStatus == "En stock" || it.inventoryStatus == "Maintenance" }
                val weakSignal = antennas.count { (it.signalDbm ?: 0) < -75 && it.signalDbm != null }

                LazyColumn(
                    contentPadding = PaddingValues(16.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            AntennaKpi("Total", antennas.size.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                            AntennaKpi("Service", inService.toString(), Emerald700, Modifier.weight(1f))
                            AntennaKpi("Stock/Mnt", stockOrMaint.toString(), InfoBlue, Modifier.weight(1f))
                            AntennaKpi("Signal bas", weakSignal.toString(), RoseStatus, Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = search,
                                onValueChange = { search = it },
                                label = { Text("Rechercher site, IP, modèle") },
                                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("antenna_search_input"),
                            )
                            Button(onClick = { showAddDialog = true }, modifier = Modifier.testTag("antenna_add_button")) {
                                Icon(Icons.Rounded.Add, "Ajouter une antenne")
                            }
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            INVENTORY_STATUSES.forEach { st ->
                                FilterChip(
                                    selected = statusFilter == st,
                                    onClick = { statusFilter = st },
                                    label = { Text(st) },
                                )
                            }
                        }
                    }

                    if (filtered.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.SettingsInputAntenna,
                                title = "Aucun nœud sans fil",
                                message = if (antennas.isEmpty()) {
                                    "Ajoutez vos secteurs, ponts PtP et CPE pour suivre leur signal dBm, disponibilité et statut."
                                } else {
                                    "Aucune antenne ne correspond aux filtres sélectionnés."
                                },
                                actionLabel = if (antennas.isEmpty()) "Ajouter une antenne" else null,
                                onAction = if (antennas.isEmpty()) ({ showAddDialog = true }) else null,
                            )
                        }
                    } else {
                        items(filtered, key = { it.id }) { a ->
                            AntennaInventoryCard(
                                antenna = a,
                                onOpenWeb = {
                                    val scheme = if (a.useHttps) "https" else "http"
                                    onOpenBrowser("$scheme://${a.ipAddress}:${a.port}")
                                },
                                onLogSignal = { signalDialogTarget = a },
                                onAlign = {
                                    selectedForAlign = a
                                    tab = 1
                                },
                                onDelete = { viewModel.deleteAntenna(a.id) },
                            )
                        }
                    }
                }
            }

            // 1. Real Sensor Alignment & RF Calculator
            1 -> AntennaAlignmentTab(
                selectedAntenna = selectedForAlign ?: antennas.firstOrNull(),
                onSaveSignal = { id, dbm, noise, ccq -> viewModel.updateAntennaSignal(id, dbm, noise, ccq) },
                onSelectTargetAntenna = { selectedForAlign = it },
                allAntennas = antennas,
            )

            // 2. Quick Access Brand Presets
            2 -> LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                items(BRAND_PRESETS) { preset ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text("Conf ${preset.brand}", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                                Text(preset.defaultUrl.substringAfter("://"), fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelSmall, color = Gold700)
                            }
                            Text(preset.models, style = MaterialTheme.typography.bodySmall)
                            Text("Identifiants courants : ${preset.creds}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(preset.note, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            if (preset.brand == "Grandstream") {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    OutlinedTextField(
                                        value = gwnMac,
                                        onValueChange = { gwnMac = it },
                                        label = { Text("MAC Grandstream (12 hex)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            val clean = gwnMac.replace(":", "").replace("-", "").lowercase().trim()
                                            if (clean.length == 12) onOpenBrowser("https://gwn_$clean.local/")
                                            else viewModel.notify("Saisissez les 12 caractères hexadécimaux de la MAC")
                                        },
                                    ) { Text("Ouvrir") }
                                }
                            }
                            Button(
                                onClick = { onOpenBrowser(preset.defaultUrl) },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().testTag("antenna_preset_${preset.brand.lowercase()}"),
                            ) {
                                Icon(Icons.Rounded.Language, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Ouvrir l’interface ${preset.brand}")
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddDialog) {
        var name by remember { mutableStateOf("") }
        var brand by remember { mutableStateOf("Ubiquiti") }
        var model by remember { mutableStateOf("") }
        var role by remember { mutableStateOf("CPE") }
        var invStatus by remember { mutableStateOf("En service") }
        var site by remember { mutableStateOf("") }
        var serial by remember { mutableStateOf("") }
        var ip by remember { mutableStateOf("192.168.1.20") }
        var port by remember { mutableStateOf("443") }
        var freq by remember { mutableStateOf("5500") }
        var azimuth by remember { mutableStateOf("") }
        var signal by remember { mutableStateOf("") }
        var https by remember { mutableStateOf(true) }

        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Nouveau nœud sans fil") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Nom (ex: Secteur Nord)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(brand, { brand = it }, label = { Text("Marque") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(model, { model = it }, label = { Text("Modèle") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        NODE_ROLES.forEach { r ->
                            FilterChip(selected = role == r, onClick = { role = r }, label = { Text(r) })
                        }
                    }
                    Row(modifier = Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        INVENTORY_STATUSES.drop(1).forEach { s ->
                            FilterChip(selected = invStatus == s, onClick = { invStatus = s }, label = { Text(s) })
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(site, { site = it }, label = { Text("Site / Quartier") }, singleLine = true, modifier = Modifier.weight(1.2f))
                        OutlinedTextField(serial, { serial = it }, label = { Text("N° série") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(ip, { ip = it }, label = { Text("IP") }, singleLine = true, modifier = Modifier.weight(1.8f))
                        OutlinedTextField(port, { port = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(freq, { freq = it.filter(Char::isDigit) }, label = { Text("MHz") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(azimuth, { azimuth = it.filter { c -> c.isDigit() || c == '.' } }, label = { Text("Azimut °") }, singleLine = true, modifier = Modifier.weight(1f))
                        OutlinedTextField(signal, { signal = it.filter { c -> c.isDigit() || c == '-' } }, label = { Text("dBm") }, singleLine = true, modifier = Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = https, onCheckedChange = { https = it })
                        Text("Utiliser HTTPS", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showAddDialog = false }) { Text("Annuler") } },
            confirmButton = {
                Button(onClick = {
                    if (ip.isNotBlank()) {
                        viewModel.saveAntenna(
                            AntennaEntity(
                                name = name.trim().ifBlank { "$brand ${ip.substringAfterLast('.')}" },
                                brand = brand.trim(),
                                model = model.trim(),
                                ipAddress = ip.trim(),
                                port = port.toIntOrNull()?.coerceIn(1, 65535) ?: 80,
                                useHttps = https,
                                role = role,
                                inventoryStatus = invStatus,
                                siteLocation = site.trim(),
                                serialNumber = serial.trim(),
                                frequencyMhz = freq.toIntOrNull(),
                                azimuthDeg = azimuth.toFloatOrNull(),
                                signalDbm = signal.toIntOrNull(),
                            )
                        )
                    }
                    showAddDialog = false
                }) { Text("Enregistrer") }
            },
        )
    }

    signalDialogTarget?.let { target ->
        var dbmInput by remember(target.id) { mutableStateOf(target.signalDbm?.toString() ?: "") }
        var noiseInput by remember(target.id) { mutableStateOf(target.noiseFloorDbm?.toString() ?: "-95") }
        var ccqInput by remember(target.id) { mutableStateOf(target.ccqPercent?.toString() ?: "") }
        AlertDialog(
            onDismissRequest = { signalDialogTarget = null },
            title = { Text("Signal — ${target.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        dbmInput,
                        { dbmInput = it.filter { c -> c.isDigit() || c == '-' } },
                        label = { Text("Signal reçu (dBm, ex: -58)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        noiseInput,
                        { noiseInput = it.filter { c -> c.isDigit() || c == '-' } },
                        label = { Text("Plancher de bruit (dBm, ex: -95)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                    OutlinedTextField(
                        ccqInput,
                        { ccqInput = it.filter(Char::isDigit) },
                        label = { Text("Qualité CCQ (0–100 %)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    )
                }
            },
            dismissButton = { TextButton(onClick = { signalDialogTarget = null }) { Text("Annuler") } },
            confirmButton = {
                Button(onClick = {
                    viewModel.updateAntennaSignal(
                        id = target.id,
                        signalDbm = dbmInput.toIntOrNull(),
                        noiseFloorDbm = noiseInput.toIntOrNull(),
                        ccqPercent = ccqInput.toIntOrNull()?.coerceIn(0, 100),
                    )
                    signalDialogTarget = null
                }) { Text("Enregistrer") }
            },
        )
    }
}

@Composable
private fun AntennaInventoryCard(
    antenna: AntennaEntity,
    onOpenWeb: () -> Unit,
    onLogSignal: () -> Unit,
    onAlign: () -> Unit,
    onDelete: () -> Unit,
) {
    val dbm = antenna.signalDbm
    val signalRatio = dbm?.let { ((it + 95) / 50f).coerceIn(0f, 1f) } ?: 0f
    val (sigLabel, sigColor) = when {
        dbm == null -> "Non mesuré" to MaterialTheme.colorScheme.onSurfaceVariant
        dbm >= -60 -> "Excellent ($dbm dBm)" to Emerald700
        dbm >= -70 -> "Bon ($dbm dBm)" to InfoBlue
        dbm >= -78 -> "Moyen ($dbm dBm)" to Gold700
        else -> "Faible ($dbm dBm)" to RoseStatus
    }
    val (invFg, invBg) = when (antenna.inventoryStatus) {
        "En service" -> Emerald700 to Emerald100
        "En stock" -> InfoBlue to InfoBlueContainer
        "Maintenance" -> Gold700 to Gold100
        else -> RoseStatus to RoseContainer
    }
    val snr = if (dbm != null && antenna.noiseFloorDbm != null) dbm - antenna.noiseFloorDbm else null

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(antenna.name, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
                    Text(
                        "${antenna.role} • ${antenna.brand}${if (antenna.model.isNotBlank()) " ${antenna.model}" else ""}",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                StatusPill(antenna.inventoryStatus, invFg, invBg)
            }
            Text(
                buildString {
                    append("${antenna.ipAddress}:${antenna.port}")
                    if (antenna.frequencyMhz != null) append(" • ${antenna.frequencyMhz} MHz")
                    if (antenna.azimuthDeg != null) append(" • ${antenna.azimuthDeg.toInt()}°")
                    if (antenna.siteLocation.isNotBlank()) append(" • ${antenna.siteLocation}")
                },
                fontFamily = JetBrainsMono,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            // Online status + Signal bar
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                val online = when (antenna.lastOnline) {
                    true -> Triple("En ligne ${antenna.lastLatencyMs ?: 0} ms", Emerald700, Emerald100)
                    false -> Triple("Hors ligne", RoseStatus, RoseContainer)
                    null -> Triple("Non testée", Gold700, Gold100)
                }
                StatusPill(online.first, online.second, online.third)
                if (antenna.ccqPercent != null) {
                    Text("CCQ ${antenna.ccqPercent}%", fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelSmall)
                }
                if (snr != null) {
                    Text("SNR $snr dB", fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelSmall, color = InfoBlue)
                }
            }
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        Icon(Icons.Rounded.SignalCellularAlt, null, tint = sigColor, modifier = Modifier.size(14.dp))
                        Text("Signal", style = MaterialTheme.typography.labelSmall)
                    }
                    Text(sigLabel, fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = sigColor)
                }
                if (dbm != null) {
                    LinearProgressIndicator(
                        progress = { signalRatio },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                        color = sigColor,
                    )
                }
            }
            Row(horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                Row {
                    TextButton(onClick = onLogSignal) {
                        Icon(Icons.Rounded.SignalCellularAlt, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Signal")
                    }
                    TextButton(onClick = onAlign) {
                        Icon(Icons.Rounded.Explore, null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(3.dp))
                        Text("Aligner")
                    }
                }
                Row {
                    IconButton(onClick = onOpenWeb) {
                        Icon(Icons.Rounded.Language, "Ouvrir interface", tint = MaterialTheme.colorScheme.primary)
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Rounded.Delete, "Supprimer", tint = RoseStatus)
                    }
                }
            }
        }
    }
}

@Composable
private fun AntennaKpi(label: String, value: String, color: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
}
