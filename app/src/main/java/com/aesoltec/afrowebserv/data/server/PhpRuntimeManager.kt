package com.aesoltec.afrowebserv.data.server

import android.content.Context
import android.os.SystemClock
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.io.File
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class PhpStartResult(
    val process: Process,
    val port: Int
)

/**
 * Manages the native `libphp.so` built-in web server lifecycle:
 * launch, `lan_guard.php` generation, access/error log parsing, readiness probe, and shutdown.
 */
internal class PhpRuntimeManager(
    private val tag: String = "LocalMikhmonServer"
) {
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.ROOT)
    private val phpAccessRegex = Regex("""(\[?[:\da-fA-F.]+\]?):\d+\s+\[(\d+)\]:\s+(\w+)\s+(.*)""")

    fun findNativePhpBinary(ctx: Context): File? {
        val phpBin = File(ctx.applicationInfo.nativeLibraryDir, "libphp.so")
        return phpBin.takeIf { it.exists() && (it.canExecute() || it.setExecutable(true)) }
    }

    fun isPortAvailable(host: String, port: Int): Boolean = try {
        ServerSocket().use { ss ->
            ss.reuseAddress = true
            ss.bind(InetSocketAddress(host, port))
            true
        }
    } catch (_: Exception) {
        false
    }

    suspend fun startNativePhp(
        ctx: Context,
        scope: CoroutineScope,
        phpBin: File,
        bindHost: String,
        desiredPort: Int,
        lanEnabled: Boolean,
        sessionLanToken: String,
        isStopped: () -> Boolean,
        registerProcess: (Process) -> Boolean,
        clearProcessIfSame: (Process) -> Unit,
        isCurrentProcess: (Process) -> Boolean,
        onAccessLog: (ServerLogEntry) -> Unit,
        onErrorLog: (ServerLogEntry) -> Unit,
        onExit: (Process, Int, String) -> Unit
    ): PhpStartResult? {
        val htdocsDir = File(ctx.filesDir, "htdocs").apply { mkdirs() }
        val tmpDir = File(ctx.cacheDir, "tmp").apply { mkdirs() }
        val sessionsDir = File(ctx.filesDir, "sessions").apply { mkdirs() }
        val candidatePorts = (listOf(desiredPort) + (8080..8099)).distinct()

        for (p in candidatePorts) {
            if (isStopped()) return null
            if (!isPortAvailable(bindHost, p)) continue
            try {
                val cmd = buildPhpCommand(phpBin, sessionsDir, tmpDir, htdocsDir, bindHost, p)
                if (lanEnabled) {
                    val guardFile = writeLanGuardScript(ctx)
                    cmd.add(guardFile.absolutePath)
                }
                val pb = ProcessBuilder(cmd).directory(htdocsDir).redirectErrorStream(true)
                pb.environment()["TMPDIR"] = tmpDir.absolutePath
                if (lanEnabled) {
                    pb.environment()["AFRO_LAN_TOKEN"] = sessionLanToken
                }
                val proc = pb.start()

                if (!registerProcess(proc)) {
                    proc.destroy()
                    return null
                }

                val logTail = StringBuilder()
                scope.launch {
                    streamProcessLogs(proc, logTail, onAccessLog, onErrorLog)
                }

                val ready = awaitReady(p, proc, isStopped, isCurrentProcess)
                if (ready && isCurrentProcess(proc) && !isStopped()) {
                    scope.launch {
                        val exitCode = runCatching { proc.waitFor() }.getOrDefault(-1)
                        onExit(proc, exitCode, logTail.toString().trim())
                    }
                    return PhpStartResult(process = proc, port = p)
                } else {
                    proc.destroy()
                    clearProcessIfSame(proc)
                }
            } catch (e: Exception) {
                Log.w(tag, "Native PHP start error on $bindHost:$p: ${e.message}")
            }
        }
        return null
    }

    fun terminateProcess(proc: Process?) {
        if (proc == null) return
        try {
            proc.destroy()
            if (proc.isAlive) proc.destroyForcibly()
        } catch (_: Exception) { }
    }

    fun parsePhpLogLine(line: String): ServerLogEntry? {
        val m = phpAccessRegex.find(line) ?: return null
        return ServerLogEntry(
            timestamp = timeFormat.format(Date()),
            clientIp = m.groupValues[1],
            method = m.groupValues[3],
            path = m.groupValues[4].trim(),
            statusCode = m.groupValues[2].toIntOrNull() ?: 200
        )
    }

    private fun buildPhpCommand(
        phpBin: File,
        sessionsDir: File,
        tmpDir: File,
        htdocsDir: File,
        bindHost: String,
        port: Int
    ): MutableList<String> = mutableListOf(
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
        "-S", "$bindHost:$port",
        "-t", htdocsDir.absolutePath
    )

    private fun writeLanGuardScript(ctx: Context): File {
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
        return guardFile
    }

    private fun streamProcessLogs(
        proc: Process,
        logTail: StringBuilder,
        onAccessLog: (ServerLogEntry) -> Unit,
        onErrorLog: (ServerLogEntry) -> Unit
    ) {
        try {
            proc.inputStream.bufferedReader().use { reader ->
                var line = reader.readLine()
                while (line != null) {
                    if (logTail.length > 512) logTail.delete(0, logTail.length - 256)
                    logTail.append(line).append('\n')
                    val accessEntry = parsePhpLogLine(line)
                    if (accessEntry != null) {
                        onAccessLog(accessEntry)
                    } else if (
                        line.contains("PHP Fatal error", ignoreCase = true) ||
                        line.contains("PHP Parse error", ignoreCase = true) ||
                        line.contains("PHP Warning", ignoreCase = true) ||
                        line.contains("Failed to listen", ignoreCase = true)
                    ) {
                        Log.e(tag, line)
                        onErrorLog(
                            ServerLogEntry(
                                timestamp = timeFormat.format(Date()),
                                clientIp = "127.0.0.1",
                                method = "PHP",
                                path = line.trim().take(180),
                                statusCode = 500
                            )
                        )
                    }
                    line = reader.readLine()
                }
            }
        } catch (_: Exception) { }
    }

    private suspend fun awaitReady(
        port: Int,
        proc: Process,
        isStopped: () -> Boolean,
        isCurrentProcess: (Process) -> Boolean
    ): Boolean {
        for (attempt in 0 until 60) {
            if (isStopped() || !isCurrentProcess(proc) || !proc.isAlive) return false
            try {
                Socket().use { sock ->
                    sock.connect(InetSocketAddress("127.0.0.1", port), 300)
                }
                return true
            } catch (_: Exception) {
                delay(100)
            }
        }
        return false
    }

    fun shouldRestartAfterCrash(
        firstCrashTimeMs: Long,
        currentCrashCount: Int
    ): Triple<Long, Int, Boolean> {
        val now = SystemClock.elapsedRealtime()
        val windowStart = if (now - firstCrashTimeMs > 60_000L) now else firstCrashTimeMs
        val nextCount = if (now - firstCrashTimeMs > 60_000L) 1 else currentCrashCount + 1
        return Triple(windowStart, nextCount, nextCount <= 3)
    }
}
