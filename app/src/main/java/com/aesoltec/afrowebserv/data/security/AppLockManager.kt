package com.aesoltec.afrowebserv.data.security

import android.app.Activity
import android.content.Context
import android.hardware.biometrics.BiometricPrompt
import android.os.Build
import android.os.CancellationSignal
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Base64

object AppLockManager {
    private const val PREFS = "afrowebserv_applock"
    private const val KEY_ENABLED = "lock_enabled"
    private const val KEY_BIOMETRIC = "biometric_enabled"
    private const val KEY_PIN_HASH = "pin_hash"
    private const val KEY_PIN_SALT = "pin_salt"

    fun isLockEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)
    }

    fun isBiometricEnabled(context: Context): Boolean {
        return context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_BIOMETRIC, true)
    }

    fun hasPin(context: Context): Boolean {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        return !sp.getString(KEY_PIN_HASH, null).isNullOrBlank()
    }

    fun setPinAndEnable(context: Context, pin: String, enableBiometric: Boolean) {
        val salt = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val hash = hashPin(pin, salt)
        val saltB64 = Base64.getEncoder().encodeToString(salt)
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit()
            .putString(KEY_PIN_SALT, saltB64)
            .putString(KEY_PIN_HASH, hash)
            .putBoolean(KEY_ENABLED, true)
            .putBoolean(KEY_BIOMETRIC, enableBiometric)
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
            .apply()
    }

    fun verifyPin(context: Context, candidate: String): Boolean {
        val sp = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val storedHash = sp.getString(KEY_PIN_HASH, null) ?: return false
        val saltB64 = sp.getString(KEY_PIN_SALT, null) ?: return false
        val salt = runCatching { Base64.getDecoder().decode(saltB64) }.getOrNull() ?: return false
        return hashPin(candidate, salt) == storedHash
    }

    private fun hashPin(pin: String, salt: ByteArray): String {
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
