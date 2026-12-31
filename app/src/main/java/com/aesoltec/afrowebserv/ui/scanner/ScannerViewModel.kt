package com.aesoltec.afrowebserv.ui.scanner

import android.app.Application
import android.content.Context
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.network.ActiveDhcpContext
import com.aesoltec.afrowebserv.data.network.DeviceTaxonomy
import com.aesoltec.afrowebserv.data.network.DhcpRogueDetector
import com.aesoltec.afrowebserv.data.network.DhcpSiteDiffEngine
import com.aesoltec.afrowebserv.data.network.DhcpSiteDiffReport
import com.aesoltec.afrowebserv.data.network.DhcpStatus
import com.aesoltec.afrowebserv.data.network.LatencySource
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.NetworkDeviceType
import com.aesoltec.afrowebserv.data.network.NetworkInfo
import com.aesoltec.afrowebserv.data.network.PingTestSummary
import com.aesoltec.afrowebserv.data.network.ScanEvent
import com.aesoltec.afrowebserv.data.network.ScannedHost
import com.aesoltec.afrowebserv.data.network.ScannerEngine
import com.aesoltec.afrowebserv.data.network.WifiBand
import com.aesoltec.afrowebserv.data.network.WifiRealtimeScanner
import com.aesoltec.afrowebserv.data.network.WifiScanSnapshot
import com.aesoltec.afrowebserv.data.storage.IpScanSessionWithHosts
import com.aesoltec.afrowebserv.data.storage.SecureLocalStorageRepository
import com.aesoltec.afrowebserv.data.telemetry.FieldLogRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ScannerTab(val label: String) {
    MAP("Carte DHCP"),
    SUBNET("Sous-réseau"),
    WIFI("Wi-Fi Direct")
}

enum class TopologyLayoutMode(val label: String) {
    RADIAL("Carte Étoile"),
    GROUPED("Par Type")
}

enum class ScannerFilter(val label: String) {
    ALL("Tous"),
    ROGUE_DHCP("Rogue DHCP"),
    DHCP_CAPABLE("DHCP possible"),
    MIKROTIK("MikroTik"),
    PINGABLE("Ping OK"),
    PORTS("Ports ouverts")
}

data class ScannerUiState(
    val activeTab: ScannerTab = ScannerTab.MAP,
    val layoutMode: TopologyLayoutMode = TopologyLayoutMode.RADIAL,
    val startIp: String = "",
    val endIp: String = "",
    val subnets: List<NetworkInfo> = emptyList(),
    val selectedFilter: ScannerFilter = ScannerFilter.ALL,
    val searchQuery: String = "",
    val hosts: List<ScannedHost> = emptyList(),
    val isScanning: Boolean = false,
    val isEnriching: Boolean = false,
    val progress: Float = 0f,
    val completedCount: Int = 0,
    val totalCount: Int = 0,
    val statusMessage: String = "Sélectionnez un sous-réseau Wi-Fi/LAN puis lancez le scan.",
    val arpRestricted: Boolean = false,
    val extendedPortScan: Boolean = false,
    val pingingHostIp: String? = null,
    val lastRePingText: String? = null,
    val lastPingSummary: PingTestSummary? = null,
    val wolFeedback: String? = null,
    // DHCP & Rogue detection state
    val dhcpContext: ActiveDhcpContext = ActiveDhcpContext(),
    val manualAuthorizedDhcpIps: Set<String> = emptySet(),
    val manualRogueDhcpIps: Set<String> = emptySet(),
    // Real-time Wi-Fi scanner state
    val wifiSnapshot: WifiScanSnapshot = WifiScanSnapshot(),
    val wifiRssiHistory: List<Int> = emptyList(),
    val wifiBandFilter: WifiBand = WifiBand.ALL,
    val isWifiLive: Boolean = true,
    val wifiScanTick: Int = 0,
    val lastDiffReport: DhcpSiteDiffReport? = null,
    val loggedSecurityEventsCount: Int = 0
) {
    val rogueDhcpCount: Int get() = hosts.count { it.dhcpStatus == DhcpStatus.ROGUE_UNAUTHORIZED }
    val dhcpCapableCount: Int get() = hosts.count { it.dhcpStatus == DhcpStatus.CAPABLE_IDLE }
    val authorizedDhcpCount: Int get() = hosts.count { it.dhcpStatus == DhcpStatus.AUTHORIZED }

    val filteredHosts: List<ScannedHost>
        get() {
            val q = searchQuery.trim().lowercase(Locale.ROOT)
            return hosts.filter { h ->
                val matchesFilter = when (selectedFilter) {
                    ScannerFilter.ALL -> true
                    ScannerFilter.ROGUE_DHCP -> h.dhcpStatus == DhcpStatus.ROGUE_UNAUTHORIZED
                    ScannerFilter.DHCP_CAPABLE -> h.dhcpStatus == DhcpStatus.CAPABLE_IDLE
                    ScannerFilter.MIKROTIK -> h.isMikroTik
                    ScannerFilter.PINGABLE -> h.ping
                    ScannerFilter.PORTS -> h.ports.isNotEmpty()
                }
                val matchesQuery = q.isEmpty() ||
                    h.ip.lowercase(Locale.ROOT).contains(q) ||
                    h.mac.lowercase(Locale.ROOT).contains(q) ||
                    h.name.lowercase(Locale.ROOT).contains(q) ||
                    h.vendor.lowercase(Locale.ROOT).contains(q) ||
                    h.os.lowercase(Locale.ROOT).contains(q) ||
                    h.deviceType.label.lowercase(Locale.ROOT).contains(q) ||
                    h.dhcpNote.lowercase(Locale.ROOT).contains(q) ||
                    h.portsString.contains(q)
                matchesFilter && matchesQuery
            }
        }

    val filteredWifiAps
        get() = wifiSnapshot.accessPoints.filter { ap ->
            wifiBandFilter == WifiBand.ALL || ap.band == wifiBandFilter
        }
}

