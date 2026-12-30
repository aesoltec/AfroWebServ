package com.aesoltec.afrowebserv.data.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface CredentialVaultDao {
    @Query("SELECT * FROM credential_vaults ORDER BY updatedAtMs DESC")
    fun observeAll(): Flow<List<CredentialVaultEntity>>

    @Query("SELECT * FROM credential_vaults WHERE entryType = :entryType ORDER BY updatedAtMs DESC")
    fun observeByType(entryType: String): Flow<List<CredentialVaultEntity>>

    @Query("SELECT * FROM credential_vaults WHERE id = :id LIMIT 1")
    suspend fun getById(id: String): CredentialVaultEntity?

    @Query("SELECT COUNT(*) FROM credential_vaults")
    fun observeCount(): Flow<Int>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(entry: CredentialVaultEntity)

    @Query("UPDATE credential_vaults SET lastAccessedAtMs = :accessedAtMs WHERE id = :id")
    suspend fun touchAccessed(id: String, accessedAtMs: Long)

    @Query("DELETE FROM credential_vaults WHERE id = :id")
    suspend fun deleteById(id: String)

    @Query("DELETE FROM credential_vaults")
    suspend fun clearAll()
}
