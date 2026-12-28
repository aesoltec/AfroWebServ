package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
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

@Composable
fun AntennasScreen(
    viewModel: MainViewModel,
    antennas: List<AntennaEntity>,
    onBack: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showAddDialog by remember { mutableStateOf(false) }
    var gwnMac by remember { mutableStateOf("") }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AfroTopBar(
            title = "Parc d’antennes",
            subtitle = "Accès rapide par marque & suivi en ligne",
            onBack = onBack,
            actions = {
                IconButton(onClick = { viewModel.checkAllAntennas() }) {
                    Icon(Icons.Rounded.Refresh, contentDescription = "Tester tout le parc")
                }
            },
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Text("Configurer par marque (interface embarquée)", style = MaterialTheme.typography.titleMedium)
            }
            items(BRAND_PRESETS) { preset ->
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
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
                                    label = { Text("MAC Grandstream (ex: 000b828b4e28)") },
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

            item {
                Spacer(Modifier.height(6.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text("Mon parc (${antennas.size})", style = MaterialTheme.typography.titleMedium)
                    Button(onClick = { showAddDialog = true }, modifier = Modifier.testTag("antenna_add_button")) {
                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ajouter")
                    }
                }
            }

            if (antennas.isEmpty()) {
                item {
                    EmptyStateCard(
                        icon = Icons.Rounded.SettingsInputAntenna,
                        title = "Aucune antenne enregistrée",
                        message = "Ajoutez vos antennes pour tester leur disponibilité en un tap.",
                    )
                }
            } else {
                items(antennas, key = { it.id }) { a ->
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text(a.name, style = MaterialTheme.typography.titleSmall)
                                Text("${a.brand}${if (a.model.isNotBlank()) " ${a.model}" else ""} • ${a.ipAddress}:${a.port}", fontFamily = JetBrainsMono, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                val status = when (a.lastOnline) {
                                    true -> Triple("En ligne ${a.lastLatencyMs ?: 0} ms", Emerald700, Emerald100)
                                    false -> Triple("Hors ligne", RoseStatus, RoseContainer)
                                    null -> Triple("Non testée", Gold700, Gold100)
                                }
                                StatusPill(status.first, status.second, status.third)
                            }
                            IconButton(onClick = {
                                val scheme = if (a.useHttps) "https" else "http"
                                onOpenBrowser("$scheme://${a.ipAddress}:${a.port}")
                            }) {
                                Icon(Icons.Rounded.Language, "Ouvrir interface", tint = MaterialTheme.colorScheme.primary)
                            }
                            IconButton(onClick = { viewModel.deleteAntenna(a.id) }) {
                                Icon(Icons.Rounded.Delete, "Supprimer", tint = RoseStatus)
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
        var ip by remember { mutableStateOf("192.168.1.20") }
        var port by remember { mutableStateOf("443") }
        var https by remember { mutableStateOf(true) }
        AlertDialog(
            onDismissRequest = { showAddDialog = false },
            title = { Text("Ajouter une antenne") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Nom (ex: Secteur Nord)") }, singleLine = true)
                    OutlinedTextField(brand, { brand = it }, label = { Text("Marque") }, singleLine = true)
                    OutlinedTextField(model, { model = it }, label = { Text("Modèle (ex: LiteBeam 5AC)") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(ip, { ip = it }, label = { Text("IP") }, singleLine = true, modifier = Modifier.weight(2f))
                        OutlinedTextField(port, { port = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true, modifier = Modifier.weight(1f))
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
                            )
                        )
                    }
                    showAddDialog = false
                }) { Text("Enregistrer") }
            },
        )
    }
}
