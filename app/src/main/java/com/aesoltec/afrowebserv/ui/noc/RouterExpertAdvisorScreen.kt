package com.aesoltec.afrowebserv.ui.noc

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.ExpertAdvisorReport
import com.aesoltec.afrowebserv.data.routeros.ExpertFinding
import com.aesoltec.afrowebserv.data.routeros.ExpertSeverity
import com.aesoltec.afrowebserv.data.routeros.RouterExpertAdvisor
import com.aesoltec.afrowebserv.data.telemetry.FieldLogRepository
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDeep
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RouterExpertAdvisorScreen(
    initialSiteId: String = "",
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val repo = remember { MikhmonRepository(context) }
    val fieldLogRepo = remember { FieldLogRepository.getInstance(context) }

    val configuredSites = remember { repo.getSites().filter { it.ip.isNotBlank() } }
    var selectedSite by remember {
        mutableStateOf(
            configuredSites.firstOrNull { it.id == initialSiteId }
                ?: configuredSites.firstOrNull { it.id == repo.getSelectedSiteId() }
                ?: configuredSites.firstOrNull()
        )
    }

    var isAnalyzing by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<ExpertAdvisorReport?>(null) }
    var selectedCategory by remember { mutableStateOf<String?>(null) }
    var pendingFix by remember { mutableStateOf<ExpertFinding?>(null) }
    var isApplyingFix by remember { mutableStateOf(false) }

    BackHandler { onNavigateBack() }

    fun runAnalysis(site: MikhmonSite) {
        isAnalyzing = true
        scope.launch {
            val res = RouterExpertAdvisor.analyzeRouter(
                host = site.ip,
                port = site.port,
                user = site.user,
                pass = site.pass,
                useTls = site.useTls || site.port == 8729
            )
            report = res
            selectedCategory = null
            isAnalyzing = false
        }
    }

    LaunchedEffect(selectedSite?.id) {
        val site = selectedSite
        if (site != null && report == null) {
            runAnalysis(site)
        }
    }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Assistant Diagnostic RouterOS",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "Moteur de corrélation 100% hors-ligne",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("btn_expert_advisor_back")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AfroGreenPrimary)
            )
        },
        modifier = modifier.testTag("router_expert_advisor_screen")
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Router Selector & Run Analysis
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Text(
                            text = "Routeur cible à auditer",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = AfroTextInk
                        )

                        if (configuredSites.isEmpty()) {
                            Text(
                                text = "Aucun routeur MikroTik avec IP renseignée. Ajoutez un site sur l'écran Accueil.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AfroError
                            )
                        } else {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                configuredSites.forEach { s ->
                                    FilterChip(
                                        selected = s.id == selectedSite?.id,
                                        onClick = {
                                            selectedSite = s
                                            report = null
                                        },
                                        label = {
                                            Text(
                                                "${s.name} (${s.ip}:${s.port})",
                                                fontSize = 12.sp,
                                                fontFamily = JetBrainsMonoFontFamily
                                            )
                                        },
                                        colors = FilterChipDefaults.filterChipColors(
                                            selectedContainerColor = AfroGreenContainer,
                                            selectedLabelColor = AfroGreenDark
                                        )
                                    )
                                }
                            }

                            Button(
                                onClick = { selectedSite?.let { runAnalysis(it) } },
                                enabled = !isAnalyzing && selectedSite != null,
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_run_expert_analysis")
                            ) {
                                if (isAnalyzing) {
                                    CircularProgressIndicator(
                                        color = Color.White,
                                        modifier = Modifier.size(18.dp),
                                        strokeWidth = 2.dp
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Corrélation CPU / DHCP / Routes / Logs…")
                                } else {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Lancer l'analyse experte", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }
            }

            // 2. Report Summary Banner
            val currentReport = report
            if (currentReport != null) {
                item {
                    if (!currentReport.reachable) {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = AfroErrorContainer),
                            border = BorderStroke(1.dp, AfroError.copy(alpha = 0.4f)),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Text("Routeur injoignable", fontWeight = FontWeight.Bold, color = AfroError)
                                Text(
                                    text = currentReport.errorMessage ?: "Échec de connexion",
                                    fontSize = 12.sp,
                                    color = AfroTextInk
                                )
                            }
                        }
                    } else {
                        val critCount = currentReport.findings.count { it.severity == ExpertSeverity.CRITICAL }
                        val warnCount = currentReport.findings.count { it.severity == ExpertSeverity.WARNING }
                        Card(
                            shape = RoundedCornerShape(20.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .background(
                                        Brush.verticalGradient(listOf(AfroGreenDeep, AfroGreenPrimary)),
                                        shape = RoundedCornerShape(20.dp)
                                    )
                                    .padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = currentReport.routerName,
                                            color = Color.White,
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 17.sp
                                        )
                                        Text(
                                            text = "${currentReport.boardName} · RouterOS ${currentReport.rosVersion} · Uptime ${currentReport.uptime}",
                                            color = Color.White.copy(alpha = 0.8f),
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp
                                        )
                                    }
                                    Surface(
                                        color = Color.White.copy(alpha = 0.18f),
                                        shape = RoundedCornerShape(14.dp)
                                    ) {
                                        Text(
                                            text = "${currentReport.healthScore}/100",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontWeight = FontWeight.ExtraBold,
                                            fontSize = 20.sp,
                                            color = if (currentReport.healthScore >= 80) Color(0xFF8CFFBE) else Color(0xFFFFE082),
                                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp)
                                        )
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    ExpertKpiChip("CPU", "${currentReport.cpuLoadPct}%", Modifier.weight(1f))
                                    ExpertKpiChip("RAM Libre", "${currentReport.freeMemoryPct}%", Modifier.weight(1f))
                                    ExpertKpiChip("Critiques", "$critCount", Modifier.weight(1f))
                                    ExpertKpiChip("Avert.", "$warnCount", Modifier.weight(1f))
                                }

                                OutlinedButton(
                                    onClick = {
                                        val site = selectedSite
                                        val arr = JSONArray()
                                        currentReport.findings.forEach { f ->
                                            arr.put(
                                                JSONObject().apply {
                                                    put("id", f.id)
                                                    put("severity", f.severity.name)
                                                    put("confidence", f.confidencePercent)
                                                    put("title", f.title)
                                                }
                                            )
                                        }
                                        val topSummary = currentReport.findings.firstOrNull()?.title ?: "Analyse complète"
                                        scope.launch(Dispatchers.IO) {
                                            fieldLogRepo.logRouterExpertAudit(
                                                siteId = site?.id.orEmpty(),
                                                siteName = site?.name ?: currentReport.routerName,
                                                routerHost = currentReport.host,
                                                healthScore = currentReport.healthScore,
                                                criticalCount = critCount,
                                                warningCount = warnCount,
                                                summary = topSummary,
                                                detailsJson = arr.toString()
                                            )
                                        }
                                        Toast.makeText(
                                            context,
                                            "Rapport enregistré dans le Journal Terrain (Room)",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    },
                                    colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                    border = BorderStroke(1.dp, Color.White.copy(alpha = 0.65f)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .heightIn(min = 48.dp)
                                        .testTag("btn_save_expert_to_room")
                                ) {
                                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Enregistrer dans Journal Terrain (Room)", fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                if (currentReport.reachable && currentReport.findings.isNotEmpty()) {
                    // Category Filter Strip
                    val cats = currentReport.findings.map { it.category }.distinct()
                    item {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            FilterChip(
                                selected = selectedCategory == null,
                                onClick = { selectedCategory = null },
                                label = { Text("Tous (${currentReport.findings.size})", fontSize = 12.sp) }
                            )
                            cats.forEach { cat ->
                                FilterChip(
                                    selected = selectedCategory == cat,
                                    onClick = { selectedCategory = if (selectedCategory == cat) null else cat },
                                    label = { Text(cat, fontSize = 12.sp) }
                                )
                            }
                        }
                    }

                    val displayed = currentReport.findings.filter {
                        selectedCategory == null || it.category == selectedCategory
                    }
                    items(displayed, key = { it.id }) { finding ->
                        ExpertFindingCard(
                            finding = finding,
                            onRequestFix = { pendingFix = finding }
                        )
                    }
                }
            }
        }
    }

    pendingFix?.let { fix ->
        AlertDialog(
            onDismissRequest = { if (!isApplyingFix) pendingFix = null },
            title = { Text("Confirmer le correctif RouterOS") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(fix.title, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    Text("Commande qui sera exécutée sur ${selectedSite?.ip} :", fontSize = 12.sp, color = AfroTextMuted)
                    Surface(
                        color = Color(0xFF0F172A),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = fix.cliPreview ?: fix.fixSentence?.joinToString(" ").orEmpty(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFF8CFFBE),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isApplyingFix,
                    onClick = {
                        val site = selectedSite ?: return@Button
                        val cmd = fix.fixSentence ?: return@Button
                        isApplyingFix = true
                        scope.launch {
                            val (ok, msg) = RouterExpertAdvisor.applyFixCommand(
                                host = site.ip,
                                port = site.port,
                                user = site.user,
                                pass = site.pass,
                                useTls = site.useTls || site.port == 8729,
                                sentence = cmd
                            )
                            isApplyingFix = false
                            pendingFix = null
                            Toast.makeText(context, msg, Toast.LENGTH_LONG).show()
                            if (ok) runAnalysis(site)
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary)
                ) {
                    Text(if (isApplyingFix) "Application…" else "Appliquer")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isApplyingFix,
                    onClick = { pendingFix = null }
                ) {
                    Text("Annuler")
                }
            }
        )
    }
}

@Composable
private fun ExpertKpiChip(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = Color.White.copy(alpha = 0.14f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)) {
            Text(label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.75f))
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 13.sp,
                color = Color.White
            )
        }
    }
}

