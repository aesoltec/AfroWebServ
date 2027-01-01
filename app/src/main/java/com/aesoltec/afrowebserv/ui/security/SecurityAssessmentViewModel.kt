package com.aesoltec.afrowebserv.ui.security

import android.app.Application
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.PortScanSnapshotStore
import com.aesoltec.afrowebserv.data.security.assessment.AccessControlSastAuditor
import com.aesoltec.afrowebserv.data.security.assessment.ActiveDirectoryGpoAuditor
import com.aesoltec.afrowebserv.data.security.assessment.AdGpoAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.AfroWebServSecurityScore
import com.aesoltec.afrowebserv.data.security.assessment.ApiAndOpenApiPolicyAuditor
import com.aesoltec.afrowebserv.data.security.assessment.ApiPolicyAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.AuditScopePolicy
import com.aesoltec.afrowebserv.data.security.assessment.AuthPolicyAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.BackupAndCryptoPolicyAuditor
import com.aesoltec.afrowebserv.data.security.assessment.BackupCryptoAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.CiCdAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.CiCdPipelinePolicyAuditor
import com.aesoltec.afrowebserv.data.security.assessment.CheckStatus
import com.aesoltec.afrowebserv.data.security.assessment.CloudIamAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.CloudIamPolicyAuditor
import com.aesoltec.afrowebserv.data.security.assessment.CommandAndDeserSastAuditor
import com.aesoltec.afrowebserv.data.security.assessment.ComplianceCheckItem
import com.aesoltec.afrowebserv.data.security.assessment.ComplianceChecklistEngine
import com.aesoltec.afrowebserv.data.security.assessment.ComplianceScoreSummary
import com.aesoltec.afrowebserv.data.security.assessment.ConfigHardeningReport
import com.aesoltec.afrowebserv.data.security.assessment.ConfigHardeningReportParser
import com.aesoltec.afrowebserv.data.security.assessment.ContainerAndK8sPolicyAuditor
import com.aesoltec.afrowebserv.data.security.assessment.ContainerPolicyAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.CorrelationStepItem
import com.aesoltec.afrowebserv.data.security.assessment.CorrelationStepStatus
import com.aesoltec.afrowebserv.data.security.assessment.DatabaseExposurePolicyAuditor
import com.aesoltec.afrowebserv.data.security.assessment.DatabasePolicyAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.DiagnosticSocketEngine
import com.aesoltec.afrowebserv.data.security.assessment.DnsEmailAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.DnsEmailSecurityAuditor
import com.aesoltec.afrowebserv.data.security.assessment.DnsServerAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.DnsServerPolicyAuditor
import com.aesoltec.afrowebserv.data.security.assessment.ExposureAssessmentReport
import com.aesoltec.afrowebserv.data.security.assessment.FindingSeverity
import com.aesoltec.afrowebserv.data.security.assessment.FirewallPolicyAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.FirewallRulePolicyAuditor
import com.aesoltec.afrowebserv.data.security.assessment.GuardianAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.GuardianFindingStatus
import com.aesoltec.afrowebserv.data.security.assessment.GuardianProfile
import com.aesoltec.afrowebserv.data.security.assessment.HashAuditInspector
import com.aesoltec.afrowebserv.data.security.assessment.HashAuditResult
import com.aesoltec.afrowebserv.data.security.assessment.HttpSecurityAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.HttpSecurityHeaderAuditor
import com.aesoltec.afrowebserv.data.security.assessment.InfraAndTlsAuditEngine
import com.aesoltec.afrowebserv.data.security.assessment.InfraAndTlsAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.MikroTikSecurityGuardian
import com.aesoltec.afrowebserv.data.security.assessment.PassiveDnsReconEngine
import com.aesoltec.afrowebserv.data.security.assessment.PassiveDnsReconReport
import com.aesoltec.afrowebserv.data.security.assessment.PasswordAnalysisResult
import com.aesoltec.afrowebserv.data.security.assessment.PasswordStrengthEngine
import com.aesoltec.afrowebserv.data.security.assessment.PathAndSsrfSastAuditor
import com.aesoltec.afrowebserv.data.security.assessment.PcapInspectorEngine
import com.aesoltec.afrowebserv.data.security.assessment.PcapSummaryReport
import com.aesoltec.afrowebserv.data.security.assessment.RemoteAuditJobClient
import com.aesoltec.afrowebserv.data.security.assessment.RemoteWorkerConfig
import com.aesoltec.afrowebserv.data.security.assessment.ReverseProxyAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.ReverseProxyConfigAuditor
import com.aesoltec.afrowebserv.data.security.assessment.SarifAndReportExporter
import com.aesoltec.afrowebserv.data.security.assessment.SbomAndDependencyRiskAuditor
import com.aesoltec.afrowebserv.data.security.assessment.SbomRiskAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.ScopePolicyValidator
import com.aesoltec.afrowebserv.data.security.assessment.ScopeValidationResult
import com.aesoltec.afrowebserv.data.security.assessment.SecretLeakAndEnvAuditor
import com.aesoltec.afrowebserv.data.security.assessment.SecretLeakAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.SecurityAssessmentStore
import com.aesoltec.afrowebserv.data.security.assessment.SecurityAuditPdfExporter
import com.aesoltec.afrowebserv.data.security.assessment.SecurityPostureScorer
import com.aesoltec.afrowebserv.data.security.assessment.ServiceExposureEngine
import com.aesoltec.afrowebserv.data.security.assessment.SocketExchangeResult
import com.aesoltec.afrowebserv.data.security.assessment.SocketProto
import com.aesoltec.afrowebserv.data.security.assessment.SqlCodePolicyAuditor
import com.aesoltec.afrowebserv.data.security.assessment.SqlPolicyAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.SshAndAuthPolicyAuditor
import com.aesoltec.afrowebserv.data.security.assessment.SshAndVpnConfigAuditor
import com.aesoltec.afrowebserv.data.security.assessment.SshVpnAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.SyslogAndAuthLogAnomalyAuditor
import com.aesoltec.afrowebserv.data.security.assessment.LogAuditSummaryReport
import com.aesoltec.afrowebserv.data.security.assessment.TlsCertificateAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.TlsCertificateFileAuditor
import com.aesoltec.afrowebserv.data.security.assessment.UniversalCorrelationRunState
import com.aesoltec.afrowebserv.data.security.assessment.UniversalPostureCorrelationEngine
import com.aesoltec.afrowebserv.data.security.assessment.WebAppConfigAuditReport
import com.aesoltec.afrowebserv.data.security.assessment.WebAppConfigPolicyAuditor
import com.aesoltec.afrowebserv.data.security.assessment.WebSurfaceHygieneAuditor
import com.aesoltec.afrowebserv.data.security.assessment.WebSurfaceHygieneReport
import com.aesoltec.afrowebserv.data.security.assessment.WifiLanPolicyReport
import com.aesoltec.afrowebserv.data.security.assessment.WifiSecurityPolicyAuditor
import com.aesoltec.afrowebserv.data.security.assessment.XssAndTemplateSastAuditor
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
    // Sockets & PCAP diagnostics (Mode 1)
    val socketHost: String = "",
    val socketPort: String = "80",
    val socketProto: SocketProto = SocketProto.TCP,
    val socketPayload: String = "HEAD / HTTP/1.0\\r\\n\\r\\n",
    val socketHexMode: Boolean = false,
    val isProbingSocket: Boolean = false,
    val socketResult: SocketExchangeResult? = null,
    val tcpListenPort: String = "9090",
    val isListeningTcp: Boolean = false,
    val tcpListenResult: String? = null,
    val isParsingPcap: Boolean = false,
    val pcapReport: PcapSummaryReport? = null,
    val pcapProtocolFilter: String = "ALL",
    val pcapQueryFilter: String = "",
    val lastCapturedPcapBytes: ByteArray = ByteArray(0),
    // Corrélation multi-contrôles universelle (DEF-09)
    val siteCorrelation: UniversalCorrelationRunState = UniversalCorrelationRunState(),
    // Lot défensif universel 1 (DEF-10..DEF-13)
    val passiveDomainInput: String = "",
    val isPassiveReconRunning: Boolean = false,
    val passiveReconReport: PassiveDnsReconReport? = null,
    val hygieneUrlInput: String = "",
    val isHygieneAuditRunning: Boolean = false,
    val webHygieneReport: WebSurfaceHygieneReport? = null,
    val hardeningConfigInput: String = "",
    val hardeningReport: ConfigHardeningReport? = null,
    val hashAuditInput: String = "",
    val hashAuditResult: HashAuditResult = HashAuditInspector.inspect(""),
    // Lot défensif universel 2 (DEF-14..DEF-17)
    val dbConfigInput: String = "",
    val dbPolicyReport: DatabasePolicyAuditReport? = null,
    val openApiInput: String = "",
    val apiPolicyReport: ApiPolicyAuditReport? = null,
    val wifiLanPolicyInput: String = "",
    val wifiLanPolicyReport: WifiLanPolicyReport? = null,
    val authPolicyInput: String = "",
    val authPolicyReport: AuthPolicyAuditReport? = null,
    // Lot défensif universel 3 (DEF-18..DEF-21)
    val dnsEmailDomainInput: String = "",
    val dnsEmailDkimSelectorInput: String = "default",
    val isDnsEmailAuditRunning: Boolean = false,
    val dnsEmailReport: DnsEmailAuditReport? = null,
    val pemCertInput: String = "",
    val pemCertReport: TlsCertificateAuditReport? = null,
    val secretScanInput: String = "",
    val secretScanReport: SecretLeakAuditReport? = null,
    val firewallRulesInput: String = "",
    val firewallAuditReport: FirewallPolicyAuditReport? = null,
    // Lot défensif universel 4 (DEF-22..DEF-25)
    val containerManifestInput: String = "",
    val containerAuditReport: ContainerPolicyAuditReport? = null,
    val iamPolicyInput: String = "",
    val iamAuditReport: CloudIamAuditReport? = null,
    val sbomDepsInput: String = "",
    val sbomAuditReport: SbomRiskAuditReport? = null,
    val logAuditInput: String = "",
    val logAuditReport: LogAuditSummaryReport? = null,
    // Lot défensif universel 5 (DEF-26..DEF-29)
    val reverseProxyConfigInput: String = "",
    val reverseProxyAuditReport: ReverseProxyAuditReport? = null,
    val sshVpnConfigInput: String = "",
    val sshVpnAuditReport: SshVpnAuditReport? = null,
    val dnsServerConfigInput: String = "",
    val dnsServerAuditReport: DnsServerAuditReport? = null,
    val ciCdConfigInput: String = "",
    val ciCdAuditReport: CiCdAuditReport? = null,
    // Lot défensif universel 6 (DEF-30..DEF-33)
    val adGpoInput: String = "",
    val adGpoAuditReport: AdGpoAuditReport? = null,
    val sqlCodeInput: String = "",
    val sqlCodeAuditReport: SqlPolicyAuditReport? = null,
    val webAppConfigInput: String = "",
    val webAppConfigAuditReport: WebAppConfigAuditReport? = null,
    val backupScriptInput: String = "",
    val backupCryptoAuditReport: BackupCryptoAuditReport? = null,
    // Lot défensif universel 7 (DEF-34..DEF-37 : SAST hors-ligne)
    val sastBatchSeven: SastBatchSevenState = SastBatchSevenState(),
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
            socketHost = suggestedIp,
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

    // --- Diagnostic Sockets (Netcat Mode 1) & PCAP Dissector ---
    fun updateSocketFields(host: String, port: String, proto: SocketProto, payload: String, hexMode: Boolean) {
        _uiState.update {
            it.copy(
                socketHost = host,
                socketPort = port.filter { c -> c.isDigit() }.take(5),
                socketProto = proto,
                socketPayload = payload,
                socketHexMode = hexMode
            )
        }
    }

    fun updateTcpListenPort(port: String) {
        _uiState.update { it.copy(tcpListenPort = port.filter { c -> c.isDigit() }.take(5)) }
    }

    fun runSocketExchange() {
        val s = _uiState.value
        val port = s.socketPort.toIntOrNull() ?: 0
        viewModelScope.launch {
            _uiState.update { it.copy(isProbingSocket = true, statusBanner = null) }
            val result = if (s.socketProto == SocketProto.TCP) {
                DiagnosticSocketEngine.probeTcpExchange(
                    rawHost = s.socketHost,
                    port = port,
                    scope = s.activeScopePolicy,
                    explicitAuthorizationConfirmed = s.authorizedConfirmed,
                    payloadText = s.socketPayload,
                    hexMode = s.socketHexMode
                )
            } else {
                DiagnosticSocketEngine.probeUdpExchange(
                    rawHost = s.socketHost,
                    port = port,
                    scope = s.activeScopePolicy,
                    explicitAuthorizationConfirmed = s.authorizedConfirmed,
                    payloadText = s.socketPayload,
                    hexMode = s.socketHexMode
                )
            }
            _uiState.update {
                it.copy(
                    isProbingSocket = false,
                    socketResult = result,
                    statusBanner = result.error
                )
            }
        }
    }

    fun startSingleTcpListener() {
        val port = _uiState.value.tcpListenPort.toIntOrNull() ?: 0
        viewModelScope.launch {
            _uiState.update { it.copy(isListeningTcp = true, tcpListenResult = null, statusBanner = null) }
            val res = DiagnosticSocketEngine.listenSingleTcpConnection(port)
            _uiState.update {
                it.copy(
                    isListeningTcp = false,
                    tcpListenResult = res.getOrElse { err -> "Écoute arrêtée : ${err.message}" }
                )
            }
        }
    }

    fun importPcapFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            _uiState.update { it.copy(isParsingPcap = true, statusBanner = null) }
            val bytes = runCatching {
                appContext.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.getOrNull()
            if (bytes == null) {
                _uiState.update { it.copy(isParsingPcap = false, statusBanner = "Impossible de lire le fichier .pcap.") }
                return@launch
            }
            val report = PcapInspectorEngine.parsePcap(bytes)
            _uiState.update {
                it.copy(
                    isParsingPcap = false,
                    pcapReport = report,
                    lastCapturedPcapBytes = bytes,
                    statusBanner = report.error ?: "${report.totalPackets} paquet(s) disséqué(s)."
                )
            }
        }
    }

    fun inspectLastSocketAsPcap() {
        val last = _uiState.value.socketResult ?: return
        val bytes = PcapInspectorEngine.buildPcapFromSocketExchange(last)
        val report = PcapInspectorEngine.parsePcap(bytes)
        _uiState.update {
            it.copy(
                pcapReport = report,
                lastCapturedPcapBytes = bytes,
                statusBanner = "Session socket convertie en PCAP (${report.totalPackets} trame(s))."
            )
        }
    }

    fun saveLastSocketPcapToUri(uri: Uri) {
        val s = _uiState.value
        val bytes = when {
            s.lastCapturedPcapBytes.isNotEmpty() -> s.lastCapturedPcapBytes
            s.socketResult != null -> PcapInspectorEngine.buildPcapFromSocketExchange(s.socketResult)
            else -> return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val ok = runCatching {
                appContext.contentResolver.openOutputStream(uri)?.use { it.write(bytes) }
                true
            }.getOrDefault(false)
            _uiState.update {
                it.copy(statusBanner = if (ok) "Capture .pcap enregistrée (${bytes.size} o)." else "Échec écriture .pcap.")
            }
        }
    }

    // --- DEF-08 : Filtres et export CSV universels du dissecteur PCAP ---
    fun updatePcapFilters(protocolFilter: String, queryFilter: String) {
        _uiState.update {
            it.copy(
                pcapProtocolFilter = protocolFilter,
                pcapQueryFilter = queryFilter
            )
        }
    }

    fun buildPcapCsvExport(): String {
        val s = _uiState.value
        val rep = s.pcapReport ?: return ""
        return PcapInspectorEngine.exportDissectedPacketsCsv(
            report = rep,
            protocolFilter = s.pcapProtocolFilter,
            queryFilter = s.pcapQueryFilter
        )
    }

    // --- DEF-09 : Corrélation Multi-Contrôles Universelle (Hôte / Infrastructure) ---
    fun runSitePostureCorrelation() {
        val initial = _uiState.value
        if (initial.siteCorrelation.isRunning) return
        if (!initial.authorizedConfirmed) {
            _uiState.update { it.copy(statusBanner = "Confirmez l'autorisation explicite avant de lancer l'audit multi-contrôles.") }
            return
        }
        val selectedSite = initial.mikrotikSites.firstOrNull { it.id == initial.selectedSiteId }
        val resolvedHost = UniversalPostureCorrelationEngine.resolveTargetHost(
            explicitHost = initial.targetHost,
            latestScanHosts = initial.latestScanSession?.hosts.orEmpty(),
            fallbackHost = selectedSite?.ip.orEmpty()
        )
        if (resolvedHost.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Aucune cible réseau détectée (renseignez une IP ou un nom d'hôte).") }
            return
        }
        val effectiveUrl = initial.targetUrl.takeIf { it.isNotBlank() } ?: "https://$resolvedHost"
        val tlsPort = initial.tlsPortInput.toIntOrNull()?.takeIf { it in 1..65535 } ?: 443

        viewModelScope.launch {
            fun setStep(stepId: String, status: CorrelationStepStatus, detail: String = "") {
                _uiState.update { cur ->
                    val updatedSteps = cur.siteCorrelation.steps.map { st ->
                        if (st.id == stepId) st.copy(status = status, detail = detail) else st
                    }
                    cur.copy(
                        siteCorrelation = cur.siteCorrelation.copy(
                            steps = updatedSteps,
                            progressFraction = UniversalPostureCorrelationEngine.computeProgressFraction(updatedSteps)
                        )
                    )
                }
            }

            _uiState.update { cur ->
                cur.copy(
                    targetHost = resolvedHost,
                    targetUrl = effectiveUrl,
                    statusBanner = null,
                    siteCorrelation = UniversalCorrelationRunState(
                        isRunning = true,
                        targetLabel = resolvedHost,
                        steps = UniversalPostureCorrelationEngine.defaultSteps(),
                        progressFraction = 0f
                    )
                )
            }

            // Étape 1 : Inventaire LAN Room / Snapshot
            setStep(UniversalPostureCorrelationEngine.STEP_LAN, CorrelationStepStatus.RUNNING)
            val snapshot = withContext(Dispatchers.IO) {
                runCatching { PortScanSnapshotStore.loadLastSnapshot(appContext) }.getOrNull()
            }
            val roomHostsCount = _uiState.value.latestScanSession?.hosts?.size ?: 0
            if (snapshot != null && snapshot.third.isNotEmpty()) {
                val lanExposure = ServiceExposureEngine.assessFromPortScanSnapshot(snapshot.first, snapshot.third)
                _uiState.update { it.copy(exposureReport = lanExposure, hasLastPortScanSnapshot = true) }
                setStep(UniversalPostureCorrelationEngine.STEP_LAN, CorrelationStepStatus.DONE, "${snapshot.third.size} port(s) snapshot")
            } else if (roomHostsCount > 0) {
                setStep(UniversalPostureCorrelationEngine.STEP_LAN, CorrelationStepStatus.DONE, "$roomHostsCount hôte(s) Room")
            } else {
                setStep(UniversalPostureCorrelationEngine.STEP_LAN, CorrelationStepStatus.SKIPPED, "Aucun scan LAN préalable")
            }

            // Étape 2 : Exposition TCP & Bannières
            setStep(UniversalPostureCorrelationEngine.STEP_PORTS, CorrelationStepStatus.RUNNING)
            val exposure = ServiceExposureEngine.assessSingleHost(
                rawHost = resolvedHost,
                scope = _uiState.value.activeScopePolicy,
                explicitAuthorizationConfirmed = true
            )
            if (exposure.error == null) {
                withContext(Dispatchers.IO) {
                    exposure.findings.filter { it.severity != FindingSeverity.INFO }.forEach { f ->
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
                _uiState.update { it.copy(exposureReport = exposure) }
                setStep(UniversalPostureCorrelationEngine.STEP_PORTS, CorrelationStepStatus.DONE, "Score ${exposure.postureScore}/100")
            } else {
                setStep(UniversalPostureCorrelationEngine.STEP_PORTS, CorrelationStepStatus.FAILED, exposure.error)
            }

            // Étape 3 : Infrastructure TLS / DNS / SNMP MIB-II
            setStep(UniversalPostureCorrelationEngine.STEP_INFRA, CorrelationStepStatus.RUNNING)
            val infra = InfraAndTlsAuditEngine.runAudit(
                rawTarget = resolvedHost,
                scope = _uiState.value.activeScopePolicy,
                explicitAuthorizationConfirmed = true,
                tlsPort = tlsPort,
                checkSnmpDefaults = _uiState.value.checkSnmpDefaults,
                checkDnsRecursion = _uiState.value.checkDnsRecursion
            )
            if (infra.error == null) {
                withContext(Dispatchers.IO) {
                    infra.findings.filter {
                        it.status == GuardianFindingStatus.MISCONFIGURATION || it.status == GuardianFindingStatus.RISK
                    }.forEach { f ->
                        secDao.upsertDeduplicatedFinding(
                            fingerprint = "INFRA|${f.id}|${infra.targetHost}",
                            ruleId = f.id,
                            title = f.title,
                            category = f.category,
                            target = infra.targetHost,
                            severity = f.severity.name,
                            sourceEngine = "InfraAndTlsAuditEngine",
                            evidence = f.evidence,
                            remediation = f.remediation,
                            cweId = f.cweId
                        )
                    }
                }
                _uiState.update { it.copy(infraReport = infra) }
                setStep(UniversalPostureCorrelationEngine.STEP_INFRA, CorrelationStepStatus.DONE, "Score ${infra.score}/100")
            } else {
                setStep(UniversalPostureCorrelationEngine.STEP_INFRA, CorrelationStepStatus.FAILED, infra.error)
            }

            // Étape 4 : En-têtes & Sécurité HTTP/HTTPS
            setStep(UniversalPostureCorrelationEngine.STEP_HTTP, CorrelationStepStatus.RUNNING)
            val http = HttpSecurityHeaderAuditor.auditUrl(
                rawInput = effectiveUrl,
                scope = _uiState.value.activeScopePolicy,
                explicitAuthorizationConfirmed = true
            )
            if (http.error == null) {
                withContext(Dispatchers.IO) {
                    http.checks.filter { !it.passed && it.severity != FindingSeverity.INFO }.forEach { chk ->
                        secDao.upsertDeduplicatedFinding(
                            fingerprint = "HTTP|${chk.headerName}|${http.targetUrl}",
                            ruleId = "HTTP-${chk.headerName.uppercase().replace(' ', '-')}",
                            title = "En-tête/TLS manquant ou faible : ${chk.headerName}",
                            category = "Web / HTTP",
                            target = http.targetUrl,
                            severity = chk.severity.name,
                            sourceEngine = "HttpSecurityHeaderAuditor",
                            evidence = "Valeur observée : ${chk.value}",
                            remediation = chk.recommendation,
                            owaspRef = "OWASP A05:2021"
                        )
                    }
                }
                _uiState.update { it.copy(httpReport = http) }
                setStep(UniversalPostureCorrelationEngine.STEP_HTTP, CorrelationStepStatus.DONE, "Note ${http.grade} (${http.score}/100)")
            } else {
                setStep(UniversalPostureCorrelationEngine.STEP_HTTP, CorrelationStepStatus.FAILED, http.error)
            }

            // Étape 5 : Calcul du Score Unifié & Snapshot Room
            setStep(UniversalPostureCorrelationEngine.STEP_SNAPSHOT, CorrelationStepStatus.RUNNING)
            recomputeUnifiedScore()
            val cur = _uiState.value
            val openCount = cur.findings.count { it.workflowState !in setOf("FIXED", "FALSE_POSITIVE", "ACCEPTED") }
            val portsCsv = cur.exposureReport?.findings?.joinToString(",") { "${it.host}:${it.port}" }.orEmpty()
            withContext(Dispatchers.IO) {
                secDao.insertSnapshot(
                    SecuritySnapshotEntity(
                        scopeName = cur.activeScopePolicy?.name ?: cur.scopeLabel.ifBlank { "Audit universel" },
                        targetLabel = resolvedHost,
                        overallScore = cur.unifiedScore.overallScore,
                        confidencePercent = cur.unifiedScore.confidencePercent,
                        openPortsSummary = portsCsv,
                        openHostsCount = cur.exposureReport?.analyzedHosts ?: roomHostsCount,
                        openFindingsCount = openCount
                    )
                )
            }
            setStep(UniversalPostureCorrelationEngine.STEP_SNAPSHOT, CorrelationStepStatus.DONE, "Snapshot enregistré (${cur.unifiedScore.overallScore}/100)")

            _uiState.update { doneState ->
                val finalSteps = doneState.siteCorrelation.steps
                val summary = UniversalPostureCorrelationEngine.buildConsolidatedSummary(
                    target = resolvedHost,
                    score = doneState.unifiedScore,
                    steps = finalSteps,
                    openFindingsCount = openCount
                )
                doneState.copy(
                    siteCorrelation = doneState.siteCorrelation.copy(
                        isRunning = false,
                        progressFraction = 1f,
                        completedAtMs = System.currentTimeMillis(),
                        consolidatedSummary = summary
                    ),
                    statusBanner = summary
                )
            }
        }
    }

    // --- Native PDF A4 Audit Report Export ---
    fun shareAuditPdf(onShareIntent: (Intent) -> Unit) {
        val s = _uiState.value
        val scopeName = s.activeScopePolicy?.name ?: s.scopeLabel.ifBlank { "LAN local" }
        viewModelScope.launch {
            runCatching {
                SecurityAuditPdfExporter.generateToCacheAndGetShareIntent(
                    context = appContext,
                    scopeName = scopeName,
                    auditorName = s.auditorName,
                    score = s.unifiedScore,
                    findings = s.findings
                )
            }.onSuccess { intent ->
                onShareIntent(intent)
            }.onFailure { err ->
                _uiState.update { it.copy(statusBanner = "Erreur génération PDF : ${err.message}") }
            }
        }
    }

    fun saveAuditPdfToUri(uri: Uri) {
        val s = _uiState.value
        val scopeName = s.activeScopePolicy?.name ?: s.scopeLabel.ifBlank { "LAN local" }
        viewModelScope.launch(Dispatchers.IO) {
            val ok = runCatching {
                appContext.contentResolver.openOutputStream(uri)?.use { os ->
                    SecurityAuditPdfExporter.writePdfToStream(os, scopeName, s.auditorName, s.unifiedScore, s.findings)
                }
                true
            }.getOrDefault(false)
            _uiState.update {
                it.copy(statusBanner = if (ok) "Rapport PDF A4 enregistré." else "Échec sauvegarde PDF.")
            }
        }
    }

    // --- DEF-10 : Inventaire passif DNS & Certificate Transparency (crt.sh) ---
    fun updatePassiveDomainInput(domain: String) {
        _uiState.update { it.copy(passiveDomainInput = domain) }
    }

    fun runPassiveDnsRecon() {
        val s = _uiState.value
        if (s.isPassiveReconRunning) return
        if (!s.authorizedConfirmed) {
            _uiState.update { it.copy(statusBanner = "Confirmez l'autorisation explicite avant l'inventaire passif DNS/CT.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isPassiveReconRunning = true, statusBanner = null) }
            val report = PassiveDnsReconEngine.discoverPassiveAssets(
                rawDomain = s.passiveDomainInput,
                scope = s.activeScopePolicy,
                explicitAuthorizationConfirmed = true,
                resolveHosts = true
            )
            _uiState.update {
                it.copy(
                    isPassiveReconRunning = false,
                    passiveReconReport = report,
                    statusBanner = report.error ?: "${report.assets.size} actif(s) DNS identifié(s) passivement pour ${report.domain}."
                )
            }
        }
    }

    // --- DEF-11 : Auditeur passif d'hygiène Web & CMS ---
    fun updateHygieneUrlInput(url: String) {
        _uiState.update { it.copy(hygieneUrlInput = url) }
    }

    fun runWebSurfaceHygieneAudit() {
        val s = _uiState.value
        if (s.isHygieneAuditRunning) return
        if (!s.authorizedConfirmed) {
            _uiState.update { it.copy(statusBanner = "Confirmez l'autorisation explicite avant l'audit d'hygiène Web.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isHygieneAuditRunning = true, statusBanner = null) }
            val report = WebSurfaceHygieneAuditor.auditSiteHygiene(
                rawUrl = s.hygieneUrlInput.ifBlank { s.targetUrl },
                scope = s.activeScopePolicy,
                explicitAuthorizationConfirmed = true
            )
            if (report.error == null) {
                withContext(Dispatchers.IO) {
                    report.findings.filter { !it.passed && it.severity != FindingSeverity.INFO }.forEach { f ->
                        secDao.upsertDeduplicatedFinding(
                            fingerprint = "HYGIENE|${f.title}|${report.targetUrl}",
                            ruleId = "WEB-HYGIENE-${f.title.hashCode().toUInt()}",
                            title = f.title,
                            category = "Hygiène Web Passive",
                            target = report.targetUrl,
                            severity = f.severity.name,
                            sourceEngine = "WebSurfaceHygieneAuditor",
                            evidence = f.evidence,
                            remediation = f.remediation,
                            owaspRef = "OWASP A05:2021"
                        )
                    }
                }
            }
            _uiState.update {
                it.copy(
                    isHygieneAuditRunning = false,
                    webHygieneReport = report,
                    statusBanner = report.error ?: "Audit d'hygiène Web terminé (score ${report.score}/100)."
                )
            }
        }
    }

    // --- DEF-12 : Analyseur hors-ligne de configurations / durcissement ---
    fun updateHardeningConfigInput(text: String) {
        _uiState.update { it.copy(hardeningConfigInput = text) }
    }

    fun analyzeHardeningConfig() {
        val raw = _uiState.value.hardeningConfigInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un fichier de configuration à analyser.") }
            return
        }
        val report = ConfigHardeningReportParser.analyzeConfigText(raw)
        _uiState.update {
            it.copy(
                hardeningReport = report,
                statusBanner = "Analyse durcissement : score ${report.score}/100 (${report.findings.size} point(s) faible(s))."
            )
        }
    }

    fun loadHardeningConfigFromUri(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val content = runCatching {
                appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                    val buf = CharArray(256 * 1024)
                    val read = reader.read(buf)
                    if (read > 0) String(buf, 0, read) else ""
                }
            }.getOrNull()
            if (content.isNullOrBlank()) {
                _uiState.update { it.copy(statusBanner = "Fichier de configuration vide ou illisible.") }
                return@launch
            }
            val report = ConfigHardeningReportParser.analyzeConfigText(content)
            _uiState.update {
                it.copy(
                    hardeningConfigInput = content,
                    hardeningReport = report,
                    statusBanner = "Fichier importé & analysé : score ${report.score}/100 (${report.findings.size} alerte(s))."
                )
            }
        }
    }

    // --- DEF-13 : Inspecteur hors-ligne de format et robustesse de hash ---
    fun updateHashAuditInput(rawHash: String) {
        _uiState.update {
            it.copy(
                hashAuditInput = rawHash,
                hashAuditResult = HashAuditInspector.inspect(rawHash)
            )
        }
    }

    fun inspectHashFormat() {
        val raw = _uiState.value.hashAuditInput
        val result = HashAuditInspector.inspect(raw)
        _uiState.update { it.copy(hashAuditResult = result) }
    }

    // --- DEF-14 : Auditeur hors-ligne d'exposition & durcissement Bases de Données ---
    fun updateDbConfigInput(text: String) {
        _uiState.update { it.copy(dbConfigInput = text) }
    }

    fun analyzeDbConfig() {
        val raw = _uiState.value.dbConfigInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez une configuration BD / chaîne URI à analyser.") }
            return
        }
        val report = DatabaseExposurePolicyAuditor.analyzeConfig(raw)
        _uiState.update {
            it.copy(
                dbPolicyReport = report,
                statusBanner = "Audit BD : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    fun loadDbConfigFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = DatabaseExposurePolicyAuditor.analyzeConfig(content)
            _uiState.update {
                it.copy(
                    dbConfigInput = content,
                    dbPolicyReport = report,
                    statusBanner = "Config BD importée : score ${report.score}/100 (${report.findings.size} alerte(s))."
                )
            }
        }
    }

    // --- DEF-15 : Auditeur statique OpenAPI / Swagger JSON ---
    fun updateOpenApiInput(json: String) {
        _uiState.update { it.copy(openApiInput = json) }
    }

    fun analyzeOpenApiSpec() {
        val report = ApiAndOpenApiPolicyAuditor.analyzeOpenApiJson(_uiState.value.openApiInput)
        _uiState.update {
            it.copy(
                apiPolicyReport = report,
                statusBanner = report.error ?: "Audit OpenAPI : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    fun loadOpenApiFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 512 * 1024) { content ->
            val report = ApiAndOpenApiPolicyAuditor.analyzeOpenApiJson(content)
            _uiState.update {
                it.copy(
                    openApiInput = content,
                    apiPolicyReport = report,
                    statusBanner = report.error ?: "OpenAPI importé : score ${report.score}/100 (${report.findings.size} alerte(s))."
                )
            }
        }
    }

    // --- DEF-16 : Auditeur hors-ligne Wi-Fi & Hygiène LAN (LLMNR / NBT-NS / WPAD / DAI) ---
    fun updateWifiLanPolicyInput(text: String) {
        _uiState.update { it.copy(wifiLanPolicyInput = text) }
    }

    fun analyzeWifiLanPolicy() {
        val raw = _uiState.value.wifiLanPolicyInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez un extrait de politique Wi-Fi / LAN (WEP, TKIP, WPS, LLMNR, DAI...).") }
            return
        }
        val report = WifiSecurityPolicyAuditor.auditPolicyText(raw)
        _uiState.update {
            it.copy(
                wifiLanPolicyReport = report,
                statusBanner = "Audit Wi-Fi / LAN : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    // --- DEF-17 : Auditeur hors-ligne Politiques d'Authentification, MFA & Comptes ---
    fun updateAuthPolicyInput(text: String) {
        _uiState.update { it.copy(authPolicyInput = text) }
    }

    fun analyzeAuthPolicy() {
        val raw = _uiState.value.authPolicyInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez un export de politique Auth / PAM / GPO / MFA.") }
            return
        }
        val report = SshAndAuthPolicyAuditor.auditPolicyText(raw)
        _uiState.update {
            it.copy(
                authPolicyReport = report,
                statusBanner = "Audit Auth/MFA : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    private fun readSafTextFile(uri: Uri, maxChars: Int, onLoaded: (String) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val content = runCatching {
                appContext.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { reader ->
                    val buf = CharArray(maxChars)
                    val read = reader.read(buf)
                    if (read > 0) String(buf, 0, read) else ""
                }
            }.getOrNull()
            if (content.isNullOrBlank()) {
                _uiState.update { it.copy(statusBanner = "Fichier vide ou illisible.") }
            } else {
                onLoaded(content)
            }
        }
    }

    // --- DEF-18 : Audit DNS Sécurité Email (SPF / DMARC / CAA / DKIM via DoH) ---
    fun updateDnsEmailInputs(domain: String, dkimSelector: String) {
        _uiState.update { it.copy(dnsEmailDomainInput = domain, dnsEmailDkimSelectorInput = dkimSelector) }
    }

    fun runDnsEmailAudit() {
        val s = _uiState.value
        if (s.isDnsEmailAuditRunning) return
        if (!s.authorizedConfirmed) {
            _uiState.update { it.copy(statusBanner = "Confirmez l'autorisation explicite avant l'audit DNS/Email.") }
            return
        }
        viewModelScope.launch {
            _uiState.update { it.copy(isDnsEmailAuditRunning = true, statusBanner = null) }
            val report = DnsEmailSecurityAuditor.auditDomainViaDoH(
                rawDomain = s.dnsEmailDomainInput,
                dkimSelector = s.dnsEmailDkimSelectorInput,
                scope = s.activeScopePolicy,
                explicitAuthorizationConfirmed = true
            )
            _uiState.update {
                it.copy(
                    isDnsEmailAuditRunning = false,
                    dnsEmailReport = report,
                    statusBanner = report.error ?: "Audit DNS/Email : score ${report.score}/100."
                )
            }
        }
    }

    // --- DEF-19 : Inspecteur hors-ligne de certificat X.509 / PEM ---
    fun updatePemCertInput(text: String) {
        _uiState.update { it.copy(pemCertInput = text) }
    }

    fun analyzePemCertificate() {
        val report = TlsCertificateFileAuditor.auditPemCertificate(_uiState.value.pemCertInput)
        _uiState.update {
            it.copy(
                pemCertReport = report,
                statusBanner = report.error ?: "Certificat X.509 : score ${report.score}/100 (${report.daysRemaining} j restants)."
            )
        }
    }

    fun loadPemCertFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 64 * 1024) { content ->
            val report = TlsCertificateFileAuditor.auditPemCertificate(content)
            _uiState.update {
                it.copy(
                    pemCertInput = content,
                    pemCertReport = report,
                    statusBanner = report.error ?: "Certificat importé : score ${report.score}/100."
                )
            }
        }
    }

    // --- DEF-20 : Détecteur hors-ligne de fuites de secrets (.env / configs / logs) ---
    fun updateSecretScanInput(text: String) {
        _uiState.update { it.copy(secretScanInput = text) }
    }

    fun runSecretLeakScan() {
        val raw = _uiState.value.secretScanInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un fichier (.env, YAML, logs) à analyser localement.") }
            return
        }
        val report = SecretLeakAndEnvAuditor.scanText(raw)
        _uiState.update {
            it.copy(
                secretScanReport = report,
                statusBanner = "Scan secrets : ${report.findings.size} fuite(s) potentielle(s) masquée(s)."
            )
        }
    }

    fun loadSecretsFileFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = SecretLeakAndEnvAuditor.scanText(content)
            _uiState.update {
                it.copy(
                    secretScanInput = content,
                    secretScanReport = report,
                    statusBanner = "Fichier analysé : ${report.findings.size} fuite(s) potentielle(s)."
                )
            }
        }
    }

    // --- DEF-21 : Auditeur hors-ligne de règles pare-feu multi-constructeurs ---
    fun updateFirewallRulesInput(text: String) {
        _uiState.update { it.copy(firewallRulesInput = text) }
    }

    fun analyzeFirewallRules() {
        val raw = _uiState.value.firewallRulesInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez des règles pare-feu (iptables, UFW, pf, ACL Cisco).") }
            return
        }
        val report = FirewallRulePolicyAuditor.analyzeRules(raw)
        _uiState.update {
            it.copy(
                firewallAuditReport = report,
                statusBanner = "Audit pare-feu : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    fun loadFirewallRulesFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = FirewallRulePolicyAuditor.analyzeRules(content)
            _uiState.update {
                it.copy(
                    firewallRulesInput = content,
                    firewallAuditReport = report,
                    statusBanner = "Règles importées : score ${report.score}/100 (${report.findings.size} alerte(s))."
                )
            }
        }
    }

    // --- DEF-22 : Auditeur hors-ligne Conteneurs & Kubernetes ---
    fun updateContainerManifestInput(text: String) {
        _uiState.update { it.copy(containerManifestInput = text) }
    }

    fun analyzeContainerManifest() {
        val raw = _uiState.value.containerManifestInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un Dockerfile, docker-compose ou manifeste Kubernetes.") }
            return
        }
        val report = ContainerAndK8sPolicyAuditor.analyzeManifest(raw)
        _uiState.update {
            it.copy(
                containerAuditReport = report,
                statusBanner = "Audit ${report.formatDetected} : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    fun loadContainerManifestFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = ContainerAndK8sPolicyAuditor.analyzeManifest(content)
            _uiState.update {
                it.copy(
                    containerManifestInput = content,
                    containerAuditReport = report,
                    statusBanner = "Manifeste importé : score ${report.score}/100 (${report.findings.size} alerte(s))."
                )
            }
        }
    }

    // --- DEF-23 : Auditeur statique IAM Cloud JSON ---
    fun updateIamPolicyInput(json: String) {
        _uiState.update { it.copy(iamPolicyInput = json) }
    }

    fun analyzeIamPolicy() {
        val report = CloudIamPolicyAuditor.analyzePolicyJson(_uiState.value.iamPolicyInput)
        _uiState.update {
            it.copy(
                iamAuditReport = report,
                statusBanner = report.error ?: "Audit IAM : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    fun loadIamPolicyFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = CloudIamPolicyAuditor.analyzePolicyJson(content)
            _uiState.update {
                it.copy(
                    iamPolicyInput = content,
                    iamAuditReport = report,
                    statusBanner = report.error ?: "Politique IAM importée : score ${report.score}/100."
                )
            }
        }
    }

    // --- DEF-24 : Auditeur hors-ligne Dépendances / SBOM ---
    fun updateSbomDepsInput(text: String) {
        _uiState.update { it.copy(sbomDepsInput = text) }
    }

    fun analyzeSbomDeps() {
        val raw = _uiState.value.sbomDepsInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un fichier de dépendances (package.json, requirements.txt...).") }
            return
        }
        val report = SbomAndDependencyRiskAuditor.analyzeDependencies(raw)
        _uiState.update {
            it.copy(
                sbomAuditReport = report,
                statusBanner = "Audit SBOM : ${report.dependenciesCount} dépendance(s), score ${report.score}/100."
            )
        }
    }

    fun loadSbomDepsFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = SbomAndDependencyRiskAuditor.analyzeDependencies(content)
            _uiState.update {
                it.copy(
                    sbomDepsInput = content,
                    sbomAuditReport = report,
                    statusBanner = "SBOM importé : score ${report.score}/100 (${report.findings.size} alerte(s))."
                )
            }
        }
    }

    // --- DEF-25 : Analyseur défensif hors-ligne Journaux Auth / Syslog / Web ---
    fun updateLogAuditInput(text: String) {
        _uiState.update { it.copy(logAuditInput = text) }
    }

    fun analyzeLogAudit() {
        val raw = _uiState.value.logAuditInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un journal auth.log, syslog ou access.log.") }
            return
        }
        val report = SyslogAndAuthLogAnomalyAuditor.analyzeLogs(raw)
        _uiState.update {
            it.copy(
                logAuditReport = report,
                statusBanner = "Triage logs : ${report.findings.size} anomalie(s), score ${report.score}/100."
            )
        }
    }

    fun loadLogAuditFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 512 * 1024) { content ->
            val report = SyslogAndAuthLogAnomalyAuditor.analyzeLogs(content)
            _uiState.update {
                it.copy(
                    logAuditInput = content,
                    logAuditReport = report,
                    statusBanner = "Logs importés : ${report.findings.size} anomalie(s) détectée(s)."
                )
            }
        }
    }

    // --- DEF-26 : Auditeur hors-ligne Reverse Proxy (NGINX / Apache / Caddy) ---
    fun updateReverseProxyConfigInput(text: String) {
        _uiState.update { it.copy(reverseProxyConfigInput = text) }
    }

    fun analyzeReverseProxyConfig() {
        val raw = _uiState.value.reverseProxyConfigInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un fichier nginx.conf, apache2.conf ou Caddyfile.") }
            return
        }
        val report = ReverseProxyConfigAuditor.analyzeConfig(raw)
        _uiState.update {
            it.copy(
                reverseProxyAuditReport = report,
                statusBanner = "Audit ${report.detectedServer} : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    fun loadReverseProxyConfigFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = ReverseProxyConfigAuditor.analyzeConfig(content)
            _uiState.update {
                it.copy(
                    reverseProxyConfigInput = content,
                    reverseProxyAuditReport = report,
                    statusBanner = "Config importée (${report.detectedServer}) : score ${report.score}/100."
                )
            }
        }
    }

    // --- DEF-27 : Auditeur hors-ligne SSH / WireGuard / OpenVPN ---
    fun updateSshVpnConfigInput(text: String) {
        _uiState.update { it.copy(sshVpnConfigInput = text) }
    }

    fun analyzeSshVpnConfig() {
        val raw = _uiState.value.sshVpnConfigInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un sshd_config, wg0.conf ou fichier .ovpn.") }
            return
        }
        val report = SshAndVpnConfigAuditor.analyzeConfig(raw)
        _uiState.update {
            it.copy(
                sshVpnAuditReport = report,
                statusBanner = "Audit ${report.detectedFormat} : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    fun loadSshVpnConfigFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = SshAndVpnConfigAuditor.analyzeConfig(content)
            _uiState.update {
                it.copy(
                    sshVpnConfigInput = content,
                    sshVpnAuditReport = report,
                    statusBanner = "Config importée (${report.detectedFormat}) : score ${report.score}/100."
                )
            }
        }
    }

    // --- DEF-28 : Auditeur hors-ligne Serveur DNS (BIND / Unbound / MikroTik) ---
    fun updateDnsServerConfigInput(text: String) {
        _uiState.update { it.copy(dnsServerConfigInput = text) }
    }

    fun analyzeDnsServerConfig() {
        val raw = _uiState.value.dnsServerConfigInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez named.conf, unbound.conf ou export /ip dns.") }
            return
        }
        val report = DnsServerPolicyAuditor.analyzeConfig(raw)
        _uiState.update {
            it.copy(
                dnsServerAuditReport = report,
                statusBanner = "Audit ${report.detectedServer} : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    fun loadDnsServerConfigFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = DnsServerPolicyAuditor.analyzeConfig(content)
            _uiState.update {
                it.copy(
                    dnsServerConfigInput = content,
                    dnsServerAuditReport = report,
                    statusBanner = "Config DNS importée (${report.detectedServer}) : score ${report.score}/100."
                )
            }
        }
    }

    // --- DEF-29 : Auditeur hors-ligne Pipelines CI/CD ---
    fun updateCiCdConfigInput(text: String) {
        _uiState.update { it.copy(ciCdConfigInput = text) }
    }

    fun analyzeCiCdConfig() {
        val raw = _uiState.value.ciCdConfigInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un workflow GitHub Actions, GitLab CI ou Jenkinsfile.") }
            return
        }
        val report = CiCdPipelinePolicyAuditor.analyzePipeline(raw)
        _uiState.update {
            it.copy(
                ciCdAuditReport = report,
                statusBanner = "Audit ${report.detectedPlatform} : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    fun loadCiCdConfigFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = CiCdPipelinePolicyAuditor.analyzePipeline(content)
            _uiState.update {
                it.copy(
                    ciCdConfigInput = content,
                    ciCdAuditReport = report,
                    statusBanner = "Pipeline importé (${report.detectedPlatform}) : score ${report.score}/100."
                )
            }
        }
    }

    // --- DEF-30 : Auditeur hors-ligne Active Directory & GPO ---
    fun updateAdGpoInput(text: String) {
        _uiState.update { it.copy(adGpoInput = text) }
    }

    fun analyzeAdGpo() {
        val raw = _uiState.value.adGpoInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un export secedit, GPO ou rapport PowerShell.") }
            return
        }
        val report = ActiveDirectoryGpoAuditor.analyzeExport(raw)
        _uiState.update {
            it.copy(
                adGpoAuditReport = report,
                statusBanner = "Audit AD / GPO : score ${report.score}/100 (${report.findings.size} écart(s))."
            )
        }
    }

    fun loadAdGpoFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = ActiveDirectoryGpoAuditor.analyzeExport(content)
            _uiState.update {
                it.copy(
                    adGpoInput = content,
                    adGpoAuditReport = report,
                    statusBanner = "Export AD / GPO importé : score ${report.score}/100."
                )
            }
        }
    }

    // --- DEF-31 : Revue statique SQL & Privilèges (SAST défensif) ---
    fun updateSqlCodeInput(text: String) {
        _uiState.update { it.copy(sqlCodeInput = text) }
    }

    fun analyzeSqlCode() {
        val raw = _uiState.value.sqlCodeInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un fichier .sql ou extrait de requête.") }
            return
        }
        val report = SqlCodePolicyAuditor.analyzeSnippet(raw)
        _uiState.update {
            it.copy(
                sqlCodeAuditReport = report,
                statusBanner = "Revue SQL : score ${report.score}/100 (${report.findings.size} risque(s))."
            )
        }
    }

    fun loadSqlCodeFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = SqlCodePolicyAuditor.analyzeSnippet(content)
            _uiState.update {
                it.copy(
                    sqlCodeInput = content,
                    sqlCodeAuditReport = report,
                    statusBanner = "Script SQL importé : score ${report.score}/100."
                )
            }
        }
    }

    // --- DEF-32 : Auditeur hors-ligne Config Web (php.ini / web.config / CSP) ---
    fun updateWebAppConfigInput(text: String) {
        _uiState.update { it.copy(webAppConfigInput = text) }
    }

    fun analyzeWebAppConfig() {
        val raw = _uiState.value.webAppConfigInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez php.ini, web.config, settings.py ou politique CSP.") }
            return
        }
        val report = WebAppConfigPolicyAuditor.analyzeConfig(raw)
        _uiState.update {
            it.copy(
                webAppConfigAuditReport = report,
                statusBanner = "Audit ${report.detectedStack} : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    fun loadWebAppConfigFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = WebAppConfigPolicyAuditor.analyzeConfig(content)
            _uiState.update {
                it.copy(
                    webAppConfigInput = content,
                    webAppConfigAuditReport = report,
                    statusBanner = "Config web importée (${report.detectedStack}) : score ${report.score}/100."
                )
            }
        }
    }

    // --- DEF-33 : Auditeur hors-ligne Scripts de Sauvegarde & Chiffrement BDD ---
    fun updateBackupScriptInput(text: String) {
        _uiState.update { it.copy(backupScriptInput = text) }
    }

    fun analyzeBackupScript() {
        val raw = _uiState.value.backupScriptInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un script de sauvegarde BDD (shell/cron).") }
            return
        }
        val report = BackupAndCryptoPolicyAuditor.analyzeScript(raw)
        _uiState.update {
            it.copy(
                backupCryptoAuditReport = report,
                statusBanner = "Audit sauvegardes : score ${report.score}/100 (${report.findings.size} écart(s))."
            )
        }
    }

    fun loadBackupScriptFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = BackupAndCryptoPolicyAuditor.analyzeScript(content)
            _uiState.update {
                it.copy(
                    backupScriptInput = content,
                    backupCryptoAuditReport = report,
                    statusBanner = "Script importé : score ${report.score}/100."
                )
            }
        }
    }

    // --- DEF-34..DEF-37 : Analyse statique SAST hors-ligne (IDOR, XSS, SSRF/Path, Shell/Deser) ---
    fun updateSastAccessControlInput(text: String) {
        _uiState.update { it.copy(sastBatchSeven = it.sastBatchSeven.copy(accessControlInput = text)) }
    }

    fun analyzeSastAccessControl() {
        val raw = _uiState.value.sastBatchSeven.accessControlInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un extrait de contrôleur / route API.") }
            return
        }
        val report = AccessControlSastAuditor.analyzeCode(raw)
        _uiState.update {
            it.copy(
                sastBatchSeven = it.sastBatchSeven.copy(accessControlReport = report),
                statusBanner = "SAST Accès / IDOR : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    fun loadSastAccessControlFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = AccessControlSastAuditor.analyzeCode(content)
            _uiState.update {
                it.copy(
                    sastBatchSeven = it.sastBatchSeven.copy(accessControlInput = content, accessControlReport = report),
                    statusBanner = "Code importé (SAST IDOR) : score ${report.score}/100."
                )
            }
        }
    }

    fun updateSastXssInput(text: String) {
        _uiState.update { it.copy(sastBatchSeven = it.sastBatchSeven.copy(xssCodeInput = text)) }
    }

    fun analyzeSastXss() {
        val raw = _uiState.value.sastBatchSeven.xssCodeInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un extrait JS/React/PHP/Template.") }
            return
        }
        val report = XssAndTemplateSastAuditor.analyzeCode(raw)
        _uiState.update {
            it.copy(
                sastBatchSeven = it.sastBatchSeven.copy(xssReport = report),
                statusBanner = "SAST Sorties / XSS : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    fun loadSastXssFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = XssAndTemplateSastAuditor.analyzeCode(content)
            _uiState.update {
                it.copy(
                    sastBatchSeven = it.sastBatchSeven.copy(xssCodeInput = content, xssReport = report),
                    statusBanner = "Code importé (SAST XSS) : score ${report.score}/100."
                )
            }
        }
    }

    fun updateSastPathSsrfInput(text: String) {
        _uiState.update { it.copy(sastBatchSeven = it.sastBatchSeven.copy(pathSsrfInput = text)) }
    }

    fun analyzeSastPathSsrf() {
        val raw = _uiState.value.sastBatchSeven.pathSsrfInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un extrait I/O fichier, fetch HTTP ou parseur XML.") }
            return
        }
        val report = PathAndSsrfSastAuditor.analyzeCode(raw)
        _uiState.update {
            it.copy(
                sastBatchSeven = it.sastBatchSeven.copy(pathSsrfReport = report),
                statusBanner = "SAST Path / SSRF / XML : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    fun loadSastPathSsrfFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = PathAndSsrfSastAuditor.analyzeCode(content)
            _uiState.update {
                it.copy(
                    sastBatchSeven = it.sastBatchSeven.copy(pathSsrfInput = content, pathSsrfReport = report),
                    statusBanner = "Code importé (SAST Path/SSRF) : score ${report.score}/100."
                )
            }
        }
    }

    fun updateSastCmdDeserInput(text: String) {
        _uiState.update { it.copy(sastBatchSeven = it.sastBatchSeven.copy(cmdDeserInput = text)) }
    }

    fun analyzeSastCmdDeser() {
        val raw = _uiState.value.sastBatchSeven.cmdDeserInput
        if (raw.isBlank()) {
            _uiState.update { it.copy(statusBanner = "Collez ou importez un extrait backend (exec, unserialize, pickle, yaml).") }
            return
        }
        val report = CommandAndDeserSastAuditor.analyzeCode(raw)
        _uiState.update {
            it.copy(
                sastBatchSeven = it.sastBatchSeven.copy(cmdDeserReport = report),
                statusBanner = "SAST Shell / Désér. : score ${report.score}/100 (${report.findings.size} alerte(s))."
            )
        }
    }

    fun loadSastCmdDeserFromUri(uri: Uri) {
        readSafTextFile(uri, maxChars = 256 * 1024) { content ->
            val report = CommandAndDeserSastAuditor.analyzeCode(content)
            _uiState.update {
                it.copy(
                    sastBatchSeven = it.sastBatchSeven.copy(cmdDeserInput = content, cmdDeserReport = report),
                    statusBanner = "Code importé (SAST Shell/Désér.) : score ${report.score}/100."
                )
            }
        }
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBanner = null) }
    }
}
