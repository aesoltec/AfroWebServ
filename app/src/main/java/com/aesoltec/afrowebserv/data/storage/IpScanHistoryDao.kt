package com.aesoltec.afrowebserv.data.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow

@Dao
interface IpScanHistoryDao {
    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSession(session: IpScanSessionEntity): Long

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertHosts(hosts: List<IpScanHostEntity>)

    @Transaction
    suspend fun insertSessionWithHosts(
        session: IpScanSessionEntity,
        hosts: List<IpScanHostEntity>
    ): Long {
        val sessionId = insertSession(session)
        if (hosts.isNotEmpty()) {
            insertHosts(hosts.map { it.copy(sessionId = sessionId) })
        }
        return sessionId
    }

    @Transaction
    @Query("SELECT * FROM ip_scan_sessions ORDER BY scannedAtMs DESC LIMIT :limit")
    fun observeRecentSessionsWithHosts(limit: Int = 30): Flow<List<IpScanSessionWithHosts>>

    @Query("SELECT * FROM ip_scan_sessions ORDER BY scannedAtMs DESC")
    fun observeAllSessions(): Flow<List<IpScanSessionEntity>>

    @Query("SELECT * FROM ip_scan_hosts WHERE sessionId = :sessionId ORDER BY id ASC")
    fun observeHostsForSession(sessionId: Long): Flow<List<IpScanHostEntity>>

    @Query("SELECT * FROM ip_scan_hosts WHERE dhcpStatus = 'ROGUE_UNAUTHORIZED' ORDER BY sessionId DESC LIMIT :limit")
    fun observeRecentRogueDhcpHosts(limit: Int = 50): Flow<List<IpScanHostEntity>>

    @Query("SELECT COUNT(*) FROM ip_scan_sessions")
    fun observeSessionCount(): Flow<Int>

    @Query("DELETE FROM ip_scan_sessions WHERE id = :sessionId")
    suspend fun deleteSessionById(sessionId: Long)

    @Query("DELETE FROM ip_scan_sessions WHERE id NOT IN (SELECT id FROM ip_scan_sessions ORDER BY scannedAtMs DESC LIMIT :keepLatest)")
    suspend fun pruneOldSessions(keepLatest: Int = 30)

    @Query("DELETE FROM ip_scan_sessions")
    suspend fun clearAll()
}
