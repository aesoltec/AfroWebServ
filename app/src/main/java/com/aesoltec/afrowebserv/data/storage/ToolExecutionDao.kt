package com.aesoltec.afrowebserv.data.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface ToolExecutionDao {
    @Query("SELECT * FROM tool_executions ORDER BY executedAtMs DESC LIMIT 100")
    fun observeRecentExecutions(): Flow<List<ToolExecutionEntity>>

    @Query("SELECT * FROM tool_executions WHERE toolId = :toolId ORDER BY executedAtMs DESC LIMIT 30")
    fun observeByToolId(toolId: String): Flow<List<ToolExecutionEntity>>

    @Query("SELECT * FROM tool_executions WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): ToolExecutionEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(entity: ToolExecutionEntity): Long

    @Query("DELETE FROM tool_executions WHERE id = :id")
    suspend fun deleteById(id: Long)

    @Query("DELETE FROM tool_executions")
    suspend fun clearAll()
}
