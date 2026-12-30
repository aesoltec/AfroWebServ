package com.aesoltec.afrowebserv.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.mikhmon.VoucherPrinter
import com.aesoltec.afrowebserv.data.mikhmon.VoucherTemplate
import com.aesoltec.afrowebserv.data.network.CustomHeatmapTarget
import com.aesoltec.afrowebserv.data.network.DeviceIpInfo
import com.aesoltec.afrowebserv.data.network.DiscoveredRouter
import com.aesoltec.afrowebserv.data.network.HeatmapNodeState
import com.aesoltec.afrowebserv.data.network.MndpDiscovery
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.NetworkInfo
import com.aesoltec.afrowebserv.data.network.PingHeatmapEngine
import com.aesoltec.afrowebserv.data.network.PingHeatmapStore
import com.aesoltec.afrowebserv.data.network.SnmpClient
import com.aesoltec.afrowebserv.data.network.SnmpConfig
import com.aesoltec.afrowebserv.data.network.SnmpConfigStore
import com.aesoltec.afrowebserv.data.network.SnmpSnapshot
import com.aesoltec.afrowebserv.data.routeros.HotspotUser
import com.aesoltec.afrowebserv.data.routeros.MultiWanEngine
import com.aesoltec.afrowebserv.data.routeros.MultiWanLiveStatus
import com.aesoltec.afrowebserv.data.routeros.MultiWanMonitorEngine
import com.aesoltec.afrowebserv.data.routeros.MultiWanPlan
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import com.aesoltec.afrowebserv.data.routeros.RouterTelemetry
import com.aesoltec.afrowebserv.data.routeros.WanProbeStore
import com.aesoltec.afrowebserv.data.routeros.WanRuntimeMetric
import com.aesoltec.afrowebserv.data.server.LocalMikhmonServer
import com.aesoltec.afrowebserv.data.server.LocalServerService
import com.aesoltec.afrowebserv.data.server.LocalServerStatus
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.InputStream
import java.security.SecureRandom
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class DashboardUiState(
    val sites: List<MikhmonSite> = emptyList(),
    val selectedSite: MikhmonSite? = null,
    val telemetry: RouterTelemetry? = null,
    val isRefreshing: Boolean = false,
    val localNetworks: List<NetworkInfo> = emptyList(),
    val deviceIpInfo: DeviceIpInfo? = null,
    val lastSyncedAt: String = "",
    val isDiscoveringMndp: Boolean = false,
    val discoveredRouters: List<DiscoveredRouter> = emptyList(),
    val showMndpDialog: Boolean = false,
    val voucherLoading: Boolean = false,
    val routerTickets: List<HotspotUser> = emptyList(),
    val statusBannerMessage: String? = null,
    val heatmapNodes: List<HeatmapNodeState> = emptyList(),
    val isHeatmapProbing: Boolean = false,
    val isHeatmapLive: Boolean = true,
    val heatmapLastUpdated: String = "",
    val snmpConfig: SnmpConfig = SnmpConfig(),
    val snmpSnapshot: SnmpSnapshot? = null,
    val snmpCpuHistory: List<Int> = emptyList(),
    val snmpMemHistory: List<Int> = emptyList(),
    val isSnmpPolling: Boolean = false,
    val isSnmpLive: Boolean = true,
    val multiWanLiveStatus: MultiWanLiveStatus? = null,
    val isMultiWanLoading: Boolean = false,
    val multiWanLastUpdated: String = ""
)

class DashboardViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = MikhmonRepository(application)

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()
    val localServerStatus: StateFlow<LocalServerStatus> = LocalMikhmonServer.status

    private var customHeatmapTargets: List<CustomHeatmapTarget> = PingHeatmapStore.loadCustomTargets(application)
    private var heatmapLoopJob: Job? = null
    private var snmpLoopJob: Job? = null
    private var isDashboardVisible: Boolean = true

    init {
        LocalMikhmonServer.start(application)
        try {
            LocalServerService.startService(application)
        } catch (_: Exception) { }
        val loadedSnmp = SnmpConfigStore.load(application)
        _uiState.update { it.copy(snmpConfig = loadedSnmp) }
        loadSitesAndRefresh()
        syncHeatmapTargets()
        startHeatmapLoopIfNeeded()
        startSnmpLoopIfNeeded()
    }

    fun toggleLocalServer(enable: Boolean) {
        val app = getApplication<Application>()
        if (enable) {
            LocalMikhmonServer.start(app)
            try {
                LocalServerService.startService(app)
            } catch (_: Exception) { }
        } else {
            LocalServerService.stopService(app)
            LocalMikhmonServer.stop()
        }
    }

    fun restartLocalServer() {
        val app = getApplication<Application>()
        LocalMikhmonServer.restart(app)
        try {
            LocalServerService.startService(app)
        } catch (_: Exception) { }
    }

    fun refreshLocalNetworks() {
        val nets = NetsUtil.getLocalNetworks()
        val deviceIp = NetsUtil.getDeviceIpInfo()
        _uiState.update { it.copy(localNetworks = nets, deviceIpInfo = deviceIp) }
        syncHeatmapTargets()
    }

    fun loadSitesAndRefresh() {
        val sites = repository.getSites()
        val savedId = repository.getSelectedSiteId()
        val selected = sites.firstOrNull { it.id == savedId } ?: sites.firstOrNull()
        val nets = NetsUtil.getLocalNetworks()
        val deviceIp = NetsUtil.getDeviceIpInfo()
        _uiState.update {
            it.copy(
                sites = sites,
                selectedSite = selected,
                localNetworks = nets,
                deviceIpInfo = deviceIp
            )
        }
        syncHeatmapTargets()
        refreshTelemetry()
    }

    fun selectSite(site: MikhmonSite) {
        repository.setSelectedSiteId(site.id)
        _uiState.update { state ->
            val resetSnmp = state.snmpConfig.host.isBlank()
            state.copy(
                selectedSite = site,
                telemetry = null,
                snmpSnapshot = if (resetSnmp) null else state.snmpSnapshot,
                snmpCpuHistory = if (resetSnmp) emptyList() else state.snmpCpuHistory,
                snmpMemHistory = if (resetSnmp) emptyList() else state.snmpMemHistory
            )
        }
        refreshTelemetry()
        if (_uiState.value.snmpConfig.host.isBlank()) {
            pollSnmpNow()
        }
    }

    fun refreshTelemetry() {
        val nets = NetsUtil.getLocalNetworks()
        val deviceIp = NetsUtil.getDeviceIpInfo()
        val site = _uiState.value.selectedSite
        _uiState.update { it.copy(localNetworks = nets, deviceIpInfo = deviceIp) }
        syncHeatmapTargets()
        if (site == null || site.ip.isBlank()) {
            _uiState.update { it.copy(telemetry = null, isRefreshing = false) }
            return
        }
        _uiState.update { it.copy(isRefreshing = true) }
        viewModelScope.launch {
            val client = RouterOsApiClient(site.ip, site.port)
            val telemetry = client.fetchFullTelemetry(site.user, site.pass)
            val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            _uiState.update {
                it.copy(
                    telemetry = telemetry,
                    isRefreshing = false,
                    lastSyncedAt = timeStr
                )
            }
            syncHeatmapTargets()
            refreshMultiWanWidget()
        }
    }

    fun refreshMultiWanWidget() {
        val site = _uiState.value.selectedSite ?: return
        if (site.ip.isBlank() || _uiState.value.isMultiWanLoading) return
        _uiState.update { it.copy(isMultiWanLoading = true) }
        viewModelScope.launch {
            val prev = _uiState.value.multiWanLiveStatus?.wanMetrics.orEmpty()
            val status = MultiWanEngine.fetchLiveStatus(site, MultiWanPlan(), pingProbes = true)
            if (status.reachable && status.wanMetrics.isNotEmpty()) {
                val app = getApplication<Application>()
                val probes = WanProbeStore.getProfiles(app).filter { it.enabled }.map { prof ->
                    MultiWanMonitorEngine.runProbeCheck(site, prof)
                }
                MultiWanMonitorEngine.evaluateAndDispatchAlerts(
                    context = app,
                    site = site,
                    previousMetrics = prev,
                    currentMetrics = status.wanMetrics,
                    probeResults = probes
                )
            }
            val ts = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            _uiState.update {
                it.copy(
                    multiWanLiveStatus = status,
                    isMultiWanLoading = false,
                    multiWanLastUpdated = ts
                )
            }
        }
    }

    private fun syncHeatmapTargets() {
        val st = _uiState.value
        val updated = PingHeatmapEngine.buildTargetNodes(
            sites = st.sites,
            deviceIpInfo = st.deviceIpInfo,
            connectedClients = st.telemetry?.connectedNodes ?: emptyList(),
            customTargets = customHeatmapTargets,
            existing = st.heatmapNodes
        )
        _uiState.update { it.copy(heatmapNodes = updated) }
    }

    fun runHeatmapProbe() {
        if (_uiState.value.isHeatmapProbing) return
        syncHeatmapTargets()
        val currentNodes = _uiState.value.heatmapNodes
        if (currentNodes.isEmpty()) return
        _uiState.update { it.copy(isHeatmapProbing = true) }
        viewModelScope.launch {
            val probed = PingHeatmapEngine.probeAllNodes(currentNodes)
            val probedById = probed.associateBy { it.id }
            val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
            _uiState.update { state ->
                val merged = state.heatmapNodes.map { existing ->
                    probedById[existing.id] ?: existing
                }
                state.copy(
                    heatmapNodes = merged,
                    isHeatmapProbing = false,
                    heatmapLastUpdated = timeStr
                )
            }
        }
    }

    fun toggleHeatmapLive() {
        val enable = !_uiState.value.isHeatmapLive
        _uiState.update { it.copy(isHeatmapLive = enable) }
        if (enable) {
            startHeatmapLoopIfNeeded()
        } else {
            heatmapLoopJob?.cancel()
            heatmapLoopJob = null
        }
    }

    fun setHeatmapVisible(visible: Boolean) {
        isDashboardVisible = visible
        if (visible) {
            if (_uiState.value.isHeatmapLive) startHeatmapLoopIfNeeded()
            if (_uiState.value.isSnmpLive) startSnmpLoopIfNeeded()
        } else {
            heatmapLoopJob?.cancel()
            heatmapLoopJob = null
            snmpLoopJob?.cancel()
            snmpLoopJob = null
        }
    }

    private fun startHeatmapLoopIfNeeded() {
        if (heatmapLoopJob?.isActive == true || !_uiState.value.isHeatmapLive || !isDashboardVisible) return
        heatmapLoopJob = viewModelScope.launch {
            while (isActive && _uiState.value.isHeatmapLive && isDashboardVisible) {
                runHeatmapProbe()
                delay(5_000L)
            }
        }
    }

    fun pollSnmpNow() {
        val state = _uiState.value
        if (state.isSnmpPolling) return
        val targetHost = state.snmpConfig.host.ifBlank { state.selectedSite?.ip.orEmpty() }.trim()
        if (targetHost.isEmpty()) {
            _uiState.update { it.copy(snmpSnapshot = null, isSnmpPolling = false) }
            return
        }
        val effectiveConfig = state.snmpConfig.copy(host = targetHost)
        val previous = state.snmpSnapshot?.takeIf { it.host == targetHost }
        _uiState.update { it.copy(isSnmpPolling = true) }
        viewModelScope.launch {
            val snapshot = SnmpClient.pollRouter(effectiveConfig, previous)
            _uiState.update { current ->
                val sameHost = current.snmpSnapshot == null || current.snmpSnapshot.host == snapshot.host
                val nextCpu = if (snapshot.reachable) {
                    ((if (sameHost) current.snmpCpuHistory else emptyList()) + snapshot.cpuLoadAvg).takeLast(20)
                } else {
                    if (sameHost) current.snmpCpuHistory else emptyList()
                }
                val nextMem = if (snapshot.reachable) {
                    ((if (sameHost) current.snmpMemHistory else emptyList()) + snapshot.memUsedPct).takeLast(20)
                } else {
                    if (sameHost) current.snmpMemHistory else emptyList()
                }
                current.copy(
                    snmpSnapshot = snapshot,
                    snmpCpuHistory = nextCpu,
                    snmpMemHistory = nextMem,
                    isSnmpPolling = false
                )
            }
        }
    }

    fun toggleSnmpLive() {
        val enable = !_uiState.value.isSnmpLive
        _uiState.update { it.copy(isSnmpLive = enable) }
        if (enable) {
            startSnmpLoopIfNeeded()
        } else {
            snmpLoopJob?.cancel()
            snmpLoopJob = null
        }
    }

    fun saveSnmpConfig(config: SnmpConfig) {
        val cleaned = config.copy(
            host = config.host.trim(),
            port = config.port.coerceIn(1, 65535),
            community = config.community.trim().ifBlank { "public" },
            timeoutMs = config.timeoutMs.coerceIn(500, 6000)
        )
        SnmpConfigStore.save(getApplication(), cleaned)
        val oldEffective = _uiState.value.snmpConfig.host.ifBlank { _uiState.value.selectedSite?.ip.orEmpty() }
        val newEffective = cleaned.host.ifBlank { _uiState.value.selectedSite?.ip.orEmpty() }
        val hostChanged = !oldEffective.equals(newEffective, ignoreCase = true)
        _uiState.update { state ->
            state.copy(
                snmpConfig = cleaned,
                snmpSnapshot = if (hostChanged) null else state.snmpSnapshot,
                snmpCpuHistory = if (hostChanged) emptyList() else state.snmpCpuHistory,
                snmpMemHistory = if (hostChanged) emptyList() else state.snmpMemHistory
            )
        }
        pollSnmpNow()
    }

    private fun startSnmpLoopIfNeeded() {
        if (snmpLoopJob?.isActive == true || !_uiState.value.isSnmpLive || !isDashboardVisible) return
        snmpLoopJob = viewModelScope.launch {
            while (isActive && _uiState.value.isSnmpLive && isDashboardVisible) {
                pollSnmpNow()
                delay(5_000L)
            }
        }
    }

    fun addCustomHeatmapNode(label: String, host: String) {
        val cleanHost = host.trim()
        if (cleanHost.isEmpty()) return
        val newTarget = CustomHeatmapTarget(
            id = "custom_${System.currentTimeMillis()}",
            label = label.trim().ifBlank { cleanHost },
            host = cleanHost
        )
        customHeatmapTargets = customHeatmapTargets.filterNot {
            it.host.equals(cleanHost, ignoreCase = true)
        } + newTarget
        PingHeatmapStore.saveCustomTargets(getApplication(), customHeatmapTargets)
        syncHeatmapTargets()
        runHeatmapProbe()
    }

    fun removeCustomHeatmapNode(id: String) {
        customHeatmapTargets = customHeatmapTargets.filterNot { it.id == id }
        PingHeatmapStore.saveCustomTargets(getApplication(), customHeatmapTargets)
        _uiState.update { state ->
            state.copy(heatmapNodes = state.heatmapNodes.filterNot { it.id == id })
        }
    }

    fun discoverMikroTikMndp() {
        _uiState.update { it.copy(isDiscoveringMndp = true) }
        viewModelScope.launch {
            val found = MndpDiscovery.discoverWithLanFallback(
                context = getApplication(),
                timeoutMs = 2800
            )
            _uiState.update {
                it.copy(
                    isDiscoveringMndp = false,
                    discoveredRouters = found,
                    showMndpDialog = true
                )
            }
        }
    }

    fun dismissMndpDialog() {
        _uiState.update { it.copy(showMndpDialog = false) }
    }

    fun addOrUpdateSite(site: MikhmonSite, selectAfter: Boolean = true) {
        repository.addOrUpdateSite(site)
        val sites = repository.getSites()
        val chosen = if (selectAfter) sites.firstOrNull { it.id == site.id } ?: site else _uiState.value.selectedSite
        if (chosen != null) repository.setSelectedSiteId(chosen.id)
        _uiState.update { it.copy(sites = sites, selectedSite = chosen) }
        refreshTelemetry()
    }

    fun renameSite(id: String, newName: String) {
        repository.renameSite(id, newName)
        val sites = repository.getSites()
        val selected = sites.firstOrNull { it.id == _uiState.value.selectedSite?.id } ?: sites.firstOrNull()
        _uiState.update { it.copy(sites = sites, selectedSite = selected) }
    }

    fun deleteSite(id: String) {
        repository.removeSite(id)
        val sites = repository.getSites()
        val selected = sites.firstOrNull { it.id == _uiState.value.selectedSite?.id } ?: sites.firstOrNull()
        _uiState.update { it.copy(sites = sites, selectedSite = selected) }
        refreshTelemetry()
    }

    fun exportHeatmapCsv(): String =
        PingHeatmapEngine.exportSummaryCsv(_uiState.value.heatmapNodes, _uiState.value.deviceIpInfo)

    fun exportSitesJson(): String = repository.exportToJson()

    fun importFromJson(json: String): Int {
        val count = repository.importFromJson(json)
        loadSitesAndRefresh()
        return count
    }

    fun importFromZip(inputStream: InputStream): Int {
        val count = repository.importFromMikhmonZip(inputStream)
        LocalMikhmonServer.refreshInstalledApps(getApplication())
        loadSitesAndRefresh()
        return count
    }

    fun loadExistingRouterTickets() {
        val site = _uiState.value.selectedSite ?: return
        _uiState.update { it.copy(voucherLoading = true) }
        viewModelScope.launch {
            val client = RouterOsApiClient(site.ip, site.port)
            val list = if (client.connectAndLogin(site.user, site.pass)) {
                client.getHotspotUsers()
            } else emptyList()
            client.close()
            _uiState.update { it.copy(voucherLoading = false, routerTickets = list) }
        }
    }

    fun generateAndPrintBatch(
        prefix: String,
        count: Int,
        uptimeLimit: String,
        profile: String,
        priceLabel: String,
        template: VoucherTemplate,
        pushToRouter: Boolean
    ) {
        val site = _uiState.value.selectedSite ?: return
        _uiState.update { it.copy(voucherLoading = true, statusBannerMessage = null) }
        viewModelScope.launch {
            val rnd = SecureRandom()
            val generated = (1..count.coerceIn(1, 100)).map {
                val code = "${prefix.trim()}${1000 + rnd.nextInt(9000)}"
                HotspotUser(
                    id = "gen_$it",
                    name = code,
                    profile = profile.ifBlank { "default" },
                    uptimeLimit = uptimeLimit.ifBlank { "1h" },
                    comment = "AfroWebServ"
                )
            }

            var pushed = 0
            if (pushToRouter) {
                val client = RouterOsApiClient(site.ip, site.port)
                if (client.connectAndLogin(site.user, site.pass)) {
                    for (u in generated) {
                        if (client.addHotspotUser(u.name, u.name, u.profile, u.uptimeLimit, u.comment)) {
                            pushed++
                        }
                    }
                }
                client.close()
            }

            _uiState.update {
                it.copy(
                    voucherLoading = false,
                    statusBannerMessage = if (pushToRouter && pushed == 0) {
                        "Routeur hors ligne : planche imprimée localement (non enregistrée sur ${site.ip})."
                    } else if (pushToRouter) {
                        "$pushed ticket(s) créés sur ${site.name} et prêts pour impression."
                    } else null
                )
            }

            VoucherPrinter.printTickets(
                context = getApplication(),
                users = generated,
                siteName = site.hotspotName.ifBlank { site.name },
                dnsName = site.dnsName.ifBlank { "wifi.zone" },
                priceLabel = priceLabel,
                template = template
            )
            if (pushed > 0) refreshTelemetry()
        }
    }

    fun printExistingRouterTickets(
        priceLabel: String,
        template: VoucherTemplate
    ) {
        val site = _uiState.value.selectedSite ?: return
        val tickets = _uiState.value.routerTickets
        if (tickets.isEmpty()) return
        VoucherPrinter.printTickets(
            context = getApplication(),
            users = tickets,
            siteName = site.hotspotName.ifBlank { site.name },
            dnsName = site.dnsName.ifBlank { "wifi.zone" },
            priceLabel = priceLabel,
            template = template
        )
    }

    fun clearBanner() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }
}
