package com.aesoltec.afrowebserv.ui.scanner

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.network.LatencySource
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.NetworkInfo
import com.aesoltec.afrowebserv.data.network.ScanEvent
import com.aesoltec.afrowebserv.data.network.ScannedHost
import com.aesoltec.afrowebserv.data.network.ScannerEngine
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

enum class ScannerFilter(val label: String) {
    ALL("Tous"),
    MIKROTIK("MikroTik"),
    PINGABLE("Ping OK"),
    PORTS("Ports ouverts")
}

data class ScannerUiState(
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
    val wolFeedback: String? = null
) {
    val filteredHosts: List<ScannedHost>
        get() {
            val q = searchQuery.trim().lowercase()
            return hosts.filter { h ->
                val matchesFilter = when (selectedFilter) {
                    ScannerFilter.ALL -> true
                    ScannerFilter.MIKROTIK -> h.isMikroTik
                    ScannerFilter.PINGABLE -> h.ping
                    ScannerFilter.PORTS -> h.ports.isNotEmpty()
                }
                val matchesQuery = q.isEmpty() ||
                    h.ip.lowercase().contains(q) ||
                    h.mac.lowercase().contains(q) ||
                    h.name.lowercase().contains(q) ||
                    h.vendor.lowercase().contains(q) ||
                    h.os.lowercase().contains(q) ||
                    h.portsString.contains(q)
                matchesFilter && matchesQuery
            }
        }
}

class ScannerViewModel(application: Application) : AndroidViewModel(application) {
    private val scannerEngine = ScannerEngine(application)
    private var scanJob: Job? = null

    private val _uiState = MutableStateFlow(ScannerUiState())
    val uiState: StateFlow<ScannerUiState> = _uiState.asStateFlow()

    init {
        val nets = NetsUtil.getLocalNetworks()
        val prefix = NetsUtil.getPrimaryPrefix()
        _uiState.update {
            it.copy(
                subnets = nets,
                startIp = if (prefix != null) "${prefix}1" else "",
                endIp = if (prefix != null) "${prefix}254" else ""
            )
        }
    }

    fun refreshSubnets() {
        val nets = NetsUtil.getLocalNetworks()
        _uiState.update { it.copy(subnets = nets) }
    }

    fun selectSubnet(net: NetworkInfo) {
        val prefix = net.subnet.removeSuffix("0/24")
        _uiState.update {
            it.copy(
                startIp = "${prefix}1",
                endIp = "${prefix}254",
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

    fun startScan() {
        if (_uiState.value.isScanning) return
        val start = _uiState.value.startIp.trim()
        val end = _uiState.value.endIp.trim()
        val extended = _uiState.value.extendedPortScan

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
                    "Découverte MNDP + ICMP + scan 32 ports TCP…"
                } else {
                    "Découverte MNDP + ICMP + 17 ports TCP…"
                }
            )
        }

        scanJob = viewModelScope.launch {
            try {
                scannerEngine.scanRangeFlow(start, end, extendedPortScan = extended).collect { event ->
                    when (event) {
                        is ScanEvent.Progress -> {
                            val pct = if (event.total > 0) event.completed.toFloat() / event.total else 0f
                            _uiState.update {
                                it.copy(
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
                                    statusMessage = "Enrichissement ARP, UPnP et base OUI…"
                                )
                            }
                        }
                        is ScanEvent.Completed -> {
                            val mtCount = event.hosts.count { it.isMikroTik }
                            _uiState.update {
                                it.copy(
                                    hosts = event.hosts,
                                    isScanning = false,
                                    isEnriching = false,
                                    progress = 1f,
                                    arpRestricted = event.arpRestricted,
                                    statusMessage = "${event.hosts.size} appareil(s) détecté(s) · $mtCount MikroTik"
                                )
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

    fun rePingHost(ip: String) {
        _uiState.update { it.copy(pingingHostIp = ip, lastRePingText = null) }
        viewModelScope.launch {
            val ms = scannerEngine.measurePingLatency(ip)
            _uiState.update { state ->
                val updatedHosts = state.hosts.map { host ->
                    if (host.ip == ip && ms != null) {
                        host.copy(
                            ping = true,
                            latencyMs = ms,
                            latencySource = if (host.latencySource == LatencySource.NONE) LatencySource.ICMP else host.latencySource
                        )
                    } else host
                }
                val text = if (ms != null) {
                    val formatted = if (ms < 10.0) String.format("%.1f ms", ms) else String.format("%.0f ms", ms)
                    "Réponse en $formatted"
                } else {
                    "Aucune réponse ICMP/TCP reçue"
                }
                state.copy(
                    hosts = updatedHosts,
                    pingingHostIp = null,
                    lastRePingText = text
                )
            }
        }
    }

    fun sendWakeOnLan(mac: String, ip: String) {
        val prefix = ip.substringBeforeLast(".", "")
        val matchingNet = _uiState.value.subnets.firstOrNull { it.subnet.startsWith("$prefix.") }
        val broadcast = matchingNet?.broadcast ?: "255.255.255.255"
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
        _uiState.update { it.copy(lastRePingText = null) }
    }

    fun exportData(format: String): String {
        return scannerEngine.exportData(_uiState.value.filteredHosts, format)
    }

    override fun onCleared() {
        scanJob?.cancel()
        super.onCleared()
    }
}
