package com.aesoltec.afrowebserv.ui.storage

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockReset
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.RouterTlsConfig
import com.aesoltec.afrowebserv.data.storage.CredentialVaultEntity
import com.aesoltec.afrowebserv.data.storage.IpScanSessionWithHosts
import com.aesoltec.afrowebserv.data.storage.RouterConfigSummary
import com.aesoltec.afrowebserv.data.storage.VaultCipherScheme
import com.aesoltec.afrowebserv.data.storage.VaultEntryType
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecureStorageScreen(
    onNavigateBack: () -> Unit,
    viewModel: SecureStorageViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val routers by viewModel.routerConfigs.collectAsStateWithLifecycle()
    val scans by viewModel.scanSessions.collectAsStateWithLifecycle()
    val vaults by viewModel.vaultEntries.collectAsStateWithLifecycle()
    val clipboard = LocalClipboardManager.current

    var showAddSecretDialog by remember { mutableStateOf(false) }
    var showSealAwsDialog by remember { mutableStateOf(false) }
    var showImportSiteDialog by remember { mutableStateOf(false) }
    var siteForExport by remember { mutableStateOf<Pair<MikhmonSite, String>?>(null) }
    var siteForApiSsl by remember { mutableStateOf<MikhmonSite?>(null) }
    var entryAwaitingMasterPassword by remember { mutableStateOf<CredentialVaultEntity?>(null) }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Coffre-Fort & Stockage Room",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "AES-256-GCM Keystore · PBKDF2 210k · SQLite Local",
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_secure_storage_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { viewModel.syncRoutersFromMikhmon() },
                        modifier = Modifier.testTag("btn_secure_storage_sync")
                    ) {
                        Icon(Icons.Default.Sync, contentDescription = "Synchroniser les routeurs", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White
                )
            )
        },
        floatingActionButton = {
            if (uiState.activeTab == SecureStorageTab.VAULTS) {
                FloatingActionButton(
                    onClick = { showAddSecretDialog = true },
                    containerColor = AfroGreenPrimary,
                    contentColor = Color.White,
                    modifier = Modifier.testTag("fab_add_vault_secret")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Ajouter un secret chiffré")
                }
            }
        },
        modifier = modifier.testTag("secure_storage_screen")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = uiState.activeTab.ordinal,
                containerColor = Color.White,
                contentColor = AfroGreenPrimary
            ) {
                SecureStorageTab.entries.forEach { tab ->
                    val count = when (tab) {
                        SecureStorageTab.ROUTERS -> routers.size
                        SecureStorageTab.SCANS -> scans.size
                        SecureStorageTab.VAULTS -> vaults.size
                    }
                    Tab(
                        selected = uiState.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        modifier = Modifier.testTag("tab_storage_${tab.name.lowercase()}"),
                        text = {
                            Text(
                                "${tab.label} ($count)",
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                fontWeight = if (uiState.activeTab == tab) FontWeight.Bold else FontWeight.Medium
                            )
                        }
                    )
                }
            }

            if (uiState.isBusy) {
                LinearProgressIndicator(modifier = Modifier.fillMaxWidth(), color = AfroGreenPrimary)
            }

            uiState.feedbackMessage?.let { msg ->
                Surface(
                    color = AfroInfoContainer,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 8.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(msg, fontSize = 12.sp, color = AfroTextInk, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.clearFeedback() }) {
                            Text("OK")
                        }
                    }
                }
            }

            when (uiState.activeTab) {
                SecureStorageTab.ROUTERS -> {
                    RouterStorageList(
                        routers = routers,
                        onRevealPassword = { viewModel.revealRouterPassword(it) },
                        onImportSiteTransfer = { showImportSiteDialog = true },
                        onExportSiteTransfer = { r ->
                            val site = viewModel.findMikhmonSite(r.id)
                            if (site != null) {
                                siteForExport = site to r.tlsPinSha256
                            } else {
                                viewModel.showFeedback("Synchronisez les routeurs avant d'exporter ce site.")
                            }
                        },
                        onOpenApiSslWizard = { r ->
                            val site = viewModel.findMikhmonSite(r.id)
                            if (site != null) {
                                siteForApiSsl = site
                            } else {
                                viewModel.showFeedback("Synchronisez les routeurs avant de configurer api-ssl.")
                            }
                        },
                        onResetTlsPin = { r ->
                            RouterTlsConfig.resetPin(r.host, r.port)
                            viewModel.syncRoutersFromMikhmon()
                        },
                        onDeleteRouter = { viewModel.deleteRouterConfig(it.id) },
                        onSyncNow = { viewModel.syncRoutersFromMikhmon() }
                    )
                }
                SecureStorageTab.SCANS -> {
                    ScanHistoryStorageList(
                        scans = scans,
                        onDeleteSession = { viewModel.deleteScanSession(it) },
                        onClearAll = { viewModel.clearAllScanHistory() }
                    )
                }
                SecureStorageTab.VAULTS -> {
                    CredentialVaultList(
                        entries = vaults,
                        onAddKeystoreSecret = { showAddSecretDialog = true },
                        onSealAwsArchive = { showSealAwsDialog = true },
                        onReveal = { entry ->
                            if (entry.cipherScheme == VaultCipherScheme.PBKDF2_AWS1_AES256_GCM) {
                                entryAwaitingMasterPassword = entry
                            } else {
                                viewModel.revealVaultEntry(entry)
                            }
                        },
                        onDelete = { viewModel.deleteVaultEntry(it.id) }
                    )
                }
            }
        }
    }

    if (uiState.revealedSecret != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissRevealedSecret() },
            icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = AfroGreenPrimary) },
            title = { Text(uiState.revealedTitle ?: "Secret déchiffré", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Surface(
                        color = Color(0xFFF3F6F4),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AfroOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = uiState.revealedSecret.orEmpty(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 13.sp,
                            color = AfroTextInk,
                            modifier = Modifier
                                .padding(12.dp)
                                .verticalScroll(rememberScrollState())
                        )
                    }
                    Text(
                        "Vérifié SHA-256 et déchiffré localement uniquement en mémoire.",
                        fontSize = 11.sp,
                        color = AfroTextMuted
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(uiState.revealedSecret.orEmpty()))
                        viewModel.dismissRevealedSecret()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copier & Fermer")
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissRevealedSecret() }) {
                    Text("Fermer")
                }
            }
        )
    }

    if (showAddSecretDialog) {
        AddKeystoreSecretDialog(
            onDismiss = { showAddSecretDialog = false },
            onConfirm = { title, type, host, user, secret, notes ->
                viewModel.saveSecret(title, type, host, user, secret, notes)
                showAddSecretDialog = false
            }
        )
    }

    if (showSealAwsDialog) {
        SealAwsVaultDialog(
            onDismiss = { showSealAwsDialog = false },
            onConfirm = { title, masterPwd, notes ->
                viewModel.sealMikhmonSitesAsAwsVault(title, masterPwd, notes)
                showSealAwsDialog = false
            }
        )
    }

    entryAwaitingMasterPassword?.let { entry ->
        AskMasterPasswordDialog(
            title = entry.title,
            onDismiss = { entryAwaitingMasterPassword = null },
            onConfirm = { pwd ->
                viewModel.revealVaultEntry(entry, pwd)
                entryAwaitingMasterPassword = null
            }
        )
    }

    if (showImportSiteDialog) {
        SiteImportTransferDialog(
            onDismiss = { showImportSiteDialog = false },
            onImportConfirmed = { payload, overridePwd ->
                viewModel.importSiteTransfer(payload, overridePwd)
            }
        )
    }

    siteForExport?.let { (site, pin) ->
        SiteExportTransferDialog(
            site = site,
            pinnedTlsSha256 = pin,
            onDismiss = { siteForExport = null },
            onFeedback = { msg -> viewModel.showFeedback(msg) }
        )
    }

    siteForApiSsl?.let { site ->
        ApiSslWizardDialog(
            site = site,
            onDismiss = { siteForApiSsl = null },
            onProvisioned = { msg ->
                viewModel.syncRoutersFromMikhmon()
                viewModel.showFeedback(msg)
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RouterStorageList(
    routers: List<RouterConfigSummary>,
    onRevealPassword: (RouterConfigSummary) -> Unit,
    onImportSiteTransfer: () -> Unit,
    onExportSiteTransfer: (RouterConfigSummary) -> Unit,
    onOpenApiSslWizard: (RouterConfigSummary) -> Unit,
    onResetTlsPin: (RouterConfigSummary) -> Unit,
    onDeleteRouter: (RouterConfigSummary) -> Unit,
    onSyncNow: () -> Unit
) {
    var routerPendingTlsReset by remember { mutableStateOf<RouterConfigSummary?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            OutlinedButton(
                onClick = onImportSiteTransfer,
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_import_afrosite_top")
            ) {
                Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text("Importer fiche site (.afrosite / lien)")
            }
        }
        if (routers.isEmpty()) {
            item {
                EmptyStorageCard(
                    icon = Icons.Default.Router,
                    title = "Aucune configuration routeur en base Room",
                    body = "Synchronisez vos routeurs Mikhmon pour conserver une copie Room avec mots de passe chiffrés AES-256-GCM.",
                    actionLabel = "Synchroniser maintenant",
                    onAction = onSyncNow
                )
            }
        } else {
            items(routers, key = { it.id }) { r ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Router, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(r.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk, modifier = Modifier.weight(1f))
                            StorageBadge(
                                text = if (r.useTls) "API-SSL" else "Port ${r.port}",
                                bg = if (r.useTls) AfroGreenContainer else AfroInfoContainer,
                                fg = if (r.useTls) AfroGreenPrimary else AfroInfo
                            )
                        }
                        Text(
                            text = "${r.host.ifBlank { "IP non définie" }} · Utilisateur : ${r.username}",
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = AfroTextMuted
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            StorageBadge(
                                text = if (r.hasEncryptedPassword) "Mot de passe chiffré AES-GCM" else "Mot de passe vide",
                                bg = if (r.hasEncryptedPassword) Color(0xFFE8F5E9) else Color(0xFFFFF3E0),
                                fg = if (r.hasEncryptedPassword) AfroSuccess else AfroOrange
                            )
                            if (r.tlsPinSha256.isNotBlank()) {
                                StorageBadge(
                                    text = "TOFU Épinglé",
                                    bg = Color(0xFFEDE7F6),
                                    fg = AfroPurple
                                )
                            }
                        }
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.End,
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            TextButton(
                                onClick = { onOpenApiSslWizard(r) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_apissl_wizard_${r.id}")
                            ) {
                                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(16.dp), tint = AfroGreenPrimary)
                                Spacer(Modifier.width(4.dp))
                                Text(if (r.useTls) "Vérif TLS" else "API-SSL", color = AfroGreenPrimary)
                            }
                            TextButton(
                                onClick = { onExportSiteTransfer(r) },
                                modifier = Modifier
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_transfer_site_${r.id}")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp), tint = AfroInfo)
                                Spacer(Modifier.width(4.dp))
                                Text("Transférer", color = AfroInfo)
                            }
                            if (r.tlsPinSha256.isNotBlank()) {
                                TextButton(
                                    onClick = { routerPendingTlsReset = r },
                                    modifier = Modifier
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_reset_tls_${r.id}")
                                ) {
                                    Icon(Icons.Default.LockReset, contentDescription = null, modifier = Modifier.size(16.dp), tint = AfroPurple)
                                    Spacer(Modifier.width(4.dp))
                                    Text("Reset TLS", color = AfroPurple)
                                }
                            }
                            TextButton(
                                onClick = { onRevealPassword(r) },
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Déchiffrer")
                            }
                            IconButton(onClick = { onDeleteRouter(r) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Supprimer routeur", tint = AfroError)
                            }
                        }
                    }
                }
            }
        }
    }

    routerPendingTlsReset?.let { target ->
        AlertDialog(
            onDismissRequest = { routerPendingTlsReset = null },
            icon = { Icon(Icons.Default.LockReset, contentDescription = null, tint = AfroPurple) },
            title = { Text("Réinitialiser l'empreinte TLS ?") },
            text = {
                Text("Le certificat TOFU épinglé pour ${target.name} (${target.host}:${target.port}) sera effacé. La prochaine connexion API-SSL ré-enregistrera le nouveau certificat.")
            },
            confirmButton = {
                Button(
                    onClick = {
                        onResetTlsPin(target)
                        routerPendingTlsReset = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroPurple)
                ) {
                    Text("Réinitialiser")
                }
            },
            dismissButton = {
                TextButton(onClick = { routerPendingTlsReset = null }) {
                    Text("Annuler")
                }
            }
        )
    }
}

