package com.aesoltec.afrowebserv.data.security.assessment

import android.content.Context
import android.content.Intent
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import android.net.Uri
import androidx.core.content.FileProvider
import com.aesoltec.afrowebserv.data.storage.SecurityFindingEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Générateur natif de rapports PDF A4 (android.graphics.pdf.PdfDocument) sans WebView.
 * Exporte dans cacheDir/reports/ via FileProvider ou directement vers un flux SAF.
 */
object SecurityAuditPdfExporter {

    private const val PAGE_WIDTH = 595
    private const val PAGE_HEIGHT = 842
    private const val MARGIN_X = 40f
    private const val CONTENT_WIDTH = 515f

    suspend fun generateToCacheAndGetShareIntent(
        context: Context,
        scopeName: String,
        auditorName: String,
        score: AfroWebServSecurityScore,
        findings: List<SecurityFindingEntity>
    ): Intent = withContext(Dispatchers.IO) {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        // Nettoyage des anciens PDF temporaires
        reportsDir.listFiles()?.filter { it.name.startsWith("afrowebserv-audit-") && it.name.endsWith(".pdf") }
            ?.forEach { if (System.currentTimeMillis() - it.lastModified() > 24 * 3600_000L) it.delete() }

        val stamp = SimpleDateFormat("yyyyMMdd-HHmm", Locale.ROOT).format(Date())
        val outFile = File(reportsDir, "afrowebserv-audit-$stamp.pdf")
        FileOutputStream(outFile).use { fos ->
            writePdf(fos, scopeName, auditorName, score, findings)
        }
        val uri: Uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            outFile
        )
        Intent(Intent.ACTION_SEND).apply {
            type = "application/pdf"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Rapport Audit Défensif AfroWebServ — ${scopeName.ifBlank { "Site" }}")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    suspend fun writePdfToStream(
        output: OutputStream,
        scopeName: String,
        auditorName: String,
        score: AfroWebServSecurityScore,
        findings: List<SecurityFindingEntity>
    ) = withContext(Dispatchers.IO) {
        writePdf(output, scopeName, auditorName, score, findings)
    }

    private fun writePdf(
        output: OutputStream,
        scopeName: String,
        auditorName: String,
        score: AfroWebServSecurityScore,
        findings: List<SecurityFindingEntity>
    ) {
        val doc = PdfDocument()
        try {
            val headerPaint = Paint().apply { color = Color.rgb(183, 28, 28) }
            val titlePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.WHITE
                textSize = 16f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val subHeaderPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.argb(220, 255, 255, 255)
                textSize = 10f
            }
            val sectionPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(27, 94, 32)
                textSize = 13f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
            }
            val bodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(33, 37, 41)
                textSize = 10f
            }
            val boldBodyPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
                color = Color.rgb(33, 37, 41)
                textSize = 10.5f
                typeface = Typeface.create(Typeface.DEFAULT, Typeface.BOLD)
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
                    "AfroWebServ SecOps · Audit Défensif Autorisé (Secrets expurgés) — Page $p",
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

            // Banner Header
            canvas.drawRect(0f, 0f, PAGE_WIDTH.toFloat(), 74f, headerPaint)
            canvas.drawText("RAPPORT D'AUDIT DE SÉCURITÉ DÉFENSIF", MARGIN_X, 32f, titlePaint)
            val dateStr = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date())
            canvas.drawText(
                "AfroWebServ · Généré le $dateStr · Périmètre : ${scopeName.ifBlank { "LAN local" }}",
                MARGIN_X,
                52f,
                subHeaderPaint
            )

            var y = 98f
            if (auditorName.isNotBlank()) {
                canvas.drawText("Auditeur / Technicien : $auditorName", MARGIN_X, y, boldBodyPaint)
                y += 18f
            }

            // Score Summary
            canvas.drawText("1. AfroWebServ Security Score : ${score.overallScore}/100 (Confiance ${score.confidencePercent}%)", MARGIN_X, y, sectionPaint)
            y += 16f
            wrapText(score.methodologyNote, bodyPaint, CONTENT_WIDTH).forEach { line ->
                canvas.drawText(line, MARGIN_X, y, mutedPaint)
                y += 13f
            }
            y += 6f

            score.domains.forEach { d ->
                y = ensureSpace(18f, y)
                val valStr = d.score?.let { "$it/100" } ?: "Non évalué"
                canvas.drawText("• ${d.domain} : $valStr", MARGIN_X + 6f, y, bodyPaint)
                y += 14f
            }

            y += 10f
            y = ensureSpace(32f, y)
            canvas.drawLine(MARGIN_X, y, PAGE_WIDTH - MARGIN_X, y, linePaint)
            y += 18f
            canvas.drawText("2. Constats enregistrés (${findings.size})", MARGIN_X, y, sectionPaint)
            y += 16f

            if (findings.isEmpty()) {
                canvas.drawText("Aucun constat enregistré dans le registre Room.", MARGIN_X, y, bodyPaint)
            } else {
                findings.forEach { f ->
                    val redactedEv = SarifAndReportExporter.redactSecrets(f.evidence).take(220)
                    val redactedRem = SarifAndReportExporter.redactSecrets(f.remediation).take(220)
                    val evLines = wrapText("Preuve : $redactedEv", mutedPaint, CONTENT_WIDTH - 12f)
                    val remLines = wrapText("Remédiation : $redactedRem", bodyPaint, CONTENT_WIDTH - 12f)
                    val blockHeight = 28f + (evLines.size * 12f) + (remLines.size * 13f) + 10f
                    y = ensureSpace(blockHeight, y)

                    canvas.drawText("[${f.severity}] ${f.ruleId} — ${f.title.take(65)}", MARGIN_X, y, boldBodyPaint)
                    y += 13f
                    canvas.drawText("Cible : ${f.target} | Statut : ${f.workflowState} | Source : ${f.sourceEngine}", MARGIN_X + 6f, y, mutedPaint)
                    y += 13f
                    evLines.forEach { l ->
                        canvas.drawText(l, MARGIN_X + 6f, y, mutedPaint)
                        y += 12f
                    }
                    remLines.forEach { l ->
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

    internal fun wrapText(text: String, paint: Paint, maxWidth: Float): List<String> {
        if (text.isBlank()) return emptyList()
        val words = text.replace('\n', ' ').split(Regex("\\s+"))
        val lines = mutableListOf<String>()
        var current = StringBuilder()
        words.forEach { w ->
            val candidate = if (current.isEmpty()) w else "$current $w"
            if (paint.measureText(candidate) <= maxWidth) {
                current = StringBuilder(candidate)
            } else {
                if (current.isNotEmpty()) lines += current.toString()
                current = StringBuilder(w)
            }
        }
        if (current.isNotEmpty()) lines += current.toString()
        return lines
    }
}
