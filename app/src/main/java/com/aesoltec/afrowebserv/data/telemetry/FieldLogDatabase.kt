package com.aesoltec.afrowebserv.data.telemetry

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [FieldMetricEntity::class],
    version = 1,
    exportSchema = false
)
abstract class FieldLogDatabase : RoomDatabase() {
    abstract fun fieldMetricDao(): FieldMetricDao

    companion object {
        @Volatile
        private var INSTANCE: FieldLogDatabase? = null

        fun getInstance(context: Context): FieldLogDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    FieldLogDatabase::class.java,
                    "afrowebserv_field_logs.db"
                ).build().also { INSTANCE = it }
            }
    }
}
