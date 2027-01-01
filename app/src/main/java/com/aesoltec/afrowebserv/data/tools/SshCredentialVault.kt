package com.aesoltec.afrowebserv.data.tools

import android.content.Context
import com.aesoltec.afrowebserv.data.security.KeystorePrefsCrypto
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update

data class SshConnectionConfig(
    val host: String = "",
    val port: Int = 22,
    val username: String = "root",
    val privateKeyPem: String = "",
    val passphrase: String = "",
    val expectedHostFingerprintSha256: String = ""
) {
    val isConfigured: Boolean
        get() = host.isNotBlank() && port in 1..65535 && username.isNotBlank() && privateKeyPem.isNotBlank()
}

/**
 * Coffre local pour le profil SSH distant :
 * la clé privée PEM et la phrase secrète sont systématiquement chiffrées via Android Keystore (AES-256-GCM).
 */
class SshCredentialVault(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): SshConnectionConfig {
        val host = prefs.getString(KEY_HOST, "").orEmpty()
        val port = prefs.getInt(KEY_PORT, 22)
        val username = prefs.getString(KEY_USER, "root").orEmpty()
        val encKey = prefs.getString(KEY_PRIV_KEY_ENC, "").orEmpty()
        val encPass = prefs.getString(KEY_PASSPHRASE_ENC, "").orEmpty()
        val fingerprint = prefs.getString(KEY_HOST_FINGERPRINT, "").orEmpty()

        val plainKey = if (encKey.isNotBlank()) KeystorePrefsCrypto.decrypt(encKey).orEmpty() else ""
        val plainPass = if (encPass.isNotBlank()) KeystorePrefsCrypto.decrypt(encPass).orEmpty() else ""

        return SshConnectionConfig(
            host = host,
            port = port,
            username = username,
            privateKeyPem = plainKey,
            passphrase = plainPass,
            expectedHostFingerprintSha256 = fingerprint
        )
    }

    fun save(config: SshConnectionConfig) {
        val newHost = config.host.trim()
        val newPort = config.port.coerceIn(1, 65535)
        val oldHost = prefs.getString(KEY_HOST, "").orEmpty().trim()
        val oldPort = prefs.getInt(KEY_PORT, 22)
        val oldFingerprint = prefs.getString(KEY_HOST_FINGERPRINT, "").orEmpty().trim()
        val requestedFingerprint = config.expectedHostFingerprintSha256.trim()

        val effectiveFingerprint = if (
            (newHost != oldHost || newPort != oldPort) &&
            requestedFingerprint == oldFingerprint
        ) {
            ""
        } else {
            requestedFingerprint
        }

        val encKey = if (config.privateKeyPem.isNotBlank()) {
            KeystorePrefsCrypto.encrypt(config.privateKeyPem.trim())
        } else ""
        val encPass = if (config.passphrase.isNotBlank()) {
            KeystorePrefsCrypto.encrypt(config.passphrase)
        } else ""

        prefs.edit()
            .putString(KEY_HOST, newHost)
            .putInt(KEY_PORT, newPort)
            .putString(KEY_USER, config.username.trim())
            .putString(KEY_PRIV_KEY_ENC, encKey)
            .putString(KEY_PASSPHRASE_ENC, encPass)
            .putString(KEY_HOST_FINGERPRINT, effectiveFingerprint)
            .apply()
        _configVersionFlow.update { it + 1L }
    }

    fun updatePinnedFingerprint(host: String, port: Int, fingerprintSha256: String) {
        prefs.edit()
            .putString(KEY_HOST, host.trim())
            .putInt(KEY_PORT, port.coerceIn(1, 65535))
            .putString(KEY_HOST_FINGERPRINT, fingerprintSha256.trim())
            .apply()
        _configVersionFlow.update { it + 1L }
    }

    fun clear() {
        prefs.edit().clear().apply()
        _configVersionFlow.update { it + 1L }
    }

    companion object {
        private const val PREFS_NAME = "afrowebserv_ssh_vault_v1"
        private const val KEY_HOST = "ssh_host"
        private const val KEY_PORT = "ssh_port"
        private const val KEY_USER = "ssh_user"
        private const val KEY_PRIV_KEY_ENC = "ssh_private_key_enc"
        private const val KEY_PASSPHRASE_ENC = "ssh_passphrase_enc"
        private const val KEY_HOST_FINGERPRINT = "ssh_host_fingerprint"

        private val _configVersionFlow = MutableStateFlow(0L)
        val configVersionFlow: StateFlow<Long> = _configVersionFlow.asStateFlow()
    }
}
