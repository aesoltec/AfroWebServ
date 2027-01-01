package com.aesoltec.afrowebserv.data.routeros

import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.network.NetsUtil
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.X509TrustManager

data class ApiSslStatus(
    val reachable: Boolean,
    val apiSslEnabled: Boolean = false,
    val apiSslPort: Int = ApiSslProvisioner.DEFAULT_API_SSL_PORT,
    val apiSslCertificate: String = "",
    val plaintextApiEnabled: Boolean = true,
    val plaintextApiAllowedAddresses: String = "",
    val existingCertificates: List<String> = emptyList(),
    val errorMessage: String? = null
)

data class ApiSslProvisionResult(
    val success: Boolean,
    val message: String,
    val certificateName: String = "",
    val sha256Fingerprint: String = "",
    val updatedSite: MikhmonSite? = null
)

/**
 * Inspects, previews, provisions and pins RouterOS `api-ssl` (TLS port 8729).
 * Prevents manual CLI errors when hardening MikroTik routers in the field.
 */
object ApiSslProvisioner {
    const val DEFAULT_API_SSL_PORT = 8729
    const val DEFAULT_CERT_NAME = "afro-api-ssl"
    const val DEFAULT_LAN_SUBNET = "192.168.88.0/24"

    private val SAFE_CERT_NAME_REGEX = Regex("^[a-zA-Z0-9_.-]{1,40}$")
    private val IPV4_CIDR_REGEX = Regex("^(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})\\.(\\d{1,3})/(\\d{1,2})$")

    fun sanitizeCertName(raw: String): String {
        val clean = raw.trim().replace(Regex("[^a-zA-Z0-9_.-]"), "-").trim('-').take(40)
        return clean.ifBlank { DEFAULT_CERT_NAME }
    }

    fun isValidCertName(name: String): Boolean = SAFE_CERT_NAME_REGEX.matches(name)

    fun isValidCidr(raw: String): Boolean {
        val clean = raw.trim()
        val match = IPV4_CIDR_REGEX.matchEntire(clean) ?: return false
        val octets = (1..4).mapNotNull { match.groupValues[it].toIntOrNull() }
        val prefix = match.groupValues[5].toIntOrNull() ?: return false
        return octets.size == 4 && octets.all { it in 0..255 } && prefix in 8..32
    }

    /**
     * Generates a safe, previewable RouterOS CLI script to activate `api-ssl` (8729).
     */
    fun buildEnableApiSslScript(
        certName: String,
        createNewCert: Boolean,
        restrictPlaintextApi: Boolean,
        allowedPlaintextSubnet: String,
        apiSslPort: Int = DEFAULT_API_SSL_PORT
    ): String {
        val safeCert = sanitizeCertName(certName)
        val safePort = apiSslPort.coerceIn(1, 65535)
        val safeSubnet = allowedPlaintextSubnet.trim().takeIf { isValidCidr(it) } ?: DEFAULT_LAN_SUBNET
        val lines = mutableListOf<String>()
        if (createNewCert) {
            lines += "/certificate add name=$safeCert common-name=$safeCert key-size=2048 days-valid=3650 key-usage=tls-server"
            lines += "/certificate sign $safeCert"
        }
        lines += "/ip service set api-ssl disabled=no port=$safePort certificate=$safeCert"
        if (restrictPlaintextApi) {
            lines += "/ip service set api address=$safeSubnet"
        }
        return lines.joinToString("\n")
    }

