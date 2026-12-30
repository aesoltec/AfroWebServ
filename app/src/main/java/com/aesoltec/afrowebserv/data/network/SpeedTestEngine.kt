package com.aesoltec.afrowebserv.data.network

import android.content.Context
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedReader
import java.io.InputStreamReader
import java.net.HttpURLConnection
import java.net.InetSocketAddress
import java.net.Socket
import java.net.URL
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs

enum class SpeedTestPhase(val label: String) {
    IDLE("Prêt"),
    LATENCY("Latence & Jitter"),
    DOWNLOAD("Téléchargement (Down)"),
    UPLOAD("Envoi (Up)"),
    COMPLETED("Terminé"),
    ERROR("Erreur")
}

enum class SpeedTestDirection {
    DOWNLOAD,
    UPLOAD
}

enum class SpeedTestPreset(val label: String, val subtitle: String) {
    CLOUDFLARE_CDN("Internet CDN (Cloudflare)", "1.1.1.1 · CDN mondial très rapide"),
    FAST_NETFLIX("Fast.com (Netflix OCA)", "fast.com · Serveurs CDN Netflix temps réel"),
    OVH_BACKUP("Internet Secours (OVH EU)", "8.8.8.8 · Serveur test HTTP 10 Mo"),
    MIKROTIK_ROUTER("MikroTik (API / BTest)", "Benchmark direct latence, jitter & débit /tool/bandwidth-test"),
    LAN_GATEWAY("Passerelle / Routeur LAN", "Latence & jitter vers votre routeur local"),
    CUSTOM("Cible personnalisée", "Domaine libre (ex: fast.com) ou URL HTTP/HTTPS brute")
}

data class ThroughputSample(
    val elapsedMs: Long,
    val mbps: Double,
    val direction: SpeedTestDirection
)

data class SpeedTestRecord(
    val id: String,
    val timestampMs: Long,
    val targetLabel: String,
    val pingHost: String,
    val connectionType: String,
    val deviceIp: String,
    val pingAvgMs: Double,
    val pingMinMs: Double,
    val pingMaxMs: Double,
    val jitterMs: Double,
    val packetLossPct: Double,
    val downloadMbps: Double,
    val uploadMbps: Double,
    val peakDownloadMbps: Double,
    val peakUploadMbps: Double,
    val bytesDownloaded: Long,
    val bytesUploaded: Long,
    val durationMs: Long,
    val samples: List<ThroughputSample> = emptyList(),
    val note: String = ""
) {
    fun formattedTime(): String =
        SimpleDateFormat("dd/MM HH:mm:ss", Locale.FRANCE).format(Date(timestampMs))

    val totalMbTransferred: Double
        get() = (bytesDownloaded + bytesUploaded) / (1024.0 * 1024.0)
}

data class SpeedTestProgress(
    val phase: SpeedTestPhase,
    val progressFraction: Float,
    val currentMbps: Double = 0.0,
    val pingAvgMs: Double? = null,
    val pingMinMs: Double? = null,
    val pingMaxMs: Double? = null,
    val jitterMs: Double? = null,
    val packetLossPct: Double = 0.0,
    val downloadMbps: Double = 0.0,
    val uploadMbps: Double = 0.0,
    val peakDownloadMbps: Double = 0.0,
    val peakUploadMbps: Double = 0.0,
    val bytesTransferred: Long = 0L,
    val samples: List<ThroughputSample> = emptyList(),
    val latencyProbesMs: List<Double?> = emptyList(),
    val statusDetail: String = "",
    val completedRecord: SpeedTestRecord? = null,
    val errorMessage: String? = null
)

object SpeedTestLogStore {
    private const val PREFS = "afro_speed_test_logs"
    private const val KEY_RECORDS = "speed_test_records_json"
    private const val MAX_RECORDS = 60

