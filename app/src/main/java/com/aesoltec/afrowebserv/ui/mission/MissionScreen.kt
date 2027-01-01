package com.aesoltec.afrowebserv.ui.mission

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.core.content.FileProvider
import java.io.File
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayCircleOutline
import androidx.compose.material.icons.filled.RadioButtonUnchecked
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material.icons.filled.Visibility
import com.aesoltec.afrowebserv.data.mission.MissionPdfReportGenerator
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aesoltec.afrowebserv.data.mission.MissionLogEntry
import com.aesoltec.afrowebserv.data.mission.MissionLot
import com.aesoltec.afrowebserv.data.mission.MissionTask
import com.aesoltec.afrowebserv.data.mission.MissionTaskStatus
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroGoldContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDeep
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOnGoldContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MissionScreen(
    onNavigateBack: () -> Unit,
    onExportMarkdown: (markdown: String, filename: String) -> Unit,
    onImportMarkdown: (onLoaded: (java.io.InputStream) -> Unit) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: MissionViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var editingTask by remember { mutableStateOf<MissionTask?>(null) }
    var showAddTaskDialog by remember { mutableStateOf(false) }
    var showAddLogDialog by remember { mutableStateOf(false) }
    var showResetDialog by remember { mutableStateOf(false) }
    var showPdfDialog by remember { mutableStateOf(false) }
    var isPreviewMode by remember { mutableStateOf(false) }

    BackHandler(onBack = onNavigateBack)

    fun copyToClipboard(label: String, content: String) {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as? ClipboardManager
        cm?.setPrimaryClip(ClipData.newPlainText(label, content))
        Toast.makeText(context, "$label copié dans le presse-papiers", Toast.LENGTH_SHORT).show()
    }

    fun shareMarkdown(markdown: String) {
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/markdown"
            putExtra(Intent.EXTRA_SUBJECT, "AfroWebServ — mission.md")
            putExtra(Intent.EXTRA_TEXT, markdown)
        }
        runCatching {
            context.startActivity(Intent.createChooser(intent, "Partager mission.md"))
        }.onFailure {
            Toast.makeText(context, "Aucune application de partage disponible", Toast.LENGTH_SHORT).show()
        }
    }

    var showTopBarMenu by remember { mutableStateOf(false) }

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("mission_screen"),
        contentWindowInsets = WindowInsets(0),
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Mission & Roadmap",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = if (uiState.isLocallyModified) "mission.md (modifiée)" else "/mission/mission.md",
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.8f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("btn_mission_back")
                    ) {
                        Icon(
                            Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Retour",
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showPdfDialog = true },
                        modifier = Modifier.testTag("btn_mission_pdf")
                    ) {
                        Icon(Icons.Default.PictureAsPdf, contentDescription = "Rapport PDF Chantier", tint = Color.White)
                    }
                    Box {
                        IconButton(
                            onClick = { showTopBarMenu = true },
                            modifier = Modifier.testTag("btn_mission_more_menu")
                        ) {
                            Icon(Icons.Default.MoreVert, contentDescription = "Plus d'actions", tint = Color.White)
                        }
                        DropdownMenu(
                            expanded = showTopBarMenu,
                            onDismissRequest = { showTopBarMenu = false }
                        ) {
                            DropdownMenuItem(
                                text = { Text("Importer mission.md") },
                                leadingIcon = { Icon(Icons.Default.UploadFile, contentDescription = null) },
                                onClick = {
                                    showTopBarMenu = false
                                    onImportMarkdown { stream -> viewModel.importFromStream(stream) }
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Exporter mission.md") },
                                leadingIcon = { Icon(Icons.Default.Download, contentDescription = null) },
                                onClick = {
                                    showTopBarMenu = false
                                    onExportMarkdown(uiState.rawMarkdown, "mission.md")
                                }
                            )
                            DropdownMenuItem(
                                text = { Text("Partager mission.md") },
                                leadingIcon = { Icon(Icons.Default.Share, contentDescription = null) },
                                onClick = {
                                    showTopBarMenu = false
                                    shareMarkdown(uiState.rawMarkdown)
                                }
                            )
                        }
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AfroGreenPrimary)
            )
        },
        floatingActionButton = {
            when (uiState.activeTab) {
                MissionTab.TASKS -> FloatingActionButton(
                    onClick = { showAddTaskDialog = true },
                    containerColor = AfroGreenPrimary,
                    contentColor = Color.White,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .testTag("fab_add_mission_task")
                ) {
                    Icon(Icons.Default.Add, contentDescription = "Ajouter une tâche")
                }
                MissionTab.JOURNAL -> FloatingActionButton(
                    onClick = { showAddLogDialog = true },
                    containerColor = AfroGoldSecondary,
                    contentColor = AfroOnGoldContainer,
                    modifier = Modifier
                        .navigationBarsPadding()
                        .testTag("fab_add_mission_log")
                ) {
                    Icon(Icons.Default.History, contentDescription = "Ajouter une entrée au journal")
                }
                MissionTab.EDITOR -> Unit
            }
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            MissionProgressHeader(
                uiState = uiState,
                onResetClick = { showResetDialog = true },
                onOpenPdfReport = { showPdfDialog = true }
            )

            AnimatedVisibility(visible = uiState.statusBanner != null) {
                Surface(
                    color = AfroSuccessContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = uiState.statusBanner.orEmpty(),
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AfroGreenDark,
                            modifier = Modifier.weight(1f)
                        )
                        TextButton(onClick = { viewModel.clearBanner() }) {
                            Text("OK", color = AfroGreenPrimary, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            }

            PrimaryTabRow(
                selectedTabIndex = uiState.activeTab.ordinal,
                containerColor = Color.White,
                contentColor = AfroGreenPrimary
            ) {
                MissionTab.entries.forEach { tab ->
                    val badgeCount = when (tab) {
                        MissionTab.TASKS -> uiState.totalCount
                        MissionTab.JOURNAL -> uiState.logs.size
                        MissionTab.EDITOR -> null
                    }
                    Tab(
                        selected = uiState.activeTab == tab,
                        onClick = { viewModel.selectTab(tab) },
                        modifier = Modifier.testTag("tab_mission_${tab.name.lowercase()}"),
                        text = {
                            Text(
                                text = if (badgeCount != null) "${tab.label} ($badgeCount)" else tab.label,
                                fontWeight = if (uiState.activeTab == tab) FontWeight.Bold else FontWeight.Medium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    )
                }
            }

            when (uiState.activeTab) {
                MissionTab.TASKS -> MissionTasksContent(
                    uiState = uiState,
                    onSearchChange = viewModel::updateSearchQuery,
                    onSelectLot = viewModel::selectLot,
                    onSelectStatus = viewModel::selectStatusFilter,
                    onEditTaskStatus = { editingTask = it },
                    onCopyPrompt = { task ->
                        copyToClipboard("Prompt ${task.id}", viewModel.buildLlmPromptForTask(task))
                    }
                )
                MissionTab.JOURNAL -> MissionJournalContent(
                    logs = uiState.logs,
                    onOpenAddLog = { showAddLogDialog = true }
                )
                MissionTab.EDITOR -> MissionEditorContent(
                    uiState = uiState,
                    isPreviewMode = isPreviewMode,
                    onTogglePreview = { isPreviewMode = !isPreviewMode },
                    onDraftChange = viewModel::updateEditorDraft,
                    onSaveDraft = viewModel::saveEditorDraft,
                    onCopyAll = { copyToClipboard("mission.md", uiState.editorDraft) },
                    onResetClick = { showResetDialog = true }
                )
            }
        }
    }

    editingTask?.let { task ->
        UpdateTaskStatusDialog(
            task = task,
            onDismiss = { editingTask = null },
            onConfirm = { status, commit, notes ->
                viewModel.setTaskStatus(task.id, status, commit, notes)
                editingTask = null
            }
        )
    }

    if (showAddTaskDialog) {
        AddMissionTaskDialog(
            onDismiss = { showAddTaskDialog = false },
            onAdd = { id, lot, title, files, problem, fix ->
                viewModel.addTask(id, lot, title, files, problem, fix)
                showAddTaskDialog = false
            }
        )
    }

    if (showAddLogDialog) {
        AddMissionLogDialog(
            onDismiss = { showAddLogDialog = false },
            onAddLog = { ids, files, summary, build, tests, attention ->
                viewModel.appendLogEntry(ids, files, summary, build, tests, attention)
                showAddLogDialog = false
            }
        )
    }

    if (showResetDialog) {
        ConfirmResetMissionDialog(
            onDismiss = { showResetDialog = false },
            onConfirmReset = {
                viewModel.resetToBundled()
                showResetDialog = false
            }
        )
    }

    if (showPdfDialog) {
        ExportMissionPdfDialog(
            doc = uiState.document,
            onDismiss = { showPdfDialog = false },
            onPrintPdf = { techName ->
                showPdfDialog = false
                MissionPdfReportGenerator.printReport(context, uiState.document, techName)
            },
            onShareReport = { techName ->
                showPdfDialog = false
                runCatching {
                    val html = MissionPdfReportGenerator.buildReportHtml(context, uiState.document, techName)
                    val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
                    val now = System.currentTimeMillis()
                    reportsDir.listFiles()?.forEach { old ->
                        if (now - old.lastModified() > 3_600_000L) old.delete()
                    }
                    val reportFile = File(reportsDir, "rapport_mission_$now.html")
                    reportFile.writeText(html, Charsets.UTF_8)
                    val uri = FileProvider.getUriForFile(
                        context,
                        "${context.packageName}.fileprovider",
                        reportFile
                    )
                    val summary = "Rapport de mission AfroWebServ (${uiState.doneCount}/${uiState.totalCount} tâches terminées) — $techName"
                    val intent = Intent(Intent.ACTION_SEND).apply {
                        type = "text/html"
                        putExtra(Intent.EXTRA_SUBJECT, "Rapport Mission AfroWebServ — $techName")
                        putExtra(Intent.EXTRA_TEXT, summary)
                        putExtra(Intent.EXTRA_STREAM, uri)
                        addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
                    }
                    context.startActivity(Intent.createChooser(intent, "Partager le rapport de mission"))
                }.onFailure {
                    Toast.makeText(context, "Impossible de partager le rapport HTML", Toast.LENGTH_SHORT).show()
                }
            },
            onExportHtml = { techName ->
                showPdfDialog = false
                val html = MissionPdfReportGenerator.buildReportHtml(context, uiState.document, techName)
                onExportMarkdown(html, "rapport_mission_${System.currentTimeMillis()}.html")
            }
        )
    }
}

@Composable
private fun MissionProgressHeader(
    uiState: MissionUiState,
    onResetClick: () -> Unit,
    onOpenPdfReport: () -> Unit = {}
) {
    val pct = (uiState.completionFraction * 100).toInt()
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                Brush.horizontalGradient(listOf(AfroGreenDeep, AfroGreenPrimary))
            )
            .padding(horizontal = 16.dp, vertical = 12.dp)
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Avancement global : $pct% (${uiState.doneCount}/${uiState.totalCount})",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Surface(
                        color = Color.White.copy(alpha = 0.2f),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .clickable(onClick = onOpenPdfReport)
                            .testTag("btn_mission_open_pdf_header")
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.PictureAsPdf,
                                contentDescription = "Rapport PDF",
                                tint = Color.White,
                                modifier = Modifier.size(14.dp)
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(
                                text = "PDF A4",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White
                            )
                        }
                    }

                    if (uiState.isLocallyModified) {
                        Surface(
                            color = AfroGoldSecondary,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .clickable(onClick = onResetClick)
                                .testTag("btn_mission_reset_badge")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    Icons.Default.Restore,
                                    contentDescription = "Réinitialiser",
                                    tint = AfroOnGoldContainer,
                                    modifier = Modifier.size(14.dp)
                                )
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = "Réinitialiser",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AfroOnGoldContainer
                                )
                            }
                        }
                    }
                }
            }

            LinearProgressIndicator(
                progress = { uiState.completionFraction },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp)),
                color = AfroGoldSecondary,
                trackColor = Color.White.copy(alpha = 0.22f)
            )

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("À faire : ${uiState.todoCount}", fontSize = 12.sp, color = Color.White.copy(alpha = 0.85f))
                Text("En cours : ${uiState.inProgressCount}", fontSize = 12.sp, color = AfroGoldContainer)
                Text("Terminé : ${uiState.doneCount}", fontSize = 12.sp, color = AfroSuccessContainer)
            }
        }
    }
}

