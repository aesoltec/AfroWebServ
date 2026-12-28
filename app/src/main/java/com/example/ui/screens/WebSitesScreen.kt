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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.LocalSiteInfo
import com.example.MainViewModel
import com.example.data.AppSettings
import com.example.server.ServerState
import com.example.ui.components.AfroTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald700
import com.example.ui.theme.Gold100
import com.example.ui.theme.Gold700
import com.example.ui.theme.JetBrainsMono

@Composable
fun WebSitesScreen(
    viewModel: MainViewModel,
    settings: AppSettings,
    serverState: ServerState,
    sites: List<LocalSiteInfo>,
    onBack: () -> Unit,
    onOpenBrowser: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var portInput by remember(settings.serverPort) { mutableStateOf(settings.serverPort.toString()) }
    var bindLan by remember(settings.bindLan) { mutableStateOf(settings.bindLan) }
    var showCreateSite by remember { mutableStateOf(false) }
    var editingTarget by remember { mutableStateOf<Pair<String, String>?>(null) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AfroTopBar(
            title = "Sites locaux & HTTP",
            subtitle = "Éditeur HTML/CSS/JS & Journaux",
            onBack = onBack,
            actions = {
                IconButton(onClick = { showCreateSite = true }) {
                    Icon(Icons.Rounded.Add, "Nouveau site")
                }
            },
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                val isRunning = serverState.status == com.example.server.ServerStatus.RUNNING ||
                    serverState.status == com.example.server.ServerStatus.STARTING
                val (statusLabel, dotColor, pillBg) = when (serverState.status) {
                    com.example.server.ServerStatus.RUNNING -> Triple("Actif • ${serverState.requestCount} req.", Emerald700, Emerald100)
                    com.example.server.ServerStatus.STARTING -> Triple("Démarrage…", Gold700, Gold100)
                    com.example.server.ServerStatus.ERROR -> Triple("Erreur port", com.example.ui.theme.RoseStatus, com.example.ui.theme.RoseContainer)
                    com.example.server.ServerStatus.STOPPED -> Triple("Arrêté", Color(0xFF4F645B), Color(0xFFEAF0EC))
                }
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                "Panneau du serveur HTTP",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                            StatusPill(statusLabel, dotColor, pillBg)
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = serverState.displayUrl,
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.titleSmall,
                                )
                                Text(
                                    text = if (serverState.bindLan) "Écoute LAN : ${serverState.lanUrl ?: "non détecté"}"
                                    else "Localhost uniquement (127.0.0.1)",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Button(
                                onClick = { viewModel.toggleServer() },
                                colors = androidx.compose.material3.ButtonDefaults.buttonColors(
                                    containerColor = if (isRunning) com.example.ui.theme.RoseStatus else MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("websites_server_toggle_button"),
                            ) {
                                Text(if (isRunning) "Arrêter" else "Démarrer")
                            }
                        }
                        // Root Directory Status Display
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("Répertoire racine (DocumentRoot)", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
                                Text(
                                    text = serverState.activeSitePath.ifBlank { "/files/www/${settings.activeSiteFolder}" },
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                                Text(
                                    text = "Site actif : ${serverState.activeSite} • ${serverState.activeSiteFileCount} fichier(s) • ${com.example.ui.components.formatBytes(serverState.activeSiteSizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = portInput,
                                onValueChange = { portInput = it.filter(Char::isDigit).take(5) },
                                label = { Text("Port (1024-65535)") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("websites_port_input"),
                            )
                            Button(
                                onClick = {
                                    viewModel.updateServerSettings(portInput.toIntOrNull() ?: 8080, bindLan)
                                },
                                modifier = Modifier.testTag("websites_apply_port_button"),
                            ) { Text("Appliquer") }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            listOf(8080, 8081, 8888, 9000).forEach { preset ->
                                OutlinedButton(
                                    onClick = { portInput = preset.toString() },
                                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp),
                                    modifier = Modifier.weight(1f),
                                ) {
                                    Text(preset.toString(), style = MaterialTheme.typography.labelSmall)
                                }
                            }
                        }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                            Column(Modifier.weight(1f)) {
                                Text("Autoriser l’accès réseau local (LAN)", style = MaterialTheme.typography.bodyMedium)
                                Text(
                                    "Désactivé par défaut (127.0.0.1 uniquement) pour votre sécurité.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(checked = bindLan, onCheckedChange = { bindLan = it })
                        }
                    }
                }
            }

            item {
                Text("Dossiers web hébergés (${sites.size})", style = MaterialTheme.typography.titleMedium)
            }
            items(sites, key = { it.folderName }) { site ->
                val isActive = settings.activeSiteFolder == site.folderName
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, if (isActive) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                            Text(site.folderName, style = MaterialTheme.typography.titleSmall, fontFamily = JetBrainsMono)
                            if (isActive) StatusPill("Actif", Emerald700, Emerald100)
                            else StatusPill("${site.fileCount} fichiers", Gold700, Gold100)
                        }
                        Text(site.files.joinToString(" · "), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(
                                onClick = {
                                    viewModel.activateSite(site.folderName)
                                    onOpenBrowser("http://127.0.0.1:${settings.serverPort}/sites/${site.folderName}/")
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Language, null)
                                Spacer(Modifier.width(4.dp))
                                Text("Ouvrir")
                            }
                            OutlinedButton(
                                onClick = {
                                    val first = site.files.firstOrNull { it.endsWith(".html") } ?: site.files.firstOrNull() ?: "index.html"
                                    editingTarget = site.folderName to first
                                },
                                modifier = Modifier.weight(1f),
                            ) {
                                Icon(Icons.Rounded.Edit, null)
                                Spacer(Modifier.width(4.dp))
                                Text("Éditer")
                            }
                        }
                    }
                }
            }

            item {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text("Journaux HTTP (${serverState.logs.size})", style = MaterialTheme.typography.titleMedium)
                    IconButton(onClick = { viewModel.clearServerLogs() }) {
                        Icon(Icons.Rounded.Delete, "Vider journaux")
                    }
                }
                Surface(
                    color = Color(0xFF0F1E17),
                    shape = RoundedCornerShape(14.dp),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        if (serverState.logs.isEmpty()) {
                            Text("Aucune requête enregistrée.", fontFamily = JetBrainsMono, fontSize = 11.sp, color = Color(0xFF9EB5AA))
                        } else {
                            serverState.logs.take(25).forEach { l ->
                                Text(
                                    "[${l.time}] ${l.status} ${l.method} ${l.path} (${l.client})",
                                    fontFamily = JetBrainsMono,
                                    fontSize = 11.sp,
                                    color = if (l.status >= 400) Color(0xFFFFB4AB) else Color(0xFFD9F3E6),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showCreateSite) {
        var name by remember { mutableStateOf("") }
        AlertDialog(
            onDismissRequest = { showCreateSite = false },
            title = { Text("Créer un site statique") },
            text = { OutlinedTextField(name, { name = it }, label = { Text("Nom du dossier (ex: mon-site)") }, singleLine = true) },
            dismissButton = { TextButton(onClick = { showCreateSite = false }) { Text("Annuler") } },
            confirmButton = {
                Button(onClick = {
                    viewModel.createLocalSite(name)
                    showCreateSite = false
                }) { Text("Créer") }
            },
        )
    }

    editingTarget?.let { (folder, file) ->
        var text by remember(folder, file) { mutableStateOf(viewModel.readSiteFile(folder, file)) }
        AlertDialog(
            onDismissRequest = { editingTarget = null },
            title = { Text("$folder / $file") },
            text = {
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                    textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                )
            },
            dismissButton = { TextButton(onClick = { editingTarget = null }) { Text("Fermer") } },
            confirmButton = {
                Button(onClick = {
                    viewModel.saveSiteFile(folder, file, text)
                    editingTarget = null
                }) { Text("Enregistrer") }
            },
        )
    }
}