    fun loadRecords(context: Context): List<SpeedTestRecord> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_RECORDS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val samplesArr = o.optJSONArray("samples") ?: JSONArray()
                val samples = (0 until samplesArr.length()).mapNotNull { j ->
                    val s = samplesArr.optJSONObject(j) ?: return@mapNotNull null
                    val dir = runCatching {
                        SpeedTestDirection.valueOf(s.optString("dir", "DOWNLOAD"))
                    }.getOrDefault(SpeedTestDirection.DOWNLOAD)
                    ThroughputSample(
                        elapsedMs = s.optLong("t", 0L),
                        mbps = s.optDouble("mbps", 0.0),
                        direction = dir
                    )
                }
                SpeedTestRecord(
                    id = o.optString("id", "st_$i"),
                    timestampMs = o.optLong("ts", 0L),
                    targetLabel = o.optString("targetLabel", ""),
                    pingHost = o.optString("pingHost", ""),
                    connectionType = o.optString("connectionType", ""),
                    deviceIp = o.optString("deviceIp", ""),
                    pingAvgMs = o.optDouble("pingAvgMs", 0.0),
                    pingMinMs = o.optDouble("pingMinMs", 0.0),
                    pingMaxMs = o.optDouble("pingMaxMs", 0.0),
                    jitterMs = o.optDouble("jitterMs", 0.0),
                    packetLossPct = o.optDouble("packetLossPct", 0.0),
                    downloadMbps = o.optDouble("downloadMbps", 0.0),
                    uploadMbps = o.optDouble("uploadMbps", 0.0),
                    peakDownloadMbps = o.optDouble("peakDownloadMbps", 0.0),
                    peakUploadMbps = o.optDouble("peakUploadMbps", 0.0),
                    bytesDownloaded = o.optLong("bytesDownloaded", 0L),
                    bytesUploaded = o.optLong("bytesUploaded", 0L),
                    durationMs = o.optLong("durationMs", 0L),
                    samples = samples,
                    note = o.optString("note", "")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveRecord(context: Context, record: SpeedTestRecord): List<SpeedTestRecord> {
        val current = loadRecords(context).filterNot { it.id == record.id }
        val updated = (listOf(record) + current).take(MAX_RECORDS)
        persist(context, updated)
        return updated
    }

    fun deleteRecord(context: Context, id: String): List<SpeedTestRecord> {
        val updated = loadRecords(context).filterNot { it.id == id }
        persist(context, updated)
        return updated
    }

    fun clearAll(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().remove(KEY_RECORDS).apply()
    }

    private fun persist(context: Context, records: List<SpeedTestRecord>) {
        val arr = JSONArray()
        records.forEach { r ->
            arr.put(JSONObject().apply {
                put("id", r.id)
                put("ts", r.timestampMs)
                put("targetLabel", r.targetLabel)
                put("pingHost", r.pingHost)
                put("connectionType", r.connectionType)
                put("deviceIp", r.deviceIp)
                put("pingAvgMs", r.pingAvgMs)
                put("pingMinMs", r.pingMinMs)
                put("pingMaxMs", r.pingMaxMs)
                put("jitterMs", r.jitterMs)
                put("packetLossPct", r.packetLossPct)
                put("downloadMbps", r.downloadMbps)
                put("uploadMbps", r.uploadMbps)
                put("peakDownloadMbps", r.peakDownloadMbps)
                put("peakUploadMbps", r.peakUploadMbps)
                put("bytesDownloaded", r.bytesDownloaded)
                put("bytesUploaded", r.bytesUploaded)
                put("durationMs", r.durationMs)
                put("note", r.note)
                val sArr = JSONArray()
                // Keep up to 72 curve points per run to preserve compact SharedPreferences storage
                val stride = ((r.samples.size / 72).coerceAtLeast(1))
                r.samples.filterIndexed { idx, _ -> idx % stride == 0 || idx == r.samples.lastIndex }
                    .forEach { s ->
                        sArr.put(JSONObject().apply {
                            put("t", s.elapsedMs)
                            put("mbps", s.mbps)
                            put("dir", s.direction.name)
                        })
                    }
                put("samples", sArr)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_RECORDS, arr.toString())
            .apply()
    }

    fun exportCsv(records: List<SpeedTestRecord>): String {
        val sb = StringBuilder()
        fun esc(s: String) = com.aesoltec.afrowebserv.data.util.CsvUtils.quote(s)
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        val avgDown = records.filter { it.downloadMbps > 0 }.map { it.downloadMbps }.takeIf { it.isNotEmpty() }?.average()
        val avgUp = records.filter { it.uploadMbps > 0 }.map { it.uploadMbps }.takeIf { it.isNotEmpty() }?.average()
        val avgJitter = records.map { it.jitterMs }.takeIf { it.isNotEmpty() }?.average()
        sb.append("# Journal Tests de Debit & Jitter AfroWebServ,$now\n")
        sb.append(
            "# Total_Tests,${records.size},Moy_Down_Mbps,${avgDown?.let { String.format(Locale.ROOT, "%.2f", it) } ?: ""},Moy_Up_Mbps,${avgUp?.let { String.format(Locale.ROOT, "%.2f", it) } ?: ""},Moy_Jitter_ms,${avgJitter?.let { String.format(Locale.ROOT, "%.2f", it) } ?: ""}\n"
        )
        sb.append("ID,Horodatage,Cible,Hote_Ping,Connexion,IP_Appareil,Ping_Moy_ms,Ping_Min_ms,Ping_Max_ms,Jitter_ms,Pertes_pct,Download_Mbps,Upload_Mbps,Pic_Download_Mbps,Pic_Upload_Mbps,Donnees_Mo,Duree_ms,Note\n")
        records.forEach { r ->
            sb.append(
                listOf(
                    esc(r.id),
                    esc(SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date(r.timestampMs))),
                    esc(r.targetLabel),
                    esc(r.pingHost),
                    esc(r.connectionType),
                    esc(r.deviceIp),
                    String.format(Locale.ROOT, "%.2f", r.pingAvgMs),
                    String.format(Locale.ROOT, "%.2f", r.pingMinMs),
                    String.format(Locale.ROOT, "%.2f", r.pingMaxMs),
                    String.format(Locale.ROOT, "%.2f", r.jitterMs),
                    String.format(Locale.ROOT, "%.1f", r.packetLossPct),
                    String.format(Locale.ROOT, "%.2f", r.downloadMbps),
                    String.format(Locale.ROOT, "%.2f", r.uploadMbps),
                    String.format(Locale.ROOT, "%.2f", r.peakDownloadMbps),
                    String.format(Locale.ROOT, "%.2f", r.peakUploadMbps),
                    String.format(Locale.ROOT, "%.2f", r.totalMbTransferred),
                    r.durationMs.toString(),
                    esc(r.note)
                ).joinToString(",")
            ).append('\n')
        }
        return sb.toString()
    }

    fun exportRunCurveCsv(record: SpeedTestRecord): String {
        val sb = StringBuilder()
        fun esc(s: String) = com.aesoltec.afrowebserv.data.util.CsvUtils.quote(s)
        sb.append("# Courbe Debit AfroWebServ,${esc(record.targetLabel)},${record.formattedTime()}\n")
        sb.append("# Download_Mbps,${String.format(Locale.ROOT, "%.2f", record.downloadMbps)},Upload_Mbps,${String.format(Locale.ROOT, "%.2f", record.uploadMbps)},Ping_ms,${String.format(Locale.ROOT, "%.2f", record.pingAvgMs)},Jitter_ms,${String.format(Locale.ROOT, "%.2f", record.jitterMs)}\n")
        sb.append("Phase,Temps_ecoule_ms,Debit_Mbps\n")
        record.samples.forEach { s ->
            sb.append("${s.direction.name},${s.elapsedMs},${String.format(Locale.ROOT, "%.3f", s.mbps)}\n")
        }
        return sb.toString()
    }

    fun exportJson(records: List<SpeedTestRecord>): String {
        val root = JSONObject().apply {
            put("generatedAt", SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.US).format(Date()))
            put("count", records.size)
            val arr = JSONArray()
            records.forEach { r ->
                arr.put(JSONObject().apply {
                    put("id", r.id)
                    put("timestampMs", r.timestampMs)
                    put("targetLabel", r.targetLabel)
                    put("pingHost", r.pingHost)
                    put("connectionType", r.connectionType)
                    put("deviceIp", r.deviceIp)
                    put("pingAvgMs", r.pingAvgMs)
                    put("pingMinMs", r.pingMinMs)
                    put("pingMaxMs", r.pingMaxMs)
                    put("jitterMs", r.jitterMs)
                    put("packetLossPct", r.packetLossPct)
                    put("downloadMbps", r.downloadMbps)
                    put("uploadMbps", r.uploadMbps)
                    put("peakDownloadMbps", r.peakDownloadMbps)
                    put("peakUploadMbps", r.peakUploadMbps)
                    put("bytesDownloaded", r.bytesDownloaded)
                    put("bytesUploaded", r.bytesUploaded)
                    put("durationMs", r.durationMs)
                    put("note", r.note)
                    val curve = JSONArray()
                    r.samples.forEach { s ->
                        curve.put(JSONObject().apply {
                            put("elapsedMs", s.elapsedMs)
                            put("direction", s.direction.name)
                            put("mbps", s.mbps)
                        })
                    }
                    put("throughputCurve", curve)
                })
            }
            put("records", arr)
        }
        return root.toString(2)
    }
}

object SpeedTestEngine {
    private val pingTimeRegex = Regex("""time[=<]\s*([0-9]+(?:[.,][0-9]+)?)\s*ms""", RegexOption.IGNORE_CASE)
    private const val PING_PROBES = 16
    private const val DOWNLOAD_DURATION_MS = 7_000L
    private const val UPLOAD_DURATION_MS = 5_500L
    private const val SAMPLE_INTERVAL_MS = 220L

