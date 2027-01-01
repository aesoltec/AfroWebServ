package com.aesoltec.afrowebserv.data.report

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.aesoltec.afrowebserv.data.report.PrintHtmlHelper.escapeHtml
import com.aesoltec.afrowebserv.data.routeros.RouterBackupEngine
import com.aesoltec.afrowebserv.data.telemetry.FieldMetricCategory
import com.aesoltec.afrowebserv.data.telemetry.FieldMetricEntity
import com.aesoltec.afrowebserv.data.util.CsvUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class SiteHandoverInput(
    val siteName: String,
    val clientName: String,
    val technicianName: String,
    val equipmentLabel: String,
    val remarks: String,
    val metrics: List<FieldMetricEntity>,
    val backupFileName: String? = null,
    val backupSizeBytes: Long? = null,
    val backupSha256: String? = null,
    val generatedAtMs: Long = System.currentTimeMillis()
)

enum class HandoverValidationStatus(val label: String, val badgeBg: String, val badgeFg: String) {
    COMPLIANT("CONFORME", "#e6f4ee", "#0B6E4F"),
    ATTENTION("À SURVEILLER", "#fef3c7", "#b45309"),
    INSUFFICIENT_DATA("DONNÉES INSUFFISANTES", "#f1f5f9", "#475569")
}

data class SiteHandoverSummary(
    val totalRecords: Int,
    val countsByCategory: Map<String, Int>,
    val bestRssiDbm: Int?,
    val avgRssiDbm: Double?,
    val avgSnrDb: Double?,
    val avgCcqPct: Double?,
    val bestDownloadMbps: Double?,
    val avgDownloadMbps: Double?,
    val bestUploadMbps: Double?,
    val avgUploadMbps: Double?,
    val minLatencyMs: Double?,
    val avgLatencyMs: Double?,
    val avgJitterMs: Double?,
    val maxPacketLossPct: Int?,
    val alertAndSecurityCount: Int,
    val status: HandoverValidationStatus
) {
    companion object {
        fun compute(metrics: List<FieldMetricEntity>): SiteHandoverSummary {
            val byCat = metrics.groupingBy { it.category }.eachCount()
            val rssis = metrics.mapNotNull { it.rssiDbm }
            val snrs = metrics.mapNotNull { it.snrDb }
            val ccqs = metrics.mapNotNull { it.ccqPercent }
            val downs = metrics.mapNotNull { it.downloadMbps }
            val ups = metrics.mapNotNull { it.uploadMbps }
            val lats = metrics.mapNotNull { it.latencyMs }
            val jitters = metrics.mapNotNull { it.jitterMs }
            val losses = metrics.mapNotNull { it.packetLossPct }
            val alerts = (byCat[FieldMetricCategory.SNMP_ALERT] ?: 0) +
                (byCat[FieldMetricCategory.SECURITY_EVENT] ?: 0)
            val maxLoss = losses.maxOrNull()
            val bestRssi = rssis.maxOrNull()

            val status = when {
                metrics.isEmpty() -> HandoverValidationStatus.INSUFFICIENT_DATA
                alerts > 0 || (maxLoss != null && maxLoss >= 10) || (bestRssi != null && bestRssi < -75) ->
                    HandoverValidationStatus.ATTENTION
                else -> HandoverValidationStatus.COMPLIANT
            }

            return SiteHandoverSummary(
                totalRecords = metrics.size,
                countsByCategory = byCat,
                bestRssiDbm = bestRssi,
                avgRssiDbm = rssis.takeIf { it.isNotEmpty() }?.average(),
                avgSnrDb = snrs.takeIf { it.isNotEmpty() }?.average(),
                avgCcqPct = ccqs.takeIf { it.isNotEmpty() }?.average(),
                bestDownloadMbps = downs.maxOrNull(),
                avgDownloadMbps = downs.takeIf { it.isNotEmpty() }?.average(),
                bestUploadMbps = ups.maxOrNull(),
                avgUploadMbps = ups.takeIf { it.isNotEmpty() }?.average(),
                minLatencyMs = lats.minOrNull(),
                avgLatencyMs = lats.takeIf { it.isNotEmpty() }?.average(),
                avgJitterMs = jitters.takeIf { it.isNotEmpty() }?.average(),
                maxPacketLossPct = maxLoss,
                alertAndSecurityCount = alerts,
                status = status
            )
        }
    }
}