class ScannerViewModel(application: Application) : AndroidViewModel(application) {
    private val scannerEngine = ScannerEngine(application)
    private val wifiScanner = WifiRealtimeScanner(application)
    private val storageRepository = SecureLocalStorageRepository.getInstance(application)
    private val fieldLogRepo = FieldLogRepository.getInstance(application)
    private val loggedEvilTwinKeys = mutableSetOf<String>()
    private var scanJob: Job? = null
    private var wifiLoopJob: Job? = null
    private var scanStartedAtMs: Long = 0L

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    val scanHistory: StateFlow<List<IpScanSessionWithHosts>> =
        storageRepository.observeScanSessions(limit = 30)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val dhcpPrefs = application.getSharedPreferences("afrowebserv_dhcp_overrides", Context.MODE_PRIVATE)

    init {
        viewModelScope.launch {
            val (nets, prefix, baseDhcp, initialWifi) = withContext(Dispatchers.IO) {
                val n = NetsUtil.getLocalNetworks()
                val p = NetsUtil.getPrimaryPrefix()
                val d = DhcpRogueDetector.readActiveDhcpContext(application)
                val w = wifiScanner.readSnapshot(triggerActiveScan = false)
                Tuple4(n, p, d, w)
            }
            val netKey = networkOverrideKey(baseDhcp, initialWifi)
            val legacyKey = legacyNetworkOverrideKey(baseDhcp, initialWifi)
            val savedAuth = (dhcpPrefs.getStringSet("auth_$netKey", null)
                ?: dhcpPrefs.getStringSet("auth_$legacyKey", emptySet())).orEmpty().toSet()
            val savedRogue = (dhcpPrefs.getStringSet("rogue_$netKey", null)
                ?: dhcpPrefs.getStringSet("rogue_$legacyKey", emptySet())).orEmpty().toSet()
            _uiState.update {
                it.copy(
                    subnets = nets,
                    startIp = if (prefix != null) "${prefix}1" else "",
                    endIp = if (prefix != null) "${prefix}254" else "",
                    dhcpContext = baseDhcp,
                    manualAuthorizedDhcpIps = savedAuth,
                    manualRogueDhcpIps = savedRogue,
                    wifiSnapshot = initialWifi,
                    wifiRssiHistory = if (initialWifi.connected.isConnected) {
                        listOf(initialWifi.connected.rssiDbm)
                    } else emptyList()
                )
            }
            if (_uiState.value.activeTab == ScannerTab.WIFI && _uiState.value.isWifiLive) {
                startWifiRealtimeLoop()
            }
        }
    }

