package com.aesoltec.afrowebserv.data.mission

import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import java.lang.ref.WeakReference
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Generates an executive, formatted PDF audit & execution report from [ParsedMissionDocument]
 * for field technicians, technical directors, and client delivery dossiers.
 * Supports native Android [PrintManager] ("Save as PDF" / Wi-Fi / Bluetooth printer).
 */
object MissionPdfReportGenerator {

    // Keep weak reference so Activity context is never leaked after printing finishes
    private var activePrintWebView: WeakReference<WebView>? = null

    fun printReport(
        context: Context,
        doc: ParsedMissionDocument,
        technicianName: String = "Technicien Réseaux & Systèmes AESOLTEC",
        jobName: String = "Rapport_Mission_AfroWebServ"
    ) {
        val html = buildReportHtml(context, doc, technicianName)
        Handler(Looper.getMainLooper()).post {
            val pm = context.getSystemService(Context.PRINT_SERVICE) as? PrintManager ?: return@post
            val webView = WebView(context).apply {
                settings.javaScriptEnabled = false
            }
            activePrintWebView = WeakReference(webView)

            webView.webViewClient = object : WebViewClient() {
                override fun onPageFinished(view: WebView?, url: String?) {
                    super.onPageFinished(view, url)
                    val target = activePrintWebView?.get() ?: return
                    val adapter = target.createPrintDocumentAdapter(jobName)
                    val printAttributes = PrintAttributes.Builder()
                        .setMediaSize(PrintAttributes.MediaSize.ISO_A4)
                        .setMinMargins(PrintAttributes.Margins.NO_MARGINS)
                        .build()
                    pm.print(jobName, adapter, printAttributes)
                    activePrintWebView = null
                }
            }
            webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
        }
    }

