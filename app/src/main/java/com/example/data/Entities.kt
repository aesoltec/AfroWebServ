package com.example.data

import androidx.room.Entity
import androidx.room.PrimaryKey
import org.json.JSONArray
import org.json.JSONObject
import java.security.SecureRandom
import java.util.Base64
import javax.crypto.Cipher
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.GCMParameterSpec
import javax.crypto.spec.PBEKeySpec
import javax.crypto.spec.SecretKeySpec

@Entity(tableName = "routers")
data class RouterEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val sessionName: String,
    val hotspotName: String,
    val host: String,
    val apiPort: Int = 8728,
    val username: String = "admin",
    val password: String = "",
    val dnsName: String = "wifi.zone",
    val currency: String = "FCFA",
    val routerOsVersion: String = "",
    val notes: String = "",
    val updatedAt: Long = System.currentTimeMillis(),
)

@Entity(tableName = "antennas")
data class AntennaEntity(
    @PrimaryKey(autoGenerate = true) val id: Long = 0,
    val name: String,
    val brand: String,
    val model: String = "",
    val ipAddress: String,
    val port: Int = 80,
    val useHttps: Boolean = false,
    val macAddress: String = "",
    val notes: String = "",
    val lastOnline: Boolean? = null,
    val lastLatencyMs: Int? = null,
    val lastCheckedAt: Long = 0L,
    val role: String = "CPE",
    val inventoryStatus: String = "En service",
    val signalDbm: Int? = null,
    val noiseFloorDbm: Int? = null,
    val ccqPercent: Int? = null,
    val frequencyMhz: Int? = null,
    val channelWidthMhz: Int? = null,
    val azimuthDeg: Float? = null,
    val tiltDeg: Float? = null,
    val siteLocation: String = "",
    val serialNumber: String = "",
)

data class HotspotPackage(
    val id: String,
    val label: String,
    val duration: String,
    val price: String,
)

data class PortalConfig(
    val templateId: String = "emerald_pro",
    val hotspotName: String = "AESOLTEC Wi-Fi Zone",
    val slogan: String = "Connexion rapide, stable et accessible 24h/24",
    val ownerName: String = "AESOLTEC AFRIQUE",
    val phone: String = "+226 54 94 78 78",
    val currency: String = "FCFA",
    val dnsName: String = "wifi.zone",
    val enableTicketMode: Boolean = true,
    val enableUserPassMode: Boolean = true,
    val enableQrMode: Boolean = true,
    val primaryColorHex: String = "#0A6844",
    val accentColorHex: String = "#D49B1A",
    val packages: List<HotspotPackage> = listOf(
        HotspotPackage("p1", "Pass Express", "1 Heure", "100 FCFA"),
        HotspotPackage("p2", "Pass Journée", "24 Heures", "300 FCFA"),
        HotspotPackage("p3", "Pass Semaine", "7 Jours", "1 500 FCFA"),
        HotspotPackage("p4", "Pass Mois", "30 Jours", "5 000 FCFA"),
    ),
)

data class ImportResult(
    val valid: List<RouterEntity>,
    val rejectedReasons: List<String>,
)

object RouterJsonCodec {
    private const val FORMAT_TAG = "afrowebserv-routers-v1"
    private const val MAX_BYTES = 1_048_576 // 1 Mo strict limit

    private val SAFE_HOST_REGEX = Regex("^[a-zA-Z0-9._\\-:\\[\\]]{3,100}$")
    private val FORBIDDEN_CHARS = Regex("[\\u0000-\\u001F\"';`\\\\]")

    fun exportRouters(routers: List<RouterEntity>): String {
        val root = JSONObject()
        root.put("format", FORMAT_TAG)
        root.put("exportedAt", System.currentTimeMillis())
        root.put("app", "AfroWebServ")
        val arr = JSONArray()
        for (r in routers) {
            arr.put(JSONObject().apply {
                put("sessionName", r.sessionName)
                put("hotspotName", r.hotspotName)
                put("host", r.host)
                put("apiPort", r.apiPort)
                put("username", r.username)
                put("password", r.password)
                put("dnsName", r.dnsName)
                put("currency", r.currency)
                put("notes", r.notes)
            })
        }
        root.put("routers", arr)
        return root.toString(2)
    }

