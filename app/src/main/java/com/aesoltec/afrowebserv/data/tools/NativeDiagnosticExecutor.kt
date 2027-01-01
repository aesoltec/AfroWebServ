package com.aesoltec.afrowebserv.data.tools

import android.content.Context
import com.aesoltec.afrowebserv.data.security.assessment.AuditScopePolicy
import com.aesoltec.afrowebserv.data.security.assessment.ScopePolicyValidator
import com.aesoltec.afrowebserv.data.security.assessment.ScopeValidationResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import okhttp3.OkHttpClient
import java.util.Locale

@Serializable
internal data class NativeDiagnosticJsonPayload(
    val toolId: String,
    val target: String,
    val summary: String,
    val status: String,
    val items: List<ToolParsedFinding>
)

data class AutonomousAdaptation(
    val effectiveTool: ToolDefinition,
    val effectiveParams: Map<String, String>,
    val wasAdapted: Boolean,
    val adaptationReason: String? = null
)

/**
 * Résout automatiquement le repli vers les moteurs Kotlin Natif autonomes lorsqu'un profil
 * importé déclare REMOTE_SSH (sans serveur SSH configuré) ou LOCAL_BINARY_ARM64 (sans binaire).
 */
object AutonomousToolResolver {

    fun adapt(
        tool: ToolDefinition,
        params: Map<String, String>,
        sshConfigured: Boolean,
        arm64BinaryAvailable: Boolean
    ): AutonomousAdaptation {
        val needsFallback = when (tool.executionMode) {
            ExecutionMode.NATIVE_KOTLIN -> false
            ExecutionMode.REMOTE_SSH -> !sshConfigured
            ExecutionMode.LOCAL_BINARY_ARM64 -> !arm64BinaryAvailable
        }
        if (!needsFallback) {
            return AutonomousAdaptation(tool, params, wasAdapted = false)
        }

        val action = inferNativeAction(tool, params)
        val mergedParams = LinkedHashMap<String, String>(params)

        // Normaliser les alias courants de paramètres pour les profils importés
        if (mergedParams["url"].isNullOrBlank()) {
            val urlCandidate = listOf("endpoint", "uri", "base_url", "site", "web_url")
                .firstNotNullOfOrNull { k -> params[k]?.takeIf { it.isNotBlank() } }
            if (urlCandidate != null) mergedParams["url"] = urlCandidate
        }
        if (mergedParams["target"].isNullOrBlank()) {
            val hostCandidate = listOf("host", "ip", "server", "db_host", "dc_host", "domain")
                .firstNotNullOfOrNull { k -> params[k]?.takeIf { it.isNotBlank() } }
            if (hostCandidate != null) mergedParams["target"] = hostCandidate
        }

        when (action) {
            "tcp_dns_inventory" -> {
                if (mergedParams["target"].isNullOrBlank()) {
                    mergedParams["target"] = "auto"
                    mergedParams["scan_lan"] = "true"
                }
                if (mergedParams["ports"].isNullOrBlank()) {
                    mergedParams["ports"] = when (tool.category) {
                        ToolCategory.INFRASTRUCTURE_AD -> "22,53,88,135,139,389,445,464,636,3268,3269,3389"
                        ToolCategory.BASE_DE_DONNEES -> "3306,5432,6379,1433,1521,27017"
                        ToolCategory.SYSTEME -> "22,80,443,3306,5432,8080,8443,9000"
                        else -> "22,53,80,443,445,3306,5432,6379,8080,8291,8443"
                    }
                }
                mergedParams.putIfAbsent("grab_banners", "true")
                mergedParams.putIfAbsent("reverse_dns", "true")
                mergedParams.putIfAbsent("timeout_ms", "900")
            }
            "web_db_diagnostic" -> {
                mergedParams.putIfAbsent("param_name", "id")
                mergedParams.putIfAbsent("timeout_ms", "6000")
            }
            "web_dir_enum" -> {
                mergedParams.putIfAbsent("timeout_ms", "4000")
            }
            else -> {
                mergedParams.putIfAbsent("timeout_ms", "8000")
                mergedParams.putIfAbsent("follow_redirects", "true")
            }
        }

        val reason = when (tool.executionMode) {
            ExecutionMode.REMOTE_SSH -> "Serveur SSH non configuré — exécution autonome via Kotlin Natif ($action)."
            ExecutionMode.LOCAL_BINARY_ARM64 -> "Binaire ${tool.binaryName.ifBlank { "ARM64" }} absent — exécution autonome via Kotlin Natif ($action)."
            ExecutionMode.NATIVE_KOTLIN -> null
        }

        val adaptedTool = tool.copy(
            executionMode = ExecutionMode.NATIVE_KOTLIN,
            nativeAction = action,
            outputFormat = OutputFormat.JSON
        )
        return AutonomousAdaptation(
            effectiveTool = adaptedTool,
            effectiveParams = mergedParams,
            wasAdapted = true,
            adaptationReason = reason
        )
    }

