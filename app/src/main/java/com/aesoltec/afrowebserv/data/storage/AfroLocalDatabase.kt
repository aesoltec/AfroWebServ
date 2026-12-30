package com.aesoltec.afrowebserv.data.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        RouterConfigEntity::class,
        IpScanSessionEntity::class,
        IpScanHostEntity::class,
        CredentialVaultEntity::class
    ],
    version = 1,
    exportSchema = false
)
abstract class AfroLocalDatabase : RoomDatabase() {
    abstract fun routerConfigDao(): RouterConfigDao
    abstract fun ipScanHistoryDao(): IpScanHistoryDao
    abstract fun credentialVaultDao(): CredentialVaultDao

    companion object {
        @Volatile
        private var INSTANCE: AfroLocalDatabase? = null

        fun getInstance(context: Context): AfroLocalDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AfroLocalDatabase::class.java,
                    "afrowebserv_secure_storage.db"
                ).build().also { INSTANCE = it }
            }
    }
}
