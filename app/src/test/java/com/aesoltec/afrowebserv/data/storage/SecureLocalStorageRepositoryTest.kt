package com.aesoltec.afrowebserv.data.storage

import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.network.ActiveDhcpContext
import com.aesoltec.afrowebserv.data.network.DhcpStatus
import com.aesoltec.afrowebserv.data.network.NetworkDeviceType
import com.aesoltec.afrowebserv.data.network.ScannedHost
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Base64

class SecureLocalStorageRepositoryTest {

    private class FakeSecretCipher(private var failEncrypt: Boolean = false) : LocalSecretCipher {
        private val prefix = "ENC1:"
        override fun encrypt(plainText: String): String? {
            if (failEncrypt) return null
            return prefix + Base64.getEncoder().encodeToString(plainText.reversed().toByteArray(Charsets.UTF_8))
        }

        override fun decrypt(storedValue: String): String? {
            if (!isEncrypted(storedValue)) return null
            val bytes = Base64.getDecoder().decode(storedValue.removePrefix(prefix))
            return String(bytes, Charsets.UTF_8).reversed()
        }

        override fun isEncrypted(storedValue: String?): Boolean = storedValue?.startsWith(prefix) == true
    }

    private class InMemoryRouterConfigDao : RouterConfigDao {
        val rows = LinkedHashMap<String, RouterConfigEntity>()
        private val flow = MutableStateFlow<List<RouterConfigEntity>>(emptyList())
        private fun emit() { flow.value = rows.values.sortedByDescending { it.updatedAtMs } }

        override fun observeAll(): Flow<List<RouterConfigEntity>> = flow
        override suspend fun getAllOnce(): List<RouterConfigEntity> = flow.value
        override suspend fun getById(id: String): RouterConfigEntity? = rows[id]
        override fun observeCount(): Flow<Int> = flow.map { it.size }
        override suspend fun upsert(entity: RouterConfigEntity) { rows[entity.id] = entity; emit() }
        override suspend fun upsertAll(entities: List<RouterConfigEntity>) { entities.forEach { rows[it.id] = it }; emit() }
        override suspend fun deleteById(id: String) { rows.remove(id); emit() }
        override suspend fun clearAll() { rows.clear(); emit() }
    }

    private class InMemoryIpScanHistoryDao : IpScanHistoryDao {
        private var nextSessionId = 1L
        private var nextHostId = 1L
        val sessions = LinkedHashMap<Long, IpScanSessionEntity>()
        val hosts = mutableListOf<IpScanHostEntity>()
        private val flow = MutableStateFlow<List<IpScanSessionWithHosts>>(emptyList())

        private fun emit() {
            flow.value = sessions.values.sortedByDescending { it.scannedAtMs }.map { s ->
                IpScanSessionWithHosts(s, hosts.filter { it.sessionId == s.id })
            }
        }

        override suspend fun insertSession(session: IpScanSessionEntity): Long {
            val id = if (session.id > 0L) session.id else nextSessionId++
            sessions[id] = session.copy(id = id)
            emit()
            return id
        }

        override suspend fun insertHosts(hosts: List<IpScanHostEntity>) {
            hosts.forEach { h ->
                this.hosts.add(h.copy(id = nextHostId++))
            }
            emit()
        }

        override fun observeRecentSessionsWithHosts(limit: Int): Flow<List<IpScanSessionWithHosts>> =
            flow.map { it.take(limit) }

        override fun observeAllSessions(): Flow<List<IpScanSessionEntity>> =
            flow.map { list -> list.map { it.session } }

        override fun observeHostsForSession(sessionId: Long): Flow<List<IpScanHostEntity>> =
            flow.map { list -> list.firstOrNull { it.session.id == sessionId }?.hosts.orEmpty() }

        override fun observeRecentRogueDhcpHosts(limit: Int): Flow<List<IpScanHostEntity>> =
            flow.map { hosts.filter { it.dhcpStatus == "ROGUE_UNAUTHORIZED" }.take(limit) }

        override fun observeSessionCount(): Flow<Int> = flow.map { it.size }

        override suspend fun deleteSessionById(sessionId: Long) {
            sessions.remove(sessionId)
            hosts.removeAll { it.sessionId == sessionId }
            emit()
        }

        override suspend fun pruneOldSessions(keepLatest: Int) {
            val toKeep = sessions.values.sortedByDescending { it.scannedAtMs }.take(keepLatest).map { it.id }.toSet()
            sessions.keys.retainAll(toKeep)
            hosts.removeAll { it.sessionId !in toKeep }
            emit()
        }

        override suspend fun clearAll() {
            sessions.clear()
            hosts.clear()
            emit()
        }
    }

    private class InMemoryCredentialVaultDao : CredentialVaultDao {
        val entries = LinkedHashMap<String, CredentialVaultEntity>()
        private val flow = MutableStateFlow<List<CredentialVaultEntity>>(emptyList())
        private fun emit() { flow.value = entries.values.sortedByDescending { it.updatedAtMs } }

        override fun observeAll(): Flow<List<CredentialVaultEntity>> = flow
        override fun observeByType(entryType: String): Flow<List<CredentialVaultEntity>> =
            flow.map { list -> list.filter { it.entryType == entryType } }
        override suspend fun getById(id: String): CredentialVaultEntity? = entries[id]
        override fun observeCount(): Flow<Int> = flow.map { it.size }
        override suspend fun upsert(entry: CredentialVaultEntity) { entries[entry.id] = entry; emit() }
        override suspend fun touchAccessed(id: String, accessedAtMs: Long) {
            entries[id]?.let { entries[id] = it.copy(lastAccessedAtMs = accessedAtMs) }
            emit()
        }
        override suspend fun deleteById(id: String) { entries.remove(id); emit() }
        override suspend fun clearAll() { entries.clear(); emit() }
    }

