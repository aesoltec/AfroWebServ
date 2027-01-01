package com.aesoltec.afrowebserv.ui.storage

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.mikhmon.SiteTransferBundle
import com.aesoltec.afrowebserv.data.mikhmon.SiteTransferPayload
import com.aesoltec.afrowebserv.data.routeros.RouterTlsConfig
import com.aesoltec.afrowebserv.data.storage.CredentialVaultEntity
import com.aesoltec.afrowebserv.data.storage.IpScanSessionWithHosts
import com.aesoltec.afrowebserv.data.storage.RouterConfigSummary
import com.aesoltec.afrowebserv.data.storage.SecureLocalStorageRepository
import com.aesoltec.afrowebserv.data.storage.VaultEntryType
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class SecureStorageTab(val label: String) {
    ROUTERS("Routeurs"),
    SCANS("Historique IP"),
    VAULTS("Coffres-forts")
}

data class SecureStorageUiState(
    val activeTab: SecureStorageTab = SecureStorageTab.VAULTS,
    val revealedTitle: String? = null,
    val revealedSecret: String? = null,
    val feedbackMessage: String? = null,
    val isBusy: Boolean = false
)

class SecureStorageViewModel(application: Application) : AndroidViewModel(application) {
    private val storageRepo = SecureLocalStorageRepository.getInstance(application)
    private val mikhmonRepo = MikhmonRepository(application)

    private val _uiState = MutableStateFlow(SecureStorageUiState())
    val uiState: StateFlow<SecureStorageUiState> = _uiState.asStateFlow()

    val routerConfigs: StateFlow<List<RouterConfigSummary>> =
        storageRepo.observeRouterConfigs()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val scanSessions: StateFlow<List<IpScanSessionWithHosts>> =
        storageRepo.observeScanSessions(limit = 30)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val vaultEntries: StateFlow<List<CredentialVaultEntity>> =
        storageRepo.observeVaultEntries()
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    init {
        syncRoutersFromMikhmon()
    }

    fun selectTab(tab: SecureStorageTab) {
        _uiState.update { it.copy(activeTab = tab) }
    }

    fun syncRoutersFromMikhmon() {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val sites = mikhmonRepo.getSites()
            val ok = storageRepo.syncRouterSites(sites) { ip, port ->
                RouterTlsConfig.getPinnedFingerprint(ip, port).orEmpty()
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    feedbackMessage = if (ok) {
                        "${sites.size} configuration(s) routeur synchronisée(s) avec chiffrement AES-256-GCM."
                    } else {
                        "Échec du chiffrement Android Keystore lors de la synchronisation."
                    }
                )
            }
        }
    }

    fun revealRouterPassword(config: RouterConfigSummary) {
        viewModelScope.launch {
            val result = storageRepo.decryptRouterPassword(config.id)
            result.onSuccess { plain ->
                _uiState.update {
                    it.copy(
                        revealedTitle = "Mot de passe · ${config.name}",
                        revealedSecret = if (plain.isEmpty()) "(aucun mot de passe défini)" else plain
                    )
                }
            }.onFailure { err ->
                _uiState.update { it.copy(feedbackMessage = err.message ?: "Impossible de déchiffrer") }
            }
        }
    }

    fun deleteRouterConfig(id: String) {
        viewModelScope.launch {
            storageRepo.deleteRouterConfig(id)
            _uiState.update { it.copy(feedbackMessage = "Fiche routeur supprimée de la base Room.") }
        }
    }

    fun deleteScanSession(sessionId: Long) {
        viewModelScope.launch {
            storageRepo.deleteScanSession(sessionId)
        }
    }

    fun clearAllScanHistory() {
        viewModelScope.launch {
            storageRepo.clearScanHistory()
            _uiState.update { it.copy(feedbackMessage = "Historique des scans IP purgé.") }
        }
    }

    fun saveSecret(
        title: String,
        entryType: String,
        host: String,
        username: String,
        secret: String,
        notes: String
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val ok = storageRepo.saveKeystoreSecret(
                title = title,
                entryType = entryType,
                host = host,
                username = username,
                plainSecret = secret,
                notes = notes
            )
            _uiState.update {
                it.copy(
                    isBusy = false,
                    feedbackMessage = if (ok) {
                        "Secret « $title » chiffré et enregistré dans Room."
                    } else {
                        "Titre ou secret vide, ou Keystore indisponible."
                    }
                )
            }
        }
    }

    fun sealMikhmonSitesAsAwsVault(title: String, masterPassword: String, notes: String) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val json = mikhmonRepo.exportToJson()
            val ok = storageRepo.saveSealedAwsVault(
                title = title.ifBlank { "Archive Routeurs .aws" },
                plainJson = json,
                masterPassword = masterPassword,
                notes = notes
            )
            _uiState.update {
                it.copy(
                    isBusy = false,
                    feedbackMessage = if (ok) {
                        "Coffre PBKDF2/AES-256-GCM (.aws) scellé dans Room."
                    } else {
                        "Mot de passe maître requis pour sceller le coffre .aws."
                    }
                )
            }
        }
    }

    fun revealVaultEntry(entry: CredentialVaultEntity, masterPassword: String? = null) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val result = storageRepo.revealVaultSecret(entry.id, masterPassword)
            result.onSuccess { plain ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        revealedTitle = "${VaultEntryType.labelFor(entry.entryType)} · ${entry.title}",
                        revealedSecret = plain
                    )
                }
            }.onFailure { err ->
                _uiState.update {
                    it.copy(
                        isBusy = false,
                        feedbackMessage = err.message ?: "Impossible d'ouvrir ce coffre."
                    )
                }
            }
        }
    }

    fun deleteVaultEntry(id: String) {
        viewModelScope.launch {
            storageRepo.deleteVaultEntry(id)
            _uiState.update { it.copy(feedbackMessage = "Entrée supprimée du coffre-fort Room.") }
        }
    }

    fun dismissRevealedSecret() {
        _uiState.update { it.copy(revealedTitle = null, revealedSecret = null) }
    }

    fun findMikhmonSite(id: String): MikhmonSite? =
        mikhmonRepo.getSites().firstOrNull { it.id == id }

    fun importSiteTransfer(payload: SiteTransferPayload, overridePassword: String?) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true) }
            val ok = SiteTransferBundle.importIntoRepository(
                repository = mikhmonRepo,
                payload = payload,
                overridePassword = overridePassword
            )
            if (ok) {
                val sites = mikhmonRepo.getSites()
                storageRepo.syncRouterSites(sites) { ip, port ->
                    RouterTlsConfig.getPinnedFingerprint(ip, port).orEmpty()
                }
            }
            _uiState.update {
                it.copy(
                    isBusy = false,
                    feedbackMessage = if (ok) {
                        val pinNote = if (payload.hasValidTlsPin) " · empreinte TLS pré-épinglée" else ""
                        "Site « ${payload.name} » importé$pinNote."
                    } else {
                        "Échec de l'enregistrement du site importé (Keystore indisponible)."
                    }
                )
            }
        }
    }

    fun showFeedback(message: String) {
        _uiState.update { it.copy(feedbackMessage = message) }
    }

    fun clearFeedback() {
        _uiState.update { it.copy(feedbackMessage = null) }
    }
}
