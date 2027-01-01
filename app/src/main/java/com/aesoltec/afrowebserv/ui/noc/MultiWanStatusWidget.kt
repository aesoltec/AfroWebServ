package com.aesoltec.afrowebserv.ui.noc

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.routeros.MultiWanLiveStatus
import com.aesoltec.afrowebserv.data.routeros.WanLinkHealthState
import com.aesoltec.afrowebserv.data.routeros.WanProbeHealthResult
import com.aesoltec.afrowebserv.data.routeros.WanRuntimeMetric
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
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
fun MultiWanLinkStatusWidget(
    liveStatus: MultiWanLiveStatus?,
    probeResults: List<WanProbeHealthResult> = emptyList(),
    isLoading: Boolean = false,
    lastUpdated: String = "",
    routerLabel: String = "",
    onRefresh: () -> Unit,
    onOpenStudio: (() -> Unit)? = null,
    onOpenProbes: () -> Unit = {},
    onOpenFailoverLog: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val palette = remember { listOf(AfroGreenPrimary, AfroInfo, AfroPurple, AfroGoldDark) }
    val metrics = liveStatus?.wanMetrics.orEmpty()
    var selectedWanName by remember(metrics.size) {
        mutableStateOf(metrics.firstOrNull()?.wanName)
    }

    val shares = remember(metrics) {
        if (metrics.isEmpty()) emptyList()
        else {
            val totalRate = metrics.sumOf { (it.rxBitsPerSecond + it.txBitsPerSecond).coerceAtLeast(0L) }
            val totalMangle = metrics.sumOf { it.mangleBytes.coerceAtLeast(0L) }
            val upCount = metrics.count { it.linkUp }.coerceAtLeast(1)
            metrics.map { m ->
                val rate = (m.rxBitsPerSecond + m.txBitsPerSecond).coerceAtLeast(0L)
                when {
                    totalRate > 10_000L -> (rate.toFloat() / totalRate.toFloat()) * 100f
                    totalMangle > 0L -> (m.mangleBytes.toFloat() / totalMangle.toFloat()) * 100f
                    m.linkUp -> 100f / upCount.toFloat()
                    else -> 0f
                }
            }
        }
    }

    val totalMbps = remember(metrics) {
        metrics.sumOf { (it.rxBitsPerSecond + it.txBitsPerSecond) } / 1_000_000f
    }
    val upLinksCount = metrics.count { it.linkUp && it.checkHostReachable != false }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("multiwan_status_widget")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(
                        color = AfroGreenContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.size(36.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(
                                imageVector = Icons.AutoMirrored.Filled.AltRoute,
                                contentDescription = null,
                                tint = AfroGreenPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }
                    Column {
                        Text(
                            text = "État Multi-WAN & Répartition",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = AfroTextInk
                        )
                        Text(
                            text = buildString {
                                if (routerLabel.isNotBlank()) append(routerLabel)
                                if (lastUpdated.isNotBlank()) {
                                    if (isNotEmpty()) append(" · ")
                                    append(lastUpdated)
                                }
                                if (isEmpty()) append("Jauge live Load Balancing & Failover")
                            },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = AfroTextMuted
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(
                        onClick = onRefresh,
                        enabled = !isLoading,
                        modifier = Modifier.testTag("btn_widget_multiwan_refresh")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = AfroGreenPrimary)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Rafraîchir état Multi-WAN", tint = AfroGreenPrimary)
                        }
                    }
                    if (onOpenStudio != null) {
                        IconButton(
                            onClick = onOpenStudio,
                            modifier = Modifier.testTag("btn_widget_multiwan_studio")
                        ) {
                            Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = "Ouvrir Studio Multi-WAN", tint = AfroInfo)
                        }
                    }
                }
            }

            if (liveStatus == null || !liveStatus.reachable || metrics.isEmpty()) {
                Surface(
                    color = AfroBackground,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = liveStatus?.errorMessage ?: "Connectez un routeur ou vérifiez vos sondes WAN pour visualiser les jauges de trafic FAI en direct.",
                            fontSize = 12.sp,
                            color = AfroTextMuted
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            if (onOpenStudio != null) {
                                OutlinedButton(
                                    onClick = onOpenStudio,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("Studio Multi-WAN", fontSize = 12.sp)
                                }
                            } else {
                                OutlinedButton(
                                    onClick = onOpenProbes,
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Sondes WAN", fontSize = 12.sp)
                                }
                            }
                            OutlinedButton(
                                onClick = onOpenFailoverLog,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Journal Failover", fontSize = 12.sp)
                            }
                        }
                    }
                }
            } else {
                // Interactive Gauge + Links Layout
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val sideBySide = maxWidth >= 420.dp
                    if (sideBySide) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadialDistributionGauge(
                                shares = shares,
                                palette = palette,
                                totalMbps = totalMbps,
                                upCount = upLinksCount,
                                totalCount = metrics.size,
                                modifier = Modifier.size(136.dp)
                            )
                            Column(
                                modifier = Modifier.weight(1f),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                metrics.forEachIndexed { idx, m ->
                                    WanGaugeRow(
                                        metric = m,
                                        sharePercent = shares.getOrElse(idx) { 0f },
                                        color = palette[idx % palette.size],
                                        probe = probeResults.firstOrNull { it.wanName.equals(m.wanName, ignoreCase = true) },
                                        selected = selectedWanName == m.wanName,
                                        onClick = {
                                            selectedWanName = if (selectedWanName == m.wanName) null else m.wanName
                                        }
                                    )
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            RadialDistributionGauge(
                                shares = shares,
                                palette = palette,
                                totalMbps = totalMbps,
                                upCount = upLinksCount,
                                totalCount = metrics.size,
                                modifier = Modifier.size(144.dp)
                            )
                            Column(
                                modifier = Modifier.fillMaxWidth(),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                metrics.forEachIndexed { idx, m ->
                                    WanGaugeRow(
                                        metric = m,
                                        sharePercent = shares.getOrElse(idx) { 0f },
                                        color = palette[idx % palette.size],
                                        probe = probeResults.firstOrNull { it.wanName.equals(m.wanName, ignoreCase = true) },
                                        selected = selectedWanName == m.wanName,
                                        onClick = {
                                            selectedWanName = if (selectedWanName == m.wanName) null else m.wanName
                                        }
                                    )
                                }
                            }
                        }
                    }
                }

                // Expandable Interactive Detail Strip for the Selected WAN
                val selectedMetric = metrics.firstOrNull { it.wanName == selectedWanName }
                AnimatedVisibility(visible = selectedMetric != null) {
                    selectedMetric?.let { sel ->
                        Surface(
                            color = AfroBackground,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AfroOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = "${sel.wanName} (${sel.interfaceName}) · Passerelle : ${sel.discoveredGateway.ifBlank { "auto" }}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 11.sp,
                                    color = AfroTextInk
                                )
                                Text(
                                    text = "Route active : ${if (sel.activeDefaultRoute) "OUI ✓" else "Standby"} · Débit ↓ ${String.format(Locale.ROOT, "%.1f", sel.rxBitsPerSecond / 1_000_000f)} Mbps / ↑ ${String.format(Locale.ROOT, "%.1f", sel.txBitsPerSecond / 1_000_000f)} Mbps",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = AfroTextMuted
                                )
                            }
                        }
                    }
                }

                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    OutlinedButton(
                        onClick = onOpenProbes,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Sondes ICMP/DNS", fontSize = 12.sp)
                    }
                    OutlinedButton(
                        onClick = onOpenFailoverLog,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.History, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Journal Bascules", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun RadialDistributionGauge(
    shares: List<Float>,
    palette: List<Color>,
    totalMbps: Float,
    upCount: Int,
    totalCount: Int,
    modifier: Modifier = Modifier
) {
    val animatedTotal by animateFloatAsState(
        targetValue = totalMbps,
        animationSpec = tween(durationMillis = 450),
        label = "totalMbps"
    )
    val animatedShares = shares.mapIndexed { idx, s ->
        animateFloatAsState(
            targetValue = s,
            animationSpec = tween(durationMillis = 450),
            label = "share_$idx"
        ).value
    }

    Box(modifier = modifier, contentAlignment = Alignment.Center) {
        Canvas(modifier = Modifier.matchParentSize()) {
            val strokePx = 14.dp.toPx()
            val inset = strokePx / 2f + 4.dp.toPx()
            val arcSize = Size(size.width - inset * 2f, size.height - inset * 2f)
            val topLeft = Offset(inset, inset)
            val totalSweep = 250f
            val startAngle = 145f

            drawArc(
                color = Color(0xFFE6ECE9),
                startAngle = startAngle,
                sweepAngle = totalSweep,
                useCenter = false,
                topLeft = topLeft,
                size = arcSize,
                style = Stroke(width = strokePx, cap = StrokeCap.Round)
            )

            val sum = animatedShares.sum().coerceAtLeast(1f)
            val nonZeroCount = animatedShares.count { it > 1f }
            val gapDeg = if (nonZeroCount > 1) 4f else 0f
            val usableSweep = (totalSweep - gapDeg * (nonZeroCount - 1).coerceAtLeast(0)).coerceAtLeast(10f)

            var cursor = startAngle
            animatedShares.forEachIndexed { idx, pct ->
                if (pct > 1f) {
                    val segSweep = (pct / sum) * usableSweep
                    drawArc(
                        color = palette[idx % palette.size],
                        startAngle = cursor,
                        sweepAngle = segSweep,
                        useCenter = false,
                        topLeft = topLeft,
                        size = arcSize,
                        style = Stroke(width = strokePx, cap = StrokeCap.Round)
                    )
                    cursor += segSweep + gapDeg
                }
            }
        }

        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = String.format(Locale.ROOT, "%.1f", animatedTotal),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 20.sp,
                color = AfroTextInk
            )
            Text("Mbps total", fontSize = 10.sp, color = AfroTextMuted)
            Spacer(modifier = Modifier.height(2.dp))
            Surface(
                color = if (upCount < totalCount) AfroWarningBg else AfroSuccessContainer,
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "$upCount/$totalCount UP",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 10.sp,
                    color = if (upCount < totalCount) AfroWarningText else AfroSuccess,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
        }
    }
}

