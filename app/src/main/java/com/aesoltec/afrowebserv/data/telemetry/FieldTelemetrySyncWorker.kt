package com.aesoltec.afrowebserv.data.telemetry

import android.content.Context
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.URL
import java.util.concurrent.TimeUnit
import javax.net.ssl.HttpsURLConnection

sealed class WebhookSyncOutcome {
    data class Success(val syncedCount: Int, val httpCode: Int) : WebhookSyncOutcome()
    data class NothingPending(val message: String = "Aucune mesure en attente de synchronisation.") : WebhookSyncOutcome()
    data class Failure(val message: String, val httpCode: Int? = null, val retryable: Boolean = false) : WebhookSyncOutcome()
}

/**
 * Worker arrière-plan WorkManager pour pousser les lots `PENDING` de `FieldLogDatabase`
 * vers un endpoint HTTPS NOC/central signé en HMAC-SHA256 (`INNOV-14`).
 * Ne marque les mesures `SYNCED` qu'après réponse HTTP `200` ou `201` confirmée.
 */
class FieldTelemetrySyncWorker(
    appContext: Context,
    workerParams: WorkerParameters
) : CoroutineWorker(appContext, workerParams) {

    override suspend fun doWork(): Result {
        return when (val outcome = syncPendingNow(applicationContext)) {
            is WebhookSyncOutcome.Success,
            is WebhookSyncOutcome.NothingPending -> Result.success()
            is WebhookSyncOutcome.Failure -> if (outcome.retryable) Result.retry() else Result.failure()
        }
    }

    companion object {
        private const val UNIQUE_IMMEDIATE_WORK = "afro_field_webhook_sync_now"
        private const val UNIQUE_PERIODIC_WORK = "afro_field_webhook_sync_periodic"

        fun enqueueImmediateSync(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = OneTimeWorkRequestBuilder<FieldTelemetrySyncWorker>()
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 30, TimeUnit.SECONDS)
                .build()
            WorkManager.getInstance(context.applicationContext)
                .enqueueUniqueWork(UNIQUE_IMMEDIATE_WORK, ExistingWorkPolicy.REPLACE, req)
        }

        fun schedulePeriodicSync(context: Context, enabled: Boolean) {
            val wm = WorkManager.getInstance(context.applicationContext)
            if (!enabled) {
                wm.cancelUniqueWork(UNIQUE_PERIODIC_WORK)
                return
            }
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()
            val req = PeriodicWorkRequestBuilder<FieldTelemetrySyncWorker>(30, TimeUnit.MINUTES)
                .setConstraints(constraints)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.MINUTES)
                .build()
            wm.enqueueUniquePeriodicWork(
                UNIQUE_PERIODIC_WORK,
                ExistingPeriodicWorkPolicy.UPDATE,
                req
            )
        }

        suspend fun syncPendingNow(context: Context): WebhookSyncOutcome = withContext(Dispatchers.IO) {
            val config = FieldWebhookConfigStore.load(context)
            if (!config.isConfigured) {
                val msg = "Webhook HTTPS non configuré (URL et secret HMAC requis)."
                return@withContext WebhookSyncOutcome.Failure(msg, retryable = false)
            }

            val urlError = FieldTelemetryHmacSigner.validateHttpsWebhookUrl(
                rawUrl = config.url,
                allowPrivateHost = config.allowPrivateHost
            )
            if (urlError != null) {
                FieldWebhookConfigStore.recordSyncResult(context, 0, urlError)
                return@withContext WebhookSyncOutcome.Failure(urlError, retryable = false)
            }

            val repo = FieldLogRepository.getInstance(context)
            val pendingBatch = repo.getPendingMetricsSnapshot(limit = 200)
            if (pendingBatch.isEmpty()) {
                return@withContext WebhookSyncOutcome.NothingPending()
            }

            val payloadJson = repo.buildOfflineSyncBundleJson(pendingBatch)
            val bodyBytes = payloadJson.toByteArray(Charsets.UTF_8)
            val timestampSec = System.currentTimeMillis() / 1000L
            val signature = FieldTelemetryHmacSigner.signPayload(config.hmacSecret, timestampSec, payloadJson)
            val idempotencyKey = FieldTelemetryHmacSigner.buildIdempotencyKey(
                recordIds = pendingBatch.map { it.id },
                timestampEpochSec = timestampSec
            )

            var conn: HttpsURLConnection? = null
            try {
                conn = (URL(config.url).openConnection() as? HttpsURLConnection)
                    ?: return@withContext WebhookSyncOutcome.Failure(
                        "La connexion doit utiliser HTTPS.",
                        retryable = false
                    )
                conn.requestMethod = "POST"
                conn.connectTimeout = 10_000
                conn.readTimeout = 15_000
                conn.doOutput = true
                // Prevent forwarding signed HMAC headers/Bearer tokens to an unintended redirect target
                conn.instanceFollowRedirects = false
                conn.setRequestProperty("Content-Type", "application/json; charset=utf-8")
                conn.setRequestProperty("Accept", "application/json")
                conn.setRequestProperty(FieldTelemetryHmacSigner.HEADER_TIMESTAMP, timestampSec.toString())
                conn.setRequestProperty(FieldTelemetryHmacSigner.HEADER_SIGNATURE, signature)
                conn.setRequestProperty(FieldTelemetryHmacSigner.HEADER_IDEMPOTENCY, idempotencyKey)
                if (config.bearerToken.isNotBlank()) {
                    conn.setRequestProperty("Authorization", "Bearer ${config.bearerToken}")
                }
                conn.setFixedLengthStreamingMode(bodyBytes.size)
                conn.outputStream.use { it.write(bodyBytes) }

                val code = conn.responseCode
                // Drain stream quietly to free socket resources without leaking server internals
                runCatching {
                    val stream = if (code in 200..299) conn.inputStream else conn.errorStream
                    stream?.use { it.readBytes() }
                }

                if (FieldTelemetryHmacSigner.isConfirmedSuccessStatus(code)) {
                    repo.markBatchSynced(pendingBatch.map { it.id })
                    FieldWebhookConfigStore.recordSyncResult(context, pendingBatch.size, "")
                    WebhookSyncOutcome.Success(pendingBatch.size, code)
                } else {
                    val retryable = FieldTelemetryHmacSigner.isRetryableStatus(code)
                    val msg = "Serveur HTTPS a répondu HTTP $code. Les ${pendingBatch.size} mesure(s) restent PENDING."
                    FieldWebhookConfigStore.recordSyncResult(context, 0, msg)
                    WebhookSyncOutcome.Failure(msg, httpCode = code, retryable = retryable)
                }
            } catch (e: Exception) {
                val msg = "Envoi HTTPS impossible : ${e.message ?: "erreur réseau"}. Mesures conservées en PENDING."
                FieldWebhookConfigStore.recordSyncResult(context, 0, msg)
                WebhookSyncOutcome.Failure(msg, retryable = true)
            } finally {
                conn?.disconnect()
            }
        }
    }
}
