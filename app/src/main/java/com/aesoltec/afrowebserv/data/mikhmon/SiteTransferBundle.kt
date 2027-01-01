package com.aesoltec.afrowebserv.data.mikhmon

import android.content.Context
import android.content.Intent
import androidx.core.content.FileProvider
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.routeros.RouterTlsConfig
import com.aesoltec.afrowebserv.data.vault.VaultCrypto
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.longOrNull
import kotlinx.serialization.json.put
import java.io.File
import java.net.URLDecoder
import java.net.URLEncoder
import java.util.Locale

data class SiteTransferPayload(
    val id: String,
    val name: String,
    val ip: String,
    val port: Int = 8728,
    val user: String = "admin",
    val pass: String = "",
    val hotspotName: String = "AES WIFI ZONE",
    val dnsName: String = "wifi.zone",
    val currency: String = "FCFA",
    val useTls: Boolean = (port == 8729),
    val tlsPinSha256: String = "",
    val referenceAzimuthDeg: String = "",
    val vlans: String = "",
    val notes: String = "",
    val exportedAtMs: Long = System.currentTimeMillis()
) {
    val hasValidTlsPin: Boolean
        get() = SiteTransferBundle.isValidSha256Hex(tlsPinSha256)

    val sanitizedFileName: String
        get() = SiteTransferBundle.safeBundleFileName(name)
}

/**
 * Encrypted `.afrosite` bundle (PBKDF2 210k + AES-256-GCM via [VaultCrypto]) and
 * secret-free shareable `afrosite://v1?...` URI for offline technician handovers.
 */
object SiteTransferBundle {
    const val FILE_EXTENSION = ".afrosite"
    const val LINK_SCHEME_PREFIX = "afrosite://v1?"
    const val MIN_PASSPHRASE_LENGTH = 6
    const val MAX_BUNDLE_BYTES = 256 * 1024
    private const val FORMAT_VERSION = 1

    private val SHA256_HEX_REGEX = Regex("^[0-9a-f]{64}$")
    private val SAFE_NAME_REGEX = Regex("[^a-zA-Z0-9_-]+")

    fun isValidSha256Hex(raw: String): Boolean =
        SHA256_HEX_REGEX.matches(raw.trim().lowercase(Locale.ROOT))

    fun normalizePin(raw: String): String {
        val clean = raw.trim().replace(":", "").lowercase(Locale.ROOT)
        return if (SHA256_HEX_REGEX.matches(clean)) clean else ""
    }

    fun safeBundleFileName(siteName: String): String {
        val base = siteName.trim()
            .replace(SAFE_NAME_REGEX, "_")
            .trim('_')
            .take(40)
            .ifBlank { "site" }
        return "$base$FILE_EXTENSION"
    }

    fun fromSite(
        site: MikhmonSite,
        tlsPinSha256: String = "",
        referenceAzimuthDeg: String = "",
        vlans: String = "",
        notes: String = "",
        includePassword: Boolean = true
    ): SiteTransferPayload = SiteTransferPayload(
        id = site.id,
        name = site.name,
        ip = site.ip.trim(),
        port = site.port,
        user = site.user.trim(),
        pass = if (includePassword) site.pass else "",
        hotspotName = site.hotspotName,
        dnsName = site.dnsName,
        currency = site.currency,
        useTls = site.useTls || site.port == 8729,
        tlsPinSha256 = normalizePin(tlsPinSha256),
        referenceAzimuthDeg = referenceAzimuthDeg.trim().take(16),
        vlans = vlans.trim().take(120),
        notes = notes.trim().take(400)
    )

    private val jsonParser = Json { ignoreUnknownKeys = true }

