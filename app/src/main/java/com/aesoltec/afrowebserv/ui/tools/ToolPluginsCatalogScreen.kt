package com.aesoltec.afrowebserv.ui.tools

import android.content.ActivityNotFoundException
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aesoltec.afrowebserv.data.storage.ToolExecutionEntity
import com.aesoltec.afrowebserv.data.tools.ExecutionMode
import com.aesoltec.afrowebserv.data.tools.SshConnectionConfig
import com.aesoltec.afrowebserv.data.tools.ToolCategory
import com.aesoltec.afrowebserv.data.tools.ToolDefinition
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ToolPluginsScreen(
    onNavigateBack: () -> Unit,
    onOpenHelp: () -> Unit = {},
    onShowToast: (String) -> Unit = {},
    viewModel: ToolPluginsViewModel = viewModel()
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshProfiles()
    }
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val history by viewModel.historyList.collectAsStateWithLifecycle()
    val scopes by viewModel.savedScopes.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val coroutineScope = rememberCoroutineScope()

    var showSshDialog by remember { mutableStateOf(false) }

    val importJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.importCustomProfileUri(uri)
        }
    }

    val createPdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri ->
        if (uri != null) {
            viewModel.writePdfToUri(uri) { ok ->
                Toast.makeText(
                    context,
                    if (ok) "Rapport PDF enregistré." else "Échec d'enregistrement du PDF.",
                    Toast.LENGTH_SHORT
                ).show()
            }
        }
    }

    val activeTool = uiState.activeTool
    if (activeTool != null) {
        ToolExecutionScreen(
            tool = activeTool,
            uiState = uiState,
            savedScopes = scopes,
            onBack = { viewModel.closeTool() },
            onParamChange = viewModel::updateParameter,
            onAuthorizationChange = viewModel::setAuthorizationConfirmed,
            onScopeSelected = viewModel::selectScope,
            onExecute = { viewModel.executeActiveTool() },
            onStop = { viewModel.stopExecution() },
            onTabSelected = viewModel::selectRunTab,
            onConfigureSsh = { showSshDialog = true },
            onSharePdf = {
                coroutineScope.launch {
                    val intent = viewModel.buildPdfShareIntent()
                    if (intent != null) {
                        try {
                            context.startActivity(Intent.createChooser(intent, "Partager le rapport PDF"))
                        } catch (_: ActivityNotFoundException) {
                            onShowToast("Aucune application disponible pour partager le PDF.")
                        }
                    } else {
                        onShowToast("Aucun rapport structuré à exporter.")
                    }
                }
            },
            onSavePdf = {
                val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date())
                createPdfLauncher.launch("rapport-${activeTool.id}-$stamp.pdf")
            }
        )
    } else {
        Scaffold(
            containerColor = AfroBackground,
            contentWindowInsets = WindowInsets(0),
            topBar = {
                TopAppBar(
                    title = {
                        Column {
                            Text("Profils d'Outils", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                            Text(
                                "${uiState.tools.size} plugins JSON · Natif, ARM64 & SSH",
                                fontSize = 11.sp,
                                color = AfroTextMuted
                            )
                        }
                    },
                    navigationIcon = {
                        IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("tools_back_button")) {
                            Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                        }
                    },
                    actions = {
                        IconButton(
                            onClick = { showSshDialog = true },
                            modifier = Modifier.testTag("tools_ssh_config_button")
                        ) {
                            Icon(
                                Icons.Default.VpnKey,
                                contentDescription = "Configurer profil SSH",
                                tint = if (uiState.sshConfig.isConfigured) AfroGreenPrimary else AfroOrange
                            )
                        }
                        IconButton(
                            onClick = {
                                importJsonLauncher.launch(
                                    arrayOf(
                                        "application/json",
                                        "application/zip",
                                        "application/x-zip-compressed",
                                        "text/*",
                                        "application/octet-stream"
                                    )
                                )
                            },
                            modifier = Modifier.testTag("tools_import_json_button")
                        ) {
                            Icon(Icons.Default.UploadFile, contentDescription = "Importer un profil JSON ou ZIP")
                        }
                        IconButton(
                            onClick = onOpenHelp,
                            modifier = Modifier.testTag("tools_help_button")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "Aide et documentation JSON")
                        }
                    },
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                    modifier = Modifier.statusBarsPadding()
                )
            }
        ) { innerPadding ->
            val filteredTools = remember(uiState.tools, uiState.selectedCategory, uiState.searchQuery) {
                val q = uiState.searchQuery.trim().lowercase(Locale.ROOT)
                uiState.tools.filter { tool ->
                    (uiState.selectedCategory == null || tool.category == uiState.selectedCategory) &&
                        (q.isEmpty() ||
                            tool.name.lowercase(Locale.ROOT).contains(q) ||
                            tool.description.lowercase(Locale.ROOT).contains(q) ||
                            tool.category.displayName.lowercase(Locale.ROOT).contains(q) ||
                            tool.executionMode.badgeLabel.lowercase(Locale.ROOT).contains(q))
                }
            }

            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .windowInsetsPadding(WindowInsets.navigationBars)
                    .testTag("tool_plugins_catalog_list"),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                item {
                    SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                        SegmentedButton(
                            selected = uiState.catalogTab == ToolCatalogTab.TOOLS,
                            onClick = { viewModel.selectCatalogTab(ToolCatalogTab.TOOLS) },
                            shape = SegmentedButtonDefaults.itemShape(0, 3),
                            icon = { Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("tab_tools_catalog")
                        ) {
                            Text("Outils (${uiState.tools.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        SegmentedButton(
                            selected = uiState.catalogTab == ToolCatalogTab.DEPLOYMENT,
                            onClick = { viewModel.selectCatalogTab(ToolCatalogTab.DEPLOYMENT) },
                            shape = SegmentedButtonDefaults.itemShape(1, 3),
                            icon = { Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("tab_tools_deployment")
                        ) {
                            Text("Déploiement", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                        SegmentedButton(
                            selected = uiState.catalogTab == ToolCatalogTab.HISTORY,
                            onClick = { viewModel.selectCatalogTab(ToolCatalogTab.HISTORY) },
                            shape = SegmentedButtonDefaults.itemShape(2, 3),
                            icon = { Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp)) },
                            modifier = Modifier.testTag("tab_tools_history")
                        ) {
                            Text("Historique (${history.size})", maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }

                uiState.bannerMessage?.let { msg ->
                    item {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = AfroGreenPrimary.copy(alpha = 0.1f),
                            border = BorderStroke(1.dp, AfroGreenPrimary.copy(alpha = 0.35f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(msg, fontSize = 12.sp, color = AfroTextInk, modifier = Modifier.weight(1f))
                                IconButton(onClick = { viewModel.clearBanner() }) {
                                    Icon(Icons.Default.Clear, contentDescription = "Fermer le message")
                                }
                            }
                        }
                    }
                }

                if (uiState.catalogTab == ToolCatalogTab.TOOLS) {
                    item {
                        OutlinedTextField(
                            value = uiState.searchQuery,
                            onValueChange = viewModel::updateSearchQuery,
                            placeholder = { Text("Filtrer par outil, catégorie ou moteur…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AfroGreenPrimary) },
                            trailingIcon = {
                                if (uiState.searchQuery.isNotEmpty()) {
                                    IconButton(onClick = { viewModel.updateSearchQuery("") }) {
                                        Icon(Icons.Default.Clear, contentDescription = "Effacer")
                                    }
                                }
                            },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("tools_search_input")
                        )
                    }

                    item {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            item {
                                FilterChip(
                                    selected = uiState.selectedCategory == null,
                                    onClick = { viewModel.selectCategory(null) },
                                    label = { Text("Toutes") },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AfroGreenPrimary,
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("filter_cat_all")
                                )
                            }
                            items(ToolCategory.entries) { category ->
                                FilterChip(
                                    selected = uiState.selectedCategory == category,
                                    onClick = {
                                        viewModel.selectCategory(if (uiState.selectedCategory == category) null else category)
                                    },
                                    label = { Text(category.displayName) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = categoryColor(category),
                                        selectedLabelColor = Color.White
                                    ),
                                    modifier = Modifier.testTag("filter_cat_${category.name.lowercase(Locale.ROOT)}")
                                )
                            }
                        }
                    }

                    if (filteredTools.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.Search, contentDescription = null, tint = AfroTextMuted, modifier = Modifier.size(32.dp))
                                    Spacer(Modifier.height(8.dp))
                                    Text("Aucun profil d'outil pour ce filtre.", fontWeight = FontWeight.Bold, color = AfroTextInk)
                                    Text("Importez un JSON dans assets/tools ou modifiez le filtre.", fontSize = 12.sp, color = AfroTextMuted)
                                }
                            }
                        }
                    } else {
                        items(filteredTools, key = { it.id }) { tool ->
                            ToolPluginCard(
                                tool = tool,
                                sshConfigured = uiState.sshConfig.isConfigured,
                                onClick = { viewModel.openTool(tool) }
                            )
                        }
                    }

                    item(key = "deployment_provisioning_section") {
                        Spacer(Modifier.height(4.dp))
                        DeploymentProvisioningSection()
                    }
                } else if (uiState.catalogTab == ToolCatalogTab.DEPLOYMENT) {
                    item(key = "deployment_tab_section") {
                        DeploymentProvisioningSection()
                    }
                    item(key = "deployment_tab_help_card") {
                        OutlinedButton(
                            onClick = onOpenHelp,
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_deployment_tab_open_help")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Documentation & Exemples JSON (.json / custom_tools)")
                        }
                    }
                } else {
                    if (history.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier.padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally
                                ) {
                                    Icon(Icons.Default.History, contentDescription = null, tint = AfroTextMuted, modifier = Modifier.size(32.dp))
                                    Spacer(Modifier.height(8.dp))
                                    Text("Historique Room vide", fontWeight = FontWeight.Bold, color = AfroTextInk)
                                    Text(
                                        "Chaque diagnostic exécuté est enregistré hors-ligne dans Room.",
                                        fontSize = 12.sp,
                                        color = AfroTextMuted
                                    )
                                }
                            }
                        }
                    } else {
                        item {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    "Exécutions enregistrées hors-ligne",
                                    fontWeight = FontWeight.Bold,
                                    color = AfroTextInk
                                )
                                TextButton(onClick = { viewModel.clearHistory() }) {
                                    Text("Tout effacer", color = AfroError)
                                }
                            }
                        }
                        items(history, key = { it.id }) { item ->
                            HistoryExecutionCard(
                                entry = item,
                                onOpen = { viewModel.openHistoryEntry(item) },
                                onDelete = { viewModel.deleteHistoryEntry(item.id) }
                            )
                        }
                    }
                }
            }
        }
    }

    if (showSshDialog) {
        SshProfileConfigDialog(
            initial = uiState.sshConfig,
            onDismiss = { showSshDialog = false },
            onSave = { cfg ->
                viewModel.saveSshConfig(cfg)
                showSshDialog = false
            },
            onClear = {
                viewModel.clearSshConfig()
                showSshDialog = false
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ToolPluginCard(
    tool: ToolDefinition,
    sshConfigured: Boolean,
    onClick: () -> Unit
) {
    val accent = categoryColor(tool.category)
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("tool_plugin_card_${tool.id}")
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(46.dp)
                    .background(accent.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = categoryIcon(tool.category),
                    contentDescription = null,
                    tint = accent,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(tool.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
                Spacer(Modifier.height(4.dp))
                Text(tool.description, fontSize = 12.sp, lineHeight = 16.sp, color = AfroTextMuted, maxLines = 3, overflow = TextOverflow.Ellipsis)
                Spacer(Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BadgeChip(tool.category.displayName, accent)
                    BadgeChip(tool.executionMode.badgeLabel, modeColor(tool.executionMode))
                    BadgeChip(tool.outputFormat.displayName, AfroTextMuted)
                    if (tool.executionMode == ExecutionMode.REMOTE_SSH && !sshConfigured) {
                        BadgeChip("Autonome (Repli Natif)", AfroSuccess)
                    } else if (tool.executionMode == ExecutionMode.LOCAL_BINARY_ARM64) {
                        BadgeChip("Repli Natif si absent", AfroInfo)
                    }
                }
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = AfroTextMuted)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HistoryExecutionCard(
    entry: ToolExecutionEntity,
    onOpen: () -> Unit,
    onDelete: () -> Unit
) {
    val dateLabel = remember(entry.executedAtMs) {
        SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(Date(entry.executedAtMs))
    }
    val scoreColor = when {
        entry.scorePercent >= 80 -> AfroSuccess
        entry.scorePercent >= 50 -> AfroOrange
        else -> AfroError
    }
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onOpen)
            .testTag("history_entry_${entry.id}")
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(entry.toolName, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                Text(
                    "Cible : ${entry.targetSummary} · $dateLabel (${entry.durationMs} ms)",
                    fontSize = 12.sp,
                    color = AfroTextMuted
                )
                Spacer(Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    BadgeChip("Score ${entry.scorePercent}/100", scoreColor)
                    BadgeChip("${entry.findingsCount} constat(s)", AfroInfo)
                    BadgeChip(entry.status, AfroTextMuted)
                }
            }
            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Supprimer l'entrée", tint = AfroTextMuted)
            }
        }
    }
}

@Composable
internal fun SshProfileConfigDialog(
    initial: SshConnectionConfig,
    onDismiss: () -> Unit,
    onSave: (SshConnectionConfig) -> Unit,
    onClear: () -> Unit
) {
    var host by remember(initial) { mutableStateOf(initial.host) }
    var portStr by remember(initial) { mutableStateOf(initial.port.toString()) }
    var username by remember(initial) { mutableStateOf(initial.username.ifBlank { "root" }) }
    var privateKeyPem by remember(initial) { mutableStateOf(initial.privateKeyPem) }
    var passphrase by remember(initial) { mutableStateOf(initial.passphrase) }
    var fingerprint by remember(initial) { mutableStateOf(initial.expectedHostFingerprintSha256) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Profil SSH Distant (Keystore)", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    "La clé privée est chiffrée via Android Keystore (AES-256-GCM) et vérifie l'empreinte TOFU SHA-256 du serveur.",
                    fontSize = 12.sp,
                    color = AfroTextMuted
                )
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Hôte / IP Linux", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    placeholder = { Text("192.168.10.20", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = portStr,
                        onValueChange = { portStr = it.filter { ch -> ch.isDigit() } },
                        label = { Text("Port", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(0.35f)
                    )
                    OutlinedTextField(
                        value = username,
                        onValueChange = { username = it },
                        label = { Text("Utilisateur", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(0.65f)
                    )
                }
                OutlinedTextField(
                    value = privateKeyPem,
                    onValueChange = { privateKeyPem = it },
                    label = { Text("Clé privée SSH (OpenSSH / PEM)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    placeholder = { Text("-----BEGIN OPENSSH PRIVATE KEY-----", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    minLines = 3,
                    maxLines = 5,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = passphrase,
                    onValueChange = { passphrase = it },
                    label = { Text("Phrase secrète (optionnelle)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = fingerprint,
                    onValueChange = { fingerprint = it },
                    label = { Text("Empreinte hôte SHA256 (TOFU auto si vide)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    placeholder = { Text("SHA256:...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        SshConnectionConfig(
                            host = host.trim(),
                            port = portStr.toIntOrNull()?.coerceIn(1, 65535) ?: 22,
                            username = username.trim(),
                            privateKeyPem = privateKeyPem.trim(),
                            passphrase = passphrase,
                            expectedHostFingerprintSha256 = fingerprint.trim()
                        )
                    )
                },
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary)
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                if (initial.isConfigured) {
                    OutlinedButton(onClick = onClear) {
                        Text("Effacer", color = AfroError)
                    }
                }
                TextButton(onClick = onDismiss) {
                    Text("Annuler")
                }
            }
        }
    )
}

@Composable
internal fun BadgeChip(label: String, color: Color) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.25f))
    ) {
        Text(
            text = label,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = color,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

internal fun categoryColor(category: ToolCategory): Color = when (category) {
    ToolCategory.RESEAU -> AfroInfo
    ToolCategory.WEB_API -> AfroGreenPrimary
    ToolCategory.BASE_DE_DONNEES -> AfroPurple
    ToolCategory.INFRASTRUCTURE_AD -> AfroOrange
    ToolCategory.SYSTEME -> Color(0xFF0E7490)
}

internal fun categoryIcon(category: ToolCategory): ImageVector = when (category) {
    ToolCategory.RESEAU -> Icons.Default.Dns
    ToolCategory.WEB_API -> Icons.Default.Language
    ToolCategory.BASE_DE_DONNEES -> Icons.Default.Storage
    ToolCategory.INFRASTRUCTURE_AD -> Icons.Default.Security
    ToolCategory.SYSTEME -> Icons.Default.Terminal
}

internal fun modeColor(mode: ExecutionMode): Color = when (mode) {
    ExecutionMode.NATIVE_KOTLIN -> AfroSuccess
    ExecutionMode.LOCAL_BINARY_ARM64 -> AfroPurple
    ExecutionMode.REMOTE_SSH -> Color(0xFF0E7490)
}
