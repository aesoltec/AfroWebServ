package com.aesoltec.afrowebserv.data.server

import android.content.Context
import android.util.Log
import com.aesoltec.afrowebserv.BuildConfig
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.routeros.HotspotUser
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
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
import org.json.JSONArray
import org.json.JSONObject
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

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

private data class HttpRequest(
    val method: String,
    val rawPath: String,
    val path: String,
    val queryParams: Map<String, String>,
    val headers: Map<String, String>,
    val bodyParams: Map<String, String>,
    val clientIp: String
)

private data class HttpResponse(
    val statusCode: Int,
    val statusText: String,
    val contentType: String,
    val body: ByteArray,
    val extraHeaders: Map<String, String> = emptyMap()
)

private data class GeneratedBatchCache(
    val priceLabel: String,
    val vouchers: List<HotspotUser>
)

private data class MikhmonThemePalette(
    val id: String,
    val label: String,
    val bg: String,
    val surface: String,
    val cardBorder: String,
    val text: String,
    val muted: String,
    val navBg: String,
    val accent: String
)

object LocalMikhmonServer {
    private const val TAG = "LocalMikhmonServer"
    private const val MAX_BODY_BYTES = 2 * 1024 * 1024
    private const val PREFS_NAME = "afro_local_server_prefs"

