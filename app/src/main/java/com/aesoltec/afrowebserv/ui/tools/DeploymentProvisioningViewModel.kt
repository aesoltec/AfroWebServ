package com.aesoltec.afrowebserv.ui.tools

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.tools.LinuxProvisioningConfig
import com.aesoltec.afrowebserv.data.tools.LinuxProvisioningConfigStore
import com.aesoltec.afrowebserv.data.tools.RemoteSshExecutor
import com.aesoltec.afrowebserv.data.tools.SshConnectionConfig
import com.aesoltec.afrowebserv.data.tools.SshCredentialVault
import com.aesoltec.afrowebserv.data.tools.ToolExecutionState
import com.aesoltec.afrowebserv.data.tools.ToolProfileRepository
import com.aesoltec.afrowebserv.data.tools.ToolRunStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class DeploymentProvisioningUiState(
    val customToolsDisplayPath: String = "",
    val totalProfilesCount: Int = 0,
    val isImportingPack: Boolean = false,
    val statusBanner: String? = null,
    val statusIsError: Boolean = false,
    val sshConfig: SshConnectionConfig = SshConnectionConfig(),
    val provisioningConfig: LinuxProvisioningConfig = LinuxProvisioningConfig(),
    val showProvisioningConfigDialog: Boolean = false,
    val showSshConfigDialog: Boolean = false,
    val showTerminalDialog: Boolean = false,
    val terminalState: ToolExecutionState = ToolExecutionState()
)

class DeploymentProvisioningViewModel(application: Application) : AndroidViewModel(application) {

    private val profileRepository = ToolProfileRepository(application)
    private val provisioningStore = LinuxProvisioningConfigStore(application)
    private val sshVault = SshCredentialVault(application)

    private val _uiState = MutableStateFlow(
        DeploymentProvisioningUiState(
            customToolsDisplayPath = profileRepository.getExternalCustomToolsDisplayPath(),
            sshConfig = sshVault.load(),
            provisioningConfig = provisioningStore.load()
        )
    )
    val uiState: StateFlow<DeploymentProvisioningUiState> = _uiState.asStateFlow()

    private var activeExecutor: RemoteSshExecutor? = null
    private var stateForwardJob: Job? = null
    private var executionJob: Job? = null

