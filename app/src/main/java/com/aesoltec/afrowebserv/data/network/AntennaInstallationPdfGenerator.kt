package com.aesoltec.afrowebserv.data.network

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

data class SignalSampleSnapshot(
    val rssiDbm: Int,
    val snrDb: Int? = null,
    val ccqPercent: Int? = null,
    val timestampMs: Long = System.currentTimeMillis()
)

data class AntennaReportInput(
    val clientOrSiteName: String,
    val technicianName: String,
    val equipmentLabel: String,
    val vendorOrSourceLabel: String,
    val targetMacOrIp: String,
    val channelInfo: String,
    val azimuthLabel: String,
    val note: String,
    val targetThresholdDbm: Int,
    val peakRssiDbm: Int?,
    val latestReading: RadioLinkReading?,
    val samples: List<SignalSampleSnapshot>,
    val logs: List<AlignmentLogEntry>,
    val ptpLinkResult: PtPLinkResult? = null,
    val targetAzimuthDeg: Double? = null,
    val generatedAtMs: Long = System.currentTimeMillis()
)

data class AntennaReportSummary(
    val bestRssiDbm: Int?,
    val latestRssiDbm: Int?,
    val avgRssiDbm: Double?,
    val minRssiDbm: Int?,
    val avgSnrDb: Double?,
    val avgCcqPct: Double?,
    val isThresholdMet: Boolean,
    val validationLabel: String,
    val qualityLabel: String,
    val deltaVsEstimatedDb: Double?,
    val sampleCount: Int,
    val logCount: Int
) {
    companion object {
        fun compute(input: AntennaReportInput): AntennaReportSummary {
            val allRssi = buildList {
                input.samples.forEach { add(it.rssiDbm) }
                if (isEmpty()) {
                    input.logs.forEach { add(it.rssiDbm) }
                }
                if (isEmpty() && input.latestReading != null) {
                    add(input.latestReading.rssiDbm)
                }
            }
            val latestRssi = input.latestReading?.rssiDbm
                ?: input.samples.lastOrNull()?.rssiDbm
                ?: input.logs.firstOrNull()?.rssiDbm
            val bestRssi = listOfNotNull(
                input.peakRssiDbm,
                allRssi.maxOrNull(),
                input.logs.maxOfOrNull { it.peakRssiDbm }
            ).maxOrNull()
            val avgRssi = if (allRssi.isNotEmpty()) allRssi.average() else null
            val minRssi = allRssi.minOrNull()

            val snrValues = buildList {
                input.samples.mapNotNullTo(this) { it.snrDb }
                if (isEmpty()) input.logs.mapNotNullTo(this) { it.snrDb }
                if (isEmpty()) input.latestReading?.snrDb?.let { add(it) }
            }
            val ccqValues = buildList {
                input.samples.mapNotNullTo(this) { it.ccqPercent }
                if (isEmpty()) input.logs.mapNotNullTo(this) { it.ccqPercent }
                if (isEmpty()) input.latestReading?.effectiveCcq?.let { add(it) }
            }

            val refRssiForValidation = bestRssi ?: latestRssi
            val thresholdMet = refRssiForValidation != null && refRssiForValidation >= input.targetThresholdDbm
            val validationLabel = when {
                refRssiForValidation == null -> "EN ATTENTE"
                thresholdMet -> "CONFORME"
                else -> "À OPTIMISER"
            }
            val qualityLabel = refRssiForValidation?.let { AntennaAlignmentEngine.classifySignal(it).label } ?: "—"
            val deltaVsEst = if (input.ptpLinkResult != null && refRssiForValidation != null) {
                refRssiForValidation - input.ptpLinkResult.estimatedRssiDbm
            } else {
                null
            }

            return AntennaReportSummary(
                bestRssiDbm = bestRssi,
                latestRssiDbm = latestRssi,
                avgRssiDbm = avgRssi,
                minRssiDbm = minRssi,
                avgSnrDb = if (snrValues.isNotEmpty()) snrValues.average() else null,
                avgCcqPct = if (ccqValues.isNotEmpty()) ccqValues.average() else null,
                isThresholdMet = thresholdMet,
                validationLabel = validationLabel,
                qualityLabel = qualityLabel,
                deltaVsEstimatedDb = deltaVsEst,
                sampleCount = input.samples.size,
                logCount = input.logs.size
            )
        }
    }
}

/**
 * Générateur natif de rapport d'installation d'antenne au format PDF A4 vectoriel
 * (`android.graphics.pdf.PdfDocument`, sans WebView) destiné au client final.
 * Inclut : synthèse KPI validée, graphique RSSI/SNR/CCQ, boussole d'azimut,
 * profil de Fresnel (si calculé), tableau de mesures paginé et bloc de signature.
 */
