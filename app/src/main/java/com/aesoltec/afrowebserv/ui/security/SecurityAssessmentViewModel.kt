package com.aesoltec.afrowebserv.ui.security

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.PortScanSnapshotStore
import com.aesoltec.afrowebserv.data.security.assessment.CheckStatus
import com.aesoltec.afrowebserv.data.security.assessment.ComplianceCheckItem
import com.aesoltec.afrowebserv.data.security.assessment.ComplianceChecklistEngine
import com.aesoltec.afrowebserv.data.security.assessment.ComplianceScoreSummary
import com.aesoltec.afrowebserv.data.security.assessment.ExposureAssessmentReport
import com.aesoltec.afrowebserv.data.security.assessment.HttpSecurityAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.HttpSecurityHeaderAuditor
import com.aesoltec.afrowebserv.data.security.assessment.PasswordAnalysisResult
import com.aesoltec.afrowebserv.data.security.assessment.PasswordStrengthEngine
import com.aesoltec.afrowebserv.data.security.assessment.SecurityAssessmentStore
import com.aesoltec.afrowebserv.data.security.assessment.ServiceExposureEngine
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class SecurityAssessmentUiState(
    val authorizedConfirmed: Boolean = false,
    // Tab 0: Exposure
    val targetHost: String = "",
    val isAssessingExposure: Boolean = false,
    val exposureReport: ExposureAssessmentReport? = null,
    val hasLastPortScanSnapshot: Boolean = false,
    // Tab 1: HTTP/TLS Headers
    val targetUrl: String = "",
    val isAuditingHttp: Boolean = false,
    val httpReport: HttpSecurityAuditReport? = null,
    // Tab 2: Password Strength
    val passwordInput: String = "",
    val passwordAnalysis: PasswordAnalysisResult = PasswordStrengthEngine.analyze(""),
    val generatedPassword: String = "",
    val genLength: Int = 16,
    val genSymbols: Boolean = true,
    // Tab 3: Compliance Checklist
    val scopeLabel: String = "",
    val auditorName: String = "",
    val checklist: List<ComplianceCheckItem> = emptyList(),
    val scoreSummary: ComplianceScoreSummary = ComplianceChecklistEngine.computeScore(emptyList()),
    val statusBanner: String? = null
)

class SecurityAssessmentViewModel(application: Application) : AndroidViewModel(application) {

    private val store = SecurityAssessmentStore(application)
    private val appContext = application.applicationContext

    private val _uiState = MutableStateFlow(SecurityAssessmentUiState())
    val uiState: StateFlow<SecurityAssessmentUiState> = _uiState.asStateFlow()

    init {
        val loadedList = store.loadChecklist()
        val suggestedIp = NetsUtil.getSuggestedRouterIp().orEmpty()
        val hasSnapshot = runCatching {
            PortScanSnapshotStore.loadLastSnapshot(appContext)?.third?.isNotEmpty() == true
        }.getOrDefault(false)
        _uiState.value = SecurityAssessmentUiState(
            targetHost = suggestedIp,
            targetUrl = if (suggestedIp.isNotBlank()) "https://$suggestedIp" else "",
            hasLastPortScanSnapshot = hasSnapshot,
            scopeLabel = store.loadScope(),
            auditorName = store.loadAuditor(),
            checklist = loadedList,
            scoreSummary = ComplianceChecklistEngine.computeScore(loadedList),
            generatedPassword = PasswordStrengthEngine.generateStrongPassword(16, true)
        )
    }

    fun setAuthorizedConfirmed(confirmed: Boolean) {
        _uiState.update { it.copy(authorizedConfirmed = confirmed) }
    }

    fun updateTargetHost(host: String) {
        _uiState.update { it.copy(targetHost = host) }
    }

