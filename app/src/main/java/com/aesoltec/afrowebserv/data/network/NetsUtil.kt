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
                    name.startsWith("rmnet") || name.startsWith("ccmni")
                ) continue

                for (interfaceAddress in networkInterface.interfaceAddresses) {
                    val addr = interfaceAddress.address
                    if (addr !is Inet4Address) continue

                    val ipBytes = addr.address
                    val prefix = interfaceAddress.networkPrefixLength.toInt()
                    val value = ByteBuffer.wrap(ipBytes).int
                    val mask = if (prefix == 0) 0 else (-1 shl (32 - prefix))
                    val broadcastAddr = interfaceAddress.broadcast?.hostAddress
                        ?: InetAddress.getByAddress(ByteBuffer.allocate(4).putInt(value or mask.inv()).array()).hostAddress

                    val ipStr = addr.hostAddress ?: ""
                    val subnetStr = "${ipBytes[0].toInt() and 255}.${ipBytes[1].toInt() and 255}.${ipBytes[2].toInt() and 255}.0/24"
                    val isVpn = name.startsWith("tun") || name.startsWith("zt") || name.startsWith("ppp")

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
        return list
    }

    fun getPrimaryPrefix(): String {
        val nets = getLocalNetworks()
        val preferred = nets.firstOrNull { !it.isVpn && !it.ip.startsWith("127.") } ?: nets.firstOrNull()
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
