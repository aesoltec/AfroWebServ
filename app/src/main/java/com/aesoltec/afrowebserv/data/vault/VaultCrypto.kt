package com.aesoltec.afrowebserv.data.vault

import java.io.ByteArrayOutputStream
import java.security.SecureRandom
import java.util.Arrays
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

/**
 * AES-256-GCM encryption with PBKDF2 key derivation.
 * Preserves 100% binary compatibility with AfroWebServ .aws vault format.
 * Magic header: 'A', 'W', 'S', '1'
 */
object VaultCrypto {
    private val MAGIC = byteArrayOf('A'.code.toByte(), 'W'.code.toByte(), 'S'.code.toByte(), '1'.code.toByte())

    fun isEncrypted(data: ByteArray): Boolean {
        return data.size > 48 && Arrays.equals(data.copyOf(4), MAGIC)
    }

    private fun getCipher(mode: Int, password: String, salt: ByteArray, iv: ByteArray): Cipher {
        val spec = PBEKeySpec(password.toCharArray(), salt, 210000, 256)
        val key = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec).encoded
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(mode, SecretKeySpec(key, "AES"), GCMParameterSpec(128, iv))
        return cipher
    }

    fun seal(plain: ByteArray, password: String): ByteArray {
        val salt = ByteArray(16)
        val iv = ByteArray(12)
        val random = SecureRandom()
        random.nextBytes(salt)
        random.nextBytes(iv)

        val out = ByteArrayOutputStream()
        out.write(MAGIC)
        out.write(salt)
        out.write(iv)
        out.write(getCipher(Cipher.ENCRYPT_MODE, password, salt, iv).doFinal(plain))
        return out.toByteArray()
    }

    fun open(data: ByteArray, password: String): ByteArray {
        require(isEncrypted(data)) { "Format de fichier non reconnu" }
        val salt = data.copyOfRange(4, 20)
        val iv = data.copyOfRange(20, 32)
        val cipher = getCipher(Cipher.DECRYPT_MODE, password, salt, iv)
        return cipher.doFinal(data, 32, data.size - 32)
    }
}
