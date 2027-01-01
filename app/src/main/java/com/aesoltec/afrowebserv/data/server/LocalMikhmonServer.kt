package com.aesoltec.afrowebserv.data.server

import android.content.Context
import android.util.Log
import com.aesoltec.afrowebserv.data.network.NetsUtil
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File
import java.net.ServerSocket
import java.net.URLEncoder
import java.security.SecureRandom

enum class ServerEngineMode {
    NATIVE_PHP,
    EMBEDDED_KOTLIN
}

data class ServerLogEntry(
    val timestamp: String,
    val clientIp: String,
    val method: String,
    val path: String,
    val statusCode: Int
)

data class LocalServerStatus(
    val isRunning: Boolean = false,
    val isStarting: Boolean = false,
    val host: String = "127.0.0.1",
    val port: Int = 8080,
    val exposeOnLan: Boolean = false,
    val lanIp: String? = null,
    val requestsServed: Long = 0L,
    val installedApps: List<String> = emptyList(),
    val hasWeakMikhmonPassword: Boolean = false,
    val engineMode: ServerEngineMode = ServerEngineMode.EMBEDDED_KOTLIN,
    val hasNativePhpBinary: Boolean = false,
    val logs: List<ServerLogEntry> = emptyList(),
    val lastError: String? = null,
    val lanToken: String = ""
) {
    val baseUrl: String get() = "http://127.0.0.1:$port"
    val lanUrl: String? get() = if (exposeOnLan && !lanIp.isNullOrBlank()) "http://$lanIp:$port" else null
}

object LocalMikhmonServer {
    private const val TAG = "LocalMikhmonServer"
    private const val PREFS_NAME = "afro_local_server_prefs"

    private val _status = MutableStateFlow(LocalServerStatus())
    val status: StateFlow<LocalServerStatus> = _status.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val lock = Any()
    private val phpRuntime = PhpRuntimeManager(TAG)
    private val httpServer = EmbeddedHttpServer(TAG)
    private val fallbackRouter = MikhmonFallbackRouter(PREFS_NAME, httpServer) { _status.value }

    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var startJob: Job? = null
    @Volatile
    private var nativePhpProcess: Process? = null
    @Volatile
    private var userStopped = false
    private var firstCrashTimeMs = 0L
    private var crashCount = 0
    private var appContext: Context? = null

    private val sessionLanToken: String by lazy {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val rnd = SecureRandom()
        buildString(10) { repeat(10) { append(alphabet[rnd.nextInt(alphabet.length)]) } }
    }

    fun start(
        context: Context,
        preferredPort: Int? = null,
        exposeOnLan: Boolean? = null
    ) {
        val ctx = context.applicationContext
        appContext = ctx
        val prefs = ctx.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val desiredPort = preferredPort ?: prefs.getInt("preferred_port", 8080)
        val lanEnabled = exposeOnLan ?: prefs.getBoolean("expose_on_lan", false)
        if (preferredPort != null) prefs.edit().putInt("preferred_port", preferredPort).apply()
        if (exposeOnLan != null) prefs.edit().putBoolean("expose_on_lan", exposeOnLan).apply()

        synchronized(lock) {
            userStopped = false
            val phpActive = nativePhpProcess?.isAlive == true
            val kotlinActive = serverSocket != null && serverSocket?.isClosed == false && acceptJob?.isActive == true
            val current = _status.value
            if ((phpActive || kotlinActive) && current.exposeOnLan == lanEnabled && (preferredPort == null || current.port == preferredPort)) {
                refreshInstalledApps(ctx)
                return
            }
            if (startJob?.isActive == true && current.exposeOnLan == lanEnabled && (preferredPort == null || current.port == preferredPort)) {
                return
            }
            stopLocked(markUserStopped = false)
            _status.update {
                it.copy(
                    isStarting = true,
                    exposeOnLan = lanEnabled,
                    lastError = null
                )
            }
            startJob = scope.launch {
                startInternal(ctx, desiredPort, lanEnabled)
            }
        }
    }

