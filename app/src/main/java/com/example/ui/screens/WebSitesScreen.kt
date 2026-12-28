package com.example.ui.screens

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.DriveFileRenameOutline
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.example.LocalSiteInfo
import com.example.MainViewModel
import com.example.data.AppSettings
import com.example.server.PhpRuntimeStatus
import com.example.server.ServerState
import com.example.server.ServerStatus
import com.example.ui.components.AfroTopBar
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytes
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald700
import com.example.ui.theme.Gold100
import com.example.ui.theme.Gold700
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.RoseStatus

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
    val context = LocalContext.current
    val phpState by viewModel.phpRuntimeState.collectAsStateWithLifecycle()
    var portInput by remember(settings.serverPort) { mutableStateOf(settings.serverPort.toString()) }
    var bindLan by remember(settings.bindLan) { mutableStateOf(settings.bindLan) }
    var showCreateSite by remember { mutableStateOf(false) }
    var filePickerTarget by remember { mutableStateOf<LocalSiteInfo?>(null) }
    var editingTarget by remember { mutableStateOf<Triple<String, String, String>?>(null) } // (rootLabel, folder, file)
    var renamingSite by remember { mutableStateOf<LocalSiteInfo?>(null) }
    var deletingSite by remember { mutableStateOf<LocalSiteInfo?>(null) }
    var pendingExportSite by remember { mutableStateOf<LocalSiteInfo?>(null) }

    val importZipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importSiteZipFromUri(context, uri)
        }
    }

    val exportBackupLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            val target = pendingExportSite
            if (target != null) {
                viewModel.exportSiteZipToUri(context, target.folderName, uri, target.rootLabel)
            } else {
                viewModel.exportAllSitesBackupToUri(context, uri, configsOnly = false)
            }
        }
        pendingExportSite = null
    }

    val hasDefaultMikhmonPwd = sites.any { it.hasDefaultMikhmonPassword }
    val expectedMikhmonNames = remember { com.example.server.SiteArchiveManager.EXPECTED_MIKHMON_NAMES }
    val presentMikhmonLower = remember(sites) {
        sites.filter { it.isMikhmon }.map { it.folderName.lowercase() }.toSet()
    }
    val missingMikhmon = remember(presentMikhmonLower) {
        expectedMikhmonNames.filter { it.lowercase() !in presentMikhmonLower }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AfroTopBar(
            title = "Mes Mikhmon & Sites",
            subtitle = "Serveur HTTP, import/sauvegarde ZIP",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { showCreateSite = true },
                    modifier = Modifier.testTag("websites_create_site_button"),
                ) {
                    Icon(Icons.Rounded.Add, "Nouveau site statique")
                }
            },
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // Panneau de contrôle du serveur HTTP
            item {
                val isRunning = serverState.status == ServerStatus.RUNNING || serverState.status == ServerStatus.STARTING
                val (statusLabel, dotColor, pillBg) = when (serverState.status) {
                    ServerStatus.RUNNING -> Triple("Actif • ${serverState.requestCount} req.", Emerald700, Emerald100)
                    ServerStatus.STARTING -> Triple("Démarrage…", Gold700, Gold100)
                    ServerStatus.ERROR -> Triple("Erreur port", RoseStatus, RoseContainer)
                    ServerStatus.STOPPED -> Triple("Arrêté", Color(0xFF4F645B), Color(0xFFEAF0EC))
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
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (isRunning) RoseStatus else MaterialTheme.colorScheme.primary,
                                ),
                                modifier = Modifier.testTag("websites_server_toggle_button"),
                            ) {
                                Text(if (isRunning) "Arrêter" else "Démarrer")
                            }
                        }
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
                                    text = "Site actif : ${serverState.activeSite} • ${serverState.activeSiteFileCount} fichier(s) • ${formatBytes(serverState.activeSiteSizeBytes)}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                        val (phpLabel, phpFg, phpBg) = when (phpState.status) {
                            PhpRuntimeStatus.RUNNING -> Triple("PHP 7.4 actif :${phpState.port}", Emerald700, Emerald100)
                            PhpRuntimeStatus.READY -> Triple("PHP 7.4 prêt (${phpState.abi})", Emerald700, Emerald100)
                            PhpRuntimeStatus.STARTING -> Triple("Démarrage PHP…", Gold700, Gold100)
                            PhpRuntimeStatus.ERROR -> Triple("Erreur PHP", RoseStatus, RoseContainer)
                            PhpRuntimeStatus.UNAVAILABLE -> Triple("PHP indisponible", Gold700, Gold100)
                        }
                        Surface(
                            color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().testTag("php_runtime_status_card"),
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        "Moteur PHP local (Mikhmon)",
                                        style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    StatusPill(phpLabel, phpFg, phpBg)
                                }
                                Text(
                                    text = phpState.detail,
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

            // Outils Ajouter (ZIP) / Sauvegarder (fidèle à l'écran de référence)
            item {
                Text("Outils ZIP & Sauvegarde", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                Spacer(Modifier.height(6.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { importZipLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*")) },
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("websites_import_zip_button"),
                    ) {
                        Icon(Icons.Rounded.FileUpload, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Ajouter (ZIP)")
                    }
                    OutlinedButton(
                        onClick = {
                            pendingExportSite = null
                            exportBackupLauncher.launch("afrowebserv-sites-backup.zip")
                        },
                        enabled = sites.isNotEmpty(),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.weight(1f).testTag("websites_backup_all_button"),
                    ) {
                        Icon(Icons.Rounded.Archive, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(6.dp))
                        Text("Sauvegarder")
                    }
                }
            }

            if (hasDefaultMikhmonPwd) {
                item {
                    Surface(
                        color = Gold100,
                        border = BorderStroke(1.dp, Gold700.copy(alpha = 0.5f)),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Row(Modifier.padding(12.dp), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Warning, null, tint = Gold700)
                            Text(
                                "Un Mikhmon utilise encore le mot de passe 1234. Les autres applications du téléphone peuvent y accéder : changez-le.",
                                style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                color = Color(0xFF5A3800),
                            )
                        }
                    }
                }
            }

            item {
                Surface(
                    shape = RoundedCornerShape(14.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth().testTag("mikhmon_expected_diagnostic_card"),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            "Inspection des instances Mikhmon",
                            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold),
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                            expectedMikhmonNames.chunked(2).forEach { pair ->
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    pair.forEach { expected ->
                                        val found = expected.lowercase() in presentMikhmonLower
                                        StatusPill(
                                            label = (if (found) "✓ " else "✕ ") + expected,
                                            color = if (found) Emerald700 else Gold700,
                                            containerColor = if (found) Emerald100 else Gold100,
                                        )
                                    }
                                }
                            }
                        }
                        if (missingMikhmon.isNotEmpty()) {
                            Text(
                                "Absent(s) sur cet appareil : ${missingMikhmon.joinToString(", ")}. Aucune fausse instance créée — importez votre archive réelle avec « Ajouter (ZIP) ».",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    }
                }
            }

            item {
                Text("Dossiers réels hébergés (${sites.size})", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            }
            if (sites.isEmpty()) {
                item {
                    Surface(
                        shape = RoundedCornerShape(16.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Text(
                            "Aucun dossier présent. Importez une véritable archive Mikhmon avec « Ajouter (ZIP) » ou créez un site statique avec +.",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.padding(16.dp),
                        )
                    }
                }
            }
            items(sites, key = { "${it.rootLabel}:${it.folderName}" }) { site ->
                val isActive = settings.activeSiteFolder == site.folderName
                val (badgeLabel, badgeFg, badgeBg) = when {
                    !site.isValid -> Triple("Incomplet", RoseStatus, RoseContainer)
                    site.isMikhmon -> Triple("Mikhmon (${site.rootLabel})", Gold700, Gold100)
                    isActive -> Triple("Actif", Emerald700, Emerald100)
                    else -> Triple("${site.fileCount} fich.", Emerald700, Emerald100.copy(alpha = 0.7f))
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(
                        width = if (isActive) 1.5.dp else 1.dp,
                        color = when {
                            !site.isValid -> RoseStatus.copy(alpha = 0.7f)
                            isActive -> MaterialTheme.colorScheme.primary
                            else -> MaterialTheme.colorScheme.outlineVariant
                        },
                    ),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(site.folderName, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), fontFamily = JetBrainsMono)
                                Text(
                                    "${site.rootLabel}/ • ${site.fileCount} fichier(s) • ${formatBytes(site.totalSizeBytes)}",
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            StatusPill(badgeLabel, badgeFg, badgeBg)
                        }
                        if (site.isMikhmon) {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                StatusPill(
                                    label = if (site.hasConfigPhp) "config.php ✓" else "config.php ✕",
                                    color = if (site.hasConfigPhp) Emerald700 else RoseStatus,
                                    containerColor = if (site.hasConfigPhp) Emerald100 else RoseContainer,
                                )
                                StatusPill(
                                    label = if (site.hasVoucherPrint) "voucher/print.php ✓" else "tickets ✕",
                                    color = if (site.hasVoucherPrint) Emerald700 else Gold700,
                                    containerColor = if (site.hasVoucherPrint) Emerald100 else Gold100,
                                )
                            }
                            if (site.mikhmonSessions.isNotEmpty()) {
                                Text(
                                    "Sessions détectées : ${site.mikhmonSessions.joinToString(", ")}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                        if (site.diagnostic.isNotBlank()) {
                            Text(
                                site.diagnostic,
                                style = MaterialTheme.typography.bodySmall,
                                color = if (!site.isValid || site.hasDefaultMikhmonPassword) RoseStatus else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        if (site.files.isNotEmpty()) {
                            Text(
                                site.files.take(8).joinToString(" · ") + if (site.files.size > 8) " …" else "",
                                style = MaterialTheme.typography.labelSmall,
                                fontFamily = JetBrainsMono,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = {
                                    viewModel.openSite(site, onOpenBrowser)
                                },
                                modifier = Modifier.weight(1f).testTag("site_open_${site.folderName}"),
                            ) {
                                Icon(Icons.Rounded.Language, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Ouvrir")
                            }
                            OutlinedButton(
                                onClick = { filePickerTarget = site },
                                modifier = Modifier.weight(1f).testTag("site_edit_${site.folderName}"),
                            ) {
                                Icon(Icons.Rounded.Edit, null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Modifier")
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedButton(
                                onClick = { renamingSite = site },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f).testTag("site_rename_${site.folderName}"),
                            ) {
                                Icon(Icons.Rounded.DriveFileRenameOutline, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Renommer", maxLines = 1, style = MaterialTheme.typography.labelSmall)
                            }
                            OutlinedButton(
                                onClick = {
                                    pendingExportSite = site
                                    exportBackupLauncher.launch("${site.folderName}.zip")
                                },
                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp),
                                modifier = Modifier.weight(1f).testTag("site_export_${site.folderName}"),
                            ) {
                                Icon(Icons.Rounded.Archive, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("ZIP", maxLines = 1, style = MaterialTheme.typography.labelSmall)
                            }
                            IconButton(
                                onClick = { deletingSite = site },
                                modifier = Modifier.testTag("site_delete_${site.folderName}"),
                            ) {
                                Icon(Icons.Rounded.Delete, "Supprimer ${site.folderName}", tint = RoseStatus)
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

    filePickerTarget?.let { site ->
        val editable = remember(site) { viewModel.listEditableFiles(site.folderName, site.rootLabel) }
        var filter by remember(site) { mutableStateOf("") }
        val shown = remember(editable, filter) {
            if (filter.isBlank()) editable else editable.filter { it.contains(filter.trim(), ignoreCase = true) }
        }
        AlertDialog(
            onDismissRequest = { filePickerTarget = null },
            title = { Text("Fichiers de ${site.folderName} (${site.rootLabel})") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = filter,
                        onValueChange = { filter = it },
                        label = { Text("Filtrer (ex. config.php, print.php)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("site_file_filter_input"),
                    )
                    if (shown.isEmpty()) {
                        Text("Aucun fichier texte modifiable (<= 500 Ko) ne correspond.")
                    } else {
                        LazyColumn(modifier = Modifier.height(240.dp)) {
                            items(shown) { rel ->
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(vertical = 3.dp)
                                        .clickable {
                                            filePickerTarget = null
                                            editingTarget = Triple(site.rootLabel, site.folderName, rel)
                                        },
                                ) {
                                    Text(
                                        rel,
                                        fontFamily = JetBrainsMono,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(12.dp),
                                    )
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { filePickerTarget = null }) { Text("Fermer") } },
        )
    }

    editingTarget?.let { (rootLabel, folder, file) ->
        var text by remember(rootLabel, folder, file) { mutableStateOf(viewModel.readSiteFile(folder, file, rootLabel)) }
        val isConfigPhp = file.endsWith("config.php", ignoreCase = true)
        AlertDialog(
            onDismissRequest = { editingTarget = null },
            title = { Text("$folder / $file") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (isConfigPhp) {
                        Surface(
                            shape = RoundedCornerShape(10.dp),
                            color = Gold100,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                "Fichier de configuration Mikhmon : exportez d’abord une sauvegarde ZIP avant de modifier vos routeurs ou identifiants.",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color(0xFF5A3800),
                                modifier = Modifier.padding(8.dp),
                            )
                        }
                    }
                    OutlinedTextField(
                        value = text,
                        onValueChange = { text = it },
                        modifier = Modifier.fillMaxWidth().height(250.dp).testTag("site_file_editor_input"),
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = JetBrainsMono),
                    )
                }
            },
            dismissButton = { TextButton(onClick = { editingTarget = null }) { Text("Fermer") } },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.saveSiteFile(folder, file, text, rootLabel)
                        editingTarget = null
                    },
                    modifier = Modifier.testTag("site_file_save_button"),
                ) { Text("Enregistrer") }
            },
        )
    }

    renamingSite?.let { site ->
        var nextName by remember(site) { mutableStateOf(site.folderName) }
        AlertDialog(
            onDismissRequest = { renamingSite = null },
            title = { Text("Renommer « ${site.folderName} »") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Sauvegardez d’abord le dossier si c’est une instance Mikhmon active.", style = MaterialTheme.typography.bodySmall)
                    OutlinedTextField(
                        value = nextName,
                        onValueChange = { nextName = it },
                        label = { Text("Nouveau nom") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("site_rename_input"),
                    )
                }
            },
            dismissButton = { TextButton(onClick = { renamingSite = null }) { Text("Annuler") } },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.renameLocalSite(site.folderName, nextName, site.rootLabel)
                        renamingSite = null
                    },
                    modifier = Modifier.testTag("site_rename_confirm_button"),
                ) { Text("Renommer") }
            },
        )
    }

    deletingSite?.let { target ->
        var typedConfirm by remember(target) { mutableStateOf("") }
        val canDelete = if (target.isMikhmon) typedConfirm.trim() == target.folderName else true
        AlertDialog(
            onDismissRequest = { deletingSite = null },
            title = { Text("Supprimer « ${target.folderName} » ?") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (target.isMikhmon) {
                            "Cette action supprimera définitivement l’instance Mikhmon (${target.rootLabel}/${target.folderName}, ${target.fileCount} fichiers)" +
                                (if (target.mikhmonSessions.isNotEmpty()) ", y compris ses ${target.mikhmonSessions.size} session(s) : ${target.mikhmonSessions.joinToString(", ")}" else ", y compris ses routeurs et include/config.php") +
                                ". Effectuez une sauvegarde ZIP avant de confirmer."
                        } else {
                            "Cette action supprimera définitivement le dossier « ${target.folderName} » (${target.rootLabel}/) et ses ${target.fileCount} fichier(s)."
                        }
                    )
                    if (target.isMikhmon) {
                        OutlinedTextField(
                            value = typedConfirm,
                            onValueChange = { typedConfirm = it },
                            label = { Text("Tapez « ${target.folderName} » pour confirmer") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("site_delete_confirm_input"),
                        )
                    }
                }
            },
            dismissButton = { TextButton(onClick = { deletingSite = null }) { Text("Annuler") } },
            confirmButton = {
                Button(
                    enabled = canDelete,
                    colors = ButtonDefaults.buttonColors(containerColor = RoseStatus),
                    onClick = {
                        viewModel.deleteLocalSite(target.folderName, target.rootLabel)
                        deletingSite = null
                    },
                    modifier = Modifier.testTag("site_delete_confirm_button"),
                ) { Text(if (target.isMikhmon) "Supprimer définitivement" else "Supprimer") }
            },
        )
    }
}
