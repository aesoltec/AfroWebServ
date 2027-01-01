package com.aesoltec.afrowebserv.data.telemetry

import android.content.Context
import android.os.Build
import kotlinx.coroutines.flow.Flow
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class FieldLogRepository(private val dao: FieldMetricDao) {

    fun observeAllMetrics(): Flow<List<FieldMetricEntity>> = dao.getAllMetrics()

    fun observePendingCount(): Flow<Int> = dao.getPendingCount()

    fun observePendingMetrics(): Flow<List<FieldMetricEntity>> = dao.getPendingMetrics()

    suspend fun getPendingMetricsSnapshot(limit: Int = 200): List<FieldMetricEntity> =
        dao.getPendingMetricsSnapshot(limit)

    suspend fun logAntennaMeasurement(
        siteId: String,
        siteName: String,
        targetHost: String,
        rssiDbm: Int,
        snrDb: Int?,
        ccqPercent: Int?,
        azimuthLabel: String,
        note: String,
        qualityLabel: String
    ): Long {
        val details = JSONObject().apply {
            put("quality", qualityLabel)
            put("azimuth", azimuthLabel)
            put("note", note)
        }
        val summary = buildString {
            append("$rssiDbm dBm ($qualityLabel)")
            snrDb?.let { append(" · SNR $it dB") }
            ccqPercent?.let { append(" · CCQ $it%") }
            if (azimuthLabel.isNotBlank()) append(" · $azimuthLabel")
            if (note.isNotBlank()) append(" — $note")
        }
        return dao.insertMetric(
            FieldMetricEntity(
                siteId = siteId,
                siteName = siteName.ifBlank { "Mesure RF" },
                category = FieldMetricCategory.ANTENNA_ALIGNMENT,
                targetHost = targetHost,
                rssiDbm = rssiDbm,
                snrDb = snrDb,
                ccqPercent = ccqPercent,
                azimuthLabel = azimuthLabel,
                summary = summary,
                detailsJson = details.toString(),
                syncStatus = FieldSyncStatus.PENDING
            )
        )
    }

    suspend fun logSpeedTest(
        siteId: String,
        siteName: String,
        targetLabel: String,
        downloadMbps: Double,
        uploadMbps: Double,
        pingAvgMs: Double?,
        jitterMs: Double?,
        packetLossPct: Double,
        connectionType: String
    ): Long {
        val details = JSONObject().apply {
            put("connectionType", connectionType)
            put("targetLabel", targetLabel)
        }
        val summary = String.format(
            Locale.ROOT,
            "↓ %.1f Mbps · ↑ %.1f Mbps · Ping %s · Jitter %s · Pertes %.0f%%",
            downloadMbps,
            uploadMbps,
            pingAvgMs?.let { String.format(Locale.ROOT, "%.1f ms", it) } ?: "—",
            jitterMs?.let { String.format(Locale.ROOT, "%.1f ms", it) } ?: "—",
            packetLossPct
        )
        return dao.insertMetric(
            FieldMetricEntity(
                siteId = siteId,
                siteName = siteName.ifBlank { connectionType },
                category = FieldMetricCategory.SPEED_TEST,
                targetHost = targetLabel,
                downloadMbps = downloadMbps,
                uploadMbps = uploadMbps,
                latencyMs = pingAvgMs,
                jitterMs = jitterMs,
                packetLossPct = packetLossPct.toInt(),
                summary = summary,
                detailsJson = details.toString(),
                syncStatus = FieldSyncStatus.PENDING
            )
        )
    }

    suspend fun logNetworkDiagnostic(
        siteId: String,
        siteName: String,
        targetHost: String,
        latencyMs: Double?,
        summary: String,
        detailsJson: String = ""
    ): Long {
        return dao.insertMetric(
            FieldMetricEntity(
                siteId = siteId,
                siteName = siteName.ifBlank { "Diagnostic Terrain" },
                category = FieldMetricCategory.NET_DIAG,
                targetHost = targetHost,
                latencyMs = latencyMs,
                summary = summary,
                detailsJson = detailsJson,
                syncStatus = FieldSyncStatus.PENDING
            )
        )
    }

    suspend fun logRouterExpertAudit(
        siteId: String,
        siteName: String,
        routerHost: String,
        healthScore: Int,
        criticalCount: Int,
        warningCount: Int,
        summary: String,
        detailsJson: String
    ): Long {
        val enriched = JSONObject().apply {
            put("healthScore", healthScore)
            put("criticalCount", criticalCount)
            put("warningCount", warningCount)
            put("findings", detailsJson)
        }
        return dao.insertMetric(
            FieldMetricEntity(
                siteId = siteId,
                siteName = siteName.ifBlank { routerHost },
                category = FieldMetricCategory.ROUTEROS_AUDIT,
                targetHost = routerHost,
                summary = "Score $healthScore/100 · $criticalCount critique(s) · $warningCount avert. — $summary",
                detailsJson = enriched.toString(),
                syncStatus = FieldSyncStatus.PENDING
            )
        )
    }

    suspend fun logSnmpAlert(
        siteId: String,
        siteName: String,
        targetHost: String,
        severity: String,
        metric: String,
        interfaceName: String?,
        valueText: String,
        summary: String,
        rssiDbm: Int? = null,
        errorRatePerSec: Double? = null,
        utilizationPct: Double? = null
    ): Long {
        val details = JSONObject().apply {
            put("severity", severity)
            put("metric", metric)
            if (!interfaceName.isNullOrBlank()) put("interface", interfaceName)
            put("value", valueText)
            errorRatePerSec?.let { put("errorRatePerSec", it) }
            utilizationPct?.let { put("utilizationPct", it) }
        }
        return dao.insertMetric(
            FieldMetricEntity(
                siteId = siteId,
                siteName = siteName.ifBlank { targetHost },
                category = FieldMetricCategory.SNMP_ALERT,
                targetHost = targetHost,
                rssiDbm = rssiDbm,
                summary = "[$severity · $metric] $summary",
                detailsJson = details.toString(),
                syncStatus = FieldSyncStatus.PENDING
            )
        )
    }

    suspend fun logSecurityEvent(
        siteId: String,
        siteName: String,
        eventType: String,
        targetHost: String,
        macOrBssid: String = "",
        channel: Int? = null,
        summary: String,
        extraDetails: Map<String, String> = emptyMap()
    ): Long {
        val details = JSONObject().apply {
            put("eventType", eventType)
            if (macOrBssid.isNotBlank()) put("macOrBssid", macOrBssid)
            channel?.takeIf { it > 0 }?.let { put("channel", it) }
            extraDetails.forEach { (k, v) -> put(k, v) }
        }
        return dao.insertMetric(
            FieldMetricEntity(
                siteId = siteId,
                siteName = siteName.ifBlank { "Audit LAN / Wi-Fi" },
                category = FieldMetricCategory.SECURITY_EVENT,
                targetHost = targetHost,
                summary = "[$eventType] $summary",
                detailsJson = details.toString(),
                syncStatus = FieldSyncStatus.PENDING
            )
        )
    }

    suspend fun markBatchSynced(ids: List<Long>) {
        if (ids.isEmpty()) return
        dao.markSynced(ids, System.currentTimeMillis())
    }

    suspend fun markAllPendingSynced() {
        dao.markAllPendingSynced(System.currentTimeMillis())
    }

    suspend fun deleteMetric(id: Long) {
        dao.deleteById(id)
    }

    suspend fun clearSynced() {
        dao.deleteSynced()
    }

    suspend fun clearAll() {
        dao.clearAll()
    }

    fun buildOfflineSyncBundleJson(records: List<FieldMetricEntity>): String {
        val iso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
        val root = JSONObject().apply {
            put("schema", "afrowebserv.field_telemetry.v1")
            put("exportedAt", iso.format(Date()))
            put("deviceModel", "${Build.MANUFACTURER} ${Build.MODEL}")
            put("totalRecords", records.size)
            put("pendingRecords", records.count { it.syncStatus == FieldSyncStatus.PENDING })
            val arr = JSONArray()
            records.forEach { r ->
                arr.put(
                    JSONObject().apply {
                        put("id", r.id)
                        put("siteId", r.siteId)
                        put("siteName", r.siteName)
                        put("category", r.category)
                        put("targetHost", r.targetHost)
                        r.rssiDbm?.let { put("rssiDbm", it) }
                        r.snrDb?.let { put("snrDb", it) }
                        r.ccqPercent?.let { put("ccqPercent", it) }
                        r.downloadMbps?.let { put("downloadMbps", it) }
                        r.uploadMbps?.let { put("uploadMbps", it) }
                        r.latencyMs?.let { put("latencyMs", it) }
                        r.jitterMs?.let { put("jitterMs", it) }
                        r.packetLossPct?.let { put("packetLossPct", it) }
                        if (r.azimuthLabel.isNotBlank()) put("azimuthLabel", r.azimuthLabel)
                        put("summary", r.summary)
                        if (r.detailsJson.isNotBlank()) put("detailsJson", r.detailsJson)
                        put("syncStatus", r.syncStatus)
                        put("createdAtMs", r.createdAtMs)
                        r.syncedAtMs?.let { put("syncedAtMs", it) }
                    }
                )
            }
            put("metrics", arr)
        }
        return root.toString(2)
    }

    fun buildCsvReport(records: List<FieldMetricEntity>): String {
        fun esc(s: String): String = com.aesoltec.afrowebserv.data.util.CsvUtils.quote(s)
        val sb = StringBuilder()
        sb.appendLine("id,horodatage,site,categorie,cible,rssi_dbm,snr_db,ccq_pct,download_mbps,upload_mbps,latence_ms,jitter_ms,pertes_pct,azimut,statut_sync,resume")
        records.forEach { r ->
            sb.appendLine(
                listOf(
                    r.id.toString(),
                    esc(r.formattedTimestamp()),
                    esc(r.siteName),
                    esc(r.category),
                    esc(r.targetHost),
                    r.rssiDbm?.toString().orEmpty(),
                    r.snrDb?.toString().orEmpty(),
                    r.ccqPercent?.toString().orEmpty(),
                    r.downloadMbps?.let { String.format(Locale.ROOT, "%.2f", it) }.orEmpty(),
                    r.uploadMbps?.let { String.format(Locale.ROOT, "%.2f", it) }.orEmpty(),
                    r.latencyMs?.let { String.format(Locale.ROOT, "%.2f", it) }.orEmpty(),
                    r.jitterMs?.let { String.format(Locale.ROOT, "%.2f", it) }.orEmpty(),
                    r.packetLossPct?.toString().orEmpty(),
                    esc(r.azimuthLabel),
                    esc(r.syncStatus),
                    esc(r.summary)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    companion object {
        @Volatile
        private var INSTANCE: FieldLogRepository? = null

        fun getInstance(context: Context): FieldLogRepository =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: FieldLogRepository(
                    FieldLogDatabase.getInstance(context).fieldMetricDao()
                ).also { INSTANCE = it }
            }
    }
}
