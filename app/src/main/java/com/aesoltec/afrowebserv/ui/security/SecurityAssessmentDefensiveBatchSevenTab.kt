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
import androidx.compose.material.icons.filled.BugReport
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Html
import androidx.compose.material.icons.filled.VerifiedUser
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
import com.aesoltec.afrowebserv.data.security.assessment.AccessControlSastReport
import com.aesoltec.afrowebserv.data.security.assessment.CmdDeserSastReport
import com.aesoltec.afrowebserv.data.security.assessment.PathSsrfSastReport
import com.aesoltec.afrowebserv.data.security.assessment.XssSastReport
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted

data class SastBatchSevenState(
    val accessControlInput: String = "",
    val accessControlReport: AccessControlSastReport? = null,
    val xssCodeInput: String = "",
    val xssReport: XssSastReport? = null,
    val pathSsrfInput: String = "",
    val pathSsrfReport: PathSsrfSastReport? = null,
    val cmdDeserInput: String = "",
    val cmdDeserReport: CmdDeserSastReport? = null
)

@Composable
internal fun DefensiveBatchSevenTab(
    state: SastBatchSevenState,
    onAccessControlChange: (String) -> Unit,
    onImportAccessControl: () -> Unit,
    onAnalyzeAccessControl: () -> Unit,
    onXssCodeChange: (String) -> Unit,
    onImportXssCode: () -> Unit,
    onAnalyzeXssCode: () -> Unit,
    onPathSsrfChange: (String) -> Unit,
    onImportPathSsrf: () -> Unit,
    onAnalyzePathSsrf: () -> Unit,
    onCmdDeserChange: (String) -> Unit,
    onImportCmdDeser: () -> Unit,
    onAnalyzeCmdDeser: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("defensive_batch_seven_tab")
    ) {
        // 1. DEF-34 : SAST Contrôle d'accès / Risque IDOR & JWT
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = "Audit contrôle d'accès", tint = AfroOrange, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SAST Contrôle d'Accès & IDOR (Code)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("Vérification propriété, mass-assignment, JWT · 100 % hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = state.accessControlInput,
                        onValueChange = onAccessControlChange,
                        label = { Text("Coller route/contrôleur (JS, PHP, Python, Kotlin)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def34_access_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportAccessControl,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def34_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer code source", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeAccessControl,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroOrange),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def34_analyze_btn")
                        ) {
                            Text("Analyser")
                        }
                    }

                    state.accessControlReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.linesScanned} ligne(s) · ${rep.findings.size} risque(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucun défaut d'autorisation / IDOR / JWT évident détecté dans cet extrait.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, "${f.title} [${f.owaspRef}]", f.evidence, f.remediation)
                            }
                        }
                    }
                }
            }
        }

        // 2. DEF-35 : SAST Encodage de Sortie, DOM XSS & Templates
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Html, contentDescription = "Audit encodage sortie XSS", tint = AfroInfo, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SAST Sorties HTML, DOM & Templates", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("innerHTML, |safe, {!! !!}, echo \$_GET, eval · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = state.xssCodeInput,
                        onValueChange = onXssCodeChange,
                        label = { Text("Coller JS/TS, React/Vue, PHP, Blade ou Jinja2", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def35_xss_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportXssCode,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def35_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer code front ou template", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeXssCode,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroInfo),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def35_analyze_btn")
                        ) {
                            Text("Analyser")
                        }
                    }

                    state.xssReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.linesScanned} ligne(s) · ${rep.findings.size} risque(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucun puits HTML non échappé ni évaluation dynamique détectée.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, "${f.title} [${f.owaspRef}]", f.evidence, f.remediation)
                            }
                        }
                    }
                }
            }
        }

        // 3. DEF-36 : SAST Chemins Fichiers, Redirections, SSRF & XXE
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.FolderOpen, contentDescription = "Audit chemins fichiers et SSRF", tint = AfroGreenPrimary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SAST Fichiers, Redirections, SSRF & XML", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("Path traversal, open redirect, appels sortants, XXE · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = state.pathSsrfInput,
                        onValueChange = onPathSsrfChange,
                        label = { Text("Coller code de lecture fichier, fetch HTTP ou XML", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def36_path_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportPathSsrf,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def36_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer code I/O", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzePathSsrf,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def36_analyze_btn")
                        ) {
                            Text("Analyser")
                        }
                    }

                    state.pathSsrfReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.linesScanned} ligne(s) · ${rep.findings.size} risque(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucun défaut Path Traversal, Open Redirect, SSRF ou XXE détecté.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, "${f.title} [${f.owaspRef}]", f.evidence, f.remediation)
                            }
                        }
                    }
                }
            }
        }

        // 4. DEF-37 : SAST Commandes OS, Désérialisation & PRNG
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.BugReport, contentDescription = "Audit commandes OS et désérialisation", tint = Color(0xFF6A1B9A), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("SAST Shell, Désérialisation & Aléa", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("shell=True, unserialize, pickle, yaml.load, PRNG · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = state.cmdDeserInput,
                        onValueChange = onCmdDeserChange,
                        label = { Text("Coller code backend PHP, Python, Node ou Java", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def37_cmddeser_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportCmdDeser,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def37_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer code backend", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeCmdDeser,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6A1B9A)),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def37_analyze_btn")
                        ) {
                            Text("Analyser")
                        }
                    }

                    state.cmdDeserReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.linesScanned} ligne(s) · ${rep.findings.size} risque(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucun appel shell, désérialisation non sûre ou aléa faible détecté.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, "${f.title} [${f.owaspRef}]", f.evidence, f.remediation)
                            }
                        }
                    }
                }
            }
        }
    }
}
