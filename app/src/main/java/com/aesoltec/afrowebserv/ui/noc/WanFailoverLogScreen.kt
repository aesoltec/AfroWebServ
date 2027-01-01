package com.aesoltec.afrowebserv.ui.noc

import android.widget.Toast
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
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
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.WanFailoverIncident
import com.aesoltec.afrowebserv.data.routeros.WanFailoverLogStore
import com.aesoltec.afrowebserv.data.routeros.WanSwitchoverType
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

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WanFailoverLogScreen(
    site: MikhmonSite,
    onNavigateBack: () -> Unit,
    onExportCsv: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var incidents by remember { mutableStateOf(WanFailoverLogStore.getIncidents(context)) }
    // 0=Tous, 1=En cours, 2=Rétablis, 3=Tests
    var filterIndex by remember { mutableIntStateOf(0) }

    fun reload() {
        incidents = WanFailoverLogStore.getIncidents(context)
    }

    val filtered = remember(incidents, filterIndex) {
        when (filterIndex) {
            1 -> incidents.filter { it.recoveredAtMs == null }
            2 -> incidents.filter { it.recoveredAtMs != null && it.type != WanSwitchoverType.MANUAL_SIMULATION }
            3 -> incidents.filter { it.type == WanSwitchoverType.MANUAL_SIMULATION }
            else -> incidents
        }
    }

    val openOutagesCount = incidents.count { it.recoveredAtMs == null }
    val resolvedDurations = incidents.mapNotNull { it.downtimeSeconds }.filter { it > 0L }
    val avgDowntimeSec = if (resolvedDurations.isNotEmpty()) resolvedDurations.average().toLong() else 0L

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Journal Bascules & Failover", style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (site.ip.isNotBlank()) "${site.name} (${site.ip}) · ${incidents.size} incident(s)"
                            else "Historique bascules WAN & rétablissements",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_failover_log_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { reload() },
                        modifier = Modifier.testTag("btn_failover_log_refresh")
                    ) {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualiser journal failover", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            onExportCsv(WanFailoverLogStore.exportCsv(context), "journal-failover-wan.csv")
                        },
                        modifier = Modifier.testTag("btn_failover_log_csv")
                    ) {
                        Icon(Icons.Default.Download, contentDescription = "Exporter journal CSV", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            WanFailoverLogStore.clearAll(context)
                            reload()
                            Toast.makeText(context, "Journal failover effacé", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("btn_failover_log_clear")
                    ) {
                        Icon(Icons.Default.Delete, contentDescription = "Effacer historique", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("wan_failover_log_screen")
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Summary KPI Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            KpiMiniBox(
                                label = "Bascules",
                                value = incidents.size.toString(),
                                bg = AfroInfoContainer,
                                fg = AfroInfo,
                                modifier = Modifier.weight(1f)
                            )
                            KpiMiniBox(
                                label = "En cours",
                                value = openOutagesCount.toString(),
                                bg = if (openOutagesCount > 0) AfroErrorContainer else AfroSuccessContainer,
                                fg = if (openOutagesCount > 0) AfroError else AfroSuccess,
                                modifier = Modifier.weight(1f)
                            )
                            KpiMiniBox(
                                label = "Durée moy.",
                                value = formatDurationSec(avgDowntimeSec),
                                bg = AfroGreenContainer,
                                fg = AfroGreenPrimary,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val hasOpenTest = incidents.any {
                                        it.type == WanSwitchoverType.MANUAL_SIMULATION && it.recoveredAtMs == null
                                    }
                                    if (hasOpenTest) {
                                        WanFailoverLogStore.recordRecovery(
                                            context = context,
                                            routerName = site.name.ifBlank { "MikroTik" },
                                            routerIp = site.ip,
                                            wanName = "WAN1",
                                            reason = "Test rétablissement WAN1 confirmé (ICMP + DNS OK)"
                                        )
                                        Toast.makeText(context, "Rétablissement WAN1 horodaté ✓", Toast.LENGTH_SHORT).show()
                                    } else {
                                        WanFailoverLogStore.recordFailoverStart(
                                            context = context,
                                            routerName = site.name.ifBlank { "MikroTik" },
                                            routerIp = site.ip,
                                            fromWanName = "WAN1 (ether1)",
                                            toWanName = "WAN2 (ether2)",
                                            type = WanSwitchoverType.MANUAL_SIMULATION,
                                            triggerReason = "Test bascule manuelle : perte ICMP 100% simulée sur WAN1"
                                        )
                                        Toast.makeText(context, "Bascule test WAN1 -> WAN2 enregistrée", Toast.LENGTH_SHORT).show()
                                    }
                                    reload()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_simulate_failover_event")
                            ) {
                                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text(
                                    text = if (incidents.any { it.type == WanSwitchoverType.MANUAL_SIMULATION && it.recoveredAtMs == null }) {
                                        "Simuler Retour WAN1"
                                    } else {
                                        "Tester Bascule Log"
                                    },
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    onExportCsv(WanFailoverLogStore.exportCsv(context), "journal-failover-wan.csv")
                                },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_export_failover_csv")
                            ) {
                                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Exporter CSV", fontSize = 12.sp)
                            }
                        }

                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            listOf("Tous", "En cours", "Rétablis", "Tests").forEachIndexed { idx, label ->
                                FilterChip(
                                    selected = filterIndex == idx,
                                    onClick = { filterIndex = idx },
                                    label = { Text(label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AfroGreenContainer,
                                        selectedLabelColor = AfroGreenPrimary
                                    )
                                )
                            }
                        }
                    }
                }
            }

            if (filtered.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(36.dp))
                            Text("Aucun incident de bascule enregistré", fontWeight = FontWeight.Bold, color = AfroTextInk)
                            Text(
                                "Lorsqu'un lien WAN principal tombe ou se rétablit en mode Analyse Live, les timestamps exacts de bascule et la durée d'interruption s'enregistrent automatiquement ici.",
                                fontSize = 12.sp,
                                color = AfroTextMuted
                            )
                        }
                    }
                }
            } else {
                items(filtered.size, key = { filtered[it].id }) { idx ->
                    FailoverIncidentCard(incident = filtered[idx])
                }
            }
        }
    }
}

