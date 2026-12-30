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
    val vpnIp: String? = null,
    val gatewayIp: String? = null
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
                    val netInt = value and mask
                    val netBytes = ByteBuffer.allocate(4).putInt(netInt).array()
                    val subnetStr = "${netBytes[0].toInt() and 255}.${netBytes[1].toInt() and 255}.${netBytes[2].toInt() and 255}.${netBytes[3].toInt() and 255}/$prefix"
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
                vpnIp = vpnNet?.ip,
                gatewayIp = detectDefaultGatewayIp(primaryLan.interfaceName, primaryLan.ip)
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

    fun detectDefaultGatewayIp(preferredIface: String? = null, localIp: String? = null): String? {
        try {
            val routeFile = java.io.File("/proc/net/route")
            if (routeFile.canRead()) {
                val candidates = mutableListOf<Pair<String, String>>()
                routeFile.forEachLine { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    if (cols.size >= 4) {
                        val iface = cols[0]
                        val destHex = cols[1]
                        val gwHex = cols[2]
                        val flags = cols[3].toIntOrNull(16) ?: 0
                        // Default route (dest 00000000) with RTF_UP (0x1) & RTF_GATEWAY (0x2)
                        if (destHex == "00000000" && (flags and 0x3) == 0x3 && gwHex.length == 8) {
                            val gwRaw = gwHex.toLongOrNull(16) ?: 0L
                            if (gwRaw != 0L) {
                                // /proc/net/route stores IPv4 in little-endian hex on Android/Linux ARM/x86
                                val b0 = (gwRaw and 0xFF).toInt()
                                val b1 = ((gwRaw shr 8) and 0xFF).toInt()
                                val b2 = ((gwRaw shr 16) and 0xFF).toInt()
                                val b3 = ((gwRaw shr 24) and 0xFF).toInt()
                                val gwIp = "$b0.$b1.$b2.$b3"
                                if (gwIp != "0.0.0.0") {
                                    candidates.add(iface to gwIp)
                                }
                            }
                        }
                    }
                }
                if (preferredIface != null) {
                    candidates.firstOrNull { it.first == preferredIface }?.second?.let { return it }
                }
                candidates.firstOrNull()?.second?.let { return it }
            }
        } catch (_: Exception) { }

        // If kernel route table isn't readable, infer .1 only if local LAN IP is active & non-loopback
        if (!localIp.isNullOrBlank()) {
            val parts = localIp.split(".")
            if (parts.size == 4 && parts[3] != "1") {
                return "${parts[0]}.${parts[1]}.${parts[2]}.1"
            }
        }
        return null
    }

    fun getSuggestedRouterIp(): String? {
        val info = getDeviceIpInfo() ?: return null
        return info.gatewayIp ?: detectDefaultGatewayIp(info.interfaceName, info.ip)
    }

    fun getPrimaryWifiNetwork(): NetworkInfo? {
        val nets = getLocalNetworks()
        return nets.firstOrNull { !it.isVpn && !it.ip.startsWith("127.") } ?: nets.firstOrNull()
    }

    fun getPrimaryPrefix(): String? {
        val preferred = getPrimaryWifiNetwork() ?: return null
        val ipPart = preferred.subnet.substringBefore('/')
        val octets = ipPart.split('.')
        return if (octets.size == 4) "${octets[0]}.${octets[1]}.${octets[2]}." else null
    }

    fun ipv4ToInt(ip: String): Int? {
        val parts = ip.trim().split('.')
        if (parts.size != 4) return null
        var acc = 0
        for (p in parts) {
            val v = p.toIntOrNull() ?: return null
            if (v !in 0..255) return null
            acc = (acc shl 8) or v
        }
        return acc
    }

    fun netmaskToPrefixLength(netmask: String): Int? {
        val mask = ipv4ToInt(netmask) ?: return null
        var prefix = 0
        var seenZero = false
        for (bit in 31 downTo 0) {
            val isOne = ((mask ushr bit) and 1) == 1
            if (isOne) {
                if (seenZero) return null
                prefix++
            } else {
                seenZero = true
            }
        }
        return prefix
    }

    fun isIpInSubnet(candidateIp: String, referenceIp: String, netmask: String?): Boolean {
        val cand = ipv4ToInt(candidateIp) ?: return false
        val ref = ipv4ToInt(referenceIp) ?: return false
        val prefix = netmask?.let { netmaskToPrefixLength(it) }?.takeIf { it in 1..32 } ?: 24
        val mask = if (prefix == 32) -1 else -1 shl (32 - prefix)
        return (cand and mask) == (ref and mask)
    }

    fun computeBroadcastAddress(ip: String, netmask: String?): String? {
        val addr = ipv4ToInt(ip) ?: return null
        val mask = netmask?.let { ipv4ToInt(it) } ?: (-1 shl 8)
        val bc = addr or mask.inv()
        return "${(bc ushr 24) and 255}.${(bc ushr 16) and 255}.${(bc ushr 8) and 255}.${bc and 255}"
    }

    fun isIpInCidr(ip: String, cidr: String): Boolean {
        val parts = cidr.trim().split('/')
        if (parts.size != 2) return false
        val cand = ipv4ToInt(ip) ?: return false
        val net = ipv4ToInt(parts[0]) ?: return false
        val prefix = parts[1].toIntOrNull()?.takeIf { it in 0..32 } ?: return false
        val mask = when (prefix) {
            0 -> 0
            32 -> -1
            else -> -1 shl (32 - prefix)
        }
        return (cand and mask) == (net and mask)
    }

    fun slash24Prefix(cidrOrIp: String): String {
        val ipPart = cidrOrIp.trim().substringBefore('/')
        val octets = ipPart.split('.')
        return if (octets.size == 4 && octets.all { it.toIntOrNull() in 0..255 }) {
            "${octets[0]}.${octets[1]}.${octets[2]}."
        } else {
            ipPart
        }
    }

    fun enumerateCidrHosts(cidr: String, maxHosts: Int = 254): List<String> {
        val parts = cidr.trim().split('/')
        val baseIp = ipv4ToInt(parts[0]) ?: return emptyList()
        val prefix = parts.getOrNull(1)?.toIntOrNull()?.takeIf { it in 16..30 } ?: 24
        val mask = -1 shl (32 - prefix)
        val network = baseIp and mask
        val broadcast = network or mask.inv()
        val totalUsable = (broadcast.toLong() and 0xFFFFFFFFL) - (network.toLong() and 0xFFFFFFFFL) - 1L
        if (totalUsable <= 0L) return emptyList()
        val cap = maxHosts.coerceIn(1, 1024).toLong()
        val firstHost = (network.toLong() and 0xFFFFFFFFL) + 1L
        val lastHost = (broadcast.toLong() and 0xFFFFFFFFL) - 1L
        val start = if (totalUsable <= cap) {
            firstHost
        } else {
            // Center window around the host's /24 when subnet is larger than /24
            val hostUnsigned = baseIp.toLong() and 0xFFFFFFFFL
            (hostUnsigned - cap / 2L).coerceIn(firstHost, lastHost - cap + 1L)
        }
        val end = minOf(lastHost, start + cap - 1L)
        val out = ArrayList<String>((end - start + 1L).toInt())
        var cur = start
        while (cur <= end) {
            val v = cur.toInt()
            out.add("${(v ushr 24) and 255}.${(v ushr 16) and 255}.${(v ushr 8) and 255}.${v and 255}")
            cur++
        }
        return out
    }

    fun isSafeHostOrIp(rawHost: String): Boolean {
        val host = rawHost.trim()
        if (host.isEmpty() || host.length > 253 || host.startsWith("-")) return false
        if (host.any { it.isWhitespace() || it.code < 32 }) return false

        // Strict IPv4 check
        val ipv4Regex = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""")
        val ipv4Match = ipv4Regex.matchEntire(host)
        if (ipv4Match != null) {
            return ipv4Match.groupValues.drop(1).all { octet ->
                val v = octet.toIntOrNull()
                v != null && v in 0..255
            }
        }

        // Strict IPv6 literal check (RFC 4291 structure, no leading '-', at most one '::')
        val unwrapped = host.removePrefix("[").removeSuffix("]")
        if (unwrapped.contains(':')) {
            if (host.startsWith("[") != host.endsWith("]")) return false
            val withoutZone = unwrapped.substringBefore('%')
            val zone = unwrapped.substringAfter('%', "")
            if (unwrapped.contains('%') && !zone.matches(Regex("""^[A-Za-z0-9._-]+$"""))) return false
            if (!withoutZone.matches(Regex("""^[0-9a-fA-F:]+$"""))) return false
            if (withoutZone.count { it == ':' } < 2 || withoutZone.contains(":::")) return false
            val doubleColonCount = withoutZone.split("::").size - 1
            if (doubleColonCount > 1) return false
            val groups = withoutZone.split(':').filter { it.isNotEmpty() }
            if (groups.any { it.length > 4 }) return false
            return if (doubleColonCount == 0) groups.size == 8 else groups.size < 8
        }

        // RFC 1123 hostname
        val hostRegex = Regex("""^[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?(\.[A-Za-z0-9]([A-Za-z0-9-]{0,61}[A-Za-z0-9])?)*$""")
        return hostRegex.matches(host)
    }

    fun isPrivateOrLocalAddress(rawHost: String): Boolean {
        val clean = rawHost.trim().removePrefix("[").removeSuffix("]").lowercase(java.util.Locale.ROOT)
        if (clean.isBlank()) return false
        if (clean == "localhost" || clean == "127.0.0.1" || clean == "::1" ||
            clean.endsWith(".local") || clean.endsWith(".lan") || clean.endsWith(".home")
        ) {
            return true
        }
        val ipv4 = Regex("""^(\d{1,3})\.(\d{1,3})\.(\d{1,3})\.(\d{1,3})$""").matchEntire(clean)
        if (ipv4 != null) {
            val octets = ipv4.groupValues.drop(1).mapNotNull { it.toIntOrNull() }
            if (octets.size == 4 && octets.all { it in 0..255 }) {
                val b0 = octets[0]
                val b1 = octets[1]
                if (b0 == 10 || b0 == 127) return true
                if (b0 == 172 && b1 in 16..31) return true
                if (b0 == 192 && b1 == 168) return true
                if (b0 == 169 && b1 == 254) return true
                // Carrier-Grade NAT 100.64.0.0/10 (common in WISP CPEs)
                if (b0 == 100 && (b1 and 0xC0) == 64) return true
                return false
            }
        }
        return runCatching {
            val addr = InetAddress.getByName(clean)
            addr.isSiteLocalAddress || addr.isLoopbackAddress || addr.isLinkLocalAddress
        }.getOrDefault(false)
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
