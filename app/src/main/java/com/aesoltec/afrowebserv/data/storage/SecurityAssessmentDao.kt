package com.aesoltec.afrowebserv.data.storage

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import com.aesoltec.afrowebserv.data.security.assessment.SarifAndReportExporter
import kotlinx.coroutines.flow.Flow

@Dao
interface SecurityAssessmentDao {
    // --- Authorized Audit Scopes ---
    @Query("SELECT * FROM audit_scopes ORDER BY createdAtMs DESC")
    fun observeScopes(): Flow<List<AuditScopeEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertOrUpdateScope(scope: AuditScopeEntity): Long

    @Query("DELETE FROM audit_scopes WHERE id = :id")
    suspend fun deleteScope(id: Long)

    // --- Findings Lifecycle & Deduplication ---
    @Query("SELECT * FROM security_findings ORDER BY lastSeenMs DESC")
    fun observeFindings(): Flow<List<SecurityFindingEntity>>

    @Query("SELECT * FROM security_findings WHERE fingerprint = :fingerprint LIMIT 1")
    suspend fun getFindingByFingerprint(fingerprint: String): SecurityFindingEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertFindingRaw(finding: SecurityFindingEntity): Long

    @Transaction
    suspend fun upsertDeduplicatedFinding(
        fingerprint: String,
        ruleId: String,
        title: String,
        category: String,
        target: String,
        severity: String,
        sourceEngine: String,
        evidence: String,
        remediation: String,
        cweId: String = "",
        owaspRef: String = ""
    ) {
        val now = System.currentTimeMillis()
        val cleanEvidence = SarifAndReportExporter.redactSecrets(evidence)
        val cleanRemediation = SarifAndReportExporter.redactSecrets(remediation)
        val existing = getFindingByFingerprint(fingerprint)
        val merged = if (existing == null) {
            SecurityFindingEntity(
                fingerprint = fingerprint,
                ruleId = ruleId,
                title = title,
                category = category,
                target = target,
                severity = severity,
                workflowState = "NEW",
                sourceEngine = sourceEngine,
                evidence = cleanEvidence,
                remediation = cleanRemediation,
                cweId = cweId,
                owaspRef = owaspRef,
                firstSeenMs = now,
                lastSeenMs = now
            )
        } else {
            val nextState = if (existing.workflowState == "FIXED") "NEW" else existing.workflowState
            existing.copy(
                title = title,
                category = category,
                target = target,
                severity = severity,
                workflowState = nextState,
                sourceEngine = sourceEngine,
                evidence = cleanEvidence,
                remediation = cleanRemediation,
                cweId = cweId.ifBlank { existing.cweId },
                owaspRef = owaspRef.ifBlank { existing.owaspRef },
                lastSeenMs = now
            )
        }
        upsertFindingRaw(merged)
    }

    @Query("UPDATE security_findings SET workflowState = :workflowState, assignee = :assignee WHERE id = :id")
    suspend fun updateFindingWorkflow(id: Long, workflowState: String, assignee: String)

    @Query("DELETE FROM security_findings WHERE id = :id")
    suspend fun deleteFinding(id: Long)

    @Query("DELETE FROM security_findings")
    suspend fun clearFindings()

    // --- Posture Snapshots (Before/After Monitoring) ---
    @Query("SELECT * FROM security_snapshots ORDER BY createdAtMs DESC LIMIT 30")
    fun observeSnapshots(): Flow<List<SecuritySnapshotEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSnapshot(snapshot: SecuritySnapshotEntity): Long

    @Query("DELETE FROM security_snapshots WHERE id = :id")
    suspend fun deleteSnapshot(id: Long)
}
