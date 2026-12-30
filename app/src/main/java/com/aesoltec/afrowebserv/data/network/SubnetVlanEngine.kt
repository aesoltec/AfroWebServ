package com.aesoltec.afrowebserv.data.network

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.util.Locale

enum class VendorCliTarget(val label: String, val ext: String) {
    MIKROTIK("MikroTik RouterOS", "rsc"),
    CISCO_IOS("Cisco IOS / Catalyst", "txt"),
    LINUX_NETPLAN("Linux / Netplan", "yaml"),
    UBIQUITI_EDGEOS("Ubiquiti EdgeOS", "txt")
}

data class SubnetCalculation(
    val inputIp: String,
    val prefix: Int,
    val networkAddress: String,
    val broadcastAddress: String,
    val firstUsable: String,
    val lastUsable: String,
    val subnetMask: String,
    val wildcardMask: String,
    val totalAddresses: Long,
    val usableHosts: Long,
    val ipClass: String,
    val scope: String,
    val binaryIpBits: String, // 32 chars '0'/'1'
    val binaryMaskBits: String,
    val networkLong: Long,
    val broadcastLong: Long
) {
    val cidr: String get() = "$networkAddress/$prefix"

    fun toRouterOsSnippet(iface: String = "bridge1"): String {
        val poolStart = SubnetVlanEngine.longToIp((networkLong + 10L).coerceAtMost(broadcastLong - 1L))
        val poolEnd = SubnetVlanEngine.longToIp((broadcastLong - 5L).coerceAtLeast(networkLong + 2L))
        return buildString {
            appendLine("# Subnet $cidr ($usableHosts hôtes utilisables)")
            appendLine("/ip address add address=$firstUsable/$prefix interface=$iface comment=\"Passerelle $cidr\"")
            if (prefix <= 30) {
                appendLine("/ip pool add name=pool-$prefix-${networkAddress.substringAfterLast('.')} ranges=$poolStart-$poolEnd")
                appendLine("/ip dhcp-server network add address=$cidr gateway=$firstUsable dns-server=$firstUsable,8.8.8.8")
            }
        }.trim()
    }

    fun toVendorSnippet(target: VendorCliTarget, iface: String = "eth0"): String = when (target) {
        VendorCliTarget.MIKROTIK -> toRouterOsSnippet("bridge1")
        VendorCliTarget.CISCO_IOS -> buildString {
            appendLine("! Cisco IOS — Sous-réseau $cidr")
            appendLine("interface GigabitEthernet0/1")
            appendLine(" ip address $firstUsable $subnetMask")
            appendLine(" no shutdown")
            if (prefix <= 30) {
                appendLine("ip dhcp pool POOL-${networkAddress.replace('.', '-')}")
                appendLine(" network $networkAddress $subnetMask")
                appendLine(" default-router $firstUsable")
                appendLine(" dns-server $firstUsable 8.8.8.8")
            }
        }.trim()
        VendorCliTarget.LINUX_NETPLAN -> buildString {
            appendLine("# /etc/netplan/01-lan.yaml — $cidr")
            appendLine("network:")
            appendLine("  version: 2")
            appendLine("  ethernets:")
            appendLine("    $iface:")
            appendLine("      addresses: [$firstUsable/$prefix]")
            appendLine("      nameservers:")
            appendLine("        addresses: [1.1.1.1, 8.8.8.8]")
        }.trim()
        VendorCliTarget.UBIQUITI_EDGEOS -> buildString {
            appendLine("# Ubiquiti EdgeOS / VyOS — $cidr")
            appendLine("configure")
            appendLine("set interfaces ethernet $iface address $firstUsable/$prefix")
            if (prefix <= 30) {
                val poolStart = SubnetVlanEngine.longToIp((networkLong + 10L).coerceAtMost(broadcastLong - 1L))
                val poolEnd = SubnetVlanEngine.longToIp((broadcastLong - 5L).coerceAtLeast(networkLong + 2L))
                appendLine("set service dhcp-server shared-network-name LAN_$prefix subnet $cidr default-router $firstUsable")
                appendLine("set service dhcp-server shared-network-name LAN_$prefix subnet $cidr start $poolStart stop $poolEnd")
            }
            appendLine("commit ; save")
        }.trim()
    }
}

