package com.aesoltec.afrowebserv.ui.mission

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.mission.MissionLogEntry
import com.aesoltec.afrowebserv.data.mission.MissionLot
import com.aesoltec.afrowebserv.data.mission.MissionRepository
import com.aesoltec.afrowebserv.data.mission.MissionTask
import com.aesoltec.afrowebserv.data.mission.MissionTaskStatus
import com.aesoltec.afrowebserv.data.mission.ParsedMissionDocument
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.InputStream

enum class MissionTab(val label: String) {
    TASKS("Tâches & Lots"),
    JOURNAL("Journal"),
    EDITOR("Éditeur MD")
}

data class MissionUiState(
    val isLoading: Boolean = true,
    val activeTab: MissionTab = MissionTab.TASKS,
    val rawMarkdown: String = "",
    val editorDraft: String = "",
    val hasUnsavedEditorChanges: Boolean = false,
    val tasks: List<MissionTask> = emptyList(),
    val logs: List<MissionLogEntry> = emptyList(),
    val selectedLot: MissionLot = MissionLot.ALL,
    val selectedStatus: MissionTaskStatus? = null,
    val searchQuery: String = "",
    val isLocallyModified: Boolean = false,
    val localFilePath: String = "",
    val statusBanner: String? = null
) {
    val totalCount: Int get() = tasks.size
    val doneCount: Int get() = tasks.count { it.status == MissionTaskStatus.DONE }
    val inProgressCount: Int get() = tasks.count { it.status == MissionTaskStatus.IN_PROGRESS }
    val todoCount: Int get() = tasks.count { it.status == MissionTaskStatus.TODO }
    val completionFraction: Float
        get() = if (tasks.isEmpty()) 0f else doneCount.toFloat() / tasks.size.toFloat()

    val filteredTasks: List<MissionTask>
        get() = tasks.filter { task ->
            val lotOk = selectedLot == MissionLot.ALL || task.lot == selectedLot
            val statusOk = selectedStatus == null || task.status == selectedStatus
            val q = searchQuery.trim()
            val queryOk = q.isEmpty() ||
                task.id.contains(q, ignoreCase = true) ||
                task.title.contains(q, ignoreCase = true) ||
                task.shortNotes.contains(q, ignoreCase = true) ||
                task.detailMarkdown.contains(q, ignoreCase = true)
            lotOk && statusOk && queryOk
        }

    val document: ParsedMissionDocument
        get() = ParsedMissionDocument(
            rawMarkdown = rawMarkdown,
            tasks = tasks,
            logs = logs,
            isLocallyModified = isLocallyModified,
            localFilePath = localFilePath
        )
}

class MissionViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = MissionRepository(application)
    private val _uiState = MutableStateFlow(MissionUiState())
    val uiState: StateFlow<MissionUiState> = _uiState.asStateFlow()

    init {
        loadMission()
    }

    fun loadMission() {
        viewModelScope.launch(Dispatchers.IO) {
            val doc = repository.loadDocument()
            applyDocument(doc)
        }
    }

    fun selectTab(tab: MissionTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun selectLot(lot: MissionLot) {
        _uiState.update { it.copy(selectedLot = lot) }
    }

    fun selectStatusFilter(status: MissionTaskStatus?) {
        _uiState.update { state ->
            state.copy(selectedStatus = if (state.selectedStatus == status) null else status)
        }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun updateEditorDraft(text: String) {
        _uiState.update { state ->
            state.copy(
                editorDraft = text,
                hasUnsavedEditorChanges = text != state.rawMarkdown
            )
        }
    }

    fun saveEditorDraft() {
        val draft = _uiState.value.editorDraft
        viewModelScope.launch(Dispatchers.IO) {
            val doc = repository.saveRawMarkdown(draft)
            applyDocument(doc, banner = "mission.md enregistré localement.")
        }
    }

    fun setTaskStatus(taskId: String, newStatus: MissionTaskStatus, commitOrDate: String? = null, notes: String? = null) {
        viewModelScope.launch(Dispatchers.IO) {
            val doc = repository.updateTaskStatus(taskId, newStatus, commitOrDate, notes)
            applyDocument(doc, banner = "$taskId → ${newStatus.label}")
        }
    }

    fun addTask(
        id: String,
        lot: MissionLot,
        title: String,
        filesConcerned: String,
        problem: String,
        expectedFix: String
    ) {
        if (title.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            val doc = repository.addTask(id, lot, title, filesConcerned, problem, expectedFix)
            applyDocument(doc, banner = "Tâche ajoutée dans mission.md")
        }
    }

    fun appendLogEntry(
        taskIds: String,
        filesSummary: String,
        technicalSummary: String,
        buildStatus: String,
        testStatus: String,
        attentionPoints: String
    ) {
        viewModelScope.launch(Dispatchers.IO) {
            val doc = repository.appendLogEntry(
                taskIds = taskIds,
                filesSummary = filesSummary,
                technicalSummary = technicalSummary,
                buildStatus = buildStatus,
                testStatus = testStatus,
                attentionPoints = attentionPoints
            )
            applyDocument(doc, banner = "Entrée ajoutée au journal des modifications.")
        }
    }

    fun importFromStream(inputStream: InputStream) {
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                repository.importMarkdown(inputStream)
            }.onSuccess { doc ->
                applyDocument(doc, banner = "Fichier mission.md importé avec succès.")
            }.onFailure { err ->
                _uiState.update { it.copy(statusBanner = "Échec d'import : ${err.message}") }
            }
        }
    }

    fun resetToBundled() {
        viewModelScope.launch(Dispatchers.IO) {
            val doc = repository.resetToBundled()
            applyDocument(doc, banner = "Restauré depuis la version embarquée (/mission/mission.md).")
        }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }

    fun buildLlmPromptForTask(task: MissionTask): String {
        return buildString {
            appendLine("Exécute la tâche `${task.id}` décrite dans `/mission/mission.md` :")
            appendLine("Titre : ${task.title}")
            if (task.detailMarkdown.isNotBlank()) {
                appendLine()
                appendLine(task.detailMarkdown)
            }
            appendLine()
            appendLine("Après implémentation et vérification (`./gradlew assembleDebug`), mets à jour le statut de `${task.id}` à `[x] Terminé` et ajoute une entrée dans le `Journal des modifications` de `/mission/mission.md`.")
        }.trim()
    }

    private fun applyDocument(doc: ParsedMissionDocument, banner: String? = null) {
        _uiState.update { state ->
            state.copy(
                isLoading = false,
                rawMarkdown = doc.rawMarkdown,
                editorDraft = doc.rawMarkdown,
                hasUnsavedEditorChanges = false,
                tasks = doc.tasks,
                logs = doc.logs,
                isLocallyModified = doc.isLocallyModified,
                localFilePath = doc.localFilePath,
                statusBanner = banner ?: state.statusBanner
            )
        }
    }
}
