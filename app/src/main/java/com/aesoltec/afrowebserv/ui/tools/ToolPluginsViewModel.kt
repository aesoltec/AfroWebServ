package com.aesoltec.afrowebserv.ui.tools

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.security.assessment.AuditScopePolicy
import com.aesoltec.afrowebserv.data.storage.AfroLocalDatabase
import com.aesoltec.afrowebserv.data.storage.ToolExecutionEntity
import com.aesoltec.afrowebserv.data.tools.AutonomousToolResolver
import com.aesoltec.afrowebserv.data.tools.ExecutionMode
import com.aesoltec.afrowebserv.data.tools.LocalBinaryExecutor
import com.aesoltec.afrowebserv.data.tools.NativeDiagnosticExecutor
import com.aesoltec.afrowebserv.data.tools.RemoteSshExecutor
import com.aesoltec.afrowebserv.data.tools.SshConnectionConfig
import com.aesoltec.afrowebserv.data.tools.SshCredentialVault
import com.aesoltec.afrowebserv.data.tools.ToolCategory
import com.aesoltec.afrowebserv.data.tools.ToolDefinition
import com.aesoltec.afrowebserv.data.tools.ToolExecutionState
import com.aesoltec.afrowebserv.data.tools.ToolExecutor
import com.aesoltec.afrowebserv.data.tools.ToolHistoryRepository
import com.aesoltec.afrowebserv.data.tools.ToolParameterValidator
import com.aesoltec.afrowebserv.data.tools.ToolProfileRepository
import com.aesoltec.afrowebserv.data.tools.ToolReportParser
import com.aesoltec.afrowebserv.data.tools.ToolReportPdfExporter
import com.aesoltec.afrowebserv.data.tools.ToolRunStatus
import com.aesoltec.afrowebserv.data.tools.ToolStructuredReport
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ToolCatalogTab { TOOLS, DEPLOYMENT, HISTORY }
enum class ToolRunViewTab { CONSOLE, STRUCTURED_REPORT }

data class ToolPluginsUiState(
    val tools: List<ToolDefinition> = emptyList(),
    val selectedCategory: ToolCategory? = null,
    val searchQuery: String = "",
    val catalogTab: ToolCatalogTab = ToolCatalogTab.TOOLS,
    val activeTool: ToolDefinition? = null,
    val parameterValues: Map<String, String> = emptyMap(),
    val validationErrors: Map<String, String> = emptyMap(),
    val authorizationConfirmed: Boolean = true,
    val selectedScope: AuditScopePolicy? = null,
    val executionState: ToolExecutionState = ToolExecutionState(),
    val structuredReport: ToolStructuredReport? = null,
    val activeRunTab: ToolRunViewTab = ToolRunViewTab.CONSOLE,
    val sshConfig: SshConnectionConfig = SshConnectionConfig(),
    val bannerMessage: String? = null
)

class ToolPluginsViewModel(application: Application) : AndroidViewModel(application) {

    private val profileRepository = ToolProfileRepository(application)
    private val historyRepository = ToolHistoryRepository(application)
    private val sshVault = SshCredentialVault(application)
    private val db = AfroLocalDatabase.getInstance(application)

    private val _uiState = MutableStateFlow(
        ToolPluginsUiState(sshConfig = sshVault.load())
    )
    val uiState: StateFlow<ToolPluginsUiState> = _uiState.asStateFlow()

    val historyList: StateFlow<List<ToolExecutionEntity>> = historyRepository.observeHistory()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val savedScopes: StateFlow<List<AuditScopePolicy>> = db.securityAssessmentDao().observeScopes()
        .map { entities -> entities.map { it.toPolicy() } }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private var activeExecutor: ToolExecutor? = null
    private var stateForwardJob: Job? = null
    private var executionJob: Job? = null

    init {
        refreshProfiles()
        viewModelScope.launch {
            ToolProfileRepository.profileVersionFlow.collectLatest { version ->
                if (version > 0L) {
                    val loaded = profileRepository.loadToolProfiles()
                    _uiState.update { it.copy(tools = loaded, sshConfig = sshVault.load()) }
                }
            }
        }
        viewModelScope.launch {
            SshCredentialVault.configVersionFlow.collectLatest { version ->
                if (version > 0L) {
                    _uiState.update { it.copy(sshConfig = sshVault.load()) }
                }
            }
        }
    }

    fun refreshProfiles() {
        viewModelScope.launch {
            val loaded = profileRepository.loadToolProfiles()
            _uiState.update { it.copy(tools = loaded, sshConfig = sshVault.load()) }
        }
    }