    init {
        refreshState()
        viewModelScope.launch {
            ToolProfileRepository.profileVersionFlow.collectLatest {
                val profiles = profileRepository.loadToolProfiles()
                _uiState.update {
                    it.copy(
                        totalProfilesCount = profiles.size,
                        sshConfig = sshVault.load(),
                        provisioningConfig = provisioningStore.load()
                    )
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

    fun refreshState() {
        viewModelScope.launch {
            val profiles = profileRepository.loadToolProfiles()
            _uiState.update {
                it.copy(
                    customToolsDisplayPath = profileRepository.getExternalCustomToolsDisplayPath(),
                    totalProfilesCount = profiles.size,
                    sshConfig = sshVault.load(),
                    provisioningConfig = provisioningStore.load()
                )
            }
        }
    }

    fun importToolPack(uris: List<Uri>) {
        if (uris.isEmpty() || _uiState.value.isImportingPack) return
        viewModelScope.launch {
            _uiState.update {
                it.copy(
                    isImportingPack = true,
                    statusBanner = null,
                    statusIsError = false
                )
            }

            val result = profileRepository.importPackFromUris(uris)
            val importedCount = result.importedTools.size
            val skipped = result.skippedEntries

            val message = when {
                importedCount > 0 && skipped.isEmpty() -> {
                    val names = result.importedTools.take(3).joinToString(", ") { it.name }
                    val suffix = if (importedCount > 3) "…" else ""
                    "$importedCount profil(s) importé(s) et validé(s) dans custom_tools ($names$suffix). Total actif : ${result.reloadedTotalCount} outils."
                }
                importedCount > 0 -> {
                    "$importedCount profil(s) importé(s) (${result.reloadedTotalCount} actifs). ${skipped.size} ignoré(s) : ${skipped.first()}"
                }
                skipped.isNotEmpty() -> {
                    "Aucun profil importé : ${skipped.take(2).joinToString(" • ")}"
                }
                else -> "Aucun fichier .json valide détecté."
            }

            _uiState.update {
                it.copy(
                    isImportingPack = false,
                    totalProfilesCount = result.reloadedTotalCount,
                    statusBanner = message,
                    statusIsError = importedCount == 0
                )
            }
        }
    }

    fun openProvisioningConfigDialog() {
        _uiState.update {
            it.copy(
                provisioningConfig = provisioningStore.load(),
                showProvisioningConfigDialog = true
            )
        }
    }

    fun dismissProvisioningConfigDialog() {
        _uiState.update { it.copy(showProvisioningConfigDialog = false) }
    }

    fun saveProvisioningConfig(config: LinuxProvisioningConfig) {
        val error = config.validate()
        if (error != null) {
            _uiState.update { it.copy(statusBanner = error, statusIsError = true) }
            return
        }
        provisioningStore.save(config)
        _uiState.update {
            it.copy(
                provisioningConfig = provisioningStore.load(),
                showProvisioningConfigDialog = false,
                statusBanner = "Configuration de provisionnement enregistrée.",
                statusIsError = false
            )
        }
    }

    fun openSshConfigDialog() {
        _uiState.update {
            it.copy(
                sshConfig = sshVault.load(),
                showSshConfigDialog = true
            )
        }
    }

    fun dismissSshConfigDialog() {
        _uiState.update { it.copy(showSshConfigDialog = false) }
    }

    fun saveSshConfig(config: SshConnectionConfig) {
        sshVault.save(config)
        _uiState.update {
            it.copy(
                sshConfig = sshVault.load(),
                showSshConfigDialog = false,
                statusBanner = "Profil SSH enregistré (clé chiffrée Android Keystore).",
                statusIsError = false
            )
        }
    }

    fun clearSshConfig() {
        sshVault.clear()
        _uiState.update {
            it.copy(
                sshConfig = SshConnectionConfig(),
                showSshConfigDialog = false,
                statusBanner = "Profil SSH effacé du coffre Keystore.",
                statusIsError = false
            )
        }
    }

    fun startProvisioning() {
        if (_uiState.value.terminalState.status == ToolRunStatus.RUNNING) {
            _uiState.update { it.copy(showTerminalDialog = true) }
            return
        }

        val currentSsh = sshVault.load()
        val currentProv = provisioningStore.load()

        val configError = currentProv.validate()
        if (configError != null) {
            _uiState.update {
                it.copy(
                    provisioningConfig = currentProv,
                    showProvisioningConfigDialog = true,
                    statusBanner = configError,
                    statusIsError = true
                )
            }
            return
        }

        if (!currentSsh.isConfigured) {
            _uiState.update {
                it.copy(
                    sshConfig = currentSsh,
                    showSshConfigDialog = true,
                    statusBanner = "Configurez d'abord l'hôte, l'utilisateur et la clé privée SSH.",
                    statusIsError = true
                )
            }
            return
        }

        val executor = RemoteSshExecutor(getApplication(), sshVault)
        activeExecutor = executor
        stateForwardJob?.cancel()
        stateForwardJob = viewModelScope.launch {
            executor.executionState.collectLatest { execState ->
                _uiState.update { it.copy(terminalState = execState) }
            }
        }

        _uiState.update {
            it.copy(
                sshConfig = currentSsh,
                provisioningConfig = currentProv,
                showTerminalDialog = true,
                statusBanner = null,
                statusIsError = false
            )
        }

        val provisioningTool = currentProv.toToolDefinition()
        executionJob?.cancel()
        executionJob = viewModelScope.launch {
            val result = executor.execute(
                tool = provisioningTool,
                validatedParams = emptyMap(),
                scopePolicy = null,
                authorizationConfirmed = true
            )
            _uiState.update { current ->
                current.copy(
                    sshConfig = sshVault.load(),
                    statusBanner = when (result.status) {
                        ToolRunStatus.COMPLETED -> "Provisionnement SSH terminé avec succès sur ${currentSsh.host}."
                        ToolRunStatus.FAILED -> result.errorMessage ?: "Échec du provisionnement SSH."
                        ToolRunStatus.CANCELLED -> "Provisionnement SSH interrompu."
                        else -> current.statusBanner
                    },
                    statusIsError = result.status == ToolRunStatus.FAILED
                )
            }
        }
    }

    fun stopProvisioning() {
        activeExecutor?.stop()
        executionJob?.cancel()
    }

    fun dismissTerminalDialog() {
        if (_uiState.value.terminalState.status == ToolRunStatus.RUNNING) return
        _uiState.update { it.copy(showTerminalDialog = false) }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBanner = null, statusIsError = false) }
    }

    override fun onCleared() {
        super.onCleared()
        activeExecutor?.stop()
        executionJob?.cancel()
    }
}
