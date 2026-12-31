package com.aesoltec.afrowebserv.ui.scanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Info
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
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
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.network.ChannelCongestionMetric
import com.aesoltec.afrowebserv.data.network.ConnectedWifiInfo
import com.aesoltec.afrowebserv.data.network.WifiAccessPointItem
import com.aesoltec.afrowebserv.data.network.WifiBand
import com.aesoltec.afrowebserv.data.network.WifiChannelAnalysisReport
import com.aesoltec.afrowebserv.data.network.WifiChannelAnalyzer
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDeep
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.abs

private val SPECTRUM_PALETTE = listOf(
    Color(0xFF00796B),
    Color(0xFF1976D2),
    Color(0xFFF57C00),
    Color(0xFF7B1FA2),
    Color(0xFFC2185B),
    Color(0xFF0097A7),
    Color(0xFF5D4037),
    Color(0xFF388E3C)
)

@Composable
fun WifiChannelAnalyzerCard(
    accessPoints: List<WifiAccessPointItem>,
    connected: ConnectedWifiInfo,
    selectedBandFilter: WifiBand,
    modifier: Modifier = Modifier
) {
    var manualBand by remember { mutableStateOf<WifiBand?>(null) }
    var excludeConnected by remember { mutableStateOf(true) }

    val activeBand = when {
        selectedBandFilter != WifiBand.ALL -> selectedBandFilter
        manualBand != null -> manualBand!!
        else -> WifiChannelAnalyzer.resolveDefaultBand(accessPoints, connected)
    }

    val report = remember(accessPoints, activeBand, connected, excludeConnected) {
        WifiChannelAnalyzer.analyze(
            accessPoints = accessPoints,
            band = activeBand,
            connectedInfo = connected,
            excludeConnectedAp = excludeConnected
        )
    }

    val bandAps = remember(accessPoints, activeBand) {
        accessPoints.filter { it.band == activeBand && it.channel > 0 }
    }

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = modifier
            .fillMaxWidth()
            .testTag("wifi_channel_analyzer_card")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(34.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(AfroGreenContainer),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = Icons.Default.GraphicEq,
                            contentDescription = null,
                            tint = AfroGreenPrimary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    Column {
                        Text(
                            text = "Analyseur de Canaux Wi-Fi",
                            fontWeight = FontWeight.Bold,
                            fontSize = 14.sp,
                            color = AfroTextInk
                        )
                        Text(
                            text = "Congestion spectrale ${activeBand.label} · ${report.apCountInBand} AP détecté(s)",
                            fontSize = 11.sp,
                            color = AfroTextMuted
                        )
                    }
                }

                // Optimal channel pill
                report.bestPrimaryChannel?.let { bestCh ->
                    val pillColor = congestionColor(report.bestPrimaryScore)
                    Surface(
                        color = pillColor.copy(alpha = 0.14f),
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(1.dp, pillColor.copy(alpha = 0.45f)),
                        modifier = Modifier.testTag("wifi_best_channel_badge")
                    ) {
                        Column(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                            horizontalAlignment = Alignment.CenterHorizontally
                        ) {
                            Text(
                                text = "OPTIMAL",
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                color = pillColor
                            )
                            Text(
                                text = "CH $bestCh",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.ExtraBold,
                                color = pillColor
                            )
                        }
                    }
                }
            }

            // Band quick pills (only shown when parent filter is ALL) + self-AP toggle
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (selectedBandFilter == WifiBand.ALL) {
                    listOf(WifiBand.BAND_24, WifiBand.BAND_5, WifiBand.BAND_6).forEach { band ->
                        FilterChip(
                            selected = activeBand == band,
                            onClick = { manualBand = band },
                            label = { Text(band.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AfroGreenDeep,
                                selectedLabelColor = Color.White
                            ),
                            modifier = Modifier.testTag("analyzer_band_${band.name.lowercase()}")
                        )
                    }
                }
                FilterChip(
                    selected = excludeConnected,
                    onClick = { excludeConnected = !excludeConnected },
                    label = { Text("Hors AP actif", fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AfroGreenPrimary,
                        selectedLabelColor = Color.White
                    ),
                    modifier = Modifier.testTag("analyzer_exclude_connected_chip")
                )
            }

            // Spectral Canvas or Empty state
            if (bandAps.isEmpty()) {
                Surface(
                    color = Color(0xFFF6F9F7),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Info,
                            contentDescription = null,
                            tint = AfroTextMuted,
                            modifier = Modifier.size(20.dp)
                        )
                        Text(
                            text = "Aucun point d'accès ${activeBand.label} en mémoire. Appuyez sur « Scanner Wi-Fi » pour tracer l'occupation des canaux.",
                            fontSize = 11.5.sp,
                            color = AfroTextMuted
                        )
                    }
                }
            } else if (activeBand == WifiBand.BAND_24) {
                Spectrum24GhzCanvas(
                    aps = bandAps,
                    report = report,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(164.dp)
                        .testTag("wifi_spectrum_canvas")
                )
            } else {
                ChannelCongestionBarsCanvas(
                    report = report,
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(152.dp)
                        .testTag("wifi_spectrum_canvas")
                )
            }

            // Recommendation strip
            val recBg = when {
                report.bestPrimaryScore < 35f -> AfroGreenContainer
                report.bestPrimaryScore < 65f -> AfroWarningBg
                else -> AfroErrorContainer
            }
            val recFg = when {
                report.bestPrimaryScore < 35f -> AfroGreenDeep
                report.bestPrimaryScore < 65f -> AfroWarningText
                else -> AfroError
            }
            Surface(
                color = recBg,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(10.dp),
                    verticalAlignment = Alignment.Top,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.CheckCircle,
                        contentDescription = null,
                        tint = recFg,
                        modifier = Modifier
                            .padding(top = 1.dp)
                            .size(16.dp)
                    )
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            text = report.recommendationText,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = recFg
                        )
                        val bestMetric = report.bestPrimaryChannel?.let { ch ->
                            report.channelMetrics.firstOrNull { it.channel == ch }
                        }
                        if (bestMetric != null && report.apCountInBand > 0) {
                            Text(
                                text = "CH ${bestMetric.channel} : ${bestMetric.coChannelCount} co-canal · ${bestMetric.overlappingCount} recouvrement(s) · score ${bestMetric.congestionScore.toInt()}/100" +
                                    (if (report.bestDfsChannel != null && report.bestDfsScore != null) {
                                        " · DFS CH ${report.bestDfsChannel} (${report.bestDfsScore.toInt()}%)"
                                    } else ""),
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                color = recFg.copy(alpha = 0.85f),
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }

            // Compact top-3 channel ranking
            if (report.apCountInBand > 0) {
                val topChannels = remember(report) {
                    val primaryPool = when (activeBand) {
                        WifiBand.BAND_24 -> report.channelMetrics.filter { it.isRecommendedStandard }
                        else -> report.channelMetrics.filter { !it.isDfs }.ifEmpty { report.channelMetrics }
                    }
                    primaryPool.sortedBy { it.congestionScore }.take(3)
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    topChannels.forEachIndexed { idx, metric ->
                        ChannelRankMiniChip(
                            rank = idx + 1,
                            metric = metric,
                            isBest = metric.channel == report.bestPrimaryChannel,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ChannelRankMiniChip(
    rank: Int,
    metric: ChannelCongestionMetric,
    isBest: Boolean,
    modifier: Modifier = Modifier
) {
    val color = congestionColor(metric.congestionScore)
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = if (isBest) AfroGreenContainer.copy(alpha = 0.7f) else Color(0xFFF6F7F8),
        border = BorderStroke(1.dp, if (isBest) AfroGreenPrimary.copy(alpha = 0.5f) else AfroOutline),
        modifier = modifier
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "#$rank · CH ${metric.channel}",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                fontSize = 10.5.sp,
                color = if (isBest) AfroGreenDeep else AfroTextInk
            )
            Text(
                text = "${metric.congestionScore.toInt()}% (${metric.ratingLabel})",
                fontSize = 9.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = color,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun Spectrum24GhzCanvas(
    aps: List<WifiAccessPointItem>,
    report: WifiChannelAnalysisReport,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val dashEffect = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f), 0f) }
    val gridDash = remember { PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f) }
    val archPath = remember { Path() }
    val fillPath = remember { Path() }

    val labelPaint = remember(density) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textSize = with(density) { 9.5.sp.toPx() }
            color = android.graphics.Color.parseColor("#5A6862")
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }
    val yLabelPaint = remember(density) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textSize = with(density) { 8.5.sp.toPx() }
            color = android.graphics.Color.parseColor("#6E7B75")
            textAlign = android.graphics.Paint.Align.RIGHT
        }
    }
    val bestPaint = remember(density) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textSize = with(density) { 9.sp.toPx() }
            color = android.graphics.Color.parseColor("#0B6E4F")
            textAlign = android.graphics.Paint.Align.CENTER
            isFakeBoldText = true
        }
    }

    val talkback = "Spectre Wi-Fi 2,4 GHz avec ${aps.size} points d'accès. " +
        "Canal optimal recommandé : canal ${report.bestPrimaryChannel ?: 1}, score de congestion ${report.bestPrimaryScore.toInt()} pour cent."

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF7FAF8))
            .semantics { contentDescription = talkback }
    ) {
        val padLeft = 32.dp.toPx()
        val padRight = 12.dp.toPx()
        val padTop = 18.dp.toPx()
        val padBottom = 22.dp.toPx()
        val chartW = (size.width - padLeft - padRight).coerceAtLeast(10f)
        val chartH = (size.height - padTop - padBottom).coerceAtLeast(10f)
        val bottomY = padTop + chartH

        // Horizontal dBm grid (-100 to -30)
        val minDbm = -100f
        val maxDbm = -30f
        val dbmSpan = maxDbm - minDbm
        listOf(-40, -60, -80, -100).forEach { dbm ->
            val y = padTop + (1f - (dbm - minDbm) / dbmSpan) * chartH
            drawLine(
                color = Color(0xFFDCE5E0),
                start = Offset(padLeft, y),
                end = Offset(padLeft + chartW, y),
                strokeWidth = 1.dp.toPx(),
                pathEffect = if (dbm == -100) null else gridDash
            )
            drawContext.canvas.nativeCanvas.drawText(
                "$dbm",
                padLeft - 5.dp.toPx(),
                y + 3.dp.toPx(),
                yLabelPaint
            )
        }

        // Map channel space [-1 .. 15] so outer arches (ch 1 and ch 13) fit cleanly
        val minChX = -1f
        val maxChX = 15f
        val chSpan = maxChX - minChX
        fun chToX(chFloat: Float): Float = padLeft + ((chFloat - minChX) / chSpan) * chartW

        // Highlight optimal channel vertical marker
        report.bestPrimaryChannel?.let { bestCh ->
            val bx = chToX(bestCh.toFloat())
            drawLine(
                color = AfroGreenPrimary,
                start = Offset(bx, padTop),
                end = Offset(bx, bottomY),
                strokeWidth = 1.8.dp.toPx(),
                pathEffect = dashEffect
            )
            drawContext.canvas.nativeCanvas.drawText(
                "★ $bestCh",
                bx,
                padTop - 4.dp.toPx(),
                bestPaint
            )
        }

        // Draw Gaussian/raised-cosine arch for each AP (weakest first so strongest/connected stand out)
        val sortedAps = aps.sortedBy { if (it.isConnected) 1 else 0 }.take(18)
        sortedAps.forEachIndexed { idx, ap ->
            val color = if (ap.isConnected) AfroGreenPrimary else SPECTRUM_PALETTE[idx % SPECTRUM_PALETTE.size]
            val halfSpanChannels = ((ap.channelWidthMhz.coerceAtLeast(20) / 2f) / 5f).coerceAtLeast(2.2f)
            val leftCh = ap.channel - halfSpanChannels
            val rightCh = ap.channel + halfSpanChannels
            val peakNorm = ((ap.rssiDbm.toFloat() - minDbm) / dbmSpan).coerceIn(0.06f, 1f)
            val peakY = bottomY - peakNorm * chartH

            archPath.reset()
            fillPath.reset()
            val steps = 28
            for (s in 0..steps) {
                val t = s / steps.toFloat()
                val chF = leftCh + (rightCh - leftCh) * t
                val x = chToX(chF).coerceIn(padLeft, padLeft + chartW)
                val dist = abs(t - 0.5f) * 2f // 0 at center, 1 at edges
                val envelope = (1f - dist * dist).coerceAtLeast(0f)
                val y = bottomY - (bottomY - peakY) * envelope
                if (s == 0) {
                    archPath.moveTo(x, y)
                    fillPath.moveTo(x, bottomY)
                    fillPath.lineTo(x, y)
                } else {
                    archPath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(chToX(rightCh).coerceIn(padLeft, padLeft + chartW), bottomY)
            fillPath.close()

            drawPath(
                path = fillPath,
                brush = Brush.verticalGradient(
                    colors = listOf(
                        color.copy(alpha = if (ap.isConnected) 0.28f else 0.14f),
                        color.copy(alpha = 0.02f)
                    ),
                    startY = peakY,
                    endY = bottomY
                )
            )
            drawPath(
                path = archPath,
                color = color.copy(alpha = if (ap.isConnected) 1f else 0.85f),
                style = Stroke(width = if (ap.isConnected) 2.4.dp.toPx() else 1.5.dp.toPx(), cap = StrokeCap.Round)
            )
        }

        // X-axis channel labels 1..13 (bold highlight on non-overlapping 1, 6, 11)
        for (ch in 1..13) {
            val x = chToX(ch.toFloat())
            val isStd = ch in WifiChannelAnalyzer.NON_OVERLAPPING_24
            labelPaint.isFakeBoldText = isStd || ch == report.bestPrimaryChannel
            labelPaint.color = when {
                ch == report.bestPrimaryChannel -> android.graphics.Color.parseColor("#0B6E4F")
                isStd -> android.graphics.Color.parseColor("#1B2420")
                else -> android.graphics.Color.parseColor("#7E8B85")
            }
            drawContext.canvas.nativeCanvas.drawText(
                ch.toString(),
                x,
                size.height - 6.dp.toPx(),
                labelPaint
            )
        }
    }
}

@Composable
private fun ChannelCongestionBarsCanvas(
    report: WifiChannelAnalysisReport,
    modifier: Modifier = Modifier
) {
    val density = LocalDensity.current
    val labelPaint = remember(density) {
        android.graphics.Paint().apply {
            isAntiAlias = true
            textSize = with(density) { 8.sp.toPx() }
            color = android.graphics.Color.parseColor("#5A6862")
            textAlign = android.graphics.Paint.Align.CENTER
        }
    }

    val metrics = report.channelMetrics
    val talkback = "Diagramme de congestion des canaux ${report.band.label}. " +
        "Canal optimal non-DFS : canal ${report.bestPrimaryChannel ?: "aucun"}, score ${report.bestPrimaryScore.toInt()} pour cent."

    Canvas(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(Color(0xFFF7FAF8))
            .semantics { contentDescription = talkback }
    ) {
        if (metrics.isEmpty()) return@Canvas
        val padLeft = 10.dp.toPx()
        val padRight = 10.dp.toPx()
        val padTop = 18.dp.toPx()
        val padBottom = 22.dp.toPx()
        val chartW = (size.width - padLeft - padRight).coerceAtLeast(10f)
        val chartH = (size.height - padTop - padBottom).coerceAtLeast(10f)
        val bottomY = padTop + chartH

        // Baseline
        drawLine(
            color = Color(0xFFD0DDD6),
            start = Offset(padLeft, bottomY),
            end = Offset(padLeft + chartW, bottomY),
            strokeWidth = 1.dp.toPx()
        )

        val slotW = chartW / metrics.size.toFloat()
        val barW = (slotW * 0.68f).coerceIn(4.dp.toPx(), 18.dp.toPx())
        val labelStep = if (metrics.size > 16) 2 else 1

        metrics.forEachIndexed { idx, m ->
            val cx = padLeft + slotW * (idx + 0.5f)
            val isBest = m.channel == report.bestPrimaryChannel
            val isCurrent = m.channel == report.currentChannel
            val barFraction = (m.congestionScore / 100f).coerceIn(0.05f, 1f)
            val barH = chartH * barFraction
            val barColor = when {
                isBest -> AfroGreenPrimary
                m.congestionScore < 20f -> Color(0xFF81C784)
                m.congestionScore < 45f -> Color(0xFFFFB74D)
                m.congestionScore < 70f -> AfroOrange
                else -> AfroError
            }

            drawRoundRect(
                color = if (m.isDfs) barColor.copy(alpha = 0.62f) else barColor,
                topLeft = Offset(cx - barW / 2f, bottomY - barH),
                size = Size(barW, barH),
                cornerRadius = CornerRadius(3.dp.toPx(), 3.dp.toPx())
            )

            if (isBest) {
                drawCircle(
                    color = AfroGreenPrimary,
                    radius = 3.5.dp.toPx(),
                    center = Offset(cx, padTop - 8.dp.toPx())
                )
            } else if (isCurrent) {
                drawCircle(
                    color = Color(0xFF1976D2),
                    radius = 3.dp.toPx(),
                    center = Offset(cx, padTop - 8.dp.toPx())
                )
            }

            if (idx % labelStep == 0 || isBest) {
                labelPaint.isFakeBoldText = isBest || isCurrent
                labelPaint.color = when {
                    isBest -> android.graphics.Color.parseColor("#0B6E4F")
                    m.isDfs -> android.graphics.Color.parseColor("#8A9691")
                    else -> android.graphics.Color.parseColor("#475550")
                }
                drawContext.canvas.nativeCanvas.drawText(
                    m.channel.toString(),
                    cx,
                    size.height - 6.dp.toPx(),
                    labelPaint
                )
            }
        }
    }
}

private fun congestionColor(score: Float): Color = when {
    score < 20f -> AfroGreenPrimary
    score < 45f -> Color(0xFF2E7D32)
    score < 70f -> AfroOrange
    else -> AfroError
}