    private data class Tuple4<A, B, C, D>(val a: A, val b: B, val c: C, val d: D)

    private fun networkOverrideKey(dhcp: ActiveDhcpContext, wifi: WifiScanSnapshot): String {
        val bssidPart = wifi.connected.bssid.replace(":", "").takeLast(6)
        val raw = "${wifi.connected.ssid.ifBlank { "lan" }}_${bssidPart}_${dhcp.gatewayIp.orEmpty()}"
        return raw.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }

    private fun legacyNetworkOverrideKey(dhcp: ActiveDhcpContext, wifi: WifiScanSnapshot): String {
        val raw = "${wifi.connected.ssid.ifBlank { "lan" }}_${dhcp.gatewayIp.orEmpty()}"
        return raw.replace(Regex("[^A-Za-z0-9._-]"), "_")
    }

    private fun persistDhcpOverrides(state: ScannerUiState) {
        val netKey = networkOverrideKey(state.dhcpContext, state.wifiSnapshot)
        dhcpPrefs.edit()
            .putStringSet("auth_$netKey", state.manualAuthorizedDhcpIps.toSet())
            .putStringSet("rogue_$netKey", state.manualRogueDhcpIps.toSet())
            .apply()
    }

    fun selectTab(tab: ScannerTab) {
        _uiState.update { it.copy(activeTab = tab) }
        if (tab == ScannerTab.WIFI) {
            refreshWifiNow(triggerActiveScan = true)
            if (_uiState.value.isWifiLive) {
                startWifiRealtimeLoop()
            }
        } else {
            wifiLoopJob?.cancel()
            wifiLoopJob = null
        }
    }

    fun toggleLayoutMode() {
        _uiState.update {
            it.copy(
                layoutMode = if (it.layoutMode == TopologyLayoutMode.RADIAL) {
                    TopologyLayoutMode.GROUPED
                } else {
                    TopologyLayoutMode.RADIAL
                }
            )
        }
    }

    fun setWifiBandFilter(band: WifiBand) {
        _uiState.update { it.copy(wifiBandFilter = band) }
    }

    fun toggleWifiLive() {
        val enable = !_uiState.value.isWifiLive
        _uiState.update { it.copy(isWifiLive = enable) }
        if (enable && _uiState.value.activeTab == ScannerTab.WIFI) {
            startWifiRealtimeLoop()
        } else {
            wifiLoopJob?.cancel()
            wifiLoopJob = null
        }
    }

    fun refreshWifiNow(triggerActiveScan: Boolean = true) {
        viewModelScope.launch {
            val (snap, dhcpCtx) = withContext(Dispatchers.IO) {
                wifiScanner.readSnapshot(triggerActiveScan = triggerActiveScan) to
                    DhcpRogueDetector.readActiveDhcpContext(getApplication())
            }
            _uiState.update { state ->
                val updatedHistory = if (snap.connected.isConnected) {
                    (state.wifiRssiHistory + snap.connected.rssiDbm).takeLast(32)
                } else {
                    state.wifiRssiHistory
                }
                state.copy(
                    wifiSnapshot = snap,
                    wifiRssiHistory = updatedHistory,
                    dhcpContext = if (state.hosts.isEmpty()) dhcpCtx else state.dhcpContext,
                    wifiScanTick = state.wifiScanTick + 1
                )
            }
            archiveMixedSsidEvents(snap, dhcpCtx)
        }
    }