    internal fun inferNativeAction(tool: ToolDefinition, params: Map<String, String>): String {
        val explicit = tool.nativeAction.trim()
        if (explicit in ToolProfileRepository.SUPPORTED_NATIVE_ACTIONS) return explicit

        val corpus = listOf(tool.id, tool.name, tool.description, tool.commandTemplate)
            .joinToString(" ")
            .lowercase(Locale.ROOT)
        val hasUrl = !params["url"].isNullOrBlank() ||
            !params["endpoint"].isNullOrBlank() ||
            !params["uri"].isNullOrBlank() ||
            !params["base_url"].isNullOrBlank()

        if (hasUrl) {
            return when {
                corpus.contains("dir") || corpus.contains("fuzz") || corpus.contains("enum") ||
                    corpus.contains("wordlist") || corpus.contains("gobuster") || corpus.contains("ffuf") ->
                    "web_dir_enum"
                corpus.contains("sql") || corpus.contains("db") || corpus.contains("sgbd") ||
                    corpus.contains("inject") || corpus.contains("param") || tool.category == ToolCategory.BASE_DE_DONNEES ->
                    "web_db_diagnostic"
                else -> "http_tls_headers"
            }
        }

        return when (tool.category) {
            ToolCategory.WEB_API -> {
                if (corpus.contains("dir") || corpus.contains("fuzz") || corpus.contains("enum")) {
                    "web_dir_enum"
                } else {
                    "http_tls_headers"
                }
            }
            ToolCategory.RESEAU, ToolCategory.INFRASTRUCTURE_AD, ToolCategory.BASE_DE_DONNEES, ToolCategory.SYSTEME ->
                "tcp_dns_inventory"
        }
    }
}

/**
 * Orchestrateur autonome 100 % Kotlin Natif (OkHttp + Coroutines + Socket).
 * Embarque 4 moteurs hors-ligne :
 * 1. `http_tls_headers` : HTTP/TLS, certificats, en-têtes de sécurité, cookies et JWT.
 * 2. `web_dir_enum` : Énumération répertoires/API concurrente (Semaphore 15) depuis wordlists/common.txt.
 * 3. `web_db_diagnostic` : Diagnostic défensif d'erreurs SGBD et variations de latence.
 * 4. `tcp_dns_inventory` : Découverte LAN Wi-Fi, scan TCP concurrent et bannières de services.
 */
