package com.aesoltec.afrowebserv.ui.health

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.network.ScannerEngine
import com.aesoltec.afrowebserv.data.routeros.InterfaceTrafficSample
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import com.aesoltec.afrowebserv.data.routeros.RouterPingSample
import com.aesoltec.afrowebserv.data.routeros.SystemResource
import com.aesoltec.afrowebserv.data.routeros.TrafficPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class PingSourceMode(val label: String) {
    ROUTER_OS("Depuis Routeur (API)"),
    DEVICE("Depuis Mobile")
}

data class RouterHealthUiState(
    val site: MikhmonSite? = null,
    val isLiveStreaming: Boolean = true,
    val isLoading: Boolean = true,
    val reachable: Boolean = false,
    val apiLatencyMs: Long = 0L,
    val systemResource: SystemResource = SystemResource(),
    val cpuHistory: List<Int> = emptyList(),
    val ramHistory: List<Int> = emptyList(),
    val interfaces: List<InterfaceTrafficSample> = emptyList(),
    val selectedInterfaceName: String? = null,
    val trafficHistory: List<TrafficPoint> = emptyList(),
    val chartWindowSize: Int = 30,
    val rxHistoryBps: List<Long> = emptyList(),
    val txHistoryBps: List<Long> = emptyList(),
    val pingTarget: String = "8.8.8.8",
    val pingSourceMode: PingSourceMode = PingSourceMode.ROUTER_OS,
    val isPinging: Boolean = false,
    val pingResults: List<RouterPingSample> = emptyList(),
    val pingExecutedFrom: String = "",
    val lastUpdatedAt: String = "",
    val errorMessage: String? = null
) {
    val activeInterface: InterfaceTrafficSample?
        get() = interfaces.firstOrNull { it.name == selectedInterfaceName } ?: interfaces.firstOrNull()

    val visibleTrafficPoints: List<TrafficPoint>
        get() = trafficHistory.takeLast(chartWindowSize)
}

class RouterHealthViewModel(application: Application) : AndroidViewModel(application) {
    private val scannerEngine = ScannerEngine(application)
    private var pollingJob: Job? = null
    private var pingJob: Job? = null

    private val _uiState = MutableStateFlow(RouterHealthUiState())
    val uiState: StateFlow<RouterHealthUiState> = _uiState.asStateFlow()

    fun bindSite(site: MikhmonSite) {
        val current = _uiState.value.site
        if (current?.id == site.id && current.ip == site.ip && pollingJob?.isActive == true) {
            return
        }
        _uiState.update {
            RouterHealthUiState(
                site = site,
                isLiveStreaming = true,
                isLoading = true,
                pingTarget = "8.8.8.8"
            )
        }
        startPollingLoop()
    }

    fun toggleLiveStreaming() {
        val next = !_uiState.value.isLiveStreaming
        _uiState.update { it.copy(isLiveStreaming = next) }
        if (next) {
            startPollingLoop()
        } else {
            pollingJob?.cancel()
            pollingJob = null
        }
    }

    fun refreshOnce() {
        viewModelScope.launch {
            pollSingleTick()
        }
    }

    fun setChartWindowSize(size: Int) {
        val clamped = size.coerceIn(15, 60)
        _uiState.update { it.copy(chartWindowSize = clamped) }
    }

    fun clearTrafficHistory() {
        _uiState.update {
            it.copy(
                trafficHistory = emptyList(),
                rxHistoryBps = emptyList(),
                txHistoryBps = emptyList()
            )
        }
    }

    fun selectInterface(name: String) {
        if (name == _uiState.value.selectedInterfaceName) return
        _uiState.update {
            it.copy(
                selectedInterfaceName = name,
                trafficHistory = emptyList(),
                rxHistoryBps = emptyList(),
                txHistoryBps = emptyList()
            )
        }
        refreshOnce()
    }

    fun updatePingTarget(target: String) {
        _uiState.update { it.copy(pingTarget = target) }
    }

    fun updatePingSourceMode(mode: PingSourceMode) {
        _uiState.update { it.copy(pingSourceMode = mode) }
    }