@Composable
private fun ExpertFindingCard(
    finding: ExpertFinding,
    onRequestFix: () -> Unit
) {
    var showCliPreview by remember { mutableStateOf(false) }

    val (bg, fg, icon) = when (finding.severity) {
        ExpertSeverity.CRITICAL -> Triple(AfroErrorContainer, AfroError, Icons.Default.ErrorOutline)
        ExpertSeverity.WARNING -> Triple(AfroGoldContainer, AfroGoldDark, Icons.Default.WarningAmber)
        ExpertSeverity.INFO -> Triple(AfroInfoContainer, AfroInfo, Icons.Default.Psychology)
        ExpertSeverity.OK -> Triple(AfroSuccessContainer, AfroSuccess, Icons.Default.CheckCircle)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("expert_finding_${finding.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        ) {
                            Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(14.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(finding.severity.label, fontSize = 10.sp, fontWeight = FontWeight.Bold, color = fg)
                        }
                    }
                    Surface(color = AfroInfoContainer, shape = RoundedCornerShape(8.dp)) {
                        Text(
                            text = finding.category,
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AfroInfo,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 4.dp)
                        )
                    }
                }

                Text(
                    text = "Confiance ${finding.confidencePercent}%",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 11.sp,
                    color = AfroGreenPrimary
                )
            }

            Text(
                text = finding.title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = AfroTextInk
            )

            Text(
                text = finding.rootCause,
                style = MaterialTheme.typography.bodySmall,
                color = AfroTextInk
            )

            if (finding.evidence.isNotEmpty()) {
                Surface(
                    color = Color(0xFFF6F8FA),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(3.dp)
                    ) {
                        Text("Preuves corrélées :", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AfroTextMuted)
                        finding.evidence.forEach { ev ->
                            Text("• $ev", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextInk)
                        }
                    }
                }
            }

            Text(
                text = "Action recommandée : ${finding.recommendation}",
                fontSize = 12.sp,
                fontWeight = FontWeight.Medium,
                color = AfroGreenDark
            )

            if (finding.cliPreview != null || finding.fixSentence != null) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (finding.cliPreview != null) {
                        OutlinedButton(
                            onClick = { showCliPreview = !showCliPreview },
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (showCliPreview) "Masquer CLI" else "Aperçu CLI", fontSize = 12.sp)
                        }
                    }
                    if (finding.fixSentence != null) {
                        Button(
                            onClick = onRequestFix,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_apply_fix_${finding.id}")
                        ) {
                            Icon(Icons.Default.Build, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(finding.fixLabel ?: "Appliquer correctif", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                }

                AnimatedVisibility(visible = showCliPreview && finding.cliPreview != null) {
                    Surface(
                        color = Color(0xFF0F172A),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = finding.cliPreview.orEmpty(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFF8CFFBE),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }
        }
    }
}
