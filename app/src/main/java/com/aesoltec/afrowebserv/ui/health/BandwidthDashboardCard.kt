package com.aesoltec.afrowebserv.ui.health

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.DataObject
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.routeros.InterfaceTrafficSample
import com.aesoltec.afrowebserv.data.routeros.TrafficPoint
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Interactive real-time bandwidth & traffic monitoring dashboard built natively in Jetpack Compose
 * with a Recharts-style responsive layout (smooth Bezier area curves, Cartesian dashed grid,
 * Y/X axis ticks, interactive legend toggles, and tap/drag crosshair tooltip).
 */
@Composable
fun BandwidthDashboardCard(
    interfaces: List<InterfaceTrafficSample>,
    activeInterface: InterfaceTrafficSample?,
    trafficPoints: List<TrafficPoint>,
    windowSize: Int,
    isLive: Boolean,
    reachable: Boolean,
    onSelectInterface: (String) -> Unit,
    onSelectWindowSize: (Int) -> Unit,
    onClearHistory: () -> Unit,
    onExportCsv: () -> Unit,
    onExportJson: () -> Unit,
    modifier: Modifier = Modifier
) {
    var showRx by remember { mutableStateOf(true) }
    var showTx by remember { mutableStateOf(true) }
    var selectedIdx by remember(trafficPoints.size, activeInterface?.name) {
        mutableStateOf<Int?>(null)
    }

    val visibleMax = remember(trafficPoints, showRx, showTx) {
        var peak = 10_000L
        trafficPoints.forEach { pt ->
            if (showRx && pt.rxBps > peak) peak = pt.rxBps
            if (showTx && pt.txBps > peak) peak = pt.txBps
        }
        // Round up slightly for clean visual headroom
        (peak * 1.15).toLong().coerceAtLeast(10_000L)
    }

    val rxAvg = remember(trafficPoints) {
        if (trafficPoints.isEmpty()) 0L else trafficPoints.map { it.rxBps }.average().toLong()
    }
    val rxPeak = remember(trafficPoints) { trafficPoints.maxOfOrNull { it.rxBps } ?: 0L }
    val txAvg = remember(trafficPoints) {
        if (trafficPoints.isEmpty()) 0L else trafficPoints.map { it.txBps }.average().toLong()
    }
    val txPeak = remember(trafficPoints) { trafficPoints.maxOfOrNull { it.txBps } ?: 0L }

    val inspectedPoint = selectedIdx?.let { idx ->
        trafficPoints.getOrNull(idx.coerceIn(0, (trafficPoints.size - 1).coerceAtLeast(0)))
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = modifier
            .fillMaxWidth()
            .testTag("card_bandwidth_dashboard")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.ShowChart,
                    contentDescription = null,
                    tint = AfroGreenPrimary,
                    modifier = Modifier.size(22.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Bande passante en temps réel",
                        style = MaterialTheme.typography.titleMedium,
                        color = AfroTextInk
                    )
                    Text(
                        text = if (activeInterface != null) {
                            "${activeInterface.name} · ${if (isLive) "Live 2s" else "En pause"} · ${trafficPoints.size} pts"
                        } else {
                            "Sélectionnez une interface MikroTik"
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = AfroTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                IconButton(
                    onClick = onClearHistory,
                    enabled = trafficPoints.isNotEmpty(),
                    modifier = Modifier.testTag("btn_clear_traffic_history")
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = "Effacer l'historique",
                        tint = if (trafficPoints.isNotEmpty()) AfroTextMuted else AfroOutline
                    )
                }
            }

            if (interfaces.isEmpty()) {
                Text(
                    text = if (reachable) {
                        "Aucune interface remontée par le routeur."
                    } else {
                        "Connectez le routeur pour afficher le tableau de bord de trafic."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = AfroTextMuted
                )
            } else {
                // Interface selector chips
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    interfaces.forEach { iface ->
                        val isSelected = iface.name == activeInterface?.name
                        FilterChip(
                            selected = isSelected,
                            onClick = { onSelectInterface(iface.name) },
                            leadingIcon = {
                                Box(
                                    modifier = Modifier
                                        .size(8.dp)
                                        .clip(CircleShape)
                                        .background(
                                            when {
                                                iface.disabled -> AfroTextMuted
                                                iface.running -> AfroSuccess
                                                else -> AfroGoldSecondary
                                            }
                                        )
                                )
                            },
                            label = {
                                Text(
                                    text = iface.name,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AfroGreenContainer,
                                selectedLabelColor = AfroGreenPrimary
                            )
                        )
                    }
                }

                // KPI Summary Cards (RX / TX)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    BandwidthKpiBox(
                        title = "RX (Download)",
                        currentBps = activeInterface?.rxBitsPerSecond ?: 0L,
                        avgBps = rxAvg,
                        peakBps = rxPeak,
                        pps = activeInterface?.rxPacketsPerSecond ?: 0L,
                        totalBytes = activeInterface?.rxTotalBytes ?: 0L,
                        color = AfroSuccess,
                        bg = AfroSuccessContainer,
                        icon = Icons.Default.ArrowDownward,
                        modifier = Modifier.weight(1f)
                    )
                    BandwidthKpiBox(
                        title = "TX (Upload)",
                        currentBps = activeInterface?.txBitsPerSecond ?: 0L,
                        avgBps = txAvg,
                        peakBps = txPeak,
                        pps = activeInterface?.txPacketsPerSecond ?: 0L,
                        totalBytes = activeInterface?.txTotalBytes ?: 0L,
                        color = AfroGoldDark,
                        bg = AfroWarningBg,
                        icon = Icons.Default.ArrowUpward,
                        modifier = Modifier.weight(1f)
                    )
                }

                // Legend toggle pills + Window size selector
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        SeriesLegendChip(
                            label = "RX",
                            color = AfroSuccess,
                            active = showRx,
                            onClick = { showRx = !showRx },
                            tag = "legend_toggle_rx"
                        )
                        SeriesLegendChip(
                            label = "TX",
                            color = AfroGoldSecondary,
                            active = showTx,
                            onClick = { showTx = !showTx },
                            tag = "legend_toggle_tx"
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        listOf(15, 30, 60).forEach { win ->
                            val selected = windowSize == win
                            Surface(
                                color = if (selected) AfroGreenPrimary else AfroBackground,
                                shape = RoundedCornerShape(8.dp),
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .clip(RoundedCornerShape(8.dp))
                                    .clickable { onSelectWindowSize(win) }
                                    .testTag("window_chip_$win")
                            ) {
                                Text(
                                    text = "${win}p",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = if (selected) Color.White else AfroTextMuted,
                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp)
                                )
                            }
                        }
                    }
                }

                // Interactive Tooltip Banner (when user taps or drags the chart)
                if (inspectedPoint != null) {
                    Surface(
                        color = Color(0xFF0F1D18),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = inspectedPoint.timestamp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.sp,
                                color = Color.White
                            )
                            Text(
                                text = "RX ${formatChartBps(inspectedPoint.rxBps)} (${inspectedPoint.rxPps} pps)",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = Color(0xFF6EE7B7)
                            )
                            Text(
                                text = "TX ${formatChartBps(inspectedPoint.txBps)} (${inspectedPoint.txPps} pps)",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = Color(0xFFFCD34D)
                            )
                        }
                    }
                }

                // Recharts-style Interactive Area Chart
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(12.dp))
                        .background(AfroBackground)
                        .padding(10.dp)
                ) {
                    if (trafficPoints.isEmpty()) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp),
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = "Collecte du flux RX / TX en cours…",
                                style = MaterialTheme.typography.labelMedium,
                                color = AfroTextMuted
                            )
                        }
                    } else {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(180.dp)
                        ) {
                            // Y-Axis Ticks Column
                            Column(
                                modifier = Modifier
                                    .width(56.dp)
                                    .height(180.dp)
                                    .padding(end = 4.dp),
                                verticalArrangement = Arrangement.SpaceBetween,
                                horizontalAlignment = Alignment.End
                            ) {
                                Text(formatCompactBps(visibleMax), fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = AfroTextMuted)
                                Text(formatCompactBps(visibleMax / 2), fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = AfroTextMuted)
                                Text("0", fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = AfroTextMuted)
                            }

                            // Interactive Smooth Bezier Canvas
                            Box(
                                modifier = Modifier
                                    .weight(1f)
                                    .fillMaxSize()
                                    .pointerInput(trafficPoints) {
                                        detectTapGestures { offset ->
                                            if (trafficPoints.size > 1) {
                                                val ratio = (offset.x / size.width.toFloat()).coerceIn(0f, 1f)
                                                selectedIdx = (ratio * (trafficPoints.size - 1)).roundToInt()
                                            } else if (trafficPoints.size == 1) {
                                                selectedIdx = 0
                                            }
                                        }
                                    }
                                    .pointerInput(trafficPoints) {
                                        detectHorizontalDragGestures(
                                            onDragEnd = { },
                                            onHorizontalDrag = { change, _ ->
                                                if (trafficPoints.size > 1) {
                                                    val ratio = (change.position.x / size.width.toFloat()).coerceIn(0f, 1f)
                                                    selectedIdx = (ratio * (trafficPoints.size - 1)).roundToInt()
                                                }
                                            }
                                        )
                                    }
                            ) {
                                Canvas(modifier = Modifier.fillMaxSize()) {
                                    val w = size.width
                                    val h = size.height
                                    val dash = PathEffect.dashPathEffect(floatArrayOf(8f, 8f), 0f)

                                    // Dashed Cartesian horizontal gridlines
                                    listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { r ->
                                        val y = h * (1f - r)
                                        drawLine(
                                            color = Color(0xFFC8D6CF),
                                            start = Offset(0f, y),
                                            end = Offset(w, y),
                                            strokeWidth = if (r == 0f) 2f else 1.2f,
                                            pathEffect = if (r == 0f) null else dash
                                        )
                                    }

                                    fun drawSmoothArea(values: List<Long>, color: Color) {
                                        if (values.isEmpty()) return
                                        val pts = if (values.size == 1) listOf(values[0], values[0]) else values
                                        val stepX = w / (pts.size - 1).coerceAtLeast(1)

                                        val coords = pts.mapIndexed { idx, v ->
                                            val x = idx * stepX
                                            val norm = (v.toDouble() / visibleMax.toDouble()).toFloat().coerceIn(0f, 1f)
                                            Offset(x, h - norm * h)
                                        }

                                        val linePath = Path()
                                        val fillPath = Path()
                                        linePath.moveTo(coords[0].x, coords[0].y)
                                        fillPath.moveTo(coords[0].x, h)
                                        fillPath.lineTo(coords[0].x, coords[0].y)

                                        for (i in 0 until coords.size - 1) {
                                            val p0 = coords[i]
                                            val p1 = coords[i + 1]
                                            val cx = (p0.x + p1.x) / 2f
                                            linePath.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                            fillPath.cubicTo(cx, p0.y, cx, p1.y, p1.x, p1.y)
                                        }

                                        fillPath.lineTo(coords.last().x, h)
                                        fillPath.close()

                                        drawPath(
                                            path = fillPath,
                                            brush = Brush.verticalGradient(
                                                colors = listOf(
                                                    color.copy(alpha = 0.28f),
                                                    color.copy(alpha = 0.02f)
                                                )
                                            )
                                        )
                                        drawPath(
                                            path = linePath,
                                            color = color,
                                            style = Stroke(
                                                width = 4f,
                                                cap = StrokeCap.Round,
                                                join = StrokeJoin.Round
                                            )
                                        )

                                        // Endpoint highlight dot
                                        val last = coords.last()
                                        drawCircle(color = color.copy(alpha = 0.24f), radius = 9f, center = last)
                                        drawCircle(color = color, radius = 4.5f, center = last)
                                    }

                                    if (showRx) drawSmoothArea(trafficPoints.map { it.rxBps }, AfroSuccess)
                                    if (showTx) drawSmoothArea(trafficPoints.map { it.txBps }, AfroGoldSecondary)

                                    // Interactive crosshair & active dots
                                    val idx = selectedIdx
                                    if (idx != null && trafficPoints.isNotEmpty()) {
                                        val clampedIdx = idx.coerceIn(0, trafficPoints.size - 1)
                                        val stepX = if (trafficPoints.size > 1) w / (trafficPoints.size - 1) else 0f
                                        val cx = if (trafficPoints.size > 1) clampedIdx * stepX else w / 2f
                                        val pt = trafficPoints[clampedIdx]

                                        drawLine(
                                            color = AfroGreenPrimary.copy(alpha = 0.7f),
                                            start = Offset(cx, 0f),
                                            end = Offset(cx, h),
                                            strokeWidth = 2f,
                                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                                        )
                                        if (showRx) {
                                            val ry = h - (pt.rxBps.toDouble() / visibleMax.toDouble()).toFloat().coerceIn(0f, 1f) * h
                                            drawCircle(color = Color.White, radius = 8f, center = Offset(cx, ry))
                                            drawCircle(color = AfroSuccess, radius = 5.5f, center = Offset(cx, ry))
                                        }
                                        if (showTx) {
                                            val ty = h - (pt.txBps.toDouble() / visibleMax.toDouble()).toFloat().coerceIn(0f, 1f) * h
                                            drawCircle(color = Color.White, radius = 8f, center = Offset(cx, ty))
                                            drawCircle(color = AfroGoldSecondary, radius = 5.5f, center = Offset(cx, ty))
                                        }
                                    }
                                }
                            }
                        }

                        // X-Axis Timestamps
                        Spacer(modifier = Modifier.height(6.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(start = 56.dp),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = trafficPoints.first().timestamp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                color = AfroTextMuted
                            )
                            if (trafficPoints.size >= 3) {
                                Text(
                                    text = trafficPoints[trafficPoints.size / 2].timestamp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.sp,
                                    color = AfroTextMuted
                                )
                            }
                            Text(
                                text = trafficPoints.last().timestamp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.sp,
                                color = AfroTextMuted
                            )
                        }
                        Text(
                            text = "Touchez ou glissez sur la courbe pour inspecter un instant exact.",
                            fontSize = 10.sp,
                            color = AfroTextMuted,
                            modifier = Modifier.padding(top = 4.dp)
                        )
                    }
                }

                // Export captured traffic history (CSV / JSON)
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onExportCsv,
                        enabled = trafficPoints.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_export_traffic_csv")
                    ) {
                        Icon(Icons.Default.TableChart, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Trafic CSV", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                    OutlinedButton(
                        onClick = onExportJson,
                        enabled = trafficPoints.isNotEmpty(),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("btn_export_traffic_json")
                    ) {
                        Icon(Icons.Default.DataObject, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Trafic JSON", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    }
                }

                activeInterface?.let { iface ->
                    Text(
                        text = "Interface ${iface.name} (${iface.type.ifEmpty { "ethernet" }}) · ${if (iface.running) "Lien actif" else "Lien inactif"}",
                        style = MaterialTheme.typography.labelMedium,
                        color = AfroTextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun BandwidthKpiBox(
    title: String,
    currentBps: Long,
    avgBps: Long,
    peakBps: Long,
    pps: Long,
    totalBytes: Long,
    color: Color,
    bg: Color,
    icon: ImageVector,
    modifier: Modifier = Modifier
) {
    Surface(
        color = bg,
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = color, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(title, style = MaterialTheme.typography.labelSmall, color = color, fontWeight = FontWeight.Bold)
            }
            Text(
                text = formatChartBps(currentBps),
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 15.sp,
                color = AfroTextInk
            )
            Text(
                text = "Moy ${formatCompactBps(avgBps)} · Pic ${formatCompactBps(peakBps)}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                color = color
            )
            Text(
                text = "$pps pps · ${formatTrafficBytes(totalBytes)}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                color = AfroTextMuted
            )
        }
    }
}

@Composable
private fun SeriesLegendChip(
    label: String,
    color: Color,
    active: Boolean,
    onClick: () -> Unit,
    tag: String
) {
    Surface(
        color = if (active) color.copy(alpha = 0.14f) else AfroBackground,
        shape = RoundedCornerShape(8.dp),
        border = BorderStroke(1.dp, if (active) color else AfroOutline),
        modifier = Modifier
            .minimumInteractiveComponentSize()
            .clip(RoundedCornerShape(8.dp))
            .clickable(onClick = onClick)
            .testTag(tag)
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (active) color else AfroTextMuted.copy(alpha = 0.4f))
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = label,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = if (active) AfroTextInk else AfroTextMuted
            )
        }
    }
}