@Composable
private fun FailoverIncidentCard(incident: WanFailoverIncident) {
    val isOngoing = incident.recoveredAtMs == null
    val (badgeBg, badgeFg, icon) = when {
        isOngoing -> Triple(AfroErrorContainer, AfroError, Icons.Default.Error)
        incident.type == WanSwitchoverType.PREEMPT_DEGRADED -> Triple(AfroWarningBg, AfroWarningText, Icons.Default.Warning)
        else -> Triple(AfroSuccessContainer, AfroSuccess, Icons.Default.CheckCircle)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, if (isOngoing) AfroError.copy(alpha = 0.55f) else AfroOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("failover_incident_${incident.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(color = badgeBg, shape = RoundedCornerShape(8.dp)) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(icon, contentDescription = null, tint = badgeFg, modifier = Modifier.size(14.dp))
                        Text(
                            text = if (isOngoing) "BASCULE EN COURS" else incident.type.label,
                            fontWeight = FontWeight.Bold,
                            fontSize = 11.sp,
                            color = badgeFg
                        )
                    }
                }
                Text(
                    text = incident.routerName,
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AfroTextMuted
                )
            }

            // Switchover Path Row
            Surface(color = AfroBackground, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                Row(
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Text(
                        text = incident.fromWanName,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = if (isOngoing) AfroError else AfroTextInk
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                        contentDescription = "basculé vers",
                        tint = AfroGreenPrimary,
                        modifier = Modifier.size(16.dp)
                    )
                    Text(
                        text = incident.toWanName,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = AfroGreenPrimary
                    )
                }
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Schedule, contentDescription = null, tint = AfroTextMuted, modifier = Modifier.size(15.dp))
                Text(
                    text = "Coupure : ${incident.startedAtIso}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AfroTextInk
                )
            }

            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(
                    imageVector = if (isOngoing) Icons.Default.Warning else Icons.Default.CheckCircle,
                    contentDescription = null,
                    tint = if (isOngoing) AfroError else AfroSuccess,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = if (isOngoing) {
                        "Rétablissement : En attente du retour lien principal…"
                    } else {
                        "Rétabli : ${incident.recoveredAtIso} · Durée : ${formatDurationSec(incident.downtimeSeconds ?: 0L)}"
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (isOngoing) AfroError else AfroSuccess
                )
            }

            if (incident.triggerReason.isNotBlank()) {
                Text(
                    text = incident.triggerReason,
                    fontSize = 12.sp,
                    color = AfroTextMuted
                )
            }
        }
    }
}

@Composable
private fun KpiMiniBox(
    label: String,
    value: String,
    bg: Color,
    fg: Color,
    modifier: Modifier = Modifier
) {
    Surface(color = bg, shape = RoundedCornerShape(12.dp), modifier = modifier) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(value, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 15.sp, color = fg)
            Text(label, fontSize = 11.sp, color = AfroTextMuted)
        }
    }
}

private fun formatDurationSec(seconds: Long): String {
    if (seconds <= 0L) return "0s"
    val h = seconds / 3600L
    val m = (seconds % 3600L) / 60L
    val s = seconds % 60L
    return buildString {
        if (h > 0) append("${h}h ")
        if (m > 0 || h > 0) append("${m}m ")
        append("${s}s")
    }.trim()
}
