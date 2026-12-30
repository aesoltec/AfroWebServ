package com.aesoltec.afrowebserv.ui.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Https
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aesoltec.afrowebserv.data.security.assessment.CheckStatus
import com.aesoltec.afrowebserv.data.security.assessment.ChecklistDomain
import com.aesoltec.afrowebserv.data.security.assessment.FindingSeverity
import com.aesoltec.afrowebserv.data.security.assessment.PasswordRating
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityAssessmentScreen(
    onNavigateBack: () -> Unit,
    onExportCsv: (String, String) -> Unit = { _, _ -> },
    onExportTxt: (String, String) -> Unit = { _, _ -> },
    viewModel: SecurityAssessmentViewModel = viewModel(),
    modifier: Modifier = Modifier
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var activeTab by remember { mutableIntStateOf(0) }

    Scaffold(
        modifier = modifier.fillMaxSize().testTag("security_assessment_screen"),
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Audit Sécurité Défensif",
                            color = Color.White,
                            fontWeight = FontWeight.Bold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            "Évaluation autorisée · Non intrusif · Sans exploitation",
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
            PrimaryTabRow(
                selectedTabIndex = activeTab,
                containerColor = Color.White,
                contentColor = Color(0xFFB71C1C)
            ) {
                Tab(
                    selected = activeTab == 0,
                    onClick = { activeTab = 0 },
                    text = { Text("Exposition", maxLines = 1, fontSize = 12.sp) },
                    modifier = Modifier.testTag("sec_tab_exposure")
                )
                Tab(
                    selected = activeTab == 1,
                    onClick = { activeTab = 1 },
                    text = { Text("HTTP/TLS", maxLines = 1, fontSize = 12.sp) },
                    modifier = Modifier.testTag("sec_tab_headers")
                )
                Tab(
                    selected = activeTab == 2,
                    onClick = { activeTab = 2 },
                    text = { Text("Mots passe", maxLines = 1, fontSize = 12.sp) },
                    modifier = Modifier.testTag("sec_tab_passwords")
                )
                Tab(
                    selected = activeTab == 3,
                    onClick = { activeTab = 3 },
                    text = { Text("Conformité", maxLines = 1, fontSize = 12.sp) },
                    modifier = Modifier.testTag("sec_tab_compliance")
                )
            }

            // Authorized scope confirmation banner for active network checks
            if (activeTab == 0 || activeTab == 1) {
                Surface(
                    color = if (uiState.authorizedConfirmed) AfroSuccessContainer else Color(0xFFFFF3E0),
                    border = BorderStroke(
                        1.dp,
                        if (uiState.authorizedConfirmed) AfroSuccess.copy(alpha = 0.4f) else AfroOrange.copy(alpha = 0.5f)
                    ),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setAuthorizedConfirmed(!uiState.authorizedConfirmed) }
                            .padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = uiState.authorizedConfirmed,
                            onCheckedChange = { viewModel.setAuthorizedConfirmed(it) },
                            colors = CheckboxDefaults.colors(checkedColor = AfroGreenPrimary),
                            modifier = Modifier.testTag("sec_auth_checkbox")
                        )
                        Text(
                            text = "Je confirme être autorisé à auditer cette cible (usage défensif uniquement, contrôles non intrusifs).",
                            fontSize = 11.sp,
                            color = AfroTextInk,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            uiState.statusBanner?.let { msg ->
                Surface(
                    color = AfroInfoContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 4.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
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
                0 -> ExposureTab(
                    uiState = uiState,
                    onHostChange = { viewModel.updateTargetHost(it) },
                    onRunSingle = { viewModel.runExposureAssessment() },
                    onAnalyzeSnapshot = { viewModel.analyzeLastPortScanSnapshot() }
                )
                1 -> HttpHeadersTab(
                    uiState = uiState,
                    onUrlChange = { viewModel.updateTargetUrl(it) },
                    onRunAudit = { viewModel.runHttpSecurityAudit() }
                )
                2 -> PasswordTab(
                    uiState = uiState,
                    onPasswordChange = { viewModel.updatePasswordInput(it) },
                    onOptionsChange = { l, s -> viewModel.updateGeneratorOptions(l, s) },
                    onRegenerate = { viewModel.regeneratePassword() }
                )
                3 -> ComplianceTab(
                    uiState = uiState,
                    onUpdateMetadata = { s, a -> viewModel.updateMetadata(s, a) },
                    onUpdateStatus = { id, st -> viewModel.updateCheckStatus(id, st) },
                    onUpdateNote = { id, n -> viewModel.updateCheckNote(id, n) },
                    onReset = { viewModel.resetChecklist() },
                    onExportCsv = { onExportCsv(viewModel.buildComplianceCsv(), "audit-securite-conformite.csv") },
                    onExportTxt = { onExportTxt(viewModel.buildComplianceTextReport(), "rapport-audit-securite.txt") }
                )
            }
        }
    }
}

@Composable
private fun ExposureTab(
    uiState: SecurityAssessmentUiState,
    onHostChange: (String) -> Unit,
    onRunSingle: () -> Unit,
    onAnalyzeSnapshot: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Matrice d'exposition des services", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    Text(
                        "Vérifie 16 ports critiques (Telnet, FTP, SMB, RDP, API 8728, WinBox, BDD…) par simple connexion TCP limitée en débit, puis calcule le score de posture.",
                        fontSize = 12.sp,
                        color = AfroTextMuted
                    )
                    OutlinedTextField(
                        value = uiState.targetHost,
                        onValueChange = onHostChange,
                        label = { Text("IP ou nom d'hôte cible") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sec_exposure_host_input")
                    )
                    Button(
                        onClick = onRunSingle,
                        enabled = !uiState.isAssessingExposure && uiState.targetHost.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_sec_run_exposure")
                    ) {
                        if (uiState.isAssessingExposure) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("Évaluer la surface exposée")
                    }
                    if (uiState.hasLastPortScanSnapshot) {
                        OutlinedButton(
                            onClick = onAnalyzeSnapshot,
                            modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_sec_import_snapshot")
                        ) {
                            Text("Analyser le dernier scan de ports LAN")
                        }
                    }
                }
            }
        }

        uiState.exposureReport?.let { report ->
            if (report.error == null) {
                item {
                    val color = scoreColor(report.postureScore)
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.5.dp, color.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Score d'exposition : ${report.targetLabel}", fontWeight = FontWeight.Bold, color = AfroTextInk)
                                Text(
                                    "${report.analyzedHosts} hôte(s) · ${report.findings.size} service(s) ouvert(s) détecté(s)",
                                    fontSize = 12.sp,
                                    color = AfroTextMuted
                                )
                            }
                            Text(
                                "${report.postureScore}/100",
                                fontSize = 24.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = color
                            )
                        }
                    }
                }

                if (report.findings.isEmpty()) {
                    item {
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = AfroSuccessContainer)
                        ) {
                            Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AfroSuccess)
                                Spacer(Modifier.width(10.dp))
                                Text("Aucun des 16 ports surveillés n'est ouvert sur cette cible.", color = AfroTextInk, fontSize = 13.sp)
                            }
                        }
                    }
                } else {
                    items(report.findings, key = { "${it.host}:${it.port}" }) { f ->
                        Card(
                            shape = RoundedCornerShape(14.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, severityColor(f.severity).copy(alpha = 0.4f))
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        "${f.host}:${f.port} — ${f.service}",
                                        fontWeight = FontWeight.Bold,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 13.sp,
                                        color = AfroTextInk,
                                        modifier = Modifier.weight(1f)
                                    )
                                    SeverityBadge(f.severity)
                                }
                                if (f.isCleartext) {
                                    Text("⚠ Trafic en clair (non chiffré)", fontSize = 11.sp, color = AfroError, fontWeight = FontWeight.SemiBold)
                                }
                                Text(f.riskSummary, fontSize = 12.sp, color = AfroTextInk)
                                Text("Action : ${f.remediation}", fontSize = 12.sp, color = AfroGreenPrimary, fontWeight = FontWeight.Medium)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HttpHeadersTab(
    uiState: SecurityAssessmentUiState,
    onUrlChange: (String) -> Unit,
    onRunAudit: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Inspecteur En-têtes HTTP & TLS", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    Text(
                        "Analyse HSTS, CSP, X-Frame-Options, X-Content-Type-Options, Referrer-Policy, Permissions-Policy, fuite de version Server et validité TLS.",
                        fontSize = 12.sp,
                        color = AfroTextMuted
                    )
                    OutlinedTextField(
                        value = uiState.targetUrl,
                        onValueChange = onUrlChange,
                        label = { Text("URL cible (ex: https://portail.local)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sec_http_url_input")
                    )
                    Button(
                        onClick = onRunAudit,
                        enabled = !uiState.isAuditingHttp && uiState.targetUrl.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AfroInfo),
                        modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_sec_run_http")
                    ) {
                        if (uiState.isAuditingHttp) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Https, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("Inspecter les en-têtes & TLS")
                    }
                }
            }
        }

        uiState.httpReport?.let { report ->
            if (report.error == null) {
                item {
                    val color = scoreColor(report.score)
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.5.dp, color.copy(alpha = 0.5f))
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("HTTP ${report.statusCode} · ${report.targetUrl}", fontWeight = FontWeight.Bold, color = AfroTextInk, fontSize = 13.sp)
                                Text("Score sécurité : ${report.score}/100", fontSize = 12.sp, color = AfroTextMuted)
                            }
                            Surface(
                                color = color.copy(alpha = 0.14f),
                                shape = RoundedCornerShape(12.dp)
                            ) {
                                Text(
                                    report.grade,
                                    fontSize = 24.sp,
                                    fontWeight = FontWeight.ExtraBold,
                                    color = color,
                                    modifier = Modifier.padding(horizontal = 14.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                items(report.checks, key = { it.headerName }) { check ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(
                                    if (check.passed) Icons.Default.CheckCircle else Icons.Default.Warning,
                                    contentDescription = null,
                                    tint = if (check.passed) AfroSuccess else severityColor(check.severity),
                                    modifier = Modifier.size(18.dp)
                                )
                                Spacer(Modifier.width(8.dp))
                                Text(check.headerName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk, modifier = Modifier.weight(1f))
                                SeverityBadge(if (check.passed) FindingSeverity.INFO else check.severity)
                            }
                            Text("Valeur : ${check.value}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                            if (!check.passed) {
                                Text(check.recommendation, fontSize = 12.sp, color = AfroGreenPrimary)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun PasswordTab(
    uiState: SecurityAssessmentUiState,
    onPasswordChange: (String) -> Unit,
    onOptionsChange: (Int, Boolean) -> Unit,
    onRegenerate: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    var showPassword by remember { mutableStateOf(false) }
    val analysis = uiState.passwordAnalysis
    val ratingColor = when (analysis.rating) {
        PasswordRating.VERY_WEAK -> AfroError
        PasswordRating.WEAK -> Color(0xFFE65100)
        PasswordRating.FAIR -> AfroOrange
        PasswordRating.STRONG -> AfroSuccess
        PasswordRating.EXCELLENT -> AfroGreenPrimary
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Analyseur d'entropie (100% hors-ligne)", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    Text(
                        "Évalue la résistance mathématique d'un mot de passe sans aucun envoi réseau.",
                        fontSize = 12.sp,
                        color = AfroTextMuted
                    )
                    OutlinedTextField(
                        value = uiState.passwordInput,
                        onValueChange = onPasswordChange,
                        label = { Text("Mot de passe ou phrase secrète") },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(
                                    if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility,
                                    contentDescription = if (showPassword) "Masquer" else "Afficher"
                                )
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("sec_password_input")
                    )
                    LinearProgressIndicator(
                        progress = { analysis.score / 100f },
                        color = ratingColor,
                        modifier = Modifier.fillMaxWidth().height(8.dp)
                    )
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(analysis.rating.label, fontWeight = FontWeight.Bold, color = ratingColor)
                        Text(
                            "${String.format(Locale.ROOT, "%.1f", analysis.entropyBits)} bits · ${analysis.estimatedCrackTime}",
                            fontSize = 12.sp,
                            fontFamily = JetBrainsMonoFontFamily,
                            color = AfroTextInk
                        )
                    }
                    if (analysis.warnings.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            analysis.warnings.forEach { w ->
                                Text("• $w", fontSize = 12.sp, color = AfroError)
                            }
                        }
                    }
                    if (analysis.recommendations.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            analysis.recommendations.forEach { r ->
                                Text("✓ $r", fontSize = 12.sp, color = AfroGreenPrimary)
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Générateur sécurisé (SecureRandom)", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    Surface(
                        color = Color(0xFFF3F6F4),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, AfroOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            uiState.generatedPassword,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = AfroTextInk,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Longueur : ${uiState.genLength}", fontSize = 12.sp, color = AfroTextInk, modifier = Modifier.width(96.dp))
                        Slider(
                            value = uiState.genLength.toFloat(),
                            onValueChange = { onOptionsChange(it.toInt(), uiState.genSymbols) },
                            valueRange = 10f..32f,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text("Inclure des symboles spéciaux", modifier = Modifier.weight(1f), color = AfroTextInk, fontSize = 13.sp)
                        Switch(
                            checked = uiState.genSymbols,
                            onCheckedChange = { onOptionsChange(uiState.genLength, it) },
                            colors = SwitchDefaults.colors(checkedTrackColor = AfroGreenPrimary)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onRegenerate,
                            modifier = Modifier.weight(1f).height(48.dp)
                        ) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Générer")
                        }
                        Button(
                            onClick = { clipboard.setText(AnnotatedString(uiState.generatedPassword)) },
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("btn_copy_generated_pwd")
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Copier")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ComplianceTab(
    uiState: SecurityAssessmentUiState,
    onUpdateMetadata: (String, String) -> Unit,
    onUpdateStatus: (String, CheckStatus) -> Unit,
    onUpdateNote: (String, String) -> Unit,
    onReset: () -> Unit,
    onExportCsv: () -> Unit,
    onExportTxt: () -> Unit
) {
    var domainFilter by remember { mutableStateOf<ChecklistDomain?>(null) }
    val summary = uiState.scoreSummary
    val visibleItems = remember(uiState.checklist, domainFilter) {
        uiState.checklist.filter { domainFilter == null || it.domain == domainFilter }
    }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FactCheck, contentDescription = null, tint = scoreColor(summary.scorePercent))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Score de conformité : ${summary.scorePercent}/100", fontWeight = FontWeight.Bold, color = AfroTextInk)
                            Text(
                                "${summary.passedCount} OK · ${summary.failedCount} Non conforme · ${summary.pendingCount} À vérifier",
                                fontSize = 11.sp,
                                color = AfroTextMuted
                            )
                        }
                        TextButton(onClick = onReset) { Text("Reset") }
                    }
                    OutlinedTextField(
                        value = uiState.scopeLabel,
                        onValueChange = { onUpdateMetadata(it, uiState.auditorName) },
                        label = { Text("Périmètre autorisé (site / VLAN)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = uiState.auditorName,
                        onValueChange = { onUpdateMetadata(uiState.scopeLabel, it) },
                        label = { Text("Auditeur / Technicien") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onExportCsv,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            modifier = Modifier.weight(1f).height(48.dp).testTag("btn_export_compliance_csv")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Export CSV")
                        }
                        OutlinedButton(
                            onClick = onExportTxt,
                            modifier = Modifier.weight(1f).height(48.dp).testTag("btn_export_compliance_txt")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Rapport TXT")
                        }
                    }
                }
            }
        }

        item {
            LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                item {
                    FilterChip(
                        selected = domainFilter == null,
                        onClick = { domainFilter = null },
                        label = { Text("Tous") }
                    )
                }
                items(ChecklistDomain.entries) { d ->
                    FilterChip(
                        selected = domainFilter == d,
                        onClick = { domainFilter = if (domainFilter == d) null else d },
                        label = { Text(d.label) }
                    )
                }
            }
        }

        items(visibleItems, key = { it.id }) { item ->
            Card(
                shape = RoundedCornerShape(14.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            "${item.id} · ${item.title}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = AfroTextInk,
                            modifier = Modifier.weight(1f)
                        )
                        SeverityBadge(item.severity)
                    }
                    Text(item.description, fontSize = 12.sp, color = AfroTextMuted)
                    Text("Action : ${item.remediation}", fontSize = 11.sp, color = AfroGreenPrimary)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(CheckStatus.entries) { st ->
                            val selected = item.status == st
                            FilterChip(
                                selected = selected,
                                onClick = { onUpdateStatus(item.id, st) },
                                label = { Text(st.label, fontSize = 11.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = when (st) {
                                        CheckStatus.PASS -> AfroGreenContainer
                                        CheckStatus.FAIL -> AfroErrorContainer
                                        CheckStatus.PENDING -> AfroInfoContainer
                                        CheckStatus.NA -> Color(0xFFEEEEEE)
                                    }
                                )
                            )
                        }
                    }
                    OutlinedTextField(
                        value = item.note,
                        onValueChange = { onUpdateNote(item.id, it) },
                        label = { Text("Constat / note terrain (optionnel)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        }
    }
}

@Composable
private fun SeverityBadge(severity: FindingSeverity) {
    val c = severityColor(severity)
    Box(
        modifier = Modifier
            .background(c.copy(alpha = 0.14f), RoundedCornerShape(8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(severity.label, color = c, fontSize = 10.sp, fontWeight = FontWeight.Bold)
    }
}

private fun severityColor(severity: FindingSeverity): Color = when (severity) {
    FindingSeverity.CRITICAL -> Color(0xFFB71C1C)
    FindingSeverity.HIGH -> Color(0xFFE65100)
    FindingSeverity.MEDIUM -> AfroOrange
    FindingSeverity.LOW -> AfroInfo
    FindingSeverity.INFO -> AfroPurple
}

private fun scoreColor(score: Int): Color = when {
    score >= 80 -> AfroSuccess
    score >= 55 -> AfroOrange
    else -> AfroError
}
