package com.aesoltec.afrowebserv.data.server

import android.content.Context
import android.util.Log
import com.aesoltec.afrowebserv.BuildConfig
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.net.InetAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.security.MessageDigest
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

internal data class HttpRequest(
    val method: String,
    val rawPath: String,
    val path: String,
    val queryParams: Map<String, String>,
    val headers: Map<String, String>,
    val bodyParams: Map<String, String>,
    val clientIp: String
)

internal data class HttpResponse(
    val statusCode: Int,
    val statusText: String,
    val contentType: String,
    val body: ByteArray,
    val extraHeaders: Map<String, String> = emptyMap()
)

internal data class BoundSocketResult(
    val socket: ServerSocket,
    val port: Int
)

/**
 * Embedded Kotlin HTTP server used as fallback when native `libphp.so` is unavailable.
 * Handles socket binding, HTTP/1.1 parsing, constant-time LAN token auth, and safe static serving.
 */
internal class EmbeddedHttpServer(
    private val tag: String = "LocalMikhmonServer"
) {
    private val maxBodyBytes = 2 * 1024 * 1024
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.ROOT)

    fun bindAvailableSocket(bindHost: String, desiredPort: Int): Pair<BoundSocketResult?, Exception?> {
        var lastBindErr: Exception? = null
        val candidatePorts = (listOf(desiredPort) + (8080..8099)).distinct()
        for (p in candidatePorts) {
            try {
                val ss = ServerSocket(p, 50, InetAddress.getByName(bindHost)).apply {
                    reuseAddress = true
                }
                return BoundSocketResult(ss, p) to null
            } catch (e: Exception) {
                lastBindErr = e
            }
        }
        return null to lastBindErr
    }

    suspend fun handleClient(
        socket: Socket,
        sessionLanToken: String,
        route: suspend (HttpRequest) -> HttpResponse,
        onLog: (ServerLogEntry) -> Unit
    ) {
        socket.use { sock ->
            try {
                sock.soTimeout = 12_000
                val clientIp = sock.inetAddress?.hostAddress ?: "127.0.0.1"
                val input = BufferedInputStream(sock.getInputStream())
                val request = parseHttpRequest(input, clientIp) ?: return

                val baseResp = route(request)
                val response = attachLanCookieIfQueryAuth(request, baseResp, sessionLanToken)
                onLog(
                    ServerLogEntry(
                        timestamp = timeFormat.format(Date()),
                        clientIp = clientIp,
                        method = request.method,
                        path = request.rawPath,
                        statusCode = response.statusCode
                    )
                )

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
                Log.w(tag, "Client error: ${e.message}")
            }
        }
    }

    fun isLoopbackClient(clientIp: String): Boolean {
        val clean = clientIp.trim().removePrefix("::ffff:")
        return clean == "127.0.0.1" || clean == "::1" || clean == "0:0:0:0:0:0:0:1"
    }

    fun constantTimeEquals(a: String?, b: String): Boolean {
        if (a.isNullOrEmpty()) return false
        return MessageDigest.isEqual(
            a.toByteArray(Charsets.UTF_8),
            b.toByteArray(Charsets.UTF_8)
        )
    }

    fun hasValidLanAuth(req: HttpRequest, sessionLanToken: String): Boolean {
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

    fun attachLanCookieIfQueryAuth(
        req: HttpRequest,
        resp: HttpResponse,
        sessionLanToken: String
    ): HttpResponse {
        if (isLoopbackClient(req.clientIp)) return resp
        val qToken = req.queryParams["token"]?.trim()
        if (!constantTimeEquals(qToken, sessionLanToken)) return resp
        val updatedHeaders = resp.extraHeaders.toMutableMap()
        updatedHeaders["Set-Cookie"] = "afro_lan_token=$sessionLanToken; Path=/; HttpOnly; SameSite=Strict"
        return resp.copy(extraHeaders = updatedHeaders)
    }

    fun serveHtdocsStatic(context: Context, requestPath: String): HttpResponse? {
        val root = File(context.filesDir, "htdocs")
        if (!root.exists()) return null
        val rootCanonical = root.canonicalPath
        val rel = requestPath.trimStart('/')
        if (rel.isEmpty() || rel.contains("..")) return null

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

    fun serveBundledAsset(context: Context, requestPath: String): HttpResponse? {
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

    fun htmlResponse(html: String, statusCode: Int = 200, statusText: String = "OK"): HttpResponse =
        HttpResponse(
            statusCode = statusCode,
            statusText = statusText,
            contentType = "text/html; charset=utf-8",
            body = html.toByteArray(Charsets.UTF_8),
            extraHeaders = mapOf("Cache-Control" to "no-store")
        )

    fun jsonResponse(json: String): HttpResponse =
        HttpResponse(
            statusCode = 200,
            statusText = "OK",
            contentType = "application/json; charset=utf-8",
            body = json.toByteArray(Charsets.UTF_8),
            extraHeaders = mapOf("Cache-Control" to "no-store")
        )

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

        val contentLength = (headers["content-length"]?.toIntOrNull() ?: 0).coerceIn(0, maxBodyBytes)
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
            if (b == -1) return if (baos.size() == 0) null else baos.toString("UTF-8")
            if (b == '\n'.code) break
            if (b != '\r'.code) baos.write(b)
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

    private fun mimeTypeFor(name: String): String =
        when (name.substringAfterLast('.', "").lowercase(Locale.ROOT)) {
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
