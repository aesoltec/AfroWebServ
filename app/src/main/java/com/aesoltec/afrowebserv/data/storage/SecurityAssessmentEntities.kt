package com.aesoltec.afrowebserv.data.storage

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.aesoltec.afrowebserv.data.security.assessment.AuditScopePolicy

@Entity(
    tableName = "audit_scopes",
    indices = [Index(value = ["createdAtMs"])]
)
data class AuditScopeEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val name: String,
    val organization: String = "",
    val authorizedCidrsCsv: String = "",
    val authorizedDomainsCsv: String = "",
    val allowedPortsCsv: String = "22,53,80,123,161,443,8080,8291,8443,8728,8729",
    val approverName: String = "",
    val validUntilMs: Long = 0L,
    val allowLocalPrivateNetworks: Boolean = false,
    val createdAtMs: Long = System.currentTimeMillis()
) {
    fun toPolicy(): AuditScopePolicy = AuditScopePolicy(
        id = id,
        name = name,
        organization = organization,
        authorizedCidrsCsv = authorizedCidrsCsv,
        authorizedDomainsCsv = authorizedDomainsCsv,
        allowedPortsCsv = allowedPortsCsv,
        approverName = approverName,
        validUntilMs = validUntilMs,
        allowLocalPrivateNetworks = allowLocalPrivateNetworks
    )
}

@Entity(
    tableName = "security_findings",
    indices = [
        Index(value = ["fingerprint"], unique = true),
        Index(value = ["workflowState"]),
        Index(value = ["severity"])
    ]
)
data class SecurityFindingEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val fingerprint: String,
    val ruleId: String,
    val title: String,
    val category: String,
    val target: String,
    val severity: String, // CRITICAL, HIGH, MEDIUM, LOW, INFO
    val workflowState: String = "NEW", // NEW, CONFIRMED, ACCEPTED, IN_PROGRESS, FIXED, FALSE_POSITIVE
    val sourceEngine: String,
    val evidence: String,
    val remediation: String,
    val cweId: String = "",
    val owaspRef: String = "",
    val assignee: String = "",
    val firstSeenMs: Long = System.currentTimeMillis(),
    val lastSeenMs: Long = System.currentTimeMillis()
)

@Entity(
    tableName = "security_snapshots",
    indices = [Index(value = ["createdAtMs"])]
)
data class SecuritySnapshotEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val scopeName: String,
    val targetLabel: String,
    val overallScore: Int,
    val confidencePercent: Int,
    val openPortsSummary: String,
    val openHostsCount: Int,
    val openFindingsCount: Int,
    val createdAtMs: Long = System.currentTimeMillis()
)
