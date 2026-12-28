package com.example

import android.app.Activity
import android.app.Application
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.print.PrintAttributes
import android.print.PrintManager
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import android.util.Log
import com.example.ai.AiInsightState
import com.example.ai.NetworkAiAssistant
import com.example.data.AntennaEntity
import com.example.data.AppSettings
import com.example.data.BackupCrypto
import com.example.data.ImportResult
import com.example.data.PortalConfig
import com.example.data.RouterEntity
import com.example.data.RouterJsonCodec
import com.example.network.AuditCheck
import com.example.network.DhcpLease
import com.example.network.HotspotActive
import com.example.network.HotspotUser
import com.example.network.MikroTikSetupEngine
import com.example.network.NetworkScanner
import com.example.network.PppActiveSession
import com.example.network.PppProfile
import com.example.network.PppSecret
import com.example.network.PppoeServer
import com.example.network.RouterDiagnostic
import com.example.network.RouterOsApiClient
import com.example.network.RouterOsFtpUploader
import com.example.network.ScannedHost
import com.example.network.SetupConfig
import com.example.portal.HotspotPortalGenerator
import com.example.server.ServerState
import com.example.server.SiteArchiveManager
import com.example.server.SiteInstanceStatus
import com.example.server.WebServerService
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.InetSocketAddress
import java.net.Socket

data class RouterManagerState(
    val selectedRouter: RouterEntity? = null,
    val isConnecting: Boolean = false,
    val isConnected: Boolean = false,
    val error: String? = null,
    val diagnostic: RouterDiagnostic? = null,
    val hotspotUsers: List<HotspotUser> = emptyList(),
    val hotspotActive: List<HotspotActive> = emptyList(),
    val hotspotProfiles: List<String> = listOf("default"),
    val pppSecrets: List<PppSecret> = emptyList(),
    val pppActiveSessions: List<PppActiveSession> = emptyList(),
    val pppProfiles: List<PppProfile> = emptyList(),
    val pppoeServers: List<PppoeServer> = emptyList(),
    val dhcpLeases: List<DhcpLease> = emptyList(),
    val auditChecks: List<AuditCheck> = emptyList(),
    val consoleOutput: String = "",
    val hasPppAutoExpire: Boolean = false,
)

data class PingState(
    val target: String = "192.168.0.1",
    val count: Int = 4,
    val isRunning: Boolean = false,
    val samples: List<com.example.network.PingSample> = emptyList(),
)

data class ScanState(
    val isScanning: Boolean = false,
    val progressDone: Int = 0,
    val progressTotal: Int = 0,
    val statusText: String = "Prêt à analyser le réseau",
    val hosts: List<ScannedHost> = emptyList(),
    val startIp: String = "${NetworkScanner.detectLocalSubnetPrefix()}.1",
    val endIp: String = "${NetworkScanner.detectLocalSubnetPrefix()}.254",
    val ping: PingState = PingState(target = "${NetworkScanner.detectLocalSubnetPrefix()}.1"),
)

data class WizardState(
    val config: SetupConfig = SetupConfig(),
    val isBusy: Boolean = false,
    val statusLog: String = "",
    val diagnostic: RouterDiagnostic? = null,
    val verifyChecks: List<AuditCheck> = emptyList(),
)

data class LocalSiteInfo(
    val folderName: String,
    val fileCount: Int,
    val files: List<String>,
    val isMikhmon: Boolean = false,
    val hasDefaultMikhmonPassword: Boolean = false,
    val isValid: Boolean = true,
    val diagnostic: String = "",
    val totalSizeBytes: Long = 0L,
    val rootLabel: String = "www",
    val absolutePath: String = "",
    val hasConfigPhp: Boolean = false,
    val hasVoucherPrint: Boolean = false,
    val mikhmonSessions: List<String> = emptyList(),
)

class MainViewModel(application: Application) : AndroidViewModel(application) {
    private val app = application as AfroWebServApp
    private val repo = app.repository
    private var apiClient: RouterOsApiClient? = null
    private var scanJob: Job? = null
    private var activePrintWebView: WebView? = null

