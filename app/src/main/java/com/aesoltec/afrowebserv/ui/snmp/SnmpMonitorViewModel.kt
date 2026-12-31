package com.aesoltec.afrowebserv.ui.snmp

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.ScannerEngine
import com.aesoltec.afrowebserv.data.network.SnmpClient
import com.aesoltec.afrowebserv.data.network.SnmpDeviceRole
import com.aesoltec.afrowebserv.data.network.SnmpDiscoveryHit
import com.aesoltec.afrowebserv.data.network.SnmpMonitorStore
import com.aesoltec.afrowebserv.data.network.SnmpSnapshot
import com.aesoltec.afrowebserv.data.network.SnmpThresholdAlert
import com.aesoltec.afrowebserv.data.network.SnmpThresholdMonitor
import com.aesoltec.afrowebserv.data.network.SnmpVersion
import com.aesoltec.afrowebserv.data.network.SnmpWatchedDevice
import com.aesoltec.afrowebserv.data.telemetry.FieldLogRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.util.UUID

data class SnmpDeviceSeries(
    val cpuPct: List<Int> = emptyList(),
    val memPct: List<Int> = emptyList(),
    val rxMbps: List<Double> = emptyList(),
    val txMbps: List<Double> = emptyList()
)

data class SnmpMonitorUiState(
    val devices: List<SnmpWatchedDevice> = emptyList(),
    val snapshots: Map<String, SnmpSnapshot> = emptyMap(),
    val histories: Map<String, SnmpDeviceSeries> = emptyMap(),
    val selectedHost: String? = null,
    val isPolling: Boolean = false,
    val isLive: Boolean = false,
    val pollIntervalSec: Int = 5,
    val isDiscovering: Boolean = false,
    val discoveryProgressText: String = "",
    val discoveryHits: List<SnmpDiscoveryHit> = emptyList(),
    val statusNotice: String? = null,
    val activeAlerts: List<SnmpThresholdAlert> = emptyList(),
    val autoLogAlertsToRoom: Boolean = true,
    val loggedAlertsCount: Int = 0
) {
    val onlineCount: Int get() = devices.count { snapshots[it.host]?.reachable == true }
    val avgCpuPct: Int
        get() {
            val online = devices.mapNotNull { snapshots[it.host]?.takeIf { s -> s.reachable }?.cpuLoadAvg }
            return if (online.isEmpty()) 0 else online.average().toInt()
        }
    val avgMemPct: Int
        get() {
            val online = devices.mapNotNull { snapshots[it.host]?.takeIf { s -> s.reachable && s.memTotalBytes > 0L }?.memUsedPct }
            return if (online.isEmpty()) 0 else online.average().toInt()
        }
    val aggregateRxMbps: Double
        get() = devices.sumOf { snapshots[it.host]?.takeIf { s -> s.reachable }?.totalRxMbps ?: 0.0 }
    val aggregateTxMbps: Double
        get() = devices.sumOf { snapshots[it.host]?.takeIf { s -> s.reachable }?.totalTxMbps ?: 0.0 }
}

class SnmpMonitorViewModel(application: Application) : AndroidViewModel(application) {

    private val _uiState = MutableStateFlow(SnmpMonitorUiState())
    val uiState: StateFlow<SnmpMonitorUiState> = _uiState.asStateFlow()

    private var liveJob: Job? = null
    private var discoveryJob: Job? = null
    private val maxHistoryPoints = 30
    private val fieldLogRepo = FieldLogRepository.getInstance(application)
    private var alertStreaks: Map<String, Int> = emptyMap()

    init {
        val loaded = SnmpMonitorStore.loadDevices(application)
        val interval = SnmpMonitorStore.loadPollIntervalSec(application)
        _uiState.update {
            it.copy(
                devices = loaded,
                pollIntervalSec = interval,
                selectedHost = loaded.firstOrNull()?.host
            )
        }
    }

    fun initializeWithHost(initialHost: String) {
        val clean = initialHost.trim()
        if (clean.isEmpty()) return
        val existing = _uiState.value.devices.firstOrNull { it.host == clean }
        if (existing == null) {
            addOrUpdateDevice(
                SnmpWatchedDevice(
                    id = "snmp_${UUID.randomUUID().toString().take(8)}",
                    label = clean,
                    host = clean
                )
            )
        } else {
            _uiState.update { it.copy(selectedHost = existing.host) }
        }
    }

    fun selectDevice(host: String) {
        _uiState.update { it.copy(selectedHost = host) }
    }

    fun setPollInterval(seconds: Int) {
        val safe = seconds.coerceIn(3, 60)
        SnmpMonitorStore.savePollIntervalSec(getApplication(), safe)
        _uiState.update { it.copy(pollIntervalSec = safe) }
    }

