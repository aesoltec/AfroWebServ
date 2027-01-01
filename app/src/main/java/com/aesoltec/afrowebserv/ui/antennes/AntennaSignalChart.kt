package com.aesoltec.afrowebserv.ui.antennes

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette
import kotlin.math.abs
import kotlin.math.roundToInt

data class RadioSamplePoint(
    val rssiDbm: Int,
    val snrDb: Int? = null,
    val ccqPercent: Int? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

@Composable
fun RealTimeSignalStrengthChart(
    samples: List<RadioSamplePoint>,
    targetThresholdDbm: Int,
    peakRssiDbm: Int?,
    modifier: Modifier = Modifier
) {
    var showSnrOverlay by remember { mutableStateOf(true) }
    var showCcqOverlay by remember { mutableStateOf(true) }

    val rssiList = remember(samples.size, samples.lastOrNull()) {
        samples.map { it.rssiDbm }
    }
    val latest = samples.lastOrNull()
    val minRssi = remember(rssiList) { rssiList.minOrNull() }
    val maxRssi = remember(rssiList) { rssiList.maxOrNull() }
    val avgRssi = remember(rssiList) {
        if (rssiList.isEmpty()) null else rssiList.average().roundToInt()
    }
    val rfJitterDb = remember(rssiList) {
        if (rssiList.size < 2) null
        else {
            val deltas = rssiList.zipWithNext { a, b -> abs(b - a) }
            (deltas.sum().toDouble() / deltas.size).let { (it * 10.0).roundToInt() / 10.0 }
        }
    }

    val lineColor = when (val r = latest?.rssiDbm) {
        null -> Color(0xFF94A3B8)
        else -> when {
            r >= -55 -> Color(0xFF00E676)
            r >= -65 -> Color(0xFF69F0AE)
            r >= -75 -> Color(0xFFFFD54F)
            r >= -85 -> Color(0xFFFF9800)
            else -> Color(0xFFFF5252)
        }
    }

    val palette = LocalAfroPalette.current

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(palette.cardBorderWidth, if (palette.isAmoledSunlight) palette.primary else palette.outline),
        modifier = modifier
            .fillMaxWidth()
            .testTag("realtime_signal_canvas_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Oscilloscope Signal RF Temps Réel",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = palette.textInk
                    )
                    Text(
                        text = "${samples.size}/60 échantillons · Seuil cible $targetThresholdDbm dBm",
                        style = MaterialTheme.typography.labelSmall,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = palette.textMuted
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    FilterChip(
                        selected = showSnrOverlay,
                        onClick = { showSnrOverlay = !showSnrOverlay },
                        label = { Text("SNR", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF083344),
                            selectedLabelColor = Color(0xFF38BDF8)
                        ),
                        modifier = Modifier.testTag("chip_chart_overlay_snr")
                    )
                    FilterChip(
                        selected = showCcqOverlay,
                        onClick = { showCcqOverlay = !showCcqOverlay },
                        label = { Text("CCQ", fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = Color(0xFF422006),
                            selectedLabelColor = Color(0xFFFBBF24)
                        ),
                        modifier = Modifier.testTag("chip_chart_overlay_ccq")
                    )
                }
            }

            val targetDash = remember { PathEffect.dashPathEffect(floatArrayOf(12f, 8f)) }
            val peakDash = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f)) }
            val snrDash = remember { PathEffect.dashPathEffect(floatArrayOf(8f, 6f)) }
            val ccqDash = remember { PathEffect.dashPathEffect(floatArrayOf(4f, 5f)) }
            val snrPath = remember { Path() }
            val ccqPath = remember { Path() }
            val linePath = remember { Path() }
            val fillPath = remember { Path() }
            val chartA11yDesc = remember(samples.size, latest, minRssi, maxRssi, avgRssi) {
                if (samples.isEmpty()) {
                    "Oscilloscope signal RF vide, aucun échantillon reçu."
                } else {
                    "Oscilloscope signal RF, ${samples.size} échantillons, actuel ${latest?.rssiDbm ?: 0} dBm, min ${minRssi ?: 0}, moyen ${avgRssi ?: 0}, pic ${maxRssi ?: 0} dBm."
                }
            }

            // Dark RF Oscilloscope Canvas with calibrated Y-axis (-100..-30 dBm)
            BoxWithConstraints(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(190.dp)
                    .clip(RoundedCornerShape(14.dp))
                    .background(Color(0xFF071A13))
                    .padding(horizontal = 10.dp, vertical = 10.dp)
            ) {
                val plotHeight = maxHeight
                val minDbm = -100f
                val maxDbm = -30f

                fun yFracForDbm(dbm: Float): Float {
                    val norm = ((dbm - minDbm) / (maxDbm - minDbm)).coerceIn(0f, 1f)
                    return 1f - norm
                }

                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .testTag("canvas_realtime_signal_strength")
                        .semantics { contentDescription = chartA11yDesc }
                ) {
                    fun yForDbm(dbm: Float): Float = size.height * yFracForDbm(dbm)

                    // Quality background bands
                    val y55 = yForDbm(-55f)
                    val y70 = yForDbm(-70f)
                    val y85 = yForDbm(-85f)

                    drawRect(
                        color = Color(0xFF00E676).copy(alpha = 0.05f),
                        topLeft = Offset(0f, 0f),
                        size = Size(size.width, y55)
                    )
                    drawRect(
                        color = Color(0xFFFFD54F).copy(alpha = 0.04f),
                        topLeft = Offset(0f, y70),
                        size = Size(size.width, (y85 - y70).coerceAtLeast(0f))
                    )
                    drawRect(
                        color = Color(0xFFFF5252).copy(alpha = 0.06f),
                        topLeft = Offset(0f, y85),
                        size = Size(size.width, (size.height - y85).coerceAtLeast(0f))
                    )

                    // Horizontal dBm reference grid lines (-40, -55, -70, -85)
                    listOf(-40f, -55f, -70f, -85f).forEach { level ->
                        val gy = yForDbm(level)
                        drawLine(
                            color = Color.White.copy(alpha = 0.12f),
                            start = Offset(0f, gy),
                            end = Offset(size.width, gy),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Vertical grid divisions
                    val cols = 6
                    for (c in 1 until cols) {
                        val gx = (size.width / cols) * c
                        drawLine(
                            color = Color.White.copy(alpha = 0.08f),
                            start = Offset(gx, 0f),
                            end = Offset(gx, size.height),
                            strokeWidth = 1.dp.toPx()
                        )
                    }

                    // Target threshold dashed line (gold)
                    val targetY = yForDbm(targetThresholdDbm.toFloat())
                    drawLine(
                        color = Color(0xFFFFE082).copy(alpha = 0.8f),
                        start = Offset(0f, targetY),
                        end = Offset(size.width, targetY),
                        strokeWidth = 1.6.dp.toPx(),
                        pathEffect = targetDash
                    )

                    // Peak marker horizontal reference
                    if (peakRssiDbm != null) {
                        val peakY = yForDbm(peakRssiDbm.toFloat())
                        drawLine(
                            color = Color(0xFF00E676).copy(alpha = 0.45f),
                            start = Offset(0f, peakY),
                            end = Offset(size.width, peakY),
                            strokeWidth = 1.2.dp.toPx(),
                            pathEffect = peakDash
                        )
                    }

                    if (samples.size >= 2) {
                        val stepX = size.width / (samples.size - 1).coerceAtLeast(1)

                        // Optional SNR trace (0..60 dB mapped cleanly)
                        if (showSnrOverlay && samples.any { it.snrDb != null }) {
                            snrPath.reset()
                            var started = false
                            samples.forEachIndexed { i, pt ->
                                val snr = pt.snrDb
                                if (snr != null) {
                                    val x = i * stepX
                                    val y = size.height * (1f - (snr.toFloat() / 60f).coerceIn(0f, 1f))
                                    if (!started) {
                                        snrPath.moveTo(x, y)
                                        started = true
                                    } else {
                                        snrPath.lineTo(x, y)
                                    }
                                }
                            }
                            if (started) {
                                drawPath(
                                    path = snrPath,
                                    color = Color(0xFF38BDF8).copy(alpha = 0.78f),
                                    style = Stroke(
                                        width = 1.8.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        pathEffect = snrDash
                                    )
                                )
                            }
                        }

                        // Optional CCQ trace (0..100%)
                        if (showCcqOverlay && samples.any { it.ccqPercent != null }) {
                            ccqPath.reset()
                            var started = false
                            samples.forEachIndexed { i, pt ->
                                val ccq = pt.ccqPercent
                                if (ccq != null) {
                                    val x = i * stepX
                                    val y = size.height * (1f - (ccq.toFloat() / 100f).coerceIn(0f, 1f))
                                    if (!started) {
                                        ccqPath.moveTo(x, y)
                                        started = true
                                    } else {
                                        ccqPath.lineTo(x, y)
                                    }
                                }
                            }
                            if (started) {
                                drawPath(
                                    path = ccqPath,
                                    color = Color(0xFFFBBF24).copy(alpha = 0.75f),
                                    style = Stroke(
                                        width = 1.8.dp.toPx(),
                                        cap = StrokeCap.Round,
                                        pathEffect = ccqDash
                                    )
                                )
                            }
                        }

                        // Primary RSSI smooth curve + gradient fill
                        linePath.reset()
                        fillPath.reset()
                        var peakIndex = 0
                        var peakVal = samples.first().rssiDbm

                        samples.forEachIndexed { index, pt ->
                            val x = index * stepX
                            val y = yForDbm(pt.rssiDbm.toFloat())
                            if (pt.rssiDbm > peakVal) {
                                peakVal = pt.rssiDbm
                                peakIndex = index
                            }
                            if (index == 0) {
                                linePath.moveTo(x, y)
                                fillPath.moveTo(x, size.height)
                                fillPath.lineTo(x, y)
                            } else {
                                val prevX = (index - 1) * stepX
                                val prevY = yForDbm(samples[index - 1].rssiDbm.toFloat())
                                val midX = (prevX + x) / 2f
                                linePath.cubicTo(midX, prevY, midX, y, x, y)
                                fillPath.cubicTo(midX, prevY, midX, y, x, y)
                            }
                        }
                        fillPath.lineTo((samples.size - 1) * stepX, size.height)
                        fillPath.close()

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                listOf(lineColor.copy(alpha = 0.36f), Color.Transparent)
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = lineColor,
                            style = Stroke(
                                width = 2.8.dp.toPx(),
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round
                            )
                        )

                        // Peak sample marker
                        val px = peakIndex * stepX
                        val py = yForDbm(peakVal.toFloat())
                        drawCircle(
                            color = Color(0xFFFFD54F),
                            radius = 5.dp.toPx(),
                            center = Offset(px, py)
                        )

                        // Latest sample glowing dot
                        val lastX = (samples.size - 1) * stepX
                        val lastY = yForDbm(samples.last().rssiDbm.toFloat())
                        drawCircle(
                            color = lineColor.copy(alpha = 0.3f),
                            radius = 8.dp.toPx(),
                            center = Offset(lastX, lastY)
                        )
                        drawCircle(
                            color = Color.White,
                            radius = 4.dp.toPx(),
                            center = Offset(lastX, lastY)
                        )
                    } else if (samples.size == 1) {
                        val y = yForDbm(samples.first().rssiDbm.toFloat())
                        drawCircle(
                            color = lineColor,
                            radius = 5.dp.toPx(),
                            center = Offset(size.width / 2f, y)
                        )
                    }
                }

                // Calibrated Y-axis dBm labels aligned directly with grid lines
                val labelColorMap = listOf(
                    -40f to Color.White.copy(alpha = 0.55f),
                    -55f to Color(0xFF69F0AE).copy(alpha = 0.75f),
                    -70f to Color(0xFFFFD54F).copy(alpha = 0.75f),
                    -85f to Color(0xFFFF8A65).copy(alpha = 0.75f)
                )
                labelColorMap.forEach { (dbm, col) ->
                    val topOffset = (plotHeight * yFracForDbm(dbm) - 12.dp).coerceAtLeast(0.dp)
                    Text(
                        text = "${dbm.toInt()} dBm",
                        fontSize = 9.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = col,
                        modifier = Modifier.padding(top = topOffset)
                    )
                }

                if (samples.isEmpty()) {
                    Text(
                        text = "En attente d'échantillons RF…",
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = Color.White.copy(alpha = 0.55f),
                        modifier = Modifier.align(Alignment.Center)
                    )
                }
            }

            // Legend + Live Telemetry Stats Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    LegendDot("RSSI (dBm)", lineColor)
                    if (showSnrOverlay) LegendDot("SNR (dB)", Color(0xFF38BDF8))
                    if (showCcqOverlay) LegendDot("CCQ (%)", Color(0xFFFBBF24))
                }
                Text(
                    text = rfJitterDb?.let { "Stabilité ±$it dB" } ?: "Stabilité —",
                    fontSize = 11.sp,
                    fontFamily = JetBrainsMonoFontFamily,
                    color = AfroTextMuted
                )
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ChartStatBox("Actuel", latest?.let { "${it.rssiDbm} dBm" } ?: "—", Modifier.weight(1f))
                ChartStatBox("Min", minRssi?.let { "$it dBm" } ?: "—", Modifier.weight(1f))
                ChartStatBox("Moy", avgRssi?.let { "$it dBm" } ?: "—", Modifier.weight(1f))
                ChartStatBox("Pic", maxRssi?.let { "$it dBm" } ?: "—", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun LegendDot(label: String, color: Color) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(color)
        )
        Spacer(modifier = Modifier.width(4.dp))
        Text(text = label, fontSize = 10.sp, color = AfroTextMuted)
    }
}

@Composable
private fun ChartStatBox(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = Color(0xFFF4F8F6),
        shape = RoundedCornerShape(10.dp),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(text = label, fontSize = 10.sp, color = AfroTextMuted)
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 11.sp,
                color = AfroTextInk
            )
        }
    }
}
