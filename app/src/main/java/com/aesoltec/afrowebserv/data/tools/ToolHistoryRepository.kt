package com.aesoltec.afrowebserv.data.tools

import android.content.Context
import com.aesoltec.afrowebserv.data.security.assessment.SarifAndReportExporter
import com.aesoltec.afrowebserv.data.storage.AfroLocalDatabase
import com.aesoltec.afrowebserv.data.storage.ToolExecutionEntity
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

class ToolHistoryRepository(context: Context) {

    private val dao = AfroLocalDatabase.getInstance(context).toolExecutionDao()
    private val json = Json { ignoreUnknownKeys = true }

    fun observeHistory(): Flow<List<ToolExecutionEntity>> = dao.observeRecentExecutions()

    suspend fun saveExecution(
        tool: ToolDefinition,
        parameters: Map<String, String>,
        result: ToolExecutionResult,
        report: ToolStructuredReport
    ): Long = withContext(Dispatchers.IO) {
        val targetSummary = parameters["url"]
            ?: parameters["target"]
            ?: parameters["host"]
            ?: parameters.entries.firstOrNull()?.let { "${it.key}=${it.value}" }
            ?: tool.executionMode.badgeLabel

        val safeRaw = SarifAndReportExporter.redactSecrets(result.rawOutput).take(48_000)
        val reportJson = json.encodeToString(report)
        val paramsJson = SarifAndReportExporter.redactSecrets(json.encodeToString(parameters))

        dao.insert(
            ToolExecutionEntity(
                toolId = tool.id,
                toolName = tool.name,
                category = tool.category.displayName,
                executionMode = tool.executionMode.name,
                targetSummary = targetSummary.take(160),
                parametersJson = paramsJson,
                status = result.status.name,
                rawOutput = safeRaw,
                structuredReportJson = reportJson,
                scorePercent = report.scorePercent,
                findingsCount = report.findings.size,
                downloadedArtifactPath = result.downloadedArtifactPath,
                durationMs = result.durationMs,
                executedAtMs = System.currentTimeMillis()
            )
        )
    }

    fun decodeReport(entity: ToolExecutionEntity): ToolStructuredReport? =
        runCatching { json.decodeFromString(ToolStructuredReport.serializer(), entity.structuredReportJson) }.getOrNull()

    suspend fun deleteExecution(id: Long) = withContext(Dispatchers.IO) {
        dao.deleteById(id)
    }

    suspend fun clearHistory() = withContext(Dispatchers.IO) {
        dao.clearAll()
    }
}
