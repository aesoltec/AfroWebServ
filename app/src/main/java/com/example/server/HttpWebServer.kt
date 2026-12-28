package com.example.server

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.io.BufferedOutputStream
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.net.InetAddress
import java.net.NetworkInterface
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

enum class ServerStatus { STOPPED, STARTING, RUNNING, ERROR }

data class HttpLogEntry(
    val time: String,
    val method: String,
    val path: String,
    val status: Int,
    val client: String,
)

data class ServerState(
    val status: ServerStatus = ServerStatus.STOPPED,
    val port: Int = 8080,
    val bindLan: Boolean = false,
    val activeSite: String = "portail-hotspot",
    val displayUrl: String = "http://127.0.0.1:8080",
    val lanUrl: String? = null,
    val rootDirPath: String = "",
    val activeSitePath: String = "",
    val activeSiteFileCount: Int = 0,
    val activeSiteSizeBytes: Long = 0L,
    val requestCount: Int = 0,
    val startedAt: Long = 0L,
    val errorMessage: String? = null,
    val logs: List<HttpLogEntry> = emptyList(),
)

class HttpWebServer(
    private val sitesRoot: File,
    private val extraRoots: Map<String, File> = emptyMap(),
) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private val reqCounter = AtomicInteger(0)
    private val timeFmt = SimpleDateFormat("HH:mm:ss", Locale.FRANCE)

    private val _state = MutableStateFlow(buildDirSnapshot(ServerState()))
    val state: StateFlow<ServerState> = _state.asStateFlow()

    private fun resolveSiteRoot(folder: String): File {
        if (File(sitesRoot, folder).isDirectory) return sitesRoot
        for ((_, root) in extraRoots) {
            if (File(root, folder).isDirectory) return root
        }
        return sitesRoot
    }

    private fun buildDirSnapshot(base: ServerState): ServerState {
        val chosenRoot = resolveSiteRoot(base.activeSite)
        val activeDir = File(chosenRoot, base.activeSite)
        val files = activeDir.walkTopDown().filter { it.isFile }.toList()
        return base.copy(
            rootDirPath = sitesRoot.absolutePath,
            activeSitePath = activeDir.absolutePath,
            activeSiteFileCount = files.size,
            activeSiteSizeBytes = files.sumOf { it.length() },
        )
    }

    fun refreshDirectoryInfo() {
        _state.update { buildDirSnapshot(it) }
    }

    @Synchronized
    fun start(port: Int, bindLan: Boolean, activeSite: String) {
        if (_state.value.status == ServerStatus.RUNNING &&
            _state.value.port == port &&
            _state.value.bindLan == bindLan &&
            _state.value.activeSite == activeSite
        ) return

        stop()
        val safePort = port.coerceIn(1024, 65535)
        val lanIp = if (bindLan) findLocalLanIp() else null
        _state.value = buildDirSnapshot(
            ServerState(
                status = ServerStatus.STARTING,
                port = safePort,
                bindLan = bindLan,
                activeSite = activeSite,
                displayUrl = "http://127.0.0.1:$safePort",
                lanUrl = lanIp?.let { "http://$it:$safePort" },
            )
        )

        acceptJob = scope.launch {
            try {
                val bindAddr = if (bindLan) InetAddress.getByName("0.0.0.0")
                else InetAddress.getByName("127.0.0.1")
                val socket = ServerSocket(safePort, 50, bindAddr)
                serverSocket = socket
                reqCounter.set(0)
                _state.update {
                    buildDirSnapshot(
                        it.copy(
                            status = ServerStatus.RUNNING,
                            startedAt = System.currentTimeMillis(),
                            errorMessage = null,
                            logs = listOf(
                                HttpLogEntry(
                                    timeFmt.format(Date()),
                                    "SYS",
                                    "Écoute sur ${if (bindLan) "0.0.0.0 (LAN)" else "127.0.0.1 (local)"}:$safePort",
                                    200,
                                    "AfroWebServ",
                                )
                            ),
                        )
                    )
                }

                while (!socket.isClosed) {
                    val client = try {
                        socket.accept()
                    } catch (_: Exception) {
                        break
                    }
                    launch { handleClient(client) }
                }
            } catch (e: Exception) {
                if (_state.value.status != ServerStatus.STOPPED) {
                    _state.update {
                        it.copy(
                            status = ServerStatus.ERROR,
                            errorMessage = "Port $safePort indisponible : ${e.localizedMessage ?: "erreur socket"}",
                        )
                    }
                }
            }
        }
    }

    @Synchronized
    fun stop() {
        _state.update { it.copy(status = ServerStatus.STOPPED, errorMessage = null) }
        acceptJob?.cancel()
        acceptJob = null
        runCatching { serverSocket?.close() }
        serverSocket = null
    }

    fun switchActiveSite(siteFolder: String) {
        _state.update { buildDirSnapshot(it.copy(activeSite = siteFolder)) }
    }

    fun clearLogs() {
        _state.update { it.copy(logs = emptyList()) }
    }

    private fun handleClient(socket: Socket) {
        socket.use { s ->
            s.soTimeout = 5000
            val reader = BufferedReader(InputStreamReader(s.getInputStream(), Charsets.ISO_8859_1))
            val out = BufferedOutputStream(s.getOutputStream())
            val requestLine = reader.readLine() ?: return
            val parts = requestLine.split(" ")
            if (parts.size < 2) return
            val method = parts[0].uppercase(Locale.US)
            val rawTarget = parts[1].substringBefore("?")
            val decodedPath = runCatching { URLDecoder.decode(rawTarget, "UTF-8") }.getOrDefault(rawTarget)
            // Drain headers
            while (true) {
                val line = reader.readLine() ?: break
                if (line.isEmpty()) break
            }

            val clientIp = s.inetAddress?.hostAddress ?: "local"
            if (method != "GET" && method != "HEAD") {
                sendText(out, 405, "Method Not Allowed", "Méthode non autorisée", method == "HEAD")
                appendLog(method, decodedPath, 405, clientIp)
                return
            }

            // Determine target root & directory: supports /sites/<rootLabel>/<folder>/... and /sites/<folder>/...
            val (baseRoot, siteDir, relPath) = if (decodedPath.startsWith("/sites/")) {
                val trimmed = decodedPath.removePrefix("/sites/")
                val firstSeg = trimmed.substringBefore("/")
                val afterFirst = if (trimmed.contains("/")) trimmed.substringAfter("/") else ""
                val extraRoot = extraRoots[firstSeg]
                if (extraRoot != null && afterFirst.isNotEmpty()) {
                    val folder = afterFirst.substringBefore("/")
                    val rest = if (afterFirst.contains("/")) afterFirst.substringAfter("/") else ""
                    val br = extraRoot.canonicalFile
                    Triple(br, File(br, folder), rest)
                } else {
                    val br = sitesRoot.canonicalFile
                    Triple(br, File(br, firstSeg), afterFirst)
                }
            } else {
                val br = resolveSiteRoot(_state.value.activeSite).canonicalFile
                Triple(br, File(br, _state.value.activeSite), decodedPath.trimStart('/'))
            }

            val canonicalSite = siteDir.canonicalFile
            val basePrefix = baseRoot.path + File.separator
            if (canonicalSite.path != baseRoot.path && !canonicalSite.path.startsWith(basePrefix)) {
                sendText(out, 403, "Forbidden", "Accès interdit", method == "HEAD")
                appendLog(method, decodedPath, 403, clientIp)
                return
            }

            var target = if (relPath.isEmpty()) File(canonicalSite, "index.html")
            else File(canonicalSite, relPath)

            if (target.isDirectory) {
                val idx = File(target, "index.html")
                val login = File(target, "login.html")
                val adminPhp = File(target, "admin.php")
                val indexPhp = File(target, "index.php")
                target = when {
                    idx.exists() -> idx
                    login.exists() -> login
                    adminPhp.exists() -> adminPhp
                    indexPhp.exists() -> indexPhp
                    else -> target
                }
            }

            val canonicalTarget = target.canonicalFile
            val sitePrefix = canonicalSite.path + File.separator
            if (canonicalTarget.path != canonicalSite.path && !canonicalTarget.path.startsWith(sitePrefix)) {
                sendText(out, 403, "Forbidden", "Accès interdit", method == "HEAD")
                appendLog(method, decodedPath, 403, clientIp)
                return
            }

            if (!canonicalTarget.exists()) {
                // Fallback to login.html for hotspot previews
                val fallback = File(canonicalSite, "login.html")
                if (relPath.isEmpty() && fallback.exists()) {
                    sendFile(out, fallback, method == "HEAD")
                    appendLog(method, decodedPath, 200, clientIp)
                    return
                }
                sendText(out, 404, "Not Found", notFoundHtml(decodedPath), method == "HEAD", "text/html; charset=utf-8")
                appendLog(method, decodedPath, 404, clientIp)
                return
            }

            if (canonicalTarget.isDirectory) {
                sendText(out, 200, "OK", directoryListingHtml(decodedPath, canonicalTarget), method == "HEAD", "text/html; charset=utf-8")
                appendLog(method, decodedPath, 200, clientIp)
                return
            }

            // Sécurité : ne jamais exposer le code source PHP (ex. include/config.php) en téléchargement brut.
            if (canonicalTarget.extension.equals("php", ignoreCase = true) ||
                canonicalTarget.name.equals("config.php", ignoreCase = true)
            ) {
                sendText(
                    out,
                    501,
                    "Not Implemented",
                    phpUnsupportedHtml(decodedPath),
                    method == "HEAD",
                    "text/html; charset=utf-8",
                )
                appendLog(method, decodedPath, 501, clientIp)
                return
            }

            sendFile(out, canonicalTarget, method == "HEAD")
            appendLog(method, decodedPath, 200, clientIp)
        }
    }

    private fun sendFile(out: BufferedOutputStream, file: File, headOnly: Boolean) {
        val bytes = file.readBytes()
        val mime = guessMime(file.name)
        val headers = buildString {
            append("HTTP/1.1 200 OK\r\n")
            append("Content-Type: $mime\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("X-Content-Type-Options: nosniff\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.ISO_8859_1))
        if (!headOnly) out.write(bytes)
        out.flush()
    }

    private fun sendText(
        out: BufferedOutputStream,
        code: Int,
        reason: String,
        body: String,
        headOnly: Boolean,
        contentType: String = "text/plain; charset=utf-8",
    ) {
        val bytes = body.toByteArray(Charsets.UTF_8)
        val headers = buildString {
            append("HTTP/1.1 $code $reason\r\n")
            append("Content-Type: $contentType\r\n")
            append("Content-Length: ${bytes.size}\r\n")
            append("Connection: close\r\n\r\n")
        }
        out.write(headers.toByteArray(Charsets.ISO_8859_1))
        if (!headOnly) out.write(bytes)
        out.flush()
    }

    private fun appendLog(method: String, path: String, status: Int, client: String) {
        val count = reqCounter.incrementAndGet()
        val entry = HttpLogEntry(timeFmt.format(Date()), method, path, status, client)
        _state.update {
            it.copy(
                requestCount = count,
                logs = (listOf(entry) + it.logs).take(60),
            )
        }
    }

    private fun guessMime(name: String): String = when (name.substringAfterLast('.', "").lowercase(Locale.US)) {
        "html", "htm" -> "text/html; charset=utf-8"
        "css" -> "text/css; charset=utf-8"
        "js", "mjs" -> "application/javascript; charset=utf-8"
        "json" -> "application/json; charset=utf-8"
        "svg" -> "image/svg+xml"
        "png" -> "image/png"
        "jpg", "jpeg" -> "image/jpeg"
        "gif" -> "image/gif"
        "bmp" -> "image/bmp"
        "webp" -> "image/webp"
        "ico" -> "image/x-icon"
        "pdf" -> "application/pdf"
        "txt", "rsc", "log", "csv" -> "text/plain; charset=utf-8"
        "xml", "xsd" -> "application/xml; charset=utf-8"
        "woff" -> "font/woff"
        "woff2" -> "font/woff2"
        else -> "application/octet-stream"
    }

    private fun escapeHtml(s: String): String =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    private fun phpUnsupportedHtml(path: String) = """
        <!DOCTYPE html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Exécution PHP non disponible — AfroWebServ</title>
        <style>body{font-family:system-ui,sans-serif;background:#f4f7f5;color:#0f241b;padding:28px;text-align:center}
        .card{background:#fff;border-radius:16px;padding:24px;max-width:460px;margin:auto;box-shadow:0 4px 18px rgba(0,0,0,.06)}
        h1{color:#8c6200;margin:0 0 8px;font-size:20px}code{background:#eaf0ec;padding:2px 6px;border-radius:6px;word-break:break-all}</style></head>
        <body><div class="card"><h1>Exécution PHP non disponible sur ce serveur statique</h1>
        <p>La page demandée est un script PHP (ex. instance Mikhmon) :</p>
        <p><code>${escapeHtml(path)}</code></p>
        <p style="font-size:13px;color:#4f645b">Par sécurité, le serveur HTTP statique ne sert jamais le code source PHP (qui peut contenir des identifiants routeur). Sur un appareil ARM/ARM64 compatible, ouvrez l’instance via le bouton <b>Ouvrir</b> de <b>Mes Mikhmon &amp; Sites</b> pour lancer le moteur PHP 7.4 local (127.0.0.1 uniquement).</p>
        <p style="font-size:13px;color:#0a6844">Vos fichiers et dossiers Mikhmon restent intacts et sauvegardables en ZIP.</p></div></body></html>
    """.trimIndent()

    private fun notFoundHtml(path: String) = """
        <!DOCTYPE html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>404 — AfroWebServ</title>
        <style>body{font-family:system-ui,sans-serif;background:#f4f7f5;color:#0f241b;padding:32px;text-align:center}
        .card{background:#fff;border-radius:16px;padding:24px;max-width:420px;margin:auto;box-shadow:0 4px 18px rgba(0,0,0,.06)}
        h1{color:#0a6844;margin:0 0 8px}code{background:#eaf0ec;padding:2px 6px;border-radius:6px}</style></head>
        <body><div class="card"><h1>404</h1><p>Ressource introuvable :</p><code>${escapeHtml(path)}</code></div></body></html>
    """.trimIndent()

    private fun directoryListingHtml(reqPath: String, dir: File): String {
        val items = dir.listFiles()?.sortedBy { it.name.lowercase(Locale.US) }.orEmpty()
        val rows = items.joinToString("") { f ->
            val slash = if (reqPath.endsWith("/")) "" else "/"
            val href = escapeHtml("$reqPath$slash${f.name}")
            val icon = if (f.isDirectory) "📁" else "📄"
            "<li><a href=\"$href\">$icon ${escapeHtml(f.name)}</a></li>"
        }
        return """
            <!DOCTYPE html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
            <title>Index — ${escapeHtml(reqPath)}</title>
            <style>body{font-family:system-ui,sans-serif;background:#f4f7f5;color:#0f241b;padding:20px}
            ul{list-style:none;padding:0}li{background:#fff;margin:8px 0;padding:12px 16px;border-radius:12px}
            a{color:#0a6844;text-decoration:none;font-weight:600}</style></head>
            <body><h2>Index de ${escapeHtml(reqPath)}</h2><ul>$rows</ul></body></html>
        """.trimIndent()
    }

    companion object {
        fun findLocalLanIp(): String? = runCatching {
            NetworkInterface.getNetworkInterfaces()?.toList()
                ?.filter { it.isUp && !it.isLoopback }
                ?.flatMap { it.inetAddresses.toList() }
                ?.firstOrNull { !it.isLoopbackAddress && it.hostAddress?.contains(':') == false }
                ?.hostAddress
        }.getOrNull()
    }
}