    fun toggleAutoLogAlerts() {
        _uiState.update { it.copy(autoLogAlertsToRoom = !it.autoLogAlertsToRoom) }
    }

    private fun processThresholdsForPoll(
        results: List<Pair<String, SnmpSnapshot>>
    ) {
        val devicesByHost = _uiState.value.devices.associateBy { it.host }
        var streaks = alertStreaks
        val newlyTriggeredAll = mutableListOf<SnmpThresholdAlert>()
        val updatedActiveByHost = _uiState.value.activeAlerts.groupBy { it.host }.toMutableMap()

        results.forEach { (host, snap) ->
            val label = devicesByHost[host]?.label ?: snap.sysName.ifBlank { host }
            val eval = SnmpThresholdMonitor.evaluate(
                host = host,
                deviceLabel = label,
                snapshot = snap,
                previousStreaks = streaks
            )
            streaks = eval.updatedStreaks
            if (eval.activeAlerts.isEmpty()) {
                updatedActiveByHost.remove(host)
            } else {
                updatedActiveByHost[host] = eval.activeAlerts
            }
            newlyTriggeredAll += eval.newlyTriggeredAlerts
        }

        alertStreaks = streaks
        val mergedActive = updatedActiveByHost.values.flatten()
            .sortedByDescending { it.severity == com.aesoltec.afrowebserv.data.network.SnmpAlertSeverity.CRITICAL }

        val shouldLog = _uiState.value.autoLogAlertsToRoom && newlyTriggeredAll.isNotEmpty()
        _uiState.update { state ->
            state.copy(
                activeAlerts = mergedActive,
                loggedAlertsCount = if (shouldLog) state.loggedAlertsCount + newlyTriggeredAll.size else state.loggedAlertsCount,
                statusNotice = if (shouldLog) {
                    "${newlyTriggeredAll.size} alerte(s) SNMP archivée(s) dans le journal Room."
                } else state.statusNotice
            )
        }

        if (shouldLog) {
            val snapsByHost = results.toMap()
            viewModelScope.launch(Dispatchers.IO) {
                newlyTriggeredAll.forEach { alert ->
                    val snap = snapsByHost[alert.host]
                    val iface = alert.interfaceName?.let { n -> snap?.interfaces?.firstOrNull { it.name == n } }
                    runCatching {
                        fieldLogRepo.logSnmpAlert(
                            siteId = "snmp_${alert.host}",
                            siteName = alert.deviceLabel,
                            targetHost = alert.host,
                            severity = alert.severity.label,
                            metric = alert.metric.label,
                            interfaceName = alert.interfaceName,
                            valueText = alert.valueText,
                            summary = alert.message,
                            rssiDbm = snap?.radioTelemetry?.rssiDbm,
                            errorRatePerSec = iface?.errorRatePerSec,
                            utilizationPct = iface?.utilizationPct
                        )
                    }
                }
            }
        }
    }

    fun addOrUpdateDevice(device: SnmpWatchedDevice) {
        val cleanHost = device.host.trim()
        if (cleanHost.isEmpty()) return
        val normalized = device.copy(
            label = device.label.trim().ifBlank { cleanHost },
            host = cleanHost,
            port = device.port.coerceIn(1, 65535),
            community = device.community.trim().ifBlank { "public" }
        )
        val updated = _uiState.value.devices
            .filterNot { it.id == normalized.id || it.host == normalized.host } + normalized
        SnmpMonitorStore.saveDevices(getApplication(), updated)
        _uiState.update {
            it.copy(
                devices = updated,
                selectedHost = it.selectedHost ?: normalized.host,
                statusNotice = "${normalized.label} (${normalized.host}) enregistré"
            )
        }
        pollSingle(normalized)
    }

    fun removeDevice(host: String) {
        val updated = _uiState.value.devices.filterNot { it.host == host }
        SnmpMonitorStore.saveDevices(getApplication(), updated)
        alertStreaks = alertStreaks.filterKeys { !it.startsWith("$host|") }
        _uiState.update { state ->
            state.copy(
                devices = updated,
                snapshots = state.snapshots - host,
                histories = state.histories - host,
                activeAlerts = state.activeAlerts.filterNot { it.host == host },
                selectedHost = if (state.selectedHost == host) updated.firstOrNull()?.host else state.selectedHost
            )
        }
    }

