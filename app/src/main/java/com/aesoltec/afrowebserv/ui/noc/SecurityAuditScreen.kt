package com.aesoltec.afrowebserv.ui.noc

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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.MedicalServices
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.AnomalyItem
import com.aesoltec.afrowebserv.data.routeros.AuditSeverity
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import com.aesoltec.afrowebserv.data.routeros.RouterSecurityAuditor
import com.aesoltec.afrowebserv.data.routeros.SecurityAuditReport
import com.aesoltec.afrowebserv.data.routeros.TroubleshootReport
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SecurityAuditScreen(
    site: MikhmonSite,
    initialTab: Int = 0,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(initialTab) }
    val tabs = listOf("Audit /100", "Dépannage 5 étapes", "Anomalies")

    var isBusy by remember { mutableStateOf(false) }
    var feedbackMsg by remember { mutableStateOf<String?>(null) }

    var auditReport by remember { mutableStateOf<SecurityAuditReport?>(null) }
    var troubleshootReport by remember { mutableStateOf<TroubleshootReport?>(null) }
    var anomalies by remember { mutableStateOf<List<AnomalyItem>?>(null) }

    fun applyQuickFix(cmd: List<String>, label: String, onDoneRefresh: () -> Unit) {
        isBusy = true
        feedbackMsg = null
        scope.launch {
            val client = RouterOsApiClient.forSite(site)
            val okLogin = client.connectAndLogin(site.user, site.pass)
            if (okLogin) {
                val (ok, msg) = client.executeRawSentence(cmd)
                feedbackMsg = if (ok) "✓ Action réussie : $label" else "✗ $label : $msg"
            } else {
                feedbackMsg = "✗ Connexion API impossible sur ${site.ip}"
            }
            client.close()
            isBusy = false
            onDoneRefresh()
        }
    }

    fun runAudit() {
        isBusy = true
        feedbackMsg = null
        scope.launch {
            auditReport = RouterSecurityAuditor.runSecurityAudit(site.ip, site.port, site.user, site.pass)
            isBusy = false
        }
    }

    fun runTroubleshoot() {
        isBusy = true
        feedbackMsg = null
        scope.launch {
            troubleshootReport = RouterSecurityAuditor.runGuidedTroubleshooter(site.ip, site.port, site.user, site.pass)
            isBusy = false
        }
    }

    fun runAnomalies() {
        isBusy = true
        feedbackMsg = null
        scope.launch {
            val (ok, list) = RouterSecurityAuditor.detectNetworkAnomalies(site.ip, site.port, site.user, site.pass)
            anomalies = list
            if (!ok) feedbackMsg = "Impossible de joindre ${site.ip}:${site.port}"
            isBusy = false
        }
    }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Sécurité & Dépannage", color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("${site.name} · ${site.ip}", color = Color.White.copy(alpha = 0.85f), fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("security_audit_screen")
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = selectedTab, containerColor = Color.White, contentColor = AfroGreenPrimary) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, fontSize = 12.sp, fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium, maxLines = 1) }
                    )
                }
            }

            if (feedbackMsg != null) {
                Surface(
                    color = if (feedbackMsg!!.startsWith("✓")) AfroSuccessContainer else AfroErrorContainer,
                    modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text(feedbackMsg ?: "", fontSize = 12.sp, color = AfroTextInk, modifier = Modifier.padding(10.dp))
                }
            }

            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                when (selectedTab) {
                    0 -> {
                        item {
                            Button(
                                onClick = { runAudit() },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Audit en cours…")
                                } else {
                                    Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Lancer l'audit de sécurité /100", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        auditReport?.let { rep ->
                            if (!rep.reachable) {
                                item {
                                    Surface(color = AfroErrorContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                        Text(rep.errorMessage ?: "Routeur injoignable", color = AfroTextInk, modifier = Modifier.padding(14.dp))
                                    }
                                }
                            } else {
                                item {
                                    val scoreColor = when {
                                        rep.score >= 80 -> AfroSuccess
                                        rep.score >= 55 -> AfroWarningText
                                        else -> AfroError
                                    }
                                    Card(
                                        shape = RoundedCornerShape(18.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.White),
                                        border = BorderStroke(1.5.dp, scoreColor),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Row(modifier = Modifier.padding(18.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Box(
                                                contentAlignment = Alignment.Center,
                                                modifier = Modifier
                                                    .size(72.dp)
                                                    .clip(CircleShape)
                                                    .background(scoreColor.copy(alpha = 0.14f))
                                            ) {
                                                Text("${rep.score}", fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = scoreColor)
                                            }
                                            Spacer(modifier = Modifier.width(16.dp))
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text("${rep.routerName} · ROS ${rep.rosVersion}", fontWeight = FontWeight.Bold, color = AfroTextInk)
                                                Text(
                                                    when {
                                                        rep.score >= 80 -> "Niveau de sécurité solide"
                                                        rep.score >= 55 -> "Sécurité moyenne — corrections recommandées"
                                                        else -> "Exposition critique détectée !"
                                                    },
                                                    fontSize = 12.sp,
                                                    color = scoreColor,
                                                    fontWeight = FontWeight.SemiBold
                                                )
                                                Text(
                                                    "${rep.checks.count { it.severity == AuditSeverity.PASS }} OK · ${rep.checks.count { it.severity == AuditSeverity.WARNING }} Alertes · ${rep.checks.count { it.severity == AuditSeverity.CRITICAL }} Critiques",
                                                    fontSize = 11.sp,
                                                    color = AfroTextMuted
                                                )
                                            }
                                        }
                                    }
                                }

                                items(rep.checks, key = { it.id }) { check ->
                                    val (bg, fg, icon) = when (check.severity) {
                                        AuditSeverity.PASS -> Triple(AfroSuccessContainer, AfroSuccess, Icons.Default.CheckCircle)
                                        AuditSeverity.WARNING -> Triple(AfroWarningBg, AfroWarningText, Icons.Default.Warning)
                                        AuditSeverity.CRITICAL -> Triple(AfroErrorContainer, AfroError, Icons.Default.Error)
                                    }
                                    Card(
                                        shape = RoundedCornerShape(14.dp),
                                        colors = CardDefaults.cardColors(containerColor = Color.White),
                                        border = BorderStroke(1.dp, AfroOutline),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(20.dp))
                                                Spacer(modifier = Modifier.width(8.dp))
                                                Text(check.title, fontWeight = FontWeight.Bold, color = AfroTextInk, modifier = Modifier.weight(1f))
                                                Surface(color = bg, shape = RoundedCornerShape(6.dp)) {
                                                    Text(check.category, fontSize = 10.sp, color = fg, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                                }
                                            }
                                            Text(check.detail, fontSize = 12.sp, color = AfroTextInk)
                                            if (check.severity != AuditSeverity.PASS) {
                                                Text(check.recommendation, fontSize = 11.sp, color = AfroTextMuted)
                                            }
                                            if (check.fixCommand != null && check.fixLabel != null) {
                                                OutlinedButton(
                                                    onClick = { applyQuickFix(check.fixCommand, check.fixLabel) { runAudit() } },
                                                    enabled = !isBusy,
                                                    shape = RoundedCornerShape(10.dp),
                                                    modifier = Modifier.heightIn(min = 48.dp)
                                                ) {
                                                    Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text("Corriger : ${check.fixLabel}", fontSize = 12.sp)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        item {
                            Button(
                                onClick = { runTroubleshoot() },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Diagnostic en 5 étapes…")
                                } else {
                                    Icon(Icons.Default.MedicalServices, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Pourquoi le client n'a pas Internet ?", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        troubleshootReport?.let { rep ->
                            item {
                                Surface(
                                    color = if (rep.reachable && rep.steps.none { it.status == AuditSeverity.CRITICAL }) AfroSuccessContainer else AfroWarningBg,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(rep.summary, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = AfroTextInk, modifier = Modifier.padding(14.dp))
                                }
                            }
                            items(rep.steps, key = { it.stepNumber }) { st ->
                                val (fg, icon) = when (st.status) {
                                    AuditSeverity.PASS -> AfroSuccess to Icons.Default.CheckCircle
                                    AuditSeverity.WARNING -> AfroWarningText to Icons.Default.Warning
                                    AuditSeverity.CRITICAL -> AfroError to Icons.Default.Error
                                }
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, AfroOutline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(22.dp))
                                            Spacer(modifier = Modifier.width(10.dp))
                                            Text("${st.stepNumber}. ${st.title}", fontWeight = FontWeight.Bold, color = AfroTextInk)
                                        }
                                        Text(st.detail, fontSize = 12.sp, color = AfroTextMuted)
                                        if (st.fixCommand != null && st.fixLabel != null) {
                                            Button(
                                                onClick = { applyQuickFix(st.fixCommand, st.fixLabel) { runTroubleshoot() } },
                                                enabled = !isBusy,
                                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text(st.fixLabel, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    2 -> {
                        item {
                            Button(
                                onClick = { runAnomalies() },
                                enabled = !isBusy,
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                if (isBusy) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Analyse réseau…")
                                } else {
                                    Text("Détecter Rogue DHCP, ARP, Partage & Boucles", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        val list = anomalies
                        if (list != null && list.isEmpty()) {
                            item {
                                Surface(color = AfroSuccessContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text("Aucune anomalie détectée sur ${site.name}. Tout est sain.", color = AfroTextInk, modifier = Modifier.padding(14.dp))
                                }
                            }
                        } else if (list != null) {
                            items(list, key = { it.id }) { item ->
                                val fg = if (item.severity == AuditSeverity.CRITICAL) AfroError else AfroWarningText
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, fg.copy(alpha = 0.5f)),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Surface(color = fg.copy(alpha = 0.12f), shape = RoundedCornerShape(6.dp)) {
                                                Text(item.type, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = fg, modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp))
                                            }
                                            Spacer(modifier = Modifier.width(8.dp))
                                            Text(item.title, fontWeight = FontWeight.Bold, color = AfroTextInk, modifier = Modifier.weight(1f))
                                        }
                                        Text(item.detail, fontSize = 12.sp, color = AfroTextMuted)
                                        if (item.actionCommand != null && item.actionLabel != null) {
                                            OutlinedButton(
                                                onClick = { applyQuickFix(item.actionCommand, item.actionLabel) { runAnomalies() } },
                                                enabled = !isBusy,
                                                shape = RoundedCornerShape(10.dp),
                                                modifier = Modifier.heightIn(min = 48.dp)
                                            ) {
                                                Text(item.actionLabel, fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
