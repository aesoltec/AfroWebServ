package com.aesoltec.afrowebserv.ui.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Policy
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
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
import com.aesoltec.afrowebserv.data.security.assessment.HashStrengthRating
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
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

@Composable
internal fun DefensiveBatchOneTab(
    uiState: SecurityAssessmentUiState,
    onPassiveDomainChange: (String) -> Unit,
    onRunPassiveDnsRecon: () -> Unit,
    onHygieneUrlChange: (String) -> Unit,
    onRunHygieneAudit: () -> Unit,
    onHardeningInputChange: (String) -> Unit,
    onImportHardeningFile: () -> Unit,
    onAnalyzeHardening: () -> Unit,
    onHashInputChange: (String) -> Unit,
    onInspectHash: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("defensive_batch_one_tab")
    ) {
        // 1. DEF-10 : Inventaire Passif DNS & Certificate Transparency (crt.sh)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Dns, contentDescription = "Inventaire DNS passif", tint = AfroInfo, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Inventaire Passif DNS / CT", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("Équivalent passif Amass (crt.sh public) · Zéro brute-force", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.passiveDomainInput,
                        onValueChange = onPassiveDomainChange,
                        label = { Text("Domaine autorisé (ex: example.org)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("def10_domain_input")
                    )

                    Button(
                        onClick = onRunPassiveDnsRecon,
                        enabled = !uiState.isPassiveReconRunning,
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("def10_discover_btn")
                    ) {
                        if (uiState.isPassiveReconRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Découvrir les actifs (crt.sh)")
                    }

                    uiState.passiveReconReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        if (rep.error != null) {
                            Surface(color = AfroErrorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(rep.error, fontSize = 12.sp, color = AfroError, modifier = Modifier.padding(10.dp))
                            }
                        } else {
                            Text(
                                "${rep.assets.size} sous-domaine(s) unique(s) (${rep.rawCertEntries} entrées CT analysées)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AfroTextInk
                            )
                            if (rep.assets.isEmpty()) {
                                Text("Aucun certificat public trouvé pour ${rep.domain}.", fontSize = 11.sp, color = AfroTextMuted)
                            } else {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    rep.assets.take(25).forEach { asset ->
                                        Surface(
                                            color = AfroInfoContainer.copy(alpha = 0.55f),
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)) {
                                                Text(asset.hostname, fontSize = 12.sp, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Medium, color = AfroTextInk)
                                                Text(
                                                    if (asset.resolvedIps.isNotEmpty()) asset.resolvedIps.joinToString(", ") else "Non résolu / interne",
                                                    fontSize = 10.sp,
                                                    color = AfroTextMuted
                                                )
                                            }
                                        }
                                    }
                                    if (rep.assets.size > 25) {
                                        Text("+ ${rep.assets.size - 25} autre(s) actif(s) tronqués pour la lisibilité.", fontSize = 10.sp, color = AfroTextMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. DEF-11 : Hygiène Web Passive & Détection CMS
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Language, contentDescription = "Hygiène Web passive", tint = AfroGreenPrimary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Hygiène Web Passive", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("Équivalent passif Nikto/WPScan · robots.txt, security.txt, bannières", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.hygieneUrlInput,
                        onValueChange = onHygieneUrlChange,
                        label = { Text("URL autorisée (ex: https://192.168.1.1)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("def11_url_input")
                    )

                    Button(
                        onClick = onRunHygieneAudit,
                        enabled = !uiState.isHygieneAuditRunning,
                        colors = ButtonDefaults.buttonColors(containerColor = AfroInfo),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("def11_audit_btn")
                    ) {
                        if (uiState.isHygieneAuditRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Auditer l'hygiène Web")
                    }

                    uiState.webHygieneReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        if (rep.error != null) {
                            Surface(color = AfroErrorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(rep.error, fontSize = 12.sp, color = AfroError, modifier = Modifier.padding(10.dp))
                            }
                        } else {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("CMS / Techno : ${rep.detectedCms}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk)
                                    Text(
                                        "Server: ${rep.serverBanner.ifBlank { "—" }} · X-Powered-By: ${rep.poweredByBanner.ifBlank { "—" }}",
                                        fontSize = 10.sp,
                                        color = AfroTextMuted
                                    )
                                }
                                Surface(
                                    color = scoreColor(rep.score).copy(alpha = 0.14f),
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text(
                                        "${rep.score}/100",
                                        color = scoreColor(rep.score),
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 4.dp)
                                    )
                                }
                            }
                            rep.findings.forEach { f ->
                                Surface(
                                    color = if (f.passed) AfroSuccessContainer.copy(alpha = 0.6f) else Color(0xFFFFF8E1),
                                    shape = RoundedCornerShape(8.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Text(
                                                if (f.passed) "OK" else "À CORRIGER",
                                                fontSize = 10.sp,
                                                fontWeight = FontWeight.Bold,
                                                color = if (f.passed) AfroSuccess else AfroOrange
                                            )
                                            Spacer(Modifier.width(8.dp))
                                            Text(f.title, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = AfroTextInk, modifier = Modifier.weight(1f))
                                        }
                                        Text(f.evidence, fontSize = 11.sp, fontFamily = JetBrainsMonoFontFamily, color = AfroTextMuted)
                                        if (!f.passed) {
                                            Text(f.remediation, fontSize = 11.sp, color = AfroTextInk)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. DEF-12 : Analyseur Hors-Ligne de Configurations & Durcissement
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Policy, contentDescription = "Audit configuration hors-ligne", tint = AfroOrange, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit Config Hors-Ligne", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("Linux (sshd_config), Windows/AD (SMBv1), TLS, ACL & pare-feu", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.hardeningConfigInput,
                        onValueChange = onHardeningInputChange,
                        label = { Text("Coller un export de configuration (analyse 100% locale)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("def12_config_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportHardeningFile,
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("def12_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer fichier config", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeHardening,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("def12_analyze_btn")
                        ) {
                            Icon(Icons.Default.Security, contentDescription = "Analyser durcissement", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Analyser")
                        }
                    }

                    uiState.hardeningReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "${rep.linesAnalyzed} ligne(s) analysée(s) · ${rep.findings.size} alerte(s)",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AfroTextInk
                            )
                            Text(
                                "${rep.score}/100",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = scoreColor(rep.score)
                            )
                        }
                        if (rep.findings.isEmpty()) {
                            Surface(color = AfroSuccessContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                Text("Aucune faiblesse connue détectée dans cet extrait.", fontSize = 12.sp, color = AfroSuccess, modifier = Modifier.padding(10.dp))
                            }
                        } else {
                            rep.findings.forEach { f ->
                                Surface(
                                    color = severityColor(f.severity).copy(alpha = 0.08f),
                                    border = BorderStroke(1.dp, severityColor(f.severity).copy(alpha = 0.28f)),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            SeverityBadge(f.severity)
                                            Spacer(Modifier.width(8.dp))
                                            Text(f.title, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk, modifier = Modifier.weight(1f))
                                        }
                                        Text(f.evidence, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily, color = AfroTextMuted)
                                        Text(f.remediation, fontSize = 11.sp, color = AfroTextInk)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        // 4. DEF-13 : Inspecteur Hors-Ligne de Format de Hash
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Key, contentDescription = "Inspecteur format de hash", tint = Color(0xFF6A1B9A), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Inspecteur Format de Hash", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("Conformité cryptographique hors-ligne · Zéro cassage / brute-force", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.hashAuditInput,
                        onValueChange = onHashInputChange,
                        label = { Text("Coller un hash ou préfixe (\$argon2id\$, \$2y\$, MD5, SHA-1...)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("def13_hash_input")
                    )

                    OutlinedButton(
                        onClick = onInspectHash,
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("def13_inspect_btn")
                    ) {
                        Text("Vérifier la conformité")
                    }

                    val res = uiState.hashAuditResult
                    val badgeColor = when (res.rating) {
                        HashStrengthRating.CRITICAL -> AfroError
                        HashStrengthRating.WEAK -> AfroOrange
                        HashStrengthRating.MODERATE -> AfroInfo
                        HashStrengthRating.STRONG -> AfroSuccess
                    }
                    Surface(
                        color = badgeColor.copy(alpha = 0.09f),
                        border = BorderStroke(1.dp, badgeColor.copy(alpha = 0.35f)),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(res.detectedFormat, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AfroTextInk, modifier = Modifier.weight(1f))
                                Box(
                                    modifier = Modifier
                                        .background(badgeColor.copy(alpha = 0.16f), RoundedCornerShape(8.dp))
                                        .padding(horizontal = 8.dp, vertical = 3.dp)
                                ) {
                                    Text(res.rating.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = badgeColor)
                                }
                            }
                            Text(
                                "Longueur : ${res.lengthChars} car. · Sel intégré : ${if (res.isSaltedFormat) "Oui" else "Non"}",
                                fontSize = 10.sp,
                                color = AfroTextMuted
                            )
                            Text(res.summary, fontSize = 11.sp, color = AfroTextInk)
                            Text(res.recommendation, fontSize = 11.sp, fontWeight = FontWeight.Medium, color = badgeColor)
                        }
                    }
                }
            }
        }
    }
}