object AntennaInstallationPdfGenerator {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 34f
    private const val CONTENT_WIDTH = PAGE_WIDTH - (MARGIN_X * 2f)

    private const val COLOR_GREEN = 0xFF0B6E4F.toInt()
    private const val COLOR_GREEN_DARK = 0xFF074A35.toInt()
    private const val COLOR_GREEN_LIGHT = 0xFFE8F5EF.toInt()
    private const val COLOR_GOLD = 0xFFD4A017.toInt()
    private const val COLOR_GOLD_BG = 0xFFFEF7E0.toInt()
    private const val COLOR_GOLD_TEXT = 0xFF8A6300.toInt()
    private const val COLOR_INFO = 0xFF0284C7.toInt()
    private const val COLOR_INK = 0xFF143025.toInt()
    private const val COLOR_MUTED = 0xFF5B6F66.toInt()
    private const val COLOR_BORDER = 0xFFD6E2DC.toInt()
    private const val COLOR_ROW_ALT = 0xFFF5F9F7.toInt()
    private const val COLOR_DARK_CHART = 0xFF0D261D.toInt()
    private const val COLOR_ERROR = 0xFFB91C1C.toInt()
    private const val COLOR_ERROR_BG = 0xFFFEF2F2.toInt()

    fun buildSuggestedFilename(siteOrClient: String, nowMs: Long = System.currentTimeMillis()): String {
        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(nowMs))
        val slug = siteOrClient
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]+"), "-")
            .trim('-')
            .take(28)
            .ifBlank { "installation" }
        return "rapport-antenne-$slug-$stamp.pdf"
    }

    suspend fun generateToCacheAndGetShareIntent(
        context: Context,
        input: AntennaReportInput
    ): Intent = withContext(Dispatchers.IO) {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        // Cleanup cached reports older than 24h
        reportsDir.listFiles()
            ?.filter { it.name.startsWith("rapport-antenne-") && it.name.endsWith(".pdf") }
            ?.forEach { if (System.currentTimeMillis() - it.lastModified() > 24 * 3600_000L) it.delete() }

        val outFile = File(reportsDir, buildSuggestedFilename(input.clientOrSiteName, input.generatedAtMs))
        FileOutputStream(outFile).use { fos ->
            writePdf(fos, input)
        }
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(
                Intent.EXTRA_SUBJECT,
                "Rapport d'installation antenne — ${input.clientOrSiteName.ifBlank { "Site client" }}"
            )
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun writePdfToStream(
        output: OutputStream,
        input: AntennaReportInput
    ) = withContext(Dispatchers.IO) {
        writePdf(output, input)
    }

    private fun writePdf(output: OutputStream, input: AntennaReportInput) {
        val summary = AntennaReportSummary.compute(input)
        val doc = PdfDocument()
        try {
            val pages = mutableListOf<PdfDocument.Page>()
            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            var canvas = page.canvas

            // 1. Branded header banner
            var y = drawHeaderBanner(canvas, input, summary)

            // 2. Client & equipment metadata card
            y = drawMetadataCard(canvas, y, input)

            // 3. KPI validation strip
            y = drawKpiStrip(canvas, y, input, summary)

            // 4. Vector signal strength chart + mini compass dial side by side
            y = drawSignalChartAndCompassRow(canvas, y, input, summary)

            // 5. Optional PtP / PtMP Fresnel & Link Budget section
            if (input.ptpLinkResult != null) {
                if (y > 620f) {
                    drawPageFooter(canvas, pageNum, input.generatedAtMs)
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                    canvas = page.canvas
                    y = drawCompactContinuationHeader(canvas, input, pageNum)
                }
                y = drawFresnelSection(canvas, y, input.ptpLinkResult, summary)
            }

            // 6. Validated measurement table (paginated)
            val logRows = if (input.logs.isNotEmpty()) {
                input.logs.take(120)
            } else if (input.latestReading != null) {
                listOf(
                    AlignmentLogEntry(
                        id = "live",
                        timestampMs = input.latestReading.timestampMs,
                        sourceLabel = input.latestReading.sourceMode.label,
                        targetName = input.latestReading.targetName,
                        macOrBssid = input.latestReading.macOrBssid,
                        rssiDbm = input.latestReading.rssiDbm,
                        peakRssiDbm = summary.bestRssiDbm ?: input.latestReading.rssiDbm,
                        snrDb = input.latestReading.snrDb,
                        ccqPercent = input.latestReading.effectiveCcq,
                        rateOrFreq = input.channelInfo,
                        azimuthLabel = input.azimuthLabel,
                        note = input.note.ifBlank { "Mesure instantanée validée" },
                        qualityLabel = input.latestReading.quality.label
                    )
                )
            } else {
                emptyList()
            }

            if (logRows.isNotEmpty()) {
                if (y > 680f) {
                    drawPageFooter(canvas, pageNum, input.generatedAtMs)
                    doc.finishPage(page)
                    pageNum++
                    page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                    canvas = page.canvas
                    y = drawCompactContinuationHeader(canvas, input, pageNum)
                }

                y = drawSectionTitle(canvas, y, "Relevés validés (${logRows.size} mesure${if (logRows.size > 1) "s" else ""})")
                y = drawTableHeader(canvas, y)

                logRows.forEachIndexed { idx, entry ->
                    if (y > 750f) {
                        drawPageFooter(canvas, pageNum, input.generatedAtMs)
                        doc.finishPage(page)
                        pageNum++
                        page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                        canvas = page.canvas
                        y = drawCompactContinuationHeader(canvas, input, pageNum)
                        y = drawTableHeader(canvas, y)
                    }
                    y = drawTableRow(canvas, y, entry, isAlt = idx % 2 == 1)
                }
                y += 12f
            }

            // 7. Technician note & Client acceptance signature block
            if (y > 685f) {
                drawPageFooter(canvas, pageNum, input.generatedAtMs)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                y = drawCompactContinuationHeader(canvas, input, pageNum)
            }
            drawSignatureBlock(canvas, y, input)
            drawPageFooter(canvas, pageNum, input.generatedAtMs)
            doc.finishPage(page)
            pages.clear()

            doc.writeTo(output)
        } finally {
            doc.close()
        }
    }

    private fun drawHeaderBanner(canvas: Canvas, input: AntennaReportInput, summary: AntennaReportSummary): Float {
        val bgPaint = Paint().apply { color = COLOR_GREEN }
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 88f, bgPaint)
        val goldBar = Paint().apply { color = COLOR_GOLD }
        canvas.drawRect(0f, 84f, PAGE_WIDTH.toFloat(), 88f, goldBar)

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 18f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(230, 255, 255, 255)
            textSize = 9.5f
        }
        val refStamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(input.generatedAtMs))
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date(input.generatedAtMs))

        canvas.drawText("Rapport d'Installation & Pointage Antenne", MARGIN_X, 34f, titlePaint)
        canvas.drawText("AfroWebServ · Dossier de recette client · Réf. ANT-$refStamp", MARGIN_X, 53f, subPaint)
        canvas.drawText("Établi le $dateStr", MARGIN_X, 69f, subPaint)

        // Status pill on right
        val pillBg = when {
            summary.isThresholdMet -> Color.rgb(34, 197, 94)
            summary.latestRssiDbm != null || summary.bestRssiDbm != null -> COLOR_GOLD
            else -> Color.rgb(100, 116, 139)
        }
        val pillRect = RectF(PAGE_WIDTH - MARGIN_X - 118f, 24f, PAGE_WIDTH - MARGIN_X, 54f)
        canvas.drawRoundRect(pillRect, 14f, 14f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = pillBg })
        val pillText = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 10.5f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText(summary.validationLabel, pillRect.centerX(), pillRect.centerY() + 4f, pillText)

        return 104f
    }

    private fun drawCompactContinuationHeader(canvas: Canvas, input: AntennaReportInput, pageNum: Int): Float {
        canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 36f, Paint().apply { color = COLOR_GREEN })
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Rapport Antenne — ${input.clientOrSiteName.ifBlank { "Site client" }}", MARGIN_X, 22f, p)
        p.textAlign = Paint.Align.RIGHT
        canvas.drawText("Page $pageNum", PAGE_WIDTH - MARGIN_X, 22f, p)
        return 52f
    }

    private fun drawMetadataCard(canvas: Canvas, startY: Float, input: AntennaReportInput): Float {
        val box = RectF(MARGIN_X, startY, PAGE_WIDTH - MARGIN_X, startY + 78f)
        canvas.drawRoundRect(box, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_ROW_ALT })
        canvas.drawRoundRect(box, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 1f
        })

        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }

        val col1 = MARGIN_X + 12f
        val col2 = MARGIN_X + 186f
        val col3 = MARGIN_X + 360f

        canvas.drawText("CLIENT / SITE", col1, startY + 18f, labelPaint)
        canvas.drawText(truncate(input.clientOrSiteName.ifBlank { "Non renseigné" }, 26), col1, startY + 31f, valPaint)

        canvas.drawText("TECHNICIEN", col2, startY + 18f, labelPaint)
        canvas.drawText(truncate(input.technicianName.ifBlank { "Technicien terrain" }, 26), col2, startY + 31f, valPaint)

        canvas.drawText("AZIMUT / ORIENTATION", col3, startY + 18f, labelPaint)
        canvas.drawText(truncate(input.azimuthLabel.ifBlank { "Non saisi" }, 22), col3, startY + 31f, valPaint)

        canvas.drawText("ÉQUIPEMENT / CIBLE", col1, startY + 50f, labelPaint)
        canvas.drawText(truncate(input.equipmentLabel.ifBlank { "—" }, 26), col1, startY + 63f, valPaint)

        canvas.drawText("PROFIL / SOURCE RF", col2, startY + 50f, labelPaint)
        canvas.drawText(truncate(input.vendorOrSourceLabel.ifBlank { "—" }, 26), col2, startY + 63f, valPaint)

        canvas.drawText("IP / MAC / CANAL", col3, startY + 50f, labelPaint)
        val ipChan = listOf(input.targetMacOrIp, input.channelInfo).filter { it.isNotBlank() && it != "—" }.joinToString(" · ")
        canvas.drawText(truncate(ipChan.ifBlank { "—" }, 26), col3, startY + 63f, valPaint)

        return box.bottom + 12f
    }

    private fun drawKpiStrip(
        canvas: Canvas,
        startY: Float,
        input: AntennaReportInput,
        summary: AntennaReportSummary
    ): Float {
        val gap = 8f
        val cardW = (CONTENT_WIDTH - gap * 3f) / 4f
        val cardH = 54f

        val cards = listOf(
            Triple(
                "SIGNAL VALIDÉ / PIC",
                if (summary.bestRssiDbm != null) "${summary.bestRssiDbm} dBm" else "—",
                "Qualité : ${summary.qualityLabel}"
            ),
            Triple(
                "SEUIL CIBLE",
                "${input.targetThresholdDbm} dBm",
                if (summary.isThresholdMet) "Objectif atteint" else "Sous le seuil"
            ),
            Triple(
                "SNR MOYEN",
                summary.avgSnrDb?.let { String.format(Locale.US, "%.1f dB", it) } ?: "—",
                summary.avgRssiDbm?.let { String.format(Locale.US, "Moy. RSSI %.1f dBm", it) } ?: "—"
            ),
            Triple(
                "CCQ MOYEN",
                summary.avgCcqPct?.let { "${it.roundToInt()} %" } ?: "—",
                "${summary.sampleCount} éch. · ${summary.logCount} pt(s)"
            )
        )

        val lblPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GREEN_DARK
            textSize = 14f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val subPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7.5f
        }

        cards.forEachIndexed { idx, (label, value, sub) ->
            val left = MARGIN_X + idx * (cardW + gap)
            val rect = RectF(left, startY, left + cardW, startY + cardH)
            val bg = when {
                idx == 0 && summary.isThresholdMet -> COLOR_GREEN_LIGHT
                idx == 1 && !summary.isThresholdMet && summary.bestRssiDbm != null -> COLOR_GOLD_BG
                else -> Color.WHITE
            }
            canvas.drawRoundRect(rect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = bg })
            canvas.drawRoundRect(rect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = if (idx == 0 && summary.isThresholdMet) COLOR_GREEN else COLOR_BORDER
                style = Paint.Style.STROKE
                strokeWidth = 1f
            })
            canvas.drawText(label, left + 9f, startY + 15f, lblPaint)
            valPaint.color = if (idx == 1 && !summary.isThresholdMet && summary.bestRssiDbm != null) COLOR_GOLD_TEXT else COLOR_GREEN_DARK
            canvas.drawText(value, left + 9f, startY + 34f, valPaint)
            canvas.drawText(sub, left + 9f, startY + 46f, subPaint)
        }

        return startY + cardH + 14f
    }

    private fun drawSignalChartAndCompassRow(
        canvas: Canvas,
        startY: Float,
        input: AntennaReportInput,
        summary: AntennaReportSummary
    ): Float {
        val rowH = 166f
        val compassW = 136f
        val gap = 10f
        val chartW = CONTENT_WIDTH - compassW - gap

        // Chart title
        drawChartBox(canvas, MARGIN_X, startY, chartW, rowH, input, summary)
        drawCompassBox(canvas, MARGIN_X + chartW + gap, startY, compassW, rowH, input)

        return startY + rowH + 14f
    }

    private fun drawChartBox(
        canvas: Canvas,
        x: Float,
        y: Float,
        w: Float,
        h: Float,
        input: AntennaReportInput,
        summary: AntennaReportSummary
    ) {
        val box = RectF(x, y, x + w, y + h)
        canvas.drawRoundRect(box, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_DARK_CHART })

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 9.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Courbe de signal RSSI (dBm) — Temps réel", x + 12f, y + 18f, titlePaint)

        val plotLeft = x + 36f
        val plotRight = x + w - 12f
        val plotTop = y + 30f
        val plotBottom = y + h - 22f
        val plotW = plotRight - plotLeft
        val plotH = plotBottom - plotTop

        val minDbm = -100f
        val maxDbm = -30f
        fun yForDbm(dbm: Float): Float {
            val norm = ((dbm - minDbm) / (maxDbm - minDbm)).coerceIn(0f, 1f)
            return plotBottom - norm * plotH
        }

        val gridPaint = Paint().apply {
            color = Color.argb(45, 255, 255, 255)
            strokeWidth = 0.8f
        }
        val axisLabelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(180, 226, 232, 240)
            textSize = 7f
            textAlign = Paint.Align.RIGHT
        }
        listOf(-40, -55, -70, -85, -100).forEach { dbm ->
            val gy = yForDbm(dbm.toFloat())
            canvas.drawLine(plotLeft, gy, plotRight, gy, gridPaint)
            canvas.drawText("$dbm", plotLeft - 4f, gy + 2.5f, axisLabelPaint)
        }

        // Target threshold dashed line
        val thY = yForDbm(input.targetThresholdDbm.toFloat())
        val thPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(255, 213, 79)
            strokeWidth = 1.4f
            pathEffect = DashPathEffect(floatArrayOf(5f, 4f), 0f)
        }
        canvas.drawLine(plotLeft, thY, plotRight, thY, thPaint)

        val series = when {
            input.samples.isNotEmpty() -> input.samples.map { it.rssiDbm }
            input.logs.isNotEmpty() -> input.logs.reversed().map { it.rssiDbm }
            input.latestReading != null -> listOf(input.latestReading.rssiDbm)
            else -> emptyList()
        }

        if (series.isEmpty()) {
            val emptyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(170, 255, 255, 255)
                textSize = 9f
                textAlign = Paint.Align.CENTER
            }
            canvas.drawText("Aucun échantillon enregistré", plotLeft + plotW / 2f, plotTop + plotH / 2f, emptyPaint)
        } else {
            val stepX = if (series.size > 1) plotW / (series.size - 1).toFloat() else 0f
            val linePath = Path()
            val fillPath = Path()

            series.forEachIndexed { idx, rssi ->
                val px = if (series.size > 1) plotLeft + idx * stepX else plotLeft + plotW / 2f
                val py = yForDbm(rssi.toFloat())
                if (idx == 0) {
                    linePath.moveTo(px, py)
                    fillPath.moveTo(px, plotBottom)
                    fillPath.lineTo(px, py)
                } else {
                    linePath.lineTo(px, py)
                    fillPath.lineTo(px, py)
                }
            }
            val lastX = if (series.size > 1) plotRight else plotLeft + plotW / 2f
            fillPath.lineTo(lastX, plotBottom)
            fillPath.close()

            canvas.drawPath(
                fillPath,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.argb(65, 74, 222, 128)
                    style = Paint.Style.FILL
                }
            )
            canvas.drawPath(
                linePath,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(74, 222, 128)
                    strokeWidth = 2.2f
                    style = Paint.Style.STROKE
                    strokeJoin = Paint.Join.ROUND
                    strokeCap = Paint.Cap.ROUND
                }
            )

            // Peak dot
            val maxIdx = series.indices.maxByOrNull { series[it] } ?: 0
            val peakX = if (series.size > 1) plotLeft + maxIdx * stepX else plotLeft + plotW / 2f
            val peakY = yForDbm(series[maxIdx].toFloat())
            canvas.drawCircle(peakX, peakY, 3.6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 213, 79) })

            // Optional CCQ overlay (0..100%)
            val ccqPairs = input.samples.mapIndexedNotNull { idx, pt -> pt.ccqPercent?.let { idx to it } }
            if (ccqPairs.size >= 2) {
                val ccqPath = Path()
                ccqPairs.forEachIndexed { i, (idx, ccq) ->
                    val px = plotLeft + (idx.toFloat() / (input.samples.size - 1).coerceAtLeast(1)) * plotW
                    val py = plotBottom - (ccq.coerceIn(0, 100) / 100f) * plotH
                    if (i == 0) ccqPath.moveTo(px, py) else ccqPath.lineTo(px, py)
                }
                canvas.drawPath(
                    ccqPath,
                    Paint(Paint.ANTI_ALIAS_FLAG).apply {
                        color = Color.rgb(56, 189, 248)
                        strokeWidth = 1.3f
                        style = Paint.Style.STROKE
                    }
                )
            }
        }

        // Bottom legend
        val legPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(220, 226, 232, 240)
            textSize = 7.2f
        }
        val minTxt = summary.minRssiDbm?.toString() ?: "—"
        val avgTxt = summary.avgRssiDbm?.let { String.format(Locale.US, "%.1f", it) } ?: "—"
        val maxTxt = summary.bestRssiDbm?.toString() ?: "—"
        canvas.drawText(
            "● RSSI (Min $minTxt / Moy $avgTxt / Pic $maxTxt dBm)   -- Seuil ${input.targetThresholdDbm} dBm   ● CCQ %",
            plotLeft,
            y + h - 7f,
            legPaint
        )
    }

    private fun drawCompassBox(canvas: Canvas, x: Float, y: Float, w: Float, h: Float, input: AntennaReportInput) {
        val box = RectF(x, y, x + w, y + h)
        canvas.drawRoundRect(box, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_ROW_ALT })
        canvas.drawRoundRect(box, 10f, 10f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 1f
        })

        val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 9f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("Azimut validé", x + w / 2f, y + 17f, titlePaint)

        val parsedAz = input.targetAzimuthDeg
            ?: input.ptpLinkResult?.forwardAzimuthDeg
            ?: extractAzimuthDegrees(input.azimuthLabel)

        val cx = x + w / 2f
        val cy = y + 79f
        val radius = 44f

        canvas.drawCircle(cx, cy, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_DARK_CHART })
        canvas.drawCircle(cx, cy, radius, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GOLD
            style = Paint.Style.STROKE
            strokeWidth = 1.6f
        })

        val cardPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 8f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        listOf(0 to "N", 90 to "E", 180 to "S", 270 to "O").forEach { (deg, lbl) ->
            val rad = Math.toRadians(deg - 90.0)
            cardPaint.color = if (deg == 0) Color.rgb(255, 120, 120) else Color.WHITE
            canvas.drawText(
                lbl,
                cx + ((radius - 10f) * cos(rad)).toFloat(),
                cy + ((radius - 10f) * sin(rad)).toFloat() + 3f,
                cardPaint
            )
        }

        if (parsedAz != null) {
            val rad = Math.toRadians(parsedAz - 90.0)
            val tx = cx + ((radius - 14f) * cos(rad)).toFloat()
            val ty = cy + ((radius - 14f) * sin(rad)).toFloat()
            canvas.drawLine(
                cx,
                cy,
                tx,
                ty,
                Paint(Paint.ANTI_ALIAS_FLAG).apply {
                    color = Color.rgb(74, 222, 128)
                    strokeWidth = 3f
                    strokeCap = Paint.Cap.ROUND
                }
            )
            canvas.drawCircle(tx, ty, 3.8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.rgb(255, 213, 79) })
        }
        canvas.drawCircle(cx, cy, 3f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.WHITE })

        val azText = when {
            parsedAz != null -> String.format(
                Locale.US,
                "%.1f° %s",
                parsedAz,
                PtPLinkCalculator.cardinalForAzimuth(parsedAz)
            )
            input.azimuthLabel.isNotBlank() -> truncate(input.azimuthLabel, 16)
            else -> "Non défini"
        }
        val valPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GREEN_DARK
            textSize = 9.5f
            textAlign = Paint.Align.CENTER
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        canvas.drawText(azText, cx, y + 142f, valPaint)

        val subTxt = input.ptpLinkResult?.let {
            String.format(Locale.US, "Tilt %+.1f° · %s", it.elevationTiltDeg, it.formattedDistance)
        } ?: "Orientation terrain"
        canvas.drawText(subTxt, cx, y + 156f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7.3f
            textAlign = Paint.Align.CENTER
        })
    }

    private fun drawFresnelSection(
        canvas: Canvas,
        startY: Float,
        ptp: PtPLinkResult,
        summary: AntennaReportSummary
    ): Float {
        var y = drawSectionTitle(canvas, startY, "Géométrie PtP / PtMP, Zone de Fresnel & Bilan Radio")
        val boxH = 84f
        val rect = RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + boxH)
        canvas.drawRoundRect(rect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_ROW_ALT })
        canvas.drawRoundRect(rect, 8f, 8f, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 1f
        })

        // Left: Fresnel mini-profile
        val fRect = RectF(MARGIN_X + 10f, y + 10f, MARGIN_X + 215f, y + boxH - 10f)
        canvas.drawRoundRect(fRect, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_DARK_CHART })
        val lx = fRect.left + 16f
        val rx = fRect.right - 16f
        val mx = (lx + rx) / 2f
        val baseY = fRect.bottom - 10f
        val topY = fRect.top + 14f
        val maxH = maxOf(ptp.heightAM, ptp.heightBM, 10.0)
        val ay = (baseY - (ptp.heightAM / maxH) * (baseY - topY)).toFloat()
        val by = (baseY - (ptp.heightBM / maxH) * (baseY - topY)).toFloat()
        val my = (ay + by) / 2f

        val f1Path = Path().apply {
            moveTo(lx, ay)
            quadTo(mx, my - 18f, rx, by)
            quadTo(mx, my + 18f, lx, ay)
            close()
        }
        canvas.drawPath(f1Path, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = Color.argb(60, 56, 189, 248) })
        canvas.drawPath(f1Path, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(56, 189, 248)
            style = Paint.Style.STROKE
            strokeWidth = 1.2f
        })
        canvas.drawLine(lx, baseY, lx, ay, Paint().apply { color = Color.WHITE; strokeWidth = 2f })
        canvas.drawLine(rx, baseY, rx, by, Paint().apply { color = Color.WHITE; strokeWidth = 2f })
        canvas.drawLine(lx, ay, rx, by, Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.rgb(74, 222, 128)
            strokeWidth = 1.8f
        })

        // Right: numerical metrics
        val infoX = MARGIN_X + 230f
        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 8.8f
        }
        val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GREEN_DARK
            textSize = 8.8f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }

        canvas.drawText("Distance : ", infoX, y + 23f, linePaint)
        canvas.drawText("${ptp.formattedDistance}  |  Azimut A→B : ${ptp.formattedAzimuthSummary}", infoX + 46f, y + 23f, boldPaint)

        canvas.drawText(
            String.format(Locale.US, "Tilt élévation : %+.2f° (A) / %+.2f° (B)  |  B→A : %.1f°", ptp.elevationTiltDeg, ptp.reverseTiltDeg, ptp.reverseAzimuthDeg),
            infoX, y + 40f, linePaint
        )
        canvas.drawText(
            String.format(Locale.US, "Fresnel F1 : %.1f m  |  60%% min. : %.1f m  |  Courbure : +%.2f m", ptp.fresnelRadiusMidM, ptp.fresnelClearance60M, ptp.earthBulgeMidM),
            infoX, y + 56f, linePaint
        )
        val deltaStr = summary.deltaVsEstimatedDb?.let { String.format(Locale.US, "  (écart réel/théo : %+.1f dB)", it) }.orEmpty()
        canvas.drawText(
            String.format(Locale.US, "FSPL (%.1f GHz) : %.1f dB  |  RSSI estimé : %.1f dBm%s", ptp.frequencyGhz, ptp.fsplDb, ptp.estimatedRssiDbm, deltaStr),
            infoX, y + 72f, linePaint
        )

        return y + boxH + 14f
    }

    private fun drawSectionTitle(canvas: Canvas, startY: Float, title: String): Float {
        canvas.drawRect(MARGIN_X, startY, MARGIN_X + 4f, startY + 13f, Paint().apply { color = COLOR_GOLD })
        canvas.drawText(
            title,
            MARGIN_X + 10f,
            startY + 10.5f,
            Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = COLOR_INK
                textSize = 10.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
        )
        return startY + 19f
    }

    private fun drawTableHeader(canvas: Canvas, startY: Float): Float {
        canvas.drawRect(MARGIN_X, startY, PAGE_WIDTH - MARGIN_X, startY + 20f, Paint().apply { color = COLOR_GREEN })
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.WHITE
            textSize = 7.4f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        canvas.drawText("DATE/HEURE", MARGIN_X + 6f, startY + 13f, p)
        canvas.drawText("CIBLE", MARGIN_X + 82f, startY + 13f, p)
        canvas.drawText("RSSI", MARGIN_X + 188f, startY + 13f, p)
        canvas.drawText("PIC", MARGIN_X + 230f, startY + 13f, p)
        canvas.drawText("SNR", MARGIN_X + 266f, startY + 13f, p)
        canvas.drawText("CCQ", MARGIN_X + 302f, startY + 13f, p)
        canvas.drawText("AZIMUT", MARGIN_X + 338f, startY + 13f, p)
        canvas.drawText("QUALITÉ", MARGIN_X + 412f, startY + 13f, p)
        canvas.drawText("NOTE", MARGIN_X + 462f, startY + 13f, p)
        return startY + 20f
    }

    private fun drawTableRow(canvas: Canvas, startY: Float, entry: AlignmentLogEntry, isAlt: Boolean): Float {
        val h = 18f
        if (isAlt) {
            canvas.drawRect(MARGIN_X, startY, PAGE_WIDTH - MARGIN_X, startY + h, Paint().apply { color = COLOR_ROW_ALT })
        }
        canvas.drawLine(
            MARGIN_X, startY + h, PAGE_WIDTH - MARGIN_X, startY + h,
            Paint().apply { color = COLOR_BORDER; strokeWidth = 0.6f }
        )

        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 7.2f
        }
        val mono = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_GREEN_DARK
            textSize = 7.2f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
        }
        val baseline = startY + 12f
        canvas.drawText(entry.formattedTime(), MARGIN_X + 6f, baseline, p)
        canvas.drawText(truncate(entry.targetName.ifBlank { "—" }, 19), MARGIN_X + 82f, baseline, p)
        canvas.drawText("${entry.rssiDbm} dBm", MARGIN_X + 188f, baseline, mono)
        canvas.drawText("${entry.peakRssiDbm}", MARGIN_X + 230f, baseline, mono)
        canvas.drawText(entry.snrDb?.let { "$it dB" } ?: "—", MARGIN_X + 266f, baseline, p)
        canvas.drawText(entry.ccqPercent?.let { "$it%" } ?: "—", MARGIN_X + 302f, baseline, p)
        canvas.drawText(truncate(entry.azimuthLabel.ifBlank { "—" }, 13), MARGIN_X + 338f, baseline, p)
        canvas.drawText(truncate(entry.qualityLabel, 9), MARGIN_X + 412f, baseline, p)
        canvas.drawText(truncate(entry.note.ifBlank { "—" }, 13), MARGIN_X + 462f, baseline, p)
        return startY + h
    }

    private fun drawSignatureBlock(canvas: Canvas, startY: Float, input: AntennaReportInput) {
        var y = startY
        if (input.note.isNotBlank()) {
            val noteBox = RectF(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y + 32f)
            canvas.drawRoundRect(noteBox, 6f, 6f, Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_GOLD_BG })
            canvas.drawText(
                "Observations : ${truncate(input.note, 96)}",
                MARGIN_X + 10f,
                y + 19f,
                Paint(Paint.ANTI_ALIAS_FLAG).apply { color = COLOR_GOLD_TEXT; textSize = 8.4f }
            )
            y += 42f
        }

        val sigW = (CONTENT_WIDTH - 14f) / 2f
        val sigH = 66f
        val leftBox = RectF(MARGIN_X, y, MARGIN_X + sigW, y + sigH)
        val rightBox = RectF(MARGIN_X + sigW + 14f, y, PAGE_WIDTH - MARGIN_X, y + sigH)

        val borderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_BORDER
            style = Paint.Style.STROKE
            strokeWidth = 1f
        }
        canvas.drawRoundRect(leftBox, 8f, 8f, borderPaint)
        canvas.drawRoundRect(rightBox, 8f, 8f, borderPaint)

        val lbl = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7.5f
            typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
        }
        val body = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_INK
            textSize = 8.5f
        }
        canvas.drawText("TECHNICIEN INSTALLATEUR", leftBox.left + 10f, leftBox.top + 16f, lbl)
        canvas.drawText(truncate(input.technicianName.ifBlank { "Signature :" }, 34), leftBox.left + 10f, leftBox.top + 31f, body)

        canvas.drawText("BON POUR RÉCEPTION CLIENT", rightBox.left + 10f, rightBox.top + 16f, lbl)
        canvas.drawText(truncate(input.clientOrSiteName.ifBlank { "Nom & signature :" }, 34), rightBox.left + 10f, rightBox.top + 31f, body)
    }

    private fun drawPageFooter(canvas: Canvas, pageNum: Int, generatedAtMs: Long) {
        val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date(generatedAtMs))
        val p = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = COLOR_MUTED
            textSize = 7.2f
        }
        canvas.drawLine(MARGIN_X, PAGE_HEIGHT - 28f, PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 28f, Paint().apply {
            color = COLOR_BORDER
            strokeWidth = 0.8f
        })
        canvas.drawText("AfroWebServ — Rapport d'installation antenne certifié terrain ($dateStr)", MARGIN_X, PAGE_HEIGHT - 15f, p)
        p.textAlign = Paint.Align.RIGHT
        canvas.drawText("Page $pageNum", PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 15f, p)
    }

    fun extractAzimuthDegrees(label: String): Double? {
        if (label.isBlank()) return null
        val match = Regex("""(-?\d{1,3}(?:[.,]\d+)?)\s*°""").find(label)
            ?: Regex("""^\s*(\d{1,3}(?:[.,]\d+)?)\s*$""").find(label)
            ?: return null
        val raw = match.groupValues[1].replace(",", ".").toDoubleOrNull() ?: return null
        return PtPLinkCalculator.normalizeHeadingDeg(raw)
    }

    private fun truncate(text: String, maxChars: Int): String {
        val clean = text.replace("\n", " ").trim()
        return if (clean.length <= maxChars) clean else clean.take(maxChars - 1) + "…"
    }
}
