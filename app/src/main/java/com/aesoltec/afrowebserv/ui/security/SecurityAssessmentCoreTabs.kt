package com.aesoltec.afrowebserv.ui.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FactCheck
import androidx.compose.material.icons.filled.Https
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.security.assessment.CheckStatus
import com.aesoltec.afrowebserv.data.security.assessment.ChecklistDomain
import com.aesoltec.afrowebserv.data.security.assessment.FindingSeverity
import com.aesoltec.afrowebserv.data.security.assessment.PasswordRating
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

@Composable
internal fun ExposureAndInfraTab(
    uiState: SecurityAssessmentUiState,
    onHostChange: (String) -> Unit,
    onRunExposure: () -> Unit,
    onAnalyzeSnapshot: () -> Unit,
    onInfraOptionsChange: (String, Boolean, Boolean) -> Unit,
    onRunInfraAudit: () -> Unit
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
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Exposition TCP & Audit Infrastructure (DNS / SNMP / TLS)", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    OutlinedTextField(
                        value = uiState.targetHost,
                        onValueChange = onHostChange,
                        label = { Text("IP ou nom d'hôte cible (validé par le périmètre)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sec_exposure_host_input")
                    )
                    Button(
                        onClick = onRunExposure,
                        enabled = !uiState.isAssessingExposure && uiState.targetHost.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_sec_run_exposure")
                    ) {
                        if (uiState.isAssessingExposure) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                        Spacer(Modifier.width(8.dp))
                        Text("Évaluer la surface TCP (16 ports critiques)")
                    }
                    if (uiState.hasLastPortScanSnapshot) {
                        OutlinedButton(
                            onClick = onAnalyzeSnapshot,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_sec_import_snapshot")
                        ) {
                            Text("Analyser le dernier scan de ports LAN")
                        }
                    }

                    HorizontalDivider()
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = uiState.tlsPortInput,
                            onValueChange = { onInfraOptionsChange(it, uiState.checkDnsRecursion, uiState.checkSnmpDefaults) },
                            label = { Text("Port TLS", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.width(105.dp)
                        )
                        Column(modifier = Modifier.weight(1f)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("Récursion DNS (53)", fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = uiState.checkDnsRecursion,
                                    onCheckedChange = { onInfraOptionsChange(uiState.tlsPortInput, it, uiState.checkSnmpDefaults) }
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("SNMP défaut (161)", fontSize = 11.sp, modifier = Modifier.weight(1f))
                                Switch(
                                    checked = uiState.checkSnmpDefaults,
                                    onCheckedChange = { onInfraOptionsChange(uiState.tlsPortInput, uiState.checkDnsRecursion, it) }
                                )
                            }
                        }
                    }
                    Button(
                        onClick = onRunInfraAudit,
                        enabled = !uiState.isAuditingInfra && uiState.targetHost.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AfroInfo),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_sec_run_infra")
                    ) {
                        if (uiState.isAuditingInfra) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Auditer TLS / DNS / SNMP (lecture seule)")
                    }
                }
            }
        }

        uiState.exposureReport?.takeIf { it.error == null }?.let { report ->
            item {
                val c = scoreColor(report.postureScore)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.5.dp, c.copy(alpha = 0.5f))
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Surface TCP : ${report.targetLabel}", fontWeight = FontWeight.Bold, color = AfroTextInk)
                            Text("${report.analyzedHosts} hôte(s) · ${report.findings.size} port(s) surveillé(s)", fontSize = 11.sp, color = AfroTextMuted)
                        }
                        Text("${report.postureScore}/100", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = c)
                    }
                }
            }
            if (report.findings.isEmpty()) {
                item {
                    Surface(color = AfroSuccessContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                        Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AfroSuccess)
                            Spacer(Modifier.width(8.dp))
                            Text("Aucun des ports critiques surveillés n'est ouvert.", fontSize = 12.sp, color = AfroTextInk)
                        }
                    }
                }
            } else {
                items(report.findings, key = { "exp_${it.host}_${it.port}" }) { f ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, severityColor(f.severity).copy(alpha = 0.4f))
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${f.host}:${f.port} — ${f.service}", fontWeight = FontWeight.Bold, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, modifier = Modifier.weight(1f))
                                SeverityBadge(f.severity)
                            }
                            Text(f.riskSummary, fontSize = 12.sp, color = AfroTextInk)
                            Text("Action : ${f.remediation}", fontSize = 11.sp, color = AfroGreenPrimary)
                        }
                    }
                }
            }
        }

        uiState.infraReport?.takeIf { it.error == null }?.let { infra ->
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.5.dp, scoreColor(infra.score).copy(alpha = 0.5f))
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Infrastructure DNS/SNMP/TLS : ${infra.targetHost}", fontWeight = FontWeight.Bold, color = AfroTextInk)
                            Text("Règle : ${infra.scopeMatchedRule}", fontSize = 11.sp, color = AfroTextMuted)
                        }
                        Text("${infra.score}/100", fontSize = 20.sp, fontWeight = FontWeight.ExtraBold, color = scoreColor(infra.score))
                    }
                }
            }
            items(infra.findings, key = { "infra_${it.id}" }) { f ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("[${f.category}] ${f.title}", fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            GuardianStatusBadge(f.status)
                        }
                        Text(f.evidence, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                        Text("Action : ${f.remediation}", fontSize = 11.sp, color = AfroGreenPrimary)
                    }
                }
            }
        }
    }
}