/**
 * Builds vendor-agnostic Site Acceptance / Handover Dossiers (PV de réception chantier):
 * - A4 printable HTML/PDF via [PrintHtmlHelper]
 * - Shareable `.zip` bundle containing HTML PV, JSON telemetry, CSV summary, and optional `.rsc` backup
 */
object SiteHandoverReportGenerator {

    fun listAvailableRscBackups(context: Context): List<File> {
        val dir = File(context.filesDir, "router_backups")
        if (!dir.isDirectory) return emptyList()
        return dir.listFiles { f -> f.isFile && f.name.endsWith(".rsc", ignoreCase = true) }
            ?.sortedByDescending { it.lastModified() }
            ?: emptyList()
    }

    fun sha256Hex(bytes: ByteArray): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(bytes)
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun printHandoverPdf(context: Context, input: SiteHandoverInput) {
        val html = buildHandoverHtml(input)
        val jobName = CsvUtils.datedFilename(input.siteName, "pv_reception", "pdf").removeSuffix(".pdf")
        PrintHtmlHelper.printA4Html(context, html, jobName)
    }

    suspend fun buildHandoverZipBundle(
        context: Context,
        input: SiteHandoverInput,
        rscBackupFile: File? = null
    ): File = withContext(Dispatchers.IO) {
        val backupBytes = rscBackupFile?.takeIf { it.isFile && it.canRead() }?.let { file ->
            RouterBackupEngine.readSnapshotFile(file).toByteArray(Charsets.UTF_8)
        }
        val enrichedInput = if (backupBytes != null) {
            input.copy(
                backupFileName = rscBackupFile.name,
                backupSizeBytes = backupBytes.size.toLong(),
                backupSha256 = sha256Hex(backupBytes)
            )
        } else {
            input
        }

        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val zipName = CsvUtils.datedFilename(enrichedInput.siteName, "pv_reception_bundle", "zip")
        val zipFile = File(reportsDir, zipName)

        ZipOutputStream(FileOutputStream(zipFile)).use { zip ->
            val htmlBytes = buildHandoverHtml(enrichedInput).toByteArray(Charsets.UTF_8)
            zip.putNextEntry(ZipEntry("pv-reception.html"))
            zip.write(htmlBytes)
            zip.closeEntry()

            val jsonBytes = buildMetricsJson(enrichedInput).toByteArray(Charsets.UTF_8)
            zip.putNextEntry(ZipEntry("mesures-terrain.json"))
            zip.write(jsonBytes)
            zip.closeEntry()

            val csvBytes = buildSummaryCsv(enrichedInput).toByteArray(Charsets.UTF_8)
            zip.putNextEntry(ZipEntry("resume-chantier.csv"))
            zip.write(csvBytes)
            zip.closeEntry()

            if (backupBytes != null) {
                val safeName = rscBackupFile.name.replace(Regex("[^A-Za-z0-9._-]"), "_")
                zip.putNextEntry(ZipEntry("backup/$safeName"))
                zip.write(backupBytes)
                zip.closeEntry()
            }
        }
        zipFile
    }

