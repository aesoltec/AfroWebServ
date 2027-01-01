package com.aesoltec.afrowebserv.ui.security

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aesoltec.afrowebserv.data.security.assessment.FindingSeverity
import com.aesoltec.afrowebserv.data.security.assessment.GuardianFindingStatus
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityAssessmentScreen(
    onNavigateBack: () -> Unit,
    onExportCsv: (String, String) -> Unit = { _, _ -> },
    onExportTxt: (String, String) -> Unit = { _, _ -> },
    onExportJson: (String, String) -> Unit = { _, _ -> },
    viewModel: SecurityAssessmentViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val context = LocalContext.current
    var activeTab by remember { mutableIntStateOf(0) }

    val openSarifLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importSarifFromUri(uri)
    }

    val openRscLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadRscFromUri(uri)
    }

    val openPcapLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importPcapFromUri(uri)
    }

    val openHardeningLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadHardeningConfigFromUri(uri)
    }

    val openDbConfigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadDbConfigFromUri(uri)
    }

    val openOpenApiLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadOpenApiFromUri(uri)
    }

    val openPemLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadPemCertFromUri(uri)
    }

    val openSecretsLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadSecretsFileFromUri(uri)
    }

    val openFirewallLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadFirewallRulesFromUri(uri)
    }

    val openContainerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadContainerManifestFromUri(uri)
    }

    val openIamLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadIamPolicyFromUri(uri)
    }

    val openSbomLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadSbomDepsFromUri(uri)
    }

    val openLogLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadLogAuditFromUri(uri)
    }

    val openReverseProxyLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadReverseProxyConfigFromUri(uri)
    }

    val openSshVpnLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadSshVpnConfigFromUri(uri)
    }

    val openDnsServerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadDnsServerConfigFromUri(uri)
    }

    val openCiCdLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadCiCdConfigFromUri(uri)
    }

    val openAdGpoLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadAdGpoFromUri(uri)
    }

    val openSqlCodeLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadSqlCodeFromUri(uri)
    }

    val openWebAppConfigLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadWebAppConfigFromUri(uri)
    }

    val openBackupScriptLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadBackupScriptFromUri(uri)
    }

    val openSastAccessLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadSastAccessControlFromUri(uri)
    }

    val openSastXssLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadSastXssFromUri(uri)
    }

    val openSastPathSsrfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadSastPathSsrfFromUri(uri)
    }

    val openSastCmdDeserLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.loadSastCmdDeserFromUri(uri)
    }

    val savePcapLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/vnd.tcpdump.pcap")
    ) { uri: Uri? ->
        if (uri != null) viewModel.saveLastSocketPcapToUri(uri)
    }

    val savePdfLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/pdf")
    ) { uri: Uri? ->
        if (uri != null) viewModel.saveAuditPdfToUri(uri)
    }

    val tabTitles = listOf(
        "Score & Carte",
        "Périmètre & Worker",
        "MikroTik Guardian",
        "Exposition & Infra",
        "HTTP & Mots passe",
        "Sockets & PCAP",
        "Constats & Conformité",
        "Hygiène & Actifs",
        "BD, API & Auth",
        "DNS, TLS & Secrets",
        "Cloud, Logs & SBOM",
        "Proxy, VPN, DNS & CI",
        "AD, SQL, Web & Backup",
        "SAST IDOR, XSS & SSRF"
    )

    Scaffold(
        modifier = modifier.fillMaxSize().testTag("security_assessment_screen"),
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "SecOps & Audit Défensif",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Périmètre autorisé · Non intrusif · SARIF 2.1.0",
                            color = Color.White.copy(alpha = 0.85f),
                            fontSize = 11.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("sec_assess_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color(0xFFB71C1C))
            )
        }
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryScrollableTabRow(
                selectedTabIndex = activeTab,
                edgePadding = 8.dp,
                containerColor = Color.White,
                contentColor = Color(0xFFB71C1C)
            ) {
                tabTitles.forEachIndexed { idx, label ->
                    Tab(
                        selected = activeTab == idx,
                        onClick = { activeTab = idx },
                        text = { Text(label, maxLines = 1, fontSize = 12.sp) },
                        modifier = Modifier.testTag("sec_tab_$idx")
                    )
                }
            }

            // Explicit scope & authorization guard strip for active controls
            Surface(
                color = if (uiState.authorizedConfirmed) AfroSuccessContainer else Color(0xFFFFF3E0),
                border = BorderStroke(
                    1.dp,
                    if (uiState.authorizedConfirmed) AfroSuccess.copy(alpha = 0.4f) else AfroOrange.copy(alpha = 0.5f)
                ),
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 6.dp),
                shape = RoundedCornerShape(12.dp)
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { viewModel.setAuthorizedConfirmed(!uiState.authorizedConfirmed) }
                        .padding(horizontal = 8.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(
                        checked = uiState.authorizedConfirmed,
                        onCheckedChange = { viewModel.setAuthorizedConfirmed(it) },
                        colors = CheckboxDefaults.colors(checkedColor = AfroGreenPrimary),
                        modifier = Modifier.testTag("sec_auth_checkbox")
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Autorisation explicite requise (contrôles défensifs non intrusifs uniquement).",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Medium,
                            color = AfroTextInk
                        )
                        val activeScope = uiState.activeScopePolicy
                        Text(
                            text = if (activeScope != null) {
                                "Périmètre actif : ${activeScope.name}"
                            } else {
                                "Périmètre actif : LAN privé local (aucun scan Internet)"
                            },
                            fontSize = 10.sp,
                            color = AfroTextMuted
                        )
                    }
                    Icon(
                        Icons.Default.VerifiedUser,
                        contentDescription = null,
                        tint = if (uiState.authorizedConfirmed) AfroGreenPrimary else AfroOrange,
                        modifier = Modifier.size(18.dp)
                    )
                    Spacer(Modifier.width(6.dp))
                }
            }

            uiState.statusBanner?.let { msg ->
                Surface(
                    color = AfroInfoContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = AfroInfo, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text(msg, fontSize = 12.sp, color = AfroTextInk, modifier = Modifier.weight(1f))
                        TextButton(onClick = { viewModel.clearBanner() }) { Text("OK") }
                    }
                }
            }

            when (activeTab) {
                0 -> ScoreAndMapTab(
                    uiState = uiState,
                    onSaveSnapshot = { viewModel.saveCurrentPostureSnapshot() },
                    onDeleteSnapshot = { viewModel.deleteSnapshot(it) },
                    onAuditHost = { host ->
                        viewModel.jumpToAuditHost(host)
                        activeTab = 3
                    },
                    onRunSiteCorrelation = { viewModel.runSitePostureCorrelation() },
                    onExportPdf = { savePdfLauncher.launch("rapport-audit-afrowebserv.pdf") },
                    onSharePdf = {
                        viewModel.shareAuditPdf { intent ->
                            context.startActivity(Intent.createChooser(intent, "Partager rapport PDF"))
                        }
                    }
                )
                1 -> ScopeAndWorkerTab(
                    uiState = uiState,
                    onSelectScope = { viewModel.selectScope(it) },
                    onSaveScope = { n, org, cidr, dom, ports, app, priv ->
                        viewModel.saveScope(n, org, cidr, dom, ports, app, priv)
                    },
                    onDeleteScope = { viewModel.deleteScope(it) },
                    onScopeCheckTargetChange = { viewModel.updateScopeCheckTarget(it) },
                    onTestScopeValidation = { viewModel.testScopeValidation() },
                    onSaveWorker = { u, t, p -> viewModel.saveWorkerGateway(u, t, p) },
                    onTestWorkerHealth = { viewModel.testWorkerGatewayHealth() },
                    onSubmitWorkerJob = { viewModel.submitRemoteWorkerJob(it) },
                    onImportSarif = { openSarifLauncher.launch(arrayOf("application/json", "*/*")) }
                )
                2 -> GuardianTab(
                    uiState = uiState,
                    onSelectSite = { viewModel.selectGuardianSite(it) },
                    onSelectProfile = { viewModel.selectGuardianProfile(it) },
                    onRunLive = { viewModel.runGuardianLiveAudit() },
                    onRscTextChange = { viewModel.updateRscInputText(it) },
                    onImportRscFile = { openRscLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onRunRscAudit = { viewModel.runGuardianRscAudit() }
                )
                3 -> ExposureAndInfraTab(
                    uiState = uiState,
                    onHostChange = { viewModel.updateTargetHost(it) },
                    onRunExposure = { viewModel.runExposureAssessment() },
                    onAnalyzeSnapshot = { viewModel.analyzeLastPortScanSnapshot() },
                    onInfraOptionsChange = { p, d, s -> viewModel.updateInfraOptions(p, d, s) },
                    onRunInfraAudit = { viewModel.runInfraAndTlsAudit() }
                )
                4 -> HttpAndPasswordTab(
                    uiState = uiState,
                    onUrlChange = { viewModel.updateTargetUrl(it) },
                    onRunHttpAudit = { viewModel.runHttpSecurityAudit() },
                    onPasswordChange = { viewModel.updatePasswordInput(it) },
                    onGeneratorOptionsChange = { l, s -> viewModel.updateGeneratorOptions(l, s) },
                    onRegeneratePassword = { viewModel.regeneratePassword() }
                )
                5 -> SocketsAndPcapTab(
                    uiState = uiState,
                    onSocketFieldsChange = { h, p, pr, pay, hex -> viewModel.updateSocketFields(h, p, pr, pay, hex) },
                    onRunSocketExchange = { viewModel.runSocketExchange() },
                    onListenPortChange = { viewModel.updateTcpListenPort(it) },
                    onStartTcpListener = { viewModel.startSingleTcpListener() },
                    onInspectSocketAsPcap = { viewModel.inspectLastSocketAsPcap() },
                    onExportSocketPcap = { savePcapLauncher.launch("afrowebserv-diag.pcap") },
                    onImportPcapFile = { openPcapLauncher.launch(arrayOf("*/*")) },
                    onPcapFilterChange = { proto, query -> viewModel.updatePcapFilters(proto, query) },
                    onExportPcapCsv = { onExportCsv(viewModel.buildPcapCsvExport(), "paquets-pcap.csv") }
                )
                6 -> FindingsAndComplianceTab(
                    uiState = uiState,
                    onUpdateFindingState = { id, st -> viewModel.updateFindingWorkflow(id, st) },
                    onDeleteFinding = { viewModel.deleteFinding(it) },
                    onClearFindings = { viewModel.clearAllFindings() },
                    onExportSarif = { onExportJson(viewModel.buildFindingsSarif(), "afrowebserv-audit.sarif.json") },
                    onExportMarkdown = { onExportTxt(viewModel.buildMarkdownAuditReport(), "rapport-audit-securite.md") },
                    onExportFindingsCsv = { onExportCsv(viewModel.buildFindingsCsv(), "constats-securite.csv") },
                    onExportPdf = { savePdfLauncher.launch("rapport-audit-afrowebserv.pdf") },
                    onSharePdf = {
                        viewModel.shareAuditPdf { intent ->
                            context.startActivity(Intent.createChooser(intent, "Partager rapport PDF"))
                        }
                    },
                    onUpdateMetadata = { s, a -> viewModel.updateMetadata(s, a) },
                    onUpdateCheckStatus = { id, st -> viewModel.updateCheckStatus(id, st) },
                    onUpdateCheckNote = { id, n -> viewModel.updateCheckNote(id, n) },
                    onResetChecklist = { viewModel.resetChecklist() },
                    onExportComplianceCsv = { onExportCsv(viewModel.buildComplianceCsv(), "conformite-securite.csv") },
                    onExportComplianceTxt = { onExportTxt(viewModel.buildComplianceTextReport(), "conformite-securite.txt") }
                )
                7 -> DefensiveBatchOneTab(
                    uiState = uiState,
                    onPassiveDomainChange = { viewModel.updatePassiveDomainInput(it) },
                    onRunPassiveDnsRecon = { viewModel.runPassiveDnsRecon() },
                    onHygieneUrlChange = { viewModel.updateHygieneUrlInput(it) },
                    onRunHygieneAudit = { viewModel.runWebSurfaceHygieneAudit() },
                    onHardeningInputChange = { viewModel.updateHardeningConfigInput(it) },
                    onImportHardeningFile = { openHardeningLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeHardening = { viewModel.analyzeHardeningConfig() },
                    onHashInputChange = { viewModel.updateHashAuditInput(it) },
                    onInspectHash = { viewModel.inspectHashFormat() }
                )
                8 -> DefensiveBatchTwoTab(
                    uiState = uiState,
                    onDbConfigChange = { viewModel.updateDbConfigInput(it) },
                    onImportDbConfig = { openDbConfigLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeDbConfig = { viewModel.analyzeDbConfig() },
                    onOpenApiChange = { viewModel.updateOpenApiInput(it) },
                    onImportOpenApi = { openOpenApiLauncher.launch(arrayOf("application/json", "*/*")) },
                    onAnalyzeOpenApi = { viewModel.analyzeOpenApiSpec() },
                    onWifiLanChange = { viewModel.updateWifiLanPolicyInput(it) },
                    onAnalyzeWifiLan = { viewModel.analyzeWifiLanPolicy() },
                    onAuthPolicyChange = { viewModel.updateAuthPolicyInput(it) },
                    onAnalyzeAuthPolicy = { viewModel.analyzeAuthPolicy() }
                )
                9 -> DefensiveBatchThreeTab(
                    uiState = uiState,
                    onDnsEmailChange = { d, k -> viewModel.updateDnsEmailInputs(d, k) },
                    onRunDnsEmailAudit = { viewModel.runDnsEmailAudit() },
                    onPemCertChange = { viewModel.updatePemCertInput(it) },
                    onImportPemCert = { openPemLauncher.launch(arrayOf("text/plain", "application/x-pem-file", "*/*")) },
                    onAnalyzePemCert = { viewModel.analyzePemCertificate() },
                    onSecretInputChange = { viewModel.updateSecretScanInput(it) },
                    onImportSecretFile = { openSecretsLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onRunSecretScan = { viewModel.runSecretLeakScan() },
                    onFirewallInputChange = { viewModel.updateFirewallRulesInput(it) },
                    onImportFirewallFile = { openFirewallLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeFirewall = { viewModel.analyzeFirewallRules() }
                )
                10 -> DefensiveBatchFourTab(
                    uiState = uiState,
                    onContainerChange = { viewModel.updateContainerManifestInput(it) },
                    onImportContainer = { openContainerLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeContainer = { viewModel.analyzeContainerManifest() },
                    onIamChange = { viewModel.updateIamPolicyInput(it) },
                    onImportIam = { openIamLauncher.launch(arrayOf("application/json", "*/*")) },
                    onAnalyzeIam = { viewModel.analyzeIamPolicy() },
                    onSbomChange = { viewModel.updateSbomDepsInput(it) },
                    onImportSbom = { openSbomLauncher.launch(arrayOf("text/plain", "application/json", "*/*")) },
                    onAnalyzeSbom = { viewModel.analyzeSbomDeps() },
                    onLogChange = { viewModel.updateLogAuditInput(it) },
                    onImportLog = { openLogLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeLog = { viewModel.analyzeLogAudit() }
                )
                11 -> DefensiveBatchFiveTab(
                    uiState = uiState,
                    onReverseProxyChange = { viewModel.updateReverseProxyConfigInput(it) },
                    onImportReverseProxy = { openReverseProxyLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeReverseProxy = { viewModel.analyzeReverseProxyConfig() },
                    onSshVpnChange = { viewModel.updateSshVpnConfigInput(it) },
                    onImportSshVpn = { openSshVpnLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeSshVpn = { viewModel.analyzeSshVpnConfig() },
                    onDnsServerChange = { viewModel.updateDnsServerConfigInput(it) },
                    onImportDnsServer = { openDnsServerLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeDnsServer = { viewModel.analyzeDnsServerConfig() },
                    onCiCdChange = { viewModel.updateCiCdConfigInput(it) },
                    onImportCiCd = { openCiCdLauncher.launch(arrayOf("text/plain", "application/x-yaml", "*/*")) },
                    onAnalyzeCiCd = { viewModel.analyzeCiCdConfig() }
                )
                12 -> DefensiveBatchSixTab(
                    uiState = uiState,
                    onAdGpoChange = { viewModel.updateAdGpoInput(it) },
                    onImportAdGpo = { openAdGpoLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeAdGpo = { viewModel.analyzeAdGpo() },
                    onSqlCodeChange = { viewModel.updateSqlCodeInput(it) },
                    onImportSqlCode = { openSqlCodeLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeSqlCode = { viewModel.analyzeSqlCode() },
                    onWebAppConfigChange = { viewModel.updateWebAppConfigInput(it) },
                    onImportWebAppConfig = { openWebAppConfigLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeWebAppConfig = { viewModel.analyzeWebAppConfig() },
                    onBackupScriptChange = { viewModel.updateBackupScriptInput(it) },
                    onImportBackupScript = { openBackupScriptLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeBackupScript = { viewModel.analyzeBackupScript() }
                )
                13 -> DefensiveBatchSevenTab(
                    state = uiState.sastBatchSeven,
                    onAccessControlChange = { viewModel.updateSastAccessControlInput(it) },
                    onImportAccessControl = { openSastAccessLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeAccessControl = { viewModel.analyzeSastAccessControl() },
                    onXssCodeChange = { viewModel.updateSastXssInput(it) },
                    onImportXssCode = { openSastXssLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeXssCode = { viewModel.analyzeSastXss() },
                    onPathSsrfChange = { viewModel.updateSastPathSsrfInput(it) },
                    onImportPathSsrf = { openSastPathSsrfLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzePathSsrf = { viewModel.analyzeSastPathSsrf() },
                    onCmdDeserChange = { viewModel.updateSastCmdDeserInput(it) },
                    onImportCmdDeser = { openSastCmdDeserLauncher.launch(arrayOf("text/plain", "*/*")) },
                    onAnalyzeCmdDeser = { viewModel.analyzeSastCmdDeser() }
                )
            }
        }
    }
}

@Composable
internal fun SeverityBadge(severity: FindingSeverity) {
    val c = severityColor(severity)
    Box(
        modifier = Modifier
            .background(c.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(severity.label, color = c, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

@Composable
internal fun GuardianStatusBadge(status: GuardianFindingStatus) {
    val color = when (status) {
        GuardianFindingStatus.PASS -> AfroSuccess
        GuardianFindingStatus.MISCONFIGURATION -> AfroError
        GuardianFindingStatus.RISK -> AfroOrange
        GuardianFindingStatus.OBSERVATION -> AfroInfo
    }
    Box(
        modifier = Modifier
            .background(color.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(status.label, color = color, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

internal fun severityColor(severity: FindingSeverity): Color = when (severity) {
    FindingSeverity.CRITICAL -> Color(0xFFB71C1C)
    FindingSeverity.HIGH -> Color(0xFFE65100)
    FindingSeverity.MEDIUM -> AfroOrange
    FindingSeverity.LOW -> AfroInfo
    FindingSeverity.INFO -> AfroPurple
}

internal fun severityFromString(raw: String): FindingSeverity =
    FindingSeverity.entries.firstOrNull { it.name == raw } ?: FindingSeverity.INFO

internal fun scoreColor(score: Int): Color = when {
    score >= 80 -> AfroSuccess
    score >= 55 -> AfroOrange
    else -> AfroError
}
