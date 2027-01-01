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
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.MarkEmailRead
import androidx.compose.material.icons.filled.Password
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.VerifiedUser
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
internal fun DefensiveBatchThreeTab(
    uiState: SecurityAssessmentUiState,
    onDnsEmailChange: (String, String) -> Unit,
    onRunDnsEmailAudit: () -> Unit,
    onPemCertChange: (String) -> Unit,
    onImportPemCert: () -> Unit,
    onAnalyzePemCert: () -> Unit,
    onSecretInputChange: (String) -> Unit,
    onImportSecretFile: () -> Unit,
    onRunSecretScan: () -> Unit,
    onFirewallInputChange: (String) -> Unit,
    onImportFirewallFile: () -> Unit,
    onAnalyzeFirewall: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("defensive_batch_three_tab")
    ) {
        // 1. DEF-18 : Audit DNS Sécurité Email (SPF / DMARC / CAA / DKIM)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.MarkEmailRead, contentDescription = "Audit DNS Email", tint = AfroInfo, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("DNS Sécurité Email & CAA", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("SPF, DMARC, CAA & DKIM via DNS-over-HTTPS passif", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = uiState.dnsEmailDomainInput,
                            onValueChange = { onDnsEmailChange(it, uiState.dnsEmailDkimSelectorInput) },
                            label = { Text("Domaine", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.weight(1.7f).testTag("def18_domain_input")
                        )
                        OutlinedTextField(
                            value = uiState.dnsEmailDkimSelectorInput,
                            onValueChange = { onDnsEmailChange(uiState.dnsEmailDomainInput, it) },
                            label = { Text("DKIM", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("def18_dkim_input")
                        )
                    }

                    Button(
                        onClick = onRunDnsEmailAudit,
                        enabled = !uiState.isDnsEmailAuditRunning,
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("def18_audit_btn")
                    ) {
                        if (uiState.isDnsEmailAuditRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Vérifier SPF / DMARC / CAA")
                    }

                    uiState.dnsEmailReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        if (rep.error != null) {
                            Surface(color = AfroErrorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(rep.error, fontSize = 12.sp, color = AfroError, modifier = Modifier.padding(10.dp))
                            }
                        } else {
                            BatchScoreHeader(
                                summary = "${rep.domain} · ${rep.findings.size} contrôle(s)",
                                score = rep.score
                            )
                            rep.findings.forEach { f ->
                                if (f.passed) {
                                    Surface(color = AfroSuccessContainer.copy(alpha = 0.6f), shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                            Text("OK · ${f.recordType} — ${f.title}", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroSuccess)
                                            Text(f.evidence, fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily, color = AfroTextMuted)
                                        }
                                    }
                                } else {
                                    FindingRowCard(f.severity, "${f.recordType} — ${f.title}", f.evidence, f.remediation)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 2. DEF-19 : Inspecteur Hors-Ligne de Certificats X.509 / PEM
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.VerifiedUser, contentDescription = "Inspecteur certificat X.509", tint = AfroGreenPrimary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Inspecteur Certificat X.509 / PEM", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("Expiration, clé RSA/EC, signature, SAN · 100% hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.pemCertInput,
                        onValueChange = onPemCertChange,
                        label = { Text("Coller un certificat public PEM (-----BEGIN CERTIFICATE-----)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def19_pem_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportPemCert,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def19_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer certificat PEM", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzePemCert,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroInfo),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def19_analyze_btn")
                        ) {
                            Text("Inspecter")
                        }
                    }

                    uiState.pemCertReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        if (rep.error != null) {
                            Surface(color = AfroErrorContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(rep.error, fontSize = 12.sp, color = AfroError, modifier = Modifier.padding(10.dp))
                            }
                        } else {
                            BatchScoreHeader(
                                summary = "${rep.algorithmSummary} · ${rep.sigAlgorithm} · ${rep.daysRemaining} j",
                                score = rep.score
                            )
                            Text("Sujet : ${rep.subject}", fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily, color = AfroTextMuted)
                            Text("Émetteur : ${rep.issuer} · SAN : ${rep.sanCount}", fontSize = 10.sp, fontFamily = JetBrainsMonoFontFamily, color = AfroTextMuted)
                            if (rep.findings.isEmpty()) {
                                CleanPolicyBanner("Certificat conforme aux bonnes pratiques vérifiées.")
                            } else {
                                rep.findings.forEach { f ->
                                    FindingRowCard(f.severity, f.title, if (rep.isSelfSigned) "Auto-signé" else "Chaîne CA", f.remediation)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. DEF-20 : Détecteur Hors-Ligne de Fuites de Secrets (.env / Config / Logs)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Password, contentDescription = "Scanner fuites secrets", tint = AfroError, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Détecteur Fuites de Secrets", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text(".env, clés privées, AWS, GitHub, Stripe, JWT · Valeurs masquées", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.secretScanInput,
                        onValueChange = onSecretInputChange,
                        label = { Text("Coller un extrait .env, YAML, JSON ou log (scan 100% local)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("def20_secret_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportSecretFile,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def20_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer fichier à scanner", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onRunSecretScan,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroError),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def20_scan_btn")
                        ) {
                            Text("Scanner")
                        }
                    }

                    uiState.secretScanReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.linesScanned} ligne(s) scannée(s) · ${rep.findings.size} alerte(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucun secret ou jeton critique détecté.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, f.title, "L${f.lineNumber}: ${f.maskedPreview}", f.remediation)
                            }
                        }
                    }
                }
            }
        }

        // 4. DEF-21 : Auditeur Hors-Ligne de Règles Pare-Feu Multi-Constructeurs
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Shield, contentDescription = "Audit règles pare-feu", tint = AfroOrange, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit Règles Pare-Feu", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("iptables, UFW, BSD pf (pfSense/OPNsense), ACL Cisco · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.firewallRulesInput,
                        onValueChange = onFirewallInputChange,
                        label = { Text("Coller règles pare-feu (ex: -P INPUT ACCEPT, permit ip any any...)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 5,
                        modifier = Modifier.fillMaxWidth().testTag("def21_fw_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportFirewallFile,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def21_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer règles pare-feu", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeFirewall,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroOrange),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def21_analyze_btn")
                        ) {
                            Text("Auditer")
                        }
                    }

                    uiState.firewallAuditReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.rulesAnalyzed} règle(s) analysée(s) · ${rep.findings.size} alerte(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucune règle pare-feu excessivement permissive détectée.")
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
