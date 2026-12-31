package com.aesoltec.afrowebserv.ui.security

import android.app.Application
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.PortScanSnapshotStore
import com.aesoltec.afrowebserv.data.security.assessment.AfroWebServSecurityScore
import com.aesoltec.afrowebserv.data.security.assessment.AuditScopePolicy
import com.aesoltec.afrowebserv.data.security.assessment.CheckStatus
import com.aesoltec.afrowebserv.data.security.assessment.ComplianceCheckItem
import com.aesoltec.afrowebserv.data.security.assessment.ComplianceChecklistEngine
import com.aesoltec.afrowebserv.data.security.assessment.ComplianceScoreSummary
import com.aesoltec.afrowebserv.data.security.assessment.ExposureAssessmentReport
import com.aesoltec.afrowebserv.data.security.assessment.FindingSeverity
import com.aesoltec.afrowebserv.data.security.assessment.GuardianAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.GuardianFindingStatus
import com.aesoltec.afrowebserv.data.security.assessment.GuardianProfile
import com.aesoltec.afrowebserv.data.security.assessment.HttpSecurityAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.HttpSecurityHeaderAuditor
import com.aesoltec.afrowebserv.data.security.assessment.InfraAndTlsAuditEngine
import com.aesoltec.afrowebserv.data.security.assessment.InfraAndTlsAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.MikroTikSecurityGuardian
import com.aesoltec.afrowebserv.data.security.assessment.PasswordAnalysisResult
import com.aesoltec.afrowebserv.data.security.assessment.PasswordStrengthEngine
import com.aesoltec.afrowebserv.data.security.assessment.RemoteAuditJobClient
import com.aesoltec.afrowebserv.data.security.assessment.RemoteWorkerConfig
import com.aesoltec.afrowebserv.data.security.assessment.SarifAndReportExporter
import com.aesoltec.afrowebserv.data.security.assessment.ScopePolicyValidator
import com.aesoltec.afrowebserv.data.security.assessment.ScopeValidationResult
import com.aesoltec.afrowebserv.data.security.assessment.SecurityAssessmentStore
import com.aesoltec.afrowebserv.data.security.assessment.SecurityPostureScorer
import com.aesoltec.afrowebserv.data.security.assessment.ServiceExposureEngine
import com.aesoltec.afrowebserv.data.storage.AfroLocalDatabase
import com.aesoltec.afrowebserv.data.storage.AuditScopeEntity
import com.aesoltec.afrowebserv.data.storage.IpScanSessionWithHosts
import com.aesoltec.afrowebserv.data.storage.SecurityFindingEntity
import com.aesoltec.afrowebserv.data.storage.SecuritySnapshotEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

enum class FindingWorkflowState(val code: String, val label: String) {
    NEW("NEW", "Nouveau"),
    CONFIRMED("CONFIRMED", "Confirmé"),
    IN_PROGRESS("IN_PROGRESS", "En cours"),
    FIXED("FIXED", "Corrigé"),
    FALSE_POSITIVE("FALSE_POSITIVE", "Faux positif"),
    ACCEPTED("ACCEPTED", "Accepté")
}

