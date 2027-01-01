package com.aesoltec.afrowebserv.ui.noc

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.BookmarkAdd
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.MikroTikScriptEngine
import com.aesoltec.afrowebserv.data.routeros.RollbackCheckpoint
import com.aesoltec.afrowebserv.data.routeros.SafeModeRollbackGuard
import com.aesoltec.afrowebserv.data.routeros.SavedMikroTikScript
import com.aesoltec.afrowebserv.data.routeros.ScriptAuditEntry
import com.aesoltec.afrowebserv.data.routeros.ScriptExecutionMode
import com.aesoltec.afrowebserv.data.routeros.ScriptExecutionReport
import com.aesoltec.afrowebserv.data.routeros.ScriptRiskLevel
import com.aesoltec.afrowebserv.data.routeros.ScriptVaultStore
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun ScriptRunnerScreen(
    site: MikhmonSite,
    allSites: List<MikhmonSite>,
    onNavigateBack: () -> Unit,
    onExportScript: (content: String, filename: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Exécuter", "Bibliothèque", "Historique")

    // Editor & Runner state
    var scriptName by remember { mutableStateOf("mon_script_mikrotik") }
    var scriptText by remember {
        mutableStateOf(
            "# Importer un fichier .rsc ou choisissez un modèle dans Bibliothèque\n/ip dns cache flush\n"
        )
    }
    var selectedMode by remember { mutableStateOf(ScriptExecutionMode.API_DIRECT) }
    var dryRun by remember { mutableStateOf(true) }
    var stopOnError by remember { mutableStateOf(true) }
    var cleanupAfterImport by remember { mutableStateOf(true) }
    var runOnFleet by remember { mutableStateOf(false) }
    var selectedSiteIds by remember { mutableStateOf(setOf(site.id)) }
    var ftpPortText by remember { mutableStateOf("21") }
    var isRunning by remember { mutableStateOf(false) }
    var reports by remember { mutableStateOf<List<ScriptExecutionReport>>(emptyList()) }
    var liveLogLines by remember { mutableStateOf<List<String>>(emptyList()) }
    var statusBanner by remember { mutableStateOf<String?>(null) }
    var showDangerConfirm by remember { mutableStateOf(false) }
    var autoRollbackEnabled by remember { mutableStateOf(true) }
    var armedCheckpoint by remember { mutableStateOf<Pair<MikhmonSite, RollbackCheckpoint>?>(null) }
    var isDisarmingRollback by remember { mutableStateOf(false) }

    // Vault & Audit state
    var savedScripts by remember { mutableStateOf(ScriptVaultStore.loadScripts(context)) }
    var auditEntries by remember { mutableStateOf(ScriptVaultStore.loadAudit(context)) }

    val analysis = remember(scriptText) { MikroTikScriptEngine.analyzeScript(scriptText) }

    val importFileLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { source ->
            try {
                val text = context.contentResolver.openInputStream(source)
                    ?.bufferedReader(Charsets.UTF_8)
                    ?.use { it.readText() } ?: ""
                if (text.isNotBlank()) {
                    scriptText = text
                    val displayName = source.lastPathSegment
                        ?.substringAfterLast('/')
                        ?.substringAfterLast(':')
                        ?.substringBeforeLast('.')
                        ?.ifBlank { "script_importe" } ?: "script_importe"
                    scriptName = displayName
                    val newAnalysis = MikroTikScriptEngine.analyzeScript(text)
                    selectedMode = newAnalysis.recommendedMode
                    statusBanner = "✓ Script importé ($displayName · ${newAnalysis.executableLines} commande(s)). Mode recommandé : ${newAnalysis.recommendedMode.label}"
                }
            } catch (e: Exception) {
                statusBanner = "✗ Erreur de lecture : ${e.message}"
            }
        }
    }

    fun executeNow() {
        val targets = if (runOnFleet) {
            allSites.filter { it.id in selectedSiteIds }.ifEmpty { listOf(site) }
        } else {
            listOf(site)
        }
        val ftpPort = ftpPortText.toIntOrNull()?.coerceIn(1, 65535) ?: 21
        isRunning = true
        reports = emptyList()
        liveLogLines = listOf("Démarrage sur ${targets.size} routeur(s) · Mode : ${selectedMode.label}" + if (dryRun && selectedMode == ScriptExecutionMode.API_DIRECT) " [SIMULATION]" else "")
        statusBanner = null

        scope.launch {
            val collected = mutableListOf<ScriptExecutionReport>()
            val logAcc = liveLogLines.toMutableList()

            for (targetSite in targets) {
                if (autoRollbackEnabled && !dryRun && targets.size == 1 && SafeModeRollbackGuard.isCriticalScript(scriptText)) {
                    logAcc.add("🛡 Armement de l'auto-rollback (+${SafeModeRollbackGuard.DEFAULT_DELAY_MINUTES} min) sur ${targetSite.name}…")
                    liveLogLines = logAcc.toList()
                    val (cp, armMsg) = SafeModeRollbackGuard.armRollback(targetSite)
                    logAcc.add(if (cp != null) "✓ $armMsg" else "⚠ $armMsg")
                    liveLogLines = logAcc.toList()
                    if (cp != null) {
                        armedCheckpoint = targetSite to cp
                    }
                }
                logAcc.add("▶ Cible : ${targetSite.name} (${targetSite.ip})")
                liveLogLines = logAcc.toList()

                val report = when (selectedMode) {
                    ScriptExecutionMode.API_DIRECT -> MikroTikScriptEngine.executeViaApiDirect(
                        routerName = targetSite.name,
                        host = targetSite.ip,
                        port = targetSite.port,
                        user = targetSite.user,
                        pass = targetSite.pass,
                        rawScript = scriptText,
                        dryRun = dryRun,
                        stopOnError = stopOnError,
                        onProgress = { lineRes ->
                            val prefix = when {
                                lineRes.simulated && lineRes.ok -> "[SIM]"
                                lineRes.ok -> "[OK]"
                                else -> "[ERR]"
                            }
                            logAcc.add("$prefix #${lineRes.index} ${lineRes.command} → ${lineRes.message}")
                            liveLogLines = logAcc.toList()
                        }
                    )
                    ScriptExecutionMode.FTP_IMPORT -> MikroTikScriptEngine.executeViaFtpImport(
                        routerName = targetSite.name,
                        host = targetSite.ip,
                        apiPort = targetSite.port,
                        ftpPort = ftpPort,
                        user = targetSite.user,
                        pass = targetSite.pass,
                        scriptName = scriptName,
                        rawScript = scriptText,
                        cleanupAfter = cleanupAfterImport
                    )
                    ScriptExecutionMode.SYSTEM_SCRIPT -> MikroTikScriptEngine.pushToSystemScriptAndRun(
                        routerName = targetSite.name,
                        host = targetSite.ip,
                        apiPort = targetSite.port,
                        user = targetSite.user,
                        pass = targetSite.pass,
                        scriptName = scriptName,
                        rawScript = scriptText,
                        runImmediately = !dryRun
                    )
                }

                if (selectedMode != ScriptExecutionMode.API_DIRECT) {
                    report.lines.forEach { lr ->
                        logAcc.add("${if (lr.ok) "[OK]" else "[ERR]"} ${lr.command} → ${lr.message}")
                    }
                    liveLogLines = logAcc.toList()
                }
                logAcc.add("■ ${targetSite.name} : ${report.summary} (${report.durationMs} ms)")
                liveLogLines = logAcc.toList()
                collected.add(report)

                val ts = SimpleDateFormat("dd/MM HH:mm:ss", Locale.FRANCE).format(Date())
                ScriptVaultStore.appendAudit(
                    context,
                    ScriptAuditEntry(
                        timestamp = ts,
                        scriptName = scriptName,
                        targetLabel = "${targetSite.name} (${targetSite.ip})",
                        mode = selectedMode.label,
                        risk = analysis.riskLevel.label,
                        okCount = report.succeeded,
                        failCount = report.failed,
                        durationMs = report.durationMs,
                        dryRun = dryRun && selectedMode == ScriptExecutionMode.API_DIRECT
                    )
                )
            }

            reports = collected
            auditEntries = ScriptVaultStore.loadAudit(context)
            val totalOk = collected.sumOf { it.succeeded }
            val totalErr = collected.sumOf { it.failed }
            statusBanner = if (totalErr == 0) {
                "✓ Exécution terminée ($totalOk opération(s) réussie(s) sur ${collected.size} routeur(s))."
            } else {
                "⚠ Terminé avec $totalErr erreur(s) et $totalOk succès."
            }
            isRunning = false
        }
    }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Scripts MikroTik (.rsc)", color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${site.name} · ${site.ip}", color = Color.White.copy(alpha = 0.85f), fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("script_runner_screen")
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = selectedTab, containerColor = Color.White, contentColor = AfroGreenPrimary) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, fontSize = 12.sp, fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium) }
                    )
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Button(
                                            onClick = {
                                                importFileLauncher.launch(arrayOf("text/*", "application/octet-stream", "*/*"))
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_import_rsc_file")
                                        ) {
                                            Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("Importer .rsc", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val item = SavedMikroTikScript(
                                                    id = "usr_${System.currentTimeMillis()}",
                                                    name = scriptName.ifBlank { "Script sans titre" },
                                                    description = "${analysis.executableLines} commande(s) · Risque ${analysis.riskLevel.label}",
                                                    content = scriptText
                                                )
                                                ScriptVaultStore.saveScript(context, item)
                                                savedScripts = ScriptVaultStore.loadScripts(context)
                                                statusBanner = "✓ Script sauvegardé dans votre coffre local."
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.BookmarkAdd, contentDescription = "Sauvegarder", modifier = Modifier.size(18.dp))
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                val safe = scriptName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "script" }
                                                onExportScript(scriptText, "$safe.rsc")
                                            },
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Icon(Icons.Default.Download, contentDescription = "Exporter", modifier = Modifier.size(18.dp))
                                        }
                                    }

                                    OutlinedTextField(
                                        value = scriptName,
                                        onValueChange = { scriptName = it },
                                        label = { Text("Nom du script", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        singleLine = true,
                                        modifier = Modifier.fillMaxWidth()
                                    )

                                    OutlinedTextField(
                                        value = scriptText,
                                        onValueChange = { scriptText = it },
                                        label = { Text("Contenu RouterOS (.rsc)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, lineHeight = 16.sp),
                                        minLines = 6,
                                        maxLines = 14,
                                        modifier = Modifier.fillMaxWidth().testTag("input_rsc_editor")
                                    )
                                }
                            }
                        }

                        // Pre-flight static analysis card
                        item {
                            val (bg, fg) = when (analysis.riskLevel) {
                                ScriptRiskLevel.LOW -> AfroSuccessContainer to AfroSuccess
                                ScriptRiskLevel.MEDIUM -> AfroWarningBg to AfroWarningText
                                ScriptRiskLevel.HIGH -> AfroErrorContainer to AfroError
                            }
                            Surface(
                                color = bg,
                                shape = RoundedCornerShape(14.dp),
                                border = BorderStroke(1.dp, fg.copy(alpha = 0.3f)),
                                modifier = Modifier.fillMaxWidth().testTag("card_script_analysis")
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(
                                                if (analysis.riskLevel == ScriptRiskLevel.HIGH) Icons.Default.Warning else Icons.Default.Security,
                                                contentDescription = null,
                                                tint = fg,
                                                modifier = Modifier.size(18.dp)
                                            )
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                "Analyse pré-vol · Risque ${analysis.riskLevel.label}",
                                                fontWeight = FontWeight.Bold,
                                                fontSize = 12.sp,
                                                color = fg
                                            )
                                        }
                                        Text(
                                            "${analysis.executableLines} cmd · ${analysis.commentLines} #",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            color = fg
                                        )
                                    }
                                    analysis.warnings.forEach { w ->
                                        Text("• $w", fontSize = 11.sp, color = AfroTextInk)
                                    }
                                    if (analysis.warnings.isEmpty()) {
                                        Text("Aucune commande critique détectée. Prêt pour exécution.", fontSize = 11.sp, color = AfroTextInk)
                                    }
                                }
                            }
                        }

                        // Execution options card
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text("Mode d'exécution", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        ScriptExecutionMode.entries.forEach { mode ->
                                            FilterChip(
                                                selected = selectedMode == mode,
                                                onClick = { selectedMode = mode },
                                                label = { Text(mode.label, fontSize = 11.sp) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = AfroGreenContainer,
                                                    selectedLabelColor = AfroGreenPrimary
                                                )
                                            )
                                        }
                                    }

                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        if (selectedMode == ScriptExecutionMode.API_DIRECT) {
                                            FilterChip(
                                                selected = dryRun,
                                                onClick = { dryRun = !dryRun },
                                                label = { Text("Simulation (Dry-Run)", fontSize = 11.sp) },
                                                colors = FilterChipDefaults.filterChipColors(
                                                    selectedContainerColor = AfroInfoContainer,
                                                    selectedLabelColor = AfroInfo
                                                )
                                            )
                                            FilterChip(
                                                selected = stopOnError,
                                                onClick = { stopOnError = !stopOnError },
                                                label = { Text("Stop sur erreur", fontSize = 11.sp) }
                                            )
                                        }
                                        if (selectedMode == ScriptExecutionMode.FTP_IMPORT) {
                                            FilterChip(
                                                selected = cleanupAfterImport,
                                                onClick = { cleanupAfterImport = !cleanupAfterImport },
                                                label = { Text("Supprimer .rsc après", fontSize = 11.sp) }
                                            )
                                        }
                                        if (selectedMode == ScriptExecutionMode.SYSTEM_SCRIPT) {
                                            FilterChip(
                                                selected = !dryRun,
                                                onClick = { dryRun = !dryRun },
                                                label = { Text("Exécuter après ajout", fontSize = 11.sp) }
                                            )
                                        }
                                        if (allSites.size > 1) {
                                            FilterChip(
                                                selected = runOnFleet,
                                                onClick = { runOnFleet = !runOnFleet },
                                                label = { Text("Flotte (${selectedSiteIds.size})", fontSize = 11.sp) }
                                            )
                                        }
                                    }

                                    if (selectedMode == ScriptExecutionMode.FTP_IMPORT) {
                                        OutlinedTextField(
                                            value = ftpPortText,
                                            onValueChange = { ftpPortText = it.filter { c -> c.isDigit() } },
                                            label = { Text("Port FTP du routeur (défaut 21)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            singleLine = true,
                                            modifier = Modifier.fillMaxWidth()
                                        )
                                    }

                                    if (runOnFleet && allSites.size > 1) {
                                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("Sélectionner les routeurs cibles :", fontSize = 11.sp, color = AfroTextMuted)
                                            allSites.forEach { s ->
                                                Row(verticalAlignment = Alignment.CenterVertically) {
                                                    Checkbox(
                                                        checked = s.id in selectedSiteIds,
                                                        onCheckedChange = { checked ->
                                                            selectedSiteIds = if (checked) {
                                                                selectedSiteIds + s.id
                                                            } else {
                                                                selectedSiteIds - s.id
                                                            }
                                                        }
                                                    )
                                                    Text("${s.name} (${s.ip})", fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily)
                                                }
                                            }
                                        }
                                    }

                                    if (!dryRun && !runOnFleet && SafeModeRollbackGuard.isCriticalScript(scriptText)) {
                                        Surface(
                                            color = AfroWarningBg,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Row(
                                                verticalAlignment = Alignment.CenterVertically,
                                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                            ) {
                                                Checkbox(
                                                    checked = autoRollbackEnabled,
                                                    onCheckedChange = { autoRollbackEnabled = it },
                                                    modifier = Modifier.testTag("chk_auto_rollback")
                                                )
                                                Text(
                                                    text = "Safe Mode : armer un auto-rollback (+3 min) avant exécution critique",
                                                    fontSize = 11.sp,
                                                    fontWeight = FontWeight.SemiBold,
                                                    color = AfroWarningText
                                                )
                                            }
                                        }
                                    }

                                    Button(
                                        onClick = {
                                            if (analysis.riskLevel == ScriptRiskLevel.HIGH && !dryRun) {
                                                showDangerConfirm = true
                                            } else {
                                                executeNow()
                                            }
                                        },
                                        enabled = !isRunning && scriptText.isNotBlank(),
                                        colors = ButtonDefaults.buttonColors(
                                            containerColor = if (analysis.riskLevel == ScriptRiskLevel.HIGH && !dryRun) AfroError else AfroGreenPrimary
                                        ),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_execute_script")
                                    ) {
                                        if (isRunning) {
                                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text("Exécution en cours…")
                                        } else {
                                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(
                                                when {
                                                    selectedMode == ScriptExecutionMode.API_DIRECT && dryRun -> "Simuler le script (Dry-Run)"
                                                    selectedMode == ScriptExecutionMode.FTP_IMPORT -> "Envoyer FTP & /import"
                                                    selectedMode == ScriptExecutionMode.SYSTEM_SCRIPT -> "Déployer dans /system/script"
                                                    else -> "Exécuter sur le routeur"
                                                },
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        armedCheckpoint?.let { (armedSite, cp) ->
                            item {
                                Surface(
                                    color = AfroWarningBg,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().testTag("card_armed_rollback")
                                ) {
                                    Column(
                                        modifier = Modifier.padding(12.dp),
                                        verticalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Text(
                                            text = "🛡 Auto-rollback actif sur ${armedSite.name} (+${cp.delayMinutes} min)",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            color = AfroWarningText
                                        )
                                        Text(
                                            text = "Si le routeur reste joignable et conforme, confirmez pour annuler le scheduler « ${cp.schedulerName} » et nettoyer le checkpoint.",
                                            fontSize = 11.sp,
                                            color = AfroWarningText
                                        )
                                        Button(
                                            onClick = {
                                                isDisarmingRollback = true
                                                scope.launch {
                                                    val (ok, msg) = SafeModeRollbackGuard.disarmRollback(armedSite, cp)
                                                    isDisarmingRollback = false
                                                    statusBanner = if (ok) "✓ $msg" else "⚠ $msg"
                                                    if (ok) armedCheckpoint = null
                                                }
                                            },
                                            enabled = !isDisarmingRollback,
                                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_disarm_rollback")
                                        ) {
                                            Text(
                                                text = if (isDisarmingRollback) "Annulation en cours…" else "Confirmer & annuler l'auto-rollback",
                                                fontWeight = FontWeight.Bold
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        if (statusBanner != null) {
                            item {
                                Surface(
                                    color = when {
                                        statusBanner!!.startsWith("✓") -> AfroSuccessContainer
                                        statusBanner!!.startsWith("⚠") -> AfroWarningBg
                                        else -> AfroErrorContainer
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(statusBanner ?: "", fontSize = 12.sp, color = AfroTextInk, modifier = Modifier.padding(10.dp))
                                }
                            }
                        }

                        if (liveLogLines.isNotEmpty()) {
                            item {
                                Surface(
                                    color = Color(0xFF0F1D18),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        liveLogLines.forEach { line ->
                                            val c = when {
                                                line.startsWith("[ERR]") -> Color(0xFFFCA5A5)
                                                line.startsWith("[SIM]") -> Color(0xFF93C5FD)
                                                line.startsWith("▶") || line.startsWith("■") -> Color(0xFFFCD34D)
                                                else -> Color(0xFFD5F5E3)
                                            }
                                            Text(line, color = c, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, lineHeight = 14.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        if (savedScripts.isNotEmpty()) {
                            item {
                                Text("Mon coffre de scripts (${savedScripts.size})", fontWeight = FontWeight.Bold, color = AfroGreenPrimary, fontSize = 13.sp)
                            }
                            items(savedScripts, key = { it.id }) { s ->
                                ScriptTemplateCard(
                                    script = s,
                                    onLoad = {
                                        scriptName = s.name
                                        scriptText = s.content
                                        selectedMode = MikroTikScriptEngine.analyzeScript(s.content).recommendedMode
                                        selectedTab = 0
                                    },
                                    onDelete = {
                                        ScriptVaultStore.deleteScript(context, s.id)
                                        savedScripts = ScriptVaultStore.loadScripts(context)
                                    }
                                )
                            }
                        }
                        item {
                            Text("Bibliothèque d'expert MikroTik", fontWeight = FontWeight.Bold, color = AfroTextInk, fontSize = 13.sp)
                        }
                        items(MikroTikScriptEngine.builtInTemplates, key = { it.id }) { tpl ->
                            ScriptTemplateCard(
                                script = tpl,
                                onLoad = {
                                    scriptName = tpl.name
                                    scriptText = tpl.content
                                    selectedMode = MikroTikScriptEngine.analyzeScript(tpl.content).recommendedMode
                                    selectedTab = 0
                                },
                                onDelete = null
                            )
                        }
                    }

                    2 -> {
                        if (auditEntries.isEmpty()) {
                            item {
                                Text("Aucune exécution enregistrée pour le moment.", color = AfroTextMuted, fontSize = 13.sp)
                            }
                        } else {
                            item {
                                OutlinedButton(
                                    onClick = {
                                        ScriptVaultStore.clearAudit(context)
                                        auditEntries = emptyList()
                                    },
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Text("Effacer l'historique d'audit")
                                }
                            }
                            items(auditEntries) { a ->
                                val bg = if (a.failCount > 0) AfroErrorContainer else if (a.dryRun) AfroInfoContainer else AfroSuccessContainer
                                Surface(color = bg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                            Text(a.scriptName, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AfroTextInk)
                                            Text(a.timestamp, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = AfroTextMuted)
                                        }
                                        Text("${a.targetLabel} · ${a.mode}", fontSize = 11.sp, color = AfroTextMuted)
                                        Text(
                                            "${if (a.dryRun) "SIMULATION · " else ""}${a.okCount} OK / ${a.failCount} ERR · Risque ${a.risk} · ${a.durationMs} ms",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 10.sp,
                                            fontWeight = FontWeight.Bold,
                                            color = AfroTextInk
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDangerConfirm) {
        AlertDialog(
            onDismissRequest = { showDangerConfirm = false },
            title = { Text("Confirmation — Script à risque CRITIQUE") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("L'analyse statique a détecté des commandes potentiellement destructrices ou pouvant couper l'accès au routeur :")
                    analysis.warnings.take(5).forEach { Text("• $it", fontSize = 12.sp, color = AfroError) }
                    Text("Êtes-vous sûr de vouloir exécuter ce script maintenant ?", fontWeight = FontWeight.Bold)
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDangerConfirm = false
                        executeNow()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroError)
                ) { Text("Exécuter quand même") }
            },
            dismissButton = {
                TextButton(onClick = { showDangerConfirm = false }) { Text("Annuler") }
            }
        )
    }
}

@Composable
private fun ScriptTemplateCard(
    script: SavedMikroTikScript,
    onLoad: () -> Unit,
    onDelete: (() -> Unit)?
) {
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(Icons.Default.Code, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(script.name, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk)
                    Text(
                        "${script.category}${if (script.updatedAt.isNotBlank()) " · ${script.updatedAt}" else ""}",
                        fontSize = 10.sp,
                        color = AfroGreenPrimary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                if (onDelete != null) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = AfroError)
                    }
                }
            }
            Text(script.description, fontSize = 11.sp, color = AfroTextMuted)
            OutlinedButton(
                onClick = onLoad,
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Charger dans l'éditeur", fontSize = 12.sp, fontWeight = FontWeight.Bold)
            }
        }
    }
}
