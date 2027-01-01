package com.aesoltec.afrowebserv.ui.tools

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.material.icons.filled.Assessment
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.security.assessment.AuditScopePolicy
import com.aesoltec.afrowebserv.data.tools.ExecutionMode
import com.aesoltec.afrowebserv.data.tools.FindingSeverity
import com.aesoltec.afrowebserv.data.tools.ParameterType
import com.aesoltec.afrowebserv.data.tools.ToolDefinition
import com.aesoltec.afrowebserv.data.tools.ToolParameter
import com.aesoltec.afrowebserv.data.tools.ToolParsedFinding
import com.aesoltec.afrowebserv.data.tools.ToolRunStatus
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ToolExecutionScreen(
    tool: ToolDefinition,
    uiState: ToolPluginsUiState,
    savedScopes: List<AuditScopePolicy>,
    onBack: () -> Unit,
    onParamChange: (String, String) -> Unit,
    onAuthorizationChange: (Boolean) -> Unit,
    onScopeSelected: (AuditScopePolicy?) -> Unit,
    onExecute: () -> Unit,
    onStop: () -> Unit,
    onTabSelected: (ToolRunViewTab) -> Unit,
    onConfigureSsh: () -> Unit,
    onSharePdf: () -> Unit,
    onSavePdf: () -> Unit
) {
    BackHandler { onBack() }

    val exec = uiState.executionState
    val isRunning = exec.status == ToolRunStatus.RUNNING
    val clipboard = LocalClipboardManager.current

    Scaffold(
        containerColor = AfroBackground,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(tool.name, fontWeight = FontWeight.Bold, fontSize = 16.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${tool.category.displayName} · ${tool.executionMode.displayName}",
                            fontSize = 11.sp,
                            color = AfroTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onBack, modifier = Modifier.testTag("tool_exec_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour au catalogue")
                    }
                },
                actions = {
                    if (tool.executionMode == ExecutionMode.REMOTE_SSH) {
                        IconButton(onClick = onConfigureSsh, modifier = Modifier.testTag("tool_exec_ssh_button")) {
                            Icon(
                                Icons.Default.VpnKey,
                                contentDescription = "Profil SSH",
                                tint = if (uiState.sshConfig.isConfigured) AfroGreenPrimary else AfroOrange
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                modifier = Modifier.statusBarsPadding()
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .testTag("tool_execution_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            if (tool.executionMode == ExecutionMode.REMOTE_SSH) {
                item {
                    val sshReady = uiState.sshConfig.isConfigured
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (sshReady) AfroGreenPrimary.copy(alpha = 0.08f) else AfroInfo.copy(alpha = 0.08f),
                        border = BorderStroke(
                            1.dp,
                            if (sshReady) AfroGreenPrimary.copy(alpha = 0.3f) else AfroInfo.copy(alpha = 0.35f)
                        ),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                                Text(
                                    if (sshReady) {
                                        "Cible SSH : ${uiState.sshConfig.username}@${uiState.sshConfig.host}:${uiState.sshConfig.port}"
                                    } else {
                                        "Mode autonome Kotlin actif (sans SSH)"
                                    },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = AfroTextInk
                                )
                                Text(
                                    if (sshReady) {
                                        "Clé protégée par Android Keystore"
                                    } else {
                                        "Exécution locale immédiate sur smartphone. Le SSH reste optionnel."
                                    },
                                    fontSize = 11.sp,
                                    color = AfroTextMuted
                                )
                            }
                            OutlinedButton(
                                onClick = onConfigureSsh,
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text(if (sshReady) "SSH" else "Option SSH")
                            }
                        }
                    }
                }
            }

            if (tool.parameters.isNotEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(12.dp)
                        ) {
                            Text("Paramètres dynamiques", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
                            tool.parameters.forEach { param ->
                                DynamicParameterField(
                                    param = param,
                                    value = uiState.parameterValues[param.key] ?: param.defaultValue,
                                    error = uiState.validationErrors[param.key],
                                    enabled = !isRunning,
                                    onValueChange = { onParamChange(param.key, it) }
                                )
                            }
                        }
                    }
                }
            }

            if (tool.requiresScopeAuthorization) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(14.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text("Périmètre autorisé & Garde-fou", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk)
                            if (savedScopes.isNotEmpty()) {
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    item {
                                        FilterChip(
                                            selected = uiState.selectedScope == null,
                                            onClick = { onScopeSelected(null) },
                                            label = { Text("LAN privé local") }
                                        )
                                    }
                                    items(savedScopes) { scope ->
                                        FilterChip(
                                            selected = uiState.selectedScope?.id == scope.id,
                                            onClick = { onScopeSelected(scope) },
                                            label = { Text(scope.name) }
                                        )
                                    }
                                }
                            }
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Checkbox(
                                    checked = uiState.authorizationConfirmed,
                                    onCheckedChange = onAuthorizationChange,
                                    modifier = Modifier.testTag("tool_auth_checkbox")
                                )
                                Text(
                                    "Je confirme que cette cible appartient à mon périmètre d'administration autorisé.",
                                    fontSize = 12.sp,
                                    color = AfroTextInk
                                )
                            }
                        }
                    }
                }
            }

            item {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Button(
                        onClick = onExecute,
                        enabled = !isRunning,
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier
                            .weight(1f)
                            .height(48.dp)
                            .testTag("tool_execute_button")
                    ) {
                        Icon(Icons.Default.PlayArrow, contentDescription = null)
                        Spacer(Modifier.width(6.dp))
                        Text(if (isRunning) "En cours…" else "Exécuter", fontWeight = FontWeight.Bold)
                    }
                    if (isRunning) {
                        Button(
                            onClick = onStop,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroError),
                            modifier = Modifier
                                .height(48.dp)
                                .testTag("tool_stop_button")
                        ) {
                            Icon(Icons.Default.Stop, contentDescription = null)
                            Spacer(Modifier.width(4.dp))
                            Text("Arrêter", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            if (isRunning) {
                item {
                    LinearProgressIndicator(
                        progress = { exec.progress.coerceIn(0.05f, 1f) },
                        color = AfroGreenPrimary,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            uiState.bannerMessage?.let { msg ->
                item {
                    val isErrorBanner = exec.status == ToolRunStatus.FAILED || uiState.validationErrors.isNotEmpty()
                    val bannerAccent = if (isErrorBanner) AfroError else AfroInfo
                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = bannerAccent.copy(alpha = 0.08f),
                        border = BorderStroke(1.dp, bannerAccent.copy(alpha = 0.35f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(msg, color = bannerAccent, fontSize = 12.sp, modifier = Modifier.padding(12.dp))
                    }
                }
            }

            item {
                SingleChoiceSegmentedButtonRow(modifier = Modifier.fillMaxWidth()) {
                    SegmentedButton(
                        selected = uiState.activeRunTab == ToolRunViewTab.CONSOLE,
                        onClick = { onTabSelected(ToolRunViewTab.CONSOLE) },
                        shape = SegmentedButtonDefaults.itemShape(0, 2),
                        icon = { Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("tab_run_console")
                    ) {
                        Text("Console en direct")
                    }
                    SegmentedButton(
                        selected = uiState.activeRunTab == ToolRunViewTab.STRUCTURED_REPORT,
                        onClick = { onTabSelected(ToolRunViewTab.STRUCTURED_REPORT) },
                        shape = SegmentedButtonDefaults.itemShape(1, 2),
                        icon = { Icon(Icons.Default.Assessment, contentDescription = null, modifier = Modifier.size(16.dp)) },
                        modifier = Modifier.testTag("tab_run_report")
                    ) {
                        Text("Rapport structuré")
                    }
                }
            }

            if (uiState.activeRunTab == ToolRunViewTab.CONSOLE) {
                item {
                    LiveConsoleCard(
                        lines = exec.consoleLines,
                        statusLabel = exec.status.labelFr,
                        onCopy = {
                            clipboard.setText(AnnotatedString(exec.consoleLines.joinToString("\n")))
                        }
                    )
                }
            } else {
                val report = uiState.structuredReport
                if (report == null) {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, AfroOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                "Lancez l'exécution pour générer et inspecter le rapport structuré.",
                                fontSize = 13.sp,
                                color = AfroTextMuted,
                                modifier = Modifier.padding(20.dp)
                            )
                        }
                    }
                } else {
                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, AfroOutline),
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("structured_report_summary_card")
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(report.statusLabel, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
                                        Text(report.summary, fontSize = 12.sp, color = AfroTextMuted)
                                    }
                                    val scoreColor = when {
                                        report.scorePercent >= 80 -> AfroSuccess
                                        report.scorePercent >= 50 -> AfroOrange
                                        else -> AfroError
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(12.dp),
                                        color = scoreColor.copy(alpha = 0.14f)
                                    ) {
                                        Text(
                                            "${report.scorePercent}/100",
                                            fontWeight = FontWeight.ExtraBold,
                                            color = scoreColor,
                                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                        )
                                    }
                                }
                                FlowRow(
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                    verticalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    BadgeChip("${report.criticalCount} Critique", AfroError)
                                    BadgeChip("${report.mediumCount} Moyen", AfroOrange)
                                    BadgeChip("${report.lowCount} Faible", AfroInfo)
                                    BadgeChip("${report.infoCount} Info", AfroSuccess)
                                }
                                exec.downloadedArtifactPath?.let { path ->
                                    Text("Fichier rapatrié : $path", fontSize = 11.sp, color = AfroInfo)
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedButton(
                                        onClick = onSharePdf,
                                        modifier = Modifier.weight(1f).testTag("report_share_pdf_button")
                                    ) {
                                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Partager PDF")
                                    }
                                    Button(
                                        onClick = onSavePdf,
                                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                        modifier = Modifier.weight(1f).testTag("report_save_pdf_button")
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Exporter PDF")
                                    }
                                }
                            }
                        }
                    }

                    items(report.findings) { finding ->
                        StructuredFindingCard(finding)
                    }
                }
            }
        }
    }
}