    fun importSavedSites() {
        val ctx = getApplication<Application>()
        val sites = MikhmonRepository(ctx).getSites().filter { it.ip.isNotBlank() }
        if (sites.isEmpty()) {
            _uiState.update { it.copy(statusNotice = "Aucun routeur enregistré à importer.") }
            return
        }
        val currentByHost = _uiState.value.devices.associateBy { it.host }.toMutableMap()
        var added = 0
        sites.forEach { s ->
            val ip = s.ip.trim()
            if (!currentByHost.containsKey(ip)) {
                currentByHost[ip] = SnmpWatchedDevice(
                    id = "snmp_site_${s.id}",
                    label = s.name.ifBlank { ip },
                    host = ip,
                    port = 161,
                    community = "public",
                    version = SnmpVersion.V2C,
                    roleHint = SnmpDeviceRole.ROUTER
                )
                added++
            }
        }
        val merged = currentByHost.values.toList()
        SnmpMonitorStore.saveDevices(ctx, merged)
        _uiState.update {
            it.copy(
                devices = merged,
                selectedHost = it.selectedHost ?: merged.firstOrNull()?.host,
                statusNotice = if (added > 0) "$added routeur(s) importé(s)" else "Tous les routeurs sont déjà suivis"
            )
        }
        if (added > 0) pollAll()
    }

    fun toggleLivePolling() {
        val next = !_uiState.value.isLive
        _uiState.update { it.copy(isLive = next) }
        if (next) startLiveLoop() else stopLiveLoop()
    }

    fun setScreenVisible(visible: Boolean) {
        if (visible && _uiState.value.isLive) startLiveLoop()
        else if (!visible) stopLiveLoop()
    }

    private fun startLiveLoop() {
        if (liveJob?.isActive == true) return
        liveJob = viewModelScope.launch {
            while (isActive && _uiState.value.isLive) {
                pollAll()
                delay(_uiState.value.pollIntervalSec * 1000L)
            }
        }
    }

    private fun stopLiveLoop() {
        liveJob?.cancel()
        liveJob = null
    }

    fun pollAll() {
        val devices = _uiState.value.devices.filter { it.enabled }
        if (devices.isEmpty() || _uiState.value.isPolling) return
        _uiState.update { it.copy(isPolling = true) }
        viewModelScope.launch {
            val prevMap = _uiState.value.snapshots
            val sem = Semaphore(6)
            val results = coroutineScope {
                devices.map { d ->
                    async(Dispatchers.IO) {
                        sem.withPermit {
                            d.host to SnmpClient.pollRouter(d.toConfig(), prevMap[d.host])
                        }
                    }
                }.awaitAll()
            }
            _uiState.update { state ->
                val newSnaps = state.snapshots.toMutableMap()
                val newHist = state.histories.toMutableMap()
                results.forEach { (host, snap) ->
                    newSnaps[host] = snap
                    if (snap.reachable) {
                        val h = newHist[host] ?: SnmpDeviceSeries()
                        newHist[host] = SnmpDeviceSeries(
                            cpuPct = (h.cpuPct + snap.cpuLoadAvg).takeLast(maxHistoryPoints),
                            memPct = (h.memPct + snap.memUsedPct).takeLast(maxHistoryPoints),
                            rxMbps = (h.rxMbps + snap.totalRxMbps).takeLast(maxHistoryPoints),
                            txMbps = (h.txMbps + snap.totalTxMbps).takeLast(maxHistoryPoints)
                        )
                    }
                }
                state.copy(
                    snapshots = newSnaps,
                    histories = newHist,
                    isPolling = false
                )
            }
            processThresholdsForPoll(results)
        }
    }

    fun pollSingle(device: SnmpWatchedDevice) {
        viewModelScope.launch {
            val prev = _uiState.value.snapshots[device.host]
            val snap = SnmpClient.pollRouter(device.toConfig(), prev)
            _uiState.update { state ->
                val newSnaps = state.snapshots + (device.host to snap)
                val newHist = state.histories.toMutableMap()
                if (snap.reachable) {
                    val h = newHist[device.host] ?: SnmpDeviceSeries()
                    newHist[device.host] = SnmpDeviceSeries(
                        cpuPct = (h.cpuPct + snap.cpuLoadAvg).takeLast(maxHistoryPoints),
                        memPct = (h.memPct + snap.memUsedPct).takeLast(maxHistoryPoints),
                        rxMbps = (h.rxMbps + snap.totalRxMbps).takeLast(maxHistoryPoints),
                        txMbps = (h.txMbps + snap.totalTxMbps).takeLast(maxHistoryPoints)
                    )
                }
                state.copy(snapshots = newSnaps, histories = newHist)
            }
            processThresholdsForPoll(listOf(device.host to snap))
        }
    }