    private fun archiveMixedSsidEvents(snap: WifiScanSnapshot, dhcpCtx: ActiveDhcpContext) {
        val suspects = snap.accessPoints.filter { it.isDuplicateSsidWarning }
        if (suspects.isEmpty()) return
        val newSuspects = suspects.filter { loggedEvilTwinKeys.add("${it.ssid}|${it.bssid}") }
        if (newSuspects.isEmpty()) return
        val siteId = "wifi_${networkOverrideKey(dhcpCtx, snap)}"
        val siteLabel = snap.connected.ssid.ifBlank { "Scan Wi-Fi" }
        _uiState.update { it.copy(loggedSecurityEventsCount = it.loggedSecurityEventsCount + newSuspects.size) }
        viewModelScope.launch(Dispatchers.IO) {
            newSuspects.forEach { ap ->
                runCatching {
                    fieldLogRepo.logSecurityEvent(
                        siteId = siteId,
                        siteName = siteLabel,
                        eventType = "EVIL_TWIN_SSID",
                        targetHost = ap.ssid,
                        macOrBssid = ap.bssid,
                        channel = ap.channel,
                        summary = "SSID mixte détecté « ${ap.ssid} » (${ap.security}, ${ap.rssiDbm} dBm, CH ${ap.channel})",
                        extraDetails = mapOf(
                            "security" to ap.security,
                            "band" to ap.band.label,
                            "bssid" to ap.bssid,
                            "rssiDbm" to ap.rssiDbm.toString()
                        )
                    )
                }
            }
        }
    }

    private fun startWifiRealtimeLoop() {
        wifiLoopJob?.cancel()
        wifiLoopJob = viewModelScope.launch {
            var tick = 0
            while (isActive && _uiState.value.isWifiLive && _uiState.value.activeTab == ScannerTab.WIFI) {
                // Trigger active OS scan every 15s (respects Android throttle), poll RSSI every 2.5s
                val triggerOsScan = (tick % 6 == 0)
                val snap = withContext(Dispatchers.IO) {
                    wifiScanner.readSnapshot(triggerActiveScan = triggerOsScan)
                }
                _uiState.update { state ->
                    val updatedHistory = if (snap.connected.isConnected) {
                        (state.wifiRssiHistory + snap.connected.rssiDbm).takeLast(32)
                    } else {
                        state.wifiRssiHistory
                    }
                    state.copy(
                        wifiSnapshot = snap,
                        wifiRssiHistory = updatedHistory,
                        wifiScanTick = state.wifiScanTick + 1
                    )
                }
                tick++
                delay(2500L)
            }
        }
    }

    fun refreshSubnets() {
        viewModelScope.launch {
            val (nets, baseDhcp) = withContext(Dispatchers.IO) {
                NetsUtil.getLocalNetworks() to DhcpRogueDetector.readActiveDhcpContext(getApplication())
            }
            _uiState.update { it.copy(subnets = nets, dhcpContext = baseDhcp) }
            refreshWifiNow(triggerActiveScan = false)
        }
    }

    fun selectSubnet(net: NetworkInfo) {
        val baseIp = net.subnet.substringBefore('/')
        val prefixLen = net.subnet.substringAfter('/', "24").toIntOrNull()?.coerceIn(1, 30) ?: 24
        val ipInt = NetsUtil.ipv4ToInt(baseIp)
        val (start, end) = if (ipInt != null) {
            val scanPrefix = prefixLen.coerceAtLeast(24)
            val mask = -1 shl (32 - scanPrefix)
            val ref = NetsUtil.ipv4ToInt(net.ip) ?: ipInt
            val netStart = (ref and mask) + 1
            val netEnd = (ref or mask.inv()) - 1
            fun fmt(v: Int) = "${(v ushr 24) and 255}.${(v ushr 16) and 255}.${(v ushr 8) and 255}.${v and 255}"
            fmt(netStart) to fmt(netEnd)
        } else {
            val prefix = baseIp.substringBeforeLast('.') + "."
            "${prefix}1" to "${prefix}254"
        }
        _uiState.update {
            it.copy(
                startIp = start,
                endIp = end,
                statusMessage = "Plage calée sur ${net.interfaceName} (${net.subnet})"
            )
        }
    }

    fun updateStartIp(value: String) {
        _uiState.update { it.copy(startIp = value) }
    }

    fun updateEndIp(value: String) {
        _uiState.update { it.copy(endIp = value) }
    }

