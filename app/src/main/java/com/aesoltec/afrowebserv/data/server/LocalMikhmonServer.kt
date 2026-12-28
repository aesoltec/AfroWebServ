package com.aesoltec.afrowebserv.data.server

import android.content.Context
import android.util.Log
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.HotspotUser
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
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
import java.net.ServerSocket
import java.net.Socket
import java.net.URLDecoder
import java.net.URLEncoder
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

data class LocalServerStatus(
    val isRunning: Boolean = false,
    val host: String = "127.0.0.1",
    val port: Int = 8080,
    val requestsServed: Long = 0L,
    val installedApps: List<String> = emptyList(),
    val lastError: String? = null
) {
    val baseUrl: String get() = "http://$host:$port"
}

private data class HttpRequest(
    val method: String,
    val rawPath: String,
    val path: String,
    val queryParams: Map<String, String>,
    val headers: Map<String, String>,
    val bodyParams: Map<String, String>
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

object LocalMikhmonServer {
    private const val TAG = "LocalMikhmonServer"
    private const val MAX_BODY_BYTES = 2 * 1024 * 1024

    private val _status = MutableStateFlow(LocalServerStatus())
    val status: StateFlow<LocalServerStatus> = _status.asStateFlow()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private val lock = Any()
    private var serverSocket: ServerSocket? = null
    private var acceptJob: Job? = null
    private var appContext: Context? = null
    private val lastGeneratedBatches = ConcurrentHashMap<String, GeneratedBatchCache>()

    fun start(context: Context, preferredPort: Int = 8080) {
        val ctx = context.applicationContext
        appContext = ctx
        synchronized(lock) {
            if (serverSocket != null && serverSocket?.isClosed == false && acceptJob?.isActive == true) {
                refreshInstalledApps(ctx)
                return
            }

            var boundSocket: ServerSocket? = null
            var boundPort = preferredPort
            var lastBindErr: Exception? = null
            val candidatePorts = listOf(preferredPort) + (8080..8090).filter { it != preferredPort }

            for (p in candidatePorts) {
                try {
                    val ss = ServerSocket(p, 50, InetAddress.getByName("127.0.0.1")).apply {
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
                val errMsg = lastBindErr?.message ?: "Impossible de lier 127.0.0.1"
                Log.e(TAG, "Start failed: $errMsg")
                _status.update {
                    it.copy(
                        isRunning = false,
                        installedApps = scanInstalledApps(ctx),
                        lastError = errMsg
                    )
                }
                return
            }

            serverSocket = boundSocket
            val installed = scanInstalledApps(ctx)
            _status.update {
                it.copy(
                    isRunning = true,
                    host = "127.0.0.1",
                    port = boundPort,
                    installedApps = installed,
                    lastError = null
                )
            }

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
    }

    fun stop() {
        synchronized(lock) {
            try {
                serverSocket?.close()
            } catch (_: Exception) { }
            serverSocket = null
            acceptJob?.cancel()
            acceptJob = null
            _status.update { it.copy(isRunning = false) }
        }
    }

    fun restart(context: Context) {
        stop()
        start(context)
    }

    fun refreshInstalledApps(context: Context) {
        val ctx = context.applicationContext
        appContext = ctx
        _status.update { it.copy(installedApps = scanInstalledApps(ctx)) }
    }

    fun mikhmonUrlForSite(site: MikhmonSite, tab: String = "dashboard"): String {
        val base = _status.value.baseUrl
        val encodedId = URLEncoder.encode(site.id, "UTF-8")
        return "$base/mikhmon?session=$encodedId&tab=$tab"
    }

    private fun scanInstalledApps(context: Context): List<String> {
        val root = File(context.filesDir, "htdocs")
        val folders = if (root.exists() && root.isDirectory) {
            root.listFiles()
                ?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.map { it.name }
                ?.sorted()
                ?: emptyList()
        } else {
            emptyList()
        }
        return (listOf("Mikhmon Runtime (Intégré)") + folders).distinct()
    }

    private suspend fun handleClient(socket: Socket, context: Context) {
        socket.use { sock ->
            try {
                sock.soTimeout = 12_000
                val input = BufferedInputStream(sock.getInputStream())
                val request = parseHttpRequest(input) ?: return
                _status.update { it.copy(requestsServed = it.requestsServed + 1) }

                val response = routeRequest(request, context)
                val out = sock.getOutputStream()
                val headerSb = StringBuilder()
                headerSb.append("HTTP/1.1 ${response.statusCode} ${response.statusText}\r\n")
                headerSb.append("Server: AfroWebServ-Embedded/10.6 (Android)\r\n")
                headerSb.append("Content-Type: ${response.contentType}\r\n")
                headerSb.append("Content-Length: ${response.body.size}\r\n")
                headerSb.append("Connection: close\r\n")
                for ((k, v) in response.extraHeaders) {
                    headerSb.append("$k: $v\r\n")
                }
                headerSb.append("\r\n")
                out.write(headerSb.toString().toByteArray(Charsets.US_ASCII))
                out.write(response.body)
                out.flush()
            } catch (e: Exception) {
                Log.w(TAG, "Client error: ${e.message}")
            }
        }
    }

    private fun parseHttpRequest(input: BufferedInputStream): HttpRequest? {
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
            bodyParams = bodyParams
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

    private suspend fun routeRequest(req: HttpRequest, context: Context): HttpResponse {
        val cleanPath = req.path.trim()
        val lowerPath = cleanPath.lowercase(Locale.ROOT)
        val repo = MikhmonRepository(context)
        val sites = repo.getSites()

        // 1. Static assets inside filesDir/htdocs (excluding .php dynamic files)
        if (!lowerPath.endsWith(".php") && cleanPath != "/") {
            serveHtdocsStatic(context, cleanPath)?.let { return it }
            serveBundledAsset(context, cleanPath)?.let { return it }
        }

        // 2. JSON routers endpoint (compatible with afrobox/routers.php)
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
            return jsonResponse(arr.toString())
        }

        // 3. Hub index page
        if (lowerPath == "/" || lowerPath == "/index.php" || lowerPath == "/admin.php") {
            val htdocsFolders = scanHtdocsFolders(context)
            return htmlResponse(renderHubHtml(sites, htdocsFolders))
        }

        // 4. Dedicated PPP route (/afro.php)
        if (lowerPath == "/afro.php") {
            val site = resolveSite(req, sites, repo.getSelectedSiteId())
            return handleMikhmonRoute(req.copy(queryParams = req.queryParams + ("tab" to (req.queryParams["tab"] ?: "ppp"))), site, sites)
        }

        // 5. Built-in Mikhmon runtime (/mikhmon, /afrobox.php, /hotspot.php, or /<folder>/...)
        if (
            lowerPath.startsWith("/mikhmon") ||
            lowerPath == "/afrobox.php" ||
            lowerPath == "/hotspot.php" ||
            lowerPath.endsWith(".php")
        ) {
            val site = resolveSite(req, sites, repo.getSelectedSiteId())
            return handleMikhmonRoute(req, site, sites)
        }

        // 6. Directory fallback inside htdocs (e.g., /Mikhmon-Import/ -> Mikhmon UI or index.html)
        val trimmedSegment = cleanPath.trim('/')
        if (trimmedSegment.isNotEmpty()) {
            val htdocsIndex = File(File(context.filesDir, "htdocs"), "$trimmedSegment/index.html")
            if (htdocsIndex.exists() && htdocsIndex.isFile) {
                serveHtdocsStatic(context, "/$trimmedSegment/index.html")?.let { return it }
            }
            val matchingSite = sites.firstOrNull {
                it.id.equals(trimmedSegment, ignoreCase = true) ||
                    slugify(it.name).equals(slugify(trimmedSegment), ignoreCase = true)
            }
            if (matchingSite != null || File(File(context.filesDir, "htdocs"), trimmedSegment).isDirectory) {
                val targetSite = matchingSite ?: resolveSite(req, sites, repo.getSelectedSiteId())
                return handleMikhmonRoute(req, targetSite, sites)
            }
        }

        return htmlResponse(renderNotFoundHtml(cleanPath), statusCode = 404, statusText = "Not Found")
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
                    slugify(it.name).equals(slugify(firstSeg), ignoreCase = true)
            }?.let { return it }
        }
        return sites.firstOrNull { it.id == selectedId }
            ?: sites.firstOrNull()
            ?: MikhmonSite("default", "MikroTik", "192.168.88.1")
    }

    private suspend fun handleMikhmonRoute(
        req: HttpRequest,
        site: MikhmonSite,
        allSites: List<MikhmonSite>
    ): HttpResponse {
        var tab = req.queryParams["tab"] ?: req.bodyParams["tab"] ?: "dashboard"
        var bannerMessage: String? = req.queryParams["msg"]
        var bannerIsError = req.queryParams["err"] == "1"

        if (req.method == "POST") {
            val action = req.bodyParams["action"].orEmpty()
            val client = RouterOsApiClient(site.ip, site.port, timeoutMs = 4000)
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
                            bannerMessage = "Routeur hors ligne : ${generated.size} ticket(s) générés pour aperçu local uniquement."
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

        val client = RouterOsApiClient(site.ip, site.port, timeoutMs = 3500)
        val connected = client.connectAndLogin(site.user, site.pass)
        val html = try {
            if (!connected) {
                renderMikhmonPage(
                    site = site,
                    allSites = allSites,
                    tab = tab,
                    isConnected = false,
                    bannerMessage = bannerMessage,
                    bannerIsError = bannerIsError,
                    bodyHtml = buildOfflineBody(site, tab, lastGeneratedBatches[site.id])
                )
            } else {
                val res = client.getSystemResource()
                val profiles = client.getHotspotProfileNames().ifEmpty { listOf("default") }
                val body = when (tab) {
                    "users" -> {
                        val users = client.getHotspotUsers()
                        buildUsersBody(site, users, profiles)
                    }
                    "generate" -> buildGenerateBody(site, profiles)
                    "active" -> {
                        val active = client.getActiveUsers()
                        buildActiveBody(site, active)
                    }
                    "dhcp" -> {
                        val leases = client.getDhcpLeases()
                        buildDhcpBody(leases)
                    }
                    "ppp" -> {
                        val secrets = client.getPppSecrets()
                        val pppActive = client.getPppActive()
                        buildPppBody(site, secrets, pppActive)
                    }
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
                    tab = tab,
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

    private fun renderHubHtml(sites: List<MikhmonSite>, htdocsFolders: List<String>): String {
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
                <a class="b" href="/mikhmon?session=$encId&tab=dashboard">Ouvrir Mikhmon</a>
                <a class="b" style="background:linear-gradient(135deg,#c98900,#F2A900)" href="/mikhmon?session=$encId&tab=generate">Générer Tickets</a>
              </div>
              <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:4px">
                <a class="b" style="background:#1c4d3c" href="/mikhmon?session=$encId&tab=active">Actifs Hotspot</a>
                <a class="b" style="background:#2d5a7b" href="/afro.php?session=$encId">PPPoE (afro.php)</a>
              </div>
            </div>
            """.trimIndent()
        }

        val foldersHtml = if (htdocsFolders.isNotEmpty()) {
            val links = htdocsFolders.joinToString("") { f ->
                "<a class='b' style='background:#334e43' href='/${urlEnc(f)}/'>Dossier importé : ${esc(f)}</a>"
            }
            "<div class='c'><h3>Archives Web Déployées (htdocs)</h3>$links</div>"
        } else ""

        return """
        <!doctype html>
        <html lang="fr">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width,initial-scale=1">
          <title>AfroWebServ · Serveur Local ${statusVal.host}:${statusVal.port}</title>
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
                <h2 style="margin:0;color:#fff;font-size:21px">AfroWebServ · Serveur Local</h2>
                <div style="opacity:.9;font-size:13px">Moteur Mikhmon HTTP embarqué sur ${esc(statusVal.host)}:${statusVal.port}</div>
              </div>
            </div>
            <div class="pill">● Actif · ${statusVal.requestsServed} requête(s) · ${sites.size} routeur(s)</div>
          </div>

          <h3>Sessions Mikhmon Configurées</h3>
          $sitesHtml
          $foldersHtml
        </body>
        </html>
        """.trimIndent()
    }

    private fun renderMikhmonPage(
        site: MikhmonSite,
        allSites: List<MikhmonSite>,
        tab: String,
        isConnected: Boolean,
        bannerMessage: String?,
        bannerIsError: Boolean,
        bodyHtml: String,
        identity: String = site.name,
        latencyMs: Long = 0L
    ): String {
        val encId = urlEnc(site.id)
        val siteOptions = allSites.joinToString("") { s ->
            val sel = if (s.id == site.id) " selected" else ""
            "<option value='${esc(s.id)}'$sel>${esc(s.name)} (${esc(s.ip)})</option>"
        }
        val tabs = listOf(
            "dashboard" to "Tableau",
            "users" to "Tickets",
            "generate" to "Générer",
            "active" to "Actifs",
            "dhcp" to "DHCP",
            "ppp" to "PPPoE",
            "print" to "Imprimer"
        )
        val navHtml = tabs.joinToString("") { (key, label) ->
            val activeCls = if (tab == key) "background:#0B6E4F;color:#fff;border-color:#0B6E4F" else "background:#fff;color:#16352a;border-color:#cfded6"
            "<a href='/mikhmon?session=$encId&tab=$key' style='text-decoration:none;padding:8px 12px;border-radius:12px;border:1px solid;font-weight:600;font-size:13px;white-space:nowrap;$activeCls'>$label</a>"
        }

        val bannerHtml = if (!bannerMessage.isNullOrBlank()) {
            val bg = if (bannerIsError) "#fdecea" else "#e6f4ee"
            val fg = if (bannerIsError) "#b71c1c" else "#0B6E4F"
            "<div class='c' style='background:$bg;border-color:$fg;color:$fg;font-weight:600'>${esc(bannerMessage)}</div>"
        } else ""

        val statusBadge = if (isConnected) {
            "<span style='background:#d9f7e8;color:#085c40;padding:4px 10px;border-radius:999px;font-size:12px;font-weight:700'>● En ligne · ${latencyMs} ms</span>"
        } else {
            "<span style='background:#fdecea;color:#b71c1c;padding:4px 10px;border-radius:999px;font-size:12px;font-weight:700'>● Hors ligne · ${esc(site.ip)}:${site.port}</span>"
        }

        return """
        <!doctype html>
        <html lang="fr">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width,initial-scale=1">
          <title>Mikhmon · ${esc(site.name)}</title>
          <link rel="stylesheet" href="/afro.css">
          <style>
            .topbar{display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap;margin-bottom:10px}
            .navstrip{display:flex;gap:6px;overflow-x:auto;padding-bottom:6px;margin-bottom:8px}
            table{width:100%;border-collapse:collapse;font-size:13px}
            th,td{padding:8px 6px;border-bottom:1px solid #e6efea;text-align:left;word-break:break-word}
            th{color:#6b8077;font-size:11px;text-transform:uppercase}
            .statgrid{display:grid;grid-template-columns:repeat(2,1fr);gap:8px;margin:10px 0}
            .statbox{background:#fff;border:1px solid #dfe9e4;border-radius:14px;padding:12px}
            .statbox b{display:block;font-size:22px;color:#0B6E4F}
            .voucher-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(175px,1fr));gap:10px}
            .voucher{border:1.5px dashed #0B6E4F;border-radius:12px;padding:10px;background:#fff;page-break-inside:avoid}
            .voucher .vh{display:flex;justify-content:space-between;font-size:11px;font-weight:700;color:#0B6E4F;border-bottom:1px solid #e6efea;padding-bottom:4px;margin-bottom:6px}
            .voucher .code{font-family:monospace;font-size:18px;font-weight:800;letter-spacing:1px;text-align:center;padding:6px;background:#f4f8f6;border-radius:8px}
            .btn-sm{padding:6px 10px;font-size:12px;border-radius:10px;width:auto;display:inline-block;margin:0}
            @media print { .no-print{display:none!important} body{background:#fff;padding:4px} }
          </style>
        </head>
        <body>
          <div class="no-print">
            <div class="topbar">
              <div>
                <a href="/" style="font-size:12px;text-decoration:none;font-weight:700">← Accueil 127.0.0.1</a>
                <h2 style="margin:2px 0;font-size:20px">${esc(identity)} <small style="display:inline">(${esc(site.hotspotName)})</small></h2>
              </div>
              $statusBadge
            </div>

            <form method="get" action="/mikhmon" style="margin-bottom:8px">
              <input type="hidden" name="tab" value="${esc(tab)}">
              <select name="session" onchange="this.form.submit()">$siteOptions</select>
            </form>

            <div class="navstrip">$navHtml</div>
          </div>

          $bannerHtml
          $bodyHtml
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
          <div class="statbox"><small>Actifs Hotspot</small><b>$activeCount</b></div>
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
          <form method="post" action="/mikhmon?session=$encId&tab=users">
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
                    <form method="post" action="/mikhmon?session=$encId&tab=users" style="margin:0">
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
            <a class="b btn-sm" href="/mikhmon?session=$encId&tab=print">Imprimer la planche</a>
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
          <form method="post" action="/mikhmon?session=$encId&tab=users">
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
          <form method="post" action="/mikhmon?session=$encId&tab=print">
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
                    <form method="post" action="/mikhmon?session=$encId&tab=active" style="margin:0">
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
                    <form method="post" action="/mikhmon?session=$encId&tab=ppp" style="margin:0">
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
            "<tr><td colspan='4'>Aucun compte PPP configuré.</td></tr>"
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
                    <form method="post" action="/mikhmon?session=$encId&tab=ppp" style="margin:0">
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
              <a class="b btn-sm" style="background:#556b62" href="/mikhmon?session=$encId&tab=generate">Nouveau lot</a>
              <button type="button" class="btn-sm" onclick="window.print()">Imprimer PDF / Thermique</button>
            </div>
          </div>
        </div>
        <div class="voucher-grid">$cards</div>
        """.trimIndent()
    }

    private fun buildOfflineBody(site: MikhmonSite, tab: String, cache: GeneratedBatchCache?): String {
        val encId = urlEnc(site.id)
        if (tab == "print" && cache != null) {
            return buildPrintBody(site, cache.vouchers, cache.priceLabel, fromBatch = true)
        }
        if (tab == "generate") {
            return buildGenerateBody(site, listOf("default"))
        }
        return """
        <div class="r">
          <h3 style="margin-top:0">Routeur MikroTik non joignable</h3>
          <p>Le serveur web local <b>127.0.0.1</b> est actif, mais la connexion API RouterOS vers <code>${esc(site.ip)}:${site.port}</code> (utilisateur <code>${esc(site.user)}</code>) a échoué.</p>
          <ul style="padding-left:18px;margin:8px 0">
            <li>Vérifiez que le téléphone est connecté au Wi-Fi du routeur MikroTik.</li>
            <li>Dans Winbox/WebFig, activez <b>IP → Services → api (port ${site.port})</b>.</li>
            <li>Vérifiez les identifiants du site dans l'écran d'accueil AfroWebServ.</li>
          </ul>
          <a class="b" href="/mikhmon?session=$encId&tab=${urlEnc(tab)}">Réessayer la connexion</a>
          <a class="b" style="background:#c98900" href="/mikhmon?session=$encId&tab=generate">Générer des tickets hors ligne (aperçu)</a>
        </div>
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
