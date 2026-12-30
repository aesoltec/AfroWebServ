package com.aesoltec.afrowebserv.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.LinkProperties
import android.net.wifi.WifiManager
import android.os.Build
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.Inet4Address
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.SecureRandom
import java.util.Locale

data class ActiveDhcpContext(
    val dhcpServerIp: String? = null,
    val gatewayIp: String? = null,
    val localIp: String? = null,
    val netmask: String? = null,
    val dnsServers: List<String> = emptyList(),
    val leaseDurationSec: Int = 0,
    val authorizedServerIps: Set<String> = emptySet(),
    val confirmedActiveServers: Map<String, String> = emptyMap(),
    val leaseNamesByIp: Map<String, String> = emptyMap(),
    val leaseStatusByIp: Map<String, String> = emptyMap(),
    val routerAlerts: List<String> = emptyList(),
    val probeWarning: String? = null
)

/**
 * Real DHCP & Rogue DHCP detection engine.
 * Combines:
 * 1. Android active link DHCP lease metadata (`LinkProperties` / `WifiManager.dhcpInfo`).
 * 2. Best-effort UDP DHCPDISCOVER probe on the local broadcast (if OS allows port 68 binding).
 * 3. Live MikroTik RouterOS `/ip/dhcp-server/alert`, `/ip/dhcp-server`, and lease enrichment
 *    when a saved router profile is reachable on the subnet.
 */
object DhcpRogueDetector {

    @Suppress("DEPRECATION")
    fun readActiveDhcpContext(context: Context): ActiveDhcpContext {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val wifi = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val deviceInfo = NetsUtil.getDeviceIpInfo()

        var dhcpServerIp: String? = null
        var gatewayIp: String? = deviceInfo?.gatewayIp
        var localIp: String? = deviceInfo?.ip
        var netmask: String? = null
        val dnsList = mutableListOf<String>()
        var leaseDuration = 0

        // 1. Read modern LinkProperties (non-deprecated on Android 12+)
        try {
            val lp: LinkProperties? = cm?.activeNetwork?.let { cm.getLinkProperties(it) }
            if (lp != null) {
                lp.dnsServers.forEach { addr ->
                    if (addr is Inet4Address) addr.hostAddress?.let { dnsList.add(it) }
                }
                lp.routes.firstOrNull { it.isDefaultRoute && it.gateway is Inet4Address }?.gateway?.hostAddress?.let {
                    if (it != "0.0.0.0") gatewayIp = it
                }
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
                    val dhcpSrv = lp.dhcpServerAddress
                    if (dhcpSrv is Inet4Address) {
                        dhcpSrv.hostAddress?.takeIf { it != "0.0.0.0" }?.let { dhcpServerIp = it }
                    }
                }
                lp.linkAddresses.firstOrNull { it.address is Inet4Address && !it.address.isLoopbackAddress }?.let { la ->
                    if (localIp.isNullOrBlank()) localIp = la.address.hostAddress
                    val prefix = la.prefixLength
                    if (prefix in 1..32) {
                        val maskInt = -1 shl (32 - prefix)
                        netmask = "${(maskInt ushr 24) and 255}.${(maskInt ushr 16) and 255}.${(maskInt ushr 8) and 255}.${maskInt and 255}"
                    }
                }
            }
        } catch (_: Exception) { }

        // 2. Fallback to WifiManager.dhcpInfo (useful on older Android or vendor ROMs)
        try {
            val info = wifi?.dhcpInfo
            if (info != null) {
                if (dhcpServerIp.isNullOrBlank() && info.serverAddress != 0) {
                    dhcpServerIp = intToIpLe(info.serverAddress)
                }
                if (gatewayIp.isNullOrBlank() && info.gateway != 0) {
                    gatewayIp = intToIpLe(info.gateway)
                }
                if (netmask.isNullOrBlank() && info.netmask != 0) {
                    netmask = intToIpLe(info.netmask)
                }
                if (leaseDuration == 0 && info.leaseDuration > 0) {
                    leaseDuration = info.leaseDuration
                }
                if (dnsList.isEmpty()) {
                    if (info.dns1 != 0) dnsList.add(intToIpLe(info.dns1))
                    if (info.dns2 != 0) dnsList.add(intToIpLe(info.dns2))
                }
            }
        } catch (_: Exception) { }

        val authorized = mutableSetOf<String>()
        if (!dhcpServerIp.isNullOrBlank() && dhcpServerIp != "0.0.0.0") {
            authorized.add(dhcpServerIp!!)
        } else if (!gatewayIp.isNullOrBlank() && gatewayIp != "0.0.0.0") {
            authorized.add(gatewayIp!!)
        }

        val confirmed = mutableMapOf<String, String>()
        if (!dhcpServerIp.isNullOrBlank() && dhcpServerIp != "0.0.0.0") {
            confirmed[dhcpServerIp!!] = "Bail DHCP actif de cet appareil"
        }