    fun normalizeHttpUrl(raw: String): String {
        val t = raw.trim()
        if (t.isEmpty()) return ""
        if (t.startsWith("http://", ignoreCase = true) || t.startsWith("https://", ignoreCase = true)) {
            return t
        }
        val hostPart = t.substringBefore('/').substringBefore(':').lowercase(Locale.ROOT)
        val isPrivateOrLocal = hostPart == "localhost" ||
            hostPart.endsWith(".local") ||
            hostPart.startsWith("192.168.") ||
            hostPart.startsWith("10.") ||
            hostPart.startsWith("127.") ||
            Regex("""^172\.(1[6-9]|2[0-9]|3[0-1])\.""").containsMatchIn(hostPart)
        return if (isPrivateOrLocal) "http://$t" else "https://$t"
    }

    private fun isFastComSpec(text: String): Boolean {
        val lower = text.trim().lowercase(Locale.ROOT)
            .removePrefix("https://").removePrefix("http://").substringBefore('/')
        return lower == "fast.com" || lower == "www.fast.com"
    }

    private fun resolveFastComDownloadUrl(): String {
        return runCatching {
            val apiUrl = "https://api.fast.com/netflix/speedtest/v2?https=true&token=YXNkZmFzZGxmbnNkYWZoYXNkZmhrYWxm&urlCount=3"
            val conn = (URL(apiUrl).openConnection() as HttpURLConnection).apply {
                connectTimeout = 4000
                readTimeout = 4000
                setRequestProperty("User-Agent", "AfroWebServ-SpeedDiag/1.0")
            }
            if (conn.responseCode in 200..299) {
                val jsonStr = conn.inputStream.bufferedReader().use { it.readText() }
                conn.disconnect()
                val root = JSONObject(jsonStr)
                val targets = root.optJSONArray("targets")
                val first = targets?.optJSONObject(0)?.optString("url", "").orEmpty()
                if (first.startsWith("http")) first else ""
            } else {
                conn.disconnect()
                ""
            }
        }.getOrDefault("").ifBlank { "https://speed.cloudflare.com/__down?bytes=15000000" }
    }

    fun runSpeedTestFlow(
        targetLabel: String,
        pingHost: String,
        pingPort: Int,
        downloadUrl: String,
        uploadUrl: String,
        connectionType: String,
        deviceIp: String,
        includeThroughput: Boolean = true
    ): Flow<SpeedTestProgress> = channelFlow {
        withContext(Dispatchers.IO) {
            val testStartMs = System.currentTimeMillis()
            val cleanHost = pingHost.trim()
                .removePrefix("https://")
                .removePrefix("http://")
                .substringBefore('/')
                .substringBefore(':')
            if (cleanHost.isEmpty()) {
                trySend(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.ERROR,
                        progressFraction = 0f,
                        errorMessage = "Aucune adresse hôte spécifiée pour la sonde de latence."
                    )
                )
                return@withContext
            }

            // 1. LATENCY & JITTER PROBE BURST
            val probeResults = mutableListOf<Double?>()
            val validRtts = mutableListOf<Double>()

            for (idx in 1..PING_PROBES) {
                if (!currentCoroutineContext().isActive) return@withContext
                val rtt = probeLatencyMs(cleanHost, pingPort)
                probeResults.add(rtt)
                if (rtt != null) validRtts.add(rtt)

                val avg = validRtts.takeIf { it.isNotEmpty() }?.average()
                val min = validRtts.minOrNull()
                val max = validRtts.maxOrNull()
                val jitter = computeRfcJitter(validRtts)
                val lossPct = ((probeResults.size - validRtts.size).toDouble() / probeResults.size) * 100.0

                val overallFrac = if (includeThroughput) {
                    (idx.toFloat() / PING_PROBES) * 0.25f
                } else {
                    idx.toFloat() / PING_PROBES
                }
                trySend(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.LATENCY,
                        progressFraction = overallFrac,
                        pingAvgMs = avg,
                        pingMinMs = min,
                        pingMaxMs = max,
                        jitterMs = jitter,
                        packetLossPct = lossPct,
                        samples = emptyList(),
                        latencyProbesMs = probeResults.toList(),
                        statusDetail = "Sonde $idx/$PING_PROBES vers $cleanHost…"
                    )
                )
                if (idx < PING_PROBES) kotlinx.coroutines.delay(95L)
            }