class NativeDiagnosticExecutor(
    private val context: Context? = null,
    private val targetValidator: (String, AuditScopePolicy?, Boolean, Boolean) -> ScopeValidationResult =
        { rawTarget, scope, confirmed, resolveDns ->
            ScopePolicyValidator.validateTarget(rawTarget, scope, confirmed, resolveDns)
        }
) : ToolExecutor {

    constructor(
        targetValidator: (String, AuditScopePolicy?, Boolean, Boolean) -> ScopeValidationResult
    ) : this(context = null, targetValidator = targetValidator)

    private val _executionState = MutableStateFlow(ToolExecutionState())
    override val executionState: StateFlow<ToolExecutionState> = _executionState.asStateFlow()

    private val json = Json { prettyPrint = true }

    @Volatile
    private var activeJob: Job? = null

    @Volatile
    private var cancelledByUser: Boolean = false

    override suspend fun execute(
        tool: ToolDefinition,
        validatedParams: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean
    ): ToolExecutionResult = withContext(Dispatchers.IO) {
        cancelledByUser = false
        activeJob = currentCoroutineContext()[Job]
        val startMs = System.currentTimeMillis()
        _executionState.value = ToolExecutionState(
            status = ToolRunStatus.RUNNING,
            progress = 0.05f,
            consoleLines = listOf("[NATIF] Initialisation autonome de ${tool.name}…"),
            startedAtMs = startMs
        )

        val progressUpdater: (Float) -> Unit = { p ->
            _executionState.update { it.copy(progress = p.coerceIn(0.05f, 0.99f)) }
        }

        try {
            val action = tool.nativeAction.ifBlank {
                AutonomousToolResolver.inferNativeAction(tool, validatedParams)
            }
            val payload = when (action) {
                "http_tls_headers" -> NativeWebAndDbAuditEngines.runHttpTlsAndJwtAudit(
                    baseClient = baseClient,
                    tool = tool,
                    params = validatedParams,
                    scopePolicy = scopePolicy,
                    authorizationConfirmed = authorizationConfirmed,
                    targetValidator = targetValidator,
                    appendConsole = ::appendConsole,
                    updateProgress = progressUpdater
                )
                "web_dir_enum" -> NativeWebAndDbAuditEngines.runWebDirectoryEnum(
                    context = context,
                    baseClient = baseClient,
                    tool = tool,
                    params = validatedParams,
                    scopePolicy = scopePolicy,
                    authorizationConfirmed = authorizationConfirmed,
                    targetValidator = targetValidator,
                    appendConsole = ::appendConsole,
                    updateProgress = progressUpdater
                )
                "web_db_diagnostic" -> NativeWebAndDbAuditEngines.runWebDbDiagnostic(
                    baseClient = baseClient,
                    tool = tool,
                    params = validatedParams,
                    scopePolicy = scopePolicy,
                    authorizationConfirmed = authorizationConfirmed,
                    targetValidator = targetValidator,
                    appendConsole = ::appendConsole,
                    updateProgress = progressUpdater
                )
                "tcp_dns_inventory" -> NativeNetworkScannerEngine.runTcpDnsAndLanInventory(
                    tool = tool,
                    params = validatedParams,
                    scopePolicy = scopePolicy,
                    authorizationConfirmed = authorizationConfirmed,
                    targetValidator = targetValidator,
                    appendConsole = ::appendConsole,
                    updateProgress = progressUpdater
                )
                else -> throw IllegalArgumentException("Action native non prise en charge : $action")
            }

            val rawJson = json.encodeToString(payload)
            val finishedMs = System.currentTimeMillis()
            appendConsole("[NATIF] Diagnostic terminé en ${finishedMs - startMs} ms (${payload.items.size} points contrôlés).")
            _executionState.update {
                it.copy(
                    status = ToolRunStatus.COMPLETED,
                    progress = 1f,
                    rawOutput = rawJson,
                    finishedAtMs = finishedMs
                )
            }
            ToolExecutionResult(
                status = ToolRunStatus.COMPLETED,
                rawOutput = rawJson,
                consoleLog = _executionState.value.consoleLines.joinToString("\n"),
                durationMs = finishedMs - startMs
            )
        } catch (ce: CancellationException) {
            val finishedMs = System.currentTimeMillis()
            val status = if (cancelledByUser) ToolRunStatus.CANCELLED else ToolRunStatus.FAILED
            appendConsole("[NATIF] Exécution interrompue.")
            _executionState.update {
                it.copy(
                    status = status,
                    errorMessage = if (cancelledByUser) "Arrêt demandé par l'opérateur." else ce.message,
                    finishedAtMs = finishedMs
                )
            }
            ToolExecutionResult(
                status = status,
                rawOutput = _executionState.value.rawOutput,
                consoleLog = _executionState.value.consoleLines.joinToString("\n"),
                errorMessage = _executionState.value.errorMessage,
                durationMs = finishedMs - startMs
            )
        } catch (ex: Exception) {
            val finishedMs = System.currentTimeMillis()
            val msg = ex.message ?: "Erreur diagnostic natif"
            appendConsole("[ERREUR] $msg")
            _executionState.update {
                it.copy(
                    status = ToolRunStatus.FAILED,
                    errorMessage = msg,
                    finishedAtMs = finishedMs
                )
            }
            ToolExecutionResult(
                status = ToolRunStatus.FAILED,
                rawOutput = _executionState.value.rawOutput,
                consoleLog = _executionState.value.consoleLines.joinToString("\n"),
                errorMessage = msg,
                durationMs = finishedMs - startMs
            )
        } finally {
            activeJob = null
        }
    }

    override fun stop() {
        cancelledByUser = true
        activeJob?.cancel()
    }

    private fun appendConsole(line: String) {
        _executionState.update { current ->
            current.copy(consoleLines = (current.consoleLines + line).takeLast(1500))
        }
    }

    companion object {
        private val baseClient = OkHttpClient()
    }
}
