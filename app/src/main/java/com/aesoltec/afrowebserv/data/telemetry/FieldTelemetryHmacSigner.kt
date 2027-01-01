package com.aesoltec.afrowebserv.data.telemetry

import java.net.URI
import java.security.MessageDigest
import java.util.Locale
import javax.crypto.Mac
import javax.crypto.spec.SecretKeySpec

/**
 * Signatures HMAC-SHA256 et validation stricte d'URL HTTPS pour la synchronisation
 * de télémétrie terrain (`INNOV-14`). Classe pure Kotlin testable sur JVM.
 */
object FieldTelemetryHmacSigner {

    const val HEADER_TIMESTAMP = "X-AfroWebServ-Timestamp"
    const val HEADER_SIGNATURE = "X-AfroWebServ-Signature"
    const val HEADER_IDEMPOTENCY = "X-AfroWebServ-Idempotency-Key"
    const val SIGNATURE_PREFIX = "sha256="

    fun signPayload(
        secret: String,
        timestampEpochSec: Long,
        bodyUtf8: String
    ): String {
        val canonical = "$timestampEpochSec.$bodyUtf8"
        val mac = Mac.getInstance("HmacSHA256")
        mac.init(SecretKeySpec(secret.toByteArray(Charsets.UTF_8), "HmacSHA256"))
        val digest = mac.doFinal(canonical.toByteArray(Charsets.UTF_8))
        return SIGNATURE_PREFIX + digest.toHexLower()
    }

    fun verifySignature(
        secret: String,
        timestampEpochSec: Long,
        bodyUtf8: String,
        providedHeader: String
    ): Boolean {
        if (secret.isBlank() || providedHeader.isBlank()) return false
        val expected = signPayload(secret, timestampEpochSec, bodyUtf8)
        return MessageDigest.isEqual(
            expected.toByteArray(Charsets.UTF_8),
            providedHeader.trim().toByteArray(Charsets.UTF_8)
        )
    }

    fun buildIdempotencyKey(recordIds: List<Long>, timestampEpochSec: Long): String {
        val raw = "${recordIds.sorted().joinToString(",")}:$timestampEpochSec"
        val digest = MessageDigest.getInstance("SHA-256").digest(raw.toByteArray(Charsets.UTF_8))
        return digest.copyOf(12).toHexLower()
    }

    /**
     * Seuls HTTP 200 et 201 confirment la réception côté serveur NOC avant passage en SYNCED.
     */
    fun isConfirmedSuccessStatus(httpCode: Int): Boolean =
        httpCode == 200 || httpCode == 201

    /**
     * Indique si l'échec HTTP justifie un nouvel essai automatique WorkManager (backoff).
     */
    fun isRetryableStatus(httpCode: Int): Boolean =
        httpCode == 408 || httpCode == 429 || httpCode in 500..599

    /**
     * Valide strictement l'URL de destination Webhook :
     * - Schéma `https://` obligatoire
     * - Aucun identifiant intégré (`user:pass@host`)
     * - Blocage systématique des adresses loopback / métadonnées / non-routables (`127.*`, `169.254.*`, `0.0.0.0`, `::1`, `localhost`)
     * - Blocage des réseaux privés RFC1918 sauf opt-in explicite VPN/NOC interne (`allowPrivateHost = true`)
     *
     * Retourne `null` si valide, sinon un message d'erreur explicite en français.
     */
    fun validateHttpsWebhookUrl(
        rawUrl: String,
        allowPrivateHost: Boolean = false
    ): String? {
        val trimmed = rawUrl.trim()
        if (trimmed.isEmpty()) return "Veuillez saisir une URL HTTPS de destination."
        val uri = runCatching { URI(trimmed) }.getOrNull()
            ?: return "URL Webhook invalide."
        if (!uri.scheme.equals("https", ignoreCase = true)) {
            return "Seul le protocole chiffré HTTPS (https://) est autorisé."
        }
        if (!uri.userInfo.isNullOrBlank()) {
            return "Les identifiants intégrés dans l'URL sont interdits."
        }
        val host = uri.host?.lowercase(Locale.ROOT)?.trim('[', ']').orEmpty()
        if (host.isBlank()) return "Nom d'hôte manquant dans l'URL."

        if (isAlwaysBlockedHost(host)) {
            return "Hôte local ou métadonnées interdit ($host)."
        }
        if (!allowPrivateHost && isPrivateIpv4Literal(host)) {
            return "IP privée détectée ($host). Activez l'option « IP privée / VPN NOC » si vous ciblez un serveur interne."
        }
        return null
    }

    private fun isAlwaysBlockedHost(host: String): Boolean {
        if (host == "localhost" || host.endsWith(".localhost") || host == "::1" || host == "0.0.0.0") {
            return true
        }
        val ipv4 = parseIpv4(host) ?: return false
        return ipv4[0] == 127 ||
            ipv4[0] == 0 ||
            (ipv4[0] == 169 && ipv4[1] == 254)
    }

    private fun isPrivateIpv4Literal(host: String): Boolean {
        val ipv4 = parseIpv4(host) ?: return false
        return ipv4[0] == 10 ||
            (ipv4[0] == 172 && ipv4[1] in 16..31) ||
            (ipv4[0] == 192 && ipv4[1] == 168) ||
            (ipv4[0] == 100 && ipv4[1] in 64..127)
    }

    private fun parseIpv4(host: String): IntArray? {
        val parts = host.split(".")
        if (parts.size != 4) return null
        val out = IntArray(4)
        for (i in 0..3) {
            val v = parts[i].toIntOrNull() ?: return null
            if (v !in 0..255) return null
            out[i] = v
        }
        return out
    }

    private fun ByteArray.toHexLower(): String {
        val chars = "0123456789abcdef"
        val out = CharArray(size * 2)
        for (i in indices) {
            val v = this[i].toInt() and 0xFF
            out[i * 2] = chars[v ushr 4]
            out[i * 2 + 1] = chars[v and 0x0F]
        }
        return String(out)
    }
}