    suspend fun inspectRouter(site: MikhmonSite): ApiSslStatus = withContext(Dispatchers.IO) {
        if (site.ip.isBlank() || !NetsUtil.isSafeHostOrIp(site.ip)) {
            return@withContext ApiSslStatus(
                reachable = false,
                errorMessage = "Adresse IP ou nom d'hôte du routeur manquant ou invalide."
            )
        }
        val client = RouterOsApiClient.forSite(site, timeoutMs = 4500)
        try {
            if (!client.connectAndLogin(site.user, site.pass)) {
                return@withContext ApiSslStatus(
                    reachable = false,
                    errorMessage = "Connexion API impossible vers ${site.ip}:${site.port}."
                )
            }
            val (certOk, certRows) = client.executeSentenceMaps(listOf("/certificate/print"))
            val usableCerts = if (certOk) {
                certRows.filter { row ->
                    val name = row["name"].orEmpty()
                    val expired = row["expired"].equals("true", ignoreCase = true)
                    val hasPrivateKey = row["private-key"].equals("true", ignoreCase = true)
                    name.isNotBlank() && !expired && hasPrivateKey
                }.mapNotNull { it["name"] }.distinct()
            } else {
                emptyList()
            }

            val (svcOk, svcRows) = client.executeSentenceMaps(listOf("/ip/service/print"))
            val apiSslRow = if (svcOk) svcRows.firstOrNull { it["name"] == "api-ssl" } else null
            val apiRow = if (svcOk) svcRows.firstOrNull { it["name"] == "api" } else null

            ApiSslStatus(
                reachable = true,
                apiSslEnabled = apiSslRow != null && !apiSslRow["disabled"].equals("true", ignoreCase = true),
                apiSslPort = apiSslRow?.get("port")?.toIntOrNull() ?: DEFAULT_API_SSL_PORT,
                apiSslCertificate = apiSslRow?.get("certificate").orEmpty(),
                plaintextApiEnabled = apiRow != null && !apiRow["disabled"].equals("true", ignoreCase = true),
                plaintextApiAllowedAddresses = apiRow?.get("address").orEmpty(),
                existingCertificates = usableCerts
            )
        } catch (e: Exception) {
            ApiSslStatus(
                reachable = false,
                errorMessage = e.message ?: "Erreur lors de l'inspection du routeur."
            )
        } finally {
            client.close()
        }
    }

    /**
     * Provisions `api-ssl`, optionally restricts plaintext `api` (8728) to a LAN/VPN CIDR,
     * probes the live TLS leaf certificate fingerprint, pins it in [RouterTlsConfig], and updates
     * the [MikhmonSite] profile to `useTls = true`.
     */
    suspend fun provisionAndPin(
        site: MikhmonSite,
        repository: MikhmonRepository,
        certName: String = DEFAULT_CERT_NAME,
        createNewCert: Boolean = true,
        restrictPlaintextApi: Boolean = true,
        allowedPlaintextSubnet: String = DEFAULT_LAN_SUBNET,
        apiSslPort: Int = DEFAULT_API_SSL_PORT
    ): ApiSslProvisionResult = withContext(Dispatchers.IO) {
        val safeCert = sanitizeCertName(certName)
        if (!isValidCertName(safeCert)) {
            return@withContext ApiSslProvisionResult(false, "Nom de certificat invalide.")
        }
        val safePort = apiSslPort.coerceIn(1, 65535)
        if (restrictPlaintextApi && !isValidCidr(allowedPlaintextSubnet)) {
            return@withContext ApiSslProvisionResult(
                false,
                "Sous-réseau CIDR invalide (exemple : 192.168.88.0/24)."
            )
        }
        if (site.ip.isBlank() || !NetsUtil.isSafeHostOrIp(site.ip)) {
            return@withContext ApiSslProvisionResult(false, "Adresse IP du routeur invalide.")
        }

        val client = RouterOsApiClient.forSite(site, timeoutMs = 6000)
        try {
            if (!client.connectAndLogin(site.user, site.pass)) {
                return@withContext ApiSslProvisionResult(
                    false,
                    "Échec d'authentification API vers ${site.ip}:${site.port}."
                )
            }

            if (createNewCert) {
                val (addOk, addMsg) = client.executeRawSentence(
                    listOf(
                        "/certificate/add",
                        "=name=$safeCert",
                        "=common-name=$safeCert",
                        "=key-size=2048",
                        "=days-valid=3650",
                        "=key-usage=tls-server"
                    )
                )
                if (!addOk && !addMsg.contains("already have", ignoreCase = true)) {
                    return@withContext ApiSslProvisionResult(
                        false,
                        "Création du certificat impossible : $addMsg"
                    )
                }

                val (signOk, signMsg) = client.executeRawSentence(
                    listOf("/certificate/sign", "=number=$safeCert")
                )
                if (!signOk) {
                    return@withContext ApiSslProvisionResult(
                        false,
                        "Signature du certificat impossible : $signMsg"
                    )
                }
            }

            val (enableOk, enableMsg) = client.executeRawSentence(
                listOf(
                    "/ip/service/set",
                    "=numbers=api-ssl",
                    "=disabled=no",
                    "=port=$safePort",
                    "=certificate=$safeCert"
                )
            )
            if (!enableOk) {
                return@withContext ApiSslProvisionResult(
                    false,
                    "Activation de api-ssl impossible : $enableMsg"
                )
            }

            if (restrictPlaintextApi) {
                client.executeRawSentence(
                    listOf(
                        "/ip/service/set",
                        "=numbers=api",
                        "=address=${allowedPlaintextSubnet.trim()}"
                    )
                )
            }
        } catch (e: Exception) {
            return@withContext ApiSslProvisionResult(
                false,
                "Erreur d'exécution RouterOS : ${e.message ?: "inconnue"}"
            )
        } finally {
            client.close()
        }

        // Probe and explicitly pin the new TLS certificate SHA-256 fingerprint
        val pinResult = probeTlsFingerprint(site.ip, safePort)
        val fingerprint = pinResult.getOrElse { err ->
            return@withContext ApiSslProvisionResult(
                success = false,
                certificateName = safeCert,
                message = "api-ssl activé sur $safePort mais épinglage TLS impossible : ${err.message}"
            )
        }
        RouterTlsConfig.saveFingerprint(site.ip, safePort, fingerprint)

        val updatedSite = site.copy(
            port = safePort,
            useTls = true
        )
        val saved = repository.addOrUpdateSite(updatedSite)
        if (!saved) {
            return@withContext ApiSslProvisionResult(
                success = false,
                certificateName = safeCert,
                sha256Fingerprint = fingerprint,
                message = "Certificat épinglé mais échec d'enregistrement du profil local."
            )
        }

        ApiSslProvisionResult(
            success = true,
            certificateName = safeCert,
            sha256Fingerprint = fingerprint,
            updatedSite = updatedSite,
            message = "api-ssl actif sur ${site.ip}:$safePort · empreinte SHA-256 épinglée (${fingerprint.take(16)}…)."
        )
    }

