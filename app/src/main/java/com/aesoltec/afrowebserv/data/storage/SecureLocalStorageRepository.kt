package com.aesoltec.afrowebserv.data.storage

import android.content.Context
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.network.ActiveDhcpContext
import com.aesoltec.afrowebserv.data.network.ScannedHost
import com.aesoltec.afrowebserv.data.vault.VaultCrypto
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext
import java.util.Base64
import java.util.UUID

data class RouterConfigSummary(
    val id: String,
    val name: String,
    val host: String,
    val port: Int,
    val username: String,
    val hasEncryptedPassword: Boolean,
    val useTls: Boolean,
    val tlsPinSha256: String,
    val isDefaultPassword: Boolean,
    val hotspotName: String,
    val dnsName: String,
    val notes: String,
    val updatedAtMs: Long
)

class SecureLocalStorageRepository(
    private val routerConfigDao: RouterConfigDao,
    private val ipScanHistoryDao: IpScanHistoryDao,
    private val credentialVaultDao: CredentialVaultDao,
    private val secretCipher: LocalSecretCipher = KeystoreSecretCipher
) {
    // -------------------------------------------------------------------------
    // 1. Router Configurations (Passwords encrypted with AES-256-GCM)
    // -------------------------------------------------------------------------

    fun observeRouterConfigs(): Flow<List<RouterConfigSummary>> =
        routerConfigDao.observeAll().map { rows ->
            rows.map { row ->
                RouterConfigSummary(
                    id = row.id,
                    name = row.name,
                    host = row.host,
                    port = row.port,
                    username = row.username,
                    hasEncryptedPassword = row.encryptedPassword.isNotBlank() &&
                        secretCipher.isEncrypted(row.encryptedPassword),
                    useTls = row.useTls,
                    tlsPinSha256 = row.tlsPinSha256,
                    isDefaultPassword = row.isDefaultPassword,
                    hotspotName = row.hotspotName,
                    dnsName = row.dnsName,
                    notes = row.notes,
                    updatedAtMs = row.updatedAtMs
                )
            }
        }

    fun observeRouterCount(): Flow<Int> = routerConfigDao.observeCount()

    suspend fun saveRouterSite(
        site: MikhmonSite,
        tlsPinSha256: String = "",
        notes: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        val encryptedPass = if (site.pass.isEmpty()) {
            ""
        } else {
            secretCipher.encrypt(site.pass) ?: return@withContext false
        }
        val existing = routerConfigDao.getById(site.id)
        val now = System.currentTimeMillis()
        routerConfigDao.upsert(
            RouterConfigEntity(
                id = site.id,
                name = site.name,
                host = site.ip,
                port = site.port,
                username = site.user,
                encryptedPassword = encryptedPass,
                hotspotName = site.hotspotName,
                dnsName = site.dnsName,
                currency = site.currency,
                useTls = site.useTls,
                tlsPinSha256 = tlsPinSha256.ifBlank { existing?.tlsPinSha256.orEmpty() },
                isDefaultPassword = site.isDefaultPassword || site.pass == "1234",
                notes = notes.ifBlank { existing?.notes.orEmpty() },
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now
            )
        )
        true
    }

    suspend fun syncRouterSites(
        sites: List<MikhmonSite>,
        pinProvider: (ip: String, port: Int) -> String = { _, _ -> "" }
    ): Boolean = withContext(Dispatchers.IO) {
        val existingById = routerConfigDao.getAllOnce().associateBy { it.id }
        val now = System.currentTimeMillis()
        val entities = mutableListOf<RouterConfigEntity>()
        for (site in sites) {
            val encryptedPass = if (site.pass.isEmpty()) {
                ""
            } else {
                secretCipher.encrypt(site.pass) ?: return@withContext false
            }
            val existing = existingById[site.id]
            val pin = if (site.ip.isNotBlank()) pinProvider(site.ip, site.port) else ""
            entities.add(
                RouterConfigEntity(
                    id = site.id,
                    name = site.name,
                    host = site.ip,
                    port = site.port,
                    username = site.user,
                    encryptedPassword = encryptedPass,
                    hotspotName = site.hotspotName,
                    dnsName = site.dnsName,
                    currency = site.currency,
                    useTls = site.useTls,
                    tlsPinSha256 = pin.ifBlank { existing?.tlsPinSha256.orEmpty() },
                    isDefaultPassword = site.isDefaultPassword || site.pass == "1234",
                    notes = existing?.notes.orEmpty(),
                    createdAtMs = existing?.createdAtMs ?: now,
                    updatedAtMs = now
                )
            )
        }
        routerConfigDao.clearAll()
        if (entities.isNotEmpty()) {
            routerConfigDao.upsertAll(entities)
        }
        true
    }

    suspend fun decryptRouterPassword(id: String): Result<String> = withContext(Dispatchers.IO) {
        val row = routerConfigDao.getById(id)
            ?: return@withContext Result.failure(IllegalArgumentException("Routeur introuvable"))
        if (row.encryptedPassword.isEmpty()) return@withContext Result.success("")
        if (!secretCipher.isEncrypted(row.encryptedPassword)) {
            return@withContext Result.failure(IllegalStateException("Mot de passe non chiffré refusé"))
        }
        val plain = secretCipher.decrypt(row.encryptedPassword)
            ?: return@withContext Result.failure(IllegalStateException("Échec de déchiffrement Keystore"))
        Result.success(plain)
    }

    suspend fun deleteRouterConfig(id: String) = withContext(Dispatchers.IO) {
        routerConfigDao.deleteById(id)
    }

    // -------------------------------------------------------------------------
    // 2. IP Scan Histories (Sessions + Cascaded Hosts)
    // -------------------------------------------------------------------------

    fun observeScanSessions(limit: Int = 30): Flow<List<IpScanSessionWithHosts>> =
        ipScanHistoryDao.observeRecentSessionsWithHosts(limit)

    fun observeScanSessionCount(): Flow<Int> = ipScanHistoryDao.observeSessionCount()

    fun observeRecentRogueHosts(limit: Int = 50): Flow<List<IpScanHostEntity>> =
        ipScanHistoryDao.observeRecentRogueDhcpHosts(limit)

    suspend fun recordIpScan(
        startIp: String,
        endIp: String,
        subnetCidr: String,
        dhcpContext: ActiveDhcpContext,
        hosts: List<ScannedHost>,
        extendedPortScan: Boolean,
        arpRestricted: Boolean,
        durationMs: Long,
        summary: String,
        keepLatest: Int = DEFAULT_SCAN_HISTORY_LIMIT
    ): Long = withContext(Dispatchers.IO) {
        val session = IpScanSessionEntity(
            startIp = startIp,
            endIp = endIp,
            subnetCidr = subnetCidr,
            gatewayIp = dhcpContext.gatewayIp.orEmpty(),
            authorizedDhcpServer = dhcpContext.authorizedServerIps.joinToString(", "),
            hostCount = hosts.size,
            mikrotikCount = hosts.count { it.isMikroTik },
            rogueDhcpCount = hosts.count { it.dhcpStatus.name == "ROGUE_UNAUTHORIZED" },
            capableDhcpCount = hosts.count { it.dhcpStatus.name == "CAPABLE_IDLE" },
            extendedPortScan = extendedPortScan,
            arpRestricted = arpRestricted,
            durationMs = durationMs.coerceAtLeast(0L),
            summary = summary
        )
        val hostEntities = hosts.map { h ->
            IpScanHostEntity(
                sessionId = 0L,
                ipAddress = h.ip,
                hostName = h.name,
                macAddress = h.mac,
                vendor = h.vendor,
                osGuess = h.os,
                deviceType = h.deviceType.name,
                dhcpStatus = h.dhcpStatus.name,
                dhcpNote = h.dhcpNote,
                openPortsCsv = h.portsString,
                latencyMs = h.latencyMs,
                packetLossPct = h.packetLossPct,
                ttl = h.ttl,
                signalDbm = h.signalDbm,
                isMikroTik = h.isMikroTik,
                isGateway = h.isGateway,
                isLocalDevice = h.isLocalDevice,
                mndpInfo = h.mndpInfo,
                upnpInfo = h.upnp
            )
        }
        val sessionId = ipScanHistoryDao.insertSessionWithHosts(session, hostEntities)
        ipScanHistoryDao.pruneOldSessions(keepLatest)
        sessionId
    }

    suspend fun deleteScanSession(sessionId: Long) = withContext(Dispatchers.IO) {
        ipScanHistoryDao.deleteSessionById(sessionId)
    }

    suspend fun clearScanHistory() = withContext(Dispatchers.IO) {
        ipScanHistoryDao.clearAll()
    }

    // -------------------------------------------------------------------------
    // 3. Credential Vaults (Keystore AES-GCM & PBKDF2 AWS1 VaultCrypto)
    // -------------------------------------------------------------------------

    fun observeVaultEntries(): Flow<List<CredentialVaultEntity>> = credentialVaultDao.observeAll()

    fun observeVaultCount(): Flow<Int> = credentialVaultDao.observeCount()

    suspend fun saveKeystoreSecret(
        id: String? = null,
        title: String,
        entryType: String,
        siteId: String? = null,
        host: String = "",
        username: String = "",
        plainSecret: String,
        notes: String = ""
    ): Boolean = withContext(Dispatchers.IO) {
        if (title.isBlank() || plainSecret.isEmpty()) return@withContext false
        val encrypted = secretCipher.encrypt(plainSecret) ?: return@withContext false
        if (!secretCipher.isEncrypted(encrypted)) return@withContext false
        val entryId = id?.takeIf { it.isNotBlank() } ?: "vault_${UUID.randomUUID()}"
        val existing = credentialVaultDao.getById(entryId)
        val now = System.currentTimeMillis()
        credentialVaultDao.upsert(
            CredentialVaultEntity(
                id = entryId,
                title = title.trim(),
                entryType = entryType,
                siteId = siteId?.takeIf { it.isNotBlank() },
                host = host.trim(),
                username = username.trim(),
                encryptedSecretPayload = encrypted,
                cipherScheme = VaultCipherScheme.KEYSTORE_AES256_GCM,
                payloadSha256 = StorageIntegrity.sha256Hex(encrypted),
                notes = notes.trim(),
                createdAtMs = existing?.createdAtMs ?: now,
                updatedAtMs = now,
                lastAccessedAtMs = existing?.lastAccessedAtMs
            )
        )
        true
    }

    suspend fun saveSealedAwsVault(
        id: String? = null,
        title: String,
        plainJson: String,
        masterPassword: String,
        notes: String = ""
    ): Boolean = withContext(Dispatchers.Default) {
        if (title.isBlank() || plainJson.isBlank() || masterPassword.isEmpty()) return@withContext false
        val sealedBytes = runCatching {
            VaultCrypto.seal(plainJson.toByteArray(Charsets.UTF_8), masterPassword)
        }.getOrNull() ?: return@withContext false
        val encoded = AWS_B64_PREFIX + Base64.getEncoder().encodeToString(sealedBytes)
        val entryId = id?.takeIf { it.isNotBlank() } ?: "aws_${UUID.randomUUID()}"
        val now = System.currentTimeMillis()
        withContext(Dispatchers.IO) {
            val existing = credentialVaultDao.getById(entryId)
            credentialVaultDao.upsert(
                CredentialVaultEntity(
                    id = entryId,
                    title = title.trim(),
                    entryType = VaultEntryType.AWS_ARCHIVE,
                    siteId = null,
                    host = "Multi-sites (.aws)",
                    username = "PBKDF2-210k",
                    encryptedSecretPayload = encoded,
                    cipherScheme = VaultCipherScheme.PBKDF2_AWS1_AES256_GCM,
                    payloadSha256 = StorageIntegrity.sha256Hex(encoded),
                    notes = notes.trim(),
                    createdAtMs = existing?.createdAtMs ?: now,
                    updatedAtMs = now,
                    lastAccessedAtMs = existing?.lastAccessedAtMs
                )
            )
        }
        true
    }

    suspend fun revealVaultSecret(
        id: String,
        masterPassword: String? = null
    ): Result<String> = withContext(Dispatchers.Default) {
        val entry = withContext(Dispatchers.IO) { credentialVaultDao.getById(id) }
            ?: return@withContext Result.failure(IllegalArgumentException("Entrée coffre-fort introuvable"))

        val expectedDigest = StorageIntegrity.sha256Hex(entry.encryptedSecretPayload)
        if (!expectedDigest.equals(entry.payloadSha256, ignoreCase = true)) {
            return@withContext Result.failure(SecurityException("Intégrité du coffre compromise (SHA-256 invalide)"))
        }

        val decrypted = when (entry.cipherScheme) {
            VaultCipherScheme.KEYSTORE_AES256_GCM -> {
                if (!secretCipher.isEncrypted(entry.encryptedSecretPayload)) {
                    return@withContext Result.failure(SecurityException("Payload non chiffré refusé"))
                }
                secretCipher.decrypt(entry.encryptedSecretPayload)
                    ?: return@withContext Result.failure(IllegalStateException("Échec de déchiffrement Keystore"))
            }
            VaultCipherScheme.PBKDF2_AWS1_AES256_GCM -> {
                val pwd = masterPassword.orEmpty()
                if (pwd.isEmpty()) {
                    return@withContext Result.failure(IllegalArgumentException("Mot de passe maître requis pour ce coffre .aws"))
                }
                if (!entry.encryptedSecretPayload.startsWith(AWS_B64_PREFIX)) {
                    return@withContext Result.failure(SecurityException("Format de coffre AWS1 invalide"))
                }
                val rawBytes = runCatching {
                    Base64.getDecoder().decode(entry.encryptedSecretPayload.removePrefix(AWS_B64_PREFIX))
                }.getOrNull() ?: return@withContext Result.failure(IllegalStateException("Encodage Base64 invalide"))

                runCatching {
                    String(VaultCrypto.open(rawBytes, pwd), Charsets.UTF_8)
                }.getOrElse {
                    return@withContext Result.failure(IllegalStateException("Mot de passe maître incorrect ou coffre corrompu"))
                }
            }
            else -> return@withContext Result.failure(IllegalStateException("Schéma de chiffrement inconnu"))
        }

        withContext(Dispatchers.IO) {
            credentialVaultDao.touchAccessed(id, System.currentTimeMillis())
        }
        Result.success(decrypted)
    }

    suspend fun deleteVaultEntry(id: String) = withContext(Dispatchers.IO) {
        credentialVaultDao.deleteById(id)
    }

    suspend fun clearAllVaults() = withContext(Dispatchers.IO) {
        credentialVaultDao.clearAll()
    }

    companion object {
        private const val AWS_B64_PREFIX = "AWS1B64:"
        const val DEFAULT_SCAN_HISTORY_LIMIT = 30

        @Volatile
        private var INSTANCE: SecureLocalStorageRepository? = null

        fun getInstance(context: Context): SecureLocalStorageRepository =
            INSTANCE ?: synchronized(this) {
                val db = AfroLocalDatabase.getInstance(context)
                INSTANCE ?: SecureLocalStorageRepository(
                    routerConfigDao = db.routerConfigDao(),
                    ipScanHistoryDao = db.ipScanHistoryDao(),
                    credentialVaultDao = db.credentialVaultDao(),
                    secretCipher = KeystoreSecretCipher
                ).also { INSTANCE = it }
            }
    }
}
