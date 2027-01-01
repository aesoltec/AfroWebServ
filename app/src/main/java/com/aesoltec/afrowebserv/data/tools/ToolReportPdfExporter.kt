package com.aesoltec.afrowebserv.data.tools

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.aesoltec.afrowebserv.data.security.assessment.SarifAndReportExporter
import com.aesoltec.afrowebserv.data.security.assessment.SecurityAuditPdfExporter
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Exportateur PDF A4 hors-ligne pour les rapports structurés d'exécution des Profils d'Outils.
 */
object ToolReportPdfExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 40f
    private const val CONTENT_WIDTH = 515f

    suspend fun generateToCacheAndGetShareIntent(
        context: Context,
        tool: ToolDefinition,
        targetSummary: String,
        report: ToolStructuredReport
    ): Intent = withContext(Dispatchers.IO) {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        reportsDir.listFiles()?.filter { it.name.startsWith("afrowebserv-tool-") && it.name.endsWith(".pdf") }
            ?.forEach { if (System.currentTimeMillis() - it.lastModified() > 24 * 3600_000L) it.delete() }

        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date())
        val safeToolId = tool.id.replace(Regex("[^a-zA-Z0-9_-]"), "_").take(32)
        val outFile = File(reportsDir, "afrowebserv-tool-$safeToolId-$stamp.pdf")
        FileOutputStream(outFile).use { fos ->
            writePdf(fos, tool, targetSummary, report)
        }
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Rapport ${tool.name} — $targetSummary")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun writePdfToStream(
        output: OutputStream,
        tool: ToolDefinition,
        targetSummary: String,
        report: ToolStructuredReport
    ) = withContext(Dispatchers.IO) {
        writePdf(output, tool, targetSummary, report)
    }

    private fun writePdf(
        output: OutputStream,
        tool: ToolDefinition,
        targetSummary: String,
        report: ToolStructuredReport
    ) {
        val doc = PdfDocument()
        try {
            val headerPaint = Paint().apply { color = Color.rgb(16, 108, 66) }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 15f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(230, 255, 255, 255)
                textSize = 9.5f
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(16, 108, 66)
                textSize = 12.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val boldPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(33, 37, 41)
                textSize = 10.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(40, 45, 50)
                textSize = 10f
            }
            val mutedPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(100, 110, 120)
                textSize = 9f
            }
            val linePaint = Paint().apply {
                color = Color.rgb(220, 224, 228)
                strokeWidth = 1f
            }

            var pageNum = 1
            var page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
            var canvas = page.canvas

            fun drawFooter(c: Canvas, p: Int) {
                c.drawLine(MARGIN_X, PAGE_HEIGHT - 36f, PAGE_WIDTH - MARGIN_X, PAGE_HEIGHT - 36f, linePaint)
                c.drawText(
                    "AfroWebServ · Profils d'Outils (${tool.executionMode.badgeLabel}) — Page $p",
                    MARGIN_X,
                    PAGE_HEIGHT - 20f,
                    mutedPaint
                )
            }

            fun ensureSpace(neededHeight: Float, currentY: Float): Float {
                if (currentY + neededHeight <= PAGE_HEIGHT - 50f) return currentY
                drawFooter(canvas, pageNum)
                doc.finishPage(page)
                pageNum++
                page = doc.startPage(PdfDocument.PageInfo.Builder(PAGE_WIDTH, PAGE_HEIGHT, pageNum).create())
                canvas = page.canvas
                return 44f
            }

            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 74f, headerPaint)
            canvas.drawText(tool.name.take(54), MARGIN_X, 32f, titlePaint)
            val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date())
            canvas.drawText(
                "Catégorie : ${tool.category.displayName} · Moteur : ${tool.executionMode.badgeLabel} · $dateStr",
                MARGIN_X,
                52f,
                subHeaderPaint
            )

            var y = 98f
            canvas.drawText("1. Synthèse d'exécution", MARGIN_X, y, sectionPaint)
            y += 16f
            canvas.drawText("Cible : ${targetSummary.ifBlank { "-" }}", MARGIN_X, y, boldPaint)
            y += 14f
            canvas.drawText(
                "Statut : ${report.statusLabel} · Score posture : ${report.scorePercent}/100 · Format : ${report.formatUsed.displayName}",
                MARGIN_X,
                y,
                bodyPaint
            )
            y += 14f
            SecurityAuditPdfExporter.wrapText(report.summary, mutedPaint, CONTENT_WIDTH).forEach { line ->
                canvas.drawText(line, MARGIN_X, y, mutedPaint)
                y += 12f
            }

            y += 10f
            canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, linePaint)
            y += 18f
            canvas.drawText("2. Constats détaillés (${report.findings.size})", MARGIN_X, y, sectionPaint)
            y += 16f

            if (report.findings.isEmpty()) {
                canvas.drawText("Aucun constat structuré extrait.", MARGIN_X, y, bodyPaint)
            } else {
                report.findings.forEach { finding ->
                    val detLines = SecurityAuditPdfExporter.wrapText(
                        SarifAndReportExporter.redactSecrets(finding.details).take(260),
                        mutedPaint,
                        CONTENT_WIDTH - 12f
                    )
                    val recLines = if (finding.recommendation.isNotBlank()) {
                        SecurityAuditPdfExporter.wrapText(
                            "Action : ${finding.recommendation}",
                            bodyPaint,
                            CONTENT_WIDTH - 12f
                        )
                    } else emptyList()

                    val blockH = 22f + (detLines.size * 12f) + (recLines.size * 13f) + 10f
                    y = ensureSpace(blockH, y)

                    canvas.drawText("[${finding.severity.labelFr}] ${finding.title.take(66)}", MARGIN_X, y, boldPaint)
                    y += 13f
                    detLines.forEach { l ->
                        canvas.drawText(l, MARGIN_X + 6f, y, mutedPaint)
                        y += 12f
                    }
                    recLines.forEach { l ->
                        canvas.drawText(l, MARGIN_X + 6f, y, bodyPaint)
                        y += 13f
                    }
                    canvas.drawLine(MARGIN_X, y + 2f, PAGE_WIDTH - MARGIN_X, y + 2f, linePaint)
                    y += 12f
                }
            }

            drawFooter(canvas, pageNum)
            doc.finishPage(page)
            doc.writeTo(output)
            output.flush()
        } finally {
            doc.close()
        }
    }
}