@Composable
private fun DynamicParameterField(
    param: ToolParameter,
    value: String,
    error: String?,
    enabled: Boolean,
    onValueChange: (String) -> Unit
) {
    when (param.type) {
        ParameterType.BOOLEAN -> {
            Column {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Text(param.label, fontWeight = FontWeight.SemiBold, fontSize = 14.sp, color = AfroTextInk)
                        if (param.helperText.isNotBlank()) {
                            Text(param.helperText, fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }
                    Switch(
                        checked = value.lowercase(Locale.ROOT) != "false",
                        onCheckedChange = { onValueChange(it.toString()) },
                        enabled = enabled,
                        modifier = Modifier.testTag("param_${param.key}")
                    )
                }
                if (error != null) {
                    Text(error, color = AfroError, fontSize = 11.sp)
                }
            }
        }

        ParameterType.SELECT -> {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(param.label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = AfroTextInk)
                LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(param.options) { opt ->
                        FilterChip(
                            selected = value == opt,
                            onClick = { if (enabled) onValueChange(opt) },
                            label = { Text(opt) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AfroGreenPrimary,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("param_${param.key}_$opt")
                        )
                    }
                }
                if (error != null) {
                    Text(error, color = AfroError, fontSize = 11.sp)
                } else if (param.helperText.isNotBlank()) {
                    Text(param.helperText, fontSize = 11.sp, color = AfroTextMuted)
                }
            }
        }

        else -> {
            val keyboardType = when (param.type) {
                ParameterType.INTEGER -> KeyboardType.Number
                ParameterType.URL -> KeyboardType.Uri
                else -> KeyboardType.Text
            }
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                label = {
                    Text(
                        text = if (param.required) "${param.label} *" else param.label,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                },
                placeholder = if (param.placeholder.isNotBlank()) {
                    { Text(param.placeholder, maxLines = 1, overflow = TextOverflow.Ellipsis) }
                } else null,
                supportingText = {
                    if (error != null) {
                        Text(error, color = AfroError)
                    } else if (param.helperText.isNotBlank()) {
                        Text(param.helperText)
                    }
                },
                isError = error != null,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = keyboardType),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("param_${param.key}")
            )
        }
    }
}