    fun toJson(payload: SiteTransferPayload): String = buildJsonObject {
        put("format", "afrosite")
        put("v", FORMAT_VERSION)
        put("id", payload.id.take(80))
        put("name", payload.name.trim().take(80))
        put("ip", payload.ip.trim().take(128))
        put("port", payload.port.coerceIn(1, 65535))
        put("user", payload.user.trim().take(64))
        put("pass", payload.pass.take(256))
        put("hotspotName", payload.hotspotName.take(80))
        put("dnsName", payload.dnsName.take(120))
        put("currency", payload.currency.take(16))
        put("useTls", payload.useTls || payload.port == 8729)
        put("tlsPinSha256", normalizePin(payload.tlsPinSha256))
        put("referenceAzimuthDeg", payload.referenceAzimuthDeg.take(16))
        put("vlans", payload.vlans.take(120))
        put("notes", payload.notes.take(400))
        put("exportedAtMs", payload.exportedAtMs)
    }.toString()

    fun parseAndValidateJson(rawJson: String): Result<SiteTransferPayload> = runCatching {
        val obj = jsonParser.parseToJsonElement(rawJson).jsonObject
        val format = obj["format"]?.jsonPrimitive?.content ?: "afrosite"
        require(format == "afrosite") { "Format .afrosite invalide." }
        val version = obj["v"]?.jsonPrimitive?.intOrNull ?: 1
        require(version in 1..FORMAT_VERSION) { "Version .afrosite non prise en charge ($version)." }

        val name = obj["name"]?.jsonPrimitive?.content?.trim().orEmpty()
        require(name.isNotBlank()) { "Le nom du site est manquant dans le fichier." }

        val ip = obj["ip"]?.jsonPrimitive?.content?.trim().orEmpty()
        if (ip.isNotBlank()) {
            require(NetsUtil.isSafeHostOrIp(ip)) { "Adresse IP ou hôte invalide : $ip" }
        }

        val port = obj["port"]?.jsonPrimitive?.intOrNull ?: 8728
        require(port in 1..65535) { "Port invalide ($port)." }

        val rawPin = obj["tlsPinSha256"]?.jsonPrimitive?.content?.trim().orEmpty()
        val normalizedPin = if (rawPin.isBlank()) {
            ""
        } else {
            val clean = normalizePin(rawPin)
            require(clean.isNotEmpty()) { "Empreinte TLS SHA-256 invalide." }
            clean
        }

        val id = obj["id"]?.jsonPrimitive?.content?.trim().orEmpty().ifBlank {
            "afrosite_${System.currentTimeMillis()}"
        }

        SiteTransferPayload(
            id = id.take(80),
            name = name.take(80),
            ip = ip.take(128),
            port = port,
            user = obj["user"]?.jsonPrimitive?.content?.trim().orEmpty().take(64).ifBlank { "admin" },
            pass = obj["pass"]?.jsonPrimitive?.content.orEmpty().take(256),
            hotspotName = obj["hotspotName"]?.jsonPrimitive?.content.orEmpty().ifBlank { "AES WIFI ZONE" }.take(80),
            dnsName = obj["dnsName"]?.jsonPrimitive?.content.orEmpty().ifBlank { "wifi.zone" }.take(120),
            currency = obj["currency"]?.jsonPrimitive?.content.orEmpty().ifBlank { "FCFA" }.take(16),
            useTls = (obj["useTls"]?.jsonPrimitive?.booleanOrNull ?: (port == 8729)) || port == 8729,
            tlsPinSha256 = normalizedPin,
            referenceAzimuthDeg = obj["referenceAzimuthDeg"]?.jsonPrimitive?.content?.trim().orEmpty().take(16),
            vlans = obj["vlans"]?.jsonPrimitive?.content?.trim().orEmpty().take(120),
            notes = obj["notes"]?.jsonPrimitive?.content?.trim().orEmpty().take(400),
            exportedAtMs = obj["exportedAtMs"]?.jsonPrimitive?.longOrNull ?: System.currentTimeMillis()
        )
    }

    /**
     * Encrypts a [SiteTransferPayload] into an `.afrosite` binary bundle (PBKDF2 210k + AES-256-GCM).
     */
    fun sealBundle(payload: SiteTransferPayload, passphrase: String): Result<ByteArray> = runCatching {
        require(passphrase.length >= MIN_PASSPHRASE_LENGTH) {
            "La phrase secrète doit contenir au moins $MIN_PASSPHRASE_LENGTH caractères."
        }
        val plain = toJson(payload).toByteArray(Charsets.UTF_8)
        require(plain.size <= MAX_BUNDLE_BYTES) { "Fiche site trop volumineuse." }
        VaultCrypto.seal(plain, passphrase)
    }

