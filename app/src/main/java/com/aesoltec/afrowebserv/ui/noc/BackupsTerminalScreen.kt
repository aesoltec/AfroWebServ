package com.aesoltec.afrowebserv.ui.noc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.CompareArrows
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.TabRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.BackupSnapshotMeta
import com.aesoltec.afrowebserv.data.routeros.ComprehensiveReport
import com.aesoltec.afrowebserv.data.routeros.DiffLine
import com.aesoltec.afrowebserv.data.routeros.DiffLineKind
import com.aesoltec.afrowebserv.data.routeros.RouterBackupEngine
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import com.aesoltec.afrowebserv.data.routeros.RouterWatchdogService
import com.aesoltec.afrowebserv.data.routeros.WatchdogStore
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun BackupsTerminalScreen(
    site: MikhmonSite,
    initialTab: Int = 0,
    onNavigateBack: () -> Unit,
    onExportJson: (jsonText: String, filename: String) -> Unit = { _, _ -> },
    onExportCsv: (csvText: String, filename: String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(initialTab) }
    val tabs = listOf("Backups & Diff", "Terminal", "Watchdog")

    // Backups & Reports state
    var snapshots by remember { mutableStateOf(RouterBackupEngine.listSnapshots(context, site.name)) }
    var isBackingUp by remember { mutableStateOf(false) }
    var backupMsg by remember { mutableStateOf<String?>(null) }
    var isGeneratingReport by remember { mutableStateOf(false) }
    var latestReport by remember { mutableStateOf<ComprehensiveReport?>(null) }
    var reportMsg by remember { mutableStateOf<String?>(null) }
    var diffLines by remember { mutableStateOf<List<DiffLine>?>(null) }
    var showDiffDialog by remember { mutableStateOf(false) }

    // Terminal state
    var cmdInput by remember { mutableStateOf("/system/resource/print") }
    var terminalOutput by remember { mutableStateOf("Prêt. Saisissez une commande API RouterOS ou choisissez une macro.") }
    var isRunningCmd by remember { mutableStateOf(false) }
    var confirmReboot by remember { mutableStateOf(false) }

    // Watchdog state
    var wdActive by remember { mutableStateOf(WatchdogStore.isEnabled(context)) }
    var cpuLimit by remember { mutableStateOf(WatchdogStore.getCpuThreshold(context).toString()) }
    var ramLimit by remember { mutableStateOf(WatchdogStore.getRamThreshold(context).toString()) }
    var intervalSec by remember { mutableStateOf(WatchdogStore.getIntervalSeconds(context).toString()) }
    var alerts by remember { mutableStateOf(WatchdogStore.getAlerts(context)) }

    fun execTerminal(words: List<String>) {
        isRunningCmd = true
        terminalOutput = "Exécution : ${words.joinToString(" ")} …"
        scope.launch {
            val client = RouterOsApiClient.forSite(site)
            if (!client.connectAndLogin(site.user, site.pass)) {
                terminalOutput = "ERREUR : Impossible de se connecter à ${site.ip}:${site.port}"
            } else {
                val cmd = words.first()
                if (cmd.endsWith("/print")) {
                    val rows = client.queryMaps(cmd)
                    terminalOutput = if (rows.isEmpty()) {
                        "(Aucun résultat)"
                    } else {
                        rows.take(40).joinToString("\n---\n") { map ->
                            map.entries.filter { it.key != ".id" }.joinToString(" | ") { "${it.key}=${it.value}" }
                        }
                    }
                } else {
                    val (ok, msg) = client.executeRawSentence(words)
                    terminalOutput = if (ok) "✓ Succès : $msg" else "✗ Trap/Erreur : $msg"
                }
            }
            client.close()
            isRunningCmd = false
        }
    }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Backups, Terminal & Watchdog", color = Color.White, style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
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
        modifier = modifier.testTag("backups_terminal_screen")
    ) { innerPadding ->
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            TabRow(selectedTabIndex = selectedTab, containerColor = Color.White, contentColor = AfroGreenPrimary) {
                tabs.forEachIndexed { idx, label ->
                    Tab(
                        selected = selectedTab == idx,
                        onClick = { selectedTab = idx },
                        text = { Text(label, fontSize = 12.sp, fontWeight = if (selectedTab == idx) FontWeight.Bold else FontWeight.Medium) }
                    )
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
                                onClick = {
                                    isBackingUp = true
                                    backupMsg = null
                                    scope.launch {
                                        val (ok, msg) = RouterBackupEngine.captureLiveSnapshot(
                                            context = context,
                                            routerKey = site.name,
                                            host = site.ip,
                                            port = site.port,
                                            user = site.user,
                                            pass = site.pass,
                                            alsoSaveOnRouter = true
                                        )
                                        backupMsg = if (ok) "✓ $msg" else "✗ $msg"
                                        snapshots = RouterBackupEngine.listSnapshots(context, site.name)
                                        isBackingUp = false
                                    }
                                },
                                enabled = !isBackingUp,
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_capture_snapshot")
                            ) {
                                if (isBackingUp) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Sauvegarde en cours…")
                                } else {
                                    Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Capturer un snapshot .rsc + .backup", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        // Comprehensive Network Backup & Configuration Report (JSON / CSV)
                        item {
                            val safeSiteName = site.name.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "mikrotik" }
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth().testTag("card_comprehensive_report")
                            ) {
                                Column(
                                    modifier = Modifier.padding(14.dp),
                                    verticalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(
                                            Icons.Default.Download,
                                            contentDescription = null,
                                            tint = AfroGreenPrimary,
                                            modifier = Modifier.size(20.dp)
                                        )
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "Rapport complet (JSON / CSV)",
                                                fontWeight = FontWeight.Bold,
                                                color = AfroTextInk,
                                                fontSize = 14.sp
                                            )
                                            Text(
                                                "23 sections réseau · mots de passe masqués",
                                                color = AfroTextMuted,
                                                fontSize = 11.sp
                                            )
                                        }
                                    }

                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                                    ) {
                                        Button(
                                            onClick = {
                                                isGeneratingReport = true
                                                reportMsg = null
                                                scope.launch {
                                                    val report = RouterBackupEngine.generateComprehensiveReport(
                                                        host = site.ip,
                                                        port = site.port,
                                                        user = site.user,
                                                        pass = site.pass,
                                                        fallbackName = site.name
                                                    )
                                                    isGeneratingReport = false
                                                    if (report.reachable) {
                                                        latestReport = report
                                                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(Date())
                                                        reportMsg = "✓ Rapport prêt : ${report.totalEntries} entrées sur ${report.sectionCounts.count { it.value > 0 }} sections actives."
                                                        onExportJson(report.json, "rapport_${safeSiteName}_$stamp.json")
                                                    } else {
                                                        reportMsg = "✗ ${report.errorMessage ?: "Routeur injoignable"}"
                                                    }
                                                }
                                            },
                                            enabled = !isGeneratingReport,
                                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_export_report_json")
                                        ) {
                                            if (isGeneratingReport) {
                                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                            } else {
                                                Icon(Icons.Default.DataObject, contentDescription = null, modifier = Modifier.size(18.dp))
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("JSON", fontWeight = FontWeight.Bold)
                                            }
                                        }

                                        OutlinedButton(
                                            onClick = {
                                                val cached = latestReport
                                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(Date())
                                                if (cached != null && cached.reachable) {
                                                    onExportCsv(cached.csv, "rapport_${safeSiteName}_$stamp.csv")
                                                } else {
                                                    isGeneratingReport = true
                                                    reportMsg = null
                                                    scope.launch {
                                                        val report = RouterBackupEngine.generateComprehensiveReport(
                                                            host = site.ip,
                                                            port = site.port,
                                                            user = site.user,
                                                            pass = site.pass,
                                                            fallbackName = site.name
                                                        )
                                                        isGeneratingReport = false
                                                        if (report.reachable) {
                                                            latestReport = report
                                                            reportMsg = "✓ Rapport prêt : ${report.totalEntries} entrées sur ${report.sectionCounts.count { it.value > 0 }} sections actives."
                                                            onExportCsv(report.csv, "rapport_${safeSiteName}_$stamp.csv")
                                                        } else {
                                                            reportMsg = "✗ ${report.errorMessage ?: "Routeur injoignable"}"
                                                        }
                                                    }
                                                }
                                            },
                                            enabled = !isGeneratingReport,
                                            shape = RoundedCornerShape(10.dp),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_export_report_csv")
                                        ) {
                                            Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(18.dp))
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text("CSV", fontWeight = FontWeight.Bold)
                                        }
                                    }

                                    if (reportMsg != null) {
                                        Surface(
                                            color = if (reportMsg!!.startsWith("✓")) AfroInfoContainer else AfroErrorContainer,
                                            shape = RoundedCornerShape(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Text(
                                                text = reportMsg ?: "",
                                                fontSize = 11.sp,
                                                color = if (reportMsg!!.startsWith("✓")) AfroInfo else AfroError,
                                                modifier = Modifier.padding(8.dp)
                                            )
                                        }
                                    }

                                    latestReport?.takeIf { it.reachable }?.let { rep ->
                                        FlowRow(
                                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                                            verticalArrangement = Arrangement.spacedBy(6.dp)
                                        ) {
                                            listOf(
                                                "Interfaces" to (rep.sectionCounts["interfaces"] ?: 0),
                                                "IP" to (rep.sectionCounts["ip_addresses"] ?: 0),
                                                "DHCP" to (rep.sectionCounts["dhcp_leases"] ?: 0),
                                                "Hotspot" to (rep.sectionCounts["hotspot_users"] ?: 0),
                                                "Firewall" to ((rep.sectionCounts["firewall_filter"] ?: 0) + (rep.sectionCounts["firewall_nat"] ?: 0)),
                                                "Routes" to (rep.sectionCounts["routes"] ?: 0),
                                                "PPP" to (rep.sectionCounts["ppp_secrets"] ?: 0)
                                            ).forEach { (label, count) ->
                                                Surface(
                                                    color = AfroGreenContainer,
                                                    shape = RoundedCornerShape(8.dp)
                                                ) {
                                                    Text(
                                                        text = "$label: $count",
                                                        fontFamily = JetBrainsMonoFontFamily,
                                                        fontSize = 10.sp,
                                                        fontWeight = FontWeight.Bold,
                                                        color = AfroGreenPrimary,
                                                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                                                    )
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Automated Background Backup Scheduler & Retention Policies
                        item {
                            BackupSchedulerCard(
                                onSnapshotsChanged = {
                                    snapshots = RouterBackupEngine.listSnapshots(context, site.name)
                                }
                            )
                        }

                        if (backupMsg != null) {
                            item {
                                Surface(
                                    color = if (backupMsg!!.startsWith("✓")) AfroSuccessContainer else AfroErrorContainer,
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(backupMsg ?: "", fontSize = 12.sp, color = AfroTextInk, modifier = Modifier.padding(10.dp))
                                }
                            }
                        }

                        if (snapshots.size >= 2) {
                            item {
                                OutlinedButton(
                                    onClick = {
                                        val newer = RouterBackupEngine.readSnapshot(snapshots[0])
                                        val older = RouterBackupEngine.readSnapshot(snapshots[1])
                                        diffLines = RouterBackupEngine.computeDiff(older, newer)
                                        showDiffDialog = true
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.AutoMirrored.Filled.CompareArrows, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Comparer les 2 derniers snapshots (Diff)")
                                }
                            }
                        }

                        if (snapshots.isEmpty()) {
                            item {
                                Text("Aucun snapshot enregistré pour ${site.name}.", color = AfroTextMuted, fontSize = 13.sp)
                            }
                        } else {
                            items(snapshots, key = { it.id }) { snap: BackupSnapshotMeta ->
                                val baseName = snap.file.nameWithoutExtension
                                Card(
                                    shape = RoundedCornerShape(14.dp),
                                    colors = CardDefaults.cardColors(containerColor = Color.White),
                                    border = BorderStroke(1.dp, AfroOutline),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(snap.file.name, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AfroTextInk)
                                                Text("${snap.timestampLabel} · ${snap.sizeBytes} octets", fontSize = 11.sp, color = AfroTextMuted)
                                            }
                                            IconButton(onClick = {
                                                RouterBackupEngine.deleteSnapshot(snap)
                                                snapshots = RouterBackupEngine.listSnapshots(context, site.name)
                                            }) {
                                                Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = AfroError)
                                            }
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                            OutlinedButton(
                                                onClick = {
                                                    val json = RouterBackupEngine.exportSnapshotAsJson(snap)
                                                    onExportJson(json, "$baseName.json")
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.DataObject, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Export JSON", fontSize = 12.sp)
                                            }
                                            OutlinedButton(
                                                onClick = {
                                                    val csv = RouterBackupEngine.exportSnapshotAsCsv(snap)
                                                    onExportCsv(csv, "$baseName.csv")
                                                },
                                                shape = RoundedCornerShape(8.dp),
                                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                            ) {
                                                Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Export CSV", fontSize = 12.sp)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }

                    1 -> {
                        item {
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    Text("Macros rapides en 1 clic", fontWeight = FontWeight.Bold, color = AfroGreenPrimary)
                                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        FilterChip(selected = false, onClick = { execTerminal(listOf("/ip/dns/cache/flush")) }, label = { Text("Vider DNS") })
                                        FilterChip(selected = false, onClick = { execTerminal(listOf("/log/print")) }, label = { Text("Logs récents") })
                                        FilterChip(selected = false, onClick = { execTerminal(listOf("/ip/hotspot/active/print")) }, label = { Text("Actifs Hotspot") })
                                        FilterChip(selected = false, onClick = { execTerminal(listOf("/interface/print")) }, label = { Text("Interfaces") })
                                        FilterChip(selected = false, onClick = { execTerminal(listOf("/ip/route/print")) }, label = { Text("Routes") })
                                        FilterChip(selected = false, onClick = { confirmReboot = true }, label = { Text("Reboot", color = AfroError) })
                                    }
                                }
                            }
                        }

                        item {
                            OutlinedTextField(
                                value = cmdInput,
                                onValueChange = { cmdInput = it },
                                label = { Text("Commande API RouterOS (ex: /ip/address/print)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    val tokens = cmdInput.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                                    if (tokens.isNotEmpty()) execTerminal(tokens)
                                },
                                enabled = !isRunningCmd,
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Exécuter la commande", fontWeight = FontWeight.Bold)
                            }
                        }

                        item {
                            Surface(
                                color = Color(0xFF0F1D18),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = terminalOutput,
                                    color = Color(0xFFD5F5E3),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    lineHeight = 16.sp,
                                    modifier = Modifier.padding(14.dp)
                                )
                            }
                        }
                    }

                    2 -> {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Text(
                                        if (wdActive) "Watchdog ACTIF — Surveillance en arrière-plan" else "Watchdog arrêté",
                                        fontWeight = FontWeight.Bold,
                                        color = if (wdActive) AfroSuccess else AfroTextInk
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = cpuLimit,
                                            onValueChange = { cpuLimit = it },
                                            label = { Text("Seuil CPU %", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = ramLimit,
                                            onValueChange = { ramLimit = it },
                                            label = { Text("Seuil RAM %", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = intervalSec,
                                            onValueChange = { intervalSec = it },
                                            label = { Text("Cycle (s)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        Button(
                                            onClick = {
                                                WatchdogStore.saveSettings(
                                                    context,
                                                    cpuLimit.toIntOrNull() ?: 85,
                                                    ramLimit.toIntOrNull() ?: 85,
                                                    intervalSec.toIntOrNull() ?: 60
                                                )
                                                if (wdActive) {
                                                    RouterWatchdogService.stop(context)
                                                    wdActive = false
                                                } else {
                                                    RouterWatchdogService.start(context)
                                                    wdActive = true
                                                }
                                            },
                                            colors = ButtonDefaults.buttonColors(containerColor = if (wdActive) AfroError else AfroGreenPrimary),
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                        ) {
                                            Icon(if (wdActive) Icons.Default.Stop else Icons.Default.PlayArrow, contentDescription = null)
                                            Spacer(modifier = Modifier.width(6.dp))
                                            Text(if (wdActive) "Arrêter" else "Démarrer", fontWeight = FontWeight.Bold)
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                WatchdogStore.clearAlerts(context)
                                                alerts = emptyList()
                                            },
                                            shape = RoundedCornerShape(12.dp),
                                            modifier = Modifier.heightIn(min = 48.dp)
                                        ) {
                                            Text("Vider")
                                        }
                                    }
                                }
                            }
                        }

                        if (alerts.isEmpty()) {
                            item {
                                Text("Aucune alerte enregistrée pour le moment.", color = AfroTextMuted, fontSize = 13.sp)
                            }
                        } else {
                            items(alerts) { a ->
                                val bg = if (a.severity == "CRITICAL") AfroErrorContainer else AfroWarningBg
                                val fg = if (a.severity == "CRITICAL") AfroError else AfroWarningText
                                Surface(color = bg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                    Column(modifier = Modifier.padding(12.dp)) {
                                        Row(horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
                                            Text(a.routerName, fontWeight = FontWeight.Bold, color = fg, fontSize = 12.sp)
                                            Text(a.timestamp, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = AfroTextMuted)
                                        }
                                        Text(a.message, fontSize = 12.sp, color = AfroTextInk)
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showDiffDialog && diffLines != null) {
        AlertDialog(
            onDismissRequest = { showDiffDialog = false },
            title = { Text("Différence entre snapshots") },
            text = {
                Column(modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    diffLines!!.forEach { dl ->
                        val color = when (dl.kind) {
                            DiffLineKind.ADDED -> AfroSuccess
                            DiffLineKind.REMOVED -> AfroError
                            DiffLineKind.SAME -> AfroTextMuted
                        }
                        Text(dl.text, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = color)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDiffDialog = false }) { Text("Fermer") }
            }
        )
    }

    if (confirmReboot) {
        AlertDialog(
            onDismissRequest = { confirmReboot = false },
            title = { Text("Redémarrer ${site.name} ?") },
            text = { Text("Les clients Hotspot seront déconnectés pendant environ 30 à 60 secondes.") },
            confirmButton = {
                Button(
                    onClick = {
                        confirmReboot = false
                        execTerminal(listOf("/system/reboot"))
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroError)
                ) { Text("Redémarrer") }
            },
            dismissButton = {
                TextButton(onClick = { confirmReboot = false }) { Text("Annuler") }
            }
        )
    }
}
