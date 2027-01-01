package com.aesoltec.afrowebserv.ui.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Verified
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.security.assessment.CorrelationStepStatus
import com.aesoltec.afrowebserv.data.security.assessment.GuardianProfile
import com.aesoltec.afrowebserv.data.security.assessment.SecurityPostureScorer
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
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.sin

@Composable
internal fun ScoreAndMapTab(
    uiState: SecurityAssessmentUiState,
    onSaveSnapshot: () -> Unit,
    onDeleteSnapshot: (Long) -> Unit,
    onAuditHost: (String) -> Unit,
    onRunSiteCorrelation: () -> Unit,
    onExportPdf: () -> Unit,
    onSharePdf: () -> Unit
) {
    val unified = uiState.unifiedScore
    val hosts = uiState.latestScanSession?.hosts.orEmpty()
    val declaredRouters = uiState.mikrotikSites.filter { it.ip.isNotBlank() }

    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. AfroWebServ Security Score (Section 6.1)
        item {
            val sColor = scoreColor(unified.overallScore)
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.5.dp, sColor.copy(alpha = 0.5f))
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("AfroWebServ Security Score", fontWeight = FontWeight.Bold, color = AfroTextInk)
                            Text(
                                "Confiance : ${unified.confidencePercent}% · ${unified.evaluatedDomainsCount}/${unified.totalDomainsCount} domaines évalués",
                                fontSize = 11.sp,
                                color = AfroTextMuted
                            )
                        }
                        Surface(
                            color = sColor.copy(alpha = 0.14f),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text(
                                "${unified.overallScore}/100",
                                fontSize = 22.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = sColor,
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                            )
                        }
                    }

                    unified.domains.forEach { d ->
                        Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(d.domain, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = AfroTextInk)
                                Text(
                                    d.score?.let { "$it/100" } ?: "Non évalué",
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = d.score?.let { scoreColor(it) } ?: AfroTextMuted
                                )
                            }
                            LinearProgressIndicator(
                                progress = { (d.score ?: 0) / 100f },
                                color = d.score?.let { scoreColor(it) } ?: Color(0xFFE0E0E0),
                                modifier = Modifier.fillMaxWidth().height(6.dp)
                            )
                        }
                    }

                    Text(
                        unified.methodologyNote,
                        fontSize = 11.sp,
                        color = AfroTextMuted
                    )

                    if (unified.missingControls.isNotEmpty()) {
                        Surface(
                            color = Color(0xFFFFF8E1),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                Text("Contrôles manquants :", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AfroOrange)
                                unified.missingControls.forEach { m ->
                                    Text("• $m", fontSize = 11.sp, color = AfroTextInk)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 1b. Multi-Control Site Posture Correlation (DEF-09)
        item {
            val corr = uiState.siteCorrelation
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Audit Multi-Contrôles Universel (Hôte / Infra)", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    Text(
                        "Enchaîne automatiquement sur tout équipement : Inventaire LAN -> Ports TCP -> TLS/DNS/SNMP -> En-têtes HTTP -> Snapshot Room & PDF.",
                        fontSize = 11.sp,
                        color = AfroTextMuted
                    )
                    Button(
                        onClick = onRunSiteCorrelation,
                        enabled = !corr.isRunning,
                        colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_run_site_correlation")
                    ) {
                        if (corr.isRunning) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                            Text("Corrélation sur ${corr.targetLabel}...")
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Lancer corrélation site complète")
                        }
                    }

                    if (corr.isRunning || corr.completedAtMs != null) {
                        LinearProgressIndicator(
                            progress = { corr.progressFraction },
                            color = AfroGreenPrimary,
                            modifier = Modifier.fillMaxWidth().height(6.dp)
                        )
                        corr.steps.forEach { st ->
                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                when (st.status) {
                                    CorrelationStepStatus.DONE -> Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AfroSuccess, modifier = Modifier.size(15.dp))
                                    CorrelationStepStatus.FAILED -> Icon(Icons.Default.Error, contentDescription = null, tint = AfroError, modifier = Modifier.size(15.dp))
                                    CorrelationStepStatus.RUNNING -> CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = AfroInfo)
                                    CorrelationStepStatus.SKIPPED -> Icon(Icons.Default.Warning, contentDescription = null, tint = AfroOrange, modifier = Modifier.size(15.dp))
                                    CorrelationStepStatus.PENDING -> Icon(Icons.Default.Security, contentDescription = null, tint = AfroTextMuted, modifier = Modifier.size(15.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(st.label, fontSize = 11.sp, color = AfroTextInk, modifier = Modifier.weight(1f))
                                if (st.detail.isNotBlank()) {
                                    Text(st.detail, fontSize = 10.sp, color = AfroTextMuted)
                                }
                            }
                        }
                    }

                    if (corr.consolidatedSummary.isNotBlank()) {
                        Surface(color = AfroSuccessContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(corr.consolidatedSummary, fontSize = 11.sp, color = AfroTextInk, modifier = Modifier.padding(10.dp))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = onExportPdf,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_corr_save_pdf")
                            ) {
                                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = Color(0xFFB71C1C), modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Enregistrer PDF", fontSize = 11.sp)
                            }
                            Button(
                                onClick = onSharePdf,
                                colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_corr_share_pdf")
                            ) {
                                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Partager PDF", fontSize = 11.sp)
                            }
                        }
                    }
                }
            }
        }

        // 2. Network Security Map (Section 6.2)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Hub, contentDescription = null, tint = AfroInfo)
                        Spacer(Modifier.width(8.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Carte Sécurité Réseau (Topologie)", fontWeight = FontWeight.Bold, color = AfroTextInk)
                            Text(
                                "Distingue Découvert (scan Room), Déclaré (sites Mikhmon) et Supposé (non scanné).",
                                fontSize = 11.sp,
                                color = AfroTextMuted
                            )
                        }
                    }

                    NetworkTopologyCanvas(
                        discoveredIps = hosts.take(10).map { h ->
                            Triple(h.ipAddress, h.isGateway || h.isMikroTik, h.dhcpStatus == "ROGUE_UNAUTHORIZED")
                        },
                        declaredRoutersCount = declaredRouters.size,
                        hasDiscoveredScan = hosts.isNotEmpty()
                    )

                    Row(horizontalArrangement = Arrangement.spacedBy(12.dp), verticalAlignment = Alignment.CenterVertically) {
                        LegendDot(AfroSuccess, "Découvert")
                        LegendDot(AfroInfo, "Déclaré (RouterOS)")
                        LegendDot(AfroError, "Alerte / Rogue")
                        LegendDot(Color(0xFF9E9E9E), "Supposé")
                    }

                    if (hosts.isEmpty() && declaredRouters.isEmpty()) {
                        Text(
                            "Aucun scan IP enregistré ni routeur déclaré. Lancez un Scan IP dans Outils ou configurez un site MikroTik.",
                            fontSize = 12.sp,
                            color = AfroTextMuted
                        )
                    } else {
                        hosts.take(6).forEach { h ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${h.ipAddress} ${if (h.hostName.isNotBlank()) "(${h.hostName})" else ""}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 12.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = AfroTextInk
                                    )
                                    Text(
                                        "Découvert · ${h.vendor.ifBlank { h.deviceType }} · Ports: ${h.openPortsCsv.ifBlank { "Aucun" }}",
                                        fontSize = 11.sp,
                                        color = if (h.dhcpStatus == "ROGUE_UNAUTHORIZED") AfroError else AfroTextMuted
                                    )
                                }
                                OutlinedButton(
                                    onClick = { onAuditHost(h.ipAddress) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Auditer", fontSize = 11.sp)
                                }
                            }
                        }
                        declaredRouters.filter { r -> hosts.none { it.ipAddress == r.ip } }.take(4).forEach { r ->
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${r.name} (${r.ip})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk)
                                    Text("Déclaré (inventaire Mikhmon, non scanné dans ce cycle)", fontSize = 11.sp, color = AfroInfo)
                                }
                                OutlinedButton(
                                    onClick = { onAuditHost(r.ip) },
                                    modifier = Modifier.heightIn(min = 48.dp)
                                ) {
                                    Text("Auditer", fontSize = 11.sp)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 3. Continuous Security Monitor Before/After Snapshot Diff
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Suivi Avant / Après (Surface & Posture)", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    Button(
                        onClick = onSaveSnapshot,
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_save_posture_snapshot")
                    ) {
                        Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Enregistrer snapshot actuel")
                    }

                    if (uiState.snapshots.size >= 2) {
                        val curr = uiState.snapshots[0]
                        val prev = uiState.snapshots[1]
                        val diff = SecurityPostureScorer.computeSnapshotDiff(
                            previousScore = prev.overallScore,
                            previousFindingsCount = prev.openFindingsCount,
                            previousPortsCsv = prev.openPortsSummary,
                            currentScore = curr.overallScore,
                            currentFindingsCount = curr.openFindingsCount,
                            currentPortsCsv = curr.openPortsSummary
                        )
                        Surface(
                            color = AfroInfoContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    "Différence entre les 2 derniers snapshots :",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp,
                                    color = AfroTextInk
                                )
                                Text(
                                    "Score : ${if (diff.scoreDelta >= 0) "+${diff.scoreDelta}" else "${diff.scoreDelta}"} pts · Constats ouverts : ${if (diff.findingsDelta >= 0) "+${diff.findingsDelta}" else "${diff.findingsDelta}"}",
                                    fontSize = 12.sp,
                                    color = AfroTextInk
                                )
                                if (diff.newlyOpenedPorts.isNotEmpty()) {
                                    Text("Nouveaux ports ouverts : ${diff.newlyOpenedPorts.joinToString()}", fontSize = 11.sp, color = AfroError)
                                }
                                if (diff.closedPorts.isNotEmpty()) {
                                    Text("Ports fermés : ${diff.closedPorts.joinToString()}", fontSize = 11.sp, color = AfroSuccess)
                                }
                            }
                        }
                    }

                    uiState.snapshots.take(5).forEach { snap ->
                        val dateStr = SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(Date(snap.createdAtMs))
                        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("$dateStr · ${snap.scopeName} (${snap.targetLabel})", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk)
                                Text("Score ${snap.overallScore}/100 · ${snap.openFindingsCount} constat(s) ouvert(s)", fontSize = 11.sp, color = AfroTextMuted)
                            }
                            IconButton(onClick = { onDeleteSnapshot(snap.id) }) {
                                Icon(Icons.Default.Delete, contentDescription = "Supprimer snapshot", tint = AfroTextMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun NetworkTopologyCanvas(
    discoveredIps: List<Triple<String, Boolean, Boolean>>,
    declaredRoutersCount: Int,
    hasDiscoveredScan: Boolean
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(170.dp)
            .background(Color(0xFFF7F9F8), RoundedCornerShape(12.dp))
    ) {
        Canvas(modifier = Modifier.fillMaxSize().padding(12.dp)) {
            val center = Offset(size.width / 2f, size.height / 2f)
            val radius = (minOf(size.width, size.height) / 2f) - 24.dp.toPx()

            // Central gateway node (Declared if no scan, Discovered if scan exists)
            val centerColor = if (hasDiscoveredScan) AfroSuccess else if (declaredRoutersCount > 0) AfroInfo else Color(0xFF9E9E9E)
            val nodeCount = discoveredIps.size.coerceAtLeast(if (declaredRoutersCount > 0) declaredRoutersCount.coerceAtMost(6) else 4)
            val dashEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f)

            for (i in 0 until nodeCount) {
                val angle = (2.0 * Math.PI * i / nodeCount) - Math.PI / 2.0
                val pt = Offset(
                    x = center.x + (radius * cos(angle)).toFloat(),
                    y = center.y + (radius * sin(angle)).toFloat()
                )
                val info = discoveredIps.getOrNull(i)
                val isAssumed = info == null
                val nodeColor = when {
                    info == null -> Color(0xFF9E9E9E)
                    info.third -> AfroError
                    info.second -> AfroInfo
                    else -> AfroSuccess
                }
                drawLine(
                    color = nodeColor.copy(alpha = 0.5f),
                    start = center,
                    end = pt,
                    strokeWidth = 2.dp.toPx(),
                    pathEffect = if (isAssumed) dashEffect else null
                )
                drawCircle(
                    color = nodeColor,
                    radius = 9.dp.toPx(),
                    center = pt,
                    style = if (isAssumed) Stroke(width = 2.dp.toPx()) else androidx.compose.ui.graphics.drawscope.Fill
                )
            }

            drawCircle(color = centerColor, radius = 15.dp.toPx(), center = center)
            drawCircle(color = Color.White, radius = 6.dp.toPx(), center = center)
        }
    }
}