    private suspend fun startInternal(ctx: Context, desiredPort: Int, lanEnabled: Boolean) {
        try {
            val htdocsDir = File(ctx.filesDir, "htdocs").apply { mkdirs() }
            PhpHtdocsInstaller.installAndPatch(ctx, htdocsDir)
        } catch (e: Exception) {
            Log.e(TAG, "Htdocs install failed: ${e.message}", e)
            _status.update {
                it.copy(
                    isRunning = false,
                    isStarting = false,
                    lastError = "Installation impossible : ${e.message}"
                )
            }
            return
        }

        if (userStopped) {
            _status.update { it.copy(isStarting = false) }
            return
        }

        val phpBin = phpRuntime.findNativePhpBinary(ctx)
        val hasNativeBinary = phpBin != null
        val bindHost = if (lanEnabled) "0.0.0.0" else "127.0.0.1"
        val detectedLanIp = NetsUtil.getLocalNetworks().firstOrNull { !it.isVpn }?.ip
        val installed = scanInstalledApps(ctx)
        val hasWeak = PhpHtdocsInstaller.listSites(File(ctx.filesDir, "htdocs")).any {
            PhpHtdocsInstaller.hasWeakDefaultPassword(it)
        }

        if (phpBin != null) {
            val started = phpRuntime.startNativePhp(
                ctx = ctx,
                scope = scope,
                phpBin = phpBin,
                bindHost = bindHost,
                desiredPort = desiredPort,
                lanEnabled = lanEnabled,
                sessionLanToken = sessionLanToken,
                isStopped = { userStopped },
                registerProcess = { proc ->
                    synchronized(lock) {
                        if (userStopped) {
                            _status.update { it.copy(isStarting = false) }
                            false
                        } else {
                            nativePhpProcess = proc
                            true
                        }
                    }
                },
                clearProcessIfSame = { proc ->
                    synchronized(lock) {
                        if (nativePhpProcess === proc) nativePhpProcess = null
                    }
                },
                isCurrentProcess = { proc -> nativePhpProcess === proc },
                onAccessLog = { entry ->
                    _status.update { st ->
                        st.copy(
                            requestsServed = st.requestsServed + 1,
                            logs = (listOf(entry) + st.logs).take(120)
                        )
                    }
                },
                onErrorLog = { entry ->
                    _status.update { st ->
                        st.copy(logs = (listOf(entry) + st.logs).take(120))
                    }
                },
                onExit = { proc, exitCode, tail ->
                    handleNativePhpExit(ctx, proc, exitCode, tail, desiredPort, lanEnabled)
                }
            )

            if (started != null) {
                _status.update {
                    it.copy(
                        isRunning = true,
                        isStarting = false,
                        host = bindHost,
                        port = started.port,
                        exposeOnLan = lanEnabled,
                        lanIp = detectedLanIp,
                        installedApps = installed,
                        hasWeakMikhmonPassword = hasWeak,
                        engineMode = ServerEngineMode.NATIVE_PHP,
                        hasNativePhpBinary = true,
                        lastError = null,
                        lanToken = if (lanEnabled) sessionLanToken else ""
                    )
                }
                return
            }
            if (userStopped) {
                _status.update { it.copy(isStarting = false) }
                return
            }
        }

        // Fallback to embedded Kotlin server only when native libphp.so is unavailable (e.g., x86_64 emulator)
        val (bound, lastBindErr) = httpServer.bindAvailableSocket(bindHost, desiredPort)
        if (bound == null) {
            val errMsg = lastBindErr?.message ?: "Impossible de lier $bindHost:$desiredPort"
            Log.e(TAG, "Start failed: $errMsg")
            _status.update {
                it.copy(
                    isRunning = false,
                    isStarting = false,
                    host = bindHost,
                    exposeOnLan = lanEnabled,
                    lanIp = detectedLanIp,
                    installedApps = installed,
                    hasWeakMikhmonPassword = hasWeak,
                    engineMode = ServerEngineMode.EMBEDDED_KOTLIN,
                    hasNativePhpBinary = hasNativeBinary,
                    lastError = errMsg
                )
            }
            return
        }

        synchronized(lock) {
            if (userStopped) {
                runCatching { bound.socket.close() }
                _status.update { it.copy(isStarting = false) }
                return
            }
            serverSocket = bound.socket
            acceptJob = scope.launch {
                val ss = bound.socket
                while (isActive && !ss.isClosed) {
                    try {
                        val client = ss.accept()
                        launch {
                            httpServer.handleClient(
                                socket = client,
                                sessionLanToken = sessionLanToken,
                                route = { req -> fallbackRouter.routeRequest(req, ctx, sessionLanToken) },
                                onLog = { logItem ->
                                    _status.update {
                                        it.copy(
                                            requestsServed = it.requestsServed + 1,
                                            logs = (listOf(logItem) + it.logs).take(120)
                                        )
                                    }
                                }
                            )
                        }
                    } catch (e: Exception) {
                        if (!ss.isClosed) Log.w(TAG, "Accept error: ${e.message}")
                    }
                }
            }
        }

        _status.update {
            it.copy(
                isRunning = true,
                isStarting = false,
                host = bindHost,
                port = bound.port,
                exposeOnLan = lanEnabled,
                lanIp = detectedLanIp,
                installedApps = installed,
                hasWeakMikhmonPassword = hasWeak,
                engineMode = ServerEngineMode.EMBEDDED_KOTLIN,
                hasNativePhpBinary = hasNativeBinary,
                lastError = null,
                lanToken = if (lanEnabled) sessionLanToken else ""
            )
        }
    }