    /**
     * Decrypts and validates an `.afrosite` binary bundle. Fails explicitly on tampering or wrong key.
     */
    fun openBundle(encryptedBytes: ByteArray, passphrase: String): Result<SiteTransferPayload> = runCatching {
        require(encryptedBytes.isNotEmpty()) { "Fichier .afrosite vide." }
        require(encryptedBytes.size <= MAX_BUNDLE_BYTES) { "Fichier .afrosite trop volumineux." }
        require(passphrase.isNotEmpty()) { "Veuillez saisir la phrase secrète." }
        require(VaultCrypto.isEncrypted(encryptedBytes)) {
            "Ce fichier n'est pas un bundle .afrosite chiffré valide."
        }
        val plain = try {
            VaultCrypto.open(encryptedBytes, passphrase)
        } catch (_: Exception) {
            throw IllegalArgumentException("Phrase secrète incorrecte ou fichier altéré.")
        }
        parseAndValidateJson(plain.toString(Charsets.UTF_8)).getOrThrow()
    }

    /**
     * Builds a secret-free shareable URI (`afrosite://v1?...`) suitable for SMS, text or QR printing.
     * Passwords are NEVER included in this representation.
     */
    fun toSecretFreeShareUri(payload: SiteTransferPayload): String {
        val params = linkedMapOf<String, String>()
        params["id"] = payload.id.take(80)
        params["name"] = payload.name.trim().take(80)
        params["ip"] = payload.ip.trim().take(128)
        params["port"] = payload.port.coerceIn(1, 65535).toString()
        params["user"] = payload.user.trim().take(64)
        params["tls"] = if (payload.useTls || payload.port == 8729) "1" else "0"
        val pin = normalizePin(payload.tlsPinSha256)
        if (pin.isNotEmpty()) params["pin"] = pin
        if (payload.hotspotName.isNotBlank()) params["hs"] = payload.hotspotName.take(80)
        if (payload.dnsName.isNotBlank()) params["dns"] = payload.dnsName.take(120)
        if (payload.currency.isNotBlank()) params["cur"] = payload.currency.take(16)
        if (payload.referenceAzimuthDeg.isNotBlank()) params["az"] = payload.referenceAzimuthDeg.take(16)
        if (payload.vlans.isNotBlank()) params["vlans"] = payload.vlans.take(120)
        if (payload.notes.isNotBlank()) params["notes"] = payload.notes.take(240)

        return LINK_SCHEME_PREFIX + params.entries.joinToString("&") { (k, v) ->
            "${enc(k)}=${enc(v)}"
        }
    }

