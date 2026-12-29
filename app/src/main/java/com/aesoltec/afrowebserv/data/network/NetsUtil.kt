package com.aesoltec.afrowebserv.data.network

import java.net.Inet4Address
import java.net.InetAddress
import java.net.NetworkInterface
import java.nio.ByteBuffer
import java.util.Collections

data class NetworkInfo(
    val subnet: String,
    val broadcast: String,
    val ip: String,
    val isVpn: Boolean,
    val interfaceName: String
)

data class DeviceIpInfo(
    val ip: String,
    val interfaceName: String,
    val connectionType: String,
    val subnet: String = "",
    val vpnIp: String? = null
)

object NetsUtil {
    fun getLocalNetworks(): List<NetworkInfo> {
        val list = mutableListOf<NetworkInfo>()
        try {
            for (networkInterface in Collections.list(NetworkInterface.getNetworkInterfaces())) {
                val name = networkInterface.name ?: ""
                if (!networkInterface.isUp || networkInterface.isLoopback ||
                    name.startsWith("rmnet") || name.startsWith("ccmni") ||
                    name.startsWith("dummy") || name.startsWith("p2p") ||
                    name.startsWith("v4-") || name.startsWith("sit") ||
                    name.startsWith("ip6")
                ) continue

                for (interfaceAddress in networkInterface.interfaceAddresses) {
                    val addr = interfaceAddress.address
                    if (addr !is Inet4Address || addr.isLoopbackAddress) continue

                    val ipBytes = addr.address
                    val rawPrefix = interfaceAddress.networkPrefixLength.toInt()
                    val prefix = if (rawPrefix in 1..30) rawPrefix else 24
                    val value = ByteBuffer.wrap(ipBytes).int
                    val mask = -1 shl (32 - prefix)
                    val computedBroadcast = InetAddress.getByAddress(
                        ByteBuffer.allocate(4).putInt(value or mask.inv()).array()
                    ).hostAddress ?: "${ipBytes[0].toInt() and 255}.${ipBytes[1].toInt() and 255}.${ipBytes[2].toInt() and 255}.255"
                    val broadcastAddr = interfaceAddress.broadcast?.hostAddress?.takeIf {
                        it != "0.0.0.0" && it.isNotBlank()
                    } ?: computedBroadcast

                    val ipStr = addr.hostAddress ?: ""
                    val subnetStr = "${ipBytes[0].toInt() and 255}.${ipBytes[1].toInt() and 255}.${ipBytes[2].toInt() and 255}.0/24"
                    val isVpn = name.startsWith("tun") || name.startsWith("zt") ||
                        name.startsWith("ppp") || name.startsWith("wg")

                    list.add(
                        NetworkInfo(
                            subnet = subnetStr,
                            broadcast = broadcastAddr,
                            ip = ipStr,
                            isVpn = isVpn,
                            interfaceName = name
                        )
                    )
                }
            }
        } catch (_: Exception) { }
        return list.sortedBy { if (it.interfaceName.startsWith("wlan") || it.interfaceName.startsWith("eth")) 0 else if (it.isVpn) 2 else 1 }
    }

    fun getDeviceIpInfo(): DeviceIpInfo? {
        val localNets = getLocalNetworks()
        val primaryLan = localNets.firstOrNull { !it.isVpn && !it.ip.startsWith("127.") }
        val vpnNet = localNets.firstOrNull { it.isVpn && !it.ip.startsWith("127.") }

        if (primaryLan != null) {
            return DeviceIpInfo(
                ip = primaryLan.ip,
                interfaceName = primaryLan.interfaceName,
                connectionType = classifyInterface(primaryLan.interfaceName),
                subnet = primaryLan.subnet,
                vpnIp = vpnNet?.ip
            )
        }

        // Fallback to mobile cellular IPv4 when offline from Wi-Fi/LAN
        try {
            for (ni in Collections.list(NetworkInterface.getNetworkInterfaces())) {
                val name = ni.name ?: ""
                if (!ni.isUp || ni.isLoopback) continue
                val isMobile = name.startsWith("rmnet") || name.startsWith("ccmni") ||
                    name.startsWith("wwan") || name.startsWith("pdp")
                if (!isMobile) continue
                for (ia in ni.interfaceAddresses) {
                    val addr = ia.address
                    if (addr is Inet4Address && !addr.isLoopbackAddress) {
                        val ip = addr.hostAddress ?: continue
                        return DeviceIpInfo(
                            ip = ip,
                            interfaceName = name,
                            connectionType = "Mobile",
                            vpnIp = vpnNet?.ip
                        )
                    }
                }
            }
        } catch (_: Exception) { }

        if (vpnNet != null) {
            return DeviceIpInfo(
                ip = vpnNet.ip,
                interfaceName = vpnNet.interfaceName,
                connectionType = "VPN",
                subnet = vpnNet.subnet
            )
        }
        return null
    }

    private fun classifyInterface(name: String): String = when {
        name.startsWith("ap") || name.startsWith("swlan") || name.startsWith("softap") -> "Hotspot"
        name.startsWith("wlan") || name.startsWith("wl") -> "Wi-Fi"
        name.startsWith("eth") || name.startsWith("en") || name.startsWith("usb") || name.startsWith("rndis") -> "Ethernet"
        name.startsWith("tun") || name.startsWith("wg") || name.startsWith("zt") || name.startsWith("ppp") -> "VPN"
        else -> "LAN"
    }

    fun getPrimaryWifiNetwork(): NetworkInfo? {
        val nets = getLocalNetworks()
        return nets.firstOrNull { !it.isVpn && !it.ip.startsWith("127.") } ?: nets.firstOrNull()
    }

    fun getPrimaryPrefix(): String {
        val preferred = getPrimaryWifiNetwork()
        return if (preferred != null) {
            preferred.subnet.removeSuffix("0/24")
        } else {
            "192.168.1."
        }
    }

    fun getNetworksJson(): String {
        val arr = org.json.JSONArray()
        for (n in getLocalNetworks()) {
            arr.put(
                org.json.JSONObject().apply {
                    put("net", n.subnet)
                    put("bc", n.broadcast)
                    put("vpn", n.isVpn)
                }
            )
        }
        return arr.toString()
    }
}
