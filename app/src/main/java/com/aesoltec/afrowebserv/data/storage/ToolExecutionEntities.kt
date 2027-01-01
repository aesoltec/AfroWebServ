package com.aesoltec.afrowebserv.data.storage

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "tool_executions",
    indices = [
        Index(value = ["executedAtMs"]),
        Index(value = ["toolId"])
    ]
)
data class ToolExecutionEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0L,
    val toolId: String,
    val toolName: String,
    val category: String,
    val executionMode: String,
    val targetSummary: String,
    val parametersJson: String,
    val status: String,
    val rawOutput: String,
    val structuredReportJson: String,
    val scorePercent: Int,
    val findingsCount: Int,
    val downloadedArtifactPath: String? = null,
    val durationMs: Long = 0L,
    val executedAtMs: Long = System.currentTimeMillis()
)
