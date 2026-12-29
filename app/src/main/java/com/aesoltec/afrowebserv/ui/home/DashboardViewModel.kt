package com.aesoltec.afrowebserv.ui.home

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.mikhmon.VoucherPrinter
import com.aesoltec.afrowebserv.data.mikhmon.VoucherTemplate
import com.aesoltec.afrowebserv.data.network.DeviceIpInfo
import com.aesoltec.afrowebserv.data.network.DiscoveredRouter
import com.aesoltec.afrowebserv.data.network.MndpDiscovery
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.NetworkInfo
import com.aesoltec.afrowebserv.data.routeros.HotspotUser
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import com.aesoltec.afrowebserv.data.routeros.RouterTelemetry
import com.aesoltec.afrowebserv.data.server.LocalMikhmonServer
import com.aesoltec.afrowebserv.data.server.LocalServerService
import com.aesoltec.afrowebserv.data.server.LocalServerStatus
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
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
    val statusBannerMessage: String? = null
)

class DashboardViewModel(application: Application) : AndroidViewModel(application) {
    private val repository = MikhmonRepository(application)

    private val _uiState = MutableStateFlow(DashboardUiState())
    val uiState: StateFlow<DashboardUiState> = _uiState.asStateFlow()
    val localServerStatus: StateFlow<LocalServerStatus> = LocalMikhmonServer.status

    init {
        LocalMikhmonServer.start(application)
        try {
            LocalServerService.startService(application)
        } catch (_: Exception) { }
        loadSitesAndRefresh()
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
        refreshTelemetry()
    }

    fun selectSite(site: MikhmonSite) {
        repository.setSelectedSiteId(site.id)
        _uiState.update { it.copy(selectedSite = site, telemetry = null) }
        refreshTelemetry()
    }

    fun refreshTelemetry() {
        val nets = NetsUtil.getLocalNetworks()
        val deviceIp = NetsUtil.getDeviceIpInfo()
        val site = _uiState.value.selectedSite
        _uiState.update { it.copy(localNetworks = nets, deviceIpInfo = deviceIp) }
        if (site == null) return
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