        return ActiveDhcpContext(
            dhcpServerIp = dhcpServerIp,
            gatewayIp = gatewayIp,
            localIp = localIp,
            netmask = netmask,
            dnsServers = dnsList.distinct(),
            leaseDurationSec = leaseDuration,
            authorizedServerIps = authorized,
            confirmedActiveServers = confirmed
        )
    }

    /**
     * Performs a real active scan for DHCP servers and rogue alerts:
     * 1. Attempts a real UDP BOOTP/DHCPDISCOVER broadcast probe (non-disruptive, broadcast reply).
     * 2. Queries MikroTik RouterOS DHCP server alerts and leases if a saved router profile matches.
     */
    suspend fun detectActiveDhcpAndAlerts(
        context: Context,
        baseContext: ActiveDhcpContext
    ): ActiveDhcpContext = withContext(Dispatchers.IO) {
        val confirmed = baseContext.confirmedActiveServers.toMutableMap()
        val leaseNames = mutableMapOf<String, String>()
        val leaseStatuses = mutableMapOf<String, String>()
        val alerts = mutableListOf<String>()
        var warning: String? = null

        // A. Best-effort real UDP DHCPDISCOVER probe (requires port 68 bind permission on Android)
        val probeResult = probeDhcpOffersUdp(timeoutMs = 1500)
        probeResult.servers.forEach { (ip, detail) ->
            confirmed[ip] = detail
        }
        if (probeResult.note != null) {
            warning = probeResult.note
        }

        // B. Check MikroTik RouterOS API if a saved router matches the active gateway or subnet
        try {
            val repo = MikhmonRepository(context)
            val sites = repo.getSites()
            val candidate = sites.firstOrNull { site ->
                site.ip.isNotBlank() && (
                    site.ip == baseContext.gatewayIp ||
                        site.ip == baseContext.dhcpServerIp ||
                        (baseContext.localIp != null && NetsUtil.isIpInSubnet(site.ip, baseContext.localIp, baseContext.netmask))
                    )
            }
            if (candidate != null && candidate.pass.isNotBlank()) {
                val client = RouterOsApiClient.forSite(candidate, timeoutMs = 2500)
                try {
                    if (client.connectAndLogin(candidate.user, candidate.pass)) {
                        // 0. Check active RouterOS DHCP server instances
                        val servers = runCatching { client.queryMaps("/ip/dhcp-server/print") }.getOrDefault(emptyList())
                        if (servers.any { it["disabled"] != "true" && it["invalid"] != "true" }) {
                            if (!confirmed.containsKey(candidate.ip)) {
                                confirmed[candidate.ip] = "Serveur DHCP RouterOS actif (${servers.count { it["disabled"] != "true" }})"
                            }
                        }

                        // 1. Check RouterOS DHCP Alerts (native rogue DHCP detector!)
                        val rawAlerts = runCatching { client.queryMaps("/ip/dhcp-server/alert/print") }.getOrDefault(emptyList())
                        rawAlerts.forEach { row ->
                            val rogueIp = row["unknown-server"]?.trim().orEmpty()
                            val iface = row["interface"]?.trim().orEmpty()
                            val validServer = row["valid-server"]?.trim().orEmpty()
                            if (rogueIp.isNotEmpty() && rogueIp != "0.0.0.0") {
                                val msg = "Alerte Rogue RouterOS ($iface)" + if (validServer.isNotEmpty()) " vs valide $validServer" else ""
                                confirmed[rogueIp] = msg
                                alerts.add("Rogue DHCP $rogueIp détecté sur $iface")
                            }
                        }

                        // 2. Check configured DHCP leases for real device hostnames
                        val leases = runCatching { client.queryMaps("/ip/dhcp-server/lease/print") }.getOrDefault(emptyList())
                        leases.forEach { row ->
                            val ip = row["address"]?.trim().orEmpty()
                            val hostName = row["host-name"]?.trim().orEmpty()
                            val status = row["status"]?.trim().orEmpty()
                            val comment = row["comment"]?.trim().orEmpty()
                            if (ip.isNotEmpty()) {
                                val bestLabel = hostName.ifEmpty { comment }
                                if (bestLabel.isNotEmpty()) leaseNames[ip] = bestLabel
                                if (status.isNotEmpty()) leaseStatuses[ip] = status
                            }
                        }
                    }
                } finally {
                    client.close()
                }
            }
        } catch (_: Exception) { }

        // C. If any confirmed server differs from base DHCP server, report it clearly
        val authIps = baseContext.authorizedServerIps
        confirmed.forEach { (ip, reason) ->
            if (authIps.isNotEmpty() && !authIps.contains(ip)) {
                alerts.add("Serveur DHCP non autorisé : $ip ($reason)")
            }
        }

        baseContext.copy(
            confirmedActiveServers = confirmed,
            leaseNamesByIp = leaseNames,
            leaseStatusByIp = leaseStatuses,
            routerAlerts = alerts.distinct(),
            probeWarning = warning
        )
    }

    private data class UdpProbeResult(
        val servers: Map<String, String>,
        val note: String? = null
    )

    private fun probeDhcpOffersUdp(timeoutMs: Int): UdpProbeResult {
        val found = mutableMapOf<String, String>()
        var socket: DatagramSocket? = null
        return try {
            socket = DatagramSocket(68).apply {
                reuseAddress = true
                broadcast = true
                soTimeout = 450
            }
            val xid = SecureRandom().nextInt()
            val packetBytes = buildDhcpDiscoverPacket(xid)
            val discover = DatagramPacket(
                packetBytes,
                packetBytes.size,
                InetAddress.getByName("255.255.255.255"),
                67
            )
            socket.send(discover)

            val deadline = System.currentTimeMillis() + timeoutMs
            while (System.currentTimeMillis() < deadline) {
                val respBuf = ByteArray(576)
                val resp = DatagramPacket(respBuf, respBuf.size)
                try {
                    socket.receive(resp)
                    if (resp.length >= 244) {
                        val buf = ByteBuffer.wrap(resp.data, 0, resp.length)
                        val op = buf.get(0).toInt() and 0xFF
                        val respXid = buf.getInt(4)
                        if (op == 2 && respXid == xid) {
                            val offeredIp = "${buf.get(16).toInt() and 0xFF}.${buf.get(17).toInt() and 0xFF}.${buf.get(18).toInt() and 0xFF}.${buf.get(19).toInt() and 0xFF}"
                            val serverIp = parseDhcpOption54(resp.data, resp.length)
                                ?: resp.address.hostAddress.orEmpty()
                            if (serverIp.isNotEmpty() && serverIp != "0.0.0.0") {
                                found[serverIp] = "OFFER DHCP actif (IP proposée : $offeredIp)"
                            }
                        }
                    }
                } catch (_: SocketTimeoutException) {
                    continue
                }
            }
            UdpProbeResult(found)
        } catch (_: SecurityException) {
            UdpProbeResult(found, "Sonde UDP 68 restreinte par Android — analyse par bail actif + RouterOS + signatures ports/UPnP.")
        } catch (_: Exception) {
            UdpProbeResult(found, "Sonde UDP 68 indisponible sur cet appareil — détection par bail actif, UPnP IGD, DNS et signatures matériel.")
        } finally {
            try { socket?.close() } catch (_: Exception) { }
        }
    }

    private fun buildDhcpDiscoverPacket(xid: Int): ByteArray {
        val bytes = ByteArray(300)
        val buf = ByteBuffer.wrap(bytes)
        buf.put(0, 1.toByte()) // BOOTREQUEST
        buf.put(1, 1.toByte()) // Ethernet
        buf.put(2, 6.toByte()) // MAC len
        buf.putInt(4, xid)
        buf.putShort(10, 0x8000.toShort()) // Broadcast flag so reply returns without disrupting lease
        // Populate locally-administered unicast client hardware address (chaddr) at offset 28
        val mac = ByteArray(6)
        SecureRandom().nextBytes(mac)
        mac[0] = ((mac[0].toInt() and 0xFC) or 0x02).toByte()
        for (i in 0..5) {
            buf.put(28 + i, mac[i])
        }
        // Magic cookie 99.130.83.99
        buf.put(236, 99.toByte())
        buf.put(237, 130.toByte())
        buf.put(238, 83.toByte())
        buf.put(239, 99.toByte())
        // Option 53: DHCP Discover (1)
        buf.put(240, 53.toByte())
        buf.put(241, 1.toByte())
        buf.put(242, 1.toByte())
        // End option
        buf.put(243, 255.toByte())
        return bytes
    }

    private fun parseDhcpOption54(data: ByteArray, length: Int): String? {
        var idx = 240
        while (idx < length) {
            val opt = data[idx].toInt() and 0xFF
            if (opt == 255) break
            if (opt == 0) {
                idx++
                continue
            }
            if (idx + 1 >= length) break
            val optLen = data[idx + 1].toInt() and 0xFF
            if (opt == 54 && optLen == 4 && idx + 5 < length) {
                return String.format(
                    Locale.ROOT,
                    "%d.%d.%d.%d",
                    data[idx + 2].toInt() and 0xFF,
                    data[idx + 3].toInt() and 0xFF,
                    data[idx + 4].toInt() and 0xFF,
                    data[idx + 5].toInt() and 0xFF
                )
            }
            idx += 2 + optLen
        }
        return null
    }

    private fun intToIpLe(raw: Int): String {
        val bytes = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(raw).array()
        return "${bytes[0].toInt() and 0xFF}.${bytes[1].toInt() and 0xFF}.${bytes[2].toInt() and 0xFF}.${bytes[3].toInt() and 0xFF}"
    }
}
