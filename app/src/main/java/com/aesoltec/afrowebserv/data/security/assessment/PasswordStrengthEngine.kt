package com.aesoltec.afrowebserv.data.security.assessment

import java.security.SecureRandom
import kotlin.math.log2

enum class PasswordRating(val label: String, val level: Int) {
    VERY_WEAK("Très faible", 0),
    WEAK("Faible", 1),
    FAIR("Moyenne", 2),
    STRONG("Forte", 3),
    EXCELLENT("Excellente", 4)
}

data class PasswordAnalysisResult(
    val length: Int,
    val poolSize: Int,
    val entropyBits: Double,
    val score: Int, // 0..100
    val rating: PasswordRating,
    val estimatedCrackTime: String,
    val hasLower: Boolean,
    val hasUpper: Boolean,
    val hasDigits: Boolean,
    val hasSymbols: Boolean,
    val warnings: List<String>,
    val recommendations: List<String>
)

/**
 * Analyseur hors-ligne de robustesse des mots de passe (calcul d'entropie & détection de motifs faibles)
 * + générateur cryptographiquement sûr (SecureRandom).
 * Aucun envoi réseau, aucune attaque par dictionnaire ni force brute.
 */
object PasswordStrengthEngine {

    private val COMMON_WEAK_PASSWORDS = setOf(
        "admin", "password", "123456", "12345678", "123456789", "qwerty", "azerty",
        "ubnt", "mikrotik", "router", "root", "toor", "guest", "user", "test",
        "welcome", "letmein", "pass123", "admin123", "wifi1234", "default", "changeme",
        "000000", "111111", "1234", "12345", "cisco", "tplink", "dlink", "netgear"
    )

    private val KEYBOARD_WALKS = listOf("qwerty", "azerty", "asdf", "zxcv", "12345", "54321", "98765")
    private val REPEAT_REGEX = Regex("(.)\\1{2,}")
    private val rng = SecureRandom()

    private const val LOWER = "abcdefghijkmnopqrstuvwxyz"
    private const val UPPER = "ABCDEFGHJKLMNPQRSTUVWXYZ"
    private const val DIGITS = "23456789"
    private const val SYMBOLS = "!@#\$%&*_-+=?"

