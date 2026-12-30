package com.aesoltec.afrowebserv.data.security

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec

object AppLockManager {
    private const val PREFS = "afrowebserv_applock"
    private const val KEY_ENABLED = "lock_enabled"
    private const val KEY_BIOMETRIC = "biometric_enabled"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_PIN_SALT = "pin_salt"
    private const val KEY_FAILED_ATTEMPTS = "pin_failed_attempts"
    private const val KEY_LOCKOUT_UNTIL = "pin_lockout_until"
    private const val KEY_LOCKOUT_ELAPSED_UNTIL = "pin_lockout_elapsed_until"
    private const val PBKDF2_PREFIX = "pbkdf2\$120000\$"
    private const val PBKDF2_ITERATIONS = 120_000
    private const val MAX_FREE_ATTEMPTS = 5

    fun isLockEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)
    }

    fun isBiometricEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_BIOMETRIC, true)
    }

    fun setPinAndEnable(context: Context, pin: String, enableBiometric: Boolean) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPinPbkdf2(pin, salt)
        val saltB64 = Base64.getEncoder().encodeToString(salt)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_PIN_SALT, saltB64)
            .putString(KEY_PIN_HASH, hash)
            .putBoolean(KEY_ENABLED, true)
            .putBoolean(KEY_BIOMETRIC, enableBiometric)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .putLong(KEY_LOCKOUT_ELAPSED_UNTIL, 0L)
            .apply()
    }

    fun setBiometricEnabled(context: Context, enabled: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_BIOMETRIC, enabled)
            .apply()
    }

    fun disableLock(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_ENABLED, false)
            .remove(KEY_PIN_HASH)
            .remove(KEY_PIN_SALT)
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .putLong(KEY_LOCKOUT_ELAPSED_UNTIL, 0L)
            .apply()
    }

    fun getRemainingLockoutSeconds(context: Context): Long {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val wallUntil = sp.getLong(KEY_LOCKOUT_UNTIL, 0L)
        val elapsedUntil = sp.getLong(KEY_LOCKOUT_ELAPSED_UNTIL, 0L)
        val remWall = (wallUntil - System.currentTimeMillis()).coerceAtLeast(0L)
        val nowElapsed = android.os.SystemClock.elapsedRealtime()
        val remElapsed = if (elapsedUntil > 0L && elapsedUntil >= nowElapsed) elapsedUntil - nowElapsed else 0L
        val remMs = maxOf(remWall, remElapsed)
        return if (remMs > 0L) (remMs + 999L) / 1000L else 0L
    }

    fun getFailedAttempts(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getInt(KEY_FAILED_ATTEMPTS, 0)

    fun resetFailedAttempts(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putInt(KEY_FAILED_ATTEMPTS, 0)
            .putLong(KEY_LOCKOUT_UNTIL, 0L)
            .putLong(KEY_LOCKOUT_ELAPSED_UNTIL, 0L)
            .apply()
    }

    fun verifyPin(context: Context, candidate: String): Boolean {
        if (getRemainingLockoutSeconds(context) > 0L) return false
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val storedHash = sp.getString(KEY_PIN_HASH, null) ?: return false
        val saltB64 = sp.getString(KEY_PIN_SALT, null) ?: return false
        val salt = runCatching { Base64.getDecoder().decode(saltB64) }.getOrNull() ?: return false

        val matched = if (storedHash.startsWith(PBKDF2_PREFIX)) {
            val expected = hashPinPbkdf2(candidate, salt)
            MessageDigest.isEqual(
                expected.toByteArray(Charsets.UTF_8),
                storedHash.toByteArray(Charsets.UTF_8)
            )
        } else {
            // Legacy SHA-256 hash: verify once and upgrade transparently to PBKDF2
            val legacy = hashPinLegacySha256(candidate, salt)
            val ok = MessageDigest.isEqual(
                legacy.toByteArray(Charsets.UTF_8),
                storedHash.toByteArray(Charsets.UTF_8)
            )
            if (ok) {
                sp.edit().putString(KEY_PIN_HASH, hashPinPbkdf2(candidate, salt)).apply()
            }
            ok
        }

        if (matched) {
            resetFailedAttempts(context)
        } else {
            val fails = sp.getInt(KEY_FAILED_ATTEMPTS, 0) + 1
            val lockDurationMs = if (fails >= MAX_FREE_ATTEMPTS) {
                val shift = (fails - MAX_FREE_ATTEMPTS).coerceAtMost(3)
                30_000L * (1L shl shift) // 30s, 60s, 120s, 240s
            } else {
                0L
            }
            sp.edit()
                .putInt(KEY_FAILED_ATTEMPTS, fails)
                .putLong(KEY_LOCKOUT_UNTIL, if (lockDurationMs > 0L) System.currentTimeMillis() + lockDurationMs else 0L)
                .putLong(KEY_LOCKOUT_ELAPSED_UNTIL, if (lockDurationMs > 0L) android.os.SystemClock.elapsedRealtime() + lockDurationMs else 0L)
                .apply()
        }
        return matched
    }

    private fun hashPinPbkdf2(pin: String, salt: ByteArray): String {
        val spec = PBEKeySpec(pin.toCharArray(), salt, PBKDF2_ITERATIONS, 256)
        val secret = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(spec)
        return PBKDF2_PREFIX + Base64.getEncoder().encodeToString(secret.encoded)
    }

    private fun hashPinLegacySha256(pin: String, salt: ByteArray): String {
        val md = MessageDigest.getInstance("SHA-256")
        md.update(salt)
        val digest = md.digest(pin.toByteArray(Charsets.UTF_8))
        return digest.joinToString("") { "%02x".format(it) }
    }

    fun showBiometricPrompt(
        activity: Activity,
        title: String = "Déverrouiller AfroWebServ",
        subtitle: String = "Utilisez votre empreinte digitale",
        onSuccess: () -> Unit,
        onError: (String) -> Unit
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.P) {
            onError("Biométrie non disponible sur cette version Android.")
            return
        }
        try {
            val cancel = CancellationSignal()
            val prompt = BiometricPrompt.Builder(activity)
                .setTitle(title)
                .setSubtitle(subtitle)
                .setNegativeButton("Code PIN", activity.mainExecutor) { _, _ ->
                    onError("Saisissez votre code PIN.")
                }
                .build()
            prompt.authenticate(
                cancel,
                activity.mainExecutor,
                object : BiometricPrompt.AuthenticationCallback() {
                    override fun onAuthenticationSucceeded(result: BiometricPrompt.AuthenticationResult?) {
                        onSuccess()
                    }
                    override fun onAuthenticationError(errorCode: Int, errString: CharSequence?) {
                        onError(errString?.toString() ?: "Authentification annulée")
                    }
                }
            )
        } catch (e: Exception) {
            onError(e.message ?: "Biométrie indisponible")
        }
    }
}