    fun runPingDiagnostic() {
        val target = _uiState.value.pingTarget.trim()
        if (target.isEmpty() || _uiState.value.isPinging) return
        val site = _uiState.value.site

        pingJob?.cancel()
        _uiState.update {
            it.copy(
                isPinging = true,
                pingResults = emptyList(),
                pingExecutedFrom = ""
            )
        }

        pingJob = viewModelScope.launch {
            try {
                val mode = _uiState.value.pingSourceMode
                if (mode == PingSourceMode.ROUTER_OS && site != null) {
                    val client = RouterOsApiClient(site.ip, site.port)
                    val ok = client.connectAndLogin(site.user, site.pass)
                    if (ok) {
                        val samples = client.runRouterPing(target, count = 4)
                        client.close()
                        _uiState.update {
                            it.copy(
                                isPinging = false,
                                pingResults = samples,
                                pingExecutedFrom = "Exécuté depuis le routeur (${site.ip})"
                            )
                        }
                        return@launch
                    }
                    client.close()
                }

                // Device-side ICMP / TCP probe fallback or explicit mobile mode
                val deviceSamples = mutableListOf<RouterPingSample>()
                for (seq in 0 until 4) {
                    val ms = scannerEngine.measurePingLatency(target)
                    deviceSamples.add(
                        RouterPingSample(
                            seq = seq,
                            host = target,
                            timeMs = ms,
                            ttl = 0,
                            status = if (ms != null) "OK" else "timeout"
                        )
                    )
                    _uiState.update {
                        it.copy(
                            pingResults = deviceSamples.toList(),
                            pingExecutedFrom = if (mode == PingSourceMode.ROUTER_OS) {
                                "API hors ligne · Sondé depuis ce téléphone"
                            } else {
                                "Exécuté depuis ce téléphone"
                            }
                        )
                    }
                    if (seq < 3) delay(250)
                }
                _uiState.update { it.copy(isPinging = false) }
            } catch (ce: CancellationException) {
                throw ce
            } catch (_: Exception) {
                _uiState.update { it.copy(isPinging = false) }
            }
        }
    }

    private fun startPollingLoop() {
        pollingJob?.cancel()
        pollingJob = viewModelScope.launch {
            while (isActive && _uiState.value.isLiveStreaming) {
                pollSingleTick()
                delay(2000L)
            }
        }
    }

    private suspend fun pollSingleTick() {
        val site = _uiState.value.site ?: return
        val preferred = _uiState.value.selectedInterfaceName
        val client = RouterOsApiClient(site.ip, site.port)
        val snap = client.pollHealthSnapshot(site.user, site.pass, preferred)
        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

        _uiState.update { state ->
            if (!snap.reachable) {
                state.copy(
                    isLoading = false,
                    reachable = false,
                    errorMessage = snap.errorMessage ?: "Routeur injoignable",
                    lastUpdatedAt = timeStr
                )
            } else {
                val monitored = snap.monitoredInterface
                val chosenIface = monitored?.name ?: state.selectedInterfaceName ?: snap.interfaces.firstOrNull()?.name
                val nextCpu = (state.cpuHistory + snap.systemResource.cpuLoad).takeLast(30)
                val nextRam = (state.ramHistory + snap.systemResource.memoryUsedPercent).takeLast(30)
                val nextTraffic = if (monitored != null) {
                    (state.trafficHistory + TrafficPoint(
                        timestamp = timeStr,
                        rxBps = monitored.rxBitsPerSecond,
                        txBps = monitored.txBitsPerSecond,
                        rxPps = monitored.rxPacketsPerSecond,
                        txPps = monitored.txPacketsPerSecond
                    )).takeLast(60)
                } else {
                    state.trafficHistory
                }
                val nextRx = if (monitored != null) (state.rxHistoryBps + monitored.rxBitsPerSecond).takeLast(60) else state.rxHistoryBps
                val nextTx = if (monitored != null) (state.txHistoryBps + monitored.txBitsPerSecond).takeLast(60) else state.txHistoryBps

                state.copy(
                    isLoading = false,
                    reachable = true,
                    apiLatencyMs = snap.apiLatencyMs,
                    systemResource = snap.systemResource,
                    cpuHistory = nextCpu,
                    ramHistory = nextRam,
                    interfaces = snap.interfaces,
                    selectedInterfaceName = chosenIface,
                    trafficHistory = nextTraffic,
                    rxHistoryBps = nextRx,
                    txHistoryBps = nextTx,
                    errorMessage = null,
                    lastUpdatedAt = timeStr
                )
            }
        }
    }

    override fun onCleared() {
        pollingJob?.cancel()
        pingJob?.cancel()
        super.onCleared()
    }
}