    fun shareBundleZip(context: Context, zipFile: File, siteName: String) {
        val authority = "${context.packageName}.fileprovider"
        val uri = FileProvider.getUriForFile(context, authority, zipFile)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "PV de réception chantier — $siteName")
            putExtra(Intent.EXTRA_TEXT, "Dossier technique de réception chantier (PV HTML/PDF, mesures JSON/CSV et sauvegarde de référence).")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "Partager le PV de réception (.zip)"))
    }

    fun buildHandoverHtml(input: SiteHandoverInput): String {
        val summary = SiteHandoverSummary.compute(input.metrics)
        val dateStr = SimpleDateFormat("dd MMMM yyyy 'à' HH:mm", Locale.FRANCE).format(Date(input.generatedAtMs))
        val docRef = "PV-SITE-" + SimpleDateFormat("yyyyMMdd-HHmm", Locale.US).format(Date(input.generatedAtMs))

        val kpiDown = summary.avgDownloadMbps?.let { String.format(Locale.FRANCE, "%.1f Mbps", it) } ?: "—"
        val kpiDownSub = summary.bestDownloadMbps?.let { String.format(Locale.FRANCE, "Pic : %.1f Mbps", it) } ?: "Aucune mesure"
        val kpiLat = summary.avgLatencyMs?.let { String.format(Locale.FRANCE, "%.1f ms", it) } ?: "—"
        val kpiLatSub = buildString {
            summary.avgJitterMs?.let { append(String.format(Locale.FRANCE, "Jitter : %.1f ms", it)) }
            summary.maxPacketLossPct?.let {
                if (isNotEmpty()) append(" · ")
                append("Pertes max : $it%")
            }
            if (isEmpty()) append("Aucune mesure")
        }
        val kpiRf = summary.bestRssiDbm?.let { "$it dBm" } ?: "—"
        val kpiRfSub = buildString {
            summary.avgSnrDb?.let { append(String.format(Locale.FRANCE, "SNR moy. : %.0f dB", it)) }
            summary.avgCcqPct?.let {
                if (isNotEmpty()) append(" · ")
                append(String.format(Locale.FRANCE, "CCQ : %.0f%%", it))
            }
            if (isEmpty()) append("Pas de relevé RF")
        }

        val categoryRows = if (summary.countsByCategory.isEmpty()) {
            """<tr><td colspan="2" class="muted">Aucune mesure enregistrée pour ce périmètre.</td></tr>"""
        } else {
            summary.countsByCategory.entries.sortedByDescending { it.value }.joinToString("\n") { (cat, count) ->
                "<tr><td>${escapeHtml(FieldMetricCategory.labelFor(cat))}</td><td class=\"num\">$count</td></tr>"
            }
        }

        val metricRows = if (input.metrics.isEmpty()) {
            """<tr><td colspan="5" class="muted">Aucune entrée Room disponible.</td></tr>"""
        } else {
            input.metrics.sortedByDescending { it.createdAtMs }.take(80).joinToString("\n") { m ->
                val ts = SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(Date(m.createdAtMs))
                val kpis = buildList {
                    m.rssiDbm?.let { add("RSSI $it dBm") }
                    m.snrDb?.let { add("SNR $it dB") }
                    m.ccqPercent?.let { add("CCQ $it%") }
                    m.downloadMbps?.let { add(String.format(Locale.FRANCE, "↓%.1f Mbps", it)) }
                    m.uploadMbps?.let { add(String.format(Locale.FRANCE, "↑%.1f Mbps", it)) }
                    m.latencyMs?.let { add(String.format(Locale.FRANCE, "RTT %.1f ms", it)) }
                    m.packetLossPct?.let { add("Pertes $it%") }
                }.joinToString(" · ").ifEmpty { "—" }
                """
                <tr>
                    <td class="mono">${escapeHtml(ts)}</td>
                    <td>${escapeHtml(FieldMetricCategory.labelFor(m.category))}</td>
                    <td class="mono">${escapeHtml(m.targetHost.ifBlank { "Local" })}</td>
                    <td class="mono">$kpis</td>
                    <td>${escapeHtml(m.summary)}</td>
                </tr>
                """.trimIndent()
            }
        }

        val backupBlock = if (!input.backupFileName.isNullOrBlank()) {
            val sizeKo = ((input.backupSizeBytes ?: 0L) / 1024L).coerceAtLeast(1L)
            val hashShort = input.backupSha256?.take(32)?.plus("…").orEmpty()
            """
            <div class="box">
                <strong>Sauvegarde de référence incluse :</strong>
                <code>${escapeHtml(input.backupFileName)}</code> (${sizeKo} Ko)
                ${if (hashShort.isNotEmpty()) "<div class=\"mono small\">SHA-256 : ${escapeHtml(hashShort)}</div>" else ""}
            </div>
            """.trimIndent()
        } else {
            """<div class="box muted">Aucune archive de configuration (.rsc) jointe à ce procès-verbal.</div>"""
        }

        val remarksBlock = if (input.remarks.isNotBlank()) {
            """<h2>Observations techniques</h2><div class="box">${escapeHtml(input.remarks).replace("\n", "<br>")}</div>"""
        } else ""

        return """
        <!DOCTYPE html>
        <html lang="fr">
        <head>
            <meta charset="utf-8">
            <title>PV de Réception — ${escapeHtml(input.siteName)}</title>
            <style>
                @page { size: A4; margin: 12mm 14mm; }
                * { box-sizing: border-box; -webkit-print-color-adjust: exact !important; print-color-adjust: exact !important; }
                body { font-family: -apple-system, BlinkMacSystemFont, "Segoe UI", Roboto, sans-serif; color: #1e293b; font-size: 9.5pt; line-height: 1.4; margin: 0; }
                .hdr { display: flex; justify-content: space-between; align-items: flex-start; border-bottom: 2.5px solid #0B6E4F; padding-bottom: 10px; margin-bottom: 14px; }
                .brand { font-size: 18pt; font-weight: 800; color: #0B6E4F; }
                .sub { font-size: 8.5pt; color: #475569; text-transform: uppercase; letter-spacing: .5px; font-weight: 600; }
                .badge { display: inline-block; padding: 4px 10px; border-radius: 999px; font-weight: 800; font-size: 8.5pt; background: ${summary.status.badgeBg}; color: ${summary.status.badgeFg}; border: 1px solid ${summary.status.badgeFg}; }
                h2 { font-size: 11pt; color: #0B6E4F; border-bottom: 1px solid #e2e8f0; padding-bottom: 3px; margin: 14px 0 8px; page-break-after: avoid; }
                .meta { display: grid; grid-template-columns: repeat(2, 1fr); gap: 6px 16px; background: #f8fafc; border: 1px solid #e2e8f0; border-radius: 8px; padding: 10px 12px; margin-bottom: 12px; }
                .kpis { display: grid; grid-template-columns: repeat(4, 1fr); gap: 8px; margin-bottom: 12px; }
                .kpi { border: 1px solid #cbd5e1; border-radius: 8px; padding: 8px 10px; background: #fff; }
                .kpi-lbl { font-size: 7.5pt; color: #64748b; text-transform: uppercase; font-weight: 700; }
                .kpi-val { font-size: 13pt; font-weight: 800; color: #0f172a; margin-top: 2px; }
                .kpi-sub { font-size: 7.5pt; color: #475569; }
                table { width: 100%; border-collapse: collapse; font-size: 8.2pt; }
                th, td { border-bottom: 1px solid #e2e8f0; padding: 5px 6px; text-align: left; vertical-align: top; }
                th { background: #f1f5f9; color: #334155; font-weight: 700; text-transform: uppercase; font-size: 7.5pt; }
                .num { text-align: right; font-weight: 700; }
                .mono { font-family: ui-monospace, SFMono-Regular, Menlo, monospace; font-size: 7.8pt; }
                .small { font-size: 7.5pt; color: #475569; margin-top: 2px; }
                .box { background: #f8fafc; border: 1px solid #e2e8f0; border-left: 3px solid #0B6E4F; border-radius: 6px; padding: 8px 10px; margin-bottom: 10px; }
                .muted { color: #64748b; font-style: italic; }
                .sigs { display: grid; grid-template-columns: 1fr 1fr; gap: 18px; margin-top: 18px; page-break-inside: avoid; }
                .sig-box { border: 1px dashed #94a3b8; border-radius: 8px; padding: 10px 12px; min-height: 78px; }
                .sig-title { font-weight: 700; font-size: 8.5pt; color: #334155; margin-bottom: 34px; }
            </style>
        </head>
        <body>
            <div class="hdr">
                <div>
                    <div class="brand">Procès-Verbal de Réception</div>
                    <div class="sub">Dossier technique chantier · AfroWebServ</div>
                </div>
                <div style="text-align:right">
                    <div class="mono">${escapeHtml(docRef)}</div>
                    <div style="margin-top:4px"><span class="badge">${escapeHtml(summary.status.label)}</span></div>
                    <div class="small">${escapeHtml(dateStr)}</div>
                </div>
            </div>

            <div class="meta">
                <div><strong>Site :</strong> ${escapeHtml(input.siteName)}</div>
                <div><strong>Client final :</strong> ${escapeHtml(input.clientName.ifBlank { "—" })}</div>
                <div><strong>Équipement / Infra :</strong> ${escapeHtml(input.equipmentLabel.ifBlank { "Multi-constructeurs" })}</div>
                <div><strong>Technicien :</strong> ${escapeHtml(input.technicianName.ifBlank { "—" })}</div>
            </div>

            <div class="kpis">
                <div class="kpi"><div class="kpi-lbl">Débit descendant</div><div class="kpi-val">${escapeHtml(kpiDown)}</div><div class="kpi-sub">${escapeHtml(kpiDownSub)}</div></div>
                <div class="kpi"><div class="kpi-lbl">Latence moyenne</div><div class="kpi-val">${escapeHtml(kpiLat)}</div><div class="kpi-sub">${escapeHtml(kpiLatSub)}</div></div>
                <div class="kpi"><div class="kpi-lbl">Meilleur signal RF</div><div class="kpi-val">${escapeHtml(kpiRf)}</div><div class="kpi-sub">${escapeHtml(kpiRfSub)}</div></div>
                <div class="kpi"><div class="kpi-lbl">Alertes / Incidents</div><div class="kpi-val">${summary.alertAndSecurityCount}</div><div class="kpi-sub">${summary.totalRecords} mesure(s) au total</div></div>
            </div>

            <h2>Sauvegarde de référence</h2>
            $backupBlock

            <h2>Synthèse par catégorie</h2>
            <table>
                <thead><tr><th>Catégorie</th><th class="num">Mesures</th></tr></thead>
                <tbody>$categoryRows</tbody>
            </table>

            $remarksBlock

            <h2>Détail des mesures validées (${input.metrics.size.coerceAtMost(80)} / ${input.metrics.size})</h2>
            <table>
                <thead><tr><th>Date</th><th>Catégorie</th><th>Cible</th><th>Indicateurs</th><th>Résumé</th></tr></thead>
                <tbody>$metricRows</tbody>
            </table>

            <div class="sigs">
                <div class="sig-box">
                    <div class="sig-title">Pour l'installateur (${escapeHtml(input.technicianName.ifBlank { "Technicien" })})</div>
                    <div class="small">Date et signature :</div>
                </div>
                <div class="sig-box">
                    <div class="sig-title">Pour le client (${escapeHtml(input.clientName.ifBlank { "Réceptionnaire" })})</div>
                    <div class="small">Bon pour réception — Date et signature :</div>
                </div>
            </div>
        </body>
        </html>
        """.trimIndent()
    }

    fun buildMetricsJson(input: SiteHandoverInput): String {
        val summary = SiteHandoverSummary.compute(input.metrics)
        val arr = JSONArray()
        input.metrics.forEach { m ->
            arr.put(JSONObject().apply {
                put("id", m.id)
                put("siteName", m.siteName)
                put("category", m.category)
                put("targetHost", m.targetHost)
                put("timestampMs", m.createdAtMs)
                m.rssiDbm?.let { put("rssiDbm", it) }
                m.snrDb?.let { put("snrDb", it) }
                m.ccqPercent?.let { put("ccqPercent", it) }
                m.downloadMbps?.let { put("downloadMbps", it) }
                m.uploadMbps?.let { put("uploadMbps", it) }
                m.latencyMs?.let { put("latencyMs", it) }
                m.jitterMs?.let { put("jitterMs", it) }
                m.packetLossPct?.let { put("packetLossPct", it) }
                put("summary", m.summary)
            })
        }
        return JSONObject().apply {
            put("siteName", input.siteName)
            put("clientName", input.clientName)
            put("technicianName", input.technicianName)
            put("equipmentLabel", input.equipmentLabel)
            put("validationStatus", summary.status.label)
            put("totalRecords", summary.totalRecords)
            input.backupFileName?.let { put("backupFileName", it) }
            input.backupSha256?.let { put("backupSha256", it) }
            put("metrics", arr)
        }.toString(2)
    }

    fun buildSummaryCsv(input: SiteHandoverInput): String {
        val sb = StringBuilder()
        sb.append("Date,Site,Categorie,Cible,RSSI_dBm,SNR_dB,CCQ_pct,Download_Mbps,Upload_Mbps,Latence_ms,Jitter_ms,Pertes_pct,Resume\n")
        val fmt = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.ROOT)
        input.metrics.forEach { m ->
            sb.append(
                listOf(
                    CsvUtils.escape(fmt.format(Date(m.createdAtMs))),
                    CsvUtils.escape(m.siteName),
                    CsvUtils.escape(FieldMetricCategory.labelFor(m.category)),
                    CsvUtils.escape(m.targetHost),
                    m.rssiDbm?.toString().orEmpty(),
                    m.snrDb?.toString().orEmpty(),
                    m.ccqPercent?.toString().orEmpty(),
                    m.downloadMbps?.toString().orEmpty(),
                    m.uploadMbps?.toString().orEmpty(),
                    m.latencyMs?.toString().orEmpty(),
                    m.jitterMs?.toString().orEmpty(),
                    m.packetLossPct?.toString().orEmpty(),
                    CsvUtils.escape(m.summary)
                ).joinToString(",")
            ).append('\n')
        }
        return sb.toString()
    }
}
