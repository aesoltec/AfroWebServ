package com.aesoltec.afrowebserv.data.storage

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        RouterConfigEntity::class,
        IpScanSessionEntity::class,
        IpScanHostEntity::class,
        CredentialVaultEntity::class,
        AuditScopeEntity::class,
        SecurityFindingEntity::class,
        SecuritySnapshotEntity::class,
        ToolExecutionEntity::class
    ],
    version = 3,
    exportSchema = false
)
abstract class AfroLocalDatabase : RoomDatabase() {
    abstract fun routerConfigDao(): RouterConfigDao
    abstract fun ipScanHistoryDao(): IpScanHistoryDao
    abstract fun credentialVaultDao(): CredentialVaultDao
    abstract fun securityAssessmentDao(): SecurityAssessmentDao
    abstract fun toolExecutionDao(): ToolExecutionDao

    companion object {
        @Volatile
        private var INSTANCE: AfroLocalDatabase? = null

        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `audit_scopes` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `name` TEXT NOT NULL,
                        `organization` TEXT NOT NULL,
                        `authorizedCidrsCsv` TEXT NOT NULL,
                        `authorizedDomainsCsv` TEXT NOT NULL,
                        `allowedPortsCsv` TEXT NOT NULL,
                        `approverName` TEXT NOT NULL,
                        `validUntilMs` INTEGER NOT NULL,
                        `allowLocalPrivateNetworks` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_audit_scopes_createdAtMs` ON `audit_scopes` (`createdAtMs`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `security_findings` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `fingerprint` TEXT NOT NULL,
                        `ruleId` TEXT NOT NULL,
                        `title` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `target` TEXT NOT NULL,
                        `severity` TEXT NOT NULL,
                        `workflowState` TEXT NOT NULL,
                        `sourceEngine` TEXT NOT NULL,
                        `evidence` TEXT NOT NULL,
                        `remediation` TEXT NOT NULL,
                        `cweId` TEXT NOT NULL,
                        `owaspRef` TEXT NOT NULL,
                        `assignee` TEXT NOT NULL,
                        `firstSeenMs` INTEGER NOT NULL,
                        `lastSeenMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE UNIQUE INDEX IF NOT EXISTS `index_security_findings_fingerprint` ON `security_findings` (`fingerprint`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_security_findings_workflowState` ON `security_findings` (`workflowState`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_security_findings_severity` ON `security_findings` (`severity`)")

                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `security_snapshots` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `scopeName` TEXT NOT NULL,
                        `targetLabel` TEXT NOT NULL,
                        `overallScore` INTEGER NOT NULL,
                        `confidencePercent` INTEGER NOT NULL,
                        `openPortsSummary` TEXT NOT NULL,
                        `openHostsCount` INTEGER NOT NULL,
                        `openFindingsCount` INTEGER NOT NULL,
                        `createdAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_security_snapshots_createdAtMs` ON `security_snapshots` (`createdAtMs`)")
            }
        }

        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    """
                    CREATE TABLE IF NOT EXISTS `tool_executions` (
                        `id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL,
                        `toolId` TEXT NOT NULL,
                        `toolName` TEXT NOT NULL,
                        `category` TEXT NOT NULL,
                        `executionMode` TEXT NOT NULL,
                        `targetSummary` TEXT NOT NULL,
                        `parametersJson` TEXT NOT NULL,
                        `status` TEXT NOT NULL,
                        `rawOutput` TEXT NOT NULL,
                        `structuredReportJson` TEXT NOT NULL,
                        `scorePercent` INTEGER NOT NULL,
                        `findingsCount` INTEGER NOT NULL,
                        `downloadedArtifactPath` TEXT,
                        `durationMs` INTEGER NOT NULL,
                        `executedAtMs` INTEGER NOT NULL
                    )
                    """.trimIndent()
                )
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tool_executions_executedAtMs` ON `tool_executions` (`executedAtMs`)")
                db.execSQL("CREATE INDEX IF NOT EXISTS `index_tool_executions_toolId` ON `tool_executions` (`toolId`)")
            }
        }

        fun getInstance(context: Context): AfroLocalDatabase =
            INSTANCE ?: synchronized(this) {
                INSTANCE ?: Room.databaseBuilder(
                    context.applicationContext,
                    AfroLocalDatabase::class.java,
                    "afrowebserv_secure_storage.db"
                )
                    .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
                    .build()
                    .also { INSTANCE = it }
            }
    }
}
