package com.aesoltec.afrowebserv.data.security.assessment

import android.content.Context
import com.aesoltec.afrowebserv.data.storage.KeystoreSecretCipher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.net.HttpURLConnection
import java.net.URL

data class RemoteWorkerConfig(
    val gatewayUrl: String = "",
    val encryptedBearerToken: String = "",
    val workerProfile: String = "PASSIVE_BASELINE",
    val lastSyncMessage: String = ""
)

data class RemoteJobSubmissionResult(
    val accepted: Boolean,
    val jobId: String = "",
    val message: String,
    val importedFindings: List<ImportedSarifFinding> = emptyList()
)

/**
 * Connecteur client léger vers une passerelle de workers d'audit isolés (Architecture 4.1).
 * N'embarque aucun binaire offensif dans l'APK : soumet un job HTTPS signé par jeton
 * chiffré localement et importe les résultats normalisés SARIF 2.1.0.
 */
class RemoteAuditJobClient(context: Context) {

    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun loadConfig(): RemoteWorkerConfig = RemoteWorkerConfig(
        gatewayUrl = prefs.getString(KEY_GATEWAY_URL, "").orEmpty(),
        encryptedBearerToken = prefs.getString(KEY_TOKEN_ENC, "").orEmpty(),
        workerProfile = prefs.getString(KEY_PROFILE, "PASSIVE_BASELINE").orEmpty(),
        lastSyncMessage = prefs.getString(KEY_LAST_MSG, "").orEmpty()
    )

    fun saveConfig(gatewayUrl: String, plainToken: String?, workerProfile: String): Boolean {
        val cleanUrl = gatewayUrl.trim()
        val editor = prefs.edit()
            .putString(KEY_GATEWAY_URL, cleanUrl)
            .putString(KEY_PROFILE, workerProfile)
        if (plainToken != null) {
            if (plainToken.isBlank()) {
                editor.remove(KEY_TOKEN_ENC)
            } else {
                val enc = runCatching { KeystoreSecretCipher.encrypt(plainToken.trim()) }.getOrNull() ?: return false
                editor.putString(KEY_TOKEN_ENC, enc)
            }
        }
        editor.apply()
        return true
    }

    suspend fun testGatewayHealth(): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val cfg = loadConfig()
        val base = cfg.gatewayUrl.trim().trimEnd('/')
        if (!base.startsWith("https://", ignoreCase = true)) {
            return@withContext false to "La passerelle distante doit utiliser HTTPS (Section 4.1)."
        }
        var conn: HttpURLConnection? = null
        try {
            conn = (URL("$base/health").openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 4000
                readTimeout = 4000
                val token = decryptToken(cfg.encryptedBearerToken)
                if (token.isNotBlank()) setRequestProperty("Authorization", "Bearer $token")
            }
            val code = conn.responseCode
            val msg = "Passerelle HTTPS $code"
            prefs.edit().putString(KEY_LAST_MSG, msg).apply()
            (code in 200..299) to msg
        } catch (e: Exception) {
            false to "Passerelle injoignable : ${e.message}"
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    suspend fun submitAuditJob(
        target: String,
        scope: AuditScopePolicy?,
        explicitAuthorizationConfirmed: Boolean
    ): RemoteJobSubmissionResult = withContext(Dispatchers.IO) {
        val validation = ScopePolicyValidator.validateTarget(
            rawTarget = target,
            scope = scope,
            explicitAuthorizationConfirmed = explicitAuthorizationConfirmed,
            resolveDns = true
        )
        if (!validation.allowed) {
            return@withContext RemoteJobSubmissionResult(
                accepted = false,
                message = validation.rejectionReason ?: "Cible rejetée par le validateur de périmètre."
            )
        }
        val cfg = loadConfig()
        val base = cfg.gatewayUrl.trim().trimEnd('/')
        if (!base.startsWith("https://", ignoreCase = true)) {
            return@withContext RemoteJobSubmissionResult(
                accepted = false,
                message = "Configurez d'abord l'URL HTTPS de votre passerelle de workers isolés."
            )
        }
        val token = decryptToken(cfg.encryptedBearerToken)
        if (token.isBlank()) {
            return@withContext RemoteJobSubmissionResult(
                accepted = false,
                message = "Jeton d'authentification Bearer requis pour soumettre un job."
            )
        }

        var conn: HttpURLConnection? = null
        try {
            val payload = JSONObject().apply {
                put("target", validation.normalizedTarget)
                put("profile", cfg.workerProfile)
                put("scopeName", scope?.name.orEmpty())
                put("organization", scope?.organization.orEmpty())
                put("approver", scope?.approverName.orEmpty())
                put("matchedRule", validation.matchedRule)
            }.toString()

            conn = (URL("$base/api/v1/jobs").openConnection() as HttpURLConnection).apply {
                requestMethod = "POST"
                doOutput = true
                connectTimeout = 5000
                readTimeout = 8000
                setRequestProperty("Content-Type", "application/json")
                setRequestProperty("Authorization", "Bearer $token")
            }
            conn.outputStream.use { it.write(payload.toByteArray(Charsets.UTF_8)) }
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()
                ?.use { it.readText() }
                .orEmpty()
            if (code !in 200..299) {
                return@withContext RemoteJobSubmissionResult(
                    accepted = false,
                    message = "Passerelle a répondu HTTP $code"
                )
            }
            val parsed = runCatching { JSONObject(body) }.getOrNull()
            val jobId = parsed?.optString("jobId", "").orEmpty()
            val sarifFindings = if (parsed?.has("runs") == true) {
                runCatching { SarifAndReportExporter.parseSarif210(body) }.getOrDefault(emptyList())
            } else emptyList()
            RemoteJobSubmissionResult(
                accepted = true,
                jobId = jobId.ifBlank { "JOB-OK" },
                message = "Job accepté par le worker isolé (${sarifFindings.size} constat(s) SARIF).",
                importedFindings = sarifFindings
            )
        } catch (e: Exception) {
            RemoteJobSubmissionResult(false, message = "Erreur soumission job : ${e.message}")
        } finally {
            runCatching { conn?.disconnect() }
        }
    }

    private fun decryptToken(enc: String): String {
        if (enc.isBlank()) return ""
        return runCatching { KeystoreSecretCipher.decrypt(enc) }.getOrNull().orEmpty()
    }

    companion object {
        private const val PREFS_NAME = "afrowebserv_remote_worker_prefs"
        private const val KEY_GATEWAY_URL = "gateway_url"
        private const val KEY_TOKEN_ENC = "token_enc"
        private const val KEY_PROFILE = "worker_profile"
        private const val KEY_LAST_MSG = "last_msg"
    }
}
