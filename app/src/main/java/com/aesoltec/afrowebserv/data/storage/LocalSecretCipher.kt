package com.aesoltec.afrowebserv.data.storage

import com.aesoltec.afrowebserv.data.security.KeystorePrefsCrypto
import java.security.MessageDigest

/**
 * Abstraction for encrypting sensitive fields stored in Room.
 * Uses AndroidKeyStore AES-256-GCM in production and allows deterministic testing on JVM.
 */
interface LocalSecretCipher {
    fun encrypt(plainText: String): String?
    fun decrypt(storedValue: String): String?
    fun isEncrypted(storedValue: String?): Boolean
}

object KeystoreSecretCipher : LocalSecretCipher {
    override fun encrypt(plainText: String): String? {
        return runCatching { KeystorePrefsCrypto.encrypt(plainText) }.getOrNull()
    }

    override fun decrypt(storedValue: String): String? {
        return KeystorePrefsCrypto.decrypt(storedValue)
    }

    override fun isEncrypted(storedValue: String?): Boolean {
        return KeystorePrefsCrypto.isEncryptedValue(storedValue)
    }
}

object StorageIntegrity {
    fun sha256Hex(input: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }
}