@Composable
private fun LegendDot(color: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(modifier = Modifier.size(8.dp).background(color, RoundedCornerShape(4.dp)))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 10.sp, color = AfroTextMuted)
    }
}

@Composable
internal fun ScopeAndWorkerTab(
    uiState: SecurityAssessmentUiState,
    onSelectScope: (Long?) -> Unit,
    onSaveScope: (String, String, String, String, String, String, Boolean) -> Unit,
    onDeleteScope: (Long) -> Unit,
    onScopeCheckTargetChange: (String) -> Unit,
    onTestScopeValidation: () -> Unit,
    onSaveWorker: (String, String?, String) -> Unit,
    onTestWorkerHealth: () -> Unit,
    onSubmitWorkerJob: (String) -> Unit,
    onImportSarif: () -> Unit
) {
    var name by remember { mutableStateOf("") }
    var org by remember { mutableStateOf("") }
    var cidrs by remember { mutableStateOf("192.168.88.0/24") }
    var domains by remember { mutableStateOf("") }
    var ports by remember { mutableStateOf("22,53,80,123,161,443,8080,8291,8443,8728,8729") }
    var approver by remember { mutableStateOf("") }
    var allowPrivate by remember { mutableStateOf(true) }

    var gwUrl by remember(uiState.workerConfig.gatewayUrl) { mutableStateOf(uiState.workerConfig.gatewayUrl) }
    var gwToken by remember { mutableStateOf("") }
    var gwProfile by remember(uiState.workerConfig.workerProfile) { mutableStateOf(uiState.workerConfig.workerProfile) }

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
                    Text("Périmètres autorisés (Gouvernance & SSRF)", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    Text(
                        "Toute vérification active est bloquée hors périmètre (loopback, link-local, métadonnées cloud et Internet non déclaré refusés).",
                        fontSize = 11.sp,
                        color = AfroTextMuted
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        item {
                            FilterChip(
                                selected = uiState.selectedScopeId == null,
                                onClick = { onSelectScope(null) },
                                label = { Text("LAN privé seul") }
                            )
                        }
                        items(uiState.scopes, key = { it.id }) { sc ->
                            FilterChip(
                                selected = uiState.selectedScopeId == sc.id,
                                onClick = { onSelectScope(sc.id) },
                                label = { Text(sc.name) }
                            )
                        }
                    }

                    uiState.scopes.firstOrNull { it.id == uiState.selectedScopeId }?.let { active ->
                        Surface(color = AfroInfoContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                            Row(modifier = Modifier.padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${active.name} (${active.organization.ifBlank { "Site" }})", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                                    Text("CIDR: ${active.authorizedCidrsCsv.ifBlank { "—" }} · Domaines: ${active.authorizedDomainsCsv.ifBlank { "—" }}", fontSize = 11.sp)
                                }
                                IconButton(onClick = { onDeleteScope(active.id) }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Supprimer périmètre", tint = AfroError, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    Text("Tester la validation SSRF / Périmètre", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = AfroTextInk)
                    OutlinedTextField(
                        value = uiState.scopeCheckTarget,
                        onValueChange = onScopeCheckTargetChange,
                        label = { Text("Cible à tester (IP, URL ou domaine)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("sec_scope_test_input")
                    )
                    OutlinedButton(
                        onClick = onTestScopeValidation,
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_test_ssrf_scope")
                    ) {
                        Icon(Icons.Default.Verified, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Vérifier autorisation & blocage SSRF")
                    }
                    uiState.lastScopeValidation?.let { res ->
                        Surface(
                            color = if (res.allowed) AfroSuccessContainer else AfroErrorContainer,
                            shape = RoundedCornerShape(8.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = if (res.allowed) {
                                    "AUTORISÉ (${res.matchedRule}) · IPs: ${res.resolvedIps.joinToString()}"
                                } else {
                                    "REFUSÉ : ${res.rejectionReason}"
                                },
                                fontSize = 11.sp,
                                color = AfroTextInk,
                                modifier = Modifier.padding(8.dp)
                            )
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
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Créer un périmètre autorisé", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nom (ex: Agence Ouaga)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = org, onValueChange = { org = it }, label = { Text("Client / Organisation", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = cidrs, onValueChange = { cidrs = it }, label = { Text("CIDRs autorisés (virgules)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = domains, onValueChange = { domains = it }, label = { Text("Domaines autorisés (ex: *.client.bf)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = ports, onValueChange = { ports = it }, label = { Text("Ports autorisés", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    OutlinedTextField(value = approver, onValueChange = { approver = it }, label = { Text("Responsable signataire", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                        Text("Autoriser le LAN privé local", modifier = Modifier.weight(1f), fontSize = 12.sp, color = AfroTextInk)
                        Switch(checked = allowPrivate, onCheckedChange = { allowPrivate = it })
                    }
                    Button(
                        onClick = { onSaveScope(name, org, cidrs, domains, ports, approver, allowPrivate) },
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_save_audit_scope")
                    ) {
                        Text("Enregistrer le périmètre")
                    }
                }
            }
        }

        // Section 4.1 Isolated Worker Gateway & SARIF import
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Passerelle Workers Isolés (Optionnel · Section 4.1)", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    Text(
                        "Connecteur HTTPS léger vers un backend d'audit autorisé (aucun binaire lourd dans l'APK). Jeton stocké chiffré via Android Keystore.",
                        fontSize = 11.sp,
                        color = AfroTextMuted
                    )
                    OutlinedTextField(
                        value = gwUrl,
                        onValueChange = { gwUrl = it },
                        label = { Text("URL passerelle HTTPS (ex: https://secops.domaine.bf)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = gwToken,
                        onValueChange = { gwToken = it },
                        label = { Text("Jeton Bearer (laisser vide pour conserver)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(listOf("PASSIVE_BASELINE", "EXTERNAL_TLS_HEADERS", "MIKROTIK_COMPLIANCE")) { prof ->
                            FilterChip(
                                selected = gwProfile == prof,
                                onClick = { gwProfile = prof },
                                label = { Text(prof, fontSize = 10.sp) }
                            )
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = { onSaveWorker(gwUrl, gwToken.takeIf { it.isNotBlank() }, gwProfile) },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Sauver", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onTestWorkerHealth,
                            enabled = !uiState.isSubmittingWorkerJob,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Text("Tester santé", fontSize = 12.sp)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = { onSubmitWorkerJob(uiState.scopeCheckTarget) },
                            enabled = !uiState.isSubmittingWorkerJob,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroInfo),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Soumettre job", fontSize = 12.sp)
                        }
                        OutlinedButton(
                            onClick = onImportSarif,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_import_sarif")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer SARIF", fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun GuardianTab(
    uiState: SecurityAssessmentUiState,
    onSelectSite: (String) -> Unit,
    onSelectProfile: (GuardianProfile) -> Unit,
    onRunLive: () -> Unit,
    onRscTextChange: (String) -> Unit,
    onImportRscFile: () -> Unit,
    onRunRscAudit: () -> Unit
) {
    val clipboard = LocalClipboardManager.current
    val liveSites = uiState.mikrotikSites.filter { it.ip.isNotBlank() }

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
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Router, contentDescription = null, tint = Color(0xFFB71C1C))
                        Spacer(Modifier.width(8.dp))
                        Text("MikroTik Security Guardian (Lecture seule)", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    }
                    Text(
                        "Audite services en clair, ACLs, compte admin, ordre pare-feu WAN, DNS, MNDP, SNMP et Hotspot. Aucune modification automatique appliquée.",
                        fontSize = 11.sp,
                        color = AfroTextMuted
                    )

                    Text("Profil d'audit :", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk)
                    LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        items(GuardianProfile.entries) { prof ->
                            FilterChip(
                                selected = uiState.guardianProfile == prof,
                                onClick = { onSelectProfile(prof) },
                                label = { Text(prof.label, fontSize = 11.sp) }
                            )
                        }
                    }

                    Text("Routeur MikroTik enregistré :", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk)
                    if (liveSites.isEmpty()) {
                        Text("Aucun routeur avec IP configurée. Ajoutez-en un à l'Accueil ou utilisez l'audit .rsc ci-dessous.", fontSize = 11.sp, color = AfroTextMuted)
                    } else {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            items(liveSites, key = { it.id }) { site ->
                                FilterChip(
                                    selected = uiState.selectedSiteId == site.id,
                                    onClick = { onSelectSite(site.id) },
                                    label = { Text("${site.name} (${site.ip})", fontSize = 11.sp) }
                                )
                            }
                        }
                        Button(
                            onClick = onRunLive,
                            enabled = !uiState.isAuditingGuardian,
                            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFFB71C1C)),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_guardian_live_audit")
                        ) {
                            if (uiState.isAuditingGuardian) {
                                CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Security, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text("Auditer ce routeur (API lecture seule)")
                        }
                    }
                }
            }
        }

        // Offline .rsc inspection
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Audit hors-ligne d'un export .rsc (secrets expurgés)", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    OutlinedTextField(
                        value = uiState.rscInputText,
                        onValueChange = onRscTextChange,
                        label = { Text("Contenu /export RouterOS (.rsc)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 3,
                        maxLines = 6,
                        modifier = Modifier.fillMaxWidth().testTag("guardian_rsc_input")
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = onImportRscFile,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_import_rsc")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Importer .rsc", fontSize = 12.sp)
                        }
                        Button(
                            onClick = onRunRscAudit,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_run_rsc_audit")
                        ) {
                            Text("Analyser .rsc", fontSize = 12.sp)
                        }
                    }
                }
            }
        }

        uiState.guardianReport?.let { rep ->
            if (rep.error == null) {
                item {
                    val col = scoreColor(rep.score)
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.5.dp, col.copy(alpha = 0.5f))
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${rep.targetLabel} · ${rep.profile.label}", fontWeight = FontWeight.Bold, color = AfroTextInk)
                                    Text(rep.sourceMode, fontSize = 11.sp, color = AfroTextMuted)
                                }
                                Text("${rep.score}/100", fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = col)
                            }
                            if (rep.cveAdvisoryNotice.isNotBlank()) {
                                Text(rep.cveAdvisoryNotice, fontSize = 11.sp, color = AfroInfo)
                            }
                        }
                    }
                }

                items(rep.checks, key = { it.ruleId }) { chk ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline)
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Text("${chk.ruleId} · ${chk.title}", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk, modifier = Modifier.weight(1f))
                                GuardianStatusBadge(chk.status)
                            }
                            Text("Preuve : ${chk.evidence}", fontSize = 11.sp, color = AfroTextMuted, fontFamily = JetBrainsMonoFontFamily)
                            Text("Action : ${chk.remediation}", fontSize = 12.sp, color = AfroGreenPrimary)
                        }
                    }
                }

                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color(0xFFF3F6F4)),
                        border = BorderStroke(1.dp, AfroOutline)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = AfroOrange, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Script de durcissement proposé (aperçu uniquement)", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk)
                            }
                            Text(
                                rep.hardeningPreviewScript,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = AfroTextInk
                            )
                            Button(
                                onClick = { clipboard.setText(AnnotatedString(rep.hardeningPreviewScript)) },
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Copier script (après /system backup save)")
                            }
                        }
                    }
                }
            }
        }
    }
}