    /**
     * Connects over TLS 1.2/1.3 solely to capture the leaf X.509 certificate SHA-256 fingerprint
     * during initial explicit provisioning/pinning. Does NOT send credentials.
     */
    suspend fun probeTlsFingerprint(
        host: String,
        port: Int = DEFAULT_API_SSL_PORT,
        timeoutMs: Int = 5000
    ): Result<String> = withContext(Dispatchers.IO) {
        runCatching {
            require(NetsUtil.isSafeHostOrIp(host)) { "Hôte invalide." }
            require(port in 1..65535) { "Port invalide." }
            var capturedSha256: String? = null
            val captureTm = object : X509TrustManager {
                override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) = Unit
                override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
                    val leaf = chain?.firstOrNull()
                        ?: throw IllegalStateException("Aucun certificat présenté par le routeur.")
                    capturedSha256 = MessageDigest.getInstance("SHA-256")
                        .digest(leaf.encoded)
                        .joinToString("") { "%02x".format(it) }
                }
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            val sslCtx = SSLContext.getInstance("TLS").apply {
                init(null, arrayOf(captureTm), null)
            }
            val raw = Socket()
            raw.connect(InetSocketAddress(host, port), timeoutMs)
            raw.soTimeout = timeoutMs
            val sslSocket = sslCtx.socketFactory.createSocket(raw, host, port, true) as SSLSocket
            sslSocket.use { sock ->
                sock.soTimeout = timeoutMs
                sock.enabledProtocols = sock.supportedProtocols
                    .filter { it == "TLSv1.2" || it == "TLSv1.3" }
                    .ifEmpty { sock.enabledProtocols.toList() }
                    .toTypedArray()
                sock.startHandshake()
            }
            capturedSha256 ?: throw IllegalStateException("Empreinte TLS non récupérée.")
        }
    }
}
