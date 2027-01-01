package com.aesoltec.afrowebserv.data.server

import android.content.Context
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.HotspotUser
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import com.aesoltec.afrowebserv.data.server.MikhmonFallbackRenderer.THEMES
import com.aesoltec.afrowebserv.data.server.MikhmonFallbackRenderer.slugify
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.security.SecureRandom
import java.util.Locale
import java.util.concurrent.ConcurrentHashMap

/**
 * Request router and RouterOS action controller for the embedded Kotlin HTTP fallback server.
 */
internal class MikhmonFallbackRouter(
    private val prefsName: String,
    private val httpServer: EmbeddedHttpServer,
    private val statusProvider: () -> LocalServerStatus
) {
    private val lastGeneratedBatches = ConcurrentHashMap<String, GeneratedBatchCache>()

    suspend fun routeRequest(
        req: HttpRequest,
        context: Context,
        sessionLanToken: String
    ): HttpResponse {
        val cleanPath = req.path.trim()
        val lowerPath = cleanPath.lowercase(Locale.ROOT)
        val repo = MikhmonRepository(context)
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
        val sites = repo.getSites()

        val isPublicAsset = lowerPath == "/afro.css" || lowerPath == "/logo.png" || lowerPath == "/favicon.ico"
        if (!isPublicAsset && !httpServer.hasValidLanAuth(req, sessionLanToken)) {
            return httpServer.htmlResponse(
                MikhmonFallbackRenderer.renderLanProtectedHtml(),
                statusCode = 401,
                statusText = "Unauthorized"
            )
        }

        if (!lowerPath.endsWith(".php") && cleanPath != "/") {
            httpServer.serveHtdocsStatic(context, cleanPath)?.let {
                return httpServer.attachLanCookieIfQueryAuth(req, it, sessionLanToken)
            }
            httpServer.serveBundledAsset(context, cleanPath)?.let {
                return httpServer.attachLanCookieIfQueryAuth(req, it, sessionLanToken)
            }
        }

        if (lowerPath == "/routers.php" || lowerPath == "/api/routers") {
            return httpServer.attachLanCookieIfQueryAuth(req, buildRoutersJsonResponse(sites), sessionLanToken)
        }

        req.queryParams["theme"]?.let { chosen ->
            if (THEMES.any { it.id == chosen }) prefs.edit().putString("mikhmon_theme", chosen).apply()
        }
        req.queryParams["lang"]?.let { chosen ->
            if (chosen == "fr" || chosen == "en") prefs.edit().putString("mikhmon_lang", chosen).apply()
        }
        val activeTheme = THEMES.firstOrNull { it.id == prefs.getString("mikhmon_theme", "dark") } ?: THEMES.first()
        val activeLang = prefs.getString("mikhmon_lang", "fr") ?: "fr"

        if (lowerPath == "/") {
            return httpServer.htmlResponse(
                MikhmonFallbackRenderer.renderHubHtml(statusProvider(), sites, scanHtdocsFolders(context))
            )
        }

        val isMikhmonInstanceRoot = lowerPath == "/admin.php" ||
            lowerPath == "/index.php" ||
            lowerPath.endsWith("/admin.php") ||
            lowerPath.endsWith("/index.php") ||
            isKnownInstanceFolderPath(cleanPath, sites, context)

        if (isMikhmonInstanceRoot && req.queryParams["view"] != "app" && req.queryParams["session"].isNullOrBlank()) {
            return handleAdminSessions(req, context, repo, extractInstanceLabel(cleanPath), activeTheme, activeLang)
        }

        if (lowerPath == "/afro.php" || lowerPath.endsWith("/ppp/pppsecrets.php") || lowerPath.endsWith("/ppp/pppactive.php")) {
            val site = resolveSite(req, sites, repo.getSelectedSiteId())
            return handleMikhmonAppRoute(
                req.copy(queryParams = req.queryParams + ("tab" to (req.queryParams["tab"] ?: "ppp"))),
                site, sites, activeTheme, activeLang
            )
        }

        val mappedTab = mapClassicMikhmonTab(lowerPath)
        if (mappedTab != null) {
            val site = resolveSite(req, sites, repo.getSelectedSiteId())
            return handleMikhmonAppRoute(
                req.copy(queryParams = req.queryParams + ("tab" to (req.queryParams["tab"] ?: mappedTab))),
                site, sites, activeTheme, activeLang
            )
        }

        if (lowerPath.startsWith("/mikhmon") || lowerPath == "/afrobox.php" || lowerPath == "/hotspot.php") {
            if (req.queryParams["session"].isNullOrBlank() && req.queryParams["view"] != "app") {
                return handleAdminSessions(req, context, repo, "MIKHMON-AIO", activeTheme, activeLang)
            }
            val site = resolveSite(req, sites, repo.getSelectedSiteId())
            return handleMikhmonAppRoute(req, site, sites, activeTheme, activeLang)
        }

        if (lowerPath.endsWith(".php")) {
            val htdocsFile = File(File(context.filesDir, "htdocs"), cleanPath.trimStart('/'))
            val instanceLabel = extractInstanceLabel(cleanPath)
            if (!req.queryParams["session"].isNullOrBlank()) {
                val site = resolveSite(req, sites, repo.getSelectedSiteId())
                return handleMikhmonAppRoute(req, site, sites, activeTheme, activeLang)
            }
            if (htdocsFile.exists() && htdocsFile.isFile) {
                return httpServer.htmlResponse(
                    MikhmonFallbackRenderer.renderPhpNoticeHtml(cleanPath, instanceLabel, activeTheme)
                )
            }
            return handleAdminSessions(req, context, repo, instanceLabel, activeTheme, activeLang)
        }

        val trimmedSegment = cleanPath.trim('/')
        if (trimmedSegment.isNotEmpty()) {
            httpServer.serveHtdocsStatic(context, "/$trimmedSegment/index.html")?.let { return it }
            val dir = File(File(context.filesDir, "htdocs"), trimmedSegment)
            if (dir.exists() && dir.isDirectory) {
                return httpServer.htmlResponse(
                    MikhmonFallbackRenderer.renderDirectoryListingHtml(trimmedSegment, dir, activeTheme)
                )
            }
        }

        return httpServer.htmlResponse(
            MikhmonFallbackRenderer.renderNotFoundHtml(cleanPath),
            statusCode = 404,
            statusText = "Not Found"
        )
    }

    private fun buildRoutersJsonResponse(sites: List<MikhmonSite>): HttpResponse {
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
        return httpServer.jsonResponse(arr.toString())
    }

    private fun mapClassicMikhmonTab(lowerPath: String): String? = when {
        lowerPath.endsWith("/hotspot/users.php") || lowerPath.endsWith("/hotspot/userbyprofile.php") -> "users"
        lowerPath.endsWith("/hotspot/generateuser.php") || lowerPath.endsWith("/hotspot/quickuser.php") -> "generate"
        lowerPath.endsWith("/hotspot/hotspotactive.php") -> "active"
        lowerPath.endsWith("/dhcp/dhcpleases.php") -> "dhcp"
        lowerPath.endsWith("/hotspot/quickprint.php") || lowerPath.endsWith("/hotspot/listquickprint.php") -> "print"
        lowerPath.endsWith("/dashboard/home.php") -> "dashboard"
        else -> null
    }

    private fun isKnownInstanceFolderPath(cleanPath: String, sites: List<MikhmonSite>, context: Context): Boolean {
        val seg = cleanPath.trim('/').substringBefore('/')
        if (seg.isBlank()) return false
        val lower = seg.lowercase(Locale.ROOT)
        if (lower in setOf("mikhmon-aio", "mikhmon-v3", "mikhmon-v7112", "mikhmon-v7135", "mikhmon_v7135")) {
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

    private fun handleAdminSessions(
        req: HttpRequest,
        context: Context,
        repo: MikhmonRepository,
        instanceLabel: String,
        theme: MikhmonThemePalette,
        lang: String
    ): HttpResponse {
        val prefs = context.getSharedPreferences(prefsName, Context.MODE_PRIVATE)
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
                    if (newPass.isNotEmpty()) prefs.edit().putString("mikhmon_admin_pass", newPass).apply()
                    msg = if (lang == "en") "Admin settings saved." else "Paramètres administrateur enregistrés."
                }
                "save_session" -> {
                    val id = req.bodyParams["id"].orEmpty().ifBlank { "session_${System.currentTimeMillis()}" }
                    val name = req.bodyParams["name"].orEmpty().trim().ifEmpty { "Nouveau Routeur" }
                    val existing = repo.getSites().firstOrNull { it.id == id }
                    val passRaw = req.bodyParams["pass"].orEmpty()
                    val finalPass = if (passRaw.isEmpty() && existing != null) existing.pass else passRaw
                    repo.addOrUpdateSite(
                        MikhmonSite(
                            id = id,
                            name = name,
                            ip = req.bodyParams["ip"].orEmpty().trim(),
                            port = req.bodyParams["port"]?.toIntOrNull() ?: 8728,
                            user = req.bodyParams["user"].orEmpty().trim().ifEmpty { "admin" },
                            pass = finalPass,
                            hotspotName = req.bodyParams["hotspot"].orEmpty().trim().ifEmpty { name },
                            dnsName = req.bodyParams["dns"].orEmpty().trim().ifEmpty { "wifi.zone" },
                            currency = req.bodyParams["currency"].orEmpty().trim().ifEmpty { "FCFA" }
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
        val editTarget = editingId?.let { id -> sites.firstOrNull { it.id == id } }
        return httpServer.htmlResponse(
            MikhmonFallbackRenderer.renderAdminSessionsHtml(
                sites = sites,
                adminUser = adminUser,
                instanceLabel = instanceLabel,
                theme = theme,
                lang = lang,
                msg = msg,
                isErr = isErr,
                editTarget = editTarget,
                showAddForm = showAddForm
            )
        )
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
            val outcome = executeAppPostAction(req, site)
            tab = outcome.tab ?: tab
            bannerMessage = outcome.message
            bannerIsError = outcome.isError
        }

        val client = RouterOsApiClient.forSite(site, timeoutMs = 3500)
        val connected = client.connectAndLogin(site.user, site.pass)
        val html = try {
            if (!connected) {
                MikhmonFallbackRenderer.renderMikhmonPage(
                    site, allSites, instanceLabel, tab, theme, lang,
                    isConnected = false, bannerMessage = bannerMessage, bannerIsError = bannerIsError,
                    bodyHtml = MikhmonFallbackTabBodies.buildOfflineBody(site, instanceLabel, tab, lastGeneratedBatches[site.id])
                )
            } else {
                val res = client.getSystemResource()
                val profiles = client.getHotspotProfileNames().ifEmpty { listOf("default") }
                val body = when (tab) {
                    "users" -> MikhmonFallbackTabBodies.buildUsersBody(site, client.getHotspotUsers(), profiles)
                    "generate" -> MikhmonFallbackTabBodies.buildGenerateBody(site, profiles)
                    "active" -> MikhmonFallbackTabBodies.buildActiveBody(site, client.getActiveUsers())
                    "dhcp" -> MikhmonFallbackTabBodies.buildDhcpBody(client.getDhcpLeases())
                    "ppp" -> MikhmonFallbackTabBodies.buildPppBody(site, client.getPppSecrets(), client.getPppActive())
                    "print" -> {
                        val cache = lastGeneratedBatches[site.id]
                        val users = cache?.vouchers ?: client.getHotspotUsers().take(36)
                        val price = cache?.priceLabel ?: "200 ${site.currency}"
                        MikhmonFallbackTabBodies.buildPrintBody(site, users, price, fromBatch = cache != null)
                    }
                    else -> MikhmonFallbackTabBodies.buildDashboardBody(
                        site, res, client.getHotspotServers(),
                        client.getHotspotUsers().size, client.getActiveUsers().size,
                        client.getDhcpLeases().size, client.getPppActive().size, profiles
                    )
                }
                MikhmonFallbackRenderer.renderMikhmonPage(
                    site, allSites, instanceLabel, tab, theme, lang,
                    isConnected = true, bannerMessage = bannerMessage, bannerIsError = bannerIsError,
                    bodyHtml = body, identity = res.identity, latencyMs = client.lastConnectLatencyMs
                )
            }
        } finally {
            client.close()
        }

        return httpServer.htmlResponse(html)
    }

    private data class PostOutcome(val tab: String?, val message: String?, val isError: Boolean)

    private suspend fun executeAppPostAction(req: HttpRequest, site: MikhmonSite): PostOutcome {
        val action = req.bodyParams["action"].orEmpty()
        val client = RouterOsApiClient.forSite(site, timeoutMs = 4000)
        return when (action) {
            "add_user" -> {
                val uName = req.bodyParams["name"].orEmpty().trim()
                val uPass = req.bodyParams["password"].orEmpty().trim().ifEmpty { uName }
                val profile = req.bodyParams["profile"].orEmpty().trim().ifEmpty { "default" }
                val limit = req.bodyParams["limit"].orEmpty().trim()
                val comment = req.bodyParams["comment"].orEmpty().trim().ifEmpty { "Mikhmon-Local" }
                when {
                    uName.isEmpty() -> PostOutcome("users", "Veuillez saisir un nom d'utilisateur.", true)
                    client.connectAndLogin(site.user, site.pass) -> {
                        val ok = client.addHotspotUser(uName, uPass, profile, limit, comment).also { client.close() }
                        PostOutcome("users", if (ok) "Utilisateur '$uName' ajouté sur ${site.name}." else "Échec de création sur RouterOS.", !ok)
                    }
                    else -> PostOutcome("users", "Routeur ${site.ip}:${site.port} inaccessible.", true)
                }
            }
            "generate_batch" -> {
                val prefix = req.bodyParams["prefix"].orEmpty().trim().ifEmpty { "wf" }
                val count = (req.bodyParams["count"]?.toIntOrNull() ?: 6).coerceIn(1, 100)
                val profile = req.bodyParams["profile"].orEmpty().trim().ifEmpty { "default" }
                val limit = req.bodyParams["limit"].orEmpty().trim().ifEmpty { "24h" }
                val priceLabel = req.bodyParams["price"].orEmpty().trim().ifEmpty { "200 ${site.currency}" }
                val rnd = SecureRandom()
                val generated = (1..count).map { idx ->
                    HotspotUser(id = "batch_$idx", name = "$prefix${1000 + rnd.nextInt(9000)}", profile = profile, uptimeLimit = limit, comment = "Mikhmon-Web")
                }
                lastGeneratedBatches[site.id] = GeneratedBatchCache(priceLabel = priceLabel, vouchers = generated)
                if (req.bodyParams["push"] == "1") {
                    if (client.connectAndLogin(site.user, site.pass)) {
                        var pushed = 0
                        for (u in generated) if (client.addHotspotUser(u.name, u.name, u.profile, u.uptimeLimit, u.comment)) pushed++
                        client.close()
                        PostOutcome("print", "$pushed / $count ticket(s) créés sur ${site.ip} et prêts à imprimer.", pushed == 0)
                    } else {
                        PostOutcome("print", "Routeur hors ligne : ${generated.size} ticket(s) générés pour aperçu local.", true)
                    }
                } else {
                    PostOutcome("print", "${generated.size} ticket(s) générés pour impression.", false)
                }
            }
            "delete_user" -> runSimpleRouterAction(client, site, "users", "Ticket supprimé du routeur.", "Suppression refusée par RouterOS.") {
                req.bodyParams["id"].orEmpty().let { id -> id.isNotEmpty() && it.removeHotspotUser(id) }
            }
            "kick_active" -> runSimpleRouterAction(client, site, "active", "Session Hotspot déconnectée.", "Impossible de déconnecter la session.") {
                req.bodyParams["id"].orEmpty().let { id -> id.isNotEmpty() && it.removeActiveUser(id) }
            }
            "ppp_toggle" -> {
                val disable = req.bodyParams["disable"] == "1"
                val okMsg = if (disable) "Client PPPoE suspendu." else "Client PPPoE réactivé."
                runSimpleRouterAction(client, site, "ppp", okMsg, "Action PPP refusée.") {
                    req.bodyParams["id"].orEmpty().let { id -> id.isNotEmpty() && it.setPppSecretDisabled(id, disable) }
                }
            }
            "ppp_kick" -> runSimpleRouterAction(client, site, "ppp", "Session PPPoE coupée.", "Impossible de couper la session PPPoE.") {
                req.bodyParams["id"].orEmpty().let { id -> id.isNotEmpty() && it.removePppActive(id) }
            }
            else -> PostOutcome(null, null, false)
        }
    }

    private suspend fun runSimpleRouterAction(
        client: RouterOsApiClient,
        site: MikhmonSite,
        tab: String,
        okMsg: String,
        failMsg: String,
        block: suspend (RouterOsApiClient) -> Boolean
    ): PostOutcome {
        return if (client.connectAndLogin(site.user, site.pass)) {
            val ok = block(client)
            client.close()
            PostOutcome(tab, if (ok) okMsg else failMsg, !ok)
        } else {
            PostOutcome(tab, "Routeur ${site.ip}:${site.port} inaccessible.", true)
        }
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
}