    fun buildReportHtml(
        context: Context,
        doc: ParsedMissionDocument,
        technicianName: String = "Technicien Réseaux & Systèmes AESOLTEC"
    ): String {
        val nowFormatted = SimpleDateFormat("dd MMMM yyyy 'à' HH:mm", Locale.FRANCE).format(Date())
        val docRef = "AFRO-MISSION-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date())

        val totalTasks = doc.tasks.size
        val doneTasks = doc.tasks.count { it.status == MissionTaskStatus.DONE }
        val inProgressTasks = doc.tasks.count { it.status == MissionTaskStatus.IN_PROGRESS }
        val todoTasks = doc.tasks.count { it.status == MissionTaskStatus.TODO }
        val progressPct = if (totalTasks == 0) 100 else (doneTasks * 100) / totalTasks

        val appVersionLabel = resolveAppVersion(context)

        // Lot breakdown
        val lots = listOf(
            MissionLot.RELIABILITY to ("Lot 1 — Fiabilité & Cycle de vie Android"),
            MissionLot.SECURITY to ("Lot 2 — Durcissement Sécurité & Confidentialité"),
            MissionLot.PLAY to ("Lot 3 — Conformité Google Play, Binaires & Release"),
            MissionLot.ARCHITECTURE to ("Lot 4 — Refactorisation, Qualité & Tests Unitaires"),
            MissionLot.INNOVATION to ("Lot 5 — Innovations Terrain (WISP, Hotspot & Antennes)"),
            MissionLot.AUDIT to ("Lot Audit — Revues post-exécution & Correctifs")
        )

        val lotsSummaryHtml = lots.map { (lot, label) ->
            val lotTasks = doc.tasks.filter { it.lot == lot }
            val lotTotal = lotTasks.size
            val lotDone = lotTasks.count { it.status == MissionTaskStatus.DONE }
            val lotPct = if (lotTotal == 0) 0 else (lotDone * 100) / lotTotal
            val badgeColor = when {
                lotPct == 100 -> "#0B6E4F"
                lotPct > 0 -> "#D97706"
                else -> "#64748B"
            }
            """
            <div class="lot-card">
                <div class="lot-header">
                    <span class="lot-title">${escapeHtml(label)}</span>
                    <span class="lot-count" style="color: $badgeColor;">$lotDone / $lotTotal ($lotPct%)</span>
                </div>
                <div class="progress-bar-bg">
                    <div class="progress-bar-fill" style="width: ${lotPct}%; background-color: $badgeColor;"></div>
                </div>
            </div>
            """.trimIndent()
        }.joinToString("\n")

        // Tasks rows
        val taskRowsHtml = doc.tasks.mapIndexed { index, task ->
            val statusBadge = when (task.status) {
                MissionTaskStatus.DONE -> """<span class="badge badge-done">TERMINÉ</span>"""
                MissionTaskStatus.IN_PROGRESS -> """<span class="badge badge-progress">EN COURS</span>"""
                MissionTaskStatus.TODO -> """<span class="badge badge-todo">À FAIRE</span>"""
            }
            """
            <tr>
                <td class="col-num">${index + 1}</td>
                <td class="col-id"><code>${escapeHtml(task.id)}</code></td>
                <td class="col-cat">${escapeHtml(task.category)}</td>
                <td class="col-title">
                    <strong>${escapeHtml(task.title)}</strong>
                    ${if (task.shortNotes.isNotBlank() && task.shortNotes != task.title) "<div class=\"task-subnotes\">${escapeHtml(task.shortNotes)}</div>" else ""}
                </td>
                <td class="col-status">$statusBadge</td>
                <td class="col-date">${escapeHtml(task.commitOrDate)}</td>
            </tr>
            """.trimIndent()
        }.joinToString("\n")

        // Detailed Task Breakdown
        val detailedTasksHtml = doc.tasks.filter { it.detailMarkdown.isNotBlank() }.map { task ->
            """
            <div class="detail-task-card">
                <div class="detail-task-header">
                    <span class="detail-id">${escapeHtml(task.id)}</span>
                    <span class="detail-title">${escapeHtml(task.title)}</span>
                    <span class="detail-cat-badge">${escapeHtml(task.category)}</span>
                </div>
                <div class="detail-task-body">
                    ${formatMarkdownToHtml(task.detailMarkdown)}
                </div>
            </div>
            """.trimIndent()
        }.joinToString("\n")

        // Execution Logs
        val logsHtml = if (doc.logs.isEmpty()) {
            "<p class=\"muted\">Aucune entrée d'exécution journalisée pour l'instant.</p>"
        } else {
            doc.logs.map { log ->
                """
                <div class="log-card">
                    <div class="log-header">
                        <span class="log-icon">📋</span>
                        <strong>${escapeHtml(log.header)}</strong>
                    </div>
                    <div class="log-body">
                        ${formatMarkdownToHtml(log.bodyMarkdown)}
                    </div>
                </div>
                """.trimIndent()
            }.joinToString("\n")
        }

        return """
        <!DOCTYPE html>
        <html lang="fr">
        <head>
            <meta charset="utf-8">
            <title>Rapport d'Audit Technique & Exécution — AfroWebServ</title>
            <style>
                @page {
                    size: A4;
                    margin: 12mm 14mm 14mm 14mm;
                }
                * {
                    box-sizing: border-box;
                    -webkit-print-color-adjust: exact !important;
                    print-color-adjust: exact !important;
                }
                body {
                    font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, Helvetica, Arial, sans-serif;
                    margin: 0;
                    padding: 0;
                    background: #ffffff;
                    color: #1e293b;
                    font-size: 11pt;
                    line-height: 1.45;
                }
                .header-brand {
                    display: flex;
                    justify-content: space-between;
                    align-items: flex-start;
                    border-bottom: 2px solid #0B6E4F;
                    padding-bottom: 10px;
                    margin-bottom: 14px;
                }
                .brand-title {
                    font-size: 20pt;
                    font-weight: 800;
                    color: #0B6E4F;
                    letter-spacing: -0.5px;
                }
                .brand-subtitle {
                    font-size: 9pt;
                    color: #475569;
                    font-weight: 600;
                    text-transform: uppercase;
                    letter-spacing: 0.5px;
                    margin-top: 2px;
                }
                .doc-meta-box {
                    text-align: right;
                    font-size: 8.5pt;
                    color: #475569;
                    line-height: 1.35;
                }
                .doc-meta-box strong {
                    color: #0f172a;
                }
                .doc-badge-ref {
                    background: #f1f5f9;
                    border: 1px solid #cbd5e1;
                    padding: 2px 6px;
                    border-radius: 4px;
                    font-family: monospace;
                    font-size: 8pt;
                    display: inline-block;
                    margin-bottom: 4px;
                }
                h1 {
                    font-size: 15pt;
                    font-weight: 800;
                    color: #0f172a;
                    margin: 0 0 10px 0;
                }
                h2 {
                    font-size: 12pt;
                    font-weight: 700;
                    color: #0B6E4F;
                    border-bottom: 1.5px solid #e2e8f0;
                    padding-bottom: 4px;
                    margin: 18px 0 10px 0;
                    page-break-after: avoid;
                }
                .executive-summary {
                    background: #f8fafc;
                    border: 1px solid #e2e8f0;
                    border-left: 4px solid #0B6E4F;
                    border-radius: 8px;
                    padding: 10px 14px;
                    margin-bottom: 14px;
                }
                .stats-grid {
                    display: flex;
                    gap: 12px;
                    margin-top: 8px;
                }
                .stat-box {
                    flex: 1;
                    background: #ffffff;
                    border: 1px solid #e2e8f0;
                    border-radius: 6px;
                    padding: 6px 10px;
                    text-align: center;
                }
                .stat-val {
                    font-size: 15pt;
                    font-weight: 800;
                    color: #0B6E4F;
                }
                .stat-lbl {
                    font-size: 7.5pt;
                    text-transform: uppercase;
                    color: #64748b;
                    font-weight: 600;
                }
                .lots-container {
                    display: flex;
                    flex-direction: column;
                    gap: 6px;
                    margin-bottom: 14px;
                }
                .lot-card {
                    background: #ffffff;
                    border: 1px solid #e2e8f0;
                    border-radius: 6px;
                    padding: 6px 10px;
                }
                .lot-header {
                    display: flex;
                    justify-content: space-between;
                    font-size: 9pt;
                    font-weight: 700;
                    margin-bottom: 4px;
                }
                .progress-bar-bg {
                    background: #e2e8f0;
                    height: 5px;
                    border-radius: 3px;
                    overflow: hidden;
                }
                .progress-bar-fill {
                    height: 100%;
                    border-radius: 3px;
                }
                table {
                    width: 100%;
                    border-collapse: collapse;
                    font-size: 8.5pt;
                    margin-bottom: 16px;
                }
                th {
                    background: #f1f5f9;
                    color: #334155;
                    font-weight: 700;
                    text-align: left;
                    padding: 6px 8px;
                    border: 1px solid #cbd5e1;
                }
                td {
                    padding: 5px 8px;
                    border: 1px solid #e2e8f0;
                    vertical-align: middle;
                }
                tr:nth-child(even) td {
                    background: #fafafa;
                }
                .col-num { width: 4%; text-align: center; color: #64748b; font-weight: bold; }
                .col-id { width: 12%; font-family: monospace; font-size: 8pt; }
                .col-cat { width: 15%; color: #475569; }
                .col-title { width: 45%; }
                .col-status { width: 12%; text-align: center; }
                .col-date { width: 12%; text-align: center; font-family: monospace; font-size: 8pt; color: #475569; }
                .task-subnotes { font-size: 7.5pt; color: #64748b; margin-top: 2px; }
                .badge {
                    display: inline-block;
                    padding: 2px 6px;
                    border-radius: 4px;
                    font-size: 7pt;
                    font-weight: 800;
                    letter-spacing: 0.3px;
                    text-align: center;
                }
                .badge-done { background: #dcfce7; color: #15803d; border: 0.5px solid #86efac; }
                .badge-progress { background: #fef3c7; color: #b45309; border: 0.5px solid #fcd34d; }
                .badge-todo { background: #f1f5f9; color: #475569; border: 0.5px solid #cbd5e1; }
                .detail-task-card {
                    background: #ffffff;
                    border: 1px solid #cbd5e1;
                    border-radius: 6px;
                    padding: 8px 10px;
                    margin-bottom: 10px;
                    page-break-inside: avoid;
                }
                .detail-task-header {
                    display: flex;
                    align-items: center;
                    gap: 8px;
                    border-bottom: 1px solid #f1f5f9;
                    padding-bottom: 4px;
                    margin-bottom: 6px;
                }
                .detail-id {
                    background: #0B6E4F;
                    color: #ffffff;
                    font-family: monospace;
                    font-weight: 800;
                    font-size: 8pt;
                    padding: 2px 6px;
                    border-radius: 4px;
                }
                .detail-title {
                    font-weight: 700;
                    font-size: 9.5pt;
                    color: #0f172a;
                    flex: 1;
                }
                .detail-cat-badge {
                    font-size: 7.5pt;
                    color: #64748b;
                    background: #f1f5f9;
                    padding: 2px 6px;
                    border-radius: 4px;
                }
                .detail-task-body {
                    font-size: 8.5pt;
                    color: #334155;
                    line-height: 1.4;
                }
                .detail-task-body ul {
                    margin: 4px 0;
                    padding-left: 18px;
                }
                .detail-task-body li {
                    margin-bottom: 2px;
                }
                .log-card {
                    background: #ffffff;
                    border: 1px solid #e2e8f0;
                    border-left: 3px solid #3b82f6;
                    border-radius: 6px;
                    padding: 8px 12px;
                    margin-bottom: 10px;
                    page-break-inside: avoid;
                    font-size: 8.5pt;
                }
                .log-header {
                    color: #1e3a8a;
                    margin-bottom: 6px;
                    font-size: 9pt;
                }
                .log-body ul {
                    margin: 4px 0;
                    padding-left: 18px;
                }
                .signature-section {
                    margin-top: 24px;
                    page-break-inside: avoid;
                }
                .sig-grid {
                    display: flex;
                    gap: 16px;
                }
                .sig-box {
                    flex: 1;
                    border: 1.5px dashed #94a3b8;
                    border-radius: 8px;
                    padding: 10px 14px;
                    min-height: 90px;
                    background: #f8fafc;
                }
                .sig-title {
                    font-size: 8pt;
                    font-weight: 800;
                    color: #334155;
                    text-transform: uppercase;
                    margin-bottom: 6px;
                }
                .sig-hint {
                    font-size: 7.5pt;
                    color: #64748b;
                    margin-top: 40px;
                    border-top: 1px solid #cbd5e1;
                    padding-top: 4px;
                }
                .footer {
                    margin-top: 20px;
                    border-top: 1px solid #e2e8f0;
                    padding-top: 8px;
                    display: flex;
                    justify-content: space-between;
                    font-size: 7.5pt;
                    color: #94a3b8;
                }
                code {
                    background: #f1f5f9;
                    padding: 1px 4px;
                    border-radius: 3px;
                    font-family: monospace;
                    font-size: 8pt;
                    color: #0f172a;
                }
            </style>
        </head>
        <body>
            <div class="header-brand">
                <div>
                    <div class="brand-title">AfroWebServ</div>
                    <div class="brand-subtitle">AESOLTEC AFRIQUE · Ingénierie & Supervision Réseaux</div>
                </div>
                <div class="doc-meta-box">
                    <span class="doc-badge-ref">$docRef</span><br>
                    <strong>Généré le :</strong> $nowFormatted<br>
                    <strong>Opérateur :</strong> ${escapeHtml(technicianName)}<br>
                    <strong>Version :</strong> ${escapeHtml(appVersionLabel)} · Android SDK ${Build.VERSION.SDK_INT}
                </div>
            </div>

            <h1>Rapport d'Audit Technique & Exécution Chantier</h1>

            <div class="executive-summary">
                <div style="font-weight: 700; font-size: 10pt; color: #0B6E4F;">SYNTHÈSE DE CONFORMITÉ & ROADMAP D'INTERVENTION</div>
                <div style="font-size: 8.5pt; color: #475569; margin-top: 2px;">
                    Ce document certifie l'état d'audit, les durcissements appliqués et les travaux restant à exécuter conformément au référentiel <code>mission.md</code>.
                </div>
                <div class="stats-grid">
                    <div class="stat-box">
                        <div class="stat-val">$totalTasks</div>
                        <div class="stat-lbl">Tâches Auditées</div>
                    </div>
                    <div class="stat-box">
                        <div class="stat-val" style="color: #15803d;">$doneTasks</div>
                        <div class="stat-lbl">Terminées [x]</div>
                    </div>
                    <div class="stat-box">
                        <div class="stat-val" style="color: #b45309;">$inProgressTasks</div>
                        <div class="stat-lbl">En Cours [~]</div>
                    </div>
                    <div class="stat-box">
                        <div class="stat-val" style="color: #64748b;">$todoTasks</div>
                        <div class="stat-lbl">À Faire [ ]</div>
                    </div>
                    <div class="stat-box">
                        <div class="stat-val">$progressPct%</div>
                        <div class="stat-lbl">Taux d'Avancement</div>
                    </div>
                </div>
            </div>

            <h2>1. Avancement par Lot Technique</h2>
            <div class="lots-container">
                $lotsSummaryHtml
            </div>

            <h2>2. Tableau de Bord Récapitulatif des Tâches</h2>
            <table>
                <thead>
                    <tr>
                        <th class="col-num">#</th>
                        <th class="col-id">ID</th>
                        <th class="col-cat">Catégorie</th>
                        <th class="col-title">Titre & Notes d'Exécution</th>
                        <th class="col-status">Statut</th>
                        <th class="col-date">Date / Rév.</th>
                    </tr>
                </thead>
                <tbody>
                    $taskRowsHtml
                </tbody>
            </table>

            <h2>3. Spécifications & Analyse Technique des Tâches</h2>
            <div>
                $detailedTasksHtml
            </div>

            <h2>4. Journal des Modifications & Vérifications Terrain</h2>
            <div>
                $logsHtml
            </div>

            <div class="signature-section">
                <h2>5. Attestation & Visa d'Exécution Chantier</h2>
                <div class="sig-grid">
                    <div class="sig-box">
                        <div class="sig-title">Visa du Technicien Installateur Réseau</div>
                        <div style="font-size: 8.5pt; color: #334155;">
                            Nom : <strong>${escapeHtml(technicianName)}</strong><br>
                            Date d'intervention : $nowFormatted
                        </div>
                        <div class="sig-hint">Signature & Cachet Technicien :</div>
                    </div>
                    <div class="sig-box">
                        <div class="sig-title">Validation Direction Technique / Client</div>
                        <div style="font-size: 8.5pt; color: #334155;">
                            Organisme : <strong>AESOLTEC AFRIQUE / Direction des Opérations</strong><br>
                            Mention : <i>Certifié conforme aux règles d'ingénierie et de sécurité</i>
                        </div>
                        <div class="sig-hint">Signature & Date de Réception :</div>
                    </div>
                </div>
            </div>

            <div class="footer">
                <span>AfroWebServ ${escapeHtml(appVersionLabel)} · Dossier d'Audit & Exécution Terrain (mission.md)</span>
                <span>Document confidentiel à usage technique interne · AESOLTEC AFRIQUE</span>
            </div>
        </body>
        </html>
        """.trimIndent()
    }