    fun runExposureAssessment() {
        val state = _uiState.value
        if (!state.authorizedConfirmed) {
            _uiState.update { it.copy(statusBanner = "Confirmez que vous êtes autorisé à auditer cette cible.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAssessingExposure = true, statusBanner = null) }
            val report = ServiceExposureEngine.assessSingleHost(state.targetHost)
            _uiState.update {
                it.copy(
                    isAssessingExposure = false,
                    exposureReport = report,
                    statusBanner = report.error
                )
            }
        }
    }

    fun analyzeLastPortScanSnapshot() {
        val snapshot = runCatching { PortScanSnapshotStore.loadLastSnapshot(appContext) }.getOrNull()
        if (snapshot == null || snapshot.third.isEmpty()) {
            _uiState.update { it.copy(statusBanner = "Aucun scan de ports TCP enregistré. Lancez d'abord un scan dans Outils.") }
            return
        }
        val report = ServiceExposureEngine.assessFromPortScanSnapshot(snapshot.first, snapshot.third)
        _uiState.update {
            it.copy(
                exposureReport = report,
                hasLastPortScanSnapshot = true,
                statusBanner = "${report.analyzedHosts} hôte(s) analysé(s) depuis la dernière capture LAN."
            )
        }
    }

    fun updateTargetUrl(url: String) {
        _uiState.update { it.copy(targetUrl = url) }
    }

    fun runHttpSecurityAudit() {
        val state = _uiState.value
        if (!state.authorizedConfirmed) {
            _uiState.update { it.copy(statusBanner = "Confirmez l'autorisation avant de contrôler un serveur HTTP/TLS.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAuditingHttp = true, statusBanner = null) }
            val report = HttpSecurityHeaderAuditor.auditUrl(state.targetUrl)
            _uiState.update {
                it.copy(
                    isAuditingHttp = false,
                    httpReport = report,
                    statusBanner = report.error
                )
            }
        }
    }

    fun updatePasswordInput(value: String) {
        _uiState.update {
            it.copy(
                passwordInput = value,
                passwordAnalysis = PasswordStrengthEngine.analyze(value)
            )
        }
    }

    fun updateGeneratorOptions(length: Int, symbols: Boolean) {
        val clamped = length.coerceIn(10, 32)
        val pwd = PasswordStrengthEngine.generateStrongPassword(clamped, symbols)
        _uiState.update {
            it.copy(genLength = clamped, genSymbols = symbols, generatedPassword = pwd)
        }
    }

    fun regeneratePassword() {
        val s = _uiState.value
        _uiState.update {
            it.copy(generatedPassword = PasswordStrengthEngine.generateStrongPassword(s.genLength, s.genSymbols))
        }
    }

    fun updateMetadata(scope: String, auditor: String) {
        store.saveMetadata(scope, auditor)
        _uiState.update { it.copy(scopeLabel = scope, auditorName = auditor) }
    }

    fun updateCheckStatus(id: String, status: CheckStatus) {
        val updated = _uiState.value.checklist.map {
            if (it.id == id) it.copy(status = status) else it
        }
        store.saveChecklist(updated)
        _uiState.update {
            it.copy(
                checklist = updated,
                scoreSummary = ComplianceChecklistEngine.computeScore(updated)
            )
        }
    }

    fun updateCheckNote(id: String, note: String) {
        val updated = _uiState.value.checklist.map {
            if (it.id == id) it.copy(note = note) else it
        }
        store.saveChecklist(updated)
        _uiState.update { it.copy(checklist = updated) }
    }

    fun resetChecklist() {
        val defaults = store.resetChecklist()
        _uiState.update {
            it.copy(
                checklist = defaults,
                scoreSummary = ComplianceChecklistEngine.computeScore(defaults),
                statusBanner = "Checklist de conformité réinitialisée."
            )
        }
    }

    fun buildComplianceCsv(): String {
        val s = _uiState.value
        return ComplianceChecklistEngine.exportCsv(s.scopeLabel, s.auditorName, s.checklist, s.scoreSummary)
    }

    fun buildComplianceTextReport(): String {
        val s = _uiState.value
        return ComplianceChecklistEngine.exportTextReport(s.scopeLabel, s.auditorName, s.checklist, s.scoreSummary)
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }
}