    private fun handleNativePhpExit(
        ctx: Context,
        deadProc: Process,
        exitCode: Int,
        lastOutput: String,
        desiredPort: Int,
        lanEnabled: Boolean
    ) {
        synchronized(lock) {
            if (nativePhpProcess !== deadProc) return
            nativePhpProcess = null
            if (userStopped) {
                _status.update { it.copy(isRunning = false, isStarting = false) }
                return
            }
            val (windowStart, nextCount, shouldRestart) = phpRuntime.shouldRestartAfterCrash(firstCrashTimeMs, crashCount)
            firstCrashTimeMs = windowStart
            crashCount = nextCount
            if (!shouldRestart) {
                val tail = lastOutput.lines().lastOrNull { it.isNotBlank() }.orEmpty()
                _status.update {
                    it.copy(
                        isRunning = false,
                        isStarting = false,
                        lastError = "PHP s'est arrêté (code $exitCode) $tail".trim()
                    )
                }
                return
            }
            _status.update {
                it.copy(
                    isRunning = false,
                    isStarting = true,
                    lastError = "Serveur interrompu, redémarrage…"
                )
            }
            startJob = scope.launch {
                delay(1000)
                if (!userStopped && nativePhpProcess == null) {
                    startInternal(ctx, desiredPort, lanEnabled)
                }
            }
        }
    }

    fun stop() {
        synchronized(lock) {
            stopLocked(markUserStopped = true)
        }
    }

    private fun stopLocked(markUserStopped: Boolean) {
        if (markUserStopped) userStopped = true
        startJob?.cancel()
        startJob = null
        phpRuntime.terminateProcess(nativePhpProcess)
        nativePhpProcess = null
        try {
            serverSocket?.close()
        } catch (_: Exception) { }
        serverSocket = null
        acceptJob?.cancel()
        acceptJob = null
        _status.update { it.copy(isRunning = false, isStarting = false) }
    }

    fun restart(context: Context, preferredPort: Int? = null, exposeOnLan: Boolean? = null) {
        stop()
        start(context, preferredPort = preferredPort, exposeOnLan = exposeOnLan)
    }

    fun clearLogs() {
        _status.update { it.copy(logs = emptyList()) }
    }

    fun refreshInstalledApps(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        val lanIp = NetsUtil.getLocalNetworks().firstOrNull { !it.isVpn }?.ip
        val htdocs = File(ctx.filesDir, "htdocs")
        val hasWeak = PhpHtdocsInstaller.listSites(htdocs).any {
            PhpHtdocsInstaller.hasWeakDefaultPassword(it)
        }
        _status.update {
            it.copy(
                installedApps = scanInstalledApps(ctx),
                hasWeakMikhmonPassword = hasWeak,
                lanIp = lanIp
            )
        }
    }

    fun mikhmonAdminUrlForInstance(instanceNameOrId: String): String {
        val base = _status.value.baseUrl
        val candidate = when {
            instanceNameOrId.equals("mikhmon_v7135", ignoreCase = true) ||
                instanceNameOrId.equals("Mikhmon v7135", ignoreCase = true) -> "mikhmon-v7135"
            else -> instanceNameOrId
        }
        val htdocs = appContext?.let { File(it.filesDir, "htdocs") }
        val resolvedFolder = if (htdocs != null && htdocs.isDirectory) {
            val sites = PhpHtdocsInstaller.listSites(htdocs)
            sites.firstOrNull { it.name.equals(candidate, ignoreCase = true) }?.name
                ?: sites.firstOrNull()?.name
                ?: candidate
        } else {
            candidate
        }
        val slug = URLEncoder.encode(resolvedFolder, "UTF-8").replace("+", "%20")
        return "$base/$slug/"
    }

    private fun scanInstalledApps(context: Context): List<String> {
        val root = File(context.filesDir, "htdocs")
        val phpSites = PhpHtdocsInstaller.listSites(root).map { it.name }
        if (phpSites.isNotEmpty()) return phpSites
        val folders = if (root.exists() && root.isDirectory) {
            root.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.map { it.name }
                ?.sorted()
                ?: emptyList()
        } else {
            emptyList()
        }
        return (listOf("MIKHMON-AIO", "mikhmon-v3", "mikhmon-v7112", "mikhmon-v7135") + folders).distinct()
    }
}