data class SplitSubnetItem(
    val index: Int,
    val name: String,
    val networkAddress: String,
    val prefix: Int,
    val gateway: String,
    val firstHost: String,
    val lastHost: String,
    val broadcast: String,
    val usableHosts: Long,
    val requestedHosts: Long? = null,
    val vlanId: Int? = null,
    val networkLong: Long = 0L,
    val broadcastLong: Long = 0L
) {
    val cidr: String get() = "$networkAddress/$prefix"
    val utilizationPct: Int
        get() = if (requestedHosts != null && usableHosts > 0) {
            ((requestedHosts.toDouble() / usableHosts.toDouble()) * 100.0).toInt().coerceIn(0, 100)
        } else 100
}

data class VlsmRequirement(
    val id: String,
    val name: String,
    val hostsNeeded: Int,
    val vlanId: Int? = null
)

data class VlsmResult(
    val allocations: List<SplitSubnetItem>,
    val remainingAddresses: Long,
    val overflowSegments: List<String>
)

data class VlanPlanEntry(
    val id: String,
    val vlanId: Int,
    val name: String,
    val cidr: String,
    val parentInterface: String = "bridge1",
    val taggedPorts: String = "ether1",
    val untaggedPorts: String = "",
    val enableDhcp: Boolean = true,
    val isolated: Boolean = false
)

object VlanPlanStore {
    private const val PREFS = "afro_vlan_plan_prefs"
    private const val KEY_LIST = "vlan_entries_json"

