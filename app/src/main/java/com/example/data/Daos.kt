package com.example.data

import android.content.Context
import androidx.room.Dao
import androidx.room.Database
import androidx.room.Delete
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface RouterDao {
    @Query("SELECT * FROM routers ORDER BY updatedAt DESC")
    fun observeAll(): Flow<List<RouterEntity>>

    @Query("SELECT * FROM routers ORDER BY updatedAt DESC")
    suspend fun getAllOnce(): List<RouterEntity>

    @Query("SELECT * FROM routers WHERE sessionName = :name LIMIT 1")
    suspend fun findBySessionName(name: String): RouterEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(router: RouterEntity): Long

    @Update
    suspend fun update(router: RouterEntity)

    @Delete
    suspend fun delete(router: RouterEntity)

    @Query("DELETE FROM routers WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Dao
interface AntennaDao {
    @Query("SELECT * FROM antennas ORDER BY brand ASC, name ASC")
    fun observeAll(): Flow<List<AntennaEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insert(antenna: AntennaEntity): Long

    @Update
    suspend fun update(antenna: AntennaEntity)

    @Query("UPDATE antennas SET lastOnline = :online, lastLatencyMs = :latencyMs, lastCheckedAt = :checkedAt WHERE id = :id")
    suspend fun updateStatus(id: Long, online: Boolean, latencyMs: Int?, checkedAt: Long)

    @Query("UPDATE antennas SET signalDbm = :signalDbm, noiseFloorDbm = :noiseFloorDbm, ccqPercent = :ccqPercent, lastCheckedAt = :checkedAt WHERE id = :id")
    suspend fun updateSignalMetrics(id: Long, signalDbm: Int?, noiseFloorDbm: Int?, ccqPercent: Int?, checkedAt: Long)

    @Query("DELETE FROM antennas WHERE id = :id")
    suspend fun deleteById(id: Long)
}

@Database(
    entities = [RouterEntity::class, AntennaEntity::class],
    version = 2,
    exportSchema = false
)
abstract class AfroDatabase : RoomDatabase() {
    abstract fun routerDao(): RouterDao
    abstract fun antennaDao(): AntennaDao

    companion object {
        @Volatile
        private var instance: AfroDatabase? = null

        fun get(context: Context): AfroDatabase =
            instance ?: synchronized(this) {
                instance ?: Room.databaseBuilder(
                    context.applicationContext,
                    AfroDatabase::class.java,
                    "afrowebserv.db"
                ).fallbackToDestructiveMigration(true).build().also { instance = it }
            }
    }
}
