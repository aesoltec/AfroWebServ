package com.aesoltec.afrowebserv.ui.noc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ShowChart
import androidx.compose.material.icons.filled.StackedBarChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.routeros.WanLinkHealthState
import com.aesoltec.afrowebserv.data.routeros.WanProbeHealthResult
import com.aesoltec.afrowebserv.data.routeros.WanThroughputPoint
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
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
import kotlin.math.max

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiWanThroughputChartCard(
    history: List<WanThroughputPoint>,
    wanNames: List<String>,
    wanPalette: List<Color>,
    modifier: Modifier = Modifier
) {
    // 0 = Total (RX+TX), 1 = Download (RX), 2 = Upload (TX)
    var metricMode by remember { mutableIntStateOf(0) }

    fun extractMbps(pt: WanThroughputPoint, wan: String): Float {
        val rx = pt.rxMbpsByWan[wan] ?: 0f
        val tx = pt.txMbpsByWan[wan] ?: 0f
        return when (metricMode) {
            1 -> rx
            2 -> tx
            else -> rx + tx
        }
    }

    val maxMbps = remember(history.size, metricMode, wanNames) {
        val rawMax = history.maxOfOrNull { pt ->
            wanNames.maxOfOrNull { w -> extractMbps(pt, w) } ?: 0f
        } ?: 0f
        max(5f, rawMax * 1.18f)
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = modifier
            .fillMaxWidth()
            .testTag("multiwan_throughput_chart_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.ShowChart, contentDescription = null, tint = AfroGreenPrimary)
                    Column {
                        Text("Courbes Débit Multi-WAN Temps Réel", style = MaterialTheme.typography.titleSmall, color = AfroTextInk)
                        Text(
                            "Évolution instantanée RX/TX par interface (${history.size} pts)",
                            fontSize = 11.sp,
                            color = AfroTextMuted
                        )
                    }
                }
                Surface(color = AfroGreenContainer, shape = RoundedCornerShape(8.dp)) {
                    Text(
                        text = "Max ${String.format(Locale.ROOT, "%.1f", maxMbps)} Mbps",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        fontSize = 10.sp,
                        color = AfroGreenPrimary,
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                    )
                }
            }

            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("Total (↓+↑)", "Download (↓)", "Upload (↑)").forEachIndexed { idx, label ->
                    FilterChip(
                        selected = metricMode == idx,
                        onClick = { metricMode = idx },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroGreenContainer,
                            selectedLabelColor = AfroGreenPrimary
                        )
                    )
                }
            }

            if (history.size < 2 || wanNames.isEmpty()) {
                Surface(
                    color = AfroBackground,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(18.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text("Collecte des courbes en direct…", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = AfroTextInk)
                        Text(
                            "Activez « Surveillance Continue (4.5s) » ou actualisez 2 fois pour tracer le débit RX/TX de chaque WAN.",
                            fontSize = 11.sp,
                            color = AfroTextMuted
                        )
                    }
                }
            } else {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(175.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF9FBFA))
                        .padding(horizontal = 8.dp, vertical = 10.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                        // Horizontal reference gridlines
                        listOf(0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                            val y = h * (1f - frac)
                            drawLine(
                                color = Color(0xFFDDE5E1),
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1.dp.toPx(),
                                pathEffect = dash
                            )
                        }
                        drawLine(
                            color = Color(0xFFBCC9C3),
                            start = Offset(0f, h),
                            end = Offset(w, h),
                            strokeWidth = 1.dp.toPx()
                        )

                        val count = history.size
                        val stepX = if (count > 1) w / (count - 1).toFloat() else w

                        wanNames.forEachIndexed { wanIdx, wan ->
                            val color = wanPalette[wanIdx % wanPalette.size]
                            val points = history.mapIndexed { idx, pt ->
                                val x = idx * stepX
                                val ratio = (extractMbps(pt, wan) / maxMbps).coerceIn(0f, 1f)
                                val y = h - (ratio * (h - 6.dp.toPx())) - 3.dp.toPx()
                                Offset(x, y)
                            }

                            if (points.size >= 2) {
                                val linePath = Path().apply {
                                    moveTo(points.first().x, points.first().y)
                                    for (i in 1 until points.size) {
                                        val prev = points[i - 1]
                                        val curr = points[i]
                                        val midX = (prev.x + curr.x) / 2f
                                        cubicTo(midX, prev.y, midX, curr.y, curr.x, curr.y)
                                    }
                                }

                                val fillPath = Path().apply {
                                    addPath(linePath)
                                    lineTo(points.last().x, h)
                                    lineTo(points.first().x, h)
                                    close()
                                }

                                drawPath(
                                    path = fillPath,
                                    brush = Brush.verticalGradient(
                                        colors = listOf(color.copy(alpha = 0.22f), Color.Transparent),
                                        startY = 0f,
                                        endY = h
                                    )
                                )

                                drawPath(
                                    path = linePath,
                                    color = color,
                                    style = Stroke(
                                        width = 2.5.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        join = StrokeJoin.Round
                                    )
                                )

                                val last = points.last()
                                drawCircle(color = Color.White, radius = 4.5.dp.toPx(), center = last)
                                drawCircle(color = color, radius = 3.dp.toPx(), center = last)
                            }
                        }
                    }
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(history.first().timeLabel, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = AfroTextMuted)
                    if (history.size >= 3) {
                        Text(history[history.size / 2].timeLabel, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = AfroTextMuted)
                    }
                    Text(history.last().timeLabel, fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = AfroTextInk, fontWeight = FontWeight.Bold)
                }

                val latest = history.last()
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    wanNames.forEachIndexed { idx, wan ->
                        val color = wanPalette[idx % wanPalette.size]
                        val cur = extractMbps(latest, wan)
                        val peak = history.maxOfOrNull { extractMbps(it, wan) } ?: 0f
                        Surface(
                            color = AfroBackground,
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
                                Text(
                                    text = "$wan ${String.format(Locale.ROOT, "%.1f", cur)} Mbps (pic ${String.format(Locale.ROOT, "%.1f", peak)})",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    color = AfroTextInk,
                                    fontWeight = FontWeight.SemiBold
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiWanDistributionHistoryChartCard(
    history: List<WanThroughputPoint>,
    wanNames: List<String>,
    wanPalette: List<Color>,
    latestProbeResults: List<WanProbeHealthResult>,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = modifier
            .fillMaxWidth()
            .testTag("multiwan_distribution_chart_card")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.StackedBarChart, contentDescription = null, tint = AfroGreenPrimary)
                    Column {
                        Text("Historique Distribution Load Balancing (%)", style = MaterialTheme.typography.titleSmall, color = AfroTextInk)
                        Text(
                            "Visualise en direct la répartition PCC/ECMP et les bascules failover",
                            fontSize = 11.sp,
                            color = AfroTextMuted
                        )
                    }
                }
            }

            if (history.isEmpty() || wanNames.isEmpty()) {
                Surface(
                    color = AfroBackground,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = "Lancez une analyse ou activez le suivi continu pour visualiser la répartition du trafic entre WAN1, WAN2 et WAN3.",
                        fontSize = 11.sp,
                        color = AfroTextMuted,
                        modifier = Modifier.padding(14.dp)
                    )
                }
            } else {
                // Stacked column history timeline (each point = 100% stacked vertical bar)
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(110.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color(0xFFF9FBFA))
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val w = size.width
                        val h = size.height
                        val n = history.size.coerceAtLeast(1)
                        val slotW = w / n.toFloat()
                        val gap = if (n > 10) 2.dp.toPx() else 4.dp.toPx()
                        val barW = (slotW - gap).coerceAtLeast(4.dp.toPx())

                        history.forEachIndexed { colIdx, pt ->
                            val x = colIdx * slotW + (slotW - barW) / 2f
                            var currentBottom = h
                            val sumPct = wanNames.sumOf { (pt.sharePercentByWan[it] ?: 0f).toDouble() }.toFloat().coerceAtLeast(1f)

                            wanNames.forEachIndexed { wanIdx, wan ->
                                val rawPct = pt.sharePercentByWan[wan] ?: 0f
                                if (rawPct > 0.5f) {
                                    val segH = (rawPct / sumPct) * h
                                    val topY = (currentBottom - segH).coerceAtLeast(0f)
                                    drawRoundRect(
                                        color = wanPalette[wanIdx % wanPalette.size],
                                        topLeft = Offset(x, topY),
                                        size = Size(barW, (currentBottom - topY).coerceAtLeast(2f)),
                                        cornerRadius = CornerRadius(3f, 3f)
                                    )
                                    currentBottom = topY
                                }
                            }
                        }
                    }
                }

                val latest = history.last()
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    wanNames.forEachIndexed { idx, wan ->
                        val color = wanPalette[idx % wanPalette.size]
                        val share = latest.sharePercentByWan[wan] ?: 0f
                        val lat = latest.latencyMsByWan[wan]
                        val probe = latestProbeResults.firstOrNull { it.wanName.equals(wan, ignoreCase = true) }
                        val chipBg = when (probe?.state) {
                            WanLinkHealthState.DOWN -> AfroErrorContainer
                            WanLinkHealthState.DEGRADED -> AfroWarningBg
                            WanLinkHealthState.HEALTHY -> AfroSuccessContainer
                            null -> AfroBackground
                        }
                        val chipFg = when (probe?.state) {
                            WanLinkHealthState.DOWN -> AfroError
                            WanLinkHealthState.DEGRADED -> AfroWarningText
                            WanLinkHealthState.HEALTHY -> AfroSuccess
                            null -> AfroTextInk
                        }

                        Surface(color = chipBg, shape = RoundedCornerShape(8.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(5.dp)
                            ) {
                                Box(modifier = Modifier.size(8.dp).clip(CircleShape).background(color))
                                Text(
                                    text = buildString {
                                        append("$wan ${String.format(Locale.ROOT, "%.0f", share)}%")
                                        if (lat != null) append(" · ${String.format(Locale.ROOT, "%.0f", lat)}ms")
                                    },
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = chipFg
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}
