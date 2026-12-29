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