data class SecurityAssessmentUiState(
    val authorizedConfirmed: Boolean = false,
    // Score unifié (Section 6.1)
    val unifiedScore: AfroWebServSecurityScore = SecurityPostureScorer.compute(null, null, null, null, null, 0),
    val latestScanSession: IpScanSessionWithHosts? = null,
    val snapshots: List<SecuritySnapshotEntity> = emptyList(),
    // Périmètre & Worker (Section 4.1 / 4.3)
    val scopes: List<AuditScopeEntity> = emptyList(),
    val selectedScopeId: Long? = null,
    val scopeCheckTarget: String = "",
    val lastScopeValidation: ScopeValidationResult? = null,
    val workerConfig: RemoteWorkerConfig = RemoteWorkerConfig(),
    val isSubmittingWorkerJob: Boolean = false,
    // MikroTik Security Guardian (Section 5.B / 6.3)
    val mikrotikSites: List<MikhmonSite> = emptyList(),
    val selectedSiteId: String = "",
    val guardianProfile: GuardianProfile = GuardianProfile.HARDENING,
    val rscInputText: String = "",
    val isAuditingGuardian: Boolean = false,
    val guardianReport: GuardianAuditReport? = null,
    // Exposition & Infra/TLS
    val targetHost: String = "",
    val tlsPortInput: String = "443",
    val checkDnsRecursion: Boolean = true,
    val checkSnmpDefaults: Boolean = true,
    val isAssessingExposure: Boolean = false,
    val isAuditingInfra: Boolean = false,
    val exposureReport: ExposureAssessmentReport? = null,
    val infraReport: InfraAndTlsAuditReport? = null,
    val hasLastPortScanSnapshot: Boolean = false,
    // HTTP/TLS Headers & Passwords
    val targetUrl: String = "",
    val isAuditingHttp: Boolean = false,
    val httpReport: HttpSecurityAuditReport? = null,
    val passwordInput: String = "",
    val passwordAnalysis: PasswordAnalysisResult = PasswordStrengthEngine.analyze(""),
    val generatedPassword: String = "",
    val genLength: Int = 16,
    val genSymbols: Boolean = true,
    // Findings lifecycle (Room) & Compliance Checklist
    val findings: List<SecurityFindingEntity> = emptyList(),
    val scopeLabel: String = "",
    val auditorName: String = "",
    val checklist: List<ComplianceCheckItem> = emptyList(),
    val scoreSummary: ComplianceScoreSummary = ComplianceChecklistEngine.computeScore(emptyList()),
    val statusBanner: String? = null
) {
    val activeScopePolicy: AuditScopePolicy?
        get() = scopes.firstOrNull { it.id == selectedScopeId }?.toPolicy()
}

class SecurityAssessmentViewModel(application: Application) : AndroidViewModel(application) {

    private val appContext = application.applicationContext
    private val store = SecurityAssessmentStore(application)
    private val db = AfroLocalDatabase.getInstance(application)
    private val secDao = db.securityAssessmentDao()
    private val scanDao = db.ipScanHistoryDao()
    private val mikhmonRepo = MikhmonRepository(application)
    private val remoteClient = RemoteAuditJobClient(application)

    private val _uiState = MutableStateFlow(SecurityAssessmentUiState())
    val uiState: StateFlow<SecurityAssessmentUiState> = _uiState.asStateFlow()

    init {
        val loadedList = store.loadChecklist()
        val suggestedIp = NetsUtil.getSuggestedRouterIp().orEmpty()
        val hasSnapshot = runCatching {
            PortScanSnapshotStore.loadLastSnapshot(appContext)?.third?.isNotEmpty() == true
        }.getOrDefault(false)
        val sites = runCatching { mikhmonRepo.getSites() }.getOrDefault(emptyList())
        val defaultSiteId = mikhmonRepo.getSelectedSiteId() ?: sites.firstOrNull { it.ip.isNotBlank() }?.id ?: ""
        val workerCfg = remoteClient.loadConfig()
        val initialChecklistSummary = ComplianceChecklistEngine.computeScore(loadedList)

        _uiState.value = SecurityAssessmentUiState(
            targetHost = suggestedIp,
            scopeCheckTarget = suggestedIp,
            targetUrl = if (suggestedIp.isNotBlank()) "https://$suggestedIp" else "",
            hasLastPortScanSnapshot = hasSnapshot,
            mikrotikSites = sites,
            selectedSiteId = defaultSiteId,
            workerConfig = workerCfg,
            scopeLabel = store.loadScope(),
            auditorName = store.loadAuditor(),
            checklist = loadedList,
            scoreSummary = initialChecklistSummary,
            generatedPassword = PasswordStrengthEngine.generateStrongPassword(16, true)
        )
        recomputeUnifiedScore()

        viewModelScope.launch {
            secDao.observeScopes().collect { scopes ->
                _uiState.update { s ->
                    val validSelected = s.selectedScopeId?.takeIf { id -> scopes.any { it.id == id } }
                        ?: scopes.firstOrNull()?.id
                    s.copy(scopes = scopes, selectedScopeId = validSelected)
                }
            }
        }
        viewModelScope.launch {
            secDao.observeFindings().collect { list ->
                _uiState.update { it.copy(findings = list) }
                recomputeUnifiedScore()
            }
        }
        viewModelScope.launch {
            secDao.observeSnapshots().collect { snaps ->
                _uiState.update { it.copy(snapshots = snaps) }
            }
        }
        viewModelScope.launch {
            scanDao.observeRecentSessionsWithHosts(1).collect { list ->
                _uiState.update { it.copy(latestScanSession = list.firstOrNull()) }
            }
        }
    }

