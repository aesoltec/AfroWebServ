package com.aesoltec.afrowebserv.data.telemetry

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface FieldMetricDao {
    @Query("SELECT * FROM field_metrics ORDER BY createdAtMs DESC")
    fun getAllMetrics(): Flow<List<FieldMetricEntity>>

    @Query("SELECT * FROM field_metrics WHERE category = :category ORDER BY createdAtMs DESC")
    fun getMetricsByCategory(category: String): Flow<List<FieldMetricEntity>>

    @Query("SELECT * FROM field_metrics WHERE syncStatus = 'PENDING' ORDER BY createdAtMs ASC")
    fun getPendingMetrics(): Flow<List<FieldMetricEntity>>

    @Query("SELECT * FROM field_metrics WHERE syncStatus = 'PENDING' ORDER BY createdAtMs ASC LIMIT :limit")
    suspend fun getPendingMetricsSnapshot(limit: Int = 200): List<FieldMetricEntity>

    @Query("SELECT COUNT(*) FROM field_metrics WHERE syncStatus = 'PENDING'")
    fun getPendingCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertMetric(metric: FieldMetricEntity): Long

    @Query("UPDATE field_metrics SET syncStatus = 'SYNCED', syncedAtMs = :syncedAt WHERE id IN (:ids)")
    suspend fun markSynced(ids: List<Long>, syncedAt: Long)

    @Query("UPDATE field_metrics SET syncStatus = 'SYNCED', syncedAtMs = :syncedAt WHERE syncStatus = 'PENDING'")
    suspend fun markAllPendingSynced(syncedAt: Long)

    @Query("DELETE FROM field_metrics WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM field_metrics WHERE syncStatus = 'SYNCED'")
    suspend fun deleteSynced()

    @Query("DELETE FROM field_metrics")
    suspend fun clearAll()
}