            val finalPingAvg = validRtts.takeIf { it.isNotEmpty() }?.average() ?: 0.0
            val finalPingMin = validRtts.minOrNull() ?: 0.0
            val finalPingMax = validRtts.maxOrNull() ?: 0.0
            val finalJitter = computeRfcJitter(validRtts) ?: 0.0
            val finalLossPct = ((probeResults.size - validRtts.size).toDouble() / probeResults.size) * 100.0

            val recordedSamples = mutableListOf<ThroughputSample>()
            var totalDownloaded = 0L
            var totalUploaded = 0L
            var downloadMbps = 0.0
            var uploadMbps = 0.0
            var peakDownloadMbps = 0.0
            var peakUploadMbps = 0.0
            var note = ""

            val resolvedDownUrl = when {
                downloadUrl.isBlank() && isFastComSpec(cleanHost) -> resolveFastComDownloadUrl()
                isFastComSpec(downloadUrl) -> resolveFastComDownloadUrl()
                else -> normalizeHttpUrl(downloadUrl)
            }
            val resolvedUpUrl = when {
                uploadUrl.isBlank() && isFastComSpec(cleanHost) -> "https://speed.cloudflare.com/__up"
                isFastComSpec(uploadUrl) -> "https://speed.cloudflare.com/__up"
                else -> normalizeHttpUrl(uploadUrl)
            }
            val shouldMeasureThroughput = includeThroughput || resolvedDownUrl.isNotBlank() || resolvedUpUrl.isNotBlank()

            if (shouldMeasureThroughput && resolvedDownUrl.isNotBlank()) {
                // 2. DOWNLOAD THROUGHPUT MEASUREMENT
                val downResult = measureDownload(
                    urlStr = resolvedDownUrl,
                    onSample = { elapsedMs, instantMbps, sustainedMbps, totalBytes, frac ->
                        if (instantMbps > peakDownloadMbps) peakDownloadMbps = instantMbps
                        downloadMbps = sustainedMbps
                        val sample = ThroughputSample(elapsedMs, instantMbps, SpeedTestDirection.DOWNLOAD)
                        recordedSamples.add(sample)
                        trySend(
                            SpeedTestProgress(
                                phase = SpeedTestPhase.DOWNLOAD,
                                progressFraction = 0.25f + frac * 0.40f,
                                currentMbps = instantMbps,
                                pingAvgMs = finalPingAvg,
                                pingMinMs = finalPingMin,
                                pingMaxMs = finalPingMax,
                                jitterMs = finalJitter,
                                packetLossPct = finalLossPct,
                                downloadMbps = sustainedMbps,
                                peakDownloadMbps = peakDownloadMbps,
                                bytesTransferred = totalBytes,
                                samples = recordedSamples.toList(),
                                latencyProbesMs = probeResults.toList(),
                                statusDetail = "Réception flux HTTP (${formatMb(totalBytes)})…"
                            )
                        )
                    }
                )
                totalDownloaded = downResult.first
                downloadMbps = downResult.second
                if (downResult.third != null) {
                    note = downResult.third!!
                }
            }

            if (shouldMeasureThroughput && resolvedUpUrl.isNotBlank()) {
                // 3. UPLOAD THROUGHPUT MEASUREMENT
                val baseElapsed = (recordedSamples.lastOrNull()?.elapsedMs ?: 0L) + 250L
                val upResult = measureUpload(
                    urlStr = resolvedUpUrl,
                    onSample = { relMs, instantMbps, sustainedMbps, totalBytes, frac ->
                        if (instantMbps > peakUploadMbps) peakUploadMbps = instantMbps
                        uploadMbps = sustainedMbps
                        val sample = ThroughputSample(baseElapsed + relMs, instantMbps, SpeedTestDirection.UPLOAD)
                        recordedSamples.add(sample)
                        trySend(
                            SpeedTestProgress(
                                phase = SpeedTestPhase.UPLOAD,
                                progressFraction = 0.65f + frac * 0.35f,
                                currentMbps = instantMbps,
                                pingAvgMs = finalPingAvg,
                                pingMinMs = finalPingMin,
                                pingMaxMs = finalPingMax,
                                jitterMs = finalJitter,
                                packetLossPct = finalLossPct,
                                downloadMbps = downloadMbps,
                                uploadMbps = sustainedMbps,
                                peakDownloadMbps = peakDownloadMbps,
                                peakUploadMbps = peakUploadMbps,
                                bytesTransferred = totalDownloaded + totalBytes,
                                samples = recordedSamples.toList(),
                                latencyProbesMs = probeResults.toList(),
                                statusDetail = "Envoi flux HTTP (${formatMb(totalBytes)})…"
                            )
                        )
                    }
                )
                totalUploaded = upResult.first
                uploadMbps = upResult.second
                if (upResult.third != null) {
                    note = if (note.isBlank()) upResult.third!! else "$note · ${upResult.third!!}"
                }
            }