    private fun recomputeUnifiedScore() {
        _uiState.update { s ->
            val openCritHigh = s.findings.count { f ->
                f.workflowState !in setOf("FIXED", "FALSE_POSITIVE", "ACCEPTED") &&
                    (f.severity == "CRITICAL" || f.severity == "HIGH")
            }
            val checklistScore = if ((s.scoreSummary.passedCount + s.scoreSummary.failedCount) > 0) {
                s.scoreSummary.scorePercent
            } else null
            val unified = SecurityPostureScorer.compute(
                exposureScore = s.exposureReport?.takeIf { it.error == null }?.postureScore,
                guardianScore = s.guardianReport?.takeIf { it.error == null }?.score,
                infraTlsScore = s.infraReport?.takeIf { it.error == null }?.score,
                httpScore = s.httpReport?.takeIf { it.error == null }?.score,
                checklistScore = checklistScore,
                openCriticalHighCount = openCritHigh
            )
            s.copy(unifiedScore = unified)
        }
    }

    fun setAuthorizedConfirmed(confirmed: Boolean) {
        _uiState.update { it.copy(authorizedConfirmed = confirmed) }
    }

    fun selectScope(scopeId: Long?) {
        _uiState.update { it.copy(selectedScopeId = scopeId) }
    }

    fun saveScope(
        name: String,
        organization: String,
        cidrsCsv: String,
        domainsCsv: String,
        allowedPortsCsv: String,
        approverName: String,
        allowLocalPrivate: Boolean
    ) {
        val cleanName = name.trim()
        if (cleanName.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Nom du périmètre requis.") }
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val id = secDao.insertOrUpdateScope(
                AuditScopeEntity(
                    name = cleanName,
                    organization = organization.trim(),
                    authorizedCidrsCsv = cidrsCsv.trim(),
                    authorizedDomainsCsv = domainsCsv.trim(),
                    allowedPortsCsv = allowedPortsCsv.trim().ifBlank { "22,53,80,123,161,443,8080,8291,8443,8728,8729" },
                    approverName = approverName.trim(),
                    allowLocalPrivateNetworks = allowLocalPrivate
                )
            )
            _uiState.update {
                it.copy(
                    selectedScopeId = id,
                    statusBanner = "Périmètre autorisé « $cleanName » enregistré."
                )
            }
        }
    }

