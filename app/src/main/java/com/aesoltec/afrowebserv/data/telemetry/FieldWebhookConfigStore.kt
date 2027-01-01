package com.aesoltec.afrowebserv.data.telemetry

import android.content.Context
import com.aesoltec.afrowebserv.data.security.KeystorePrefsCrypto

data class FieldWebhookConfig(
    val url: String = "",
    val hmacSecret: String = "",
    val bearerToken: String = "",
    val autoSyncEnabled: Boolean = false,
    val allowPrivateHost: Boolean = false,
    val lastSyncAtMs: Long = 0L,
    val lastSyncCount: Int = 0,
    val lastSyncError: String = ""
) {
    val isConfigured: Boolean
        get() = url.isNotBlank() && hmacSecret.isNotBlank()
}

/**
 * Stockage chiffré (AndroidKeyStore AES-256-GCM via [KeystorePrefsCrypto])
 * de la configuration Webhook HTTPS & secret HMAC pour `FieldLogDatabase`.
 */
object FieldWebhookConfigStore {

    private const val PREFS = "afro_webhook_sync_prefs"
    private const val KEY_URL = "enc_webhook_url"
    private const val KEY_HMAC_SECRET = "enc_hmac_secret"
    private const val KEY_BEARER_TOKEN = "enc_bearer_token"
    private const val KEY_AUTO_SYNC = "auto_sync_enabled"
    private const val KEY_ALLOW_PRIVATE = "allow_private_host"
    private const val KEY_LAST_SYNC_AT = "last_sync_at_ms"
    private const val KEY_LAST_SYNC_COUNT = "last_sync_count"
    private const val KEY_LAST_SYNC_ERROR = "last_sync_error"

    fun load(context: Context): FieldWebhookConfig {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val rawUrl = prefs.getString(KEY_URL, null)
        val rawSecret = prefs.getString(KEY_HMAC_SECRET, null)
        val rawToken = prefs.getString(KEY_BEARER_TOKEN, null)
        return FieldWebhookConfig(
            url = rawUrl?.let { KeystorePrefsCrypto.decrypt(it) }.orEmpty(),
            hmacSecret = rawSecret?.let { KeystorePrefsCrypto.decrypt(it) }.orEmpty(),
            bearerToken = rawToken?.let { KeystorePrefsCrypto.decrypt(it) }.orEmpty(),
            autoSyncEnabled = prefs.getBoolean(KEY_AUTO_SYNC, false),
            allowPrivateHost = prefs.getBoolean(KEY_ALLOW_PRIVATE, false),
            lastSyncAtMs = prefs.getLong(KEY_LAST_SYNC_AT, 0L),
            lastSyncCount = prefs.getInt(KEY_LAST_SYNC_COUNT, 0),
            lastSyncError = prefs.getString(KEY_LAST_SYNC_ERROR, "").orEmpty()
        )
    }

    fun save(
        context: Context,
        url: String,
        hmacSecret: String,
        bearerToken: String,
        autoSyncEnabled: Boolean,
        allowPrivateHost: Boolean
    ) {
        val cleanUrl = url.trim()
        val cleanSecret = hmacSecret.trim()
        val cleanToken = bearerToken.trim()
        val editor = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
        if (cleanUrl.isNotEmpty()) {
            editor.putString(KEY_URL, KeystorePrefsCrypto.encrypt(cleanUrl))
        } else {
            editor.remove(KEY_URL)
        }
        if (cleanSecret.isNotEmpty()) {
            editor.putString(KEY_HMAC_SECRET, KeystorePrefsCrypto.encrypt(cleanSecret))
        } else {
            editor.remove(KEY_HMAC_SECRET)
        }
        if (cleanToken.isNotEmpty()) {
            editor.putString(KEY_BEARER_TOKEN, KeystorePrefsCrypto.encrypt(cleanToken))
        } else {
            editor.remove(KEY_BEARER_TOKEN)
        }
        editor.putBoolean(KEY_AUTO_SYNC, autoSyncEnabled)
        editor.putBoolean(KEY_ALLOW_PRIVATE, allowPrivateHost)
        editor.apply()
    }

    fun recordSyncResult(context: Context, syncedCount: Int, errorMessage: String) {
        val prefs = context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val editor = prefs.edit()
        if (errorMessage.isBlank()) {
            editor.putLong(KEY_LAST_SYNC_AT, System.currentTimeMillis())
            editor.putInt(KEY_LAST_SYNC_COUNT, syncedCount)
            editor.putString(KEY_LAST_SYNC_ERROR, "")
        } else {
            editor.putString(KEY_LAST_SYNC_ERROR, errorMessage.take(220))
        }
        editor.apply()
    }

    fun clear(context: Context) {
        context.applicationContext.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .clear()
            .apply()
    }
}