    @Test
    fun routerConfig_encryptsPasswordAndRefusesPlaintextFallback() = runBlocking {
        val routerDao = InMemoryRouterConfigDao()
        val failingRepo = SecureLocalStorageRepository(
            routerDao,
            InMemoryIpScanHistoryDao(),
            InMemoryCredentialVaultDao(),
            FakeSecretCipher(failEncrypt = true)
        )
        val site = MikhmonSite(
            id = "site_ouaga_1",
            name = "Ouaga Core",
            ip = "192.168.88.1",
            port = 8729,
            user = "admin",
            pass = "Sup3rS3cret!",
            useTls = true
        )
        // Must refuse saving plaintext if cipher fails
        assertFalse(failingRepo.saveRouterSite(site))
        assertTrue(routerDao.rows.isEmpty())

        val okRepo = SecureLocalStorageRepository(
            routerDao,
            InMemoryIpScanHistoryDao(),
            InMemoryCredentialVaultDao(),
            FakeSecretCipher(failEncrypt = false)
        )
        assertTrue(okRepo.saveRouterSite(site, tlsPinSha256 = "ab:cd"))
        val stored = routerDao.getById("site_ouaga_1")!!
        assertNotEquals("Sup3rS3cret!", stored.encryptedPassword)
        assertTrue(stored.encryptedPassword.startsWith("ENC1:"))

        val decrypted = okRepo.decryptRouterPassword("site_ouaga_1")
        assertEquals("Sup3rS3cret!", decrypted.getOrNull())
    }

    @Test
    fun ipScanHistory_persistsHostsCountsAndPrunesRetention() = runBlocking {
        val scanDao = InMemoryIpScanHistoryDao()
        val repo = SecureLocalStorageRepository(
            InMemoryRouterConfigDao(),
            scanDao,
            InMemoryCredentialVaultDao(),
            FakeSecretCipher()
        )
        val hosts = listOf(
            ScannedHost(
                key = 1L,
                ip = "10.10.0.1",
                name = "gw-core",
                mac = "D4:CA:6D:11:22:33",
                isMikroTik = true,
                isGateway = true,
                deviceType = NetworkDeviceType.ROUTER_GATEWAY,
                dhcpStatus = DhcpStatus.AUTHORIZED,
                ports = listOf(8291, 8729),
                latencyMs = 2.4
            ),
            ScannedHost(
                key = 2L,
                ip = "10.10.0.99",
                name = "tenda-rogue",
                mac = "C8:3A:35:00:11:22",
                deviceType = NetworkDeviceType.ROGUE_DHCP,
                dhcpStatus = DhcpStatus.ROGUE_UNAUTHORIZED,
                dhcpNote = "Offre DHCP illégale",
                ports = listOf(80)
            )
        )
        repeat(3) { idx ->
            repo.recordIpScan(
                startIp = "10.10.0.1",
                endIp = "10.10.0.254",
                subnetCidr = "10.10.0.0/24",
                dhcpContext = ActiveDhcpContext(gatewayIp = "10.10.0.1", authorizedServerIps = setOf("10.10.0.1")),
                hosts = hosts,
                extendedPortScan = false,
                arpRestricted = false,
                durationMs = 1500L + idx,
                summary = "2 appareils · 1 ROGUE DHCP",
                keepLatest = 2
            )
            Thread.sleep(2)
        }

        val saved = repo.observeScanSessions(10).first()
        assertEquals(2, saved.size)
        assertEquals(1, saved.first().session.rogueDhcpCount)
        assertEquals(1, saved.first().session.mikrotikCount)
        assertEquals(2, saved.first().hosts.size)
        assertEquals("8291,8729", saved.first().hosts.first().openPortsCsv)
    }

    @Test
    fun credentialVault_sealsAwsAndDetectsTampering() = runBlocking {
        val vaultDao = InMemoryCredentialVaultDao()
        val repo = SecureLocalStorageRepository(
            InMemoryRouterConfigDao(),
            InMemoryIpScanHistoryDao(),
            vaultDao,
            FakeSecretCipher()
        )
        assertTrue(
            repo.saveSealedAwsVault(
                id = "aws_1",
                title = "Parc AESOLTEC",
                plainJson = """[{"id":"r1","ip":"10.0.0.1"}]""",
                masterPassword = "MasterPass#2026"
            )
        )
        // Wrong password fails
        assertTrue(repo.revealVaultSecret("aws_1", "WrongPass").isFailure)

        // Correct password reveals JSON and updates lastAccessedAtMs
        val ok = repo.revealVaultSecret("aws_1", "MasterPass#2026")
        assertTrue(ok.isSuccess)
        assertTrue(ok.getOrNull()!!.contains("10.0.0.1"))
        assertTrue((vaultDao.getById("aws_1")?.lastAccessedAtMs ?: 0L) > 0L)

        // Tampered payload rejected by SHA-256 check
        val original = vaultDao.getById("aws_1")!!
        vaultDao.upsert(original.copy(encryptedSecretPayload = original.encryptedSecretPayload + "X"))
        val tampered = repo.revealVaultSecret("aws_1", "MasterPass#2026")
        assertTrue(tampered.isFailure)
        assertTrue(tampered.exceptionOrNull() is SecurityException)
    }
}