@Composable
private fun ScanHistoryStorageList(
    scans: List<IpScanSessionWithHosts>,
    onDeleteSession: (Long) -> Unit,
    onClearAll: () -> Unit
) {
    val fmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.FRANCE) }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        if (scans.isNotEmpty()) {
            item {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    OutlinedButton(onClick = onClearAll) {
                        Icon(Icons.Default.DeleteOutline, contentDescription = null, modifier = Modifier.size(16.dp), tint = AfroError)
                        Spacer(Modifier.width(6.dp))
                        Text("Tout effacer", color = AfroError)
                    }
                }
            }
        }
        if (scans.isEmpty()) {
            item {
                EmptyStorageCard(
                    icon = Icons.Default.History,
                    title = "Aucun historique de scan IP",
                    body = "Chaque scan IP terminé dans le module Scanner est archivé automatiquement ici avec ses hôtes et alertes Rogue DHCP."
                )
            }
        } else {
            items(scans, key = { it.session.id }) { item ->
                val s = item.session
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, if (s.rogueDhcpCount > 0) AfroError.copy(alpha = 0.5f) else AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Radar, contentDescription = null, tint = AfroInfo, modifier = Modifier.size(20.dp))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "${s.startIp} → ${s.endIp}",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = AfroTextInk
                                )
                                Text(
                                    fmt.format(Date(s.scannedAtMs)) + if (s.durationMs > 0) " · ${s.durationMs / 1000}s" else "",
                                    fontSize = 11.sp,
                                    color = AfroTextMuted
                                )
                            }
                            IconButton(onClick = { onDeleteSession(s.id) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Supprimer session", tint = AfroError)
                            }
                        }
                        Text(s.summary.ifBlank { "${item.hosts.size} hôte(s) découverts" }, fontSize = 12.sp, color = AfroTextInk)
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            StorageBadge("${s.hostCount} hôte(s)", AfroInfoContainer, AfroInfo)
                            if (s.mikrotikCount > 0) {
                                StorageBadge("${s.mikrotikCount} MikroTik", AfroGreenContainer, AfroGreenPrimary)
                            }
                            if (s.rogueDhcpCount > 0) {
                                StorageBadge("${s.rogueDhcpCount} ROGUE DHCP", AfroErrorContainer, AfroError)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CredentialVaultList(
    entries: List<CredentialVaultEntity>,
    onAddKeystoreSecret: () -> Unit,
    onSealAwsArchive: () -> Unit,
    onReveal: (CredentialVaultEntity) -> Unit,
    onDelete: (CredentialVaultEntity) -> Unit
) {
    val fmt = remember { SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE) }
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = onAddKeystoreSecret,
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                    modifier = Modifier.weight(1f).testTag("btn_add_keystore_secret")
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Nouveau secret")
                }
                OutlinedButton(
                    onClick = onSealAwsArchive,
                    modifier = Modifier.weight(1f).testTag("btn_seal_aws_room")
                ) {
                    Icon(Icons.Default.EnhancedEncryption, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Sceller .aws")
                }
            }
        }

        if (entries.isEmpty()) {
            item {
                EmptyStorageCard(
                    icon = Icons.Default.Shield,
                    title = "Coffre-fort Room vide",
                    body = "Enregistrez des secrets techniques (SSH, SNMP, Wi-Fi PSK) chiffrés par Android Keystore ou scellez une archive multi-routeurs PBKDF2 (.aws)."
                )
            }
        } else {
            items(entries, key = { it.id }) { e ->
                val isAws = e.cipherScheme == VaultCipherScheme.PBKDF2_AWS1_AES256_GCM
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = if (isAws) Icons.Default.EnhancedEncryption else Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (isAws) AfroPurple else AfroGreenPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(e.title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk, modifier = Modifier.weight(1f))
                            StorageBadge(
                                text = VaultEntryType.labelFor(e.entryType),
                                bg = if (isAws) Color(0xFFEDE7F6) else AfroGreenContainer,
                                fg = if (isAws) AfroPurple else AfroGreenPrimary
                            )
                        }
                        if (e.host.isNotBlank() || e.username.isNotBlank()) {
                            Text(
                                "${e.host.ifBlank { "—" }} · ${e.username.ifBlank { "—" }}",
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                color = AfroTextMuted
                            )
                        }
                        Text(
                            "SHA-256 : ${e.payloadSha256.take(16)}… · Maj ${fmt.format(Date(e.updatedAtMs))}",
                            fontSize = 11.sp,
                            color = AfroTextMuted
                        )
                        if (e.notes.isNotBlank()) {
                            Text(e.notes, fontSize = 12.sp, color = AfroTextInk)
                        }
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                            TextButton(onClick = { onReveal(e) }) {
                                Icon(Icons.Default.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text(if (isAws) "Déverrouiller .aws" else "Révéler")
                            }
                            IconButton(onClick = { onDelete(e) }) {
                                Icon(Icons.Default.DeleteOutline, contentDescription = "Supprimer coffre", tint = AfroError)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun EmptyStorageCard(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    title: String,
    body: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(22.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .background(AfroGreenContainer, RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(28.dp))
            }
            Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
            Text(body, fontSize = 12.sp, color = AfroTextMuted, lineHeight = 18.sp)
            if (actionLabel != null && onAction != null) {
                Button(
                    onClick = onAction,
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary)
                ) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
private fun StorageBadge(text: String, bg: Color, fg: Color) {
    Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
        Text(
            text = text,
            color = fg,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun AddKeystoreSecretDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, String, String) -> Unit
) {
    var title by remember { mutableStateOf("") }
    var selectedType by remember { mutableStateOf(VaultEntryType.ROUTER_CREDENTIAL) }
    var host by remember { mutableStateOf("") }
    var username by remember { mutableStateOf("") }
    var secret by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    val types = listOf(
        VaultEntryType.ROUTER_CREDENTIAL,
        VaultEntryType.SNMP_SECRET,
        VaultEntryType.WIFI_PSK,
        VaultEntryType.SSH_KEY,
        VaultEntryType.GENERIC_SECRET
    )

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nouveau secret chiffré (Keystore)", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    types.take(3).forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(VaultEntryType.labelFor(t), fontSize = 11.sp) }
                        )
                    }
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    types.drop(3).forEach { t ->
                        FilterChip(
                            selected = selectedType == t,
                            onClick = { selectedType = t },
                            label = { Text(VaultEntryType.labelFor(t), fontSize = 11.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Titre (ex: Switch Coeur Site A)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("IP / Hôte / SSID", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = username,
                    onValueChange = { username = it },
                    label = { Text("Utilisateur / Communauté", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = secret,
                    onValueChange = { secret = it },
                    label = { Text("Secret / Mot de passe / Clé", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes terrain (optionnel)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, selectedType, host, username, secret, notes) },
                enabled = title.isNotBlank() && secret.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary)
            ) {
                Text("Chiffrer & Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
private fun SealAwsVaultDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String) -> Unit
) {
    var title by remember { mutableStateOf("Instantané Routeurs .aws") }
    var masterPwd by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sceller un coffre .aws en Room", fontWeight = FontWeight.Bold) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Chiffre tous vos routeurs Mikhmon avec PBKDF2-HMAC-SHA256 (210 000 itérations) + AES-256-GCM.",
                    fontSize = 12.sp,
                    color = AfroTextMuted
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Nom du coffre", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = masterPwd,
                    onValueChange = { masterPwd = it },
                    label = { Text("Mot de passe maître", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes (optionnel)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(title, masterPwd, notes) },
                enabled = title.isNotBlank() && masterPwd.length >= 4,
                colors = ButtonDefaults.buttonColors(containerColor = AfroPurple)
            ) {
                Text("Sceller")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
private fun AskMasterPasswordDialog(
    title: String,
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var password by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Déverrouiller « $title »", fontWeight = FontWeight.Bold) },
        text = {
            OutlinedTextField(
                value = password,
                onValueChange = { password = it },
                label = { Text("Mot de passe maître .aws", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(password) },
                enabled = password.isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = AfroPurple)
            ) {
                Text("Déchiffrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}
