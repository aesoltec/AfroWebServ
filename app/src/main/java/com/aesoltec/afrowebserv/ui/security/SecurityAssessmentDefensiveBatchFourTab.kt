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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cloud
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Inventory2
import androidx.compose.material.icons.filled.ViewInAr
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily

@Composable
internal fun DefensiveBatchFourTab(
    uiState: SecurityAssessmentUiState,
    onContainerChange: (String) -> Unit,
    onImportContainer: () -> Unit,
    onAnalyzeContainer: () -> Unit,
    onIamChange: (String) -> Unit,
    onImportIam: () -> Unit,
    onAnalyzeIam: () -> Unit,
    onSbomChange: (String) -> Unit,
    onImportSbom: () -> Unit,
    onAnalyzeSbom: () -> Unit,
    onLogChange: (String) -> Unit,
    onImportLog: () -> Unit,
    onAnalyzeLog: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("defensive_batch_four_tab")
    ) {
        // 1. DEF-22 : Audit Conteneurs & Kubernetes
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.ViewInAr, contentDescription = "Audit conteneurs et Kubernetes", tint = AfroInfo, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit Conteneurs & K8s", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("Dockerfile, docker-compose, Kubernetes YAML · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.containerManifestInput,
                        onValueChange = onContainerChange,
                        label = { Text("Coller Dockerfile, docker-compose.yml ou manifeste K8s", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def22_container_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportContainer,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def22_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer manifeste", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeContainer,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def22_analyze_btn")
                        ) {
                            Text("Analyser")
                        }
                    }

                    uiState.containerAuditReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.formatDetected} · ${rep.linesAnalyzed} ligne(s) · ${rep.findings.size} alerte(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Manifeste conforme aux règles de durcissement vérifiées.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, f.title, f.evidence, f.remediation)
                            }
                        }
                    }
                }
            }
        }

        // 2. DEF-23 : Audit Statique Politiques IAM Cloud JSON
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Cloud, contentDescription = "Audit IAM Cloud", tint = AfroGreenPrimary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit Politiques IAM Cloud", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("AWS / RBAC JSON · Moindre privilège, wildcards, MFA", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.iamPolicyInput,
                        onValueChange = onIamChange,
                        label = { Text("Coller un document JSON IAM (Statement, Action, Resource)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def23_iam_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportIam,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def23_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer politique IAM", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeIam,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroInfo),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def23_analyze_btn")
                        ) {
                            Text("Auditer")
                        }
                    }

                    uiState.iamAuditReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        if (rep.error != null) {
                            Surface(color = AfroErrorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(rep.error, fontSize = 12.sp, color = AfroError, modifier = Modifier.padding(10.dp))
                            }
                        } else {
                            BatchScoreHeader(
                                summary = "${rep.statementsCount} règle(s) Statement · ${rep.findings.size} alerte(s)",
                                score = rep.score
                            )
                            if (rep.findings.isEmpty()) {
                                CleanPolicyBanner("Politique IAM conforme au moindre privilège vérifié.")
                            } else {
                                rep.findings.forEach { f ->
                                    FindingRowCard(f.severity, f.title, f.location, f.remediation)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. DEF-24 : Audit Dépendances / SBOM & Versions EOL
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Inventory2, contentDescription = "Audit SBOM et dépendances", tint = AfroOrange, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit SBOM & Dépendances", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("package.json, requirements.txt, composer.json · EOL & dépôts HTTP", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.sbomDepsInput,
                        onValueChange = onSbomChange,
                        label = { Text("Coller liste de dépendances (ex: log4j-core==2.14.0, php: ^7.2)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("def24_sbom_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportSbom,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def24_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer dépendances", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeSbom,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroOrange),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def24_analyze_btn")
                        ) {
                            Text("Vérifier")
                        }
                    }

                    uiState.sbomAuditReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.dependenciesCount} dépendance(s) · ${rep.findings.size} alerte(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucune dépendance non épinglée ou EOL connue détectée.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, "${f.packageName} (${f.version})", f.issue, f.remediation)
                            }
                        }
                    }
                }
            }
        }

        // 4. DEF-25 : Triage Défensif de Journaux Auth / Syslog / Web
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Description, contentDescription = "Analyse journaux défensive", tint = Color(0xFF6A1B9A), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Triage Logs Auth / Syslog / Web", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("Blue-Team hors-ligne : échecs auth, root, sudo, sondes Web, top IP", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.logAuditInput,
                        onValueChange = onLogChange,
                        label = { Text("Coller extrait auth.log, syslog ou access.log", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def25_log_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportLog,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def25_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer logs", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeLog,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6A1B9A)),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def25_analyze_btn")
                        ) {
                            Text("Analyser")
                        }
                    }

                    uiState.logAuditReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.linesScanned} ligne(s) · ${rep.findings.size} anomalie(s)",
                            score = rep.score
                        )
                        if (rep.topSourceIps.isNotEmpty()) {
                            Surface(color = AfroInfoContainer.copy(alpha = 0.55f), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text("Top IP sources d'anomalies :", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AfroTextInk)
                                    Text(
                                        rep.topSourceIps.joinToString(" · ") { "${it.first} (${it.second})" },
                                        fontSize = 10.sp,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        color = AfroTextMuted
                                    )
                                }
                            }
                        }
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucune anomalie ou sonde suspecte détectée dans ces logs.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, "${f.title} (${f.occurrences}x)", f.ruleId, f.remediation)
                            }
                        }
                    }
                }
            }
        }
    }
}
