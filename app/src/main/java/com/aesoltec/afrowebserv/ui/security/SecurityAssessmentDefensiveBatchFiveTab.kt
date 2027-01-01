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
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Http
import androidx.compose.material.icons.filled.VpnKey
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
internal fun DefensiveBatchFiveTab(
    uiState: SecurityAssessmentUiState,
    onReverseProxyChange: (String) -> Unit,
    onImportReverseProxy: () -> Unit,
    onAnalyzeReverseProxy: () -> Unit,
    onSshVpnChange: (String) -> Unit,
    onImportSshVpn: () -> Unit,
    onAnalyzeSshVpn: () -> Unit,
    onDnsServerChange: (String) -> Unit,
    onImportDnsServer: () -> Unit,
    onAnalyzeDnsServer: () -> Unit,
    onCiCdChange: (String) -> Unit,
    onImportCiCd: () -> Unit,
    onAnalyzeCiCd: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier
            .fillMaxSize()
            .testTag("defensive_batch_five_tab")
    ) {
        // 1. DEF-26 : Audit Reverse Proxy / Serveur Web (NGINX / Apache / Caddy)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Http, contentDescription = "Audit serveur web et reverse proxy", tint = AfroInfo, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit Reverse Proxy (NGINX / Apache / Caddy)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("TLS, ciphers, autoindex, dotfiles, CORS, en-têtes · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.reverseProxyConfigInput,
                        onValueChange = onReverseProxyChange,
                        label = { Text("Coller nginx.conf, apache2.conf ou Caddyfile", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def26_proxy_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportReverseProxy,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def26_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer config proxy", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeReverseProxy,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def26_analyze_btn")
                        ) {
                            Text("Analyser")
                        }
                    }

                    uiState.reverseProxyAuditReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.detectedServer} · ${rep.linesScanned} ligne(s) · ${rep.findings.size} alerte(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucun réglage faible détecté dans cette configuration reverse proxy.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, f.title, f.evidence, f.remediation)
                            }
                        }
                    }
                }
            }
        }

        // 2. DEF-27 : Audit SSH & VPN (sshd_config / WireGuard / OpenVPN)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.VpnKey, contentDescription = "Audit SSH et VPN", tint = AfroOrange, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit SSH, WireGuard & OpenVPN", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("root, mots de passe, algos faibles, PSK, tls-crypt · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.sshVpnConfigInput,
                        onValueChange = onSshVpnChange,
                        label = { Text("Coller sshd_config, wg0.conf ou fichier .ovpn", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def27_sshvpn_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportSshVpn,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def27_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer config SSH ou VPN", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeSshVpn,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroOrange),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def27_analyze_btn")
                        ) {
                            Text("Analyser")
                        }
                    }

                    uiState.sshVpnAuditReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.detectedFormat} · ${rep.linesScanned} ligne(s) · ${rep.findings.size} alerte(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucun réglage faible détecté dans cette configuration SSH / VPN.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, f.title, f.evidence, f.remediation)
                            }
                        }
                    }
                }
            }
        }

        // 3. DEF-28 : Audit Serveur DNS (BIND9 / Unbound / MikroTik / dnsmasq)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Dns, contentDescription = "Audit serveur DNS", tint = AfroGreenPrimary, modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit Serveur DNS (BIND / Unbound / RouterOS)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("Récursion ouverte, AXFR, DNSSEC, EDNS, RRL · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.dnsServerConfigInput,
                        onValueChange = onDnsServerChange,
                        label = { Text("Coller named.conf, unbound.conf ou /ip dns", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def28_dns_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportDnsServer,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def28_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer config DNS", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeDnsServer,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def28_analyze_btn")
                        ) {
                            Text("Analyser")
                        }
                    }

                    uiState.dnsServerAuditReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.detectedServer} · ${rep.linesScanned} ligne(s) · ${rep.findings.size} alerte(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucun risque majeur de récursion ouverte ou d'amplification DNS détecté.")
                        } else {
                            rep.findings.forEach { f ->
                                FindingRowCard(f.severity, f.title, f.evidence, f.remediation)
                            }
                        }
                    }
                }
            }
        }

        // 4. DEF-29 : Audit Pipelines CI/CD (GitHub Actions / GitLab CI / Jenkinsfile)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline.copy(alpha = 0.5f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.AccountTree, contentDescription = "Audit pipeline CI/CD", tint = Color(0xFF6A1B9A), modifier = Modifier.size(20.dp))
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Audit CI/CD (GitHub Actions / GitLab / Jenkins)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Text("Actions épinglées SHA, permissions, secrets, injection · Hors-ligne", fontSize = 11.sp, color = AfroTextMuted)
                        }
                    }

                    OutlinedTextField(
                        value = uiState.ciCdConfigInput,
                        onValueChange = onCiCdChange,
                        label = { Text("Coller workflow YAML ou Jenkinsfile", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("def29_cicd_input")
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onImportCiCd,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def29_import_btn")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = "Importer pipeline CI/CD", modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer")
                        }
                        Button(
                            onClick = onAnalyzeCiCd,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6A1B9A)),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("def29_analyze_btn")
                        ) {
                            Text("Analyser")
                        }
                    }

                    uiState.ciCdAuditReport?.let { rep ->
                        HorizontalDivider(color = AfroOutline.copy(alpha = 0.3f))
                        BatchScoreHeader(
                            summary = "${rep.detectedPlatform} · ${rep.linesScanned} ligne(s) · ${rep.findings.size} alerte(s)",
                            score = rep.score
                        )
                        if (rep.findings.isEmpty()) {
                            CleanPolicyBanner("Aucun défaut critique de sécurité CI/CD détecté dans ce pipeline.")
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
