package com.aesoltec.afrowebserv.ui.noc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.MultiWanAuditSeverity
import com.aesoltec.afrowebserv.data.routeros.MultiWanLiveStatus
import com.aesoltec.afrowebserv.data.routeros.WanAlertEvent
import com.aesoltec.afrowebserv.data.routeros.WanLinkHealthState
import com.aesoltec.afrowebserv.data.routeros.WanProbeHealthResult
import com.aesoltec.afrowebserv.data.routeros.WanThroughputPoint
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
import java.util.Locale

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MultiWanLiveTab(
    site: MikhmonSite,
    liveStatus: MultiWanLiveStatus?,
    throughputHistory: List<WanThroughputPoint>,
    latestProbeResults: List<WanProbeHealthResult>,
    latestAlertEvents: List<WanAlertEvent>,
    unreadAlertsCount: Int,
    isLoading: Boolean,
    autoRefresh: Boolean,
    wanPalette: List<Color>,
    onToggleAutoRefresh: (Boolean) -> Unit,
    onPickRouter: () -> Unit,
    onRefresh: () -> Unit,
    onOpenProbeConfig: () -> Unit,
    onOpenAlertRules: () -> Unit,
    onOpenFailoverLog: () -> Unit
) {
    val chartWanNames = remember(liveStatus, throughputHistory.size) {
        val fromLive = liveStatus?.wanMetrics?.map { it.wanName }.orEmpty()
        if (fromLive.isNotEmpty()) fromLive
        else throughputHistory.lastOrNull()?.rxMbpsByWan?.keys?.toList().orEmpty()
    }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = if (site.ip.isBlank()) onPickRouter else onRefresh,
                        enabled = !isLoading,
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_multiwan_audit")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Analyse & Sondes Multi-WAN…")
                        } else {
                            Icon(Icons.Default.NetworkCheck, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(if (site.ip.isBlank()) "Sélectionner un routeur MikroTik" else "Analyser Débits, Sondes ICMP/DNS & Failover")
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Surveillance Continue (4.5s)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = AfroTextInk)
                            Text("Trace les courbes Mbps, vérifie les sondes et déclenche les alertes", fontSize = 11.sp, color = AfroTextMuted)
                        }
                        Switch(
                            checked = autoRefresh,
                            onCheckedChange = onToggleAutoRefresh,
                            enabled = site.ip.isNotBlank(),
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AfroGreenPrimary)
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onOpenProbeConfig,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_live_open_probes")
                        ) {
                            Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Sondes", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = onOpenAlertRules,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_live_open_alerts")
                        ) {
                            Icon(
                                imageVector = if (unreadAlertsCount > 0) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (unreadAlertsCount > 0) AfroError else AfroGreenPrimary
                            )
                            Spacer(modifier = Modifier.width(4.dp))
                            Text(if (unreadAlertsCount > 0) "Alertes ($unreadAlertsCount)" else "Alertes", fontSize = 11.sp)
                        }
                        OutlinedButton(
                            onClick = onOpenFailoverLog,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_live_open_failover_log")
                        ) {
                            Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Bascules", fontSize = 11.sp)
                        }
                    }
                }
            }
        }

        item {
            MultiWanLinkStatusWidget(
                liveStatus = liveStatus,
                probeResults = latestProbeResults,
                isLoading = isLoading,
                lastUpdated = throughputHistory.lastOrNull()?.timeLabel.orEmpty(),
                routerLabel = site.name,
                onRefresh = if (site.ip.isBlank()) onPickRouter else onRefresh,
                onOpenStudio = null,
                onOpenProbes = onOpenProbeConfig,
                onOpenFailoverLog = onOpenFailoverLog
            )
        }

        if (latestAlertEvents.isNotEmpty()) {
            item {
                val topEvent = latestAlertEvents.first()
                val (bg, fg) = when (topEvent.severity) {
                    "CRITICAL" -> AfroErrorContainer to AfroError
                    "WARNING" -> AfroWarningBg to AfroWarningText
                    else -> AfroSuccessContainer to AfroSuccess
                }
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = bg),
                    border = BorderStroke(1.dp, fg.copy(alpha = 0.45f)),
                    modifier = Modifier.fillMaxWidth().clickable(onClick = onOpenAlertRules)
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = fg)
                        Column(modifier = Modifier.weight(1f)) {
                            Text("${topEvent.ruleName} · ${topEvent.timestamp}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = fg)
                            Text(topEvent.message, fontSize = 11.sp, color = AfroTextInk)
                        }
                    }
                }
            }
        }

        if (latestProbeResults.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Santé Sondes ICMP & DNS", style = MaterialTheme.typography.titleSmall, color = AfroTextInk)
                            TextButton(onClick = onOpenProbeConfig, modifier = Modifier.height(48.dp)) {
                                Text("Régler")
                            }
                        }
                        latestProbeResults.forEach { pr ->
                            val (bg, fg) = when (pr.state) {
                                WanLinkHealthState.HEALTHY -> AfroSuccessContainer to AfroSuccess
                                WanLinkHealthState.DEGRADED -> AfroWarningBg to AfroWarningText
                                WanLinkHealthState.DOWN -> AfroErrorContainer to AfroError
                            }
                            Surface(color = bg, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("${pr.wanName} · ${pr.state.label}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = fg)
                                        Text(pr.summary, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextInk)
                                    }
                                    Text(pr.timestampLabel, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = AfroTextMuted)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            MultiWanThroughputChartCard(
                history = throughputHistory,
                wanNames = chartWanNames,
                wanPalette = wanPalette
            )
        }

        item {
            MultiWanDistributionHistoryChartCard(
                history = throughputHistory,
                wanNames = chartWanNames,
                wanPalette = wanPalette,
                latestProbeResults = latestProbeResults
            )
        }

        if (liveStatus?.reachable == false && liveStatus.errorMessage != null) {
            item {
                Card(colors = CardDefaults.cardColors(containerColor = AfroWarningBg), shape = RoundedCornerShape(14.dp)) {
                    Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Warning, contentDescription = null, tint = AfroWarningText)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text(liveStatus.errorMessage, color = AfroWarningText, fontSize = 13.sp)
                    }
                }
            }
        }

        if (liveStatus?.reachable == true) {
            val report = liveStatus.analysisReport
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("${liveStatus.routerIdentity} · ROS ${liveStatus.routerVersion}", fontWeight = FontWeight.Bold, color = AfroTextInk)
                                Text("Détecté : ${report.detectedStrategy}", fontSize = 12.sp, color = AfroGreenPrimary, fontWeight = FontWeight.SemiBold)
                            }
                            Surface(
                                color = when {
                                    report.score >= 80 -> AfroSuccessContainer
                                    report.score >= 50 -> AfroWarningBg
                                    else -> AfroErrorContainer
                                },
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = "${report.score}/100",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.ExtraBold,
                                    fontSize = 14.sp,
                                    color = when {
                                        report.score >= 80 -> AfroSuccess
                                        report.score >= 50 -> AfroWarningText
                                        else -> AfroError
                                    },
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                                )
                            }
                        }

                        report.findings.forEach { finding ->
                            val (bg, fg) = when (finding.severity) {
                                MultiWanAuditSeverity.OK -> AfroSuccessContainer to AfroSuccess
                                MultiWanAuditSeverity.WARNING -> AfroWarningBg to AfroWarningText
                                MultiWanAuditSeverity.CRITICAL -> AfroErrorContainer to AfroError
                            }
                            Surface(color = bg.copy(alpha = 0.7f), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp)) {
                                    Text(finding.title, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = fg)
                                    Text(finding.detail, fontSize = 11.sp, color = AfroTextInk)
                                }
                            }
                        }
                    }
                }
            }

            val totalMangleBytes = liveStatus.wanMetrics.sumOf { it.mangleBytes }
            if (totalMangleBytes > 0L) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Text("Distribution Réelle du Trafic (Compteurs Mangle)", style = MaterialTheme.typography.titleSmall, color = AfroTextInk)
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(14.dp)
                                    .clip(RoundedCornerShape(7.dp))
                                    .background(AfroOutline)
                            ) {
                                liveStatus.wanMetrics.forEachIndexed { idx, m ->
                                    val ratio = m.mangleBytes.toFloat() / totalMangleBytes.toFloat()
                                    if (ratio > 0f) {
                                        Box(
                                            modifier = Modifier
                                                .weight(ratio)
                                                .fillMaxSize()
                                                .background(wanPalette[idx % wanPalette.size])
                                        )
                                    }
                                }
                            }
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                                liveStatus.wanMetrics.forEachIndexed { idx, m ->
                                    val pct = (m.mangleBytes.toDouble() / totalMangleBytes.toDouble()) * 100.0
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(wanPalette[idx % wanPalette.size]))
                                        Text(
                                            "${m.wanName}: ${String.format(Locale.ROOT, "%.1f", pct)}%",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = AfroTextInk
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            items(liveStatus.wanMetrics.size) { idx ->
                val m = liveStatus.wanMetrics[idx]
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, if (m.linkUp) AfroGreenPrimary.copy(alpha = 0.4f) else AfroError.copy(alpha = 0.4f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${m.wanName} (${m.interfaceName})", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
                            Surface(
                                color = if (m.linkUp) AfroSuccessContainer else AfroErrorContainer,
                                shape = RoundedCornerShape(8.dp)
                            ) {
                                Text(
                                    text = if (m.linkUp) "LIEN UP" else "LIEN DOWN",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = if (m.linkUp) AfroSuccess else AfroError,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                )
                            }
                        }

                        Text(
                            "Passerelle : ${m.discoveredGateway.ifBlank { "En attente" }} · Route active : ${if (m.activeDefaultRoute) "OUI ✓" else "Non / Standby"}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = AfroTextMuted
                        )
                        Text(
                            "Débit instantané : ↓ ${formatBps(m.rxBitsPerSecond)} · ↑ ${formatBps(m.txBitsPerSecond)}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            color = AfroGreenPrimary,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            "Compteurs Mangle : ${m.manglePackets} paquets · ${formatBytes(m.mangleBytes)}",
                            fontSize = 11.sp,
                            color = AfroTextInk
                        )
                        if (m.checkHostReachable != null) {
                            Text(
                                text = if (m.checkHostReachable) {
                                    "Sonde Internet : OK (${String.format(Locale.ROOT, "%.1f", m.checkHostRttMs ?: 0.0)} ms)"
                                } else {
                                    "Sonde Internet : PERTE TOTALE (Failover déclenché)"
                                },
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (m.checkHostReachable) AfroSuccess else AfroError
                            )
                        }
                    }
                }
            }

            if (report.recentFailoverLogs.isNotEmpty()) {
                item {
                    Surface(
                        color = Color(0xFF141E1A),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            Text("Journaux Failover / WAN / Netwatch", color = Color(0xFF76E0AA), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                            report.recentFailoverLogs.forEach { logLine ->
                                Text(logLine, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = Color(0xFFE0ECE7))
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatBps(bps: Long): String = when {
    bps >= 1_000_000_000L -> String.format(Locale.ROOT, "%.2f Gbps", bps / 1_000_000_000.0)
    bps >= 1_000_000L -> String.format(Locale.ROOT, "%.1f Mbps", bps / 1_000_000.0)
    bps >= 1_000L -> String.format(Locale.ROOT, "%.0f kbps", bps / 1_000.0)
    else -> "$bps bps"
}

private fun formatBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> String.format(Locale.ROOT, "%.2f Go", bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> String.format(Locale.ROOT, "%.1f Mo", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.ROOT, "%.0f Ko", bytes / 1024.0)
    else -> "$bytes o"
}
