package com.aesoltec.afrowebserv.ui.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AdminPanelSettings
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Language
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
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
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted

@Composable
internal fun DefensiveBatchSixTab(
    uiState: SecurityAssessmentUiState,
    onAdGpoChange: (String) -> Unit,
    onImportAdGpo: () -> Unit,
    onAnalyzeAdGpo: () -> Unit,
    onSqlCodeChange: (String) -> Unit,
    onImportSqlCode: () -> Unit,
    onAnalyzeSqlCode: () -> Unit,
    onWebAppConfigChange: (String) -> Unit,
    onImportWebAppConfig: () -> Unit,
    onAnalyzeWebAppConfig: () -> Unit,
    onBackupScriptChange: (String) -> Unit,
    onImportBackupScript: () -> Unit,
    onAnalyzeBackupScript: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("defensive_batch_six_tab")
    ) {
        // 1. DEF-30 : Audit Défensif Active Directory & GPO
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AdminPanelSettings, contentDescription = "Audit Active Directory et GPO", tint = AfroOrange, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit Active Directory & GPO", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("SMBv1, LDAP signing, Kerberos, NLA, Spooler, logs PS · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.adGpoInput,
                        onValueChange = onAdGpoChange,
                        label = { Text("Coller export secedit, GPO ou rapport PowerShell", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def30_ad_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportAdGpo,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def30_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer export AD", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeAdGpo,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroOrange),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def30_analyze_btn")
                        ) {
                            Text("Analyser")
                        }
                    }

                    uiState.adGpoAuditReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.linesScanned} ligne(s) · ${rep.findings.size} écart(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucun écart critique de durcissement AD / GPO détecté.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, f.title, f.evidence, f.remediation)
                            }
                        }
                    }
                }
            }
        }

        // 2. DEF-31 : Revue Statique SQL & Requêtes (SAST défensif)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Code, contentDescription = "Revue statique SQL", tint = AfroInfo, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Revue Statique SQL & Privilèges (SAST)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("Concaténation, GRANT ALL, xp_cmdshell, mots de passe · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.sqlCodeInput,
                        onValueChange = onSqlCodeChange,
                        label = { Text("Coller script .sql ou extrait de requête code", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def31_sql_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportSqlCode,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def31_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer script SQL", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeSqlCode,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroInfo),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def31_analyze_btn")
                        ) {
                            Text("Analyser")
                        }
                    }

                    uiState.sqlCodeAuditReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.linesScanned} ligne(s) · ${rep.findings.size} risque(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucun anti-patron SQL ou privilège excessif détecté.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, f.title, f.evidence, f.remediation)
                            }
                        }
                    }
                }
            }
        }

        // 3. DEF-32 : Audit Config Applications Web (php.ini / web.config / CSP)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Language, contentDescription = "Audit configuration web", tint = AfroGreenPrimary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit Config Web (php.ini / web.config / CSP)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("DEBUG, cookies HttpOnly/Secure, CSRF, CSP · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.webAppConfigInput,
                        onValueChange = onWebAppConfigChange,
                        label = { Text("Coller php.ini, web.config, settings.py ou CSP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def32_webapp_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportWebAppConfig,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def32_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer config web", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeWebAppConfig,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def32_analyze_btn")
                        ) {
                            Text("Analyser")
                        }
                    }

                    uiState.webAppConfigAuditReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.detectedStack} · ${rep.linesScanned} ligne(s) · ${rep.findings.size} alerte(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucun réglage faible détecté dans cette configuration applicative web.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, f.title, f.evidence, f.remediation)
                            }
                        }
                    }
                }
            }
        }

        // 4. DEF-33 : Audit Scripts de Sauvegarde & Chiffrement BDD
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Backup, contentDescription = "Audit scripts de sauvegarde", tint = Color(0xFF6A1B9A), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit Sauvegardes & Chiffrement BDD", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("Dumps non chiffrés, secrets CLI, chmod 777, SHA-256 · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.backupScriptInput,
                        onValueChange = onBackupScriptChange,
                        label = { Text("Coller script backup shell, cron ou mysqldump", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def33_backup_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportBackupScript,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def33_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer script backup", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeBackupScript,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6A1B9A)),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def33_analyze_btn")
                        ) {
                            Text("Analyser")
                        }
                    }

                    uiState.backupCryptoAuditReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.linesScanned} ligne(s) · ${rep.findings.size} écart(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucune faille d'hygiène détectée dans ce script de sauvegarde.")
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
