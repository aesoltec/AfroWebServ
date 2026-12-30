package com.aesoltec.afrowebserv.data.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface RouterConfigDao {
    @Query("SELECT * FROM router_configs ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<RouterConfigEntity>>

    @Query("SELECT * FROM router_configs ORDER BY updatedAtMs DESC")
    suspend fun getAllOnce(): List<RouterConfigEntity>

    @Query("SELECT * FROM router_configs WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): RouterConfigEntity?

    @Query("SELECT COUNT(*) FROM router_configs")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entity: RouterConfigEntity)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertAll(entities: List<RouterConfigEntity>)

    @Query("DELETE FROM router_configs WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM router_configs")
    suspend fun clearAll()
}