    fun discoverSnmpDevices(
        community: String,
        version: SnmpVersion,
        port: Int = 161,
        fullSubnetSweep: Boolean = false
    ) {
        discoveryJob?.cancel()
        val safeComm = community.trim().ifBlank { "public" }
        _uiState.update {
            it.copy(
                isDiscovering = true,
                discoveryHits = emptyList(),
                discoveryProgressText = "Collecte des hôtes locaux (sites, passerelle, ARP)…"
            )
        }
        discoveryJob = viewModelScope.launch {
            val ctx = getApplication<Application>()
            val candidates = withContext(Dispatchers.IO) {
                val set = linkedSetOf<String>()
                // Saved routers
                MikhmonRepository(ctx).getSites().forEach {
                    if (it.ip.isNotBlank()) set.add(it.ip.trim())
                }
                // Gateway & primary subnet
                val devInfo = NetsUtil.getDeviceIpInfo()
                devInfo?.gatewayIp?.takeIf { it.isNotBlank() }?.let { set.add(it) }
                // Existing ARP table
                ScannerEngine(ctx).readArpNeighbors().keys.forEach { set.add(it) }
                // Optional CIDR-bounded sweep on active subnet (handles non-/24 CIDRs)
                if (fullSubnetSweep) {
                    val primary = NetsUtil.getPrimaryWifiNetwork()
                    if (primary != null) {
                        NetsUtil.enumerateCidrHosts(primary.subnet, maxHosts = 254).forEach { set.add(it) }
                    } else {
                        val prefix = NetsUtil.getPrimaryPrefix()
                        if (prefix != null) {
                            for (i in 1..254) set.add("$prefix$i")
                        }
                    }
                }
                set.toList()
            }

            if (candidates.isEmpty()) {
                _uiState.update {
                    it.copy(
                        isDiscovering = false,
                        discoveryProgressText = "Aucun sous-réseau actif détecté."
                    )
                }
                return@launch
            }

            val sem = Semaphore(if (fullSubnetSweep) 24 else 10)
            var doneCount = 0
            val hits = mutableListOf<SnmpDiscoveryHit>()

            coroutineScope {
                candidates.map { ip ->
                    async(Dispatchers.IO) {
                        sem.withPermit {
                            val hit = SnmpClient.probeSnmpHost(
                                host = ip,
                                port = port.coerceIn(1, 65535),
                                community = safeComm,
                                version = version,
                                timeoutMs = if (fullSubnetSweep) 650 else 950
                            )
                            synchronized(hits) {
                                doneCount++
                                if (hit != null) hits.add(hit)
                                val sorted = hits.sortedBy { it.host }
                                _uiState.update { st ->
                                    st.copy(
                                        discoveryProgressText = "Sonde SNMP $doneCount/${candidates.size} · ${sorted.size} trouvé(s)",
                                        discoveryHits = sorted
                                    )
                                }
                            }
                        }
                    }
                }.awaitAll()
            }

            _uiState.update {
                it.copy(
                    isDiscovering = false,
                    discoveryProgressText = "Découverte terminée : ${it.discoveryHits.size} équipement(s) SNMP actif(s)"
                )
            }
        }
    }

    private fun makeDeviceId(host: String): String =
        "snmp_" + host.trim().lowercase().replace(Regex("[^a-z0-9_-]"), "_")

    fun addDiscoveredHit(hit: SnmpDiscoveryHit) {
        addOrUpdateDevice(
            SnmpWatchedDevice(
                id = makeDeviceId(hit.host),
                label = hit.sysName.ifBlank { hit.host },
                host = hit.host,
                port = 161,
                community = hit.community,
                version = hit.version,
                roleHint = hit.role
            )
        )
    }

    fun addAllDiscoveredHits() {
        val hits = _uiState.value.discoveryHits
        if (hits.isEmpty()) return
        val existingByHost = _uiState.value.devices.associateBy { it.host }.toMutableMap()
        hits.forEach { hit ->
            val host = hit.host.trim()
            if (host.isNotEmpty() && !existingByHost.containsKey(host)) {
                existingByHost[host] = SnmpWatchedDevice(
                    id = makeDeviceId(host),
                    label = hit.sysName.ifBlank { host },
                    host = host,
                    port = 161,
                    community = hit.community,
                    version = hit.version,
                    roleHint = hit.role
                )
            }
        }
        val merged = existingByHost.values.toList()
        SnmpMonitorStore.saveDevices(getApplication(), merged)
        _uiState.update {
            it.copy(
                devices = merged,
                selectedHost = it.selectedHost ?: merged.firstOrNull()?.host,
                statusNotice = "${hits.size} équipement(s) SNMP synchronisé(s)"
            )
        }
        pollAll()
    }

    fun clearNotice() {
        _uiState.update { it.copy(statusNotice = null) }
    }

    override fun onCleared() {
        super.onCleared()
        stopLiveLoop()
        discoveryJob?.cancel()
    }
}
