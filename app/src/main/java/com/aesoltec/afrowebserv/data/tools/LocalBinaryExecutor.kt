package com.aesoltec.afrowebserv.data.tools

import android.content.Context
import com.aesoltec.afrowebserv.data.security.assessment.AuditScopePolicy
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext
import java.io.File
import java.util.concurrent.TimeUnit

/**
 * Moteur 2 : Exécution sécurisée de binaires CLI ARM64 embarqués dans jniLibs (sans root).
 * - Résout uniquement le binaire dans `applicationInfo.nativeLibraryDir`.
 * - Passe les arguments en argv discrets via ProcessBuilder (aucun `sh -c`).
 * - Diffuse stdout/stderr en direct dans [executionState] et gère l'arrêt forcé via [stop].
 */
class LocalBinaryExecutor(private val context: Context) : ToolExecutor {

    private val _executionState = MutableStateFlow(ToolExecutionState())
    override val executionState: StateFlow<ToolExecutionState> = _executionState.asStateFlow()

    @Volatile
    private var currentProcess: Process? = null

    @Volatile
    private var cancelledByUser: Boolean = false

    override suspend fun execute(
        tool: ToolDefinition,
        validatedParams: Map<String, String>,
        scopePolicy: AuditScopePolicy?,
        authorizationConfirmed: Boolean
    ): ToolExecutionResult = withContext(Dispatchers.IO) {
        cancelledByUser = false
        val startMs = System.currentTimeMillis()
        _executionState.value = ToolExecutionState(
            status = ToolRunStatus.RUNNING,
            progress = 0.05f,
            consoleLines = listOf("[ARM64] Préparation du binaire ${tool.binaryName}…"),
            startedAtMs = startMs
        )

        try {
            val binaryFile = resolveSafeNativeBinary(tool.binaryName)
            val templateArgv = CommandTemplateBuilder.buildLocalArgv(tool.commandTemplate, validatedParams)
            val finalArgv = if (templateArgv.isEmpty()) {
                listOf(binaryFile.absolutePath)
            } else {
                listOf(binaryFile.absolutePath) + templateArgv.drop(1)
            }

            appendConsole("[ARM64] Lancement : ${binaryFile.name} (${finalArgv.size - 1} argument(s))")
            val workDir = File(context.cacheDir, "tool_workdir").apply { mkdirs() }
            val pb = ProcessBuilder(finalArgv).apply {
                directory(workDir)
                environment()["HOME"] = workDir.absolutePath
                environment()["TMPDIR"] = workDir.absolutePath
            }

            val process = pb.start()
            currentProcess = process
            _executionState.update { it.copy(progress = 0.2f) }

            val stdoutBuilder = StringBuilder()
            val stderrBuilder = StringBuilder()

            coroutineScope {
                val outReader = async(Dispatchers.IO) {
                    process.inputStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                        lines.forEach { line ->
                            stdoutBuilder.append(line).append('\n')
                            appendConsole(line)
                        }
                    }
                }
                val errReader = async(Dispatchers.IO) {
                    process.errorStream.bufferedReader(Charsets.UTF_8).useLines { lines ->
                        lines.forEach { line ->
                            stderrBuilder.append(line).append('\n')
                            appendConsole("[stderr] $line")
                        }
                    }
                }

                val finishedInTime = process.waitFor(tool.timeoutSeconds.toLong().coerceIn(5L, 300L), TimeUnit.SECONDS)
                if (!finishedInTime) {
                    process.destroy()
                    if (!process.waitFor(2, TimeUnit.SECONDS)) {
                        process.destroyForcibly()
                    }
                    awaitAll(outReader, errReader)
                    throw IllegalStateException("Délai d'exécution expiré (${tool.timeoutSeconds}s) ; processus arrêté.")
                }

                awaitAll(outReader, errReader)
            }

            val exitCode = process.exitValue()
            val finishedMs = System.currentTimeMillis()
            val combinedOutput = buildString {
                append(stdoutBuilder.toString().trimEnd())
                if (stderrBuilder.isNotEmpty()) {
                    if (isNotEmpty()) append("\n")
                    append(stderrBuilder.toString().trimEnd())
                }
            }

            val status = when {
                cancelledByUser -> ToolRunStatus.CANCELLED
                exitCode == 0 -> ToolRunStatus.COMPLETED
                else -> ToolRunStatus.FAILED
            }

            appendConsole("[ARM64] Code de sortie : $exitCode (${finishedMs - startMs} ms)")
            _executionState.update {
                it.copy(
                    status = status,
                    progress = if (status == ToolRunStatus.COMPLETED) 1f else it.progress,
                    rawOutput = combinedOutput,
                    errorMessage = if (status == ToolRunStatus.FAILED) "Code de sortie binaire : $exitCode" else null,
                    finishedAtMs = finishedMs
                )
            }

            ToolExecutionResult(
                status = status,
                rawOutput = combinedOutput,
                consoleLog = _executionState.value.consoleLines.joinToString("\n"),
                errorMessage = _executionState.value.errorMessage,
                durationMs = finishedMs - startMs
            )
        } catch (ce: CancellationException) {
            forceKillCurrentProcess()
            val finishedMs = System.currentTimeMillis()
            _executionState.update {
                it.copy(
                    status = ToolRunStatus.CANCELLED,
                    errorMessage = "Exécution ARM64 annulée.",
                    finishedAtMs = finishedMs
                )
            }
            ToolExecutionResult(
                status = ToolRunStatus.CANCELLED,
                rawOutput = _executionState.value.rawOutput,
                consoleLog = _executionState.value.consoleLines.joinToString("\n"),
                errorMessage = "Exécution ARM64 annulée.",
                durationMs = finishedMs - startMs
            )
        } catch (ex: Exception) {
            forceKillCurrentProcess()
            val finishedMs = System.currentTimeMillis()
            val msg = ex.message ?: "Erreur d'exécution ARM64"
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
            currentProcess = null
        }
    }

    override fun stop() {
        cancelledByUser = true
        appendConsole("[ARM64] Arrêt forcé demandé par l'opérateur…")
        forceKillCurrentProcess()
    }

    private fun forceKillCurrentProcess() {
        val p = currentProcess ?: return
        runCatching {
            p.destroy()
            if (!p.waitFor(400, TimeUnit.MILLISECONDS)) {
                p.destroyForcibly()
            }
        }
    }

    private fun resolveSafeNativeBinary(binaryName: String): File {
        val clean = binaryName.trim()
        require(clean.isNotEmpty() && !clean.contains('/') && !clean.contains('\\') && !clean.contains("..")) {
            "Nom de binaire ARM64 invalide : $binaryName"
        }
        require(Regex("^lib[a-zA-Z0-9_-]+\\.so$").matches(clean)) {
            "Le binaire embarqué doit respecter le nommage jniLibs (ex. liboutil.so)."
        }
        val nativeDir = File(context.applicationInfo.nativeLibraryDir)
        val file = File(nativeDir, clean)
        require(file.exists() && file.isFile) {
            "Binaire $clean absent de ${nativeDir.absolutePath}."
        }
        if (!file.canExecute()) {
            file.setExecutable(true, true)
        }
        return file
    }

    private fun appendConsole(line: String) {
        _executionState.update { current ->
            current.copy(consoleLines = (current.consoleLines + line).takeLast(1500))
        }
    }
}