    fun deleteScope(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            secDao.deleteScope(id)
            _uiState.update { it.copy(statusBanner = "Périmètre supprimé.") }
        }
    }

    fun updateScopeCheckTarget(value: String) {
        _uiState.update { it.copy(scopeCheckTarget = value) }
    }

    fun testScopeValidation() {
        val state = _uiState.value
        viewModelScope.launch(Dispatchers.IO) {
            val res = ScopePolicyValidator.validateTarget(
                rawTarget = state.scopeCheckTarget,
                scope = state.activeScopePolicy,
                explicitAuthorizationConfirmed = state.authorizedConfirmed,
                resolveDns = true
            )
            _uiState.update {
                it.copy(
                    lastScopeValidation = res,
                    statusBanner = if (res.allowed) "Cible autorisée (${res.matchedRule})" else res.rejectionReason
                )
            }
        }
    }

    fun saveWorkerGateway(url: String, plainToken: String?, profile: String) {
        val ok = remoteClient.saveConfig(url, plainToken, profile)
        _uiState.update {
            it.copy(
                workerConfig = remoteClient.loadConfig(),
                statusBanner = if (ok) "Configuration passerelle worker enregistrée (jeton chiffré)." else "Erreur chiffrement jeton."
            )
        }
    }

    fun testWorkerGatewayHealth() {
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingWorkerJob = true) }
            val (ok, msg) = remoteClient.testGatewayHealth()
            _uiState.update {
                it.copy(
                    isSubmittingWorkerJob = false,
                    workerConfig = remoteClient.loadConfig(),
                    statusBanner = if (ok) "Passerelle joignable : $msg" else msg
                )
            }
        }
    }

    fun submitRemoteWorkerJob(target: String) {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isSubmittingWorkerJob = true, statusBanner = null) }
            val res = remoteClient.submitAuditJob(
                target = target,
                scope = state.activeScopePolicy,
                explicitAuthorizationConfirmed = state.authorizedConfirmed
            )
            if (res.importedFindings.isNotEmpty()) {
                withContext(Dispatchers.IO) {
                    res.importedFindings.forEach { imp ->
                        secDao.upsertDeduplicatedFinding(
                            fingerprint = "SARIF|${imp.toolName}|${imp.ruleId}|${imp.target}",
                            ruleId = imp.ruleId,
                            title = imp.title,
                            category = "Worker SARIF",
                            target = imp.target,
                            severity = imp.severity.name,
                            sourceEngine = imp.toolName,
                            evidence = imp.description,
                            remediation = "Consulter les détails du worker isolé ${imp.toolName}."
                        )
                    }
                }
            }
            _uiState.update {
                it.copy(
                    isSubmittingWorkerJob = false,
                    statusBanner = res.message
                )
            }
        }
    }

    fun importSarifFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val raw = runCatching {
                appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (raw.isNullOrBlank()) {
                _uiState.update { it.copy(statusBanner = "Fichier SARIF vide ou illisible.") }
                return@launch
            }
            val parsed = runCatching { SarifAndReportExporter.parseSarif210(raw) }.getOrNull()
            if (parsed.isNullOrEmpty()) {
                _uiState.update { it.copy(statusBanner = "Aucun résultat valide trouvé dans ce fichier SARIF 2.1.0.") }
                return@launch
            }
            parsed.forEach { imp ->
                secDao.upsertDeduplicatedFinding(
                    fingerprint = "SARIF|${imp.toolName}|${imp.ruleId}|${imp.target}",
                    ruleId = imp.ruleId,
                    title = imp.title,
                    category = "SARIF Import",
                    target = imp.target,
                    severity = imp.severity.name,
                    sourceEngine = imp.toolName,
                    evidence = imp.description,
                    remediation = "Vérifier et corriger le constat remonté par ${imp.toolName}."
                )
            }
            _uiState.update { it.copy(statusBanner = "${parsed.size} constat(s) SARIF importé(s) et dédupliqué(s).") }
        }
    }

    // --- MikroTik Security Guardian ---
    fun selectGuardianSite(siteId: String) {
        _uiState.update { it.copy(selectedSiteId = siteId) }
    }

    fun selectGuardianProfile(profile: GuardianProfile) {
        _uiState.update { it.copy(guardianProfile = profile) }
    }

    fun updateRscInputText(text: String) {
        _uiState.update { it.copy(rscInputText = text) }
    }

    fun loadRscFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val text = runCatching {
                appContext.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (text.isNullOrBlank()) {
                _uiState.update { it.copy(statusBanner = "Impossible de lire le fichier .rsc.") }
                return@launch
            }
            val safeCopy = MikroTikSecurityGuardian.redactSecrets(text)
            _uiState.update {
                it.copy(
                    rscInputText = safeCopy,
                    statusBanner = "Export .rsc chargé (${safeCopy.lines().size} lignes, secrets expurgés)."
                )
            }
        }
    }

    fun runGuardianLiveAudit() {
        val state = _uiState.value
        if (!state.authorizedConfirmed) {
            _uiState.update { it.copy(statusBanner = "Confirmez l'autorisation avant de lancer l'audit RouterOS.") }
            return
        }
        val site = state.mikrotikSites.firstOrNull { it.id == state.selectedSiteId }
        if (site == null || site.ip.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Sélectionnez un routeur MikroTik avec IP configurée.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isAuditingGuardian = true, statusBanner = null) }
            val report = MikroTikSecurityGuardian.auditLiveSite(site, state.guardianProfile)
            if (report.error == null) {
                persistGuardianFindings(report)
            }
            _uiState.update {
                it.copy(
                    isAuditingGuardian = false,
                    guardianReport = report,
                    statusBanner = report.error ?: "Audit Guardian terminé : ${report.score}/100"
                )
            }
            recomputeUnifiedScore()
        }
    }

    fun runGuardianRscAudit() {
        val state = _uiState.value
        if (state.rscInputText.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez d'abord un script .rsc.") }
            return
        }
        viewModelScope.launch(Dispatchers.Default) {
            val report = MikroTikSecurityGuardian.auditRscExport(state.rscInputText, state.guardianProfile)
            persistGuardianFindings(report)
            _uiState.update {
                it.copy(
                    guardianReport = report,
                    statusBanner = "Analyse statique .rsc terminée : ${report.score}/100"
                )
            }
            recomputeUnifiedScore()
        }
    }

    private suspend fun persistGuardianFindings(report: GuardianAuditReport) {
        withContext(Dispatchers.IO) {
            report.checks.filter {
                it.status == GuardianFindingStatus.MISCONFIGURATION || it.status == GuardianFindingStatus.RISK
            }.forEach { chk ->
                secDao.upsertDeduplicatedFinding(
                    fingerprint = "GUARDIAN|${chk.ruleId}|${report.targetLabel}",
                    ruleId = chk.ruleId,
                    title = chk.title,
                    category = chk.category,
                    target = report.targetLabel,
                    severity = chk.severity.name,
                    sourceEngine = "MikroTik Security Guardian",
                    evidence = chk.evidence,
                    remediation = chk.remediation,
                    cweId = chk.cweId
                )
            }
        }
    }

    // --- Exposure & Infra/TLS ---
    fun updateTargetHost(host: String) {
        _uiState.update { it.copy(targetHost = host) }
    }

    fun jumpToAuditHost(host: String) {
        val clean = host.trim()
        _uiState.update {
            it.copy(
                targetHost = clean,
                scopeCheckTarget = clean,
                targetUrl = if (clean.isNotBlank()) "https://$clean" else it.targetUrl
            )
        }
    }

    fun updateInfraOptions(tlsPort: String, checkDns: Boolean, checkSnmp: Boolean) {
        _uiState.update {
            it.copy(
                tlsPortInput = tlsPort.filter { c -> c.isDigit() }.take(5),
                checkDnsRecursion = checkDns,
                checkSnmpDefaults = checkSnmp
            )
        }
    }

    fun runExposureAssessment() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isAssessingExposure = true, statusBanner = null) }
            val report = ServiceExposureEngine.assessSingleHost(
                rawHost = state.targetHost,
                scope = state.activeScopePolicy,
                explicitAuthorizationConfirmed = state.authorizedConfirmed
            )
            if (report.error == null) {
                withContext(Dispatchers.IO) {
                    report.findings.filter { it.severity != FindingSeverity.INFO }.forEach { f ->
                        secDao.upsertDeduplicatedFinding(
                            fingerprint = "PORT|${f.host}|${f.port}",
                            ruleId = "PORT-${f.port}",
                            title = "Service exposé : ${f.service} (${f.port}/TCP)",
                            category = "Exposition réseau",
                            target = "${f.host}:${f.port}",
                            severity = f.severity.name,
                            sourceEngine = "ServiceExposureEngine",
                            evidence = f.riskSummary,
                            remediation = f.remediation
                        )
                    }
                }
            }
            _uiState.update {
                it.copy(
                    isAssessingExposure = false,
                    exposureReport = report,
                    statusBanner = report.error
                )
            }
            recomputeUnifiedScore()
        }
    }

    fun analyzeLastPortScanSnapshot() {
        val snapshot = runCatching { PortScanSnapshotStore.loadLastSnapshot(appContext) }.getOrNull()
        if (snapshot == null || snapshot.third.isEmpty()) {
            _uiState.update { it.copy(statusBanner = "Aucun scan de ports TCP enregistré. Lancez d'abord un scan dans Outils.") }
            return
        }
        viewModelScope.launch {
            val report = ServiceExposureEngine.assessFromPortScanSnapshot(snapshot.first, snapshot.third)
            withContext(Dispatchers.IO) {
                report.findings.filter { it.severity != FindingSeverity.INFO }.forEach { f ->
                    secDao.upsertDeduplicatedFinding(
                        fingerprint = "PORT|${f.host}|${f.port}",
                        ruleId = "PORT-${f.port}",
                        title = "Service exposé : ${f.service} (${f.port}/TCP)",
                        category = "Exposition réseau",
                        target = "${f.host}:${f.port}",
                        severity = f.severity.name,
                        sourceEngine = "ServiceExposureEngine (Snapshot)",
                        evidence = f.riskSummary,
                        remediation = f.remediation
                    )
                }
            }
            _uiState.update {
                it.copy(
                    exposureReport = report,
                    hasLastPortScanSnapshot = true,
                    statusBanner = "${report.analyzedHosts} hôte(s) analysé(s) depuis la dernière capture LAN."
                )
            }
            recomputeUnifiedScore()
        }
    }

    fun runInfraAndTlsAudit() {
        val state = _uiState.value
        val port = state.tlsPortInput.toIntOrNull()?.takeIf { it in 1..65535 } ?: 443
        viewModelScope.launch {
            _uiState.update { it.copy(isAuditingInfra = true, statusBanner = null) }
            val report = InfraAndTlsAuditEngine.runAudit(
                rawTarget = state.targetHost,
                scope = state.activeScopePolicy,
                explicitAuthorizationConfirmed = state.authorizedConfirmed,
                tlsPort = port,
                checkSnmpDefaults = state.checkSnmpDefaults,
                checkDnsRecursion = state.checkDnsRecursion
            )
            if (report.error == null) {
                withContext(Dispatchers.IO) {
                    report.findings.filter {
                        it.status == GuardianFindingStatus.MISCONFIGURATION || it.status == GuardianFindingStatus.RISK
                    }.forEach { f ->
                        secDao.upsertDeduplicatedFinding(
                            fingerprint = "INFRA|${f.id}|${report.targetHost}",
                            ruleId = f.id,
                            title = f.title,
                            category = f.category,
                            target = report.targetHost,
                            severity = f.severity.name,
                            sourceEngine = "InfraAndTlsAuditEngine",
                            evidence = f.evidence,
                            remediation = f.remediation,
                            cweId = f.cweId
                        )
                    }
                }
            }
            _uiState.update {
                it.copy(
                    isAuditingInfra = false,
                    infraReport = report,
                    statusBanner = report.error ?: "Audit Infra/TLS terminé : ${report.score}/100"
                )
            }
            recomputeUnifiedScore()
        }
    }

    // --- HTTP/TLS Headers ---
    fun updateTargetUrl(url: String) {
        _uiState.update { it.copy(targetUrl = url) }
    }

    fun runHttpSecurityAudit() {
        val state = _uiState.value
        viewModelScope.launch {
            _uiState.update { it.copy(isAuditingHttp = true, statusBanner = null) }
            val report = HttpSecurityHeaderAuditor.auditUrl(
                rawInput = state.targetUrl,
                scope = state.activeScopePolicy,
                explicitAuthorizationConfirmed = state.authorizedConfirmed
            )
            if (report.error == null) {
                withContext(Dispatchers.IO) {
                    report.checks.filter { !it.passed && it.severity != FindingSeverity.INFO }.forEach { chk ->
                        secDao.upsertDeduplicatedFinding(
                            fingerprint = "HTTP|${chk.headerName}|${report.targetUrl}",
                            ruleId = "HTTP-${chk.headerName.uppercase().replace(' ', '-')}",
                            title = "En-tête/TLS manquant ou faible : ${chk.headerName}",
                            category = "Web / HTTP",
                            target = report.targetUrl,
                            severity = chk.severity.name,
                            sourceEngine = "HttpSecurityHeaderAuditor",
                            evidence = "Valeur observée : ${chk.value}",
                            remediation = chk.recommendation,
                            owaspRef = "OWASP A05:2021"
                        )
                    }
                }
            }
            _uiState.update {
                it.copy(
                    isAuditingHttp = false,
                    httpReport = report,
                    statusBanner = report.error
                )
            }
            recomputeUnifiedScore()
        }
    }

    // --- Continuous Security Monitor Snapshots ---
    fun saveCurrentPostureSnapshot() {
        val s = _uiState.value
        val portsSummary = s.exposureReport?.findings
            ?.joinToString(",") { "${it.host}:${it.port}" }
            ?: s.latestScanSession?.hosts
                ?.flatMap { h -> h.openPortsCsv.split(',').filter { p -> p.isNotBlank() }.map { p -> "${h.ipAddress}:${p.trim()}" } }
                ?.distinct()
                ?.take(60)
                ?.joinToString(",")
                .orEmpty()
        val openFindings = s.findings.count { it.workflowState !in setOf("FIXED", "FALSE_POSITIVE", "ACCEPTED") }
        viewModelScope.launch(Dispatchers.IO) {
            secDao.insertSnapshot(
                SecuritySnapshotEntity(
                    scopeName = s.activeScopePolicy?.name ?: s.scopeLabel.ifBlank { "LAN local" },
                    targetLabel = s.targetHost.ifBlank { s.latestScanSession?.session?.subnetCidr ?: "Infrastructure" },
                    overallScore = s.unifiedScore.overallScore,
                    confidencePercent = s.unifiedScore.confidencePercent,
                    openPortsSummary = portsSummary,
                    openHostsCount = s.exposureReport?.analyzedHosts ?: s.latestScanSession?.hosts?.size ?: 0,
                    openFindingsCount = openFindings
                )
            )
            _uiState.update { it.copy(statusBanner = "Snapshot de posture sauvegardé pour comparaison Avant/Après.") }
        }
    }

    fun deleteSnapshot(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            secDao.deleteSnapshot(id)
        }
    }

    // --- Findings Workflow Lifecycle ---
    fun updateFindingWorkflow(id: Long, state: FindingWorkflowState, assignee: String = "") {
        viewModelScope.launch(Dispatchers.IO) {
            secDao.updateFindingWorkflow(id, state.code, assignee)
        }
    }

    fun deleteFinding(id: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            secDao.deleteFinding(id)
        }
    }

    fun clearAllFindings() {
        viewModelScope.launch(Dispatchers.IO) {
            secDao.clearFindings()
            _uiState.update { it.copy(statusBanner = "Registre des constats vidé.") }
        }
    }

    // --- Passwords & Compliance ---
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
        recomputeUnifiedScore()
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
        recomputeUnifiedScore()
    }

    fun buildComplianceCsv(): String {
        val s = _uiState.value
        return ComplianceChecklistEngine.exportCsv(s.scopeLabel, s.auditorName, s.checklist, s.scoreSummary)
    }

    fun buildComplianceTextReport(): String {
        val s = _uiState.value
        return ComplianceChecklistEngine.exportTextReport(s.scopeLabel, s.auditorName, s.checklist, s.scoreSummary)
    }

    fun buildFindingsSarif(): String {
        val s = _uiState.value
        val scopeName = s.activeScopePolicy?.name ?: s.scopeLabel.ifBlank { "AfroWebServ-Audit" }
        return SarifAndReportExporter.exportSarif210(scopeName, s.findings)
    }

    fun buildFindingsCsv(): String = SarifAndReportExporter.exportFindingsCsv(_uiState.value.findings)

    fun buildMarkdownAuditReport(): String {
        val s = _uiState.value
        val scopeName = s.activeScopePolicy?.name ?: s.scopeLabel.ifBlank { "LAN local" }
        return SarifAndReportExporter.exportMarkdownReport(scopeName, s.unifiedScore, s.findings)
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }
}