    fun analyze(password: String): PasswordAnalysisResult {
        if (password.isEmpty()) {
            return PasswordAnalysisResult(
                length = 0,
                poolSize = 0,
                entropyBits = 0.0,
                score = 0,
                rating = PasswordRating.VERY_WEAK,
                estimatedCrackTime = "Instantané",
                hasLower = false,
                hasUpper = false,
                hasDigits = false,
                hasSymbols = false,
                warnings = listOf("Saisissez un mot de passe ou une phrase secrète à évaluer."),
                recommendations = listOf("Utilisez au moins 12 caractères combinant plusieurs types.")
            )
        }

        val hasLower = password.any { it.isLowerCase() }
        val hasUpper = password.any { it.isUpperCase() }
        val hasDigits = password.any { it.isDigit() }
        val hasSymbols = password.any { !it.isLetterOrDigit() }

        var pool = 0
        if (hasLower) pool += 26
        if (hasUpper) pool += 26
        if (hasDigits) pool += 10
        if (hasSymbols) pool += 32
        if (pool == 0) pool = 1

        var entropy = password.length * log2(pool.toDouble())
        val warnings = mutableListOf<String>()
        val recommendations = mutableListOf<String>()
        val lower = password.lowercase()

        if (lower in COMMON_WEAK_PASSWORDS) {
            entropy = entropy.coerceAtMost(12.0)
            warnings += "Identifiant par défaut ou mot de passe très répandu détecté."
        } else {
            val matchedDefault = COMMON_WEAK_PASSWORDS.firstOrNull { it.length >= 5 && lower.contains(it) }
            if (matchedDefault != null) {
                entropy -= 18.0
                warnings += "Contient un motif courant ou par défaut (« $matchedDefault »)."
            }
        }

        if (REPEAT_REGEX.containsMatchIn(password)) {
            entropy -= 12.0
            warnings += "Contient des caractères répétés consécutivement."
        }

        if (KEYBOARD_WALKS.any { lower.contains(it) }) {
            entropy -= 14.0
            warnings += "Contient une suite clavier ou numérique prévisible."
        }

        if (hasSequentialRun(lower)) {
            entropy -= 10.0
            warnings += "Contient une séquence alphabétique ou numérique linéaire."
        }

        val uniqueRatio = password.toSet().size.toDouble() / password.length.toDouble()
        if (password.length >= 6 && uniqueRatio < 0.55) {
            entropy -= 10.0
            warnings += "Faible diversité de caractères uniques."
        }

        if (password.length < 8) {
            warnings += "Longueur insuffisante (< 8 caractères)."
            recommendations += "Allongez à 12 caractères minimum (16+ pour un accès admin)."
        } else if (password.length < 12) {
            recommendations += "Visez 12 à 16 caractères pour résister durablement aux attaques hors-ligne."
        }
        if (!hasUpper) recommendations += "Ajoutez des lettres majuscules."
        if (!hasLower) recommendations += "Ajoutez des lettres minuscules."
        if (!hasDigits) recommendations += "Ajoutez des chiffres."
        if (!hasSymbols) recommendations += "Ajoutez des symboles spéciaux (!@#\$%&*...)."

        val finalEntropy = entropy.coerceAtLeast(0.0)
        val score = ((finalEntropy / 90.0) * 100.0).toInt().coerceIn(0, 100)
        val rating = when {
            finalEntropy < 28.0 -> PasswordRating.VERY_WEAK
            finalEntropy < 42.0 -> PasswordRating.WEAK
            finalEntropy < 60.0 -> PasswordRating.FAIR
            finalEntropy < 80.0 -> PasswordRating.STRONG
            else -> PasswordRating.EXCELLENT
        }

        return PasswordAnalysisResult(
            length = password.length,
            poolSize = pool,
            entropyBits = finalEntropy,
            score = score,
            rating = rating,
            estimatedCrackTime = formatResistanceDuration(finalEntropy),
            hasLower = hasLower,
            hasUpper = hasUpper,
            hasDigits = hasDigits,
            hasSymbols = hasSymbols,
            warnings = warnings,
            recommendations = recommendations.ifEmpty {
                listOf("Bonne robustesse : évitez la réutilisation sur plusieurs routeurs ou services.")
            }
        )
    }

    fun generateStrongPassword(
        length: Int = 16,
        includeSymbols: Boolean = true
    ): String {
        val targetLen = length.coerceIn(10, 48)
        val alphabet = LOWER + UPPER + DIGITS + if (includeSymbols) SYMBOLS else ""
        val chars = mutableListOf<Char>()
        // Ensure at least one char per required category
        chars += LOWER[rng.nextInt(LOWER.length)]
        chars += UPPER[rng.nextInt(UPPER.length)]
        chars += DIGITS[rng.nextInt(DIGITS.length)]
        if (includeSymbols) chars += SYMBOLS[rng.nextInt(SYMBOLS.length)]
        while (chars.size < targetLen) {
            chars += alphabet[rng.nextInt(alphabet.length)]
        }
        // Fisher-Yates shuffle with SecureRandom
        for (i in chars.lastIndex downTo 1) {
            val j = rng.nextInt(i + 1)
            val tmp = chars[i]
            chars[i] = chars[j]
            chars[j] = tmp
        }
        return chars.joinToString("")
    }

    private fun hasSequentialRun(lower: String): Boolean {
        if (lower.length < 4) return false
        var ascRun = 1
        var descRun = 1
        for (i in 1 until lower.length) {
            val diff = lower[i] - lower[i - 1]
            if (diff == 1) {
                ascRun++
                descRun = 1
            } else if (diff == -1) {
                descRun++
                ascRun = 1
            } else {
                ascRun = 1
                descRun = 1
            }
            if (ascRun >= 4 || descRun >= 4) return true
        }
        return false
    }

    // Order-of-magnitude offline resistance estimate assuming 10^10 guesses/sec (modern GPU cluster)
    private fun formatResistanceDuration(entropyBits: Double): String {
        return when {
            entropyBits < 28 -> "Quelques secondes"
            entropyBits < 36 -> "Minutes à heures"
            entropyBits < 46 -> "Quelques jours"
            entropyBits < 56 -> "Mois à 1 an"
            entropyBits < 68 -> "Plusieurs années"
            entropyBits < 82 -> "Siècles"
            else -> "Millénaires+"
        }
    }
}
