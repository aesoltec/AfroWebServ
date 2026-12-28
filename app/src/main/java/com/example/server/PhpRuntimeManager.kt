package com.example.server

import android.content.Context
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.File
import java.io.IOException
import java.io.InputStreamReader
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket

enum class PhpRuntimeStatus {
    UNAVAILABLE,
    READY,
    STARTING,
    RUNNING,
    ERROR,
}

data class PhpProbeResult(
    val available: Boolean,
    val abi: String,
    val binaryPath: String,
    val reason: String,
)

data class PhpRuntimeState(
    val status: PhpRuntimeStatus = PhpRuntimeStatus.UNAVAILABLE,
    val port: Int = 0,
    val rootDirPath: String = "",
    val rootLabel: String = "",
    val abi: String = "",
    val binaryPath: String = "",
    val detail: String = "Moteur PHP non vérifié",
)

/**
 * Exécution réelle de PHP 7.4.33 (binaire statique libphp.so repris de /afroClaude/lib/)
 * sur la boucle locale 127.0.0.1 uniquement.
 * Aucune simulation : si le binaire est absent ou bloqué sur l'ABI courant (ex. x86_64),
 * l'état passe honnêtement à UNAVAILABLE ou ERROR.
 */
class PhpRuntimeManager(private val appContext: Context) {
    private val _state = MutableStateFlow(initialState())
    val state: StateFlow<PhpRuntimeState> = _state.asStateFlow()

    @Volatile
    private var process: Process? = null

    @Volatile
    private var activePort: Int = 0

    @Volatile
    private var activeRootPath: String = ""

    private fun initialState(): PhpRuntimeState {
        val probe = probe(appContext)
        return PhpRuntimeState(
            status = if (probe.available) PhpRuntimeStatus.READY else PhpRuntimeStatus.UNAVAILABLE,
            abi = probe.abi,
            binaryPath = probe.binaryPath,
            detail = probe.reason,
        )
    }

    fun refreshProbe() {
        if (process?.isAlive == true && activePort > 0) return
        _state.value = initialState()
    }

    /**
     * Démarre réellement libphp.so -S 127.0.0.1:<port> -t <rootDir> et ne retourne
     * Result.success(port) qu'après connexion TCP confirmée sur le port local.
     */
    suspend fun ensureRunningForRoot(
        rootDir: File,
        rootLabel: String,
        preferredPort: Int = 8090,
    ): Result<Int> = withContext(Dispatchers.IO) {
        synchronized(this@PhpRuntimeManager) {
            val currentProc = process
            if (currentProc != null && currentProc.isAlive &&
                activePort > 0 && activeRootPath == rootDir.canonicalPath
            ) {
                return@withContext Result.success(activePort)
            }
        }

        val probe = probe(appContext)
        if (!probe.available) {
            _state.value = PhpRuntimeState(
                status = PhpRuntimeStatus.UNAVAILABLE,
                abi = probe.abi,
                binaryPath = probe.binaryPath,
                detail = probe.reason,
            )
            return@withContext Result.failure(IOException(probe.reason))
        }

        if (!rootDir.isDirectory) {
            val msg = "Dossier racine introuvable : ${rootDir.absolutePath}"
            _state.value = _state.value.copy(status = PhpRuntimeStatus.ERROR, detail = msg)
            return@withContext Result.failure(IOException(msg))
        }

        stop()

        val port = try {
            findFreeLocalPort(preferredPort.coerceIn(1024, 65400))
        } catch (e: IOException) {
            val msg = "Aucun port local libre pour PHP : ${e.localizedMessage}"
            _state.value = _state.value.copy(status = PhpRuntimeStatus.ERROR, detail = msg)
            return@withContext Result.failure(e)
        }

        val tmpDir = File(appContext.cacheDir, "php_tmp").apply { mkdirs() }
        val sessionsDir = File(appContext.filesDir, "php_sessions").apply { mkdirs() }

        _state.value = PhpRuntimeState(
            status = PhpRuntimeStatus.STARTING,
            port = port,
            rootDirPath = rootDir.canonicalPath,
            rootLabel = rootLabel,
            abi = probe.abi,
            binaryPath = probe.binaryPath,
            detail = "Démarrage PHP 7.4 sur 127.0.0.1:$port ($rootLabel)…",
        )

        val pb = ProcessBuilder(
            probe.binaryPath,
            "-d", "session.save_path=${sessionsDir.absolutePath}",
            "-d", "sys_temp_dir=${tmpDir.absolutePath}",
            "-d", "upload_tmp_dir=${tmpDir.absolutePath}",
            "-d", "display_errors=0",
            "-d", "log_errors=1",
            "-d", "session.cookie_httponly=1",
            "-d", "session.cookie_samesite=Strict",
            "-d", "memory_limit=256M",
            "-d", "max_execution_time=300",
            "-S", "127.0.0.1:$port",
            "-t", rootDir.canonicalPath,
        ).redirectErrorStream(true)

        val started = try {
            pb.start()
        } catch (e: Exception) {
            val msg = "Exécution libphp.so refusée : ${e.localizedMessage ?: e.javaClass.simpleName}"
            _state.value = _state.value.copy(status = PhpRuntimeStatus.ERROR, port = 0, detail = msg)
            return@withContext Result.failure(IOException(msg, e))
        }

        val lastOutput = StringBuilder()
        Thread {
            runCatching {
                BufferedReader(InputStreamReader(started.inputStream)).use { reader ->
                    var line: String?
                    while (reader.readLine().also { line = it } != null) {
                        val safe = line.orEmpty().trim()
                        if (safe.isNotEmpty()) {
                            synchronized(lastOutput) {
                                lastOutput.setLength(0)
                                lastOutput.append(safe.take(180))
                            }
                        }
                    }
                }
            }
            val code = runCatching { started.waitFor() }.getOrDefault(-1)
            synchronized(this@PhpRuntimeManager) {
                if (process === started) {
                    process = null
                    activePort = 0
                    activeRootPath = ""
                    val tail = synchronized(lastOutput) { lastOutput.toString() }
                    val msg = if (tail.isNotBlank()) "PHP arrêté (code $code) : $tail" else "PHP arrêté (code $code)"
                    _state.value = _state.value.copy(
                        status = PhpRuntimeStatus.ERROR,
                        port = 0,
                        detail = msg,
                    )
                }
            }
        }.apply {
            isDaemon = true
            name = "afro-php-stdout"
            start()
        }

        synchronized(this@PhpRuntimeManager) {
            process = started
            activePort = port
            activeRootPath = rootDir.canonicalPath
        }

        // Vérification TCP réelle avant d'annoncer que le moteur répond
        val ready = waitForTcp("127.0.0.1", port, started, attempts = 80)
        if (!ready) {
            val tail = synchronized(lastOutput) { lastOutput.toString() }
            stop()
            val msg = if (tail.isNotBlank()) "PHP ne répond pas : $tail" else "PHP ne répond pas sur 127.0.0.1:$port"
            _state.value = _state.value.copy(status = PhpRuntimeStatus.ERROR, port = 0, detail = msg)
            return@withContext Result.failure(IOException(msg))
        }

        _state.value = PhpRuntimeState(
            status = PhpRuntimeStatus.RUNNING,
            port = port,
            rootDirPath = rootDir.canonicalPath,
            rootLabel = rootLabel,
            abi = probe.abi,
            binaryPath = probe.binaryPath,
            detail = "PHP 7.4.33 actif • 127.0.0.1:$port ($rootLabel)",
        )
        Result.success(port)
    }

