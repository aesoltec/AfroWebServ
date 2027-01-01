package com.aesoltec.afrowebserv.ui.antennes

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.network.RadioLinkReading
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

@Composable
internal fun SignalGaugeHeroCard(
    reading: RadioLinkReading?,
    peakRssiDbm: Int?,
    targetThresholdDbm: Int,
    history: List<Int>,
    onResetPeak: () -> Unit
) {
    val rssi = reading?.rssiDbm
    val normalizedTarget = remember(rssi) {
        if (rssi != null) ((rssi + 100f) / 65f).coerceIn(0f, 1f) else 0f
    }
    val animatedFraction by animateFloatAsState(
        targetValue = normalizedTarget,
        animationSpec = tween(durationMillis = 320),
        label = "rssiGauge"
    )

    val signalColor = when {
        rssi == null -> Color(0xFF94A3B8)
        rssi >= -55 -> Color(0xFF00E676)
        rssi >= -65 -> Color(0xFF69F0AE)
        rssi >= -75 -> Color(0xFFFFD54F)
        rssi >= -85 -> Color(0xFFFF9800)
        else -> Color(0xFFFF5252)
    }

    val avgDbm = remember(history.size, history.lastOrNull()) {
        if (history.isEmpty()) null else history.average().roundToInt()
    }
    val deltaFromPeak = if (rssi != null && peakRssiDbm != null) rssi - peakRssiDbm else null

    Card(
        shape = RoundedCornerShape(22.dp),
        elevation = CardDefaults.cardElevation(defaultElevation = 4.dp),
        modifier = Modifier.fillMaxWidth().testTag("rf_signal_hero_card")
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.verticalGradient(
                        listOf(Color(0xFF0B231B), Color(0xFF123629))
                    )
                )
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = reading?.targetName ?: "En attente de télémétrie RF",
                        color = Color.White,
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = if (reading != null) {
                            "${reading.macOrBssid} · ${reading.channelInfo}"
                        } else {
                            "Sélectionnez un routeur MikroTik ou le Wi-Fi appareil"
                        },
                        color = Color.White.copy(alpha = 0.72f),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                IconButton(
                    onClick = onResetPeak,
                    modifier = Modifier.testTag("btn_reset_peak_rssi")
                ) {
                    Icon(
                        imageVector = Icons.Default.RestartAlt,
                        contentDescription = "Réinitialiser le pic",
                        tint = Color(0xFFFFE082)
                    )
                }
            }

            // Radial Gauge + Peak Stats
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier.size(164.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(8.dp)) {
                        val strokePx = 15.dp.toPx()
                        val startAngle = 140f
                        val sweepMax = 260f

                        // Background track
                        drawArc(
                            color = Color.White.copy(alpha = 0.14f),
                            startAngle = startAngle,
                            sweepAngle = sweepMax,
                            useCenter = false,
                            style = Stroke(width = strokePx, cap = StrokeCap.Round)
                        )

                        // Active arc
                        if (rssi != null) {
                            drawArc(
                                color = signalColor,
                                startAngle = startAngle,
                                sweepAngle = sweepMax * animatedFraction,
                                useCenter = false,
                                style = Stroke(width = strokePx, cap = StrokeCap.Round)
                            )
                        }

                        // Target threshold marker tick
                        val targetNorm = ((targetThresholdDbm + 100f) / 65f).coerceIn(0f, 1f)
                        val targetRad = (startAngle + sweepMax * targetNorm) * (PI / 180.0)
                        val radius = size.minDimension / 2f
                        val cx = size.width / 2f
                        val cy = size.height / 2f
                        drawCircle(
                            color = Color.White,
                            radius = 4.dp.toPx(),
                            center = Offset(
                                x = cx + (radius * cos(targetRad)).toFloat(),
                                y = cy + (radius * sin(targetRad)).toFloat()
                            )
                        )

                        // Peak marker tick (gold)
                        if (peakRssiDbm != null) {
                            val peakNorm = ((peakRssiDbm + 100f) / 65f).coerceIn(0f, 1f)
                            val peakRad = (startAngle + sweepMax * peakNorm) * (PI / 180.0)
                            drawCircle(
                                color = Color(0xFFFFD54F),
                                radius = 5.5.dp.toPx(),
                                center = Offset(
                                    x = cx + (radius * cos(peakRad)).toFloat(),
                                    y = cy + (radius * sin(peakRad)).toFloat()
                                )
                            )
                        }
                    }

                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            text = if (rssi != null) "$rssi" else "--",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            fontSize = 34.sp,
                            color = signalColor,
                            modifier = Modifier.testTag("rf_rssi_value")
                        )
                        Text(
                            text = "dBm",
                            fontSize = 12.sp,
                            color = Color.White.copy(alpha = 0.78f)
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Surface(
                            color = signalColor.copy(alpha = 0.20f),
                            shape = RoundedCornerShape(8.dp)
                        ) {
                            Text(
                                text = reading?.quality?.label ?: "Hors ligne",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Bold,
                                color = signalColor,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(12.dp))

                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    HeroMetricPill(
                        label = "Pic session",
                        value = peakRssiDbm?.let { "$it dBm" } ?: "—",
                        accent = Color(0xFFFFD54F)
                    )
                    HeroMetricPill(
                        label = "Écart au pic",
                        value = deltaFromPeak?.let { if (it == 0) "AU PIC" else "$it dB" } ?: "—",
                        accent = if (deltaFromPeak == 0) Color(0xFF00E676) else Color.White
                    )
                    HeroMetricPill(
                        label = "Moyenne (${history.size})",
                        value = avgDbm?.let { "$it dBm" } ?: "—",
                        accent = Color(0xFF80CBC4)
                    )
                }
            }

            // Secondary RF metrics row (SNR / CCQ / TX-RX)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                SubMetricTile(
                    label = "SNR",
                    value = reading?.snrDb?.let { "$it dB" } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                SubMetricTile(
                    label = "CCQ",
                    value = reading?.effectiveCcq?.let { "$it %" } ?: "—",
                    modifier = Modifier.weight(1f)
                )
                SubMetricTile(
                    label = "TX / RX",
                    value = if (reading != null) "${reading.txRate}" else "—",
                    modifier = Modifier.weight(1.3f)
                )
            }

            // Rolling Signal Waveform (40 samples)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Tendance RSSI (40 derniers échantillons)",
                        fontSize = 11.sp,
                        color = Color.White.copy(alpha = 0.72f)
                    )
                    Text(
                        text = "Cible $targetThresholdDbm dBm",
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = Color(0xFFFFE082)
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(78.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .background(Color.Black.copy(alpha = 0.28f))
                        .padding(horizontal = 8.dp, vertical = 6.dp)
                ) {
                    Canvas(modifier = Modifier.fillMaxSize()) {
                        val minDbm = -95f
                        val maxDbm = -30f
                        fun yFor(dbm: Float): Float {
                            val norm = ((dbm - minDbm) / (maxDbm - minDbm)).coerceIn(0f, 1f)
                            return size.height * (1f - norm)
                        }

                        // Target threshold dashed line
                        val ty = yFor(targetThresholdDbm.toFloat())
                        drawLine(
                            color = Color(0xFFFFE082).copy(alpha = 0.65f),
                            start = Offset(0f, ty),
                            end = Offset(size.width, ty),
                            strokeWidth = 1.5.dp.toPx(),
                            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f))
                        )

                        if (history.size >= 2) {
                            val stepX = size.width / (history.size - 1).coerceAtLeast(1)
                            val linePath = Path()
                            val fillPath = Path()

                            history.forEachIndexed { index, value ->
                                val x = index * stepX
                                val y = yFor(value.toFloat())
                                if (index == 0) {
                                    linePath.moveTo(x, y)
                                    fillPath.moveTo(x, size.height)
                                    fillPath.lineTo(x, y)
                                } else {
                                    linePath.lineTo(x, y)
                                    fillPath.lineTo(x, y)
                                }
                            }
                            fillPath.lineTo((history.size - 1) * stepX, size.height)
                            fillPath.close()

                            drawPath(
                                path = fillPath,
                                brush = Brush.verticalGradient(
                                    listOf(signalColor.copy(alpha = 0.35f), Color.Transparent)
                                )
                            )
                            drawPath(
                                path = linePath,
                                color = signalColor,
                                style = Stroke(width = 2.4.dp.toPx(), cap = StrokeCap.Round)
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HeroMetricPill(label: String, value: String, accent: Color) {
    Surface(
        color = Color.White.copy(alpha = 0.08f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(label, fontSize = 11.sp, color = Color.White.copy(alpha = 0.72f))
            Text(
                value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = accent
            )
        }
    }
}

@Composable
private fun SubMetricTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(
        color = Color.White.copy(alpha = 0.08f),
        shape = RoundedCornerShape(10.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp)) {
            Text(label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.68f))
            Text(
                value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 12.sp,
                color = Color.White,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}