    fun updateFilter(filter: ScannerFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun updateSearchQuery(query: String) {
        _uiState.update { it.copy(searchQuery = query) }
    }

    fun togglePortScanDepth() {
        _uiState.update { it.copy(extendedPortScan = !it.extendedPortScan) }
    }

    fun markDhcpAsAuthorized(ip: String) {
        var snapshotState: ScannerUiState? = null
        _uiState.update { state ->
            val newAuth = state.manualAuthorizedDhcpIps + ip
            val newRogue = state.manualRogueDhcpIps - ip
            reclassifyState(state.copy(manualAuthorizedDhcpIps = newAuth, manualRogueDhcpIps = newRogue))
                .also {
                    persistDhcpOverrides(it)
                    snapshotState = it
                }
        }
        snapshotState?.let { logManualDhcpOverride(it, ip, "OVERRIDE_ALLOW_DHCP", "Dérogation technicien : serveur DHCP autorisé ($ip)") }
    }

    fun markDhcpAsRogue(ip: String) {
        var snapshotState: ScannerUiState? = null
        _uiState.update { state ->
            val newRogue = state.manualRogueDhcpIps + ip
            val newAuth = state.manualAuthorizedDhcpIps - ip
            reclassifyState(state.copy(manualAuthorizedDhcpIps = newAuth, manualRogueDhcpIps = newRogue))
                .also {
                    persistDhcpOverrides(it)
                    snapshotState = it
                }
        }
        snapshotState?.let { logManualDhcpOverride(it, ip, "OVERRIDE_MARK_ROGUE", "Dérogation technicien : serveur DHCP marqué Rogue ($ip)") }
    }

    fun resetDhcpOverride(ip: String) {
        var snapshotState: ScannerUiState? = null
        _uiState.update { state ->
            val newRogue = state.manualRogueDhcpIps - ip
            val newAuth = state.manualAuthorizedDhcpIps - ip
            reclassifyState(state.copy(manualAuthorizedDhcpIps = newAuth, manualRogueDhcpIps = newRogue))
                .also {
                    persistDhcpOverrides(it)
                    snapshotState = it
                }
        }
        snapshotState?.let { logManualDhcpOverride(it, ip, "OVERRIDE_RESET_DHCP", "Dérogation technicien réinitialisée ($ip)") }
    }

    private fun logManualDhcpOverride(state: ScannerUiState, ip: String, eventType: String, summary: String) {
        val host = state.hosts.firstOrNull { it.ip == ip }
        val siteId = "lan_${networkOverrideKey(state.dhcpContext, state.wifiSnapshot)}"
        val siteName = state.wifiSnapshot.connected.ssid.ifBlank { state.dhcpContext.gatewayIp ?: "LAN" }
        _uiState.update { it.copy(loggedSecurityEventsCount = it.loggedSecurityEventsCount + 1) }
        viewModelScope.launch(Dispatchers.IO) {
            runCatching {
                fieldLogRepo.logSecurityEvent(
                    siteId = siteId,
                    siteName = siteName,
                    eventType = eventType,
                    targetHost = ip,
                    macOrBssid = host?.mac.orEmpty(),
                    channel = state.wifiSnapshot.connected.channel.takeIf { it > 0 },
                    summary = summary,
                    extraDetails = mapOf(
                        "gateway" to state.dhcpContext.gatewayIp.orEmpty(),
                        "ssid" to state.wifiSnapshot.connected.ssid,
                        "vendor" to host?.vendor.orEmpty()
                    )
                )
            }
        }
    }

    fun compareCurrentWithSession(baseline: IpScanSessionWithHosts) {
        val diff = DhcpSiteDiffEngine.computeDiff(baseline, _uiState.value.hosts)
        _uiState.update { it.copy(lastDiffReport = diff) }
    }

    fun clearDiffReport() {
        _uiState.update { it.copy(lastDiffReport = null) }
    }

    private fun reclassifyState(state: ScannerUiState): ScannerUiState {
        val updatedHosts = state.hosts.map { host ->
            val (type, dStatus, dNote) = DeviceTaxonomy.classifyHost(
                host = host,
                authorizedDhcpIps = state.dhcpContext.authorizedServerIps,
                confirmedActiveDhcpServers = state.dhcpContext.confirmedActiveServers,
                gatewayIp = state.dhcpContext.gatewayIp,
                manualRogueIps = state.manualRogueDhcpIps,
                manualAuthorizedIps = state.manualAuthorizedDhcpIps
            )
            host.copy(deviceType = type, dhcpStatus = dStatus, dhcpNote = dNote)
        }
        return state.copy(hosts = updatedHosts)
    }

    fun startScan() {
        if (_uiState.value.isScanning) return
        val start = _uiState.value.startIp.trim()
        val end = _uiState.value.endIp.trim()
        val extended = _uiState.value.extendedPortScan
        scanStartedAtMs = System.currentTimeMillis()

        scanJob?.cancel()
        _uiState.update {
            it.copy(
                hosts = emptyList(),
                isScanning = true,
                isEnriching = false,
                progress = 0f,
                completedCount = 0,
                totalCount = 0,
                arpRestricted = false,
                statusMessage = if (extended) {
                    "Découverte MNDP + DHCP + ICMP + 32 ports TCP…"
                } else {
                    "Découverte MNDP + DHCP + ICMP + 17 ports TCP…"
                }
            )
        }

        scanJob = viewModelScope.launch {
            try {
                scannerEngine.scanRangeFlow(start, end, extendedPortScan = extended).collect { event ->
                    when (event) {
                        is ScanEvent.Progress -> {
                            val pct = if (event.total > 0) event.completed.toFloat() / event.total else 0f
                            _uiState.update { state ->
                                state.copy(
                                    hosts = event.hosts,
                                    progress = pct,
                                    completedCount = event.completed,
                                    totalCount = event.total,
                                    statusMessage = "Analyse : ${event.completed}/${event.total} adresses · ${event.hosts.size} appareil(s)"
                                )
                            }
                        }
                        is ScanEvent.Enriching -> {
                            _uiState.update {
                                it.copy(
                                    hosts = event.hosts,
                                    isEnriching = true,
                                    progress = 1f,
                                    statusMessage = "Audit DHCP/Rogue, ARP, UPnP et base OUI…"
                                )
                            }
                        }
                        is ScanEvent.Completed -> {
                            var persistedSummary = ""
                            var persistedHosts: List<ScannedHost> = emptyList()
                            var persistedDhcpCtx = event.dhcpContext
                            _uiState.update { state ->
                                val temp = state.copy(
                                    hosts = event.hosts,
                                    dhcpContext = event.dhcpContext,
                                    isScanning = false,
                                    isEnriching = false,
                                    progress = 1f,
                                    arpRestricted = event.arpRestricted
                                )
                                val finalState = reclassifyState(temp)
                                val rogueCount = finalState.rogueDhcpCount
                                val capCount = finalState.dhcpCapableCount
                                val mtCount = finalState.hosts.count { it.isMikroTik }
                                val summary = buildString {
                                    append("${finalState.hosts.size} appareil(s)")
                                    if (mtCount > 0) append(" · $mtCount MikroTik")
                                    if (rogueCount > 0) append(" · ⚠ $rogueCount ROGUE DHCP")
                                    else if (capCount > 0) append(" · $capCount DHCP possible")
                                }
                                persistedSummary = summary
                                persistedHosts = finalState.hosts
                                persistedDhcpCtx = finalState.dhcpContext
                                finalState.copy(statusMessage = summary)
                            }
                            val elapsed = (System.currentTimeMillis() - scanStartedAtMs).coerceAtLeast(0L)
                            val matchingSubnet = _uiState.value.subnets.firstOrNull { net ->
                                NetsUtil.isIpInCidr(start, net.subnet)
                            }?.subnet.orEmpty()
                            val prevSession = scanHistory.value.firstOrNull {
                                (matchingSubnet.isNotBlank() && it.session.subnetCidr == matchingSubnet) ||
                                    it.session.startIp == start
                            } ?: scanHistory.value.firstOrNull()
                            val diff = prevSession?.let { DhcpSiteDiffEngine.computeDiff(it, persistedHosts) }
                            val rogues = persistedHosts.filter { it.dhcpStatus == DhcpStatus.ROGUE_UNAUTHORIZED }
                            if (diff != null || rogues.isNotEmpty()) {
                                _uiState.update {
                                    it.copy(
                                        lastDiffReport = diff,
                                        loggedSecurityEventsCount = it.loggedSecurityEventsCount + rogues.size
                                    )
                                }
                            }
                            val currentWifi = _uiState.value.wifiSnapshot
                            val siteId = "lan_${networkOverrideKey(persistedDhcpCtx, currentWifi)}"
                            val siteLabel = currentWifi.connected.ssid.ifBlank { persistedDhcpCtx.gatewayIp ?: matchingSubnet.ifBlank { "LAN" } }
                            viewModelScope.launch(Dispatchers.IO) {
                                runCatching {
                                    storageRepository.recordIpScan(
                                        startIp = start,
                                        endIp = end,
                                        subnetCidr = matchingSubnet,
                                        dhcpContext = persistedDhcpCtx,
                                        hosts = persistedHosts,
                                        extendedPortScan = extended,
                                        arpRestricted = event.arpRestricted,
                                        durationMs = elapsed,
                                        summary = persistedSummary
                                    )
                                }
                                rogues.forEach { r ->
                                    runCatching {
                                        fieldLogRepo.logSecurityEvent(
                                            siteId = siteId,
                                            siteName = siteLabel,
                                            eventType = "ROGUE_DHCP",
                                            targetHost = r.ip,
                                            macOrBssid = r.mac,
                                            channel = currentWifi.connected.channel.takeIf { it > 0 },
                                            summary = "Serveur Rogue DHCP détecté : ${r.ip} (${r.vendor.ifBlank { r.mac.ifBlank { "MAC inconnue" } }}) — ${r.dhcpNote}",
                                            extraDetails = mapOf(
                                                "gateway" to persistedDhcpCtx.gatewayIp.orEmpty(),
                                                "subnet" to matchingSubnet,
                                                "vendor" to r.vendor,
                                                "note" to r.dhcpNote
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update {
                    it.copy(
                        isScanning = false,
                        isEnriching = false,
                        statusMessage = "Erreur : ${e.message ?: "plage IP invalide"}"
                    )
                }
            }
        }
    }

    fun stopScan() {
        scanJob?.cancel()
        scanJob = null
        _uiState.update {
            it.copy(
                isScanning = false,
                isEnriching = false,
                statusMessage = "Scan interrompu (${it.hosts.size} appareil(s) conservés)."
            )
        }
    }

    fun rePingHost(ip: String, burstCount: Int = 4) {
        _uiState.update { it.copy(pingingHostIp = ip, lastRePingText = null, lastPingSummary = null) }
        viewModelScope.launch {
            val summary = scannerEngine.runMultiPingTest(ip, count = burstCount)
            _uiState.update { state ->
                val updatedHosts = state.hosts.map { host ->
                    if (host.ip == ip) {
                        val avg = summary.avgMs
                        host.copy(
                            ping = avg != null,
                            latencyMs = avg ?: host.latencyMs,
                            latencySource = if (avg != null && host.latencySource == LatencySource.NONE) LatencySource.ICMP else host.latencySource,
                            pingHistoryMs = if (summary.samplesMs.isNotEmpty()) (host.pingHistoryMs + summary.samplesMs).takeLast(12) else host.pingHistoryMs,
                            packetLossPct = summary.packetLossPct
                        )
                    } else host
                }
                val text = if (summary.avgMs != null) {
                    val avgStr = if (summary.avgMs < 10.0) String.format(Locale.ROOT, "%.1f", summary.avgMs) else String.format(Locale.ROOT, "%.0f", summary.avgMs)
                    val jitStr = summary.jitterMs?.let { String.format(Locale.ROOT, "%.1f", it) } ?: "0"
                    "Moy: $avgStr ms · Jitter: $jitStr ms · Pertes: ${summary.packetLossPct}%"
                } else {
                    "Aucune réponse ICMP/TCP reçue (100% perte)"
                }
                state.copy(
                    hosts = updatedHosts,
                    pingingHostIp = null,
                    lastRePingText = text,
                    lastPingSummary = summary
                )
            }
        }
    }

    fun sendWakeOnLan(mac: String, ip: String) {
        val matchingNet = _uiState.value.subnets.firstOrNull { net ->
            val netIp = net.subnet.substringBefore('/')
            val prefixLen = net.subnet.substringAfter('/', "24").toIntOrNull()?.coerceIn(1, 32) ?: 24
            val maskInt = if (prefixLen == 32) -1 else -1 shl (32 - prefixLen)
            val maskStr = "${(maskInt ushr 24) and 255}.${(maskInt ushr 16) and 255}.${(maskInt ushr 8) and 255}.${maskInt and 255}"
            NetsUtil.isIpInSubnet(ip, netIp, maskStr)
        }
        val broadcast = matchingNet?.broadcast
            ?: NetsUtil.computeBroadcastAddress(ip, _uiState.value.dhcpContext.netmask)
            ?: "255.255.255.255"
        viewModelScope.launch {
            val ok = scannerEngine.sendWakeOnLan(mac, broadcast)
            _uiState.update {
                it.copy(
                    wolFeedback = if (ok) "Paquet magique Wake-on-LAN envoyé à $mac" else "Échec d'envoi Wake-on-LAN"
                )
            }
        }
    }

    fun clearWolFeedback() {
        _uiState.update { it.copy(wolFeedback = null) }
    }

    fun clearRePingText() {
        _uiState.update { it.copy(lastRePingText = null, lastPingSummary = null) }
    }

    fun exportData(format: String): String {
        return scannerEngine.exportData(_uiState.value.filteredHosts, format)
    }

    fun restoreScanSession(sessionWithHosts: IpScanSessionWithHosts) {
        val s = sessionWithHosts.session
        val restoredHosts = sessionWithHosts.hosts.mapIndexed { idx, h ->
            val devType = runCatching { NetworkDeviceType.valueOf(h.deviceType) }
                .getOrDefault(NetworkDeviceType.UNKNOWN)
            val dStatus = runCatching { DhcpStatus.valueOf(h.dhcpStatus) }
                .getOrDefault(DhcpStatus.NONE)
            val ports = h.openPortsCsv.split(',')
                .mapNotNull { it.trim().toIntOrNull() }
            ScannedHost(
                key = idx.toLong() + 1L,
                ip = h.ipAddress,
                name = h.hostName,
                mac = h.macAddress,
                vendor = h.vendor,
                ports = ports,
                os = h.osGuess,
                upnp = h.upnpInfo,
                ping = h.latencyMs != null || h.packetLossPct < 100,
                ttl = h.ttl,
                latencyMs = h.latencyMs,
                latencySource = if (h.latencyMs != null) LatencySource.ICMP else LatencySource.NONE,
                isMikroTik = h.isMikroTik,
                mndpInfo = h.mndpInfo,
                deviceType = devType,
                dhcpStatus = dStatus,
                dhcpNote = h.dhcpNote,
                isGateway = h.isGateway,
                isLocalDevice = h.isLocalDevice,
                signalDbm = h.signalDbm,
                packetLossPct = h.packetLossPct
            )
        }
        val dateLabel = SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(Date(s.scannedAtMs))
        _uiState.update {
            it.copy(
                startIp = s.startIp,
                endIp = s.endIp,
                hosts = restoredHosts,
                isScanning = false,
                isEnriching = false,
                progress = 1f,
                arpRestricted = s.arpRestricted,
                statusMessage = "Archive du $dateLabel · ${s.summary}"
            )
        }
    }

    fun deleteScanSession(sessionId: Long) {
        viewModelScope.launch {
            runCatching { storageRepository.deleteScanSession(sessionId) }
        }
    }

    fun clearScanHistory() {
        viewModelScope.launch {
            runCatching { storageRepository.clearScanHistory() }
        }
    }

    override fun onCleared() {
        scanJob?.cancel()
        wifiLoopJob?.cancel()
        super.onCleared()
    }
}