    /**
     * Parses a secret-free `afrosite://v1?...` URI. Any `pass` parameter is explicitly discarded.
     */
    fun parseSecretFreeShareUri(rawUri: String): Result<SiteTransferPayload> = runCatching {
        val trimmed = rawUri.trim()
        require(trimmed.startsWith(LINK_SCHEME_PREFIX, ignoreCase = true)) {
            "Lien invalide : doit commencer par $LINK_SCHEME_PREFIX"
        }
        val query = trimmed.substring(LINK_SCHEME_PREFIX.length)
        val map = mutableMapOf<String, String>()
        if (query.isNotBlank()) {
            query.split("&").forEach { pair ->
                val idx = pair.indexOf('=')
                if (idx > 0) {
                    val key = dec(pair.substring(0, idx)).lowercase(Locale.ROOT)
                    if (key != "pass" && key != "password" && key != "secret") {
                        map[key] = dec(pair.substring(idx + 1))
                    }
                }
            }
        }
        val name = map["name"].orEmpty().trim()
        require(name.isNotBlank()) { "Le nom du site est manquant dans le lien." }
        val ip = map["ip"].orEmpty().trim()
        if (ip.isNotBlank()) {
            require(NetsUtil.isSafeHostOrIp(ip)) { "Adresse IP ou hôte invalide : $ip" }
        }
        val port = (map["port"] ?: "8728").toIntOrNull()
            ?: throw IllegalArgumentException("Port invalide dans le lien.")
        require(port in 1..65535) { "Port invalide ($port)." }

        val rawPin = map["pin"].orEmpty().trim()
        val pin = if (rawPin.isBlank()) {
            ""
        } else {
            val clean = normalizePin(rawPin)
            require(clean.isNotEmpty()) { "Empreinte TLS SHA-256 invalide dans le lien." }
            clean
        }

        SiteTransferPayload(
            id = map["id"].orEmpty().trim().ifBlank { "afrosite_${System.currentTimeMillis()}" }.take(80),
            name = name.take(80),
            ip = ip.take(128),
            port = port,
            user = map["user"].orEmpty().trim().ifBlank { "admin" }.take(64),
            pass = "",
            hotspotName = map["hs"].orEmpty().ifBlank { "AES WIFI ZONE" }.take(80),
            dnsName = map["dns"].orEmpty().ifBlank { "wifi.zone" }.take(120),
            currency = map["cur"].orEmpty().ifBlank { "FCFA" }.take(16),
            useTls = map["tls"] == "1" || port == 8729,
            tlsPinSha256 = pin,
            referenceAzimuthDeg = map["az"].orEmpty().trim().take(16),
            vlans = map["vlans"].orEmpty().trim().take(120),
            notes = map["notes"].orEmpty().trim().take(240)
        )
    }

    /**
     * Imports a validated payload into [MikhmonRepository] and optionally pre-pins its TLS SHA-256
     * fingerprint in [RouterTlsConfig]. Returns true if saving succeeded.
     */
    fun importIntoRepository(
        repository: MikhmonRepository,
        payload: SiteTransferPayload,
        overridePassword: String? = null,
        saveTlsPin: (host: String, port: Int, sha256: String) -> Unit = { h, p, fp ->
            RouterTlsConfig.saveFingerprint(h, p, fp)
        }
    ): Boolean {
        val existing = repository.getSites().firstOrNull { it.id == payload.id }
        val finalPassword = when {
            !overridePassword.isNullOrEmpty() -> overridePassword
            payload.pass.isNotEmpty() -> payload.pass
            existing != null -> existing.pass
            else -> ""
        }
        val site = MikhmonSite(
            id = payload.id,
            name = payload.name,
            ip = payload.ip,
            port = payload.port,
            user = payload.user,
            pass = finalPassword,
            hotspotName = payload.hotspotName,
            dnsName = payload.dnsName,
            currency = payload.currency,
            isDefaultPassword = finalPassword == "1234",
            useTls = payload.useTls || payload.port == 8729
        )
        val saved = repository.addOrUpdateSite(site)
        if (saved && payload.ip.isNotBlank() && payload.hasValidTlsPin) {
            saveTlsPin(payload.ip, payload.port, normalizePin(payload.tlsPinSha256))
        }
        return saved
    }

    /**
     * Writes an encrypted `.afrosite` bundle strictly inside `cacheDir/reports/` and returns a
     * FileProvider share intent.
     */
    fun buildShareBundleIntent(
        context: Context,
        siteName: String,
        encryptedBytes: ByteArray
    ): Result<Intent> = runCatching {
        val reportsDir = File(context.cacheDir, "reports").apply { mkdirs() }
        val target = File(reportsDir, safeBundleFileName(siteName))
        val baseCanonical = reportsDir.canonicalPath + File.separator
        require(target.canonicalPath.startsWith(baseCanonical)) { "Chemin de fichier non autorisé." }
        target.writeBytes(encryptedBytes)

        val uri = FileProvider.getUriForFile(
            context,
            "${context.packageName}.fileprovider",
            target
        )
        Intent(Intent.ACTION_SEND).apply {
            type = "application/octet-stream"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, "Fiche site chiffrée · $siteName")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
    }

    private fun enc(value: String): String = URLEncoder.encode(value, Charsets.UTF_8.name())
    private fun dec(value: String): String = URLDecoder.decode(value, Charsets.UTF_8.name())
}