    fun importRoutersStrict(rawJson: String): ImportResult {
        val bytes = rawJson.toByteArray(Charsets.UTF_8)
        if (bytes.size > MAX_BYTES) {
            return ImportResult(emptyList(), listOf("Fichier trop volumineux (> 1 Mo)."))
        }
        val root = try {
            JSONObject(rawJson)
        } catch (_: Exception) {
            return ImportResult(emptyList(), listOf("JSON invalide ou illisible."))
        }
        if (root.optString("format") != FORMAT_TAG) {
            return ImportResult(
                emptyList(),
                listOf("Format incompatible : seul le format AfroWebServ ($FORMAT_TAG) est accepté.")
            )
        }
        val arr = root.optJSONArray("routers")
            ?: return ImportResult(emptyList(), listOf("Liste 'routers' absente du fichier."))

        val valid = mutableListOf<RouterEntity>()
        val rejected = mutableListOf<String>()

        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i)
            if (obj == null) {
                rejected.add("Entrée #${i + 1} : objet invalide.")
                continue
            }
            val session = obj.optString("sessionName").trim()
            val hotspot = obj.optString("hotspotName").trim().ifEmpty { session }
            val host = obj.optString("host").trim()
            val apiPort = obj.optInt("apiPort", 8728)
            val user = obj.optString("username").trim()
            val pass = obj.optString("password", "")
            val dns = obj.optString("dnsName").trim().ifEmpty { "wifi.zone" }
            val currency = obj.optString("currency").trim().ifEmpty { "FCFA" }
            val notes = obj.optString("notes").trim()

            when {
                session.isEmpty() || session.length > 60 ->
                    rejected.add("Entrée #${i + 1} : nom de session manquant ou trop long.")
                FORBIDDEN_CHARS.containsMatchIn(session) ->
                    rejected.add("$session : caractères interdits dans le nom.")
                !SAFE_HOST_REGEX.matches(host) ->
                    rejected.add("$session : adresse IP/hôte invalide ($host).")
                apiPort !in 1..65535 ->
                    rejected.add("$session : port API invalide ($apiPort).")
                user.isEmpty() || FORBIDDEN_CHARS.containsMatchIn(user) ->
                    rejected.add("$session : utilisateur invalide.")
                pass.length > 128 || pass.contains('\u0000') ->
                    rejected.add("$session : mot de passe invalide.")
                else -> valid.add(
                    RouterEntity(
                        sessionName = session,
                        hotspotName = hotspot,
                        host = host,
                        apiPort = apiPort,
                        username = user,
                        password = pass,
                        dnsName = dns,
                        currency = currency,
                        notes = notes,
                    )
                )
            }
        }
        return ImportResult(valid, rejected)
    }
}

object BackupCrypto {
    private const val ENCRYPTED_TAG = "afrowebserv-enc-v1"
    private const val ITERATIONS = 100_000
    private const val KEY_BITS = 256

    fun encrypt(plainText: String, password: String): String {
        val random = SecureRandom()
        val salt = ByteArray(16).also { random.nextBytes(it) }
        val iv = ByteArray(12).also { random.nextBytes(it) }
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.ENCRYPT_MODE, key, GCMParameterSpec(128, iv))
        val cipherBytes = cipher.doFinal(plainText.toByteArray(Charsets.UTF_8))
        val enc = Base64.getEncoder()
        return JSONObject().apply {
            put("format", ENCRYPTED_TAG)
            put("salt", enc.encodeToString(salt))
            put("iv", enc.encodeToString(iv))
            put("data", enc.encodeToString(cipherBytes))
        }.toString(2)
    }

    fun isEncryptedBackup(raw: String): Boolean = runCatching {
        JSONObject(raw).optString("format") == ENCRYPTED_TAG
    }.getOrDefault(false)

    fun decrypt(rawJson: String, password: String): String {
        val obj = JSONObject(rawJson)
        val dec = Base64.getDecoder()
        val salt = dec.decode(obj.getString("salt"))
        val iv = dec.decode(obj.getString("iv"))
        val data = dec.decode(obj.getString("data"))
        val key = deriveKey(password, salt)
        val cipher = Cipher.getInstance("AES/GCM/NoPadding")
        cipher.init(Cipher.DECRYPT_MODE, key, GCMParameterSpec(128, iv))
        return String(cipher.doFinal(data), Charsets.UTF_8)
    }

    private fun deriveKey(password: String, salt: ByteArray): SecretKeySpec {
        val spec = PBEKeySpec(password.toCharArray(), salt, ITERATIONS, KEY_BITS)
        val factory = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256")
        return SecretKeySpec(factory.generateSecret(spec).encoded, "AES")
    }
}
