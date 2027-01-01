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
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Api
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.WifiLock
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
import com.aesoltec.afrowebserv.data.security.assessment.FindingSeverity
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily

@Composable
internal fun DefensiveBatchTwoTab(
    uiState: SecurityAssessmentUiState,
    onDbConfigChange: (String) -> Unit,
    onImportDbConfig: () -> Unit,
    onAnalyzeDbConfig: () -> Unit,
    onOpenApiChange: (String) -> Unit,
    onImportOpenApi: () -> Unit,
    onAnalyzeOpenApi: () -> Unit,
    onWifiLanChange: (String) -> Unit,
    onAnalyzeWifiLan: () -> Unit,
    onAuthPolicyChange: (String) -> Unit,
    onAnalyzeAuthPolicy: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("defensive_batch_two_tab")
    ) {
        // 1. DEF-14 : Audit Exposition & Durcissement Bases de Données
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Storage, contentDescription = "Audit bases de données", tint = AfroInfo, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit Durcissement BD (SQL/NoSQL)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("PostgreSQL, MySQL, MongoDB, Redis, MSSQL & URI · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.dbConfigInput,
                        onValueChange = onDbConfigChange,
                        label = { Text("Coller pg_hba.conf, my.cnf, mongod.conf, redis.conf ou URI", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def14_db_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportDbConfig,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def14_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer config BD", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeDbConfig,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def14_analyze_btn")
                        ) {
                            Icon(Icons.Default.Security, contentDescription = "Analyser BD", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Analyser")
                        }
                    }

                    uiState.dbPolicyReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.detectedEngines.joinToString(", ")} · ${rep.findings.size} alerte(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucune faiblesse d'exposition détectée dans cet extrait BD.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, f.title, f.evidence, f.remediation)
                            }
                        }
                    }
                }
            }
        }

        // 2. DEF-15 : Audit Statique OpenAPI / Swagger JSON
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Api, contentDescription = "Audit OpenAPI", tint = AfroGreenPrimary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit Statique OpenAPI / Swagger", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("OWASP API Top 10 (2023) · Auth, HTTP, secrets URL, 429", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.openApiInput,
                        onValueChange = onOpenApiChange,
                        label = { Text("Coller un document OpenAPI 3 / Swagger 2 (JSON)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def15_openapi_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportOpenApi,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def15_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer OpenAPI JSON", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeOpenApi,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroInfo),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def15_analyze_btn")
                        ) {
                            Text("Auditer JSON")
                        }
                    }

                    uiState.apiPolicyReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        if (rep.error != null) {
                            Surface(color = AfroErrorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(rep.error, fontSize = 12.sp, color = AfroError, modifier = Modifier.padding(10.dp))
                            }
                        } else {
                            BatchScoreHeader(
                                summary = "${rep.specTitle} (v${rep.specVersion}) · ${rep.endpointsCount} route(s)",
                                score = rep.score
                            )
                            if (rep.findings.isEmpty()) {
                                CleanPolicyBanner("Spécification OpenAPI conforme aux contrôles défensifs de base.")
                            } else {
                                rep.findings.forEach { f ->
                                    FindingRowCard(f.severity, f.title, "${f.owaspApiRef} · ${f.location}", f.remediation)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. DEF-16 : Audit Défensif Wi-Fi & Hygiène LAN
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.WifiLock, contentDescription = "Audit Wi-Fi et LAN", tint = AfroOrange, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Politique Wi-Fi & Hygiène LAN", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("WEP/TKIP/WPS/PMF, LLMNR, NBT-NS, WPAD, DAI · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.wifiLanPolicyInput,
                        onValueChange = onWifiLanChange,
                        label = { Text("Coller un résumé AP / switch / GPO (ex: WPS=enabled, LLMNR=yes)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("def16_wifilan_input")
                    )

                    Button(
                        onClick = onAnalyzeWifiLan,
                        colors = ButtonDefaults.buttonColors(containerColor = AfroOrange),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("def16_analyze_btn")
                    ) {
                        Text("Vérifier l'hygiène Wi-Fi / LAN")
                    }

                    uiState.wifiLanPolicyReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.entriesEvaluated} ligne(s) évaluée(s) · ${rep.findings.size} alerte(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucune faiblesse Wi-Fi ou LAN détectée.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, f.title, f.evidence, f.remediation)
                            }
                        }
                    }
                }
            }
        }

        // 4. DEF-17 : Audit Politiques d'Authentification, MFA & AD/PAM
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = "Audit authentification", tint = Color(0xFF6A1B9A), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit Politiques Auth, MFA & AD", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("PAM, GPO, MFA, verrouillage, NTLMv1/LM, Kerberos RC4/DES", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.authPolicyInput,
                        onValueChange = onAuthPolicyChange,
                        label = { Text("Coller politique (minlen, LockoutThreshold, MFA, NoLMHash...)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("def17_auth_input")
                    )

                    Button(
                        onClick = onAnalyzeAuthPolicy,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6A1B9A)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("def17_analyze_btn")
                    ) {
                        Text("Évaluer la résilience Auth / MFA")
                    }

                    uiState.authPolicyReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.linesAnalyzed} ligne(s) analysée(s) · ${rep.findings.size} alerte(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Politique d'authentification conforme aux règles vérifiées.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, f.title, f.evidence, f.remediation)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun BatchScoreHeader(summary: String, score: Int) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(summary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk, modifier = Modifier.weight(1f))
        Text("$score/100", fontSize = 13.sp, fontWeight = FontWeight.Bold, color = scoreColor(score))
    }
}

@Composable
internal fun CleanPolicyBanner(message: String) {
    Surface(color = AfroSuccessContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
        Text(message, fontSize = 12.sp, color = AfroSuccess, modifier = Modifier.padding(10.dp))
    }
}

@Composable
internal fun FindingRowCard(
    severity: FindingSeverity,
    title: String,
    evidence: String,
    remediation: String
) {
    Surface(
        color = severityColor(severity).copy(alpha = 0.08f),
        border = BorderStroke(1.dp, severityColor(severity).copy(alpha = 0.28f)),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                SeverityBadge(severity)
                Spacer(Modifier.width(8.dp))
                Text(title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk, modifier = Modifier.weight(1f))
            }
            Text(evidence, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily, color = AfroTextMuted)
            Text(remediation, fontSize = 11.sp, color = AfroTextInk)
        }
    }
}