private fun formatChartBps(bps: Long): String {
    return when {
        bps >= 1_000_000_000L -> String.format(Locale.ROOT, "%.2f Gbps", bps / 1_000_000_000.0)
        bps >= 1_000_000L -> String.format(Locale.ROOT, "%.2f Mbps", bps / 1_000_000.0)
        bps >= 1_000L -> String.format(Locale.ROOT, "%.1f Kbps", bps / 1_000.0)
        else -> "$bps bps"
    }
}

private fun formatCompactBps(bps: Long): String {
    return when {
        bps >= 1_000_000_000L -> String.format(Locale.ROOT, "%.1fG", bps / 1_000_000_000.0)
        bps >= 1_000_000L -> String.format(Locale.ROOT, "%.1fM", bps / 1_000_000.0)
        bps >= 1_000L -> String.format(Locale.ROOT, "%.0fK", bps / 1_000.0)
        else -> "${max(0L, bps)}b"
    }
}

private fun formatTrafficBytes(bytes: Long): String {
    return when {
        bytes >= 1_000_000_000L -> String.format(Locale.ROOT, "%.2f Go", bytes / 1_000_000_000.0)
        bytes >= 1_000_000L -> String.format(Locale.ROOT, "%.1f Mo", bytes / 1_000_000.0)
        bytes >= 1_000L -> String.format(Locale.ROOT, "%.1f Ko", bytes / 1_000.0)
        else -> "$bytes o"
    }
}