    fun selectCategory(category: ToolCategory?) {
        _uiState.update { it.copy(selectedCategory = category) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun selectCatalogTab(tab: ToolCatalogTab) {
        _uiState.update { it.copy(catalogTab = tab) }
    }

    fun openTool(tool: ToolDefinition) {
        stopExecution(forceCancelJob = true)
        val defaults = tool.parameters.associate { it.key to it.defaultValue }
        _uiState.update {
            it.copy(
                activeTool = tool,
                parameterValues = defaults,
                validationErrors = emptyMap(),
                authorizationConfirmed = true,
                executionState = ToolExecutionState(),
                structuredReport = null,
                activeRunTab = ToolRunViewTab.CONSOLE,
                bannerMessage = null
            )
        }
    }

    fun closeTool() {
        stopExecution(forceCancelJob = true)
        _uiState.update {
            it.copy(
                activeTool = null,
                validationErrors = emptyMap(),
                executionState = ToolExecutionState(),
                structuredReport = null
            )
        }
    }

    fun updateParameter(key: String, value: String) {
        _uiState.update { state ->
            val updatedParams = state.parameterValues.toMutableMap().apply { put(key, value) }
            val updatedErrors = state.validationErrors.toMutableMap().apply { remove(key) }
            state.copy(parameterValues = updatedParams, validationErrors = updatedErrors)
        }
    }

    fun setAuthorizationConfirmed(confirmed: Boolean) {
        _uiState.update { it.copy(authorizationConfirmed = confirmed) }
    }

    fun selectScope(scope: AuditScopePolicy?) {
        _uiState.update { it.copy(selectedScope = scope) }
    }

    fun selectRunTab(tab: ToolRunViewTab) {
        _uiState.update { it.copy(activeRunTab = tab) }
    }

    fun clearBanner() {
        _uiState.update { it.copy(bannerMessage = null) }
    }

    fun executeActiveTool() {
        val state = _uiState.value
        val tool = state.activeTool ?: return
        if (state.executionState.status == ToolRunStatus.RUNNING) return

        val validation = ToolParameterValidator.validateAll(tool.parameters, state.parameterValues)
        if (!validation.isValid) {
            _uiState.update {
                it.copy(
                    validationErrors = validation.errorsByKey,
                    bannerMessage = "Corrigez les paramètres invalides avant d'exécuter l'outil."
                )
            }
            return
        }

        val currentSsh = sshVault.load()
        val arm64Ready = if (tool.executionMode == ExecutionMode.LOCAL_BINARY_ARM64) {
            LocalBinaryExecutor.isBinaryAvailable(getApplication(), tool.binaryName)
        } else {
            false
        }
        val adaptation = AutonomousToolResolver.adapt(
            tool = tool,
            params = validation.normalizedValues,
            sshConfigured = currentSsh.isConfigured,
            arm64BinaryAvailable = arm64Ready
        )
        val effectiveTool = adaptation.effectiveTool
        val effectiveParams = adaptation.effectiveParams

        val executor: ToolExecutor = when (effectiveTool.executionMode) {
            ExecutionMode.NATIVE_KOTLIN -> NativeDiagnosticExecutor(getApplication<Application>())
            ExecutionMode.LOCAL_BINARY_ARM64 -> LocalBinaryExecutor(getApplication())
            ExecutionMode.REMOTE_SSH -> RemoteSshExecutor(getApplication(), sshVault)
        }

        activeExecutor = executor
        stateForwardJob?.cancel()
        stateForwardJob = viewModelScope.launch {
            executor.executionState.collectLatest { execState ->
                _uiState.update { it.copy(executionState = execState) }
            }
        }

        _uiState.update {
            it.copy(
                validationErrors = emptyMap(),
                structuredReport = null,
                activeRunTab = ToolRunViewTab.CONSOLE,
                bannerMessage = adaptation.adaptationReason
            )
        }

        executionJob?.cancel()
        executionJob = viewModelScope.launch {
            val result = executor.execute(
                tool = effectiveTool,
                validatedParams = effectiveParams,
                scopePolicy = state.selectedScope,
                authorizationConfirmed = state.authorizationConfirmed
            )

            val report = ToolReportParser.parse(
                tool = effectiveTool,
                rawOutput = result.rawOutput,
                runStatus = result.status
            )

            historyRepository.saveExecution(
                tool = tool,
                parameters = effectiveParams,
                result = result,
                report = report
            )

            _uiState.update { current ->
                current.copy(
                    structuredReport = report,
                    sshConfig = sshVault.load(),
                    activeRunTab = if (result.status == ToolRunStatus.COMPLETED && report.findings.isNotEmpty()) {
                        ToolRunViewTab.STRUCTURED_REPORT
                    } else {
                        current.activeRunTab
                    },
                    bannerMessage = result.errorMessage ?: adaptation.adaptationReason
                )
            }
        }
    }

    fun stopExecution(forceCancelJob: Boolean = false) {
        activeExecutor?.stop()
        if (forceCancelJob) {
            executionJob?.cancel()
            activeExecutor = null
        }
    }

    fun saveSshConfig(config: SshConnectionConfig) {
        sshVault.save(config)
        _uiState.update {
            it.copy(
                sshConfig = sshVault.load(),
                bannerMessage = "Profil SSH enregistré (clé chiffrée Android Keystore)."
            )
        }
    }

    fun clearSshConfig() {
        sshVault.clear()
        _uiState.update {
            it.copy(
                sshConfig = SshConnectionConfig(),
                bannerMessage = "Profil SSH effacé du coffre Keystore."
            )
        }
    }

    fun importCustomProfileJson(rawJson: String) {
        viewModelScope.launch {
            val res = profileRepository.importCustomProfile(rawJson)
            res.onSuccess { tool ->
                refreshProfiles()
                _uiState.update {
                    it.copy(bannerMessage = "Profil « ${tool.name} » importé et prêt.")
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(bannerMessage = err.message ?: "Échec d'import du profil JSON.")
                }
            }
        }
    }

    fun importCustomProfileUri(uri: Uri) {
        viewModelScope.launch {
            val packResult = profileRepository.importPackFromUris(listOf(uri))
            if (packResult.importedTools.isNotEmpty()) {
                refreshProfiles()
                val names = packResult.importedTools.joinToString(", ") { it.name }
                _uiState.update {
                    it.copy(bannerMessage = "Profil(s) importé(s) : $names.")
                }
            } else {
                val reason = packResult.skippedEntries.firstOrNull()
                    ?: "Impossible d'importer le fichier sélectionné."
                _uiState.update {
                    it.copy(bannerMessage = reason)
                }
            }
        }
    }

    fun openHistoryEntry(entry: ToolExecutionEntity) {
        val matchingTool = _uiState.value.tools.firstOrNull { it.id == entry.toolId }
            ?: ToolDefinition(
                id = entry.toolId,
                name = entry.toolName,
                category = ToolCategory.entries.firstOrNull { it.displayName == entry.category } ?: ToolCategory.SYSTEME,
                description = "Historique hors-ligne enregistré en base Room",
                executionMode = runCatching { ExecutionMode.valueOf(entry.executionMode) }.getOrDefault(ExecutionMode.NATIVE_KOTLIN),
                commandTemplate = "",
                outputFormat = com.aesoltec.afrowebserv.data.tools.OutputFormat.RAW_TEXT
            )

        val decodedReport = historyRepository.decodeReport(entry)
        val lines = if (entry.rawOutput.isBlank()) {
            listOf("(Aucune sortie — statut ${entry.status})")
        } else {
            entry.rawOutput.lines()
        }
        val status = runCatching { ToolRunStatus.valueOf(entry.status) }.getOrDefault(ToolRunStatus.COMPLETED)

        _uiState.update {
            it.copy(
                activeTool = matchingTool,
                executionState = ToolExecutionState(
                    status = status,
                    progress = 1f,
                    consoleLines = lines,
                    rawOutput = entry.rawOutput,
                    downloadedArtifactPath = entry.downloadedArtifactPath,
                    startedAtMs = entry.executedAtMs,
                    finishedAtMs = entry.executedAtMs + entry.durationMs
                ),
                structuredReport = decodedReport,
                activeRunTab = if (decodedReport != null) ToolRunViewTab.STRUCTURED_REPORT else ToolRunViewTab.CONSOLE
            )
        }
    }

    fun deleteHistoryEntry(id: Long) {
        viewModelScope.launch {
            historyRepository.deleteExecution(id)
        }
    }

    fun clearHistory() {
        viewModelScope.launch {
            historyRepository.clearHistory()
        }
    }

    suspend fun buildPdfShareIntent(): Intent? {
        val state = _uiState.value
        val tool = state.activeTool ?: return null
        val report = state.structuredReport ?: return null
        val targetSummary = state.parameterValues["url"]
            ?: state.parameterValues["target"]
            ?: state.sshConfig.host.ifBlank { tool.executionMode.badgeLabel }
        return ToolReportPdfExporter.generateToCacheAndGetShareIntent(
            context = getApplication(),
            tool = tool,
            targetSummary = targetSummary,
            report = report
        )
    }

    fun writePdfToUri(uri: Uri, onDone: (Boolean) -> Unit) {
        val state = _uiState.value
        val tool = state.activeTool ?: return onDone(false)
        val report = state.structuredReport ?: return onDone(false)
        val targetSummary = state.parameterValues["url"]
            ?: state.parameterValues["target"]
            ?: state.sshConfig.host.ifBlank { tool.executionMode.badgeLabel }

        viewModelScope.launch {
            val ok = runCatching {
                getApplication<Application>().contentResolver.openOutputStream(uri)?.use { out ->
                    ToolReportPdfExporter.writePdfToStream(out, tool, targetSummary, report)
                } ?: error("Flux de sortie indisponible")
            }.isSuccess
            onDone(ok)
        }
    }

    override fun onCleared() {
        super.onCleared()
        stopExecution(forceCancelJob = true)
    }
}
