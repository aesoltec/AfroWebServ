package com.aesoltec.afrowebserv.ui.health

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.ScannerEngine
import com.aesoltec.afrowebserv.data.network.SnmpClient
import com.aesoltec.afrowebserv.data.network.SnmpConfig
import com.aesoltec.afrowebserv.data.network.SnmpSnapshot
import com.aesoltec.afrowebserv.data.routeros.InterfaceTrafficSample
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import com.aesoltec.afrowebserv.data.routeros.RouterPingSample
import com.aesoltec.afrowebserv.data.routeros.SystemResource
import com.aesoltec.afrowebserv.data.routeros.TrafficPoint
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToLong

enum class PingSourceMode(val label: String) {
    DEVICE("Depuis Mobile (Universel)"),
    ROUTER_OS("Depuis Routeur (API)")
}

enum class HealthTelemetrySource(val label: String) {
    AUTO("Auto (Multi-protocole)"),
    SNMP_V2C("SNMP v2c"),
    IP_HTTP_PROBE("Sonde IP / TCP"),
    MIKROTIK_API("API MikroTik")
}

data class RouterHealthUiState(
    val site: MikhmonSite? = null,
    val targetHost: String = "",
    val snmpCommunity: String = "public",
    val telemetrySource: HealthTelemetrySource = HealthTelemetrySource.AUTO,
    val activeSourceUsed: String = "",
    val isLiveStreaming: Boolean = true,
    val isLoading: Boolean = true,
    val reachable: Boolean = false,
    val hasSystemTelemetry: Boolean = false,
    val apiLatencyMs: Long = 0L,
    val latencyHistoryMs: List<Long> = emptyList(),
    val openPortsSummary: String = "",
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
    val pingSourceMode: PingSourceMode = PingSourceMode.DEVICE,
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
    private var lastSnmpSnapshot: SnmpSnapshot? = null

    private val _uiState = MutableStateFlow(RouterHealthUiState())
    val uiState: StateFlow<RouterHealthUiState> = _uiState.asStateFlow()

    fun bindSite(site: MikhmonSite) {
        val current = _uiState.value.site
        if (current?.id == site.id && current.ip == site.ip && pollingJob?.isActive == true) {
            return
        }
        val resolvedTarget = site.ip.trim()
            .ifBlank { NetsUtil.getSuggestedRouterIp().orEmpty() }
        lastSnmpSnapshot = null
        _uiState.update {
            RouterHealthUiState(
                site = site,
                targetHost = resolvedTarget,
                snmpCommunity = "public",
                telemetrySource = HealthTelemetrySource.AUTO,
                isLiveStreaming = true,
                isLoading = true,
                pingTarget = "8.8.8.8",
                pingSourceMode = if (site.ip.isNotBlank()) PingSourceMode.ROUTER_OS else PingSourceMode.DEVICE
            )
        }
        startPollingLoop()
    }

    fun updateTargetHost(host: String) {
        _uiState.update { it.copy(targetHost = host) }
    }

    fun updateSnmpCommunity(community: String) {
        _uiState.update { it.copy(snmpCommunity = community) }
    }

    fun updateTelemetrySource(source: HealthTelemetrySource) {
        lastSnmpSnapshot = null
        _uiState.update {
            it.copy(
                telemetrySource = source,
                isLoading = true,
                cpuHistory = emptyList(),
                ramHistory = emptyList(),
                trafficHistory = emptyList(),
                rxHistoryBps = emptyList(),
                txHistoryBps = emptyList(),
                latencyHistoryMs = emptyList()
            )
        }
        refreshOnce()
    }

    fun applyTargetAndRefresh(newHost: String? = null) {
        val hostToUse = (newHost ?: _uiState.value.targetHost).trim()
        lastSnmpSnapshot = null
        _uiState.update {
            it.copy(
                targetHost = hostToUse,
                isLoading = true,
                cpuHistory = emptyList(),
                ramHistory = emptyList(),
                trafficHistory = emptyList(),
                rxHistoryBps = emptyList(),
                txHistoryBps = emptyList(),
                latencyHistoryMs = emptyList(),
                selectedInterfaceName = null
            )
        }
        refreshOnce()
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
                if (mode == PingSourceMode.ROUTER_OS && site != null && site.ip.isNotBlank()) {
                    val client = RouterOsApiClient.forSite(site)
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

                // Device-side ICMP / TCP probe (universal)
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
                delay(2200L)
            }
        }
    }

    private suspend fun pollSingleTick() {
        val stateSnap = _uiState.value
        val host = stateSnap.targetHost.trim()
        val timeStr = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())

        if (host.isEmpty()) {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    reachable = false,
                    hasSystemTelemetry = false,
                    activeSourceUsed = "",
                    errorMessage = "Saisissez une IP ou un hôte cible (ex: passerelle LAN ou équipement SNMP).",
                    lastUpdatedAt = timeStr
                )
            }
            return
        }

        val site = stateSnap.site
        val preferredIface = stateSnap.selectedInterfaceName
        val community = stateSnap.snmpCommunity.trim().ifBlank { "public" }
        val mode = stateSnap.telemetrySource

        // 1. Try MikroTik API if explicitly chosen OR AUTO with matching configured MikroTik site
        val shouldTryMikroTik = mode == HealthTelemetrySource.MIKROTIK_API ||
            (mode == HealthTelemetrySource.AUTO && site != null && site.ip.trim() == host && site.ip.isNotBlank())

        if (shouldTryMikroTik) {
            val port = site?.port ?: 8728
            val user = site?.user.orEmpty().ifBlank { "admin" }
            val pass = site?.pass.orEmpty()
            val client = RouterOsApiClient(host, port, timeoutMs = 2600, useTls = (site?.useTls == true || port == 8729))
            val snap = client.pollHealthSnapshot(user, pass, preferredIface)
            if (snap.reachable) {
                applyMikroTikSnapshot(snap, timeStr)
                return
            } else if (mode == HealthTelemetrySource.MIKROTIK_API) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        reachable = false,
                        hasSystemTelemetry = false,
                        activeSourceUsed = "API MikroTik",
                        errorMessage = snap.errorMessage ?: "API MikroTik injoignable sur $host:$port",
                        lastUpdatedAt = timeStr
                    )
                }
                return
            }
        }

        // 2. Try standard multi-vendor SNMPv2c (Cisco, Ubiquiti, TP-Link, Linux, Synology, MikroTik, etc.)
        if (mode == HealthTelemetrySource.SNMP_V2C || mode == HealthTelemetrySource.AUTO) {
            val prevSnmp = lastSnmpSnapshot
            val snmp = SnmpClient.pollRouter(
                config = SnmpConfig(host = host, port = 161, community = community, timeoutMs = 1500),
                previous = prevSnmp
            )
            if (snmp.reachable) {
                applySnmpSnapshot(snmp, prevSnmp, preferredIface, timeStr)
                lastSnmpSnapshot = snmp
                return
            } else if (mode == HealthTelemetrySource.SNMP_V2C) {
                _uiState.update {
                    it.copy(
                        isLoading = false,
                        reachable = false,
                        hasSystemTelemetry = false,
                        activeSourceUsed = "SNMP v2c",
                        errorMessage = snmp.errorMessage ?: "SNMP v2c injoignable sur $host:161",
                        lastUpdatedAt = timeStr
                    )
                }
                return
            }
        }

        // 3. Universal IP / ICMP / TCP-HTTP Probe (works with any ISP box, switch, AP, or server)
        val probe = probeGenericHost(host)
        if (probe.reachable) {
            _uiState.update { s ->
                val rtt = probe.latencyMs.coerceAtLeast(1L)
                val nextLat = (s.latencyHistoryMs + rtt).takeLast(30)
                val sysRes = SystemResource(
                    identity = host,
                    platform = probe.banner.ifBlank { "Équipement Réseau IP" },
                    boardName = if (probe.openPorts.isNotEmpty()) {
                        "Ports : ${probe.openPorts.joinToString(", ")}"
                    } else "ICMP / Réseau actif",
                    version = "Sonde IP",
                    uptime = "En ligne"
                )
                s.copy(
                    isLoading = false,
                    reachable = true,
                    hasSystemTelemetry = false,
                    activeSourceUsed = "Sonde IP / TCP",
                    apiLatencyMs = rtt,
                    latencyHistoryMs = nextLat,
                    openPortsSummary = probe.openPortsSummary,
                    systemResource = sysRes,
                    errorMessage = null,
                    lastUpdatedAt = timeStr
                )
            }
        } else {
            _uiState.update {
                it.copy(
                    isLoading = false,
                    reachable = false,
                    hasSystemTelemetry = false,
                    activeSourceUsed = mode.label,
                    errorMessage = "Hôte $host injoignable (aucune réponse ICMP, TCP ou SNMP).",
                    lastUpdatedAt = timeStr
                )
            }
        }
    }

    private fun applyMikroTikSnapshot(
        snap: com.aesoltec.afrowebserv.data.routeros.HealthPollSnapshot,
        timeStr: String
    ) {
        _uiState.update { state ->
            val monitored = snap.monitoredInterface
            val chosenIface = monitored?.name ?: state.selectedInterfaceName ?: snap.interfaces.firstOrNull()?.name
            val nextCpu = (state.cpuHistory + snap.systemResource.cpuLoad).takeLast(30)
            val nextRam = (state.ramHistory + snap.systemResource.memoryUsedPercent).takeLast(30)
            val nextLat = (state.latencyHistoryMs + snap.apiLatencyMs).takeLast(30)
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
                hasSystemTelemetry = true,
                activeSourceUsed = "API MikroTik",
                apiLatencyMs = snap.apiLatencyMs,
                latencyHistoryMs = nextLat,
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

    private fun applySnmpSnapshot(
        snmp: SnmpSnapshot,
        prevSnmp: SnmpSnapshot?,
        preferredIface: String?,
        timeStr: String
    ) {
        val elapsedSec = if (prevSnmp != null && prevSnmp.reachable && prevSnmp.host == snmp.host) {
            ((snmp.timestampMs - prevSnmp.timestampMs) / 1000.0).coerceAtLeast(0.5)
        } else 0.0
        val prevByIdx = prevSnmp?.takeIf { it.reachable && it.host == snmp.host }
            ?.interfaces?.associateBy { it.index } ?: emptyMap()

        val mappedIfaces = snmp.interfaces.map { iface ->
            val prev = prevByIdx[iface.index]
            val rxBps = if (prev != null && elapsedSec > 0.0 && iface.inOctets >= prev.inOctets) {
                (((iface.inOctets - prev.inOctets) * 8.0) / elapsedSec).roundToLong().coerceAtLeast(0L)
            } else 0L
            val txBps = if (prev != null && elapsedSec > 0.0 && iface.outOctets >= prev.outOctets) {
                (((iface.outOctets - prev.outOctets) * 8.0) / elapsedSec).roundToLong().coerceAtLeast(0L)
            } else 0L

            InterfaceTrafficSample(
                name = iface.name,
                type = if (iface.totalErrors > 0) "${iface.totalErrors} err" else "SNMP",
                running = iface.operUp,
                disabled = !iface.operUp,
                rxBitsPerSecond = rxBps,
                txBitsPerSecond = txBps,
                rxTotalBytes = iface.inOctets,
                txTotalBytes = iface.outOctets
            )
        }

        val monitored = mappedIfaces.firstOrNull { it.name == preferredIface }
            ?: mappedIfaces.firstOrNull { it.running }
            ?: mappedIfaces.firstOrNull()

        val freeBytes = (snmp.memTotalBytes - snmp.memUsedBytes).coerceAtLeast(0L)
        val sysRes = SystemResource(
            identity = snmp.sysName.ifBlank { snmp.host },
            platform = snmp.sysDescr.lineSequence().firstOrNull()?.take(48) ?: "Agent SNMP v2c",
            boardName = snmp.sysDescr.take(40).ifBlank { "Équipement SNMP" },
            version = "SNMPv2c",
            uptime = snmp.formattedUptime(),
            cpuLoad = snmp.cpuLoadAvg,
            cpuCount = snmp.cpuCores.size.coerceAtLeast(1),
            freeMemoryBytes = freeBytes,
            totalMemoryBytes = snmp.memTotalBytes,
            freeMemory = formatCompactBytes(freeBytes),
            totalMemory = formatCompactBytes(snmp.memTotalBytes)
        )

        _uiState.update { state ->
            val nextCpu = (state.cpuHistory + snmp.cpuLoadAvg).takeLast(30)
            val nextRam = (state.ramHistory + snmp.memUsedPct).takeLast(30)
            val nextLat = (state.latencyHistoryMs + snmp.responseMs).takeLast(30)
            val nextTraffic = if (monitored != null) {
                (state.trafficHistory + TrafficPoint(
                    timestamp = timeStr,
                    rxBps = monitored.rxBitsPerSecond,
                    txBps = monitored.txBitsPerSecond,
                    rxPps = 0L,
                    txPps = 0L
                )).takeLast(60)
            } else {
                state.trafficHistory
            }
            val nextRx = if (monitored != null) (state.rxHistoryBps + monitored.rxBitsPerSecond).takeLast(60) else state.rxHistoryBps
            val nextTx = if (monitored != null) (state.txHistoryBps + monitored.txBitsPerSecond).takeLast(60) else state.txHistoryBps

            state.copy(
                isLoading = false,
                reachable = true,
                hasSystemTelemetry = true,
                activeSourceUsed = "SNMP v2c",
                apiLatencyMs = snmp.responseMs,
                latencyHistoryMs = nextLat,
                systemResource = sysRes,
                cpuHistory = nextCpu,
                ramHistory = nextRam,
                interfaces = mappedIfaces,
                selectedInterfaceName = monitored?.name ?: state.selectedInterfaceName,
                trafficHistory = nextTraffic,
                rxHistoryBps = nextRx,
                txHistoryBps = nextTx,
                errorMessage = null,
                lastUpdatedAt = timeStr
            )
        }
    }

    private data class GenericProbeOutcome(
        val reachable: Boolean,
        val latencyMs: Long = 0L,
        val openPorts: List<Int> = emptyList(),
        val openPortsSummary: String = "",
        val banner: String = ""
    )

    private suspend fun probeGenericHost(host: String): GenericProbeOutcome = withContext(Dispatchers.IO) {
        val pingMs = scannerEngine.measurePingLatency(host)
        val probePorts = listOf(80, 443, 22, 53, 8080, 8291, 8728)
        val openPorts = mutableListOf<Int>()
        var minTcpMs = Long.MAX_VALUE
        for (port in probePorts) {
            val t0 = System.nanoTime()
            val ok = runCatching {
                Socket().use { s ->
                    s.connect(InetSocketAddress(host, port), 450)
                }
                true
            }.getOrDefault(false)
            if (ok) {
                openPorts.add(port)
                val ms = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                if (ms < minTcpMs) minTcpMs = ms
            }
        }

        val isReachable = pingMs != null || openPorts.isNotEmpty()
        if (!isReachable) return@withContext GenericProbeOutcome(reachable = false)

        val finalLatency = pingMs?.roundToLong() ?: minTcpMs.takeIf { it != Long.MAX_VALUE } ?: 1L
        val banner = if (80 in openPorts) fetchQuickHttpServerHeader(host) else ""
        val summary = if (openPorts.isNotEmpty()) {
            openPorts.joinToString(", ") { "$it/tcp" }
        } else {
            "ICMP uniquement"
        }
        GenericProbeOutcome(
            reachable = true,
            latencyMs = finalLatency,
            openPorts = openPorts,
            openPortsSummary = summary,
            banner = banner
        )
    }

    private fun fetchQuickHttpServerHeader(host: String): String {
        return runCatching {
            Socket().use { s ->
                s.connect(InetSocketAddress(host, 80), 450)
                s.soTimeout = 450
                s.getOutputStream().write("HEAD / HTTP/1.0\r\nHost: $host\r\n\r\n".toByteArray(Charsets.US_ASCII))
                val buf = ByteArray(1024)
                val n = s.getInputStream().read(buf)
                if (n <= 0) return ""
                val text = String(buf, 0, n, Charsets.ISO_8859_1)
                val srv = Regex("""Server:\s*([^\r\n]+)""", RegexOption.IGNORE_CASE).find(text)?.groupValues?.get(1)?.trim()
                srv.orEmpty()
            }
        }.getOrDefault("")
    }

    private fun formatCompactBytes(bytes: Long): String = when {
        bytes <= 0L -> "—"
        bytes >= 1_000_000_000L -> String.format(Locale.ROOT, "%.2f Go", bytes / 1_000_000_000.0)
        bytes >= 1_000_000L -> String.format(Locale.ROOT, "%.1f Mo", bytes / 1_000_000.0)
        bytes >= 1_000L -> String.format(Locale.ROOT, "%.1f Ko", bytes / 1_000.0)
        else -> "$bytes o"
    }

    override fun onCleared() {
        pollingJob?.cancel()
        pingJob?.cancel()
        super.onCleared()
    }
}