@Composable
internal fun HttpAndPasswordTab(
    uiState: SecurityAssessmentUiState,
    onUrlChange: (String) -> Unit,
    onRunHttpAudit: () -> Unit,
    onPasswordChange: (String) -> Unit,
    onGeneratorOptionsChange: (Int, Boolean) -> Unit,
    onRegeneratePassword: () -> Unit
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
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Inspecteur En-têtes HTTP & TLS", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    OutlinedTextField(
                        value = uiState.targetUrl,
                        onValueChange = onUrlChange,
                        label = { Text("URL cible (ex: https://portail.local)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sec_http_url_input")
                    )
                    Button(
                        onClick = onRunHttpAudit,
                        enabled = !uiState.isAuditingHttp && uiState.targetUrl.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AfroInfo),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_sec_run_http")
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

        uiState.httpReport?.takeIf { it.error == null }?.let { report ->
            item {
                val color = scoreColor(report.score)
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.5.dp, color.copy(alpha = 0.5f))
                ) {
                    Row(modifier = Modifier.fillMaxWidth().padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("HTTP ${report.statusCode} · ${report.targetUrl}", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            Text("Score sécurité : ${report.score}/100", fontSize = 12.sp, color = AfroTextMuted)
                        }
                        Surface(color = color.copy(alpha = 0.14f), shape = RoundedCornerShape(12.dp)) {
                            Text(report.grade, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = color, modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp))
                        }
                    }
                }
            }
            items(report.checks, key = { "http_${it.headerName}" }) { check ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, AfroOutline)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                if (check.passed) Icons.Default.CheckCircle else Icons.Default.Warning,
                                contentDescription = null,
                                tint = if (check.passed) AfroSuccess else severityColor(check.severity),
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(check.headerName, fontWeight = FontWeight.Bold, fontSize = 12.sp, modifier = Modifier.weight(1f))
                            SeverityBadge(if (check.passed) FindingSeverity.INFO else check.severity)
                        }
                        Text("Valeur : ${check.value}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                        if (!check.passed) Text(check.recommendation, fontSize = 11.sp, color = AfroGreenPrimary)
                    }
                }
            }
        }

        // Offline password analyzer & generator
        item {
            Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, AfroOutline)) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Analyseur d'entropie & Générateur (Hors-ligne)", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    OutlinedTextField(
                        value = uiState.passwordInput,
                        onValueChange = onPasswordChange,
                        label = { Text("Tester un mot de passe", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                        trailingIcon = {
                            IconButton(onClick = { showPassword = !showPassword }) {
                                Icon(if (showPassword) Icons.Default.VisibilityOff else Icons.Default.Visibility, contentDescription = "Afficher ou masquer")
                            }
                        },
                        modifier = Modifier.fillMaxWidth().testTag("sec_password_input")
                    )
                    LinearProgressIndicator(progress = { analysis.score / 100f }, color = ratingColor, modifier = Modifier.fillMaxWidth().height(8.dp))
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(analysis.rating.label, fontWeight = FontWeight.Bold, color = ratingColor, fontSize = 12.sp)
                        Text("${String.format(Locale.ROOT, "%.1f", analysis.entropyBits)} bits · ${analysis.estimatedCrackTime}", fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily)
                    }
                    analysis.warnings.forEach { Text("• $it", fontSize = 11.sp, color = AfroError) }

                    HorizontalDivider()
                    Surface(color = Color(0xFFF3F6F4), shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, AfroOutline), modifier = Modifier.fillMaxWidth()) {
                        Text(uiState.generatedPassword, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, modifier = Modifier.padding(10.dp))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Longueur ${uiState.genLength}", fontSize = 12.sp, modifier = Modifier.width(88.dp))
                        Slider(value = uiState.genLength.toFloat(), onValueChange = { onGeneratorOptionsChange(it.toInt(), uiState.genSymbols) }, valueRange = 10f..32f, modifier = Modifier.weight(1f))
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text("Symboles spéciaux", fontSize = 12.sp, modifier = Modifier.weight(1f))
                        Switch(checked = uiState.genSymbols, onCheckedChange = { onGeneratorOptionsChange(uiState.genLength, it) }, colors = SwitchDefaults.colors(checkedTrackColor = AfroGreenPrimary))
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(onClick = onRegeneratePassword, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Générer")
                        }
                        Button(onClick = { clipboard.setText(AnnotatedString(uiState.generatedPassword)) }, colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary), modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_copy_generated_pwd")) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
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
internal fun FindingsAndComplianceTab(
    uiState: SecurityAssessmentUiState,
    onUpdateFindingState: (Long, FindingWorkflowState) -> Unit,
    onDeleteFinding: (Long) -> Unit,
    onClearFindings: () -> Unit,
    onExportSarif: () -> Unit,
    onExportMarkdown: () -> Unit,
    onExportFindingsCsv: () -> Unit,
    onExportPdf: () -> Unit,
    onSharePdf: () -> Unit,
    onUpdateMetadata: (String, String) -> Unit,
    onUpdateCheckStatus: (String, CheckStatus) -> Unit,
    onUpdateCheckNote: (String, String) -> Unit,
    onResetChecklist: () -> Unit,
    onExportComplianceCsv: () -> Unit,
    onExportComplianceTxt: () -> Unit
) {
    var showChecklist by remember { mutableStateOf(false) }
    var stateFilter by remember { mutableStateOf<String?>(null) }
    var domainFilter by remember { mutableStateOf<ChecklistDomain?>(null) }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FilterChip(
                    selected = !showChecklist,
                    onClick = { showChecklist = false },
                    label = { Text("Constats (${uiState.findings.size})") },
                    modifier = Modifier.testTag("chip_view_findings")
                )
                FilterChip(
                    selected = showChecklist,
                    onClick = { showChecklist = true },
                    label = { Text("Checklist (${uiState.scoreSummary.scorePercent}%)") },
                    modifier = Modifier.testTag("chip_view_checklist")
                )
            }
        }

        if (!showChecklist) {
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, AfroOutline)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("Registre unifié & Exports (secrets expurgés)", fontWeight = FontWeight.Bold, color = AfroTextInk, modifier = Modifier.weight(1f))
                            if (uiState.findings.isNotEmpty()) {
                                TextButton(onClick = onClearFindings) { Text("Vider") }
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = onExportSarif, colors = ButtonDefaults.buttonColors(containerColor = AfroInfo), modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_export_sarif")) {
                                Text("SARIF", fontSize = 11.sp)
                            }
                            Button(onClick = onExportMarkdown, colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary), modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_export_markdown")) {
                                Text("Markdown", fontSize = 11.sp)
                            }
                            OutlinedButton(onClick = onExportFindingsCsv, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_export_findings_csv")) {
                                Text("CSV", fontSize = 11.sp)
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Button(onClick = onExportPdf, colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)), modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_export_audit_pdf")) {
                                Text("Enregistrer PDF A4", fontSize = 11.sp)
                            }
                            OutlinedButton(onClick = onSharePdf, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_share_audit_pdf")) {
                                Text("Partager PDF", fontSize = 11.sp)
                            }
                        }
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item { FilterChip(selected = stateFilter == null, onClick = { stateFilter = null }, label = { Text("Tous") }) }
                            items(FindingWorkflowState.entries) { wf ->
                                FilterChip(selected = stateFilter == wf.code, onClick = { stateFilter = if (stateFilter == wf.code) null else wf.code }, label = { Text(wf.label, fontSize = 11.sp) })
                            }
                        }
                    }
                }
            }

            val visibleFindings = uiState.findings.filter { stateFilter == null || it.workflowState == stateFilter }
            if (visibleFindings.isEmpty()) {
                item {
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White)) {
                        Text(
                            "Aucun constat dans ce filtre. Lancez un audit Guardian, Exposition, Infra/TLS ou importez un rapport SARIF.",
                            fontSize = 12.sp,
                            color = AfroTextMuted,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(visibleFindings, key = { it.id }) { f ->
                    Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, AfroOutline)) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${f.ruleId} · ${f.title}", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                                SeverityBadge(severityFromString(f.severity))
                                IconButton(onClick = { onDeleteFinding(f.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Supprimer constat", tint = AfroTextMuted, modifier = Modifier.size(18.dp))
                                }
                            }
                            Text("${f.target} · ${f.sourceEngine} ${if (f.cweId.isNotBlank()) "· ${f.cweId}" else ""}", fontSize = 11.sp, color = AfroInfo)
                            Text("Preuve : ${f.evidence}", fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily, color = AfroTextMuted)
                            Text("Action : ${f.remediation}", fontSize = 11.sp, color = AfroGreenPrimary)
                            LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                items(FindingWorkflowState.entries) { wf ->
                                    FilterChip(
                                        selected = f.workflowState == wf.code,
                                        onClick = { onUpdateFindingState(f.id, wf) },
                                        label = { Text(wf.label, fontSize = 10.sp) }
                                    )
                                }
                            }
                        }
                    }
                }
            }
        } else {
            val summary = uiState.scoreSummary
            item {
                Card(shape = RoundedCornerShape(16.dp), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, AfroOutline)) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.FactCheck, contentDescription = null, tint = scoreColor(summary.scorePercent))
                            Spacer(Modifier.width(8.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Score conformité : ${summary.scorePercent}/100", fontWeight = FontWeight.Bold)
                                Text("${summary.passedCount} OK · ${summary.failedCount} Non conforme · ${summary.pendingCount} À vérifier", fontSize = 11.sp, color = AfroTextMuted)
                            }
                            TextButton(onClick = onResetChecklist) { Text("Reset") }
                        }
                        OutlinedTextField(value = uiState.scopeLabel, onValueChange = { onUpdateMetadata(it, uiState.auditorName) }, label = { Text("Site / VLAN", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        OutlinedTextField(value = uiState.auditorName, onValueChange = { onUpdateMetadata(uiState.scopeLabel, it) }, label = { Text("Auditeur", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Button(onClick = onExportComplianceCsv, colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary), modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_export_compliance_csv")) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Export CSV")
                            }
                            OutlinedButton(onClick = onExportComplianceTxt, modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_export_compliance_txt")) {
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
                    item { FilterChip(selected = domainFilter == null, onClick = { domainFilter = null }, label = { Text("Tous") }) }
                    items(ChecklistDomain.entries) { d ->
                        FilterChip(selected = domainFilter == d, onClick = { domainFilter = if (domainFilter == d) null else d }, label = { Text(d.label) })
                    }
                }
            }
            val visibleItems = uiState.checklist.filter { domainFilter == null || it.domain == domainFilter }
            items(visibleItems, key = { it.id }) { item ->
                Card(shape = RoundedCornerShape(14.dp), colors = CardDefaults.cardColors(containerColor = Color.White), border = BorderStroke(1.dp, AfroOutline)) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text("${item.id} · ${item.title}", fontWeight = FontWeight.Bold, fontSize = 13.sp, modifier = Modifier.weight(1f))
                            SeverityBadge(item.severity)
                        }
                        Text(item.description, fontSize = 12.sp, color = AfroTextMuted)
                        Text("Action : ${item.remediation}", fontSize = 11.sp, color = AfroGreenPrimary)
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(CheckStatus.entries) { st ->
                                FilterChip(
                                    selected = item.status == st,
                                    onClick = { onUpdateCheckStatus(item.id, st) },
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
                        OutlinedTextField(value = item.note, onValueChange = { onUpdateCheckNote(item.id, it) }, label = { Text("Note terrain", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                }
            }
        }
    }
}