    val settings: StateFlow<AppSettings> = repo.settings.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        AppSettings(),
    )
    val routers: StateFlow<List<RouterEntity>> = repo.routers.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )
    val antennas: StateFlow<List<AntennaEntity>> = repo.antennas.stateIn(
        viewModelScope,
        SharingStarted.WhileSubscribed(5000),
        emptyList(),
    )
    val serverState: StateFlow<ServerState> = app.webServer.state
    val phpRuntimeState: StateFlow<com.example.server.PhpRuntimeState> = app.phpRuntime.state

    private val _routerMgr = MutableStateFlow(RouterManagerState())
    val routerMgr: StateFlow<RouterManagerState> = _routerMgr.asStateFlow()

    private val _scanState = MutableStateFlow(ScanState())
    val scanState: StateFlow<ScanState> = _scanState.asStateFlow()

    private val _wizardState = MutableStateFlow(WizardState())
    val wizardState: StateFlow<WizardState> = _wizardState.asStateFlow()

    private val _browserUrl = MutableStateFlow("http://127.0.0.1:8080")
    val browserUrl: StateFlow<String> = _browserUrl.asStateFlow()

    private val _sites = MutableStateFlow<List<LocalSiteInfo>>(emptyList())
    val sites: StateFlow<List<LocalSiteInfo>> = _sites.asStateFlow()

    private val _prefillRouter = MutableStateFlow<RouterEntity?>(null)
    val prefillRouter: StateFlow<RouterEntity?> = _prefillRouter.asStateFlow()

    private val aiAssistant by lazy { NetworkAiAssistant() }

    private val _aiInsight = MutableStateFlow<AiInsightState>(AiInsightState.Idle)
    val aiInsight: StateFlow<AiInsightState> = _aiInsight.asStateFlow()

    private val _messages = MutableSharedFlow<String>(extraBufferCapacity = 8)
    val messages = _messages.asSharedFlow()

    init {
        refreshLocalSites()
    }

    fun notify(msg: String) {
        _messages.tryEmit(msg)
    }

    // --- HTTP Server ---
    fun toggleServer() {
        val current = serverState.value
        val cfg = settings.value
        if (current.status == com.example.server.ServerStatus.RUNNING ||
            current.status == com.example.server.ServerStatus.STARTING
        ) {
            WebServerService.stop(app)
        } else {
            WebServerService.start(app, cfg.serverPort, cfg.bindLan, cfg.activeSiteFolder)
        }
    }

    fun updateServerSettings(port: Int, bindLan: Boolean) {
        viewModelScope.launch {
            repo.preferences.updateServerConfig(port, bindLan)
            if (serverState.value.status == com.example.server.ServerStatus.RUNNING) {
                WebServerService.start(app, port, bindLan, settings.value.activeSiteFolder)
            }
            notify("Configuration serveur enregistrée (port $port)")
        }
    }

    private fun resolveSiteRoot(rootLabel: String): File =
        if (rootLabel == "htdocs") app.legacyMikhmonRoot else app.webSitesRoot

    fun activateSite(folder: String, rootLabel: String = "www") {
        viewModelScope.launch {
            repo.preferences.updateActiveSite(folder)
            app.webServer.switchActiveSite(folder)
            if (serverState.value.status != com.example.server.ServerStatus.RUNNING) {
                WebServerService.start(app, settings.value.serverPort, settings.value.bindLan, folder)
            }
            notify("Instance active : $folder ($rootLabel)")
        }
    }

    fun openSite(site: LocalSiteInfo, onOpenUrl: (String) -> Unit) {
        viewModelScope.launch {
            val rootDir = resolveSiteRoot(site.rootLabel)
            if (site.isMikhmon) {
                val res = app.phpRuntime.ensureRunningForRoot(
                    rootDir = rootDir,
                    rootLabel = site.rootLabel,
                    preferredPort = (settings.value.serverPort + 10).coerceIn(1024, 65400),
                )
                res.onSuccess { phpPort ->
                    val entry = if (File(File(rootDir, site.folderName), "admin.php").isFile) "admin.php" else ""
                    val url = "http://127.0.0.1:$phpPort/${site.folderName}/$entry"
                    notify("Mikhmon ouvert via PHP 7.4 (127.0.0.1:$phpPort)")
                    onOpenUrl(url)
                }.onFailure { err ->
                    notify("PHP indisponible : ${err.localizedMessage ?: "erreur runtime"} — ouverture en mode diagnostic HTTP 501.")
                    activateSite(site.folderName, site.rootLabel)
                    val pathPrefix = if (site.rootLabel == "htdocs") "htdocs/${site.folderName}" else site.folderName
                    onOpenUrl("http://127.0.0.1:${settings.value.serverPort}/sites/$pathPrefix/")
                }
            } else {
                activateSite(site.folderName, site.rootLabel)
                val pathPrefix = if (site.rootLabel == "htdocs") "htdocs/${site.folderName}" else site.folderName
                onOpenUrl("http://127.0.0.1:${settings.value.serverPort}/sites/$pathPrefix/")
            }
        }
    }

    fun clearServerLogs() = app.webServer.clearLogs()

    fun refreshLocalSites() {
        viewModelScope.launch(Dispatchers.IO) {
            val roots = linkedMapOf(
                "htdocs" to app.legacyMikhmonRoot,
                "www" to app.webSitesRoot,
            )
            val statuses: List<SiteInstanceStatus> = SiteArchiveManager.listInstancesAcrossRoots(roots)
            _sites.value = statuses.map { st ->
                LocalSiteInfo(
                    folderName = st.folderName,
                    fileCount = st.fileCount,
                    files = st.topFiles,
                    isMikhmon = st.isMikhmon,
                    hasDefaultMikhmonPassword = st.hasDefaultMikhmonPassword,
                    isValid = st.isValid,
                    diagnostic = st.diagnostic,
                    totalSizeBytes = st.totalSizeBytes,
                    rootLabel = st.rootLabel,
                    absolutePath = st.absolutePath,
                    hasConfigPhp = st.hasConfigPhp,
                    hasVoucherPrint = st.hasVoucherPrint,
                    mikhmonSessions = st.mikhmonSessions,
                )
            }
            app.webServer.refreshDirectoryInfo()
            app.phpRuntime.refreshProbe()
        }
    }

    fun importSiteZipFromUri(context: Context, uri: Uri, fallbackName: String = "site-importe") {
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    val workDir = File(app.filesDir, "travail_import")
                    SiteArchiveManager.importZipSite(input, app.webSitesRoot, workDir, fallbackName)
                } ?: throw IllegalStateException("Impossible d’ouvrir le fichier ZIP sélectionné.")
            }
            withContext(Dispatchers.Main) {
                result.onSuccess { res ->
                    refreshLocalSites()
                    notify("Import réussi : ${res.importedNames.joinToString(", ")} (${res.fileCount} fichiers)")
                }.onFailure { err ->
                    notify("Échec import ZIP : ${err.localizedMessage ?: "archive invalide"}")
                }
            }
        }
    }

    fun exportSiteZipToUri(context: Context, folderName: String, uri: Uri, rootLabel: String = "www") {
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                val target = File(resolveSiteRoot(rootLabel), folderName)
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    SiteArchiveManager.exportFolderToZip(target, out, wrapInRootName = true)
                } ?: throw IllegalStateException("Impossible d’écrire dans le fichier choisi.")
            }
            withContext(Dispatchers.Main) {
                result.onSuccess { count ->
                    notify("Sauvegarde ZIP de '$folderName' enregistrée ($count fichiers)")
                }.onFailure { err ->
                    notify("Échec sauvegarde ZIP : ${err.localizedMessage ?: "erreur d’écriture"}")
                }
            }
        }
    }

    fun exportAllSitesBackupToUri(context: Context, uri: Uri, configsOnly: Boolean = false) {
        viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching {
                val roots = linkedMapOf(
                    "htdocs" to app.legacyMikhmonRoot,
                    "www" to app.webSitesRoot,
                )
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    SiteArchiveManager.exportBackupZipAcrossRoots(roots, out, configsOnly)
                } ?: throw IllegalStateException("Impossible d’écrire dans le fichier choisi.")
            }
            withContext(Dispatchers.Main) {
                result.onSuccess { count ->
                    notify("Sauvegarde enregistrée ($count fichiers). Gardez-la en lieu sûr.")
                }.onFailure { err ->
                    notify("Échec sauvegarde : ${err.localizedMessage ?: "erreur d’écriture"}")
                }
            }
        }
    }

    fun renameLocalSite(oldName: String, newName: String, rootLabel: String = "www") {
        viewModelScope.launch(Dispatchers.IO) {
            val root = resolveSiteRoot(rootLabel)
            val res = SiteArchiveManager.renameSite(root, oldName, newName)
            withContext(Dispatchers.Main) {
                res.onSuccess { clean ->
                    if (settings.value.activeSiteFolder == oldName) {
                        repo.preferences.updateActiveSite(clean)
                        app.webServer.switchActiveSite(clean)
                    }
                    refreshLocalSites()
                    notify("Dossier renommé en '$clean'")
                }.onFailure { err ->
                    notify(err.localizedMessage ?: "Renommage refusé")
                }
            }
        }
    }

    fun deleteLocalSite(folderName: String, rootLabel: String = "www") {
        viewModelScope.launch(Dispatchers.IO) {
            val root = resolveSiteRoot(rootLabel)
            val res = SiteArchiveManager.deleteSite(root, folderName)
            withContext(Dispatchers.Main) {
                res.onSuccess {
                    refreshLocalSites()
                    notify("Dossier '$folderName' ($rootLabel) supprimé")
                }.onFailure { err ->
                    notify(err.localizedMessage ?: "Suppression impossible")
                }
            }
        }
    }

    fun listEditableFiles(folder: String, rootLabel: String = "www"): List<String> =
        SiteArchiveManager.listEditableFiles(File(resolveSiteRoot(rootLabel), folder))

    fun createLocalSite(name: String) {
        val clean = SiteArchiveManager.sanitizeFolderName(name)
        if (name.trim().isEmpty()) {
            notify("Nom de dossier invalide")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val dir = File(app.webSitesRoot, clean)
            dir.mkdirs()
            val idx = File(dir, "index.html")
            if (!idx.exists()) {
                idx.writeText(
                    """<!DOCTYPE html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1"><title>$clean</title></head><body style="font-family:sans-serif;padding:24px;"><h1>$clean</h1><p>Site créé avec AfroWebServ.</p></body></html>""",
                    Charsets.UTF_8,
                )
            }
            refreshLocalSites()
            notify("Site '$clean' créé")
        }
    }

    fun readSiteFile(folder: String, filename: String, rootLabel: String = "www"): String = runCatching {
        val base = File(resolveSiteRoot(rootLabel), folder).canonicalFile
        val target = File(base, filename).canonicalFile
        if (!target.path.startsWith(base.path + File.separator)) return ""
        target.readText(Charsets.UTF_8)
    }.getOrDefault("")

    fun saveSiteFile(folder: String, filename: String, content: String, rootLabel: String = "www") {
        viewModelScope.launch(Dispatchers.IO) {
            val root = resolveSiteRoot(rootLabel)
            val base = File(root, folder).canonicalFile
            if (!base.isDirectory) {
                withContext(Dispatchers.Main) { notify("Dossier introuvable : $folder") }
                return@launch
            }
            val target = File(base, filename).canonicalFile
            if (!target.path.startsWith(base.path + File.separator)) {
                withContext(Dispatchers.Main) { notify("Chemin de fichier refusé") }
                return@launch
            }
            target.parentFile?.mkdirs()
            target.writeText(content, Charsets.UTF_8)
            refreshLocalSites()
            notify("Fichier $filename enregistré dans $folder ($rootLabel)")
        }
    }

    fun setDarkMode(dark: Boolean) {
        viewModelScope.launch { repo.preferences.updateDarkMode(dark) }
    }

    fun openInBrowser(url: String) {
        _browserUrl.value = if (url.startsWith("http://") || url.startsWith("https://")) url else "http://$url"
    }

    // --- Routers CRUD & Import/Export ---
    fun saveRouter(router: RouterEntity) {
        viewModelScope.launch {
            repo.saveRouter(router)
            _prefillRouter.value = null
            notify("Routeur '${router.sessionName}' enregistré")
        }
    }

    fun deleteRouter(id: Long) {
        viewModelScope.launch {
            repo.deleteRouter(id)
            notify("Routeur supprimé")
        }
    }

    fun stagePrefillRouter(router: RouterEntity?) {
        _prefillRouter.value = router
    }

    suspend fun buildExportJson(): String = RouterJsonCodec.exportRouters(repo.getAllRoutersOnce())

    suspend fun buildEncryptedBackupJson(password: String): String {
        val raw = RouterJsonCodec.exportRouters(repo.getAllRoutersOnce())
        return withContext(Dispatchers.Default) { BackupCrypto.encrypt(raw, password) }
    }

    fun importRoutersFromJson(rawJson: String, replaceExisting: Boolean, decryptPassword: String? = null) {
        viewModelScope.launch {
            val payload = if (BackupCrypto.isEncryptedBackup(rawJson)) {
                if (decryptPassword.isNullOrEmpty()) {
                    notify("Sauvegarde chiffrée : saisissez le mot de passe")
                    return@launch
                }
                runCatching { withContext(Dispatchers.Default) { BackupCrypto.decrypt(rawJson, decryptPassword) } }
                    .getOrElse {
                        notify("Mot de passe incorrect ou sauvegarde corrompue")
                        return@launch
                    }
            } else rawJson

            val res: ImportResult = RouterJsonCodec.importRoutersStrict(payload)
            if (res.valid.isEmpty()) {
                notify(res.rejectedReasons.firstOrNull() ?: "Aucun routeur compatible trouvé")
                return@launch
            }
            val count = repo.importRouters(res.valid, replaceExisting)
            val rejectedMsg = if (res.rejectedReasons.isNotEmpty()) " (${res.rejectedReasons.size} ignoré(s))" else ""
            notify("$count routeur(s) importé(s)$rejectedMsg")
        }
    }

    // --- RouterOS Manager (AfroBox) ---
    fun connectToRouter(router: RouterEntity) {
        viewModelScope.launch {
            apiClient?.disconnect()
            val client = RouterOsApiClient(router.host, router.apiPort)
            apiClient = client
            _routerMgr.value = RouterManagerState(selectedRouter = router, isConnecting = true)

            client.connectAndLogin(router.username, router.password)
                .onSuccess {
                    _routerMgr.update { it.copy(isConnecting = false, isConnected = true, error = null) }
                    refreshRouterData()
                }
                .onFailure { err ->
                    _routerMgr.update {
                        it.copy(
                            isConnecting = false,
                            isConnected = false,
                            error = "Connexion impossible : ${err.localizedMessage ?: "vérifiez IP, API (8728) et identifiants"}",
                        )
                    }
                }
        }
    }

    fun refreshRouterData() {
        val client = apiClient ?: return
        viewModelScope.launch {
            runCatching {
                val diag = client.fetchDiagnostic()
                val hsUsers = runCatching { client.fetchHotspotUsers() }.getOrDefault(emptyList())
                val hsActive = runCatching { client.fetchHotspotActive() }.getOrDefault(emptyList())
                val hsProfiles = runCatching { client.fetchHotspotProfiles() }.getOrDefault(listOf("default"))
                val pppSecrets = runCatching { client.fetchPppSecrets() }.getOrDefault(emptyList())
                val pppActive = runCatching { client.fetchPppActiveSessions() }.getOrDefault(emptyList())
                val pppProfiles = runCatching { client.fetchPppProfiles() }.getOrDefault(emptyList())
                val pppoeServers = runCatching { client.fetchPppoeServers() }.getOrDefault(emptyList())
                val dhcpLeases = runCatching { client.fetchDhcpLeases() }.getOrDefault(emptyList())
                val sched = runCatching { client.execute("/system/scheduler/print") }.getOrDefault(emptyList())
                val hasAutoExp = sched.any { it["name"] == "afro-ppp-expire" && it["disabled"] != "true" }
                val audit = client.runReadOnlyAudit()
                _routerMgr.update {
                    it.copy(
                        diagnostic = diag,
                        hotspotUsers = hsUsers,
                        hotspotActive = hsActive,
                        hotspotProfiles = hsProfiles.ifEmpty { listOf("default") },
                        pppSecrets = pppSecrets,
                        pppActiveSessions = pppActive,
                        pppProfiles = pppProfiles,
                        pppoeServers = pppoeServers,
                        dhcpLeases = dhcpLeases,
                        hasPppAutoExpire = hasAutoExp,
                        auditChecks = audit,
                        error = null,
                    )
                }
            }.onFailure { err ->
                _routerMgr.update { it.copy(error = err.localizedMessage) }
            }
        }
    }

    fun disconnectRouter() {
        apiClient?.disconnect()
        apiClient = null
        _routerMgr.value = RouterManagerState()
    }

    fun addHotspotUser(name: String, pass: String, profile: String, limitUptime: String, comment: String) {
        val client = apiClient ?: return
        viewModelScope.launch {
            runCatching {
                val params = linkedMapOf("name" to name, "password" to pass, "profile" to profile)
                if (limitUptime.isNotBlank()) params["limit-uptime"] = limitUptime
                if (comment.isNotBlank()) params["comment"] = comment
                client.execute("/ip/hotspot/user/add", params)
                notify("Utilisateur Hotspot '$name' créé")
                refreshRouterData()
            }.onFailure { notify("Erreur : ${it.localizedMessage}") }
        }
    }

    fun toggleHotspotUser(user: HotspotUser) {
        val client = apiClient ?: return
        viewModelScope.launch {
            runCatching {
                client.execute("/ip/hotspot/user/set", mapOf(".id" to user.id, "disabled" to if (user.disabled) "no" else "yes"))
                refreshRouterData()
            }.onFailure { notify("Erreur : ${it.localizedMessage}") }
        }
    }

    fun deleteHotspotUser(user: HotspotUser) {
        val client = apiClient ?: return
        viewModelScope.launch {
            runCatching {
                client.execute("/ip/hotspot/user/remove", mapOf(".id" to user.id))
                notify("Utilisateur '${user.name}' supprimé")
                refreshRouterData()
            }.onFailure { notify("Erreur : ${it.localizedMessage}") }
        }
    }

    fun kickHotspotActive(session: HotspotActive) {
        val client = apiClient ?: return
        viewModelScope.launch {
            runCatching {
                client.execute("/ip/hotspot/active/remove", mapOf(".id" to session.id))
                notify("Session '${session.user}' déconnectée")
                refreshRouterData()
            }.onFailure { notify("Erreur : ${it.localizedMessage}") }
        }
    }

    fun addPppSecret(
        name: String,
        password: String,
        profile: String,
        expireDate: String,
        phone: String,
        autoExpire: Boolean,
        note: String,
        quotaGb: Double = 0.0,
    ) {
        val client = apiClient ?: return
        viewModelScope.launch {
            runCatching {
                val commentParts = buildList {
                    if (expireDate.isNotBlank()) add("EXP:$expireDate")
                    if (phone.isNotBlank()) add("TEL:${phone.replace(" ", "")}")
                    if (quotaGb > 0.0) add("QUOTA:${if (quotaGb % 1.0 == 0.0) quotaGb.toInt().toString() else quotaGb.toString()}")
                    if (autoExpire && expireDate.isNotBlank()) add("AUTOEXP:1")
                    if (note.isNotBlank()) add(note)
                }
                client.execute(
                    "/ppp/secret/add",
                    mapOf(
                        "name" to name,
                        "password" to password,
                        "service" to "pppoe",
                        "profile" to profile,
                        "comment" to commentParts.joinToString(" | "),
                    )
                )
                if (autoExpire && expireDate.isNotBlank()) {
                    val is710 = _routerMgr.value.diagnostic?.isRouterOs710OrNewer ?: true
                    client.installPppAutoExpireScheduler(is710)
                }
                notify("Abonné PPP '$name' créé")
                refreshRouterData()
            }.onFailure { notify("Erreur : ${it.localizedMessage}") }
        }
    }

    fun renewPpp30Days(secret: PppSecret) {
        val client = apiClient ?: return
        viewModelScope.launch {
            runCatching {
                val fmt = java.text.SimpleDateFormat("yyyy-MM-dd", java.util.Locale.US)
                val baseMs = runCatching {
                    if (secret.expireDate.isNotBlank()) fmt.parse(secret.expireDate)?.time else null
                }.getOrNull() ?: System.currentTimeMillis()
                val newDate = fmt.format(java.util.Date(maxOf(baseMs, System.currentTimeMillis()) + 30L * 86_400_000L))
                val updatedComment = if (secret.comment.contains("EXP:")) {
                    secret.comment.replace(Regex("EXP:\\d{4}-\\d{2}-\\d{2}"), "EXP:$newDate")
                } else {
                    (secret.comment + " | EXP:$newDate").trim(' ', '|')
                }
                client.execute(
                    "/ppp/secret/set",
                    mapOf(".id" to secret.id, "disabled" to "no", "comment" to updatedComment)
                )
                notify("${secret.name} renouvelé jusqu'au $newDate")
                refreshRouterData()
            }.onFailure { notify("Erreur : ${it.localizedMessage}") }
        }
    }

    fun suspendPppSecret(secret: PppSecret, suspend: Boolean) {
        val client = apiClient ?: return
        viewModelScope.launch {
            runCatching {
                client.execute("/ppp/secret/set", mapOf(".id" to secret.id, "disabled" to if (suspend) "yes" else "no"))
                if (suspend) {
                    val active = runCatching { client.execute("/ppp/active/print", mapOf("?name" to secret.name)) }.getOrDefault(emptyList())
                    active.forEach { runCatching { client.execute("/ppp/active/remove", mapOf(".id" to it[".id"].orEmpty())) } }
                }
                notify(if (suspend) "${secret.name} suspendu et déconnecté" else "${secret.name} réactivé")
                refreshRouterData()
            }.onFailure { notify("Erreur : ${it.localizedMessage}") }
        }
    }

    fun suspendAllExpiredPpp() {
        val client = apiClient ?: return
        val expired = _routerMgr.value.pppSecrets.filter { it.isExpired && !it.disabled }
        if (expired.isEmpty()) {
            notify("Aucun abonné expiré actif")
            return
        }
        viewModelScope.launch {
            var count = 0
            for (s in expired) {
                runCatching {
                    client.execute("/ppp/secret/set", mapOf(".id" to s.id, "disabled" to "yes"))
                    val act = client.execute("/ppp/active/print", mapOf("?name" to s.name))
                    act.forEach { client.execute("/ppp/active/remove", mapOf(".id" to it[".id"].orEmpty())) }
                    count++
                }
            }
            notify("$count abonné(s) expiré(s) suspendu(s)")
            refreshRouterData()
        }
    }

    fun deletePppSecret(secret: PppSecret) {
        val client = apiClient ?: return
        viewModelScope.launch {
            runCatching {
                client.execute("/ppp/secret/remove", mapOf(".id" to secret.id))
                notify("Abonné '${secret.name}' supprimé")
                refreshRouterData()
            }.onFailure { notify("Erreur : ${it.localizedMessage}") }
        }
    }

    fun kickPppSession(session: PppActiveSession) {
        val client = apiClient ?: return
        viewModelScope.launch {
            runCatching {
                client.execute("/ppp/active/remove", mapOf(".id" to session.id))
                notify("Session PPP '${session.name}' déconnectée")
                refreshRouterData()
            }.onFailure { notify("Erreur : ${it.localizedMessage}") }
        }
    }

    fun updatePppQuota(secret: PppSecret, quotaGb: Double) {
        val client = apiClient ?: return
        viewModelScope.launch {
            runCatching {
                val cleaned = secret.comment
                    .replace(Regex("\\s*\\|?\\s*QUOTA:\\d+(?:\\.\\d+)?", RegexOption.IGNORE_CASE), "")
                    .trim(' ', '|')
                val newComment = if (quotaGb > 0.0) {
                    val qStr = if (quotaGb % 1.0 == 0.0) quotaGb.toInt().toString() else quotaGb.toString()
                    listOf(cleaned, "QUOTA:$qStr").filter { it.isNotBlank() }.joinToString(" | ")
                } else {
                    cleaned
                }
                client.execute("/ppp/secret/set", mapOf(".id" to secret.id, "comment" to newComment))
                notify(if (quotaGb > 0.0) "Quota de ${secret.name} défini à $quotaGb Go" else "Quota retiré pour ${secret.name}")
                refreshRouterData()
            }.onFailure { notify("Erreur : ${it.localizedMessage}") }
        }
    }

    fun toggleAutoExpireScheduler(enable: Boolean) {
        val client = apiClient ?: return
        viewModelScope.launch {
            runCatching {
                if (enable) {
                    val is710 = _routerMgr.value.diagnostic?.isRouterOs710OrNewer ?: true
                    client.installPppAutoExpireScheduler(is710)
                    notify("Tâche afro-ppp-expire installée (1h)")
                } else {
                    client.removePppAutoExpireScheduler()
                    notify("Tâche afro-ppp-expire retirée")
                }
                refreshRouterData()
            }.onFailure { notify("Erreur : ${it.localizedMessage}") }
        }
    }

    fun runConsoleCommand(cmd: String) {
        val client = apiClient ?: return
        val clean = cmd.trim()
        if (clean.isEmpty()) return
        viewModelScope.launch {
            runCatching {
                val res = client.execute(clean)
                val formatted = if (res.isEmpty()) "(aucune ligne retournée)"
                else res.take(40).joinToString("\n---\n") { m -> m.entries.filter { it.key != "!re" }.joinToString("\n") { "${it.key}: ${it.value}" } }
                _routerMgr.update { it.copy(consoleOutput = formatted) }
            }.onFailure {
                _routerMgr.update { st -> st.copy(consoleOutput = "Erreur : ${it.localizedMessage}") }
            }
        }
    }

    // --- Setup Wizard ---
    fun updateWizardConfig(transform: (SetupConfig) -> SetupConfig) {
        _wizardState.update { it.copy(config = transform(it.config)) }
    }

    fun diagnoseWizardRouter() {
        val cfg = _wizardState.value.config
        viewModelScope.launch {
            _wizardState.update { it.copy(isBusy = true, statusLog = "Connexion à ${cfg.routerHost}:${cfg.routerPort}...") }
            val client = RouterOsApiClient(cfg.routerHost, cfg.routerPort)
            client.connectAndLogin(cfg.routerUser, cfg.routerPassword)
                .onSuccess {
                    runCatching {
                        val diag = client.fetchDiagnostic()
                        val ethPorts = diag.interfaces
                            .filter { it.type == "ether" }
                            .map { it.name }
                            .filter { it != cfg.wanInterface }
                        val blocker = diag.deviceModeBlockerMessage(cfg.enableHotspot)
                        val logText = buildString {
                            append("Diagnostic : ${diag.boardName} (RouterOS ${diag.version})\n")
                            append("Device Mode : ${diag.deviceModeSummary} • Planificateur : ${if (diag.schedulerAllowed) "autorisé" else "BLOQUÉ"} • Hotspot : ${if (diag.hotspotAllowed) "autorisé" else "BLOQUÉ"}\n")
                            append("Wi-Fi intégré : ${if (diag.wirelessInterfaces.isEmpty()) "aucune carte (AP externe requis)" else diag.wirelessInterfaces.joinToString()} • ZeroTier : ${if (diag.hasZeroTierPackage) "installé" else "absent"}")
                            if (blocker != null) {
                                append("\n⚠ ").append(blocker)
                            }
                        }
                        _wizardState.update {
                            it.copy(
                                isBusy = false,
                                diagnostic = diag,
                                config = it.config.copy(
                                    lanPorts = ethPorts.ifEmpty { it.config.lanPorts },
                                    wifiPorts = diag.wirelessInterfaces,
                                ),
                                statusLog = logText,
                            )
                        }
                    }.onFailure { err ->
                        _wizardState.update { it.copy(isBusy = false, statusLog = "Erreur diagnostic : ${err.localizedMessage}") }
                    }
                    client.disconnect()
                }
                .onFailure { err ->
                    _wizardState.update { it.copy(isBusy = false, statusLog = "Échec connexion : ${err.localizedMessage}") }
                }
        }
    }

    fun auditWizardRouter() {
        val cfg = _wizardState.value.config
        viewModelScope.launch {
            _wizardState.update { it.copy(isBusy = true, statusLog = "Audit sécurité (lecture seule) de ${cfg.routerHost}...") }
            val client = RouterOsApiClient(cfg.routerHost, cfg.routerPort)
            client.connectAndLogin(cfg.routerUser, cfg.routerPassword)
                .onSuccess {
                    val checks = runCatching { client.runSecurityAudit() }.getOrElse { err ->
                        client.disconnect()
                        _wizardState.update { it.copy(isBusy = false, statusLog = "Échec audit : ${err.localizedMessage}") }
                        return@onSuccess
                    }
                    client.disconnect()
                    _wizardState.update {
                        it.copy(
                            isBusy = false,
                            verifyChecks = checks,
                            statusLog = "Audit terminé (lecture seule — rien n’a été modifié) : ${checks.count { c -> c.ok }}/${checks.size} points conformes.",
                        )
                    }
                }
                .onFailure { err ->
                    _wizardState.update { it.copy(isBusy = false, statusLog = "Connexion refusée : ${err.localizedMessage}") }
                }
        }
    }

    fun enableAdvancedDeviceMode() {
        val cfg = _wizardState.value.config
        viewModelScope.launch {
            _wizardState.update { it.copy(isBusy = true, statusLog = "Demande d’activation du mode avancé…") }
            val client = RouterOsApiClient(cfg.routerHost, cfg.routerPort)
            client.connectAndLogin(cfg.routerUser, cfg.routerPassword)
                .onSuccess {
                    val res = client.requestAdvancedDeviceMode()
                    client.disconnect()
                    _wizardState.update {
                        it.copy(
                            isBusy = false,
                            statusLog = res.getOrElse { err -> "⚠ ${err.localizedMessage}" },
                        )
                    }
                }
                .onFailure { err ->
                    _wizardState.update { it.copy(isBusy = false, statusLog = "Connexion refusée : ${err.localizedMessage}") }
                }
        }
    }

    fun verifyWizardRouter() {
        val cfg = _wizardState.value.config
        viewModelScope.launch {
            _wizardState.update { it.copy(isBusy = true, statusLog = "Vérification de ${cfg.routerHost}...") }
            val client = RouterOsApiClient(cfg.routerHost, cfg.routerPort)
            client.connectAndLogin(cfg.routerUser, cfg.routerPassword)
                .onSuccess {
                    val checks = runCatching { client.runReadOnlyAudit() }.getOrDefault(emptyList())
                    client.disconnect()
                    _wizardState.update {
                        it.copy(
                            isBusy = false,
                            verifyChecks = checks,
                            statusLog = "Contrôle terminé (${checks.count { c -> c.ok }}/${checks.size} points validés)",
                        )
                    }
                }
                .onFailure { err ->
                    _wizardState.update { it.copy(isBusy = false, statusLog = "Impossible de vérifier : ${err.localizedMessage}") }
                }
        }
    }

    fun applyWizardViaScheduler() {
        val cfg = _wizardState.value.config
        val isRos7 = _wizardState.value.diagnostic?.version?.startsWith("7") ?: true
        val script = MikroTikSetupEngine.generateScript(cfg, isRos7)
        viewModelScope.launch {
            _wizardState.update { it.copy(isBusy = true, statusLog = "Vérification préalable de ${cfg.routerHost}:${cfg.routerPort}...") }
            val client = RouterOsApiClient(cfg.routerHost, cfg.routerPort)
            client.connectAndLogin(cfg.routerUser, cfg.routerPassword)
                .onSuccess {
                    runCatching {
                        // 1. Contrôle strict Device Mode (planificateur & Hotspot) — refus explicite si bloqué
                        val diag = client.fetchDiagnostic()
                        _wizardState.update { it.copy(diagnostic = diag) }
                        val blocker = diag.deviceModeBlockerMessage(cfg.enableHotspot)
                        if (blocker != null) {
                            throw IllegalStateException(blocker)
                        }

                        // 2. Protection configuration existante si wipeExistingConfig == false
                        if (!cfg.wipeExistingConfig) {
                            val conflicts = client.detectExistingConfigConflicts(cfg.lanPorts)
                            if (conflicts.isNotEmpty()) {
                                throw IllegalStateException(
                                    "Configuration existante détectée (${conflicts.joinToString(", ")}). " +
                                        "Rien n’a été modifié. Cochez « Effacer la configuration existante » pour la remplacer."
                                )
                            }
                        }

                        // 3. Sauvegarde préalable vérifiée sur le routeur
                        if (cfg.createBackupFirst) {
                            client.execute(
                                "/system/backup/save",
                                mapOf("name" to "avant-afro", "dont-encrypt" to "yes"),
                            )
                            delay(2000L)
                            val files = client.execute("/file/print")
                            val hasBackup = files.any {
                                (it["name"] ?: "").substringAfterLast('/') == "avant-afro.backup"
                            }
                            if (!hasBackup) {
                                throw IllegalStateException("Sauvegarde avant-afro.backup introuvable sur le routeur : application annulée.")
                            }
                        }

                        // 4. Suppression de TOUS les anciens scripts afro-setup (corrige "item with such name already exists")
                        val allScripts = client.execute("/system/script/print")
                        allScripts.filter { it["name"] == "afro-setup" }.forEach { old ->
                            val oldId = old[".id"]
                            if (!oldId.isNullOrBlank()) {
                                runCatching { client.execute("/system/script/remove", mapOf(".id" to oldId)) }
                            }
                        }

                        client.execute(
                            "/system/script/add",
                            mapOf(
                                "name" to "afro-setup",
                                "source" to script,
                                "policy" to "ftp,reboot,read,write,policy,test,password,sensitive",
                                "comment" to "AfroWebServ Setup",
                            )
                        )
                        val verifyScript = client.execute("/system/script/print")
                            .firstOrNull { it["name"] == "afro-setup" }
                            ?: throw IllegalStateException("Le script 'afro-setup' a été ajouté, mais RouterOS ne le retrouve pas. Rien n’a été planifié.")

                        // 5. Remplacement propre du planificateur afro-setup-run (avec refus explicite si RouterOS bloque)
                        val allSched = client.execute("/system/scheduler/print")
                        allSched.filter { it["name"] == "afro-setup-run" }.forEach { old ->
                            val oldId = old[".id"]
                            if (!oldId.isNullOrBlank()) {
                                runCatching { client.execute("/system/scheduler/remove", mapOf(".id" to oldId)) }
                            }
                        }

                        client.execute(
                            "/system/scheduler/add",
                            mapOf(
                                "name" to "afro-setup-run",
                                "interval" to "10s",
                                "on-event" to "/system scheduler remove [find name=afro-setup-run]; /system script run afro-setup",
                                "policy" to "ftp,reboot,read,write,policy,test,password,sensitive",
                            )
                        )

                        _wizardState.update {
                            it.copy(
                                isBusy = false,
                                statusLog = "Script 'afro-setup' planifié (${verifyScript[".id"]}). Après le changement de réseau, reconnectez-vous à ${cfg.gatewayIp} puis consultez le journal RouterOS (« AfroSetup échec » si une étape échoue) et lancez « Vérifier ».",
                            )
                        }
                    }.onFailure { err ->
                        _wizardState.update {
                            it.copy(
                                isBusy = false,
                                statusLog = "Échec d’application (rien de confirmé) : ${err.localizedMessage ?: "erreur RouterOS"}",
                            )
                        }
                    }
                    client.disconnect()
                }
                .onFailure { err ->
                    _wizardState.update { it.copy(isBusy = false, statusLog = "Connexion refusée : ${err.localizedMessage}") }
                }
        }
    }

    // --- Scanner ---
    fun updateScanRange(start: String, end: String) {
        _scanState.update { it.copy(startIp = start, endIp = end) }
    }

    fun updatePingConfig(target: String, count: Int) {
        _scanState.update { it.copy(ping = it.ping.copy(target = target, count = count.coerceIn(1, 20))) }
    }

    fun startPingTest(targetOverride: String? = null) {
        val target = (targetOverride ?: _scanState.value.ping.target).trim()
        if (target.isEmpty()) {
            notify("Saisissez une adresse IP ou un nom d’hôte")
            return
        }
        val count = _scanState.value.ping.count
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _scanState.update {
                it.copy(
                    isScanning = false,
                    ping = it.ping.copy(target = target, isRunning = true, samples = emptyList()),
                    statusText = "Ping de $target ($count paquets)…",
                )
            }
            val res = NetworkScanner.pingHostDetailed(target, count) { sample ->
                _scanState.update { curr ->
                    curr.copy(ping = curr.ping.copy(samples = curr.ping.samples + sample))
                }
            }
            val ok = res.count { it.success }
            val avg = res.mapNotNull { it.latencyMs }.takeIf { it.isNotEmpty() }?.average()?.toInt()
            _scanState.update {
                it.copy(
                    ping = it.ping.copy(isRunning = false),
                    statusText = "Ping terminé : $ok/${res.size} reçus" + (if (avg != null) " • Moy. ${avg} ms" else ""),
                )
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        _scanState.update {
            it.copy(
                isScanning = false,
                ping = it.ping.copy(isRunning = false),
                statusText = "Analyse interrompue",
            )
        }
    }

    fun startIpScan(apiOnly: Boolean = false) {
        scanJob?.cancel()
        val st = _scanState.value
        val ips = NetworkScanner.expandRange(st.startIp, st.endIp, 1024)
        if (ips.isEmpty()) {
            notify("Plage IP invalide")
            return
        }
        scanJob = viewModelScope.launch {
            _scanState.value = st.copy(
                isScanning = true,
                progressDone = 0,
                progressTotal = ips.size,
                hosts = emptyList(),
                statusText = if (apiOnly) "Recherche API MikroTik (${ips.size} adresses)…"
                else "Analyse de ${ips.size} adresses…",
            )
            val results = NetworkScanner.scanRange(ips, apiOnly = apiOnly) { done, total, found ->
                _scanState.update { curr ->
                    curr.copy(
                        progressDone = done,
                        progressTotal = total,
                        hosts = if (found != null) (curr.hosts + found).sortedBy { it.ip.substringAfterLast('.').toIntOrNull() ?: 0 } else curr.hosts,
                    )
                }
            }
            _scanState.update {
                it.copy(
                    isScanning = false,
                    hosts = results,
                    statusText = "${results.size} appareil(s) détecté(s) • MAC bloquée par Android sur la plupart des téléphones",
                )
            }
        }
    }

    fun startMndpScan() {
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            _scanState.update {
                it.copy(isScanning = true, hosts = emptyList(), progressDone = 0, progressTotal = 1, statusText = "Écoute MNDP MikroTik (port 5678, 8s)…")
            }
            val found = NetworkScanner.discoverMndp(8000L)
            _scanState.update {
                it.copy(
                    isScanning = false,
                    progressDone = 1,
                    progressTotal = 1,
                    hosts = found,
                    statusText = if (found.isEmpty()) "Aucun MikroTik détecté en MNDP (essayez le scan API via VPN)"
                    else "${found.size} routeur(s) MikroTik détecté(s) via MNDP",
                )
            }
        }
    }

    // --- Antennas Fleet ---
    fun saveAntenna(antenna: AntennaEntity) {
        viewModelScope.launch {
            repo.saveAntenna(antenna)
            notify("Antenne '${antenna.name}' enregistrée")
        }
    }

    fun deleteAntenna(id: Long) {
        viewModelScope.launch {
            repo.deleteAntenna(id)
            notify("Antenne supprimée")
        }
    }

    fun checkAllAntennas() {
        val list = antennas.value
        if (list.isEmpty()) return
        viewModelScope.launch(Dispatchers.IO) {
            for (ant in list) {
                val start = System.currentTimeMillis()
                val ok = runCatching {
                    Socket().use { s ->
                        s.connect(InetSocketAddress(ant.ipAddress, ant.port), 1200)
                        true
                    }
                }.getOrDefault(false)
                val latency = if (ok) (System.currentTimeMillis() - start).toInt().coerceAtLeast(1) else null
                repo.updateAntennaStatus(ant.id, ok, latency)
            }
            notify("Vérification du parc terminée")
        }
    }

    fun updateAntennaSignal(id: Long, signalDbm: Int?, noiseFloorDbm: Int?, ccqPercent: Int?) {
        viewModelScope.launch {
            repo.updateAntennaSignal(id, signalDbm, noiseFloorDbm, ccqPercent)
            notify("Mesure de signal enregistrée")
        }
    }

    // --- Firebase AI Logic Diagnostics ---
    fun dismissAiInsight() {
        _aiInsight.value = AiInsightState.Idle
    }

    fun analyzePppWithAi() {
        val st = _routerMgr.value
        val activeSummary = st.pppActiveSessions.take(25).joinToString("\n") { s ->
            val sec = st.pppSecrets.firstOrNull { it.name == s.name }
            val qInfo = if (sec != null && sec.quotaGb > 0.0) " / quota ${sec.quotaGb} Go" else ""
            "- ${s.name} (${s.service}, IP=${s.address}, uptime=${s.uptime}, rx=${s.bytesIn / 1_048_576} Mo, tx=${s.bytesOut / 1_048_576} Mo$qInfo)"
        }.ifBlank { "Aucune session active actuellement." }
        val prompt = """
            Analyse ces données PPP/PPPoE MikroTik et propose 3 à 5 actions concrètes (quotas, congestion, sécurité, abonnés expirés) :
            Routeur : ${st.diagnostic?.identity ?: "MikroTik"} (ROS ${st.diagnostic?.version ?: "?"})
            Comptes totaux : ${st.pppSecrets.size}, Connectés : ${st.pppActiveSessions.size}, Expirés : ${st.pppSecrets.count { it.isExpired }}, Suspendus : ${st.pppSecrets.count { it.disabled }}
            Sessions actives :
            $activeSummary
        """.trimIndent()
        runAiInsight("Diagnostic IA — PPP / PPPoE", prompt)
    }

    fun analyzeAntennasWithAi() {
        val list = antennas.value
        val summary = list.take(25).joinToString("\n") { a ->
            "- ${a.name} (${a.brand} ${a.model}, rôle=${a.role}, statut=${a.inventoryStatus}, signal=${a.signalDbm?.let { "$it dBm" } ?: "N/A"}, bruit=${a.noiseFloorDbm?.let { "$it dBm" } ?: "N/A"}, CCQ=${a.ccqPercent?.let { "$it%" } ?: "N/A"}, freq=${a.frequencyMhz ?: 0} MHz, latence=${a.lastLatencyMs?.let { "$it ms" } ?: "N/A"})"
        }.ifBlank { "Aucune antenne dans le parc." }
        val prompt = """
            Analyse ce parc d'antennes sans fil (ISP) et identifie les liens faibles, risques d'interférence ou priorités de réalignement/maintenance :
            Total : ${list.size}, En ligne : ${list.count { it.lastOnline == true }}, Hors ligne : ${list.count { it.lastOnline == false }}
            Nœuds :
            $summary
        """.trimIndent()
        runAiInsight("Diagnostic IA — Parc d’antennes", prompt)
    }

    private fun runAiInsight(title: String, prompt: String) {
        viewModelScope.launch {
            _aiInsight.value = AiInsightState.Loading(title)
            try {
                val text = aiAssistant.streamInsight(prompt) { partial ->
                    _aiInsight.value = AiInsightState.Streaming(title, partial)
                }
                if (text.isNotBlank()) {
                    _aiInsight.value = AiInsightState.Success(title, text)
                } else {
                    _aiInsight.value = AiInsightState.Error(title, "Réponse vide du modèle IA.")
                }
            } catch (e: TimeoutCancellationException) {
                Log.e("MainViewModel", "AI insight timed out", e)
                _aiInsight.value = AiInsightState.Error(title, "Délai dépassé lors de l’analyse IA. Vérifiez la connexion internet.")
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                Log.e("MainViewModel", "AI insight failed", e)
                _aiInsight.value = AiInsightState.Error(title, e.localizedMessage ?: "Échec de l’analyse IA.")
            }
        }
    }

    // --- Hotspot Portal Builder ---
    fun savePortalConfig(config: PortalConfig) {
        viewModelScope.launch {
            repo.preferences.updatePortalConfig(config)
            withContext(Dispatchers.IO) {
                HotspotPortalGenerator.writeRealPortalToDir(
                    assets = app.assets,
                    cfg = config,
                    dir = File(app.webSitesRoot, "portail-hotspot"),
                )
            }
            refreshLocalSites()
            notify("Portail captif réel mis à jour (config.js + config.json)")
        }
    }

    fun uploadPortalToRouter(
        host: String,
        apiPort: Int,
        user: String,
        password: String,
        cfg: PortalConfig,
        onResult: (Result<String>) -> Unit,
    ) {
        viewModelScope.launch {
            val res = withContext(Dispatchers.IO) {
                val base = HotspotPortalGenerator.loadRealPortalAssets(app.assets)
                if (base.isEmpty()) {
                    return@withContext Result.failure(IllegalStateException("Fichiers assets/portail-hotspot introuvables."))
                }
                val tree = HotspotPortalGenerator.buildRealPortalTree(base, cfg, routerIp = host)
                val client = RouterOsApiClient(host, apiPort)
                var ftpWasDisabled: Boolean? = null
                var remoteDir = "aes-hotspot"
                val apiConnected = client.connectAndLogin(user, password).isSuccess
                try {
                    if (apiConnected) {
                        val hasFlash = runCatching {
                            client.execute("/file/print").any { it["name"] == "flash" }
                        }.getOrDefault(false)
                        remoteDir = if (hasFlash) "flash/aes-hotspot" else "aes-hotspot"
                        ftpWasDisabled = runCatching { client.setFtpEnabled(true) }.getOrNull()
                    }
                    val uploadRes = RouterOsFtpUploader.uploadBinaryTree(
                        host = host,
                        user = user,
                        password = password,
                        remoteDir = remoteDir,
                        files = tree,
                    )
                    if (uploadRes.isFailure) {
                        return@withContext Result.failure(uploadRes.exceptionOrNull() ?: IllegalStateException("Échec FTP"))
                    }
                    val count = uploadRes.getOrDefault(0)
                    val profCount = if (apiConnected) {
                        runCatching { client.setHotspotHtmlDirectory(remoteDir) }.getOrDefault(0)
                    } else 0
                    val detail = if (apiConnected) {
                        "$count fichiers envoyés dans $remoteDir et appliqués à $profCount profil(s) Hotspot."
                    } else {
                        "$count fichiers envoyés via FTP dans $remoteDir (API non connectée : réglez html-directory=$remoteDir sur le profil Hotspot)."
                    }
                    Result.success(detail)
                } finally {
                    if (apiConnected) {
                        if (ftpWasDisabled == true) {
                            runCatching { client.setFtpEnabled(false) }
                        }
                        client.disconnect()
                    }
                }
            }
            onResult(res)
            notify(res.getOrElse { "Échec envoi portail : ${it.localizedMessage}" })
        }
    }

    fun writeUriText(context: Context, uri: Uri, content: String, onDone: (Boolean) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(content.toByteArray(Charsets.UTF_8)) } != null
            }.getOrDefault(false)
            withContext(Dispatchers.Main) { onDone(ok) }
        }
    }

    fun writeUriBytes(context: Context, uri: Uri, bytes: ByteArray, onDone: (Boolean) -> Unit) {
        viewModelScope.launch(Dispatchers.IO) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { it.write(bytes) } != null
            }.getOrDefault(false)
            withContext(Dispatchers.Main) { onDone(ok) }
        }
    }

    @android.annotation.SuppressLint("SetJavaScriptEnabled")
    fun printHtml(context: Context, jobName: String, html: String) {
        val activity = context.findActivity()
        if (activity == null) {
            notify("Impression impossible : contexte d’activité Android indisponible.")
            return
        }
        val pm = activity.getSystemService(Context.PRINT_SERVICE) as? PrintManager
        if (pm == null) {
            notify("Service d’impression Android indisponible sur cet appareil.")
            return
        }
        val webView = WebView(activity).apply {
            settings.javaScriptEnabled = true
            settings.domStorageEnabled = true
            settings.useWideViewPort = true
            settings.loadWithOverviewMode = true
            settings.allowFileAccess = false
        }
        activePrintWebView = webView
        webView.webViewClient = object : WebViewClient() {
            override fun onPageFinished(view: WebView, url: String) {
                runCatching {
                    val safeTitle = jobName.take(48).ifBlank { "Tickets" }
                    val adapter = view.createPrintDocumentAdapter(safeTitle)
                    pm.print(
                        safeTitle,
                        adapter,
                        PrintAttributes.Builder().setMediaSize(PrintAttributes.MediaSize.ISO_A4).build(),
                    )
                }.onFailure { err ->
                    notify("Échec impression : ${err.localizedMessage ?: "erreur PrintManager"}")
                }
            }
        }
        webView.loadDataWithBaseURL(null, html, "text/html", "UTF-8", null)
    }

    private tailrec fun Context.findActivity(): Activity? = when (this) {
        is Activity -> this
        is ContextWrapper -> baseContext.findActivity()
        else -> null
    }

    override fun onCleared() {
        activePrintWebView?.destroy()
        activePrintWebView = null
        apiClient?.disconnect()
        super.onCleared()
    }
}
