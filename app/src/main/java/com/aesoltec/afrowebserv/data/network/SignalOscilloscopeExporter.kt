package com.aesoltec.afrowebserv.data.network

import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.LinearGradient
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Shader
import android.graphics.Typeface
import androidx.core.content.FileProvider
import com.aesoltec.afrowebserv.ui.antennes.RadioSamplePoint
import java.io.File
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class SignalCorrelationStats(
    val sampleCount: Int,
    val probeCount: Int,
    val lostCount: Int,
    val avgRttMs: Double?,
    val maxRttMs: Double?,
    val lossPercent: Double?,
    val avgRssiDbm: Int?,
    val interferenceSuspected: Boolean
)

/**
 * Computes RF ↔ ICMP correlation metrics and renders high-contrast PNG snapshots of the
 * real-time alignment oscilloscope (`INNOV-11`).
 */
object SignalOscilloscopeExporter {
    private val SAFE_NAME_REGEX = Regex("[^a-zA-Z0-9_-]+")
    private const val MIN_DBM = -100f
    private const val MAX_DBM = -30f
    private const val MAX_RTT_DISPLAY_MS = 250f

    fun safeSnapshotFileName(targetLabel: String, timestampMs: Long = System.currentTimeMillis()): String {
        val base = targetLabel.trim()
            .replace(SAFE_NAME_REGEX, "_")
            .trim('_')
            .take(36)
            .ifBlank { "alignement" }
        val stamp = SimpleDateFormat("yyyyMMdd-HHmmss", Locale.US).format(Date(timestampMs))
        return "oscillo-$base-$stamp.png"
    }

    fun computeCorrelationStats(samples: List<RadioSamplePoint>): SignalCorrelationStats {
        if (samples.isEmpty()) {
            return SignalCorrelationStats(
                sampleCount = 0,
                probeCount = 0,
                lostCount = 0,
                avgRttMs = null,
                maxRttMs = null,
                lossPercent = null,
                avgRssiDbm = null,
                interferenceSuspected = false
            )
        }
        val probed = samples.filter { it.rttMs != null || it.packetLost }
        val rtts = probed.mapNotNull { it.rttMs }
        val lost = probed.count { it.packetLost }
        val avgRtt = if (rtts.isEmpty()) null else ((rtts.average() * 10.0).roundToInt() / 10.0)
        val maxRtt = rtts.maxOrNull()?.let { (it * 10.0).roundToInt() / 10.0 }
        val lossPct = if (probed.isEmpty()) null else (((lost * 100.0) / probed.size) * 10.0).roundToInt() / 10.0
        val avgRssi = samples.map { it.rssiDbm }.average().roundToInt()

        // Strong RF (>= -68 dBm) paired with high packet loss (>= 10%) or high latency (>= 80 ms)
        // signals interference, DFS radar jumps, or upstream congestion.
        val interference = avgRssi >= -68 && (
            (lossPct != null && lossPct >= 10.0) ||
                (avgRtt != null && avgRtt >= 80.0)
            )

        return SignalCorrelationStats(
            sampleCount = samples.size,
            probeCount = probed.size,
            lostCount = lost,
            avgRttMs = avgRtt,
            maxRttMs = maxRtt,
            lossPercent = lossPct,
            avgRssiDbm = avgRssi,
            interferenceSuspected = interference
        )
    }

    /**
     * Renders a crisp 1200x680 PNG snapshot into `cacheDir/reports/` and returns a FileProvider
     * share intent.
     */
    fun exportAndSharePng(
        context: Context,
        targetLabel: String,
        samples: List<RadioSamplePoint>,
        targetThresholdDbm: Int,
        peakRssiDbm: Int?,
        probeHost: String = ""
    ): Result<Pair<File, Intent>> = runCatching {
        require(samples.isNotEmpty()) { "Aucun échantillon RF à capturer." }
        val bitmap = renderBitmap(
            targetLabel = targetLabel.ifBlank { "Liaison Radio" },
            samples = samples,
            targetThresholdDbm = targetThresholdDbm,
            peakRssiDbm = peakRssiDbm,
            probeHost = probeHost
        )
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val outFile = File(reportsDir, safeSnapshotFileName(targetLabel))
        val baseCanonical = reportsDir.canonicalPath + File.separator
        require(outFile.canonicalPath.startsWith(baseCanonical)) { "Chemin de capture non autorisé." }

        try {
            FileOutputStream(outFile).use { fos ->
                bitmap.compress(Bitmap.CompressFormat.PNG, 95, fos)
            }
        } finally {
            bitmap.recycle()
        }

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "image/png"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Snapshot RF ↔ ICMP · $targetLabel")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        outFile to shareIntent
    }