    private fun resolveAppVersion(context: Context): String = runCatching {
        val pm = context.packageManager
        val info = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            pm.getPackageInfo(context.packageName, PackageManager.PackageInfoFlags.of(0))
        } else {
            @Suppress("DEPRECATION")
            pm.getPackageInfo(context.packageName, 0)
        }
        val name = info.versionName ?: "1.0"
        val code = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) info.longVersionCode else {
            @Suppress("DEPRECATION")
            info.versionCode.toLong()
        }
        "v$name ($code)"
    }.getOrDefault("v—")

    private fun escapeHtml(text: String): String {
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
            .replace("\"", "&quot;")
            .replace("'", "&#39;")
    }

    private fun formatMarkdownToHtml(markdown: String): String {
        val lines = markdown.lines()
        val sb = StringBuilder()
        var inList = false

        for (line in lines) {
            val trimmed = line.trim()
            if (trimmed.startsWith("- ") || trimmed.startsWith("* ")) {
                if (!inList) {
                    sb.append("<ul>")
                    inList = true
                }
                val content = trimmed.substring(2).trim()
                sb.append("<li>").append(formatInlineMarkdown(content)).append("</li>")
            } else {
                if (inList) {
                    sb.append("</ul>")
                    inList = false
                }
                if (trimmed.isNotBlank()) {
                    sb.append("<p>").append(formatInlineMarkdown(trimmed)).append("</p>")
                }
            }
        }
        if (inList) sb.append("</ul>")
        return sb.toString()
    }

    private fun formatInlineMarkdown(text: String): String {
        var res = escapeHtml(text)
        // Bold: **text**
        res = res.replace(Regex("""\*\*(.+?)\*\*"""), "<strong>$1</strong>")
        // Code: `code`
        res = res.replace(Regex("""`([^`]+)`"""), "<code>$1</code>")
        return res
    }
}