@Composable
private fun LiveConsoleCard(
    lines: List<String>,
    statusLabel: String,
    onCopy: () -> Unit
) {
    val scrollState = rememberScrollState()
    LaunchedEffect(lines.size) {
        scrollState.animateScrollTo(scrollState.maxValue)
    }

    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color(0xFF111827)),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("live_console_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text("FLUX CONSOLE ($statusLabel)", color = Color(0xFF34D399), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onCopy) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copier la console", tint = Color(0xFF9CA3AF), modifier = Modifier.size(18.dp))
                }
            }
            Spacer(Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 180.dp, max = 360.dp)
                    .background(Color(0xFF0B1120), RoundedCornerShape(8.dp))
                    .padding(10.dp)
                    .verticalScroll(scrollState)
            ) {
                val text = if (lines.isEmpty()) "En attente d'exécution…" else lines.joinToString("\n")
                Text(
                    text = text,
                    color = Color(0xFFE5E7EB),
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    lineHeight = 16.sp
                )
            }
        }
    }
}

@Composable
private fun StructuredFindingCard(finding: ToolParsedFinding) {
    val sevColor = when (finding.severity) {
        FindingSeverity.CRITICAL -> AfroError
        FindingSeverity.MEDIUM -> AfroOrange
        FindingSeverity.LOW -> AfroInfo
        FindingSeverity.INFO -> AfroSuccess
    }
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, sevColor.copy(alpha = 0.35f)),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = finding.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AfroTextInk,
                    modifier = Modifier.weight(1f).padding(end = 8.dp)
                )
                BadgeChip(finding.severity.labelFr, sevColor)
            }
            if (finding.details.isNotBlank()) {
                Text(finding.details, fontSize = 12.sp, color = AfroTextMuted, lineHeight = 17.sp)
            }
            if (finding.recommendation.isNotBlank()) {
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = AfroGreenPrimary.copy(alpha = 0.08f),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        "Recommandation : ${finding.recommendation}",
                        fontSize = 11.5.sp,
                        color = AfroGreenPrimary,
                        fontWeight = FontWeight.Medium,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
        }
    }
}