    private fun renderBitmap(
        targetLabel: String,
        samples: List<RadioSamplePoint>,
        targetThresholdDbm: Int,
        peakRssiDbm: Int?,
        probeHost: String
    ): Bitmap {
        val w = 1200
        val h = 680
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val canvas = Canvas(bmp)

        val stats = computeCorrelationStats(samples)
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.FRANCE).format(Date())

        // Outer background
        canvas.drawColor(Color.parseColor("#061710"))

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 28f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val metaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#A7C7B9")
            textSize = 18f
            typeface = Typeface.MONOSPACE
        }
        val smallPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#CFE6DC")
            textSize = 16f
            typeface = Typeface.MONOSPACE
        }

        canvas.drawText("AfroWebServ · Oscilloscope RF ↔ Latence ICMP", 40f, 52f, titlePaint)
        val probeMeta = if (probeHost.isNotBlank()) " · Sonde : $probeHost" else ""
        canvas.drawText("$targetLabel$probeMeta · $dateStr", 40f, 82f, metaPaint)

        // Plot box
        val plotLeft = 100f
        val plotTop = 112f
        val plotRight = w - 44f
        val plotBottom = h - 130f
        val plotW = plotRight - plotLeft
        val plotH = plotBottom - plotTop

        fun yForDbm(dbm: Float): Float {
            val norm = ((dbm - MIN_DBM) / (MAX_DBM - MIN_DBM)).coerceIn(0f, 1f)
            return plotBottom - (norm * plotH)
        }

        fun yForRtt(ms: Double): Float {
            val norm = (ms.toFloat() / MAX_RTT_DISPLAY_MS).coerceIn(0f, 1f)
            return plotBottom - (norm * plotH)
        }

        val boxPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#0A241A")
            style = Paint.Style.FILL
        }
        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#1D4A38")
            style = Paint.Style.STROKE
            strokeWidth = 2f
        }
        val rect = RectF(plotLeft, plotTop, plotRight, plotBottom)
        canvas.drawRoundRect(rect, 14f, 14f, boxPaint)
        canvas.drawRoundRect(rect, 14f, 14f, borderPaint)

        // Quality bands
        val bandPaint = Paint().apply { style = Paint.Style.FILL }
        val y55 = yForDbm(-55f)
        val y70 = yForDbm(-70f)
        val y85 = yForDbm(-85f)
        bandPaint.color = Color.argb(18, 0, 230, 118)
        canvas.drawRect(plotLeft, plotTop, plotRight, y55, bandPaint)
        bandPaint.color = Color.argb(16, 255, 213, 79)
        canvas.drawRect(plotLeft, y70, plotRight, y85, bandPaint)
        bandPaint.color = Color.argb(22, 255, 82, 82)
        canvas.drawRect(plotLeft, y85, plotRight, plotBottom, bandPaint)

        // Grid + Y-axis labels
        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(40, 255, 255, 255)
            strokeWidth = 1.5f
        }
        listOf(-40f, -55f, -70f, -85f).forEach { lvl ->
            val gy = yForDbm(lvl)
            canvas.drawLine(plotLeft, gy, plotRight, gy, gridPaint)
            canvas.drawText("${lvl.toInt()}", 36f, gy + 6f, smallPaint)
        }

        // Target threshold dashed gold line
        val targetPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FFE082")
            strokeWidth = 2.5f
            pathEffect = DashPathEffect(floatArrayOf(14f, 10f), 0f)
        }
        val ty = yForDbm(targetThresholdDbm.toFloat())
        canvas.drawLine(plotLeft, ty, plotRight, ty, targetPaint)

        val stepX = if (samples.size <= 1) 0f else plotW / (samples.size - 1)

        // Packet loss vertical markers (red bars)
        val lossPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(210, 255, 82, 82)
            strokeWidth = 4f
        }
        samples.forEachIndexed { idx, pt ->
            if (pt.packetLost) {
                val x = if (samples.size == 1) plotLeft + plotW / 2f else plotLeft + idx * stepX
                canvas.drawLine(x, plotTop + 4f, x, plotBottom - 4f, lossPaint)
            }
        }

        // Primary RSSI curve
        val latestRssi = samples.last().rssiDbm
        val lineColor = when {
            latestRssi >= -55 -> Color.parseColor("#00E676")
            latestRssi >= -65 -> Color.parseColor("#69F0AE")
            latestRssi >= -75 -> Color.parseColor("#FFD54F")
            latestRssi >= -85 -> Color.parseColor("#FF9800")
            else -> Color.parseColor("#FF5252")
        }

        if (samples.size >= 2) {
            val linePath = Path()
            val fillPath = Path()
            samples.forEachIndexed { i, pt ->
                val x = plotLeft + i * stepX
                val y = yForDbm(pt.rssiDbm.toFloat())
                if (i == 0) {
                    linePath.moveTo(x, y)
                    fillPath.moveTo(x, plotBottom)
                    fillPath.lineTo(x, y)
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            fillPath.lineTo(plotRight, plotBottom)
            fillPath.close()

            val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                shader = LinearGradient(
                    0f, plotTop, 0f, plotBottom,
                    Color.argb(100, Color.red(lineColor), Color.green(lineColor), Color.blue(lineColor)),
                    Color.TRANSPARENT,
                    Shader.TileMode.CLAMP
                )
                style = Paint.Style.FILL
            }
            canvas.drawPath(fillPath, fillPaint)

            val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = lineColor
                strokeWidth = 4.5f
                style = Paint.Style.STROKE
                strokeJoin = Paint.Join.ROUND
                strokeCap = Paint.Cap.ROUND
            }
            canvas.drawPath(linePath, strokePaint)
        }

        // RTT dots (0..250 ms orange/amber)
        val rttPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.parseColor("#FF9800")
            style = Paint.Style.FILL
        }
        val rttLinePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(170, 255, 152, 0)
            strokeWidth = 2.2f
            style = Paint.Style.STROKE
            pathEffect = DashPathEffect(floatArrayOf(6f, 6f), 0f)
        }
        val rttPath = Path()
        var rttStarted = false
        samples.forEachIndexed { idx, pt ->
            val rtt = pt.rttMs
            if (rtt != null) {
                val x = if (samples.size == 1) plotLeft + plotW / 2f else plotLeft + idx * stepX
                val y = yForRtt(rtt)
                if (!rttStarted) {
                    rttPath.moveTo(x, y)
                    rttStarted = true
                } else {
                    rttPath.lineTo(x, y)
                }
                canvas.drawCircle(x, y, 5.5f, rttPaint)
            }
        }
        if (rttStarted) canvas.drawPath(rttPath, rttLinePaint)

        // Bottom metrics footer
        val minRssi = samples.minOf { it.rssiDbm }
        val maxRssi = samples.maxOf { it.rssiDbm }
        val rssiJitter = if (samples.size < 2) 0.0 else {
            val d = samples.map { it.rssiDbm }.zipWithNext { a, b -> abs(b - a) }
            ((d.average() * 10.0).roundToInt() / 10.0)
        }
        val rttStr = stats.avgRttMs?.let { "${it} ms (max ${stats.maxRttMs} ms)" } ?: "—"
        val lossStr = stats.lossPercent?.let { "${it}% (${stats.lostCount}/${stats.probeCount})" } ?: "—"

        canvas.drawText(
            "RSSI : Actuel $latestRssi dBm · Min $minRssi · Moy ${stats.avgRssiDbm} · Pic ${peakRssiDbm ?: maxRssi} dBm · Gigue ±$rssiJitter dB",
            40f,
            h - 80f,
            smallPaint
        )
        canvas.drawText(
            "ICMP : RTT moy $rttStr · Pertes $lossStr · Seuil cible $targetThresholdDbm dBm",
            40f,
            h - 48f,
            smallPaint
        )
        if (stats.interferenceSuspected) {
            val warnPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.parseColor("#FF8A65")
                textSize = 16f
                typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            }
            canvas.drawText(
                "ALERTE : Signal RF fort mais latence/pertes élevées (interférence possible)",
                40f,
                h - 18f,
                warnPaint
            )
        } else {
            canvas.drawText(
                "Vert = RSSI (dBm) · Orange = RTT (0–250 ms) · Barre rouge = Paquet perdu · Or = Seuil cible",
                40f,
                h - 18f,
                metaPaint
            )
        }

        return bmp
    }
}