@Composable
private fun MissionTasksContent(
    uiState: MissionUiState,
    onSearchChange: (String) -> Unit,
    onSelectLot: (MissionLot) -> Unit,
    onSelectStatus: (MissionTaskStatus?) -> Unit,
    onEditTaskStatus: (MissionTask) -> Unit,
    onCopyPrompt: (MissionTask) -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onSearchChange,
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                placeholder = { Text("Filtrer par ID, fichier, mot-clé…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("input_mission_search")
            )
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MissionLot.entries.forEach { lot ->
                    FilterChip(
                        selected = uiState.selectedLot == lot,
                        onClick = { onSelectLot(lot) },
                        label = { Text(lot.label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroGreenPrimary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("filter_lot_${lot.name.lowercase()}")
                    )
                }
            }
        }

        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                MissionTaskStatus.entries.forEach { st ->
                    FilterChip(
                        selected = uiState.selectedStatus == st,
                        onClick = { onSelectStatus(st) },
                        label = { Text(st.label, fontSize = 12.sp) },
                        modifier = Modifier.testTag("filter_status_${st.name.lowercase()}")
                    )
                }
            }
        }

        val itemsList = uiState.filteredTasks
        if (itemsList.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text("Aucune tâche correspondante", fontWeight = FontWeight.Bold, color = AfroTextInk)
                        Text(
                            "Modifiez vos filtres ou ajoutez une nouvelle tâche avec le bouton +.",
                            fontSize = 12.sp,
                            color = AfroTextMuted
                        )
                    }
                }
            }
        } else {
            items(itemsList, key = { it.id }) { task ->
                MissionTaskCard(
                    task = task,
                    onEditStatus = { onEditTaskStatus(task) },
                    onCopyPrompt = { onCopyPrompt(task) }
                )
            }
        }
    }
}