    fun load(context: Context): List<VlanPlanEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_LIST, null) ?: return defaultPlan()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                VlanPlanEntry(
                    id = o.optString("id", "vlan_$i"),
                    vlanId = o.optInt("vlanId", 10),
                    name = o.optString("name", "VLAN-${o.optInt("vlanId", 10)}"),
                    cidr = o.optString("cidr", "10.10.10.0/24"),
                    parentInterface = o.optString("parent", "bridge1"),
                    taggedPorts = o.optString("tagged", "ether1"),
                    untaggedPorts = o.optString("untagged", ""),
                    enableDhcp = o.optBoolean("dhcp", true),
                    isolated = o.optBoolean("isolated", false)
                )
            }
        }.getOrDefault(defaultPlan())
    }

    fun save(context: Context, entries: List<VlanPlanEntry>) {
        val arr = JSONArray()
        entries.forEach { e ->
            arr.put(JSONObject().apply {
                put("id", e.id)
                put("vlanId", e.vlanId)
                put("name", e.name)
                put("cidr", e.cidr)
                put("parent", e.parentInterface)
                put("tagged", e.taggedPorts)
                put("untagged", e.untaggedPorts)
                put("dhcp", e.enableDhcp)
                put("isolated", e.isolated)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_LIST, arr.toString())
            .apply()
    }

    private fun defaultPlan(): List<VlanPlanEntry> = listOf(
        VlanPlanEntry("v10", 10, "ADMIN-MGMT", "10.10.10.0/24", "bridge1", "ether1,ether2", "ether3", true, false),
        VlanPlanEntry("v20", 20, "HOTSPOT-WIFI", "10.10.20.0/22", "bridge1", "ether1,ether2", "ether4", true, true),
        VlanPlanEntry("v30", 30, "CAMERAS-IOT", "10.10.30.0/24", "bridge1", "ether1", "ether5", true, true)
    )
}

object SubnetVlanEngine {

    fun ipToLong(ip: String): Long? {
        val parts = ip.trim().split(".")
        if (parts.size != 4) return null
        var res = 0L
        for (p in parts) {
            val octet = p.toIntOrNull() ?: return null
            if (octet !in 0..255) return null
            res = (res shl 8) or octet.toLong()
        }
        return res and 0xFFFFFFFFL
    }

    fun longToIp(value: Long): String {
        val v = value and 0xFFFFFFFFL
        return "${(v shr 24) and 0xFF}.${(v shr 16) and 0xFF}.${(v shr 8) and 0xFF}.${v and 0xFF}"
    }

    fun prefixToMaskLong(prefix: Int): Long {
        val p = prefix.coerceIn(0, 32)
        if (p == 0) return 0L
        return ((0xFFFFFFFFL shl (32 - p)) and 0xFFFFFFFFL)
    }

    fun maskIpToPrefix(maskIp: String): Int? {
        val m = ipToLong(maskIp) ?: return null
        // Verify contiguous 1-bits followed by 0-bits
        var seenZero = false
        var count = 0
        for (bit in 31 downTo 0) {
            val isOne = ((m ushr bit) and 1L) == 1L
            if (isOne) {
                if (seenZero) return null
                count++
            } else {
                seenZero = true
            }
        }
        return count
    }

    fun parseCidrInput(input: String, fallbackPrefix: Int? = null): Pair<String, Int>? {
        val trimmed = input.trim()
        if (trimmed.isEmpty()) return null
        return if (trimmed.contains("/")) {
            val parts = trimmed.split("/", limit = 2)
            val ip = parts[0].trim()
            val pref = parts[1].trim().toIntOrNull() ?: return null
            if (ipToLong(ip) == null || pref !in 0..32) return null
            ip to pref
        } else {
            val pref = fallbackPrefix ?: 24
            if (ipToLong(trimmed) == null || pref !in 0..32) return null
            trimmed to pref
        }
    }

    fun calculate(ip: String, prefix: Int): SubnetCalculation? {
        val ipLong = ipToLong(ip) ?: return null
        val p = prefix.coerceIn(0, 32)
        val maskLong = prefixToMaskLong(p)
        val wildcardLong = maskLong.inv() and 0xFFFFFFFFL
        val netLong = ipLong and maskLong
        val bcastLong = netLong or wildcardLong
        val total = 1L shl (32 - p)
        val usable = when (p) {
            32 -> 1L
            31 -> 2L
            else -> (total - 2L).coerceAtLeast(0L)
        }
        val firstUsable = if (p >= 31) netLong else netLong + 1L
        val lastUsable = if (p >= 31) bcastLong else bcastLong - 1L
        val firstOctet = ((ipLong shr 24) and 0xFFL).toInt()
        val secondOctet = ((ipLong shr 16) and 0xFFL).toInt()

        val ipClass = when {
            firstOctet in 0..127 -> "A"
            firstOctet in 128..191 -> "B"
            firstOctet in 192..223 -> "C"
            firstOctet in 224..239 -> "D (Multicast)"
            else -> "E (Réservée)"
        }
        val scope = when {
            firstOctet == 10 -> "Privé (RFC 1918)"
            firstOctet == 172 && secondOctet in 16..31 -> "Privé (RFC 1918)"
            firstOctet == 192 && secondOctet == 168 -> "Privé (RFC 1918)"
            firstOctet == 100 && secondOctet in 64..127 -> "CGNAT (RFC 6598)"
            firstOctet == 169 && secondOctet == 254 -> "Link-Local"
            firstOctet == 127 -> "Loopback"
            firstOctet >= 224 -> "Multicast / Réservé"
            else -> "Public"
        }

        val ipBits = ipLong.toString(2).padStart(32, '0')
        val maskBits = maskLong.toString(2).padStart(32, '0')

        return SubnetCalculation(
            inputIp = longToIp(ipLong),
            prefix = p,
            networkAddress = longToIp(netLong),
            broadcastAddress = longToIp(bcastLong),
            firstUsable = longToIp(firstUsable),
            lastUsable = longToIp(lastUsable),
            subnetMask = longToIp(maskLong),
            wildcardMask = longToIp(wildcardLong),
            totalAddresses = total,
            usableHosts = usable,
            ipClass = ipClass,
            scope = scope,
            binaryIpBits = ipBits,
            binaryMaskBits = maskBits,
            networkLong = netLong,
            broadcastLong = bcastLong
        )
    }

    fun splitEqual(parentCidr: String, newPrefix: Int, maxOutput: Int = 64): List<SplitSubnetItem> {
        val (ip, parentPrefix) = parseCidrInput(parentCidr) ?: return emptyList()
        val parentCalc = calculate(ip, parentPrefix) ?: return emptyList()
        if (newPrefix !in parentPrefix..30) return emptyList()

        val blockCountLong = 1L shl (newPrefix - parentPrefix)
        val count = blockCountLong.coerceAtMost(maxOutput.toLong()).toInt()
        val blockSize = 1L shl (32 - newPrefix)
        val items = mutableListOf<SplitSubnetItem>()
        for (i in 0 until count) {
            val net = parentCalc.networkLong + (i * blockSize)
            val bcast = net + blockSize - 1L
            items.add(
                SplitSubnetItem(
                    index = i + 1,
                    name = "Sous-réseau ${i + 1}",
                    networkAddress = longToIp(net),
                    prefix = newPrefix,
                    gateway = longToIp(net + 1L),
                    firstHost = longToIp(net + 1L),
                    lastHost = longToIp(bcast - 1L),
                    broadcast = longToIp(bcast),
                    usableHosts = (blockSize - 2L).coerceAtLeast(0L),
                    networkLong = net,
                    broadcastLong = bcast
                )
            )
        }
        return items
    }

    fun prefixForHosts(neededHosts: Int): Int {
        val target = (neededHosts.coerceAtLeast(1) + 2L)
        var hostBits = 2
        while ((1L shl hostBits) < target && hostBits < 24) {
            hostBits++
        }
        return (32 - hostBits).coerceIn(8, 30)
    }

    fun allocateVlsm(parentCidr: String, requirements: List<VlsmRequirement>): VlsmResult {
        val (ip, parentPrefix) = parseCidrInput(parentCidr)
            ?: return VlsmResult(emptyList(), 0L, requirements.map { it.name })
        val parent = calculate(ip, parentPrefix)
            ?: return VlsmResult(emptyList(), 0L, requirements.map { it.name })

        val sorted = requirements.filter { it.hostsNeeded > 0 }.sortedByDescending { it.hostsNeeded }
        var cursor = parent.networkLong
        val allocations = mutableListOf<SplitSubnetItem>()
        val overflows = mutableListOf<String>()
        var usedAddresses = 0L

        sorted.forEachIndexed { idx, req ->
            val p = prefixForHosts(req.hostsNeeded)
            val blockSize = 1L shl (32 - p)
            // Align cursor to block boundary
            val alignedCursor = if (cursor % blockSize == 0L) cursor else ((cursor / blockSize) + 1L) * blockSize
            val end = alignedCursor + blockSize - 1L
            if (end > parent.broadcastLong || p < parentPrefix) {
                overflows.add("${req.name} (${req.hostsNeeded} hôtes)")
            } else {
                allocations.add(
                    SplitSubnetItem(
                        index = idx + 1,
                        name = req.name.ifBlank { "Segment ${idx + 1}" },
                        networkAddress = longToIp(alignedCursor),
                        prefix = p,
                        gateway = longToIp(alignedCursor + 1L),
                        firstHost = longToIp(alignedCursor + 1L),
                        lastHost = longToIp(end - 1L),
                        broadcast = longToIp(end),
                        usableHosts = (blockSize - 2L).coerceAtLeast(0L),
                        requestedHosts = req.hostsNeeded.toLong(),
                        vlanId = req.vlanId,
                        networkLong = alignedCursor,
                        broadcastLong = end
                    )
                )
                cursor = end + 1L
                usedAddresses += blockSize
            }
        }

        val remaining = (parent.totalAddresses - usedAddresses).coerceAtLeast(0L)
        return VlsmResult(allocations, remaining, overflows)
    }

    fun detectVlanConflicts(entries: List<VlanPlanEntry>): List<String> {
        val warnings = mutableListOf<String>()
        // Duplicate VLAN IDs
        val dupIds = entries.groupBy { it.vlanId }.filter { it.value.size > 1 }.keys
        dupIds.forEach { id -> warnings.add("VLAN ID $id utilisé plusieurs fois") }

        // Reserved VLAN IDs
        entries.forEach { e ->
            if (e.vlanId !in 1..4094) warnings.add("VLAN ID ${e.vlanId} invalide (1–4094)")
            if (e.vlanId == 1) warnings.add("VLAN 1 (${e.name}) : VLAN natif par défaut (recommandé d'éviter en prod)")
        }

        // Overlapping subnets
        val parsed = entries.mapNotNull { e ->
            val p = parseCidrInput(e.cidr) ?: return@mapNotNull null
            val calc = calculate(p.first, p.second) ?: return@mapNotNull null
            e to calc
        }
        for (i in parsed.indices) {
            for (j in i + 1 until parsed.size) {
                val (e1, c1) = parsed[i]
                val (e2, c2) = parsed[j]
                val overlaps = c1.networkLong <= c2.broadcastLong && c2.networkLong <= c1.broadcastLong
                if (overlaps) {
                    warnings.add("Chevauchement IP : ${e1.name} (${c1.cidr}) ↔ ${e2.name} (${c2.cidr})")
                }
            }
        }
        return warnings
    }

    fun generateSplitRouterOsScript(items: List<SplitSubnetItem>, parentIface: String = "bridge1"): String {
        val sb = StringBuilder()
        sb.appendLine("# ========================================================")
        sb.appendLine("# Script RouterOS v6/v7 — Découpage Sous-réseaux / VLSM")
        sb.appendLine("# Généré par AfroWebServ · AESOLTEC")
        sb.appendLine("# ========================================================")
        items.forEachIndexed { idx, item ->
            val cleanName = item.name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "net-${idx + 1}" }
            val ifaceName = if (item.vlanId != null) {
                val vName = "vlan${item.vlanId}-$cleanName"
                sb.appendLine("/interface vlan add name=\"$vName\" vlan-id=${item.vlanId} interface=$parentIface")
                vName
            } else {
                parentIface
            }
            val poolStart = longToIp((item.networkLong + 10L).coerceAtMost(item.broadcastLong - 1L))
            val poolEnd = longToIp((item.broadcastLong - 2L).coerceAtLeast(item.networkLong + 2L))
            sb.appendLine("/ip address add address=${item.gateway}/${item.prefix} interface=\"$ifaceName\" comment=\"${item.name}\"")
            sb.appendLine("/ip pool add name=\"pool-$cleanName\" ranges=$poolStart-$poolEnd")
            sb.appendLine("/ip dhcp-server add name=\"dhcp-$cleanName\" interface=\"$ifaceName\" address-pool=\"pool-$cleanName\" disabled=no")
            sb.appendLine("/ip dhcp-server network add address=${item.cidr} gateway=${item.gateway} dns-server=${item.gateway},8.8.8.8 comment=\"${item.name}\"")
            sb.appendLine()
        }
        return sb.toString().trim()
    }

    fun generateVlanRouterOsScript(entries: List<VlanPlanEntry>): String {
        val sb = StringBuilder()
        sb.appendLine("# ========================================================")
        sb.appendLine("# Plan VLAN & Bridge Filtering MikroTik (RouterOS v6/v7)")
        sb.appendLine("# Généré par AfroWebServ · AESOLTEC")
        sb.appendLine("# ========================================================")
        entries.sortedBy { it.vlanId }.forEach { e ->
            val slug = e.name.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9]+"), "-").trim('-').ifBlank { "vlan-${e.vlanId}" }
            val vlanIface = "vlan${e.vlanId}-$slug"
            sb.appendLine("# --- VLAN ${e.vlanId} : ${e.name} (${e.cidr}) ---")
            sb.appendLine("/interface vlan add name=\"$vlanIface\" vlan-id=${e.vlanId} interface=${e.parentInterface}")
            if (e.taggedPorts.isNotBlank() || e.untaggedPorts.isNotBlank()) {
                val tagged = buildString {
                    append(e.parentInterface)
                    if (e.taggedPorts.isNotBlank()) append(",").append(e.taggedPorts.trim())
                }
                val untaggedPart = if (e.untaggedPorts.isNotBlank()) " untagged=${e.untaggedPorts.trim()}" else ""
                sb.appendLine("/interface bridge vlan add bridge=${e.parentInterface} vlan-ids=${e.vlanId} tagged=$tagged$untaggedPart")
            }
            val parsed = parseCidrInput(e.cidr)
            val calc = parsed?.let { calculate(it.first, it.second) }
            if (calc != null) {
                sb.appendLine("/ip address add address=${calc.firstUsable}/${calc.prefix} interface=\"$vlanIface\" comment=\"${e.name}\"")
                if (e.enableDhcp && calc.prefix <= 30) {
                    val poolStart = longToIp((calc.networkLong + 10L).coerceAtMost(calc.broadcastLong - 1L))
                    val poolEnd = longToIp((calc.broadcastLong - 2L).coerceAtLeast(calc.networkLong + 2L))
                    sb.appendLine("/ip pool add name=\"pool-v${e.vlanId}\" ranges=$poolStart-$poolEnd")
                    sb.appendLine("/ip dhcp-server add name=\"dhcp-v${e.vlanId}\" interface=\"$vlanIface\" address-pool=\"pool-v${e.vlanId}\" disabled=no")
                    sb.appendLine("/ip dhcp-server network add address=${calc.cidr} gateway=${calc.firstUsable} dns-server=${calc.firstUsable},8.8.8.8")
                }
            }
            if (e.isolated) {
                sb.appendLine("/ip firewall filter add chain=forward in-interface=\"$vlanIface\" out-interface=!ether1 action=drop comment=\"Isoler VLAN ${e.vlanId}\"")
            }
            sb.appendLine()
        }
        sb.appendLine("# Activez le filtrage VLAN uniquement après vérification de votre accès admin :")
        sb.appendLine("# /interface bridge set ${entries.firstOrNull()?.parentInterface ?: "bridge1"} vlan-filtering=yes")
        return sb.toString().trim()
    }

    fun generateSplitVendorScript(
        items: List<SplitSubnetItem>,
        target: VendorCliTarget,
        parentIface: String = "bridge1"
    ): String {
        if (target == VendorCliTarget.MIKROTIK) return generateSplitRouterOsScript(items, parentIface)
        val sb = StringBuilder()
        when (target) {
            VendorCliTarget.CISCO_IOS -> {
                sb.appendLine("! Configuration Cisco IOS — Découpage VLSM")
                items.forEachIndexed { idx, item ->
                    val mask = longToIp(prefixToMaskLong(item.prefix))
                    val sub = item.vlanId ?: (idx + 10)
                    sb.appendLine("interface GigabitEthernet0/1.$sub")
                    sb.appendLine(" description ${item.name}")
                    sb.appendLine(" encapsulation dot1Q $sub")
                    sb.appendLine(" ip address ${item.gateway} $mask")
                }
            }
            VendorCliTarget.LINUX_NETPLAN -> {
                sb.appendLine("# /etc/netplan/02-vlsm-vlans.yaml")
                sb.appendLine("network:")
                sb.appendLine("  version: 2")
                sb.appendLine("  vlans:")
                items.forEachIndexed { idx, item ->
                    val vid = item.vlanId ?: (idx + 10)
                    sb.appendLine("    vlan$vid:")
                    sb.appendLine("      id: $vid")
                    sb.appendLine("      link: eth0")
                    sb.appendLine("      addresses: [${item.gateway}/${item.prefix}]")
                }
            }
            VendorCliTarget.UBIQUITI_EDGEOS -> {
                sb.appendLine("# Ubiquiti EdgeOS / VyOS — VLSM")
                sb.appendLine("configure")
                items.forEachIndexed { idx, item ->
                    val vid = item.vlanId ?: (idx + 10)
                    sb.appendLine("set interfaces ethernet eth0 vif $vid description \"${item.name}\"")
                    sb.appendLine("set interfaces ethernet eth0 vif $vid address ${item.gateway}/${item.prefix}")
                }
                sb.appendLine("commit ; save")
            }
            VendorCliTarget.MIKROTIK -> Unit
        }
        return sb.toString().trim()
    }

    fun generateVlanVendorScript(entries: List<VlanPlanEntry>, target: VendorCliTarget): String {
        if (target == VendorCliTarget.MIKROTIK) return generateVlanRouterOsScript(entries)
        val sorted = entries.sortedBy { it.vlanId }
        val sb = StringBuilder()
        when (target) {
            VendorCliTarget.CISCO_IOS -> {
                sb.appendLine("! Plan VLAN Cisco IOS / Catalyst")
                sorted.forEach { e ->
                    val parsed = parseCidrInput(e.cidr)
                    val calc = parsed?.let { calculate(it.first, it.second) }
                    sb.appendLine("vlan ${e.vlanId}")
                    sb.appendLine(" name ${e.name.replace(' ', '_')}")
                    if (calc != null) {
                        sb.appendLine("interface Vlan${e.vlanId}")
                        sb.appendLine(" description ${e.name}")
                        sb.appendLine(" ip address ${calc.firstUsable} ${calc.subnetMask}")
                        sb.appendLine(" no shutdown")
                        if (e.enableDhcp && calc.prefix <= 30) {
                            sb.appendLine("ip dhcp pool VLAN_${e.vlanId}")
                            sb.appendLine(" network ${calc.networkAddress} ${calc.subnetMask}")
                            sb.appendLine(" default-router ${calc.firstUsable}")
                            sb.appendLine(" dns-server ${calc.firstUsable} 8.8.8.8")
                        }
                    }
                    sb.appendLine("!")
                }
            }
            VendorCliTarget.LINUX_NETPLAN -> {
                sb.appendLine("# /etc/netplan/10-vlans.yaml")
                sb.appendLine("network:")
                sb.appendLine("  version: 2")
                sb.appendLine("  vlans:")
                sorted.forEach { e ->
                    val parsed = parseCidrInput(e.cidr)
                    val calc = parsed?.let { calculate(it.first, it.second) }
                    val gw = calc?.let { "${it.firstUsable}/${it.prefix}" } ?: e.cidr
                    sb.appendLine("    vlan.${e.vlanId}:")
                    sb.appendLine("      id: ${e.vlanId}")
                    sb.appendLine("      link: eth0")
                    sb.appendLine("      addresses: [$gw]")
                }
            }
            VendorCliTarget.UBIQUITI_EDGEOS -> {
                sb.appendLine("# Plan VLAN Ubiquiti EdgeOS")
                sb.appendLine("configure")
                sorted.forEach { e ->
                    val parsed = parseCidrInput(e.cidr)
                    val calc = parsed?.let { calculate(it.first, it.second) }
                    sb.appendLine("set interfaces ethernet eth0 vif ${e.vlanId} description \"${e.name}\"")
                    if (calc != null) {
                        sb.appendLine("set interfaces ethernet eth0 vif ${e.vlanId} address ${calc.firstUsable}/${calc.prefix}")
                    }
                }
                sb.appendLine("commit ; save")
            }
            VendorCliTarget.MIKROTIK -> Unit
        }
        return sb.toString().trim()
    }
}
