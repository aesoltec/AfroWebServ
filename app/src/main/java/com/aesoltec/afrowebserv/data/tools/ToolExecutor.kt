package com.aesoltec.afrowebserv.data.tools

import com.aesoltec.afrowebserv.data.security.assessment.AuditScopePolicy
import kotlinx.coroutines.flow.StateFlow

enum class ToolRunStatus(val labelFr: String) {
    IDLE("Prêt"),
    RUNNING("Exécution en cours"),
    COMPLETED("Terminé"),
    FAILED("Échec"),
    CANCELLED("Arrêté")
}

data class ToolExecutionState(
    val status: ToolRunStatus = ToolRunStatus.IDLE,
    val progress: Float = 0f,
    val consoleLines: List<String> = emptyList(),
    val rawOutput: String = "",
    val errorMessage: String? = null,
    val downloadedArtifactPath: String? = null,
    val startedAtMs: Long = 0L,
    val finishedAtMs: Long? = null
)

data class ToolExecutionResult(
    val status: ToolRunStatus,
    val rawOutput: String,
    val consoleLog: String,
    val errorMessage: String? = null,
    val downloadedArtifactPath: String? = null,
    val durationMs: Long = 0L
)

interface ToolExecutor {
    val executionState: StateFlow<ToolExecutionState>

    suspend fun execute(
        tool: ToolDefinition,
        validatedParams: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean
    ): ToolExecutionResult

    fun stop()
}
