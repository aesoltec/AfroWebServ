package com.example.ui.screens

import android.content.Intent
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.BatterySaver
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material.icons.rounded.FileDownload
import androidx.compose.material.icons.rounded.FileUpload
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.MoreVert
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.FilledTonalButton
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.MainViewModel
import com.example.R
import com.example.data.RouterEntity
import com.example.server.ServerState
import com.example.server.ServerStatus
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald600
import com.example.ui.theme.Emerald700
import com.example.ui.theme.Emerald800
import com.example.ui.theme.Emerald900
import com.example.ui.theme.Gold100
import com.example.ui.theme.Gold400
import com.example.ui.theme.Gold500
import com.example.ui.theme.Gold700
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.RoseStatus
import kotlinx.coroutines.launch

@Composable
fun HomeScreen(
    viewModel: MainViewModel,
    serverState: ServerState,
    routers: List<RouterEntity>,
    prefillRouter: RouterEntity?,
    onOpenSetupWizard: () -> Unit,
    onOpenRouterManager: (RouterEntity) -> Unit,
    onOpenWebFig: (String) -> Unit,
    onOpenWebSites: () -> Unit,
    onOpenPortalBuilder: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenAntennas: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var showRouterDialog by remember(prefillRouter) { mutableStateOf(prefillRouter != null) }
    var editingRouter by remember(prefillRouter) { mutableStateOf(prefillRouter) }
    var replaceOnImport by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null) {
            scope.launch {
                val json = viewModel.buildExportJson()
                viewModel.writeUriText(context, uri, json) { ok ->
                    viewModel.notify(if (ok) "Routeurs exportés avec succès" else "Échec de l'export")
                }
            }
        }
    }

    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val content = runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (content != null) {
                viewModel.importRoutersFromJson(content, replaceOnImport)
            } else {
                viewModel.notify("Impossible de lire le fichier sélectionné")
            }
        }
    }

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
        contentPadding = PaddingValues(bottom = 24.dp),
    ) {
        // Emerald Header + Live HTTP Server Control
        item {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(
                        Brush.verticalGradient(listOf(Emerald900, Emerald700, Emerald600)),
                        shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp),
                    )
                    .padding(start = 18.dp, end = 18.dp, bottom = 22.dp)
                    .statusBarsPadding()
                    .padding(top = 10.dp),
            ) {
                Column {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val previewLogo = if (LocalInspectionMode.current) painterResource(R.drawable.ic_afrowebserv_fg) else null
                        AsyncImage(
                            model = R.drawable.ic_afrowebserv_fg,
                            contentDescription = "Logo AfroWebServ",
                            placeholder = previewLogo,
                            error = previewLogo,
                            modifier = Modifier
                                .size(48.dp)
                                .clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Crop,
                        )
                        Spacer(Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "AfroWebServ",
                                style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.ExtraBold),
                                color = Color.White,
                            )
                            Text(
                                text = "AESOLTEC AFRIQUE • Suite réseau",
                                style = MaterialTheme.typography.labelMedium,
                                color = Gold400,
                            )
                        }
                        IconButton(
                            onClick = {
                                runCatching {
                                    context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
                                }.onFailure {
                                    viewModel.notify("Ouvrez Paramètres > Batterie > AfroWebServ > Aucune restriction")
                                }
                            },
                            modifier = Modifier.testTag("home_battery_button"),
                        ) {
                            Icon(
                                Icons.Rounded.BatterySaver,
                                contentDescription = "Empêcher Android d'arrêter le serveur",
                                tint = Color.White,
                            )
                        }
                    }

                    Spacer(Modifier.height(16.dp))

                    // Live Server Control Panel Card
                    var showServerConfig by remember { mutableStateOf(false) }
                    var inlinePort by remember(serverState.port) { mutableStateOf(serverState.port.toString()) }
                    var inlineLan by remember(serverState.bindLan) { mutableStateOf(serverState.bindLan) }

                    Surface(
                        shape = RoundedCornerShape(20.dp),
                        color = Color.White.copy(alpha = 0.14f),
                        border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(modifier = Modifier.padding(14.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                val (statusText, dotColor, bgColor) = when (serverState.status) {
                                    ServerStatus.RUNNING -> Triple("Serveur actif", Emerald700, Emerald100)
                                    ServerStatus.STARTING -> Triple("Démarrage…", Gold700, Gold100)
                                    ServerStatus.ERROR -> Triple("Erreur port", RoseStatus, RoseContainer)
                                    ServerStatus.STOPPED -> Triple("Serveur arrêté", Color(0xFF4F645B), Color(0xFFEAF0EC))
                                }
                                StatusPill(label = statusText, color = dotColor, containerColor = bgColor)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text(
                                        text = "${serverState.requestCount} req.",
                                        style = MaterialTheme.typography.labelMedium,
                                        color = Color.White.copy(alpha = 0.9f),
                                    )
                                    androidx.compose.material3.TextButton(
                                        onClick = { showServerConfig = !showServerConfig },
                                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                    ) {
                                        Text(
                                            text = if (showServerConfig) "Fermer" else "Port ${serverState.port}",
                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                            color = Gold400,
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                text = serverState.displayUrl,
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.titleMedium,
                                color = Color.White,
                            )
                            Text(
                                text = if (serverState.bindLan) "LAN : ${serverState.lanUrl ?: "non détecté"} • Local + réseau"
                                else "Mode sécurisé : local uniquement (127.0.0.1)",
                                style = MaterialTheme.typography.bodySmall,
                                color = Color.White.copy(alpha = 0.85f),
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                text = "Racine : /www/${serverState.activeSite} (${serverState.activeSiteFileCount} fich. • ${com.example.ui.components.formatBytes(serverState.activeSiteSizeBytes)})",
                                fontFamily = JetBrainsMono,
                                style = MaterialTheme.typography.labelSmall,
                                color = Gold100,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            if (showServerConfig) {
                                Spacer(Modifier.height(10.dp))
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = Color.Black.copy(alpha = 0.22f),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                            OutlinedTextField(
                                                value = inlinePort,
                                                onValueChange = { inlinePort = it.filter(Char::isDigit).take(5) },
                                                label = { Text("Port", color = Color.White.copy(alpha = 0.8f)) },
                                                singleLine = true,
                                                modifier = Modifier.weight(1f).testTag("home_server_port_input"),
                                                textStyle = MaterialTheme.typography.bodyMedium.copy(color = Color.White, fontFamily = JetBrainsMono),
                                            )
                                            androidx.compose.material3.Switch(
                                                checked = inlineLan,
                                                onCheckedChange = { inlineLan = it },
                                            )
                                            Text("LAN", style = MaterialTheme.typography.labelSmall, color = Color.White)
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.fillMaxWidth()) {
                                            listOf(8080, 8081, 8888).forEach { p ->
                                                OutlinedButton(
                                                    onClick = { inlinePort = p.toString() },
                                                    contentPadding = PaddingValues(horizontal = 8.dp, vertical = 2.dp),
                                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.4f)),
                                                    modifier = Modifier.weight(1f),
                                                ) {
                                                    Text(p.toString(), style = MaterialTheme.typography.labelSmall, color = Color.White)
                                                }
                                            }
                                            Button(
                                                onClick = {
                                                    val p = (inlinePort.toIntOrNull() ?: 8080).coerceIn(1024, 65535)
                                                    viewModel.updateServerSettings(p, inlineLan)
                                                    showServerConfig = false
                                                },
                                                colors = ButtonDefaults.buttonColors(containerColor = Gold400, contentColor = Emerald900),
                                                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 2.dp),
                                                modifier = Modifier.testTag("home_server_apply_port_button"),
                                            ) {
                                                Text("OK", style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                            }
                                        }
                                    }
                                }
                            }
                            if (serverState.errorMessage != null) {
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    text = serverState.errorMessage,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Gold100,
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                val isRunning = serverState.status == ServerStatus.RUNNING ||
                                    serverState.status == ServerStatus.STARTING
                                Button(
                                    onClick = { viewModel.toggleServer() },
                                    colors = ButtonDefaults.buttonColors(
                                        containerColor = if (isRunning) Color(0xFFD32F2F) else Gold400,
                                        contentColor = if (isRunning) Color.White else Emerald900,
                                    ),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(1f).testTag("home_server_toggle_button"),
                                ) {
                                    Icon(
                                        if (isRunning) Icons.Rounded.Stop else Icons.Rounded.PlayArrow,
                                        contentDescription = null,
                                        modifier = Modifier.size(20.dp),
                                    )
                                    Spacer(Modifier.width(4.dp))
                                    Text(if (isRunning) "Arrêter" else "Démarrer")
                                }
                                OutlinedButton(
                                    onClick = {
                                        if (!isRunning) viewModel.toggleServer()
                                        onOpenWebFig(serverState.displayUrl)
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.weight(0.9f).testTag("home_preview_site_button"),
                                ) {
                                    Icon(Icons.Rounded.Language, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Aperçu")
                                }
                                OutlinedButton(
                                    onClick = onOpenWebSites,
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.55f)),
                                    shape = RoundedCornerShape(12.dp),
                                    contentPadding = PaddingValues(horizontal = 10.dp),
                                    modifier = Modifier.testTag("home_server_panel_button"),
                                ) {
                                    Icon(Icons.Rounded.Web, contentDescription = "Panneau serveur HTTP", modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }

        // Primary Hero Action: Configurer un MikroTik (explicitly requested on Home!)
        item {
            Spacer(Modifier.height(16.dp))
            ElevatedCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp)
                    .testTag("home_setup_wizard_card")
                    .clickable(onClick = onOpenSetupWizard),
                shape = RoundedCornerShape(22.dp),
                elevation = CardDefaults.elevatedCardElevation(defaultElevation = 4.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
            ) {
                Row(
                    modifier = Modifier.padding(14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val previewHero = if (LocalInspectionMode.current) painterResource(R.drawable.img_hero_network) else null
                    AsyncImage(
                        model = R.drawable.img_hero_network,
                        contentDescription = "Configuration MikroTik",
                        placeholder = previewHero,
                        error = previewHero,
                        modifier = Modifier
                            .size(width = 96.dp, height = 74.dp)
                            .clip(RoundedCornerShape(14.dp)),
                        contentScale = ContentScale.Crop,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        StatusPill("Assistant A à Z", Gold700, Gold100)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            text = "Configurer un MikroTik",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                        Text(
                            text = "Bridge, Hotspot, PPPoE, NTP, anti-partage TTL & script .rsc",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 2,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Icon(
                        Icons.Rounded.AutoFixHigh,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                }
            }
        }

        // Quick Tools Row
        item {
            Spacer(Modifier.height(16.dp))
            Text(
                text = "Accès rapides",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 6.dp),
            )
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickChipCard("Sites locaux", Icons.Rounded.Web, Modifier.weight(1f), "quick_sites", onOpenWebSites)
                QuickChipCard("Portail & Tickets", Icons.Rounded.ConfirmationNumber, Modifier.weight(1f), "quick_portal", onOpenPortalBuilder)
            }
            Spacer(Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                QuickChipCard("Scanner IP", Icons.Rounded.TravelExplore, Modifier.weight(1f), "quick_scanner", onOpenScanner)
                QuickChipCard("Antennes", Icons.Rounded.SettingsInputAntenna, Modifier.weight(1f), "quick_antennas", onOpenAntennas)
            }
        }

        // Saved MikroTik Routers Section
        item {
            Spacer(Modifier.height(20.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(
                    text = "Mes routeurs (${routers.size})",
                    style = MaterialTheme.typography.titleMedium,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                    IconButton(
                        onClick = { importLauncher.launch(arrayOf("application/json", "*/*")) },
                        modifier = Modifier.testTag("home_import_routers_button"),
                    ) {
                        Icon(Icons.Rounded.FileUpload, contentDescription = "Importer routeurs JSON")
                    }
                    IconButton(
                        onClick = { exportLauncher.launch("routeurs-afrowebserv.json") },
                        enabled = routers.isNotEmpty(),
                        modifier = Modifier.testTag("home_export_routers_button"),
                    ) {
                        Icon(Icons.Rounded.FileDownload, contentDescription = "Exporter routeurs JSON")
                    }
                    FilledTonalButton(
                        onClick = {
                            editingRouter = null
                            showRouterDialog = true
                        },
                        modifier = Modifier.testTag("home_add_router_button"),
                    ) {
                        Icon(Icons.Rounded.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Ajouter")
                    }
                }
            }
            if (routers.isNotEmpty()) {
                Row(
                    modifier = Modifier.padding(horizontal = 16.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Checkbox(checked = replaceOnImport, onCheckedChange = { replaceOnImport = it })
                    Text("Remplacer les doublons lors d’un import JSON", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        if (routers.isEmpty()) {
            item {
                Spacer(Modifier.height(8.dp))
                EmptyStateCard(
                    icon = Icons.Rounded.Router,
                    title = "Aucun routeur enregistré",
                    message = "Ajoutez un routeur MikroTik manuellement, importez un JSON AfroWebServ ou lancez le Scanner IP / MNDP.",
                    actionLabel = "Ajouter un routeur",
                    onAction = {
                        editingRouter = null
                        showRouterDialog = true
                    },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        } else {
            items(routers, key = { it.id }) { router ->
                Spacer(Modifier.height(10.dp))
                RouterCard(
                    router = router,
                    onManage = { onOpenRouterManager(router) },
                    onWebFig = { onOpenWebFig("http://${router.host}") },
                    onEdit = {
                        editingRouter = router
                        showRouterDialog = true
                    },
                    onDelete = { viewModel.deleteRouter(router.id) },
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }

    if (showRouterDialog) {
        RouterFormDialog(
            initial = editingRouter,
            onDismiss = {
                showRouterDialog = false
                viewModel.stagePrefillRouter(null)
            },
            onSave = {
                viewModel.saveRouter(it)
                showRouterDialog = false
            },
        )
    }
}

@Composable
private fun QuickChipCard(
    label: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    modifier: Modifier,
    tag: String,
    onClick: () -> Unit,
) {
    ElevatedCard(
        modifier = modifier
            .testTag(tag)
            .clickable(onClick = onClick),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer),
                contentAlignment = Alignment.Center,
            ) {
                Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
            }
            Spacer(Modifier.width(10.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
private fun RouterCard(
    router: RouterEntity,
    onManage: () -> Unit,
    onWebFig: () -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    var menuExpanded by remember { mutableStateOf(false) }
    ElevatedCard(
        modifier = modifier
            .fillMaxWidth()
            .testTag("router_card_${router.id}")
            .clickable(onClick = onManage),
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.elevatedCardElevation(defaultElevation = 2.dp),
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(
                    modifier = Modifier
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(MaterialTheme.colorScheme.primaryContainer),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Rounded.Router, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                }
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(router.sessionName, style = MaterialTheme.typography.titleMedium)
                    Text(
                        "${router.host}:${router.apiPort} • ${router.hotspotName}",
                        style = MaterialTheme.typography.bodySmall,
                        fontFamily = JetBrainsMono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box {
                    IconButton(onClick = { menuExpanded = true }) {
                        Icon(Icons.Rounded.MoreVert, contentDescription = "Actions du routeur")
                    }
                    DropdownMenu(expanded = menuExpanded, onDismissRequest = { menuExpanded = false }) {
                        DropdownMenuItem(
                            text = { Text("Modifier") },
                            leadingIcon = { Icon(Icons.Rounded.Edit, null) },
                            onClick = {
                                menuExpanded = false
                                onEdit()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Ouvrir WebFig") },
                            leadingIcon = { Icon(Icons.Rounded.Public, null) },
                            onClick = {
                                menuExpanded = false
                                onWebFig()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("Supprimer", color = MaterialTheme.colorScheme.error) },
                            leadingIcon = { Icon(Icons.Rounded.Delete, null, tint = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuExpanded = false
                                onDelete()
                            },
                        )
                    }
                }
            }
            Spacer(Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onManage,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("Hotspot & PPP")
                }
                OutlinedButton(
                    onClick = onWebFig,
                    modifier = Modifier.weight(1f),
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("WebFig")
                }
            }
        }
    }
}

@Composable
fun RouterFormDialog(
    initial: RouterEntity?,
    onDismiss: () -> Unit,
    onSave: (RouterEntity) -> Unit,
) {
    var session by remember { mutableStateOf(initial?.sessionName ?: "") }
    var hotspot by remember { mutableStateOf(initial?.hotspotName ?: "") }
    var host by remember { mutableStateOf(initial?.host ?: "192.168.88.1") }
    var port by remember { mutableStateOf((initial?.apiPort ?: 8728).toString()) }
    var user by remember { mutableStateOf(initial?.username ?: "admin") }
    var pass by remember { mutableStateOf(initial?.password ?: "") }
    var dns by remember { mutableStateOf(initial?.dnsName ?: "wifi.zone") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (initial == null || initial.id == 0L) "Ajouter un routeur" else "Modifier le routeur") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(session, { session = it }, label = { Text("Nom de session") }, singleLine = true)
                OutlinedTextField(hotspot, { hotspot = it }, label = { Text("Nom du Hotspot") }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(host, { host = it }, label = { Text("IP / VPN") }, singleLine = true, modifier = Modifier.weight(2f))
                    OutlinedTextField(port, { port = it.filter(Char::isDigit) }, label = { Text("Port") }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(user, { user = it }, label = { Text("Utilisateur API") }, singleLine = true)
                OutlinedTextField(pass, { pass = it }, label = { Text("Mot de passe") }, singleLine = true)
                OutlinedTextField(dns, { dns = it }, label = { Text("DNS Hotspot") }, singleLine = true)
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Annuler") } },
        confirmButton = {
            Button(
                onClick = {
                    val s = session.trim().ifEmpty { host.trim() }
                    onSave(
                        RouterEntity(
                            id = initial?.id ?: 0L,
                            sessionName = s,
                            hotspotName = hotspot.trim().ifEmpty { s },
                            host = host.trim(),
                            apiPort = port.toIntOrNull()?.coerceIn(1, 65535) ?: 8728,
                            username = user.trim().ifEmpty { "admin" },
                            password = pass,
                            dnsName = dns.trim().ifEmpty { "wifi.zone" },
                        )
                    )
                },
                enabled = host.isNotBlank(),
            ) {
                Text("Enregistrer")
            }
        },
    )
}