    fun stop() {
        val old: Process?
        synchronized(this) {
            old = process
            process = null
            activePort = 0
            activeRootPath = ""
        }
        old?.destroy()
        refreshProbe()
    }

    private fun waitForTcp(host: String, port: Int, proc: Process, attempts: Int): Boolean {
        repeat(attempts) {
            if (!proc.isAlive) return false
            try {
                Socket().use { socket ->
                    socket.connect(InetSocketAddress(host, port), 150)
                    return true
                }
            } catch (_: IOException) {
                try {
                    Thread.sleep(100L)
                } catch (_: InterruptedException) {
                    return false
                }
            }
        }
        return false
    }

    private fun findFreeLocalPort(from: Int): Int {
        for (p in from..(from + 60).coerceAtMost(65535)) {
            try {
                ServerSocket().use { s ->
                    s.reuseAddress = true
                    s.bind(InetSocketAddress("127.0.0.1", p))
                    return p
                }
            } catch (_: IOException) {
                // occupied, continue
            }
        }
        throw IOException("aucun port TCP libre entre $from et ${(from + 60).coerceAtMost(65535)}")
    }

    companion object {
        fun probe(context: Context): PhpProbeResult {
            val abis = Build.SUPPORTED_ABIS.orEmpty()
            val primaryAbi = abis.firstOrNull().orEmpty().ifBlank { "inconnu" }
            val nativeDir = context.applicationInfo.nativeLibraryDir
            if (nativeDir.isNullOrBlank()) {
                return PhpProbeResult(
                    available = false,
                    abi = primaryAbi,
                    binaryPath = "",
                    reason = "Répertoire natif introuvable (ABI : $primaryAbi) — mode statique HTTP 501.",
                )
            }
            val bin = File(nativeDir, "libphp.so")
            if (!bin.isFile) {
                return PhpProbeResult(
                    available = false,
                    abi = primaryAbi,
                    binaryPath = bin.absolutePath,
                    reason = "libphp.so non extrait pour $primaryAbi (binaire ARM/ARM64 uniquement) — mode statique HTTP 501.",
                )
            }
            if (!bin.canExecute()) {
                return PhpProbeResult(
                    available = false,
                    abi = primaryAbi,
                    binaryPath = bin.absolutePath,
                    reason = "libphp.so présent mais non exécutable (restriction SELinux/extraction).",
                )
            }
            return PhpProbeResult(
                available = true,
                abi = primaryAbi,
                binaryPath = bin.absolutePath,
                reason = "PHP 7.4.33 prêt ($primaryAbi) • boucle locale 127.0.0.1 uniquement",
            )
        }
    }
}