@Composable
private fun WanGaugeRow(
    metric: WanRuntimeMetric,
    sharePercent: Float,
    color: Color,
    probe: WanProbeHealthResult?,
    selected: Boolean,
    onClick: () -> Unit
) {
    val isDown = !metric.linkUp || metric.checkHostReachable == false || probe?.state == WanLinkHealthState.DOWN
    val isDegraded = !isDown && probe?.state == WanLinkHealthState.DEGRADED
    val statusColor = when {
        isDown -> AfroError
        isDegraded -> AfroWarningText
        else -> AfroSuccess
    }
    val statusLabel = when {
        isDown -> "DOWN"
        isDegraded -> "DÉGRADÉ"
        metric.activeDefaultRoute -> "ACTIF"
        else -> "BACKUP"
    }

    val barProgress by animateFloatAsState(
        targetValue = (sharePercent / 100f).coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 400),
        label = "bar_${metric.wanName}"
    )

    Surface(
        color = if (selected) AfroGreenContainer.copy(alpha = 0.5f) else AfroBackground,
        border = BorderStroke(1.dp, if (selected) color else AfroOutline),
        shape = RoundedCornerShape(12.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("widget_wan_item_${metric.wanName}")
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(modifier = Modifier.size(9.dp).clip(CircleShape).background(if (isDown) AfroError else color))
                    Text(
                        text = "${metric.wanName} · ${metric.interfaceName}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 12.sp,
                        color = AfroTextInk
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    val rtt = probe?.icmpAvgMs ?: metric.checkHostRttMs
                    if (rtt != null && !isDown) {
                        Text(
                            text = "${String.format(Locale.ROOT, "%.0f", rtt)}ms",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = AfroTextMuted
                        )
                    }
                    Surface(
                        color = if (isDown) AfroErrorContainer else statusColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Text(
                            text = statusLabel,
                            fontWeight = FontWeight.Bold,
                            fontSize = 9.sp,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Text(
                        text = "${String.format(Locale.ROOT, "%.0f", sharePercent)}%",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.ExtraBold,
                        fontSize = 12.sp,
                        color = if (isDown) AfroError else color
                    )
                }
            }

            // Proportional visual gauge bar
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(7.dp)
                    .clip(RoundedCornerShape(4.dp))
                    .background(Color(0xFFE1E8E4))
            ) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth(barProgress)
                        .height(7.dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (isDown) AfroError else color)
                )
            }
        }
    }
}
