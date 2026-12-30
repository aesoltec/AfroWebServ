package com.aesoltec.afrowebserv.data.storage

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

object VaultEntryType {
    const val ROUTER_CREDENTIAL = "ROUTER_CREDENTIAL"
    const val AWS_ARCHIVE = "AWS_ARCHIVE"
    const val SNMP_SECRET = "SNMP_SECRET"
    const val WIFI_PSK = "WIFI_PSK"
    const val SSH_KEY = "SSH_KEY"
    const val GENERIC_SECRET = "GENERIC_SECRET"

    fun labelFor(type: String): String = when (type) {
        ROUTER_CREDENTIAL -> "Accès Routeur"
        AWS_ARCHIVE -> "Coffre .aws"
        SNMP_SECRET -> "Communauté SNMP"
        WIFI_PSK -> "Clé Wi-Fi / WPA"
        SSH_KEY -> "Clé / Accès SSH"
        else -> "Secret Technique"
    }
}

object VaultCipherScheme {
    const val KEYSTORE_AES256_GCM = "KEYSTORE_AES256_GCM"
    const val PBKDF2_AWS1_AES256_GCM = "PBKDF2_AWS1_AES256_GCM"
}

/**
 * Encrypted credential vault entry stored locally in Room.
 * [encryptedSecretPayload] strictly holds either a Keystore AES-256-GCM string ("ENC1:...")
 * or a Base64-encoded VaultCrypto AWS1 PBKDF2+AES-256-GCM blob ("AWS1B64:...").
 * [payloadSha256] stores a SHA-256 digest of the sealed payload for integrity verification.
 */
@Entity(
    tableName = "credential_vaults",
    indices = [
        Index(value = ["entryType"]),
        Index(value = ["siteId"]),
        Index(value = ["updatedAtMs"])
    ]
)
data class CredentialVaultEntity(
    @PrimaryKey
    val id: String,
    val title: String,
    val entryType: String = VaultEntryType.ROUTER_CREDENTIAL,
    val siteId: String? = null,
    val host: String = "",
    val username: String = "",
    val encryptedSecretPayload: String,
    val cipherScheme: String = VaultCipherScheme.KEYSTORE_AES256_GCM,
    val payloadSha256: String,
    val notes: String = "",
    val createdAtMs: Long = System.currentTimeMillis(),
    val updatedAtMs: Long = System.currentTimeMillis(),
    val lastAccessedAtMs: Long? = null
)