@Composable
private fun MissionTaskCard(
    task: MissionTask,
    onEditStatus: () -> Unit,
    onCopyPrompt: () -> Unit
) {
    var expanded by remember(task.id) { mutableStateOf(false) }

    val (statusBg, statusFg, statusIcon) = when (task.status) {
        MissionTaskStatus.DONE -> Triple(AfroSuccessContainer, AfroSuccess, Icons.Default.CheckCircle)
        MissionTaskStatus.IN_PROGRESS -> Triple(AfroWarningBg, AfroWarningText, Icons.Default.PlayCircleOutline)
        MissionTaskStatus.TODO -> Triple(AfroInfoContainer, AfroInfo, Icons.Default.RadioButtonUnchecked)
    }

    val lotColor = when (task.lot) {
        MissionLot.AUDIT -> Color(0xFFD97706)
        MissionLot.RELIABILITY -> AfroInfo
        MissionLot.SECURITY -> Color(0xFFC62828)
        MissionLot.PLAY -> AfroGoldDark
        MissionLot.ARCHITECTURE -> AfroPurple
        MissionLot.INNOVATION, MissionLot.ALL -> AfroGreenPrimary
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable { expanded = !expanded }
            .testTag("mission_task_card_${task.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(
                        color = lotColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = task.id,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = lotColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                    Text(
                        text = task.category,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AfroTextMuted
                    )
                }

                Surface(
                    color = statusBg,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.clickable(onClick = onEditStatus)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(statusIcon, contentDescription = null, tint = statusFg, modifier = Modifier.size(14.dp))
                        Text(
                            text = task.status.label,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusFg
                        )
                    }
                }
            }

            Text(
                text = task.title,
                fontWeight = FontWeight.Bold,
                fontSize = 15.sp,
                color = AfroTextInk
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = if (task.commitOrDate != "—") "Maj : ${task.commitOrDate}" else task.shortNotes,
                    fontSize = 12.sp,
                    color = AfroTextMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                Icon(
                    imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                    contentDescription = if (expanded) "Réduire" else "Déplier",
                    tint = AfroTextMuted
                )
            }

            AnimatedVisibility(visible = expanded) {
                Column(
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.padding(top = 4.dp)
                ) {
                    if (task.detailMarkdown.isNotBlank()) {
                        Surface(
                            color = AfroBackground,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = task.detailMarkdown,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = AfroTextInk,
                                modifier = Modifier.padding(12.dp)
                            )
                        }
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onEditStatus,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_status_${task.id}")
                        ) {
                            Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Statut", fontSize = 12.sp)
                        }
                        Button(
                            onClick = onCopyPrompt,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_copy_prompt_${task.id}")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Prompt LLM", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MissionJournalContent(
    logs: List<MissionLogEntry>,
    onOpenAddLog: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            OutlinedButton(
                onClick = onOpenAddLog,
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_add_journal_entry")
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Ajouter une intervention au journal", fontWeight = FontWeight.SemiBold)
            }
        }

        if (logs.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.History,
                            contentDescription = null,
                            tint = AfroGreenPrimary,
                            modifier = Modifier.size(36.dp)
                        )
                        Text(
                            "Aucune intervention enregistrée",
                            fontWeight = FontWeight.Bold,
                            color = AfroTextInk
                        )
                        Text(
                            "Les comptes-rendus ajoutés par votre LLM codeur (ou manuellement ici) apparaîtront chronologiquement.",
                            fontSize = 12.sp,
                            color = AfroTextMuted
                        )
                    }
                }
            }
        } else {
            items(logs) { entry ->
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
                        Text(
                            text = entry.header,
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = AfroGreenPrimary
                        )
                        if (entry.bodyMarkdown.isNotBlank()) {
                            Text(
                                text = entry.bodyMarkdown,
                                fontSize = 12.sp,
                                lineHeight = 18.sp,
                                color = AfroTextInk
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MissionEditorContent(
    uiState: MissionUiState,
    isPreviewMode: Boolean,
    onTogglePreview: () -> Unit,
    onDraftChange: (String) -> Unit,
    onSaveDraft: () -> Unit,
    onCopyAll: () -> Unit,
    onResetClick: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .navigationBarsPadding()
            .padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onTogglePreview,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_toggle_md_preview")
            ) {
                Icon(
                    if (isPreviewMode) Icons.Default.Edit else Icons.Default.Visibility,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isPreviewMode) "Éditer" else "Aperçu", fontSize = 12.sp)
            }
            OutlinedButton(
                onClick = onCopyAll,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_copy_all_md")
            ) {
                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Copier tout", fontSize = 12.sp)
            }
            if (uiState.isLocallyModified) {
                OutlinedButton(
                    onClick = onResetClick,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_reset_md_editor")
                ) {
                    Icon(Icons.Default.RestartAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Origine", fontSize = 12.sp)
                }
            }
            Button(
                onClick = onSaveDraft,
                enabled = uiState.hasUnsavedEditorChanges,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.heightIn(min = 48.dp).testTag("btn_save_md_editor")
            ) {
                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text("Enregistrer", fontSize = 12.sp)
            }
        }

        if (isPreviewMode) {
            Surface(
                color = Color.White,
                shape = RoundedCornerShape(16.dp),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
            ) {
                Text(
                    text = uiState.editorDraft,
                    fontSize = 13.sp,
                    lineHeight = 20.sp,
                    color = AfroTextInk,
                    modifier = Modifier
                        .verticalScroll(rememberScrollState())
                        .padding(14.dp)
                )
            }
        } else {
            OutlinedTextField(
                value = uiState.editorDraft,
                onValueChange = onDraftChange,
                textStyle = TextStyle(
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 12.sp,
                    lineHeight = 18.sp,
                    color = AfroTextInk
                ),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("input_mission_markdown_editor")
            )
        }
    }
}