            val totalDurationMs = (System.currentTimeMillis() - testStartMs).coerceAtLeast(1L)
            val record = SpeedTestRecord(
                id = "st_${System.currentTimeMillis()}",
                timestampMs = testStartMs,
                targetLabel = targetLabel,
                pingHost = cleanHost,
                connectionType = connectionType,
                deviceIp = deviceIp,
                pingAvgMs = finalPingAvg,
                pingMinMs = finalPingMin,
                pingMaxMs = finalPingMax,
                jitterMs = finalJitter,
                packetLossPct = finalLossPct,
                downloadMbps = downloadMbps,
                uploadMbps = uploadMbps,
                peakDownloadMbps = peakDownloadMbps.coerceAtLeast(downloadMbps),
                peakUploadMbps = peakUploadMbps.coerceAtLeast(uploadMbps),
                bytesDownloaded = totalDownloaded,
                bytesUploaded = totalUploaded,
                durationMs = totalDurationMs,
                samples = recordedSamples.toList(),
                note = note.ifBlank {
                    if (!includeThroughput) "Diagnostic latence / jitter LAN seul" else ""
                }
            )

            trySend(
                SpeedTestProgress(
                    phase = SpeedTestPhase.COMPLETED,
                    progressFraction = 1f,
                    currentMbps = 0.0,
                    pingAvgMs = finalPingAvg,
                    pingMinMs = finalPingMin,
                    pingMaxMs = finalPingMax,
                    jitterMs = finalJitter,
                    packetLossPct = finalLossPct,
                    downloadMbps = downloadMbps,
                    uploadMbps = uploadMbps,
                    peakDownloadMbps = record.peakDownloadMbps,
                    peakUploadMbps = record.peakUploadMbps,
                    bytesTransferred = totalDownloaded + totalUploaded,
                    samples = recordedSamples.toList(),
                    latencyProbesMs = probeResults.toList(),
                    statusDetail = if (note.isNotBlank()) "Terminé · $note" else "Diagnostic terminé",
                    completedRecord = record
                )
            )
        }
    }

    /**
     * Benchmarks directly against a registered MikroTik router over RouterOS API / API-SSL:
     * 1) Latency & RFC 3550 jitter via RouterOS `/ping` (fallback to direct ICMP/TCP if target unreachable from router).
     * 2) Optional live throughput benchmark via RouterOS `/tool/bandwidth-test` (TCP/UDP, receive/transmit/both).
     * Never fabricates throughput values: reports real RouterOS traps/errors if BTest server is disabled.
     */
    fun runMikroTikBenchmarkFlow(
        site: MikhmonSite,
        btestTargetIp: String,
        protocol: String = "tcp",
        direction: String = "both",
        durationSec: Int = 8,
        btestUser: String = "",
        btestPass: String = "",
        includeThroughput: Boolean = true,
        connectionType: String,
        deviceIp: String
    ): Flow<SpeedTestProgress> = channelFlow {
        withContext(Dispatchers.IO) {
            val testStartMs = System.currentTimeMillis()
            val cleanRouterIp = site.ip.trim()
            val cleanPeerIp = btestTargetIp.trim().ifBlank { cleanRouterIp }

            if (cleanRouterIp.isBlank()) {
                trySend(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.ERROR,
                        progressFraction = 0f,
                        errorMessage = "Aucun routeur MikroTik valide sélectionné."
                    )
                )
                return@withContext
            }

            trySend(
                SpeedTestProgress(
                    phase = SpeedTestPhase.LATENCY,
                    progressFraction = 0.04f,
                    statusDetail = "Connexion API RouterOS (${site.name} · $cleanRouterIp:${site.port})…"
                )
            )

            val client = RouterOsApiClient.forSite(site, timeoutMs = 4500)
            val loggedIn = client.connectAndLogin(site.user, site.pass)
            if (!loggedIn) {
                client.close()
                trySend(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.ERROR,
                        progressFraction = 0f,
                        errorMessage = "Connexion API MikroTik refusée sur $cleanRouterIp:${site.port}. Vérifiez identifiants/TLS."
                    )
                )
                return@withContext
            }

            try {
                val identity = runCatching { client.getSystemIdentity() }.getOrDefault(site.name)
                val probeTarget = if (cleanPeerIp != cleanRouterIp) cleanPeerIp else cleanRouterIp
                val probeResults = mutableListOf<Double?>()
                val validRtts = mutableListOf<Double>()

                // 1) Latency & jitter burst directly via RouterOS /ping (in 2 bursts of 4 = 8 probes)
                for (burst in 1..2) {
                    if (!currentCoroutineContext().isActive) return@withContext
                    val rosPings = client.runRouterPing(probeTarget, count = 4)
                    if (rosPings.isNotEmpty()) {
                        rosPings.forEach { sample ->
                            probeResults.add(sample.timeMs)
                            if (sample.timeMs != null) validRtts.add(sample.timeMs)
                        }
                    } else {
                        // Direct mobile fallback if router /ping returned empty
                        repeat(4) {
                            val rtt = probeLatencyMs(cleanRouterIp, site.port)
                            probeResults.add(rtt)
                            if (rtt != null) validRtts.add(rtt)
                        }
                    }
                    val avg = validRtts.takeIf { it.isNotEmpty() }?.average()
                    val jitter = computeRfcJitter(validRtts)
                    val loss = if (probeResults.isEmpty()) 0.0
                    else ((probeResults.size - validRtts.size).toDouble() / probeResults.size) * 100.0
                    trySend(
                        SpeedTestProgress(
                            phase = SpeedTestPhase.LATENCY,
                            progressFraction = if (includeThroughput) burst * 0.12f else burst * 0.5f,
                            pingAvgMs = avg,
                            pingMinMs = validRtts.minOrNull(),
                            pingMaxMs = validRtts.maxOrNull(),
                            jitterMs = jitter,
                            packetLossPct = loss,
                            latencyProbesMs = probeResults.toList(),
                            statusDetail = "Ping RouterOS ($identity) ${probeResults.size}/8 vers $probeTarget…"
                        )
                    )
                }

                val finalPingAvg = validRtts.takeIf { it.isNotEmpty() }?.average() ?: 0.0
                val finalPingMin = validRtts.minOrNull() ?: 0.0
                val finalPingMax = validRtts.maxOrNull() ?: 0.0
                val finalJitter = computeRfcJitter(validRtts) ?: 0.0
                val finalLossPct = if (probeResults.isEmpty()) 0.0
                else ((probeResults.size - validRtts.size).toDouble() / probeResults.size) * 100.0

                val recordedSamples = mutableListOf<ThroughputSample>()
                var rxAvgMbps = 0.0
                var txAvgMbps = 0.0
                var peakRxMbps = 0.0
                var peakTxMbps = 0.0
                var lostPkts = 0L
                var note = ""

                // 2) Live RouterOS /tool/bandwidth-test stream
                if (includeThroughput) {
                    val safeDir = direction.lowercase(Locale.ROOT)
                    val clampedDur = durationSec.coerceIn(3, 20)
                    val totalDurMs = clampedDur * 1000L

                    trySend(
                        SpeedTestProgress(
                            phase = if (safeDir == "transmit") SpeedTestPhase.UPLOAD else SpeedTestPhase.DOWNLOAD,
                            progressFraction = 0.28f,
                            pingAvgMs = finalPingAvg,
                            pingMinMs = finalPingMin,
                            pingMaxMs = finalPingMax,
                            jitterMs = finalJitter,
                            packetLossPct = finalLossPct,
                            latencyProbesMs = probeResults.toList(),
                            statusDetail = "Bandwidth-Test ${protocol.uppercase(Locale.ROOT)} ($safeDir) $identity → $cleanPeerIp…"
                        )
                    )

                    val flowContext = currentCoroutineContext()
                    val (okBtest, errMsg) = client.streamBandwidthTest(
                        targetAddress = cleanPeerIp,
                        direction = safeDir,
                        protocol = protocol,
                        durationSec = clampedDur,
                        remoteUser = btestUser,
                        remotePassword = btestPass,
                        isActiveCheck = { flowContext.isActive },
                        onSample = { s ->
                            val rxCur = s.rxCurrentBps / 1_000_000.0
                            val txCur = s.txCurrentBps / 1_000_000.0
                            val rxAvg = s.rxTotalAvgBps / 1_000_000.0
                            val txAvg = s.txTotalAvgBps / 1_000_000.0
                            if (rxCur > peakRxMbps) peakRxMbps = rxCur
                            if (txCur > peakTxMbps) peakTxMbps = txCur
                            if (rxAvg > 0.0) rxAvgMbps = rxAvg else if (rxCur > 0.0) rxAvgMbps = rxCur
                            if (txAvg > 0.0) txAvgMbps = txAvg else if (txCur > 0.0) txAvgMbps = txCur
                            if (s.lostPackets > lostPkts) lostPkts = s.lostPackets

                            if (safeDir != "transmit" && (rxCur > 0.0 || s.rxCurrentBps == 0.0 && rxAvg > 0.0)) {
                                recordedSamples.add(ThroughputSample(s.elapsedMs, rxCur, SpeedTestDirection.DOWNLOAD))
                            }
                            if (safeDir != "receive" && (txCur > 0.0 || s.txCurrentBps == 0.0 && txAvg > 0.0)) {
                                recordedSamples.add(ThroughputSample(s.elapsedMs, txCur, SpeedTestDirection.UPLOAD))
                            }

                            val frac = (s.elapsedMs.toFloat() / totalDurMs).coerceIn(0f, 1f)
                            val phase = if (safeDir == "transmit") SpeedTestPhase.UPLOAD else SpeedTestPhase.DOWNLOAD
                            val gauge = if (safeDir == "transmit") txCur else if (rxCur > 0.0) rxCur else txCur
                            trySend(
                                SpeedTestProgress(
                                    phase = phase,
                                    progressFraction = 0.25f + frac * 0.72f,
                                    currentMbps = gauge,
                                    pingAvgMs = finalPingAvg,
                                    pingMinMs = finalPingMin,
                                    pingMaxMs = finalPingMax,
                                    jitterMs = finalJitter,
                                    packetLossPct = finalLossPct,
                                    downloadMbps = rxAvgMbps,
                                    uploadMbps = txAvgMbps,
                                    peakDownloadMbps = peakRxMbps,
                                    peakUploadMbps = peakTxMbps,
                                    samples = recordedSamples.toList(),
                                    latencyProbesMs = probeResults.toList(),
                                    statusDetail = String.format(
                                        Locale.ROOT,
                                        "BTest %s %s · Rx %.1f / Tx %.1f Mbps%s",
                                        protocol.uppercase(Locale.ROOT),
                                        s.status.ifBlank { "en cours" },
                                        rxCur,
                                        txCur,
                                        if (lostPkts > 0) " · pertes $lostPkts" else ""
                                    )
                                )
                            )
                        }
                    )

                    if (!okBtest) {
                        note = "BTest: ${errMsg ?: "non disponible"} (activez /tool bandwidth-server set enabled=yes sur la cible)"
                    } else if (lostPkts > 0) {
                        note = "Paquets UDP perdus (BTest): $lostPkts"
                    } else {
                        note = "RouterOS BTest ${protocol.uppercase(Locale.ROOT)} ($safeDir) via $identity"
                    }
                } else {
                    note = "Ping & Jitter RouterOS ($identity) seul"
                }

                val totalDurationMs = (System.currentTimeMillis() - testStartMs).coerceAtLeast(1L)
                val estDownBytes = ((rxAvgMbps * 1_000_000.0 / 8.0) * durationSec).toLong().coerceAtLeast(0L)
                val estUpBytes = ((txAvgMbps * 1_000_000.0 / 8.0) * durationSec).toLong().coerceAtLeast(0L)
                val record = SpeedTestRecord(
                    id = "st_mt_${System.currentTimeMillis()}",
                    timestampMs = testStartMs,
                    targetLabel = "MikroTik $identity → $cleanPeerIp",
                    pingHost = probeTarget,
                    connectionType = "$connectionType (RouterOS API)",
                    deviceIp = deviceIp,
                    pingAvgMs = finalPingAvg,
                    pingMinMs = finalPingMin,
                    pingMaxMs = finalPingMax,
                    jitterMs = finalJitter,
                    packetLossPct = finalLossPct,
                    downloadMbps = rxAvgMbps,
                    uploadMbps = txAvgMbps,
                    peakDownloadMbps = peakRxMbps.coerceAtLeast(rxAvgMbps),
                    peakUploadMbps = peakTxMbps.coerceAtLeast(txAvgMbps),
                    bytesDownloaded = if (includeThroughput) estDownBytes else 0L,
                    bytesUploaded = if (includeThroughput) estUpBytes else 0L,
                    durationMs = totalDurationMs,
                    samples = recordedSamples.toList(),
                    note = note
                )

                trySend(
                    SpeedTestProgress(
                        phase = SpeedTestPhase.COMPLETED,
                        progressFraction = 1f,
                        currentMbps = 0.0,
                        pingAvgMs = finalPingAvg,
                        pingMinMs = finalPingMin,
                        pingMaxMs = finalPingMax,
                        jitterMs = finalJitter,
                        packetLossPct = finalLossPct,
                        downloadMbps = rxAvgMbps,
                        uploadMbps = txAvgMbps,
                        peakDownloadMbps = record.peakDownloadMbps,
                        peakUploadMbps = record.peakUploadMbps,
                        bytesTransferred = record.bytesDownloaded + record.bytesUploaded,
                        samples = recordedSamples.toList(),
                        latencyProbesMs = probeResults.toList(),
                        statusDetail = "Terminé · $note",
                        completedRecord = record
                    )
                )
            } finally {
                client.close()
            }
        }
    }

    private fun openFollowingRedirects(urlStr: String, method: String): HttpURLConnection {
        var current = normalizeHttpUrl(urlStr)
        repeat(4) {
            val conn = (URL(current).openConnection() as HttpURLConnection).apply {
                requestMethod = method
                connectTimeout = 5500
                readTimeout = 6500
                useCaches = false
                instanceFollowRedirects = false
                setRequestProperty("Cache-Control", "no-store, no-cache")
                setRequestProperty("User-Agent", "AfroWebServ-SpeedDiag/1.0")
            }
            val code = conn.responseCode
            if (code in setOf(301, 302, 303, 307, 308)) {
                val loc = conn.getHeaderField("Location").orEmpty()
                conn.disconnect()
                if (loc.isBlank()) throw IllegalStateException("Redirection HTTP $code vide")
                current = URL(URL(current), loc).toString()
            } else {
                return conn
            }
        }
        return (URL(current).openConnection() as HttpURLConnection)
    }

    private suspend fun measureDownload(
        urlStr: String,
        onSample: (elapsedMs: Long, instantMbps: Double, sustainedMbps: Double, totalBytes: Long, fraction: Float) -> Unit
    ): Triple<Long, Double, String?> {
        var totalBytes = 0L
        var errorNote: String? = null
        val startNs = System.nanoTime()
        var lastWindowNs = startNs
        var windowBytes = 0L
        var warmupBytes = 0L
        var warmupNs = 0L
        var warmupCaptured = false

        try {
            val conn = openFollowingRedirects(urlStr, "GET")
            val code = conn.responseCode
            if (code !in 200..299) {
                conn.disconnect()
                return Triple(0L, 0.0, "Téléchargement HTTP $code")
            }

            val buf = ByteArray(32 * 1024)
            conn.inputStream.use { input ->
                while (currentCoroutineContext().isActive) {
                    val nowNs = System.nanoTime()
                    val elapsedMs = (nowNs - startNs) / 1_000_000L
                    if (elapsedMs >= DOWNLOAD_DURATION_MS) break

                    val read = input.read(buf)
                    if (read <= 0) break
                    totalBytes += read
                    windowBytes += read

                    if (!warmupCaptured && elapsedMs >= 450L) {
                        warmupBytes = totalBytes
                        warmupNs = nowNs
                        warmupCaptured = true
                    }

                    val windowMs = (nowNs - lastWindowNs) / 1_000_000L
                    if (windowMs >= SAMPLE_INTERVAL_MS) {
                        val instantMbps = bytesToMbps(windowBytes, nowNs - lastWindowNs)
                        val sustainedMbps = if (warmupCaptured && (nowNs - warmupNs) > 300_000_000L) {
                            bytesToMbps(totalBytes - warmupBytes, nowNs - warmupNs)
                        } else {
                            bytesToMbps(totalBytes, nowNs - startNs)
                        }
                        val frac = (elapsedMs.toFloat() / DOWNLOAD_DURATION_MS).coerceIn(0f, 1f)
                        onSample(elapsedMs, instantMbps, sustainedMbps, totalBytes, frac)
                        lastWindowNs = nowNs
                        windowBytes = 0L
                    }
                }
            }
            conn.disconnect()
        } catch (e: Exception) {
            errorNote = "Téléchargement (${e.javaClass.simpleName}: ${e.message?.take(40) ?: ""})"
        }

        val endNs = System.nanoTime()
        val finalSustained = if (totalBytes <= 0L) {
            0.0
        } else if (warmupCaptured && (endNs - warmupNs) > 300_000_000L && totalBytes > warmupBytes) {
            bytesToMbps(totalBytes - warmupBytes, endNs - warmupNs)
        } else {
            bytesToMbps(totalBytes, (endNs - startNs).coerceAtLeast(1_000_000L))
        }
        if (errorNote == null && totalBytes in 1L..99_999L) {
            errorNote = "Réponse courte (${totalBytes / 1024} Ko) : utilisez un flux/fichier binaire >= 5 Mo"
        }
        return Triple(totalBytes, finalSustained, errorNote)
    }

    private suspend fun measureUpload(
        urlStr: String,
        onSample: (elapsedMs: Long, instantMbps: Double, sustainedMbps: Double, totalBytes: Long, fraction: Float) -> Unit
    ): Triple<Long, Double, String?> {
        val startNs = System.nanoTime()
        var totalBytes = 0L
        var errorNote: String? = null
        val payloadChunk = ByteArray(16 * 1024).also { SecureRandom().nextBytes(it) }
        val burstBytes = 1_500_000 // 1.5 MB per POST burst to avoid buffering bias

        try {
            val normalizedUrl = normalizeHttpUrl(urlStr)
            var lastWindowNs = System.nanoTime()
            var windowBytes = 0L

            while (currentCoroutineContext().isActive) {
                val loopElapsedMs = (System.nanoTime() - startNs) / 1_000_000L
                if (loopElapsedMs >= UPLOAD_DURATION_MS) break

                val conn = (URL(normalizedUrl).openConnection() as HttpURLConnection).apply {
                    requestMethod = "POST"
                    doOutput = true
                    connectTimeout = 5500
                    readTimeout = 6500
                    useCaches = false
                    setFixedLengthStreamingMode(burstBytes)
                    setRequestProperty("Content-Type", "application/octet-stream")
                    setRequestProperty("Cache-Control", "no-store")
                    setRequestProperty("User-Agent", "AfroWebServ-SpeedDiag/1.0")
                }

                var sentThisBurst = 0
                conn.outputStream.use { out ->
                    while (sentThisBurst < burstBytes && currentCoroutineContext().isActive) {
                        val toWrite = minOf(payloadChunk.size, burstBytes - sentThisBurst)
                        out.write(payloadChunk, 0, toWrite)
                        sentThisBurst += toWrite
                        totalBytes += toWrite
                        windowBytes += toWrite

                        val nowNs = System.nanoTime()
                        val elapsedMs = (nowNs - startNs) / 1_000_000L
                        val windowMs = (nowNs - lastWindowNs) / 1_000_000L
                        if (windowMs >= SAMPLE_INTERVAL_MS) {
                            val instantMbps = bytesToMbps(windowBytes, nowNs - lastWindowNs)
                            val sustainedMbps = bytesToMbps(totalBytes, (nowNs - startNs).coerceAtLeast(1_000_000L))
                            val frac = (elapsedMs.toFloat() / UPLOAD_DURATION_MS).coerceIn(0f, 1f)
                            onSample(elapsedMs, instantMbps, sustainedMbps, totalBytes, frac)
                            lastWindowNs = nowNs
                            windowBytes = 0L
                        }
                        if (elapsedMs >= UPLOAD_DURATION_MS) break
                    }
                    runCatching { out.flush() }
                }

                val respCode = runCatching { conn.responseCode }.getOrDefault(0)
                conn.disconnect()
                if (respCode in 400..599) {
                    errorNote = "Upload refusé par le serveur (HTTP $respCode)"
                    totalBytes = 0L
                    break
                }
            }
        } catch (e: Exception) {
            errorNote = "Upload (${e.javaClass.simpleName})"
        }

        val endNs = System.nanoTime()
        val sustainedUp = if (totalBytes > 0L) {
            bytesToMbps(totalBytes, (endNs - startNs).coerceAtLeast(1_000_000L))
        } else 0.0
        return Triple(totalBytes, sustainedUp, errorNote)
    }

    private fun probeLatencyMs(host: String, preferredPort: Int): Double? {
        val icmp = runIcmpPing(host)
        if (icmp != null) return icmp

        val candidatePorts = listOf(preferredPort, 443, 80, 53, 8291, 8728).distinct().take(3)
        for (port in candidatePorts) {
            val tcp = runTcpConnect(host, port)
            if (tcp != null) return tcp
        }
        return null
    }

    private fun runIcmpPing(host: String): Double? {
        if (!NetsUtil.isSafeHostOrIp(host)) return null
        return try {
            val startNs = System.nanoTime()
            val proc = ProcessBuilder("/system/bin/ping", "-c", "1", "-W", "1", host)
                .redirectErrorStream(true)
                .start()
            val output = BufferedReader(InputStreamReader(proc.inputStream)).use { it.readText() }
            val exitCode = proc.waitFor()
            if (exitCode == 0) {
                val parsed = pingTimeRegex.find(output)?.groupValues?.getOrNull(1)?.replace(",", ".")?.toDoubleOrNull()
                parsed ?: ((System.nanoTime() - startNs) / 1_000_000.0)
            } else null
        } catch (_: Exception) {
            null
        }
    }

    private fun runTcpConnect(host: String, port: Int): Double? {
        return try {
            Socket().use { s ->
                val startNs = System.nanoTime()
                s.connect(InetSocketAddress(host, port), 850)
                (System.nanoTime() - startNs) / 1_000_000.0
            }
        } catch (_: Exception) {
            null
        }
    }

    /**
     * RFC 3550 smoothed jitter estimator over consecutive RTT samples.
     */
    fun computeRfcJitter(rtts: List<Double>): Double? {
        if (rtts.size < 2) return null
        var jitter = abs(rtts[1] - rtts[0])
        for (i in 2 until rtts.size) {
            val diff = abs(rtts[i] - rtts[i - 1])
            jitter += (diff - jitter) / 4.0
        }
        return jitter
    }

    private fun bytesToMbps(bytes: Long, elapsedNs: Long): Double {
        if (bytes <= 0L || elapsedNs <= 0L) return 0.0
        val seconds = elapsedNs / 1_000_000_000.0
        return (bytes * 8.0) / seconds / 1_000_000.0
    }

    private fun formatMb(bytes: Long): String {
        val mb = bytes / (1024.0 * 1024.0)
        return String.format(Locale.ROOT, "%.1f Mo", mb)
    }
}