    private val _status = MutableStateFlow(LocalServerStatus())
    val status: StateFlow<LocalServerStatus> = _status.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val lock = Any()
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
    private val lastGeneratedBatches = ConcurrentHashMap<String, GeneratedBatchCache>()
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.ROOT)
    private val phpAccessRegex = Regex("""(\[?[:\da-fA-F.]+\]?):\d+\s+\[(\d+)\]:\s+(\w+)\s+(.*)""")
    private val sessionLanToken: String by lazy {
        val alphabet = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
        val rnd = SecureRandom()
        buildString(10) { repeat(10) { append(alphabet[rnd.nextInt(alphabet.length)]) } }
    }

    private val THEMES = listOf(
        MikhmonThemePalette("dark", "Dark", "#25292d", "#2e3338", "#3d444b", "#f1f3f5", "#adb5bd", "#1d2124", "#00a65a"),
        MikhmonThemePalette("blue", "Blue", "#ecf0f5", "#ffffff", "#d2d6de", "#222d32", "#6c757d", "#3c8dbc", "#367fa9"),
        MikhmonThemePalette("green", "Green", "#f1f6f3", "#ffffff", "#d6e4dc", "#143025", "#5c756b", "#0B6E4F", "#17a673"),
        MikhmonThemePalette("light", "Light", "#f4f6f9", "#ffffff", "#dee2e6", "#212529", "#6c757d", "#343a40", "#007bff"),
        MikhmonThemePalette("pink", "Pink", "#fdf4f7", "#ffffff", "#f1d3de", "#381825", "#8a6070", "#d81b60", "#ad1457")
    )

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

        val phpBin = File(ctx.applicationInfo.nativeLibraryDir, "libphp.so")
        val hasNativeBinary = phpBin.exists() && (phpBin.canExecute() || phpBin.setExecutable(true))
        val bindHost = if (lanEnabled) "0.0.0.0" else "127.0.0.1"
        val detectedLanIp = NetsUtil.getLocalNetworks().firstOrNull { !it.isVpn }?.ip
        val installed = scanInstalledApps(ctx)
        val hasWeak = PhpHtdocsInstaller.listSites(File(ctx.filesDir, "htdocs")).any {
            PhpHtdocsInstaller.hasWeakDefaultPassword(it)
        }

        if (hasNativeBinary) {
            val htdocsDir = File(ctx.filesDir, "htdocs").apply { mkdirs() }
            val tmpDir = File(ctx.cacheDir, "tmp").apply { mkdirs() }
            val sessionsDir = File(ctx.filesDir, "sessions").apply { mkdirs() }
            val candidatePorts = (listOf(desiredPort) + (8080..8099)).distinct()

            for (p in candidatePorts) {
                if (userStopped) {
                    _status.update { it.copy(isStarting = false) }
                    return
                }
                if (!isPortAvailable(bindHost, p)) continue
                try {
                    val cmd = mutableListOf(
                        phpBin.absolutePath,
                        "-d", "session.save_path=${sessionsDir.absolutePath}",
                        "-d", "sys_temp_dir=${tmpDir.absolutePath}",
                        "-d", "upload_tmp_dir=${tmpDir.absolutePath}",
                        "-d", "display_errors=0",
                        "-d", "log_errors=1",
                        "-d", "session.cookie_httponly=1",
                        "-d", "session.cookie_samesite=Strict",
                        "-d", "memory_limit=256M",
                        "-d", "max_execution_time=300",
                        "-S", "$bindHost:$p",
                        "-t", htdocsDir.absolutePath
                    )
                    if (lanEnabled) {
                        val guardFile = File(ctx.filesDir, "lan_guard.php")
                        guardFile.writeText(
                            """<?php
${'$'}rawUri = ${'$'}_SERVER['REQUEST_URI'] ?? '/';
${'$'}path = parse_url(${'$'}rawUri, PHP_URL_PATH) ?: '/';
${'$'}decoded = rawurldecode(${'$'}path);
${'$'}lower = strtolower(${'$'}decoded);
${'$'}ip = ${'$'}_SERVER['REMOTE_ADDR'] ?? '';
${'$'}clean = preg_replace('/^::ffff:/', '', trim(${'$'}ip));
${'$'}isLoopback = (${'$'}clean === '127.0.0.1' || ${'$'}clean === '::1');
if (!${'$'}isLoopback) {
    ${'$'}expected = getenv('AFRO_LAN_TOKEN') ?: '';
    ${'$'}q = trim(${'$'}_GET['token'] ?? '');
    ${'$'}h = trim(${'$'}_SERVER['HTTP_X_AFRO_TOKEN'] ?? '');
    ${'$'}c = trim(${'$'}_COOKIE['afro_lan_token'] ?? '');
    if (${'$'}expected !== '' && hash_equals(${'$'}expected, ${'$'}q)) {
        setcookie('afro_lan_token', ${'$'}expected, ['path' => '/', 'httponly' => true, 'samesite' => 'Strict']);
        ${'$'}params = ${'$'}_GET;
        unset(${'$'}params['token']);
        ${'$'}qs = http_build_query(${'$'}params);
        ${'$'}dest = ${'$'}path . (${'$'}qs !== '' ? '?' . ${'$'}qs : '');
        header('Location: ' . ${'$'}dest, true, 302);
        return true;
    }
    if (${'$'}expected === '' || (!hash_equals(${'$'}expected, ${'$'}h) && !hash_equals(${'$'}expected, ${'$'}c))) {
        http_response_code(401);
        header('Content-Type: text/html; charset=utf-8');
        echo '<!doctype html><html lang="fr"><meta charset="utf-8"><title>Accès LAN protégé</title><body style="font-family:sans-serif;padding:24px;"><h2>Accès LAN protégé</h2><p>Ajoutez <code>?token=&lt;jeton&gt;</code> (visible dans AfroWebServ &rarr; Serveur Web) pour accéder au serveur depuis le Wi-Fi.</p></body></html>';
        return true;
    }
}
${'$'}blockedPath = (strpos(${'$'}lower, '..') !== false)
    || preg_match('#(^|/)(include|sessions|travail|router_backups)(/|${'$'})#', ${'$'}lower)
    || preg_match('#(^|/)\.[^/]+#', ${'$'}lower)
    || preg_match('#\.(env|sql|sqlite|sqlite3|db|bak|log|zip|rsc|aws|ini|pem|key)${'$'}#', ${'$'}lower);
if (${'$'}blockedPath) {
    http_response_code(403);
    header('Content-Type: text/plain; charset=utf-8');
    echo 'Forbidden';
    return true;
}
return false;
""",
                            Charsets.UTF_8
                        )
                        cmd.add(guardFile.absolutePath)
                    }
                    val pb = ProcessBuilder(cmd).directory(htdocsDir).redirectErrorStream(true)
                    pb.environment()["TMPDIR"] = tmpDir.absolutePath
                    if (lanEnabled) {
                        pb.environment()["AFRO_LAN_TOKEN"] = sessionLanToken
                    }
                    val proc = pb.start()

                    synchronized(lock) {
                        if (userStopped) {
                            proc.destroy()
                            _status.update { it.copy(isStarting = false) }
                            return
                        }
                        nativePhpProcess = proc
                    }

                    val logTail = StringBuilder()
                    scope.launch {
                        try {
                            proc.inputStream.bufferedReader().use { reader ->
                                var line = reader.readLine()
                                while (line != null) {
                                    if (logTail.length > 512) logTail.delete(0, logTail.length - 256)
                                    logTail.append(line).append('\n')
                                    val accessEntry = parsePhpLogLine(line)
                                    if (accessEntry != null) {
                                        _status.update { st ->
                                            st.copy(
                                                requestsServed = st.requestsServed + 1,
                                                logs = (listOf(accessEntry) + st.logs).take(120)
                                            )
                                        }
                                    } else if (
                                        line.contains("PHP Fatal error", ignoreCase = true) ||
                                        line.contains("PHP Parse error", ignoreCase = true) ||
                                        line.contains("PHP Warning", ignoreCase = true) ||
                                        line.contains("Failed to listen", ignoreCase = true)
                                    ) {
                                        Log.e(TAG, line)
                                        val errEntry = ServerLogEntry(
                                            timestamp = timeFormat.format(Date()),
                                            clientIp = "127.0.0.1",
                                            method = "PHP",
                                            path = line.trim().take(180),
                                            statusCode = 500
                                        )
                                        _status.update { st ->
                                            st.copy(logs = (listOf(errEntry) + st.logs).take(120))
                                        }
                                    }
                                    line = reader.readLine()
                                }
                            }
                        } catch (_: Exception) { }
                    }

                    var ready = false
                    for (attempt in 0 until 60) {
                        if (userStopped || nativePhpProcess !== proc || !proc.isAlive) break
                        try {
                            Socket().use { sock ->
                                sock.connect(InetSocketAddress("127.0.0.1", p), 300)
                            }
                            ready = true
                            break
                        } catch (_: Exception) {
                            delay(100)
                        }
                    }

                    if (ready && nativePhpProcess === proc && !userStopped) {
                        _status.update {
                            it.copy(
                                isRunning = true,
                                isStarting = false,
                                host = bindHost,
                                port = p,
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

                        scope.launch {
                            val exitCode = runCatching { proc.waitFor() }.getOrDefault(-1)
                            handleNativePhpExit(ctx, proc, exitCode, logTail.toString().trim(), desiredPort, lanEnabled)
                        }
                        return
                    } else {
                        proc.destroy()
                        synchronized(lock) {
                            if (nativePhpProcess === proc) nativePhpProcess = null
                        }
                    }
                } catch (e: Exception) {
                    Log.w(TAG, "Native PHP start error on $bindHost:$p: ${e.message}")
                }
            }
        }

        // Fallback to embedded Kotlin server only when native libphp.so is unavailable (e.g., x86_64 emulator)
        var boundSocket: ServerSocket? = null
        var boundPort = desiredPort
        var lastBindErr: Exception? = null
        val candidatePorts = (listOf(desiredPort) + (8080..8099)).distinct()

        for (p in candidatePorts) {
            try {
                val ss = ServerSocket(p, 50, InetAddress.getByName(bindHost)).apply {
                    reuseAddress = true
                }
                boundSocket = ss
                boundPort = p
                break
            } catch (e: Exception) {
                lastBindErr = e
            }
        }

        if (boundSocket == null) {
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
                runCatching { boundSocket.close() }
                _status.update { it.copy(isStarting = false) }
                return
            }
            serverSocket = boundSocket
            acceptJob = scope.launch {
                val ss = boundSocket
                while (isActive && !ss.isClosed) {
                    try {
                        val client = ss.accept()
                        launch {
                            handleClient(client, ctx)
                        }
                    } catch (e: Exception) {
                        if (!ss.isClosed) {
                            Log.w(TAG, "Accept error: ${e.message}")
                        }
                    }
                }
            }
        }

        _status.update {
            it.copy(
                isRunning = true,
                isStarting = false,
                host = bindHost,
                port = boundPort,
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
            val now = android.os.SystemClock.elapsedRealtime()
            if (now - firstCrashTimeMs > 60_000L) {
                firstCrashTimeMs = now
                crashCount = 0
            }
            crashCount++
            if (crashCount > 3) {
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

    private fun parsePhpLogLine(line: String): ServerLogEntry? {
        val m = phpAccessRegex.find(line)
        if (m != null) {
            return ServerLogEntry(
                timestamp = timeFormat.format(Date()),
                clientIp = m.groupValues[1],
                method = m.groupValues[3],
                path = m.groupValues[4].trim(),
                statusCode = m.groupValues[2].toIntOrNull() ?: 200
            )
        }
        return null
    }

    fun stop() {
        synchronized(lock) {
            stopLocked(markUserStopped = true)
        }
    }

    private fun stopLocked(markUserStopped: Boolean) {
        if (markUserStopped) {
            userStopped = true
        }
        startJob?.cancel()
        startJob = null
        try {
            nativePhpProcess?.let { proc ->
                proc.destroy()
                if (proc.isAlive) proc.destroyForcibly()
            }
        } catch (_: Exception) { }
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

    /**
     * Opens the Mikhmon instance on 127.0.0.1 at its folder root (e.g. /MIKHMON-AIO/),
     * matching the original AfroWebServ -> Mikhmon PHP login & session workflow.
     */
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

    private fun isPortAvailable(host: String, port: Int): Boolean {
        return try {
            ServerSocket().use { ss ->
                ss.reuseAddress = true
                ss.bind(InetSocketAddress(host, port))
                true
            }
        } catch (_: Exception) {
            false
        }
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

    private suspend fun handleClient(socket: Socket, context: Context) {
        socket.use { sock ->
            try {
                sock.soTimeout = 12_000
                val clientIp = sock.inetAddress?.hostAddress ?: "127.0.0.1"
                val input = BufferedInputStream(sock.getInputStream())
                val request = parseHttpRequest(input, clientIp) ?: return

                val baseResp = routeRequest(request, context)
                val response = attachLanCookieIfQueryAuth(request, baseResp)
                val logItem = ServerLogEntry(
                    timestamp = timeFormat.format(Date()),
                    clientIp = clientIp,
                    method = request.method,
                    path = request.rawPath,
                    statusCode = response.statusCode
                )
                _status.update {
                    it.copy(
                        requestsServed = it.requestsServed + 1,
                        logs = (listOf(logItem) + it.logs).take(120)
                    )
                }

                val out = sock.getOutputStream()
                val headerSb = StringBuilder()
                headerSb.append("HTTP/1.1 ${response.statusCode} ${response.statusText}\r\n")
                headerSb.append("Server: AfroWebServ/${BuildConfig.VERSION_NAME} (Android; Mikhmon-Runtime)\r\n")
                headerSb.append("Content-Type: ${response.contentType}\r\n")
                headerSb.append("Content-Length: ${response.body.size}\r\n")
                headerSb.append("Connection: close\r\n")
                for ((k, v) in response.extraHeaders) {
                    headerSb.append("$k: $v\r\n")
                }
                headerSb.append("\r\n")
                out.write(headerSb.toString().toByteArray(Charsets.US_ASCII))
                if (request.method != "HEAD") {
                    out.write(response.body)
                }
                out.flush()
            } catch (e: Exception) {
                Log.w(TAG, "Client error: ${e.message}")
            }
        }
    }

    private fun parseHttpRequest(input: BufferedInputStream, clientIp: String): HttpRequest? {
        val requestLine = readAsciiLine(input) ?: return null
        if (requestLine.isBlank()) return null
        val parts = requestLine.split(" ")
        if (parts.size < 2) return null
        val method = parts[0].uppercase(Locale.ROOT)
        val rawTarget = parts[1]

        val headers = linkedMapOf<String, String>()
        while (true) {
            val line = readAsciiLine(input) ?: break
            if (line.isEmpty()) break
            val idx = line.indexOf(':')
            if (idx > 0) {
                val key = line.substring(0, idx).trim().lowercase(Locale.ROOT)
                val value = line.substring(idx + 1).trim()
                headers[key] = value
            }
        }

        val qIdx = rawTarget.indexOf('?')
        val rawPath = if (qIdx >= 0) rawTarget.substring(0, qIdx) else rawTarget
        val queryString = if (qIdx >= 0) rawTarget.substring(qIdx + 1) else ""
        val decodedPath = try {
            URLDecoder.decode(rawPath, "UTF-8")
        } catch (_: Exception) {
            rawPath
        }
        val queryParams = parseFormEncoded(queryString)

        val contentLength = (headers["content-length"]?.toIntOrNull() ?: 0).coerceIn(0, MAX_BODY_BYTES)
        val bodyParams = if (contentLength > 0 && method == "POST") {
            val buf = ByteArray(contentLength)
            var total = 0
            while (total < contentLength) {
                val n = input.read(buf, total, contentLength - total)
                if (n == -1) break
                total += n
            }
            val bodyStr = String(buf, 0, total, Charsets.UTF_8)
            val contentType = headers["content-type"] ?: ""
            if (contentType.contains("application/x-www-form-urlencoded", ignoreCase = true) || bodyStr.contains("=")) {
                parseFormEncoded(bodyStr)
            } else {
                emptyMap()
            }
        } else {
            emptyMap()
        }

        return HttpRequest(
            method = method,
            rawPath = rawPath,
            path = decodedPath.ifBlank { "/" },
            queryParams = queryParams,
            headers = headers,
            bodyParams = bodyParams,
            clientIp = clientIp
        )
    }

    private fun readAsciiLine(input: InputStream): String? {
        val baos = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (baos.size() == 0) null else baos.toString("UTF-8")
            }
            if (b == '\n'.code) break
            if (b != '\r'.code) {
                baos.write(b)
            }
            if (baos.size() > 16384) break
        }
        return baos.toString("UTF-8")
    }

    private fun parseFormEncoded(raw: String): Map<String, String> {
        if (raw.isBlank()) return emptyMap()
        val map = linkedMapOf<String, String>()
        for (pair in raw.split("&")) {
            if (pair.isBlank()) continue
            val idx = pair.indexOf('=')
            val k = if (idx >= 0) pair.substring(0, idx) else pair
            val v = if (idx >= 0) pair.substring(idx + 1) else ""
            try {
                map[URLDecoder.decode(k, "UTF-8")] = URLDecoder.decode(v, "UTF-8")
            } catch (_: Exception) {
                map[k] = v
            }
        }
        return map
    }

    private fun isLoopbackClient(clientIp: String): Boolean {
        val clean = clientIp.trim().removePrefix("::ffff:")
        return clean == "127.0.0.1" || clean == "::1" || clean == "0:0:0:0:0:0:0:1"
    }

    private fun constantTimeEquals(a: String?, b: String): Boolean {
        if (a.isNullOrEmpty()) return false
        return java.security.MessageDigest.isEqual(
            a.toByteArray(Charsets.UTF_8),
            b.toByteArray(Charsets.UTF_8)
        )
    }

    private fun hasValidLanAuth(req: HttpRequest): Boolean {
        if (isLoopbackClient(req.clientIp)) return true
        val qToken = req.queryParams["token"]?.trim()
        val hToken = req.headers["x-afro-token"]?.trim()
        val cookieHeader = req.headers["cookie"].orEmpty()
        val cToken = cookieHeader.split(";")
            .map { it.trim() }
            .firstOrNull { it.startsWith("afro_lan_token=") }
            ?.removePrefix("afro_lan_token=")
        return constantTimeEquals(qToken, sessionLanToken) ||
            constantTimeEquals(hToken, sessionLanToken) ||
            constantTimeEquals(cToken, sessionLanToken)
    }

    private fun attachLanCookieIfQueryAuth(req: HttpRequest, resp: HttpResponse): HttpResponse {
        if (isLoopbackClient(req.clientIp)) return resp
        val qToken = req.queryParams["token"]?.trim()
        if (!constantTimeEquals(qToken, sessionLanToken)) return resp
        val updatedHeaders = resp.extraHeaders.toMutableMap()
        updatedHeaders["Set-Cookie"] = "afro_lan_token=$sessionLanToken; Path=/; HttpOnly; SameSite=Strict"
        return resp.copy(extraHeaders = updatedHeaders)
    }

    private suspend fun routeRequest(req: HttpRequest, context: Context): HttpResponse {
        val cleanPath = req.path.trim()
        val lowerPath = cleanPath.lowercase(Locale.ROOT)
        val repo = MikhmonRepository(context)
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        val sites = repo.getSites()

        // Require LAN token authentication on ALL non-loopback requests (including htdocs static files)
        // except minimal styling/logo assets needed for the 401 page.
        val isPublicAsset = lowerPath == "/afro.css" || lowerPath == "/logo.png" || lowerPath == "/favicon.ico"
        if (!isPublicAsset && !hasValidLanAuth(req)) {
            return htmlResponse(
                """<!doctype html><html lang="fr"><head><meta charset="utf-8"><title>Accès LAN protégé</title></head><body style="font-family:sans-serif;padding:24px;"><h2>Accès LAN protégé</h2><p>Ajoutez <code>?token=&lt;jeton&gt;</code> (visible dans AfroWebServ &rarr; Serveur Web) pour accéder à cette ressource depuis le Wi-Fi.</p></body></html>""",
                statusCode = 401,
                statusText = "Unauthorized"
            )
        }

        // 1. Static assets inside filesDir/htdocs or APK assets
        if (!lowerPath.endsWith(".php") && cleanPath != "/") {
            serveHtdocsStatic(context, cleanPath)?.let { return attachLanCookieIfQueryAuth(req, it) }
            serveBundledAsset(context, cleanPath)?.let { return attachLanCookieIfQueryAuth(req, it) }
        }

        // 2. JSON routers endpoint (/routers.php)
        if (lowerPath == "/routers.php" || lowerPath == "/api/routers") {
            val arr = JSONArray()
            for (s in sites) {
                arr.put(JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("ip", s.ip)
                    put("port", s.port)
                    put("hotspotName", s.hotspotName)
                    put("dnsName", s.dnsName)
                    put("currency", s.currency)
                })
            }
            return attachLanCookieIfQueryAuth(req, jsonResponse(arr.toString()))
        }

        // Theme & Language persistence via query params
        req.queryParams["theme"]?.let { chosen ->
            if (THEMES.any { it.id == chosen }) {
                prefs.edit().putString("mikhmon_theme", chosen).apply()
            }
        }
        req.queryParams["lang"]?.let { chosen ->
            if (chosen == "fr" || chosen == "en") {
                prefs.edit().putString("mikhmon_lang", chosen).apply()
            }
        }
        val activeTheme = THEMES.firstOrNull { it.id == prefs.getString("mikhmon_theme", "dark") } ?: THEMES.first()
        val activeLang = prefs.getString("mikhmon_lang", "fr") ?: "fr"

        // 3. Root server index (/ or /index.php or /admin.php) -> AWebServer Document Root + Mikhmon Hub
        if (lowerPath == "/") {
            val htdocsFolders = scanHtdocsFolders(context)
            return htmlResponse(renderHubHtml(sites, htdocsFolders, activeTheme))
        }

        // 4. Mikhmon Admin / Sessions list (Image 1!)
        val isMikhmonInstanceRoot = lowerPath == "/admin.php" ||
            lowerPath == "/index.php" ||
            lowerPath.endsWith("/admin.php") ||
            lowerPath.endsWith("/index.php") ||
            isKnownInstanceFolderPath(cleanPath, sites, context)

        if (isMikhmonInstanceRoot && req.queryParams["view"] != "app" && req.queryParams["session"].isNullOrBlank()) {
            val instanceLabel = extractInstanceLabel(cleanPath)
            return handleMikhmonAdminSessions(req, context, repo, instanceLabel, activeTheme, activeLang)
        }

        // 5. Dedicated PPP route (/afro.php)
        if (lowerPath == "/afro.php" || lowerPath.endsWith("/ppp/pppsecrets.php") || lowerPath.endsWith("/ppp/pppactive.php")) {
            val site = resolveSite(req, sites, repo.getSelectedSiteId())
            return handleMikhmonAppRoute(
                req.copy(queryParams = req.queryParams + ("tab" to (req.queryParams["tab"] ?: "ppp"))),
                site,
                sites,
                activeTheme,
                activeLang
            )
        }

        // 6. Classic Mikhmon sub-routes
        val mappedTab = when {
            lowerPath.endsWith("/hotspot/users.php") || lowerPath.endsWith("/hotspot/userbyprofile.php") -> "users"
            lowerPath.endsWith("/hotspot/generateuser.php") || lowerPath.endsWith("/hotspot/quickuser.php") -> "generate"
            lowerPath.endsWith("/hotspot/hotspotactive.php") -> "active"
            lowerPath.endsWith("/dhcp/dhcpleases.php") -> "dhcp"
            lowerPath.endsWith("/hotspot/quickprint.php") || lowerPath.endsWith("/hotspot/listquickprint.php") -> "print"
            lowerPath.endsWith("/dashboard/home.php") -> "dashboard"
            else -> null
        }
        if (mappedTab != null) {
            val site = resolveSite(req, sites, repo.getSelectedSiteId())
            return handleMikhmonAppRoute(
                req.copy(queryParams = req.queryParams + ("tab" to (req.queryParams["tab"] ?: mappedTab))),
                site,
                sites,
                activeTheme,
                activeLang
            )
        }

        // 7. Mikhmon App Session Route (/mikhmon?session=...&view=app)
        if (lowerPath.startsWith("/mikhmon") || lowerPath == "/afrobox.php" || lowerPath == "/hotspot.php") {
            if (req.queryParams["session"].isNullOrBlank() && req.queryParams["view"] != "app") {
                return handleMikhmonAdminSessions(req, context, repo, "MIKHMON-AIO", activeTheme, activeLang)
            }
            val site = resolveSite(req, sites, repo.getSelectedSiteId())
            return handleMikhmonAppRoute(req, site, sites, activeTheme, activeLang)
        }

        // 8. Arbitrary .php inside htdocs
        if (lowerPath.endsWith(".php")) {
            val htdocsFile = File(File(context.filesDir, "htdocs"), cleanPath.trimStart('/'))
            val instanceLabel = extractInstanceLabel(cleanPath)
            if (!req.queryParams["session"].isNullOrBlank()) {
                val site = resolveSite(req, sites, repo.getSelectedSiteId())
                return handleMikhmonAppRoute(req, site, sites, activeTheme, activeLang)
            }
            if (htdocsFile.exists() && htdocsFile.isFile) {
                return htmlResponse(renderPhpNoticeHtml(cleanPath, instanceLabel, activeTheme))
            }
            return handleMikhmonAdminSessions(req, context, repo, instanceLabel, activeTheme, activeLang)
        }

        // 9. Directory index.html in htdocs
        val trimmedSegment = cleanPath.trim('/')
        if (trimmedSegment.isNotEmpty()) {
            serveHtdocsStatic(context, "/$trimmedSegment/index.html")?.let { return it }
            val dir = File(File(context.filesDir, "htdocs"), trimmedSegment)
            if (dir.exists() && dir.isDirectory) {
                return htmlResponse(renderDirectoryListingHtml(trimmedSegment, dir, activeTheme))
            }
        }

        return htmlResponse(renderNotFoundHtml(cleanPath), statusCode = 404, statusText = "Not Found")
    }

    private fun isKnownInstanceFolderPath(cleanPath: String, sites: List<MikhmonSite>, context: Context): Boolean {
        val seg = cleanPath.trim('/').substringBefore('/')
        if (seg.isBlank()) return false
        val lower = seg.lowercase(Locale.ROOT)
        if (lower == "mikhmon-aio" || lower == "mikhmon-v3" || lower == "mikhmon-v7112" || lower == "mikhmon-v7135" || lower == "mikhmon_v7135") {
            return true
        }
        if (sites.any { it.id.equals(seg, true) || slugify(it.name) == slugify(seg) }) return true
        val dir = File(File(context.filesDir, "htdocs"), seg)
        return dir.exists() && dir.isDirectory && File(dir, "admin.php").exists()
    }

    private fun extractInstanceLabel(cleanPath: String): String {
        val seg = cleanPath.trim('/').substringBefore('/')
        return if (seg.isBlank() || seg == "admin.php" || seg == "index.php" || seg == "mikhmon") {
            "MIKHMON-AIO"
        } else {
            seg
        }
    }

    /**
     * Renders Mikhmon Admin -> Liste des routeurs + Paramètres administrateur (Image 1).
     * Never blocks on router connectivity; lets users inspect, add, edit, delete, or click "Ouvrir" on any router.
     */
    private fun handleMikhmonAdminSessions(
        req: HttpRequest,
        context: Context,
        repo: MikhmonRepository,
        instanceLabel: String,
        theme: MikhmonThemePalette,
        lang: String
    ): HttpResponse {
        val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        var msg: String? = null
        var isErr = false
        var editingId: String? = req.queryParams["edit"]
        var showAddForm = req.queryParams["add"] == "1"

        if (req.method == "POST") {
            when (req.bodyParams["action"]) {
                "save_admin" -> {
                    val newUser = req.bodyParams["admin_user"].orEmpty().trim().ifEmpty { "mikhmon" }
                    val newPass = req.bodyParams["admin_pass"].orEmpty().trim()
                    prefs.edit().putString("mikhmon_admin_user", newUser).apply()
                    if (newPass.isNotEmpty()) {
                        prefs.edit().putString("mikhmon_admin_pass", newPass).apply()
                    }
                    msg = if (lang == "en") "Admin settings saved." else "Paramètres administrateur enregistrés."
                }
                "save_session" -> {
                    val id = req.bodyParams["id"].orEmpty().ifBlank { "session_${System.currentTimeMillis()}" }
                    val name = req.bodyParams["name"].orEmpty().trim().ifEmpty { "Nouveau Routeur" }
                    val ip = req.bodyParams["ip"].orEmpty().trim()
                    val port = req.bodyParams["port"]?.toIntOrNull() ?: 8728
                    val user = req.bodyParams["user"].orEmpty().trim().ifEmpty { "admin" }
                    val existing = repo.getSites().firstOrNull { it.id == id }
                    val passRaw = req.bodyParams["pass"].orEmpty()
                    val finalPass = if (passRaw.isEmpty() && existing != null) existing.pass else passRaw
                    val hotspot = req.bodyParams["hotspot"].orEmpty().trim().ifEmpty { name }
                    val dns = req.bodyParams["dns"].orEmpty().trim().ifEmpty { "wifi.zone" }
                    val currency = req.bodyParams["currency"].orEmpty().trim().ifEmpty { "FCFA" }

                    repo.addOrUpdateSite(
                        MikhmonSite(
                            id = id,
                            name = name,
                            ip = ip,
                            port = port,
                            user = user,
                            pass = finalPass,
                            hotspotName = hotspot,
                            dnsName = dns,
                            currency = currency
                        )
                    )
                    editingId = null
                    showAddForm = false
                    msg = if (lang == "en") "Router session '$name' saved." else "Session routeur « $name » enregistrée."
                }
                "delete_session" -> {
                    val id = req.bodyParams["id"].orEmpty()
                    if (id.isNotEmpty()) {
                        repo.removeSite(id)
                        msg = if (lang == "en") "Session deleted." else "Session supprimée."
                    } else {
                        isErr = true
                        msg = "ID invalide."
                    }
                }
            }
        }

        val sites = repo.getSites()
        val adminUser = prefs.getString("mikhmon_admin_user", "mikhmon") ?: "mikhmon"
        val encInstance = urlEnc(instanceLabel)
        val editTarget = editingId?.let { id -> sites.firstOrNull { it.id == id } }

        val cardColors = listOf("#f39c12", "#00c0ef", "#605ca8", "#6c757d", "#00a65a", "#dd4b39")
        val routerCardsHtml = sites.mapIndexed { idx, s ->
            val bg = cardColors[idx % cardColors.size]
            val encSiteId = urlEnc(s.id)
            """
            <div class="router-box" style="background:$bg">
              <div class="rb-icon">☰</div>
              <div class="rb-body">
                <div class="rb-line">${if (lang == "en") "Hotspot name" else "Nom du hotspot"} : <b>${esc(s.hotspotName)}</b></div>
                <div class="rb-line">${if (lang == "en") "Session Name" else "Nom de la session"} : <b>${esc(s.name)}</b></div>
                <div class="rb-sub">${esc(s.ip)}:${s.port} · ${esc(s.dnsName)}</div>
                <div class="rb-actions">
                  <a href="/mikhmon?session=$encSiteId&view=app&tab=dashboard&inst=$encInstance">↗ ${if (lang == "en") "Open" else "Ouvrir"}</a>
                  <a href="/$encInstance/admin.php?id=sessions&edit=$encSiteId">✎ ${if (lang == "en") "Edit" else "Modifier"}</a>
                  <form method="post" action="/$encInstance/admin.php?id=sessions" style="display:inline;margin:0" onsubmit="return confirm('Supprimer ${esc(s.name)} ?')">
                    <input type="hidden" name="action" value="delete_session">
                    <input type="hidden" name="id" value="${esc(s.id)}">
                    <button type="submit" class="rb-del">✕ ${if (lang == "en") "Delete" else "Supprimer"}</button>
                  </form>
                </div>
              </div>
            </div>
            """.trimIndent()
        }.joinToString("\n")

        val themeOptions = THEMES.joinToString("") { t ->
            val sel = if (t.id == theme.id) " selected" else ""
            "<option value='${t.id}'$sel>${t.label}</option>"
        }

        val editModalHtml = if (editTarget != null || showAddForm) {
            val formSite = editTarget ?: MikhmonSite(
                id = "site_${System.currentTimeMillis()}",
                name = "",
                ip = "",
                port = 8728,
                user = "admin",
                pass = "",
                hotspotName = "AES WIFI ZONE",
                dnsName = "wifi.zone",
                currency = "FCFA"
            )
            val title = if (editTarget != null) "Modifier : ${esc(formSite.name)}" else "Ajouter un routeur MikroTik"
            """
            <div class="panel">
              <div class="panel-head"><span>✎ $title</span><a href="/$encInstance/admin.php?id=sessions" style="color:${theme.muted};text-decoration:none">✕ Fermer</a></div>
              <form method="post" action="/$encInstance/admin.php?id=sessions" class="form-grid">
                <input type="hidden" name="action" value="save_session">
                <input type="hidden" name="id" value="${esc(formSite.id)}">
                <label>Nom de la session<input name="name" value="${esc(formSite.name)}" placeholder="ex: AES-Technologie" required></label>
                <label>Nom du hotspot<input name="hotspot" value="${esc(formSite.hotspotName)}" placeholder="ex: AES WIFI ZONE" required></label>
                <label>IP ou hôte MikroTik (API)<input name="ip" value="${esc(formSite.ip)}" placeholder="IP dynamique ou hôte du routeur" required></label>
                <label>Port API<input name="port" type="number" value="${formSite.port}" required></label>
                <label>Utilisateur API<input name="user" value="${esc(formSite.user)}" required></label>
                <label>Mot de passe API<input name="pass" type="password" placeholder="${if (editTarget != null) "Laisser vide pour conserver" else "Mot de passe routeur"}"></label>
                <label>DNS Portail<input name="dns" value="${esc(formSite.dnsName)}"></label>
                <label>Devise<input name="currency" value="${esc(formSite.currency)}"></label>
                <button type="submit" class="btn-primary">Enregistrer la session</button>
              </form>
            </div>
            """.trimIndent()
        } else ""

        val alertHtml = if (!msg.isNullOrBlank()) {
            val bg = if (isErr) "#c0392b" else "#00a65a"
            "<div style='background:$bg;color:#fff;padding:10px 14px;border-radius:10px;margin-bottom:12px;font-weight:600'>${esc(msg)}</div>"
        } else ""

        val html = """
        <!doctype html>
        <html lang="$lang">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width,initial-scale=1">
          <title>${esc(instanceLabel)} · Paramètres administrateur</title>
          <style>
            *{box-sizing:border-box}
            body{margin:0;font-family:system-ui,-apple-system,sans-serif;background:${theme.bg};color:${theme.text};font-size:14px}
            .mikh-nav{background:${theme.navBg};color:#fff;padding:10px 14px;display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap}
            .mikh-nav-left{display:flex;align-items:center;gap:10px;font-weight:700}
            .mikh-nav-right{display:flex;align-items:center;gap:8px;flex-wrap:wrap}
            .mikh-nav select,.mikh-nav a{background:transparent;color:#fff;border:1px solid rgba(255,255,255,.22);border-radius:6px;padding:5px 8px;font-size:12px;text-decoration:none}
            .mikh-nav option{color:#111}
            .wrap{padding:14px;max-width:900px;margin:auto}
            .panel{background:${theme.surface};border:1px solid ${theme.cardBorder};border-radius:10px;margin-bottom:14px;overflow:hidden}
            .panel-head{padding:12px 14px;border-bottom:1px solid ${theme.cardBorder};display:flex;justify-content:space-between;align-items:center;font-weight:700}
            .panel-body{padding:14px}
            .router-box{display:flex;align-items:center;gap:14px;padding:14px 16px;border-radius:8px;color:#fff;margin-bottom:12px;box-shadow:0 3px 10px rgba(0,0,0,.18)}
            .rb-icon{font-size:32px;opacity:.92;padding:6px 10px;background:rgba(0,0,0,.14);border-radius:8px}
            .rb-body{flex:1;min-width:0}
            .rb-line{font-size:14px;line-height:1.4;word-break:break-word}
            .rb-sub{font-size:11px;opacity:.88;font-family:monospace;margin-top:2px}
            .rb-actions{display:flex;flex-wrap:wrap;gap:12px;margin-top:8px;align-items:center}
            .rb-actions a,.rb-del{color:#fff;text-decoration:none;font-weight:700;font-size:13px;background:rgba(0,0,0,.16);padding:5px 10px;border-radius:6px;border:0;cursor:pointer}
            .form-grid{padding:14px;display:grid;grid-template-columns:1fr;gap:10px}
            label{display:flex;flex-direction:column;gap:4px;font-size:12px;color:${theme.muted};font-weight:600}
            input,select{padding:10px;border-radius:8px;border:1px solid ${theme.cardBorder};background:${theme.bg};color:${theme.text};font-size:14px}
            .btn-primary{background:${theme.accent};color:#fff;border:0;border-radius:8px;padding:11px;font-weight:700;font-size:14px;cursor:pointer}
            details summary{cursor:pointer;list-style:none}
          </style>
        </head>
        <body>
          <div class="mikh-nav">
            <div class="mikh-nav-left">
              <span>☰</span>
              <span>${esc(instanceLabel)}</span>
            </div>
            <div class="mikh-nav-right">
              <form method="get" action="/$encInstance/admin.php" style="margin:0;display:inline">
                <input type="hidden" name="id" value="sessions">
                <select name="lang" onchange="this.form.submit()">
                  <option value="fr"${if (lang == "fr") " selected" else ""}>Langue : FR</option>
                  <option value="en"${if (lang == "en") " selected" else ""}>Language : EN</option>
                </select>
              </form>
              <form method="get" action="/$encInstance/admin.php" style="margin:0;display:inline">
                <input type="hidden" name="id" value="sessions">
                <select name="theme" onchange="this.form.submit()">$themeOptions</select>
              </form>
              <a href="/">← 127.0.0.1</a>
            </div>
          </div>

          <div class="wrap">
            $alertHtml

            <details class="panel">
              <summary class="panel-head">
                <span>⚙ ${if (lang == "en") "Admin Settings" else "Paramètres administrateur"}</span>
                <span style="font-size:12px;color:${theme.muted}">↻</span>
              </summary>
              <form method="post" action="/$encInstance/admin.php?id=sessions" class="form-grid">
                <input type="hidden" name="action" value="save_admin">
                <label>Nom d'utilisateur Mikhmon<input name="admin_user" value="${esc(adminUser)}"></label>
                <label>Nouveau mot de passe Mikhmon (remplace 1234)<input name="admin_pass" type="password" placeholder="••••"></label>
                <button type="submit" class="btn-primary">Enregistrer l'accès admin</button>
              </form>
            </details>

            $editModalHtml

            <div class="panel">
              <div class="panel-head">
                <span>☷ ${if (lang == "en") "Router List" else "Liste des routeurs"} (${sites.size})</span>
                <a href="/$encInstance/admin.php?id=sessions&add=1" class="btn-primary" style="text-decoration:none;padding:6px 10px;font-size:12px">+ Ajouter</a>
              </div>
              <div class="panel-body">
                $routerCardsHtml
              </div>
            </div>
          </div>
        </body>
        </html>
        """.trimIndent()

        return htmlResponse(html)
    }

    private fun resolveSite(req: HttpRequest, sites: List<MikhmonSite>, selectedId: String?): MikhmonSite {
        val sessionParam = req.queryParams["session"] ?: req.queryParams["s"] ?: req.bodyParams["session"]
        if (!sessionParam.isNullOrBlank()) {
            sites.firstOrNull {
                it.id.equals(sessionParam, ignoreCase = true) ||
                    it.name.equals(sessionParam, ignoreCase = true)
            }?.let { return it }
        }
        val firstSeg = req.path.trim('/').substringBefore('/')
        if (firstSeg.isNotBlank() && firstSeg != "mikhmon") {
            sites.firstOrNull {
                it.id.equals(firstSeg, ignoreCase = true) ||
                    slugify(it.name) == slugify(firstSeg)
            }?.let { return it }
        }
        return sites.firstOrNull { it.id == selectedId }
            ?: sites.firstOrNull()
            ?: MikhmonSite("default", "MikroTik", "")
    }

    private suspend fun handleMikhmonAppRoute(
        req: HttpRequest,
        site: MikhmonSite,
        allSites: List<MikhmonSite>,
        theme: MikhmonThemePalette,
        lang: String
    ): HttpResponse {
        var tab = req.queryParams["tab"] ?: req.bodyParams["tab"] ?: "dashboard"
        val instanceLabel = req.queryParams["inst"] ?: site.name
        var bannerMessage: String? = req.queryParams["msg"]
        var bannerIsError = req.queryParams["err"] == "1"

        if (req.method == "POST") {
            val action = req.bodyParams["action"].orEmpty()
            val client = RouterOsApiClient.forSite(site, timeoutMs = 4000)
            when (action) {
                "add_user" -> {
                    val uName = req.bodyParams["name"].orEmpty().trim()
                    val uPass = req.bodyParams["password"].orEmpty().trim().ifEmpty { uName }
                    val profile = req.bodyParams["profile"].orEmpty().trim().ifEmpty { "default" }
                    val limit = req.bodyParams["limit"].orEmpty().trim()
                    val comment = req.bodyParams["comment"].orEmpty().trim().ifEmpty { "Mikhmon-Local" }
                    if (uName.isEmpty()) {
                        bannerMessage = "Veuillez saisir un nom d'utilisateur."
                        bannerIsError = true
                    } else if (client.connectAndLogin(site.user, site.pass)) {
                        val ok = client.addHotspotUser(uName, uPass, profile, limit, comment)
                        client.close()
                        bannerMessage = if (ok) "Utilisateur '$uName' ajouté sur ${site.name}." else "Échec de création sur RouterOS."
                        bannerIsError = !ok
                    } else {
                        bannerMessage = "Routeur ${site.ip}:${site.port} inaccessible."
                        bannerIsError = true
                    }
                    tab = "users"
                }

                "generate_batch" -> {
                    val prefix = req.bodyParams["prefix"].orEmpty().trim().ifEmpty { "wf" }
                    val count = (req.bodyParams["count"]?.toIntOrNull() ?: 6).coerceIn(1, 100)
                    val profile = req.bodyParams["profile"].orEmpty().trim().ifEmpty { "default" }
                    val limit = req.bodyParams["limit"].orEmpty().trim().ifEmpty { "24h" }
                    val priceLabel = req.bodyParams["price"].orEmpty().trim().ifEmpty { "200 ${site.currency}" }
                    val pushToRouter = req.bodyParams["push"] == "1"

                    val rnd = SecureRandom()
                    val generated = (1..count).map { idx ->
                        val code = "$prefix${1000 + rnd.nextInt(9000)}"
                        HotspotUser(
                            id = "batch_$idx",
                            name = code,
                            profile = profile,
                            uptimeLimit = limit,
                            comment = "Mikhmon-Web"
                        )
                    }
                    lastGeneratedBatches[site.id] = GeneratedBatchCache(priceLabel = priceLabel, vouchers = generated)

                    if (pushToRouter) {
                        if (client.connectAndLogin(site.user, site.pass)) {
                            var pushed = 0
                            for (u in generated) {
                                if (client.addHotspotUser(u.name, u.name, u.profile, u.uptimeLimit, u.comment)) {
                                    pushed++
                                }
                            }
                            client.close()
                            bannerMessage = "$pushed / $count ticket(s) créés sur ${site.ip} et prêts à imprimer."
                            bannerIsError = pushed == 0
                        } else {
                            bannerMessage = "Routeur hors ligne : ${generated.size} ticket(s) générés pour aperçu local."
                            bannerIsError = true
                        }
                    } else {
                        bannerMessage = "${generated.size} ticket(s) générés pour impression."
                    }
                    tab = "print"
                }

                "delete_user" -> {
                    val id = req.bodyParams["id"].orEmpty()
                    if (id.isNotEmpty() && client.connectAndLogin(site.user, site.pass)) {
                        val ok = client.removeHotspotUser(id)
                        client.close()
                        bannerMessage = if (ok) "Ticket supprimé du routeur." else "Suppression refusée par RouterOS."
                        bannerIsError = !ok
                    } else {
                        bannerMessage = "Routeur ${site.ip}:${site.port} inaccessible."
                        bannerIsError = true
                    }
                    tab = "users"
                }

                "kick_active" -> {
                    val id = req.bodyParams["id"].orEmpty()
                    if (id.isNotEmpty() && client.connectAndLogin(site.user, site.pass)) {
                        val ok = client.removeActiveUser(id)
                        client.close()
                        bannerMessage = if (ok) "Session Hotspot déconnectée." else "Impossible de déconnecter la session."
                        bannerIsError = !ok
                    } else {
                        bannerMessage = "Routeur ${site.ip}:${site.port} inaccessible."
                        bannerIsError = true
                    }
                    tab = "active"
                }

                "ppp_toggle" -> {
                    val id = req.bodyParams["id"].orEmpty()
                    val disable = req.bodyParams["disable"] == "1"
                    if (id.isNotEmpty() && client.connectAndLogin(site.user, site.pass)) {
                        val ok = client.setPppSecretDisabled(id, disable)
                        client.close()
                        bannerMessage = if (ok) {
                            if (disable) "Client PPPoE suspendu." else "Client PPPoE réactivé."
                        } else "Action PPP refusée."
                        bannerIsError = !ok
                    } else {
                        bannerMessage = "Routeur ${site.ip}:${site.port} inaccessible."
                        bannerIsError = true
                    }
                    tab = "ppp"
                }

                "ppp_kick" -> {
                    val id = req.bodyParams["id"].orEmpty()
                    if (id.isNotEmpty() && client.connectAndLogin(site.user, site.pass)) {
                        val ok = client.removePppActive(id)
                        client.close()
                        bannerMessage = if (ok) "Session PPPoE coupée." else "Impossible de couper la session PPPoE."
                        bannerIsError = !ok
                    } else {
                        bannerMessage = "Routeur ${site.ip}:${site.port} inaccessible."
                        bannerIsError = true
                    }
                    tab = "ppp"
                }
            }
        }

        val client = RouterOsApiClient.forSite(site, timeoutMs = 3500)
        val connected = client.connectAndLogin(site.user, site.pass)
        val html = try {
            if (!connected) {
                renderMikhmonPage(
                    site = site,
                    allSites = allSites,
                    instanceLabel = instanceLabel,
                    tab = tab,
                    theme = theme,
                    lang = lang,
                    isConnected = false,
                    bannerMessage = bannerMessage,
                    bannerIsError = bannerIsError,
                    bodyHtml = buildOfflineBody(site, instanceLabel, tab, lastGeneratedBatches[site.id])
                )
            } else {
                val res = client.getSystemResource()
                val profiles = client.getHotspotProfileNames().ifEmpty { listOf("default") }
                val body = when (tab) {
                    "users" -> buildUsersBody(site, client.getHotspotUsers(), profiles)
                    "generate" -> buildGenerateBody(site, profiles)
                    "active" -> buildActiveBody(site, client.getActiveUsers())
                    "dhcp" -> buildDhcpBody(client.getDhcpLeases())
                    "ppp" -> buildPppBody(site, client.getPppSecrets(), client.getPppActive())
                    "print" -> {
                        val cache = lastGeneratedBatches[site.id]
                        val users = cache?.vouchers ?: client.getHotspotUsers().take(36)
                        val price = cache?.priceLabel ?: "200 ${site.currency}"
                        buildPrintBody(site, users, price, fromBatch = cache != null)
                    }
                    else -> {
                        val servers = client.getHotspotServers()
                        val users = client.getHotspotUsers()
                        val active = client.getActiveUsers()
                        val leases = client.getDhcpLeases()
                        val pppActive = client.getPppActive()
                        buildDashboardBody(site, res, servers, users.size, active.size, leases.size, pppActive.size, profiles)
                    }
                }
                renderMikhmonPage(
                    site = site,
                    allSites = allSites,
                    instanceLabel = instanceLabel,
                    tab = tab,
                    theme = theme,
                    lang = lang,
                    isConnected = true,
                    bannerMessage = bannerMessage,
                    bannerIsError = bannerIsError,
                    bodyHtml = body,
                    identity = res.identity,
                    latencyMs = client.lastConnectLatencyMs
                )
            }
        } finally {
            client.close()
        }

        return htmlResponse(html)
    }

    private fun renderHubHtml(
        sites: List<MikhmonSite>,
        htdocsFolders: List<String>,
        theme: MikhmonThemePalette
    ): String {
        val statusVal = _status.value
        val sitesHtml = sites.joinToString("\n") { site ->
            val encId = urlEnc(site.id)
            """
            <div class="c">
              <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap">
                <div>
                  <strong style="font-size:17px">${esc(site.name)}</strong>
                  <small>${esc(site.ip)}:${site.port} · ${esc(site.hotspotName)} (${esc(site.dnsName)})</small>
                </div>
                <span style="background:#e6f4ee;color:#0B6E4F;padding:4px 10px;border-radius:999px;font-size:12px;font-weight:700">${esc(site.currency)}</span>
              </div>
              <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:10px">
                <a class="b" href="/$encId/admin.php?id=sessions">Liste des routeurs</a>
                <a class="b" style="background:linear-gradient(135deg,#c98900,#F2A900)" href="/mikhmon?session=$encId&view=app&tab=dashboard">Ouvrir Session</a>
              </div>
            </div>
            """.trimIndent()
        }

        val foldersHtml = if (htdocsFolders.isNotEmpty()) {
            val links = htdocsFolders.joinToString("") { f ->
                "<a class='b' style='background:#334e43' href='/${urlEnc(f)}/'>htdocs/${esc(f)}/</a>"
            }
            "<div class='c'><h3>Dossiers Web (htdocs)</h3>$links</div>"
        } else ""

        return """
        <!doctype html>
        <html lang="fr">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width,initial-scale=1">
          <title>AfroWebServ · ${statusVal.baseUrl}</title>
          <link rel="stylesheet" href="/afro.css">
          <style>
            .hero{background:linear-gradient(135deg,#074d37,#0B6E4F,#17a673);color:#fff;padding:18px;border-radius:20px;margin-bottom:14px}
            .pill{display:inline-block;background:rgba(255,255,255,.18);padding:5px 12px;border-radius:999px;font-size:12px;font-weight:700;margin-top:8px}
          </style>
        </head>
        <body>
          <div class="hero">
            <div style="display:flex;align-items:center;gap:12px">
              <img src="/logo.png" alt="AfroWebServ" style="width:44px;height:44px;border-radius:12px;background:#fff;padding:4px">
              <div>
                <h2 style="margin:0;color:#fff;font-size:21px">AfroWebServ · Serveur Web</h2>
                <div style="opacity:.9;font-size:13px">${esc(statusVal.baseUrl)} · ${if (statusVal.lanUrl != null) "LAN : ${esc(statusVal.lanUrl!!)}" else "Mode Local"}</div>
              </div>
            </div>
            <div class="pill">● Serveur actif · ${statusVal.requestsServed} requête(s)</div>
          </div>

          <h3>Instances Mikhmon</h3>
          $sitesHtml
          $foldersHtml
        </body>
        </html>
        """.trimIndent()
    }

    private fun renderMikhmonPage(
        site: MikhmonSite,
        allSites: List<MikhmonSite>,
        instanceLabel: String,
        tab: String,
        theme: MikhmonThemePalette,
        lang: String,
        isConnected: Boolean,
        bannerMessage: String?,
        bannerIsError: Boolean,
        bodyHtml: String,
        identity: String = site.name,
        latencyMs: Long = 0L
    ): String {
        val encId = urlEnc(site.id)
        val encInst = urlEnc(instanceLabel)
        val siteOptions = allSites.joinToString("") { s ->
            val sel = if (s.id == site.id) " selected" else ""
            "<option value='${esc(s.id)}'$sel>${esc(s.name)} (${esc(s.ip)})</option>"
        }
        val tabs = listOf(
            "dashboard" to "Dashboard",
            "users" to "Tickets",
            "generate" to "Générer",
            "active" to "Actifs",
            "dhcp" to "DHCP",
            "ppp" to "PPPoE",
            "print" to "Imprimer"
        )
        val navHtml = tabs.joinToString("") { (key, label) ->
            val activeCls = if (tab == key) "background:${theme.accent};color:#fff;border-color:${theme.accent}" else "background:${theme.surface};color:${theme.text};border-color:${theme.cardBorder}"
            "<a href='/mikhmon?session=$encId&view=app&tab=$key&inst=$encInst' style='text-decoration:none;padding:8px 12px;border-radius:10px;border:1px solid;font-weight:600;font-size:13px;white-space:nowrap;$activeCls'>$label</a>"
        }

        val bannerHtml = if (!bannerMessage.isNullOrBlank()) {
            val bg = if (bannerIsError) "#fdecea" else "#e6f4ee"
            val fg = if (bannerIsError) "#b71c1c" else "#0B6E4F"
            "<div class='c' style='background:$bg;border-color:$fg;color:$fg;font-weight:600'>${esc(bannerMessage)}</div>"
        } else ""

        val statusBadge = if (isConnected) {
            "<span style='background:#00a65a;color:#fff;padding:4px 10px;border-radius:999px;font-size:11px;font-weight:700'>● En ligne · ${latencyMs} ms</span>"
        } else {
            "<span style='background:#dd4b39;color:#fff;padding:4px 10px;border-radius:999px;font-size:11px;font-weight:700'>● Hors ligne · ${esc(site.ip)}:${site.port}</span>"
        }

        return """
        <!doctype html>
        <html lang="$lang">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width,initial-scale=1">
          <title>Mikhmon · ${esc(site.name)}</title>
          <link rel="stylesheet" href="/afro.css">
          <style>
            body{background:${theme.bg};color:${theme.text};padding:0}
            .mikh-bar{background:${theme.navBg};color:#fff;padding:10px 14px;display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap}
            .mikh-bar a{color:#fff;text-decoration:none;font-size:12px;font-weight:700;background:rgba(255,255,255,.14);padding:5px 9px;border-radius:6px}
            .content-wrap{padding:12px;max-width:960px;margin:auto}
            .c,.r,.statbox{background:${theme.surface};border-color:${theme.cardBorder};color:${theme.text}}
            .navstrip{display:flex;gap:6px;overflow-x:auto;padding-bottom:6px;margin-bottom:8px}
            table{width:100%;border-collapse:collapse;font-size:13px}
            th,td{padding:8px 6px;border-bottom:1px solid ${theme.cardBorder};text-align:left;word-break:break-word}
            th{color:${theme.muted};font-size:11px;text-transform:uppercase}
            .statgrid{display:grid;grid-template-columns:repeat(2,1fr);gap:8px;margin:10px 0}
            .statbox{border:1px solid ${theme.cardBorder};border-radius:14px;padding:12px}
            .statbox b{display:block;font-size:22px;color:${theme.accent}}
            .voucher-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(175px,1fr));gap:10px}
            .voucher{border:1.5px dashed #0B6E4F;border-radius:12px;padding:10px;background:#fff;color:#143025;page-break-inside:avoid}
            .voucher .vh{display:flex;justify-content:space-between;font-size:11px;font-weight:700;color:#0B6E4F;border-bottom:1px solid #e6efea;padding-bottom:4px;margin-bottom:6px}
            .voucher .code{font-family:monospace;font-size:18px;font-weight:800;letter-spacing:1px;text-align:center;padding:6px;background:#f4f8f6;border-radius:8px}
            .btn-sm{padding:6px 10px;font-size:12px;border-radius:10px;width:auto;display:inline-block;margin:0}
            @media print { .no-print{display:none!important} body{background:#fff;padding:4px} }
          </style>
        </head>
        <body>
          <div class="no-print">
            <div class="mikh-bar">
              <div style="display:flex;align-items:center;gap:8px">
                <a href="/$encInst/admin.php?id=sessions">← Liste des routeurs</a>
                <strong style="font-size:15px">${esc(identity)}</strong>
              </div>
              $statusBadge
            </div>
          </div>

          <div class="content-wrap">
            <div class="no-print">
              <form method="get" action="/mikhmon" style="margin-bottom:8px">
                <input type="hidden" name="view" value="app">
                <input type="hidden" name="tab" value="${esc(tab)}">
                <input type="hidden" name="inst" value="${esc(instanceLabel)}">
                <select name="session" onchange="this.form.submit()">$siteOptions</select>
              </form>
              <div class="navstrip">$navHtml</div>
            </div>

            $bannerHtml
            $bodyHtml
          </div>
        </body>
        </html>
        """.trimIndent()
    }

    private fun buildDashboardBody(
        site: MikhmonSite,
        res: com.aesoltec.afrowebserv.data.routeros.SystemResource,
        servers: List<com.aesoltec.afrowebserv.data.routeros.HotspotServerInfo>,
        usersCount: Int,
        activeCount: Int,
        leasesCount: Int,
        pppActiveCount: Int,
        profiles: List<String>
    ): String {
        val encId = urlEnc(site.id)
        val profileOptions = profiles.joinToString("") { "<option value='${esc(it)}'>${esc(it)}</option>" }
        val hsText = servers.firstOrNull()?.let { "${it.name} (${it.interfaceName})" } ?: "Aucun serveur Hotspot"
        return """
        <div class="statgrid">
          <div class="statbox"><small>Hotspot Actifs</small><b>$activeCount</b></div>
          <div class="statbox"><small>Tickets / Users</small><b>$usersCount</b></div>
          <div class="statbox"><small>Baux DHCP</small><b>$leasesCount</b></div>
          <div class="statbox"><small>PPPoE Actifs</small><b>$pppActiveCount</b></div>
        </div>

        <div class="r">
          <strong>Routeur : ${esc(res.boardName)} (${esc(res.version)})</strong>
          <small>CPU : ${res.cpuLoad}% · RAM libre : ${esc(res.freeMemory)} / ${esc(res.totalMemory)} · Uptime : ${esc(res.uptime)}</small>
          <small>Hotspot : ${esc(hsText)}</small>
        </div>

        <div class="c">
          <h3 style="margin-top:0">Création Rapide d'un Ticket</h3>
          <form method="post" action="/mikhmon?session=$encId&view=app&tab=users">
            <input type="hidden" name="action" value="add_user">
            <input name="name" placeholder="Code / Utilisateur (ex: wf4821)" required>
            <input name="password" placeholder="Mot de passe (vide = identique au code)">
            <select name="profile">$profileOptions</select>
            <input name="limit" placeholder="Validité (ex: 1h, 1d, 30d)" value="24h">
            <button type="submit">Créer sur le MikroTik</button>
          </form>
        </div>
        """.trimIndent()
    }

    private fun buildUsersBody(site: MikhmonSite, users: List<HotspotUser>, profiles: List<String>): String {
        val encId = urlEnc(site.id)
        val profileOptions = profiles.joinToString("") { "<option value='${esc(it)}'>${esc(it)}</option>" }
        val rows = if (users.isEmpty()) {
            "<tr><td colspan='4'>Aucun utilisateur Hotspot trouvé.</td></tr>"
        } else {
            users.take(120).joinToString("") { u ->
                """
                <tr>
                  <td><b>${esc(u.name)}</b><br><small>${esc(u.comment)}</small></td>
                  <td>${esc(u.profile)}</td>
                  <td>${esc(u.uptimeLimit)}</td>
                  <td>
                    <form method="post" action="/mikhmon?session=$encId&view=app&tab=users" style="margin:0">
                      <input type="hidden" name="action" value="delete_user">
                      <input type="hidden" name="id" value="${esc(u.id)}">
                      <button type="submit" class="btn-sm" style="background:#c0392b">Suppr.</button>
                    </form>
                  </td>
                </tr>
                """.trimIndent()
            }
        }
        return """
        <div class="c">
          <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap">
            <h3 style="margin:0">Tickets Hotspot (${users.size})</h3>
            <a class="b btn-sm" href="/mikhmon?session=$encId&view=app&tab=print">Imprimer la planche</a>
          </div>
          <div style="overflow-x:auto;margin-top:8px">
            <table>
              <thead><tr><th>Code</th><th>Profil</th><th>Limite</th><th>Action</th></tr></thead>
              <tbody>$rows</tbody>
            </table>
          </div>
        </div>
        <div class="c">
          <h3 style="margin-top:0">Nouveau Ticket</h3>
          <form method="post" action="/mikhmon?session=$encId&view=app&tab=users">
            <input type="hidden" name="action" value="add_user">
            <input name="name" placeholder="Code / Login" required>
            <input name="password" placeholder="Mot de passe (optionnel)">
            <select name="profile">$profileOptions</select>
            <input name="limit" value="24h" placeholder="Limite uptime (ex: 24h)">
            <button type="submit">Ajouter</button>
          </form>
        </div>
        """.trimIndent()
    }

    private fun buildGenerateBody(site: MikhmonSite, profiles: List<String>): String {
        val encId = urlEnc(site.id)
        val profileOptions = profiles.joinToString("") { "<option value='${esc(it)}'>${esc(it)}</option>" }
        return """
        <div class="c">
          <h3 style="margin-top:0">Générateur de Lot de Tickets Mikhmon</h3>
          <form method="post" action="/mikhmon?session=$encId&view=app&tab=print">
            <input type="hidden" name="action" value="generate_batch">
            <label>Quantité de tickets (1 - 100)</label>
            <input type="number" name="count" value="12" min="1" max="100" required>
            <label>Préfixe</label>
            <input name="prefix" value="wf" required>
            <label>Profil Hotspot</label>
            <select name="profile">$profileOptions</select>
            <label>Validité (limit-uptime)</label>
            <input name="limit" value="24h">
            <label>Tarif affiché sur le ticket</label>
            <input name="price" value="200 ${esc(site.currency)}">
            <label><input type="checkbox" name="push" value="1" checked> Enregistrer directement sur le routeur MikroTik</label>
            <button type="submit">Générer et Ouvrir la Planche d'Impression</button>
          </form>
        </div>
        """.trimIndent()
    }

    private fun buildActiveBody(
        site: MikhmonSite,
        active: List<com.aesoltec.afrowebserv.data.routeros.HotspotActiveUser>
    ): String {
        val encId = urlEnc(site.id)
        val rows = if (active.isEmpty()) {
            "<tr><td colspan='4'>Aucun client Hotspot connecté actuellement.</td></tr>"
        } else {
            active.joinToString("") { a ->
                """
                <tr>
                  <td><b>${esc(a.user)}</b><br><small>${esc(a.macAddress)}</small></td>
                  <td>${esc(a.address)}<br><small>${esc(a.uptime)}</small></td>
                  <td>↓${esc(a.bytesIn)}<br>↑${esc(a.bytesOut)}</td>
                  <td>
                    <form method="post" action="/mikhmon?session=$encId&view=app&tab=active" style="margin:0">
                      <input type="hidden" name="action" value="kick_active">
                      <input type="hidden" name="id" value="${esc(a.id)}">
                      <button type="submit" class="btn-sm" style="background:#c0392b">Couper</button>
                    </form>
                  </td>
                </tr>
                """.trimIndent()
            }
        }
        return """
        <div class="c">
          <h3 style="margin-top:0">Clients Hotspot Actifs (${active.size})</h3>
          <div style="overflow-x:auto">
            <table>
              <thead><tr><th>Utilisateur</th><th>IP / Durée</th><th>Trafic</th><th>Action</th></tr></thead>
              <tbody>$rows</tbody>
            </table>
          </div>
        </div>
        """.trimIndent()
    }

    private fun buildDhcpBody(leases: List<com.aesoltec.afrowebserv.data.routeros.DhcpLease>): String {
        val rows = if (leases.isEmpty()) {
            "<tr><td colspan='3'>Aucun bail DHCP actif.</td></tr>"
        } else {
            leases.take(150).joinToString("") { l ->
                "<tr><td><b>${esc(l.hostName.ifEmpty { "Appareil" })}</b></td><td>${esc(l.address)}<br><small>${esc(l.macAddress)}</small></td><td>${esc(l.status)}</td></tr>"
            }
        }
        return """
        <div class="c">
          <h3 style="margin-top:0">Baux DHCP (${leases.size})</h3>
          <div style="overflow-x:auto">
            <table>
              <thead><tr><th>Hôte</th><th>IP / MAC</th><th>État</th></tr></thead>
              <tbody>$rows</tbody>
            </table>
          </div>
        </div>
        """.trimIndent()
    }

    private fun buildPppBody(
        site: MikhmonSite,
        secrets: List<com.aesoltec.afrowebserv.data.routeros.PppSecretItem>,
        active: List<com.aesoltec.afrowebserv.data.routeros.PppActiveItem>
    ): String {
        val encId = urlEnc(site.id)
        val activeRows = if (active.isEmpty()) {
            "<tr><td colspan='4'>Aucune session PPPoE active.</td></tr>"
        } else {
            active.joinToString("") { a ->
                """
                <tr>
                  <td><b>${esc(a.name)}</b></td>
                  <td>${esc(a.address)}<br><small>${esc(a.callerId)}</small></td>
                  <td>${esc(a.uptime)}</td>
                  <td>
                    <form method="post" action="/mikhmon?session=$encId&view=app&tab=ppp" style="margin:0">
                      <input type="hidden" name="action" value="ppp_kick">
                      <input type="hidden" name="id" value="${esc(a.id)}">
                      <button type="submit" class="btn-sm" style="background:#c0392b">Couper</button>
                    </form>
                  </td>
                </tr>
                """.trimIndent()
            }
        }

        val secretRows = if (secrets.isEmpty()) {
            "<tr><td colspan='3'>Aucun compte PPP configuré.</td></tr>"
        } else {
            secrets.joinToString("") { s ->
                val nextDisable = if (s.disabled) "0" else "1"
                val btnLabel = if (s.disabled) "Activer" else "Suspendre"
                val btnBg = if (s.disabled) "#0B6E4F" else "#c98900"
                """
                <tr>
                  <td><b>${esc(s.name)}</b><br><small>${esc(s.service)} · ${esc(s.profile)}</small></td>
                  <td>${if (s.disabled) "Suspendu" else "Actif"}</td>
                  <td>
                    <form method="post" action="/mikhmon?session=$encId&view=app&tab=ppp" style="margin:0">
                      <input type="hidden" name="action" value="ppp_toggle">
                      <input type="hidden" name="id" value="${esc(s.id)}">
                      <input type="hidden" name="disable" value="$nextDisable">
                      <button type="submit" class="btn-sm" style="background:$btnBg">$btnLabel</button>
                    </form>
                  </td>
                </tr>
                """.trimIndent()
            }
        }

        return """
        <div class="c">
          <h3 style="margin-top:0">Sessions PPPoE Actives (${active.size})</h3>
          <div style="overflow-x:auto">
            <table><thead><tr><th>Client</th><th>IP / MAC</th><th>Durée</th><th>Action</th></tr></thead><tbody>$activeRows</tbody></table>
          </div>
        </div>
        <div class="c">
          <h3 style="margin-top:0">Comptes Clients PPP (${secrets.size})</h3>
          <div style="overflow-x:auto">
            <table><thead><tr><th>Compte</th><th>État</th><th>Action</th></tr></thead><tbody>$secretRows</tbody></table>
          </div>
        </div>
        """.trimIndent()
    }

    private fun buildPrintBody(
        site: MikhmonSite,
        vouchers: List<HotspotUser>,
        priceLabel: String,
        fromBatch: Boolean
    ): String {
        val encId = urlEnc(site.id)
        val cards = if (vouchers.isEmpty()) {
            "<p>Aucun ticket disponible à imprimer. Utilisez l'onglet <b>Générer</b> pour créer un lot.</p>"
        } else {
            vouchers.joinToString("") { v ->
                """
                <div class="voucher">
                  <div class="vh"><span>${esc(site.hotspotName)}</span><span>${esc(priceLabel)}</span></div>
                  <div class="code">${esc(v.name)}</div>
                  <div style="display:flex;justify-content:space-between;font-size:11px;color:#556b62;margin-top:6px">
                    <span>Profil: ${esc(v.profile)}</span>
                    <span>Durée: ${esc(v.uptimeLimit.ifEmpty { "illimité" })}</span>
                  </div>
                  <div style="text-align:center;font-size:10px;color:#6b8077;margin-top:4px">Portail : http://${esc(site.dnsName)}</div>
                </div>
                """.trimIndent()
            }
        }
        val subtitle = if (fromBatch) "Dernier lot généré (${vouchers.size} tickets)" else "Tickets existants du routeur (${vouchers.size})"
        return """
        <div class="c no-print">
          <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap">
            <div><h3 style="margin:0">Planche d'Impression Tickets</h3><small>$subtitle</small></div>
            <div style="display:flex;gap:8px">
              <a class="b btn-sm" style="background:#556b62" href="/mikhmon?session=$encId&view=app&tab=generate">Nouveau lot</a>
              <button type="button" class="btn-sm" onclick="window.print()">Imprimer PDF / Thermique</button>
            </div>
          </div>
        </div>
        <div class="voucher-grid">$cards</div>
        """.trimIndent()
    }

    private fun buildOfflineBody(
        site: MikhmonSite,
        instanceLabel: String,
        tab: String,
        cache: GeneratedBatchCache?
    ): String {
        val encId = urlEnc(site.id)
        val encInst = urlEnc(instanceLabel)
        if (tab == "print" && cache != null) {
            return buildPrintBody(site, cache.vouchers, cache.priceLabel, fromBatch = true)
        }
        if (tab == "generate") {
            return buildGenerateBody(site, listOf("default"))
        }
        return """
        <div class="r">
          <h3 style="margin-top:0">Session « ${esc(site.name)} » · Routeur non joignable</h3>
          <p>La connexion API RouterOS vers <code>${esc(site.ip)}:${site.port}</code> (utilisateur <code>${esc(site.user)}</code>) a échoué.</p>
          <ul style="padding-left:18px;margin:8px 0">
            <li>Vérifiez la connexion Wi-Fi au routeur MikroTik.</li>
            <li>Activez <b>IP → Services → api (port ${site.port})</b> sur RouterOS.</li>
            <li>Ou modifiez l'adresse IP et les identifiants depuis la Liste des routeurs.</li>
          </ul>
          <a class="b" href="/mikhmon?session=$encId&view=app&tab=${urlEnc(tab)}&inst=$encInst">Réessayer la connexion</a>
          <a class="b" style="background:#3c8dbc" href="/$encInst/admin.php?id=sessions&edit=$encId">Modifier les paramètres de cette session</a>
          <a class="b" style="background:#c98900" href="/mikhmon?session=$encId&view=app&tab=generate&inst=$encInst">Générer des tickets hors ligne</a>
        </div>
        """.trimIndent()
    }

    private fun renderDirectoryListingHtml(relDir: String, dir: File, theme: MikhmonThemePalette): String {
        val items = dir.listFiles()?.sortedBy { it.name.lowercase(Locale.ROOT) }?.joinToString("") { f ->
            val icon = if (f.isDirectory) "📁" else "📄"
            val href = "/${urlEnc(relDir)}/${urlEnc(f.name)}${if (f.isDirectory) "/" else ""}"
            "<li><a href='$href'>$icon ${esc(f.name)}</a> <small>(${if (f.isDirectory) "dossier" else "${f.length()} o"})</small></li>"
        } ?: "<li>Dossier vide</li>"
        return """
        <!doctype html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Index of /${esc(relDir)}</title>
        <style>body{font-family:system-ui,sans-serif;background:${theme.bg};color:${theme.text};padding:16px}a{color:${theme.accent};text-decoration:none}li{padding:6px 0;border-bottom:1px solid ${theme.cardBorder}}</style>
        </head><body><h2>Index de /${esc(relDir)}</h2><p><a href="/">← Retour accueil serveur</a></p><ul>$items</ul></body></html>
        """.trimIndent()
    }

    private fun renderPhpNoticeHtml(path: String, instanceLabel: String, theme: MikhmonThemePalette): String {
        val encInst = urlEnc(instanceLabel)
        return """
        <!doctype html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Script PHP · ${esc(path)}</title>
        <style>body{font-family:system-ui,sans-serif;background:${theme.bg};color:${theme.text};padding:16px}.card{background:${theme.surface};border:1px solid ${theme.cardBorder};border-radius:14px;padding:16px;max-width:600px;margin:auto}a.btn{display:block;text-align:center;background:#0B6E4F;color:#fff;padding:12px;border-radius:10px;text-decoration:none;font-weight:700;margin-top:10px}</style>
        </head><body><div class="card"><h2>Script PHP personnalisé</h2>
        <p>Le fichier <code>${esc(path)}</code> est présent dans <code>htdocs</code>, mais aucun binaire natif <code>libphp.so</code> n'est embarqué dans cet APK pour exécuter des scripts PHP arbitraires.</p>
        <p>Les interfaces Mikhmon intégrées (sessions, hotspot, tickets, PPPoE, DHCP) fonctionnent néanmoins nativement via le serveur embarqué :</p>
        <a class="btn" href="/$encInst/admin.php?id=sessions">Ouvrir Mikhmon (${esc(instanceLabel)})</a>
        <a class="btn" style="background:#3c8dbc" href="/">Accueil serveur 127.0.0.1</a></div></body></html>
        """.trimIndent()
    }

    private fun renderNotFoundHtml(path: String): String {
        return """
        <!doctype html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <link rel="stylesheet" href="/afro.css"><title>404 · AfroWebServ</title></head>
        <body><div class="r"><h2>Page introuvable (404)</h2><p>La ressource <code>${esc(path)}</code> n'existe pas sur 127.0.0.1.</p>
        <a class="b" href="/">Retour à l'accueil serveur</a></div></body></html>
        """.trimIndent()
    }

    private fun scanHtdocsFolders(context: Context): List<String> {
        val root = File(context.filesDir, "htdocs")
        if (!root.exists() || !root.isDirectory) return emptyList()
        return root.listFiles()
            ?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.map { it.name }
            ?.sorted()
            ?: emptyList()
    }

    private fun serveHtdocsStatic(context: Context, requestPath: String): HttpResponse? {
        val root = File(context.filesDir, "htdocs")
        if (!root.exists()) return null
        val rootCanonical = root.canonicalPath
        val rel = requestPath.trimStart('/')
        if (rel.isEmpty() || rel.contains("..")) return null

        // Block dotfiles, config/include directories, and sensitive backup/database artifacts
        val segments = rel.split('/').filter { it.isNotEmpty() }
        if (segments.any { it.startsWith(".") || it.equals("include", ignoreCase = true) }) return null
        val lowerRel = rel.lowercase(Locale.ROOT)
        if (lowerRel.endsWith(".bak") || lowerRel.endsWith(".log") || lowerRel.endsWith(".zip") ||
            lowerRel.endsWith(".db") || lowerRel.endsWith(".sqlite") || lowerRel.endsWith(".env") ||
            lowerRel.endsWith(".ini") || lowerRel.endsWith(".sh")
        ) return null

        val target = File(root, rel)
        val finalFile = if (target.isDirectory) {
            File(target, "index.html").takeIf { it.exists() && it.isFile } ?: return null
        } else {
            target
        }
        if (!finalFile.canonicalPath.startsWith(rootCanonical + File.separator)) return null
        if (!finalFile.exists() || !finalFile.isFile) return null
        return HttpResponse(
            statusCode = 200,
            statusText = "OK",
            contentType = mimeTypeFor(finalFile.name),
            body = finalFile.readBytes(),
            extraHeaders = mapOf("Cache-Control" to "public, max-age=3600")
        )
    }

    private fun serveBundledAsset(context: Context, requestPath: String): HttpResponse? {
        val rel = requestPath.trimStart('/')
        if (rel.isEmpty() || rel.contains("..") || rel.contains("/")) return null
        val allowedPublicAssets = setOf(
            "afro.css", "afro-grid.js", "afro-scan.js", "afro-menu.js",
            "md5.js", "logo.png", "schema.png", "oui.txt"
        )
        if (rel.lowercase(Locale.ROOT) !in allowedPublicAssets) return null
        return try {
            val bytes = context.assets.open(rel).use { it.readBytes() }
            HttpResponse(
                statusCode = 200,
                statusText = "OK",
                contentType = mimeTypeFor(rel),
                body = bytes,
                extraHeaders = mapOf("Cache-Control" to "public, max-age=3600")
            )
        } catch (_: Exception) {
            null
        }
    }

    private fun htmlResponse(html: String, statusCode: Int = 200, statusText: String = "OK"): HttpResponse {
        return HttpResponse(
            statusCode = statusCode,
            statusText = statusText,
            contentType = "text/html; charset=utf-8",
            body = html.toByteArray(Charsets.UTF_8),
            extraHeaders = mapOf("Cache-Control" to "no-store")
        )
    }

    private fun jsonResponse(json: String): HttpResponse {
        return HttpResponse(
            statusCode = 200,
            statusText = "OK",
            contentType = "application/json; charset=utf-8",
            body = json.toByteArray(Charsets.UTF_8),
            extraHeaders = mapOf("Cache-Control" to "no-store")
        )
    }

    private fun mimeTypeFor(name: String): String {
        return when (name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
            "html", "htm" -> "text/html; charset=utf-8"
            "css" -> "text/css; charset=utf-8"
            "js" -> "application/javascript; charset=utf-8"
            "json" -> "application/json; charset=utf-8"
            "png" -> "image/png"
            "jpg", "jpeg" -> "image/jpeg"
            "gif" -> "image/gif"
            "svg" -> "image/svg+xml"
            "ico" -> "image/x-icon"
            "woff" -> "font/woff"
            "woff2" -> "font/woff2"
            "ttf" -> "font/ttf"
            "txt", "oui" -> "text/plain; charset=utf-8"
            else -> "application/octet-stream"
        }
    }

    private fun esc(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    private fun urlEnc(s: String): String = URLEncoder.encode(s, "UTF-8")

    private fun slugify(s: String): String = s
        .lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')
}
