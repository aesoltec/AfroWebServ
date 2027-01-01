package com.aesoltec.afrowebserv.ui.tools

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.DialogProperties
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aesoltec.afrowebserv.data.tools.LinuxProvisioningConfig
import com.aesoltec.afrowebserv.data.tools.ProvisioningPreset
import com.aesoltec.afrowebserv.data.tools.ToolExecutionState
import com.aesoltec.afrowebserv.data.tools.ToolRunStatus
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette

private val PACK_MIME_TYPES = arrayOf(
    "application/json",
    "application/zip",
    "application/x-zip-compressed",
    "text/*",
    "application/octet-stream"
)

@Composable
fun DeploymentProvisioningSection(
    modifier: Modifier = Modifier,
    viewModel: DeploymentProvisioningViewModel = viewModel()
) {
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) {
        viewModel.refreshState()
    }

    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    val palette = LocalAfroPalette.current

    val packPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments()
    ) { uris ->
        if (uris.isNotEmpty()) {
            viewModel.importToolPack(uris)
        }
    }

    LaunchedEffect(uiState.statusBanner) {
        val msg = uiState.statusBanner
        if (!msg.isNullOrBlank() && !uiState.showTerminalDialog) {
            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
        }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(palette.cardBorderWidth, palette.outline),
        modifier = modifier
            .fillMaxWidth()
            .testTag("section_deployment_provisioning")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(42.dp)
                        .background(AfroGreenPrimary.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.CloudUpload,
                        contentDescription = null,
                        tint = AfroGreenPrimary,
                        modifier = Modifier.size(22.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Déploiement et Provisionnement",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = palette.textInk
                    )
                    Text(
                        text = "${uiState.totalProfilesCount} profil(s) chargés · custom_tools prêt",
                        fontSize = 12.sp,
                        color = palette.textMuted
                    )
                }
            }

            Text(
                text = "Dépôt externe : ${uiState.customToolsDisplayPath}",
                fontSize = 11.sp,
                fontFamily = FontFamily.Monospace,
                color = palette.textMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )

            uiState.statusBanner?.let { banner ->
                val bannerColor = if (uiState.statusIsError) AfroError else AfroSuccess
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = bannerColor.copy(alpha = 0.10f),
                    border = BorderStroke(1.dp, bannerColor.copy(alpha = 0.35f)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("deployment_status_banner")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = if (uiState.statusIsError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = bannerColor,
                            modifier = Modifier.size(18.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = banner,
                            fontSize = 12.sp,
                            color = palette.textInk,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = viewModel::clearStatusBanner) {
                            Icon(
                                imageVector = Icons.Default.Clear,
                                contentDescription = "Fermer la notification",
                                tint = palette.textMuted
                            )
                        }
                    }
                }
            }

            // Indicateur mode autonome actif par défaut
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = AfroGreenPrimary.copy(alpha = 0.08f),
                border = BorderStroke(1.dp, AfroGreenPrimary.copy(alpha = 0.25f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = AfroGreenPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = "Mode 100 % autonome actif (Kotlin Natif hors-ligne par défaut)",
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = palette.textInk
                    )
                }
            }

            // Bouton 1 : Importer un pack d'outils (.json / .zip)
            Button(
                onClick = { packPickerLauncher.launch(PACK_MIME_TYPES) },
                enabled = !uiState.isImportingPack,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_import_tool_pack")
            ) {
                if (uiState.isImportingPack) {
                    CircularProgressIndicator(
                        color = Color.White,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(18.dp)
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.CloudDownload,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp)
                    )
                }
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = if (uiState.isImportingPack) {
                        "Validation et copie dans custom_tools…"
                    } else {
                        "Importer un pack d'outils (.json / .zip)"
                    },
                    fontWeight = FontWeight.SemiBold
                )
            }

            HorizontalDivider(color = palette.outline.copy(alpha = 0.6f))

            // Section SSH optionnelle et repliable (repliée par défaut)
            var showSshProvisioning by rememberSaveable { mutableStateOf(false) }

            Surface(
                shape = RoundedCornerShape(12.dp),
                color = palette.background.copy(alpha = 0.65f),
                border = BorderStroke(1.dp, palette.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .clickable { showSshProvisioning = !showSshProvisioning }
                            .padding(horizontal = 12.dp, vertical = 10.dp)
                            .testTag("btn_toggle_optional_ssh"),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Serveur Linux distant (SSH · optionnel)",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = palette.textInk
                            )
                            Text(
                                text = if (uiState.sshConfig.isConfigured) {
                                    "Connecté : ${uiState.sshConfig.username}@${uiState.sshConfig.host}:${uiState.sshConfig.port}"
                                } else {
                                    "Repli autonome actif · Appuyez pour configurer SSH si besoin"
                                },
                                fontSize = 11.sp,
                                color = if (uiState.sshConfig.isConfigured) AfroGreenPrimary else palette.textMuted
                            )
                        }
                        Icon(
                            imageVector = if (showSshProvisioning) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                            contentDescription = if (showSshProvisioning) "Replier les options SSH" else "Déplier les options SSH",
                            tint = palette.textMuted
                        )
                    }

                    AnimatedVisibility(visible = showSshProvisioning) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 12.dp, end = 12.dp, bottom = 12.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Text(
                                    text = if (uiState.sshConfig.isConfigured) {
                                        "Cible SSH : ${uiState.sshConfig.username}@${uiState.sshConfig.host}:${uiState.sshConfig.port}"
                                    } else {
                                        "Cible SSH non configurée"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (uiState.sshConfig.isConfigured) AfroGreenPrimary else AfroOrange,
                                    modifier = Modifier.weight(1f)
                                )
                                BadgeChip(
                                    label = uiState.provisioningConfig.preset.labelFr,
                                    color = AfroInfo
                                )
                            }
                            Text(
                                text = uiState.provisioningConfig.buildEffectiveCommand().ifBlank { "(Aucune commande configurée)" },
                                fontSize = 11.sp,
                                fontFamily = FontFamily.Monospace,
                                color = palette.textInk,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                OutlinedButton(
                                    onClick = viewModel::openProvisioningConfigDialog,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_configure_provisioning")
                                ) {
                                    Icon(Icons.Default.Tune, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Script / Paquets", fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                }
                                OutlinedButton(
                                    onClick = viewModel::openSshConfigDialog,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_configure_ssh_provisioning")
                                ) {
                                    Icon(Icons.Default.VpnKey, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text(
                                        text = if (uiState.sshConfig.isConfigured) "Profil SSH" else "Configurer SSH",
                                        fontSize = 12.sp,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                            Button(
                                onClick = viewModel::startProvisioning,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7490)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_provision_linux_server")
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Terminal,
                                    contentDescription = null,
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    text = "Provisionner le serveur Linux distant",
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (uiState.showProvisioningConfigDialog) {
        ProvisioningCommandConfigDialog(
            initial = uiState.provisioningConfig,
            onDismiss = viewModel::dismissProvisioningConfigDialog,
            onSave = viewModel::saveProvisioningConfig
        )
    }

    if (uiState.showSshConfigDialog) {
        SshProfileConfigDialog(
            initial = uiState.sshConfig,
            onDismiss = viewModel::dismissSshConfigDialog,
            onSave = viewModel::saveSshConfig,
            onClear = viewModel::clearSshConfig
        )
    }

    if (uiState.showTerminalDialog) {
        SshProvisioningTerminalDialog(
            sshTarget = "${uiState.sshConfig.username}@${uiState.sshConfig.host}:${uiState.sshConfig.port}",
            commandPreview = uiState.provisioningConfig.buildEffectiveCommand(),
            executionState = uiState.terminalState,
            onStop = viewModel::stopProvisioning,
            onDismiss = viewModel::dismissTerminalDialog
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ProvisioningCommandConfigDialog(
    initial: LinuxProvisioningConfig,
    onDismiss: () -> Unit,
    onSave: (LinuxProvisioningConfig) -> Unit
) {
    var preset by remember(initial) { mutableStateOf(initial.preset) }
    var packagesList by remember(initial) { mutableStateOf(initial.packagesList) }
    var scriptPath by remember(initial) { mutableStateOf(initial.scriptPath) }
    var customCommand by remember(initial) { mutableStateOf(initial.customCommand) }
    var timeoutStr by remember(initial) { mutableStateOf(initial.timeoutSeconds.toString()) }

    val draft = LinuxProvisioningConfig(
        preset = preset,
        packagesList = packagesList,
        scriptPath = scriptPath,
        customCommand = customCommand,
        timeoutSeconds = timeoutStr.toIntOrNull()?.coerceIn(30, 300) ?: 300
    )
    val validationError = draft.validate()

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Settings, contentDescription = null, tint = AfroGreenPrimary)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Provisionnement Serveur Linux", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "Choisissez le mode exécuté par RemoteSshExecutor sur votre serveur distant :",
                    fontSize = 12.sp,
                    color = LocalAfroPalette.current.textMuted
                )

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    ProvisioningPreset.entries.forEach { item ->
                        FilterChip(
                            selected = preset == item,
                            onClick = { preset = item },
                            label = { Text(item.labelFr, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AfroGreenPrimary,
                                selectedLabelColor = Color.White
                            )
                        )
                    }
                }

                Text(
                    text = preset.descriptionFr,
                    fontSize = 11.sp,
                    color = AfroInfo
                )

                when (preset) {
                    ProvisioningPreset.APT_PACKAGES -> {
                        OutlinedTextField(
                            value = packagesList,
                            onValueChange = { packagesList = it },
                            label = { Text("Liste des paquets APT", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text("curl dnsutils jq openssl", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            minLines = 2,
                            maxLines = 4,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    ProvisioningPreset.REMOTE_SCRIPT -> {
                        OutlinedTextField(
                            value = scriptPath,
                            onValueChange = { scriptPath = it },
                            label = { Text("Chemin du script sur le serveur", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text("~/setup_tools.sh", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    ProvisioningPreset.CUSTOM_COMMAND -> {
                        OutlinedTextField(
                            value = customCommand,
                            onValueChange = { customCommand = it },
                            label = { Text("Commande SSH de provisionnement", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text("sudo apt update && sudo apt install -y ...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            minLines = 3,
                            maxLines = 5,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                }

                OutlinedTextField(
                    value = timeoutStr,
                    onValueChange = { timeoutStr = it.filter { ch -> ch.isDigit() } },
                    label = { Text("Délai maximal SSH (secondes, 30–300)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )

                if (validationError != null) {
                    Text(
                        text = validationError,
                        fontSize = 12.sp,
                        color = AfroError,
                        fontWeight = FontWeight.SemiBold
                    )
                } else {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = Color(0xFF0F172A),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = draft.buildEffectiveCommand(),
                            color = Color(0xFF86EFAC),
                            fontSize = 11.sp,
                            fontFamily = FontFamily.Monospace,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(draft) },
                enabled = validationError == null,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary)
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        }
    )
}

@Composable
private fun SshProvisioningTerminalDialog(
    sshTarget: String,
    commandPreview: String,
    executionState: ToolExecutionState,
    onStop: () -> Unit,
    onDismiss: () -> Unit
) {
    val isRunning = executionState.status == ToolRunStatus.RUNNING
    val listState = rememberLazyListState()

    LaunchedEffect(executionState.consoleLines.size) {
        if (executionState.consoleLines.isNotEmpty()) {
            listState.animateScrollToItem(executionState.consoleLines.lastIndex)
        }
    }

    val statusColor = when (executionState.status) {
        ToolRunStatus.RUNNING -> AfroInfo
        ToolRunStatus.COMPLETED -> AfroSuccess
        ToolRunStatus.FAILED -> AfroError
        ToolRunStatus.CANCELLED -> AfroOrange
        ToolRunStatus.IDLE -> LocalAfroPalette.current.textMuted
    }

    AlertDialog(
        onDismissRequest = { if (!isRunning) onDismiss() },
        properties = DialogProperties(
            dismissOnBackPress = !isRunning,
            dismissOnClickOutside = !isRunning,
            usePlatformDefaultWidth = false
        ),
        modifier = Modifier
            .fillMaxWidth(0.94f)
            .testTag("dialog_ssh_provisioning_terminal"),
        title = {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                        Icon(Icons.Default.Terminal, contentDescription = null, tint = AfroGreenPrimary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Terminal SSH Distant", fontWeight = FontWeight.Bold, fontSize = 17.sp)
                    }
                    BadgeChip(label = executionState.status.labelFr, color = statusColor)
                }
                Text(
                    text = sshTarget,
                    fontSize = 12.sp,
                    color = LocalAfroPalette.current.textMuted
                )
            }
        },
        text = {
            Column(
                modifier = Modifier.fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                if (isRunning) {
                    LinearProgressIndicator(
                        progress = { executionState.progress.coerceIn(0.05f, 0.95f) },
                        color = AfroGreenPrimary,
                        modifier = Modifier.fillMaxWidth()
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { if (executionState.status == ToolRunStatus.COMPLETED) 1f else executionState.progress },
                        color = statusColor,
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                Text(
                    text = "$ $commandPreview",
                    fontSize = 11.sp,
                    fontFamily = FontFamily.Monospace,
                    color = LocalAfroPalette.current.textMuted,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )

                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = Color(0xFF0B1220),
                    border = BorderStroke(1.dp, Color(0xFF1E293B)),
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(290.dp)
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        items(executionState.consoleLines) { line ->
                            val lineColor = when {
                                line.startsWith("[ERREUR") || line.startsWith("[ALERTE") || line.startsWith("[stderr]") ->
                                    Color(0xFFFCA5A5)
                                line.startsWith("[SSH") -> Color(0xFF93C5FD)
                                else -> Color(0xFFD1FAE5)
                            }
                            Text(
                                text = line,
                                color = lineColor,
                                fontSize = 11.sp,
                                lineHeight = 15.sp,
                                fontFamily = FontFamily.Monospace
                            )
                        }
                    }
                }

                executionState.errorMessage?.let { err ->
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = AfroError.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, AfroError.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = AfroError, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(err, fontSize = 12.sp, color = AfroError)
                        }
                    }
                }
            }
        },
        confirmButton = {
            if (isRunning) {
                Button(
                    onClick = onStop,
                    colors = ButtonDefaults.buttonColors(containerColor = AfroError),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_stop_ssh_provisioning")
                ) {
                    Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Interrompre")
                }
            } else {
                Button(
                    onClick = onDismiss,
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_close_ssh_terminal")
                ) {
                    Text("Fermer")
                }
            }
        }
    )
}
