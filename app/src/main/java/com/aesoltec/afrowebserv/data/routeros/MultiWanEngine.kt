package com.aesoltec.afrowebserv.data.routeros

import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

enum class WanAcquisitionType(val label: String) {
    DHCP("DHCP (Box / Modem FAI)"),
    STATIC("IP Statique / Fibre Pro"),
    PPPOE("PPPoE Client (Identifiants)")
}

enum class MultiWanStrategy(val title: String, val subtitle: String) {
    PCC_WEIGHTED(
        "Combiner FAI · PCC Pondéré",
        "Agrège 2 ou 3 FAI proportionnellement à leur débit (ex. 2:1 ou 1:1:1)"
    ),
    HYBRID_COMBINE_BACKUP(
        "Combiner + Secours (Hybride)",
        "Combine les FAI actifs par PCC et garde le(s) WAN Backup en secours pur"
    ),
    FAILOVER_ONLY(
        "Principal + Backup Failover",
        "Tout le trafic sur le WAN prioritaire ; bascule automatique si coupure FAI"
    ),
    ECMP(
        "ECMP · Équilibrage IP Symétrique",
        "Partage égal au niveau routage sans règles mangle complexes"
    ),
    NTH_ROUND_ROBIN(
        "NTH · Round-Robin Strict",
        "Alterne chaque nouvelle connexion tour à tour entre les ports WAN actifs"
    )
}

enum class PccClassifier(val rosValue: String, val label: String) {
    BOTH_ADDRESSES_AND_PORTS("both-addresses-and-ports", "IP Src+Dst & Ports (Débit max)"),
    BOTH_ADDRESSES("both-addresses", "IP Source + Dest (Équilibré & sûr)"),
    SRC_ADDRESS("src-address", "IP Source (Ultra-stable banques/HTTPS)"),
    SRC_ADDRESS_AND_PORT("src-address-and-port", "IP Source + Port")
}

data class WanMemberConfig(
    val id: String,
    val name: String,
    val interfaceName: String,
    val linkType: WanAcquisitionType = WanAcquisitionType.DHCP,
    val staticIpCidr: String = "",
    val gatewayIp: String = "",
    val pppoeUser: String = "",
    val pppoePass: String = "",
    val weight: Int = 1,
    val estimatedMbps: Int = 50,
    val isBackupOnly: Boolean = false,
    val checkHost: String = "1.1.1.1",
    val enabled: Boolean = true
)

data class PbrExceptionRule(
    val id: String,
    val label: String,
    val srcAddressOrCidr: String,
    val targetWanName: String,
    val protocol: String = "",
    val dstPort: String = ""
)

data class MultiWanPlan(
    val isRosV7: Boolean = true,
    val strategy: MultiWanStrategy = MultiWanStrategy.PCC_WEIGHTED,
    val pccClassifier: PccClassifier = PccClassifier.BOTH_ADDRESSES_AND_PORTS,
    val lanBypassCidrs: List<String> = listOf("10.0.0.0/8", "172.16.0.0/12", "192.168.0.0/16"),
    val protectFastTrack: Boolean = true,
    val stickyHttps443: Boolean = true,
    val recursiveFailover: Boolean = true,
    val enableNetwatchScripts: Boolean = true,
    val masqueradeAllWans: Boolean = true,
    val wans: List<WanMemberConfig> = defaultWans(),
    val pbrExceptions: List<PbrExceptionRule> = emptyList()
) {
    companion object {
        fun defaultWans(): List<WanMemberConfig> = listOf(
            WanMemberConfig(
                id = "wan1",
                name = "WAN1",
                interfaceName = "ether1",
                linkType = WanAcquisitionType.DHCP,
                weight = 2,
                estimatedMbps = 100,
                isBackupOnly = false,
                checkHost = "1.1.1.1",
                enabled = true
            ),
            WanMemberConfig(
                id = "wan2",
                name = "WAN2",
                interfaceName = "ether2",
                linkType = WanAcquisitionType.DHCP,
                weight = 1,
                estimatedMbps = 50,
                isBackupOnly = false,
                checkHost = "8.8.8.8",
                enabled = true
            ),
            WanMemberConfig(
                id = "wan3",
                name = "WAN3",
                interfaceName = "ether3",
                linkType = WanAcquisitionType.DHCP,
                weight = 1,
                estimatedMbps = 30,
                isBackupOnly = true,
                checkHost = "9.9.9.9",
                enabled = false
            )
        )
    }
}

data class WanRuntimeMetric(
    val wanName: String,
    val interfaceName: String,
    val linkUp: Boolean,
    val disabled: Boolean,
    val rxBitsPerSecond: Long,
    val txBitsPerSecond: Long,
    val discoveredGateway: String,
    val activeDefaultRoute: Boolean,
    val manglePackets: Long,
    val mangleBytes: Long,
    val checkHostReachable: Boolean?,
    val checkHostRttMs: Double?
)

enum class MultiWanAuditSeverity { OK, WARNING, CRITICAL }

data class MultiWanAuditFinding(
    val title: String,
    val detail: String,
    val severity: MultiWanAuditSeverity
)

data class MultiWanAnalysisReport(
    val score: Int = 0,
    val detectedStrategy: String = "Non détectée",
    val pccRulesCount: Int = 0,
    val nthRulesCount: Int = 0,
    val activeDefaultRoutesCount: Int = 0,
    val fastTrackConflict: Boolean = false,
    val hasLocalLanBypass: Boolean = false,
    val hasRecursiveRoutes: Boolean = false,
    val hasNetwatch: Boolean = false,
    val findings: List<MultiWanAuditFinding> = emptyList(),
    val recentFailoverLogs: List<String> = emptyList()
)

data class MultiWanLiveStatus(
    val reachable: Boolean = false,
    val routerIdentity: String = "",
    val routerVersion: String = "",
    val isRosV7: Boolean = true,
    val availableInterfaces: List<String> = emptyList(),
    val wanMetrics: List<WanRuntimeMetric> = emptyList(),
    val analysisReport: MultiWanAnalysisReport = MultiWanAnalysisReport(),
    val errorMessage: String? = null
)

data class MultiWanStepLog(
    val title: String,
    val detail: String,
    val success: Boolean
)

data class SimulatedWanShare(
    val wan: WanMemberConfig,
    val online: Boolean,
    val activeNow: Boolean,
    val sharePercent: Float,
    val effectiveMbps: Float,
    val roleLabel: String
)

enum class WanQueueDiscipline(val title: String, val subtitle: String) {
    HTB_QUEUE_TREE(
        "Queue Tree HTB Multi-WAN (Pro)",
        "Priorise VoIP/HTTPS/Streaming par marquage Mangle + limite upload par WAN"
    ),
    SIMPLE_QUEUE_PCQ(
        "Simple Queues PCQ par Client",
        "Répartit équitablement le débit Multi-WAN entre tous les abonnés LAN/Hotspot"
    )
}

enum class WanQueueTypeAlgo(val rosKind: String, val label: String) {
    PCQ("pcq", "PCQ (Équité par IP)"),
    CAKE("cake", "CAKE (Anti-Bufferbloat ROS v7)"),
    FQ_CODEL("fq-codel", "FQ-CoDel (Faible latence)"),
    SFQ("sfq", "SFQ (Classique léger)")
}

data class WanTrafficClassRule(
    val id: String,
    val name: String,
    val priority: Int, // 1 (plus haute) .. 8 (plus basse)
    val guaranteedPercent: Int,
    val maxBurstPercent: Int,
    val protocol: String = "", // "tcp", "udp", ""
    val dstPorts: String = "", // e.g. "53,5060"
    val packetMark: String,
    val enabled: Boolean = true
)

data class WanBandwidthCap(
    val wanId: String,
    val wanName: String,
    val interfaceName: String,
    val downloadMbps: Int,
    val uploadMbps: Int
)

data class MultiWanQosPlan(
    val enabled: Boolean = true,
    val discipline: WanQueueDiscipline = WanQueueDiscipline.HTB_QUEUE_TREE,
    val queueAlgo: WanQueueTypeAlgo = WanQueueTypeAlgo.PCQ,
    val antiBufferbloatPercent: Int = 92, // % of nominal link used as HTB max-limit
    val enableBurst: Boolean = true,
    val burstThresholdPercent: Int = 75,
    val lanParentInterface: String = "bridge",
    val perClientDownMbps: Int = 10,
    val perClientUpMbps: Int = 5,
    val wanCaps: List<WanBandwidthCap> = defaultCaps(),
    val trafficClasses: List<WanTrafficClassRule> = defaultTrafficClasses()
) {
    companion object {
        fun defaultCaps(): List<WanBandwidthCap> = listOf(
            WanBandwidthCap("wan1", "WAN1", "ether1", downloadMbps = 100, uploadMbps = 40),
            WanBandwidthCap("wan2", "WAN2", "ether2", downloadMbps = 50, uploadMbps = 20),
            WanBandwidthCap("wan3", "WAN3", "ether3", downloadMbps = 30, uploadMbps = 10)
        )

        fun defaultTrafficClasses(): List<WanTrafficClassRule> = listOf(
            WanTrafficClassRule(
                id = "cls_voip_dns",
                name = "VoIP / DNS / Jeux (Temps Réel)",
                priority = 1,
                guaranteedPercent = 15,
                maxBurstPercent = 35,
                protocol = "udp",
                dstPorts = "53,5060,5061,3478",
                packetMark = "afro_pkt_prio1"
            ),
            WanTrafficClassRule(
                id = "cls_web_pay",
                name = "Web HTTPS / Banques / Mobile Money",
                priority = 3,
                guaranteedPercent = 40,
                maxBurstPercent = 85,
                protocol = "tcp",
                dstPorts = "80,443,8443",
                packetMark = "afro_pkt_web"
            ),
            WanTrafficClassRule(
                id = "cls_stream",
                name = "Streaming Vidéo & QUIC",
                priority = 5,
                guaranteedPercent = 25,
                maxBurstPercent = 70,
                protocol = "udp",
                dstPorts = "443,1935,554",
                packetMark = "afro_pkt_stream"
            ),
            WanTrafficClassRule(
                id = "cls_bulk",
                name = "Téléchargements & Trafic Bulk",
                priority = 8,
                guaranteedPercent = 20,
                maxBurstPercent = 65,
                protocol = "",
                dstPorts = "",
                packetMark = "afro_pkt_bulk"
            )
        )
    }
}

object MultiWanEngine {

    private const val COMMENT_TAG = "AfroMultiWan"

    fun computeSimulation(
        plan: MultiWanPlan,
        onlineByWanId: Map<String, Boolean>
    ): List<SimulatedWanShare> {
        val enabledWans = plan.wans.filter { it.enabled }
        if (enabledWans.isEmpty()) return emptyList()

        val activePool: List<WanMemberConfig> = when (plan.strategy) {
            MultiWanStrategy.FAILOVER_ONLY -> {
                val firstOnline = enabledWans.firstOrNull { onlineByWanId[it.id] ?: true }
                listOfNotNull(firstOnline)
            }
            MultiWanStrategy.HYBRID_COMBINE_BACKUP -> {
                val primariesOnline = enabledWans.filter { !it.isBackupOnly && (onlineByWanId[it.id] ?: true) }
                if (primariesOnline.isNotEmpty()) {
                    primariesOnline
                } else {
                    enabledWans.filter { it.isBackupOnly && (onlineByWanId[it.id] ?: true) }
                }
            }
            else -> {
                val primaries = enabledWans.filter { !it.isBackupOnly && (onlineByWanId[it.id] ?: true) }
                if (primaries.isNotEmpty()) primaries
                else enabledWans.filter { onlineByWanId[it.id] ?: true }
            }
        }

        val totalUnits = when (plan.strategy) {
            MultiWanStrategy.ECMP, MultiWanStrategy.NTH_ROUND_ROBIN -> activePool.size.coerceAtLeast(1)
            MultiWanStrategy.FAILOVER_ONLY -> 1
            else -> activePool.sumOf { it.weight.coerceAtLeast(1) }.coerceAtLeast(1)
        }

        return enabledWans.mapIndexed { index, wan ->
            val online = onlineByWanId[wan.id] ?: true
            val isReceivingTraffic = activePool.any { it.id == wan.id }
            val share = if (!isReceivingTraffic) {
                0f
            } else {
                when (plan.strategy) {
                    MultiWanStrategy.FAILOVER_ONLY -> 100f
                    MultiWanStrategy.ECMP, MultiWanStrategy.NTH_ROUND_ROBIN -> 100f / totalUnits.toFloat()
                    else -> (wan.weight.coerceAtLeast(1).toFloat() / totalUnits.toFloat()) * 100f
                }
            }

            val roleLabel = when {
                !online -> "Hors ligne (Panne FAI)"
                plan.strategy == MultiWanStrategy.FAILOVER_ONLY && isReceivingTraffic ->
                    "Actif Prioritaire (Distance ${index + 1})"
                plan.strategy == MultiWanStrategy.FAILOVER_ONLY ->
                    "Backup en attente (Distance ${index + 1})"
                wan.isBackupOnly && isReceivingTraffic ->
                    "Backup Activé (Secours)"
                wan.isBackupOnly ->
                    "Standby Backup (En veille)"
                isReceivingTraffic ->
                    "Combine Actif (Poids ${wan.weight}x)"
                else -> "En attente"
            }

            val effectiveMbps = if (isReceivingTraffic) wan.estimatedMbps.toFloat() else 0f

            SimulatedWanShare(
                wan = wan,
                online = online,
                activeNow = isReceivingTraffic,
                sharePercent = share,
                effectiveMbps = effectiveMbps,
                roleLabel = roleLabel
            )
        }
    }

    fun generateRscScript(plan: MultiWanPlan): String {
        val sb = StringBuilder()
        val enabledWans = plan.wans.filter { it.enabled }
        val primaryWans = enabledWans.filter { !it.isBackupOnly }.ifEmpty { enabledWans }
        val allRoutingWans = enabledWans
        val rosVerLabel = if (plan.isRosV7) "RouterOS v7" else "RouterOS v6"

        sb.appendLine("# ==========================================================")
        sb.appendLine("# AfroWebServ · Studio Multi-WAN & Load Balancing ($rosVerLabel)")
        sb.appendLine("# Stratégie : ${plan.strategy.title}")
        sb.appendLine("# Interfaces : ${enabledWans.joinToString(", ") { "${it.name}=${it.interfaceName}" }}")
        sb.appendLine("# ==========================================================")
        sb.appendLine()

        if (enabledWans.isEmpty()) {
            sb.appendLine("# Aucune interface WAN activée dans le plan.")
            return sb.toString()
        }

        // 0. Cleanup previous AfroMultiWan objects cleanly
        sb.appendLine("# --- 0. Nettoyage des anciennes règles $COMMENT_TAG ---")
        sb.appendLine("/ip firewall mangle remove [find comment~\"$COMMENT_TAG\"]")
        sb.appendLine("/ip firewall nat remove [find comment~\"$COMMENT_TAG\"]")
        sb.appendLine("/ip route remove [find comment~\"$COMMENT_TAG\"]")
        sb.appendLine("/tool netwatch remove [find comment~\"$COMMENT_TAG\"]")
        if (plan.isRosV7) {
            sb.appendLine("/routing table remove [find comment~\"$COMMENT_TAG\"]")
        }
        sb.appendLine()

        // 1. Interfaces / WAN Link Acquisition (IP static / PPPoE / DHCP)
        sb.appendLine("# --- 1. Configuration des liens FAI ---")
        sb.appendLine("/interface list")
        sb.appendLine(":if ([:len [find name=AFRO_WAN]] = 0) do={ add name=AFRO_WAN comment=\"$COMMENT_TAG\" }")
        for (wan in enabledWans) {
            sb.appendLine("/interface list member add list=AFRO_WAN interface=${wan.interfaceName} comment=\"$COMMENT_TAG ${wan.name}\"")
            when (wan.linkType) {
                WanAcquisitionType.STATIC -> {
                    if (wan.staticIpCidr.isNotBlank()) {
                        sb.appendLine("/ip address add address=${wan.staticIpCidr.trim()} interface=${wan.interfaceName} comment=\"$COMMENT_TAG ${wan.name}\"")
                    }
                }
                WanAcquisitionType.PPPOE -> {
                    val pppName = "pppoe-${wan.name.lowercase(Locale.ROOT)}"
                    sb.appendLine(
                        "/interface pppoe-client add name=$pppName interface=${wan.interfaceName} " +
                            "user=\"${escapeRos(wan.pppoeUser)}\" password=\"${escapeRos(wan.pppoePass)}\" " +
                            "add-default-route=no use-peer-dns=no disabled=no comment=\"$COMMENT_TAG ${wan.name}\""
                    )
                }
                WanAcquisitionType.DHCP -> {
                    val tableTag = routingMarkFor(wan)
                    val leaseScript = buildDhcpGatewaySyncScript(wan, tableTag)
                    sb.appendLine(
                        "/ip dhcp-client add interface=${wan.interfaceName} add-default-route=no " +
                            "use-peer-dns=no disabled=no script=\"$leaseScript\" comment=\"$COMMENT_TAG ${wan.name}\""
                    )
                }
            }
        }
        sb.appendLine()

        // 2. RouterOS v7 Routing Tables
        if (plan.isRosV7 && plan.strategy != MultiWanStrategy.ECMP) {
            sb.appendLine("# --- 2. Tables de routage FIB (RouterOS v7) ---")
            for (wan in allRoutingWans) {
                sb.appendLine("/routing table add name=${routingMarkFor(wan)} fib comment=\"$COMMENT_TAG ${wan.name}\"")
            }
            sb.appendLine()
        }

        // 3. Local LAN bypass address-list + FastTrack safety
        sb.appendLine("# --- 3. Sécurisation LAN local & compatibilité FastTrack ---")
        sb.appendLine("/ip firewall address-list remove [find list=LOCAL_LAN comment~\"$COMMENT_TAG\"]")
        for (cidr in plan.lanBypassCidrs) {
            val clean = cidr.trim()
            if (clean.isNotEmpty()) {
                sb.appendLine("/ip firewall address-list add list=LOCAL_LAN address=$clean comment=\"$COMMENT_TAG\"")
            }
        }
        if (plan.protectFastTrack) {
            sb.appendLine("# Empêche FastTrack de court-circuiter les connexions marquées Multi-WAN")
            sb.appendLine(":foreach f in=[/ip firewall filter find action=fasttrack-connection] do={ /ip firewall filter set \$f connection-mark=no-mark }")
        }
        sb.appendLine()

        // 4. Firewall Mangle (Input / Output / Prerouting PCC/NTH/Failover)
        if (plan.strategy != MultiWanStrategy.ECMP) {
            sb.appendLine("# --- 4. Règles Mangle : Marquage connexions & routage ---")
            sb.appendLine("/ip firewall mangle")
            sb.appendLine("add chain=prerouting dst-address-list=LOCAL_LAN action=accept comment=\"$COMMENT_TAG Bypass LAN\"")

            if (plan.stickyHttps443) {
                sb.appendLine("# Conservation de session HTTPS (Banques / Mobile Money) par IP source")
            }

            // Input & Output affinity so traffic entering WANx always exits WANx (WinBox, VPN, WebFig)
            for (wan in allRoutingWans) {
                val iface = effectiveOutInterface(wan)
                val connMark = connMarkFor(wan)
                val routeMark = routingMarkFor(wan)
                sb.appendLine(
                    "add chain=input in-interface=$iface connection-mark=no-mark action=mark-connection " +
                        "new-connection-mark=$connMark passthrough=yes comment=\"$COMMENT_TAG In ${wan.name}\""
                )
                if (plan.isRosV7) {
                    sb.appendLine(
                        "add chain=output connection-mark=$connMark action=mark-routing " +
                            "new-routing-mark=$routeMark passthrough=no comment=\"$COMMENT_TAG Out ${wan.name}\""
                    )
                } else {
                    sb.appendLine(
                        "add chain=output connection-mark=$connMark action=mark-routing " +
                            "new-routing-mark=$routeMark passthrough=no comment=\"$COMMENT_TAG Out ${wan.name}\""
                    )
                }
            }

            // Custom PBR Exceptions before PCC
            for (pbr in plan.pbrExceptions) {
                val targetWan = allRoutingWans.firstOrNull { it.name.equals(pbr.targetWanName, ignoreCase = true) }
                    ?: continue
                val protoPart = if (pbr.protocol.isNotBlank()) " protocol=${pbr.protocol.lowercase(Locale.ROOT)}" else ""
                val portPart = if (pbr.dstPort.isNotBlank() && pbr.protocol.isNotBlank()) " dst-port=${pbr.dstPort.trim()}" else ""
                sb.appendLine(
                    "add chain=prerouting src-address=${pbr.srcAddressOrCidr.trim()}$protoPart$portPart " +
                        "dst-address-list=!LOCAL_LAN connection-mark=no-mark action=mark-connection " +
                        "new-connection-mark=${connMarkFor(targetWan)} passthrough=yes comment=\"$COMMENT_TAG PBR ${pbr.label}\""
                )
            }

            when (plan.strategy) {
                MultiWanStrategy.PCC_WEIGHTED, MultiWanStrategy.HYBRID_COMBINE_BACKUP -> {
                    val activeBuckets = mutableListOf<WanMemberConfig>()
                    for (wan in primaryWans) {
                        repeat(wan.weight.coerceIn(1, 5)) { activeBuckets.add(wan) }
                    }
                    val denominator = activeBuckets.size.coerceAtLeast(1)

                    if (plan.stickyHttps443 && activeBuckets.size > 1) {
                        activeBuckets.forEachIndexed { idx, wan ->
                            sb.appendLine(
                                "add chain=prerouting dst-address-list=!LOCAL_LAN protocol=tcp dst-port=443 " +
                                    "connection-mark=no-mark per-connection-classifier=src-address:$denominator/$idx " +
                                    "action=mark-connection new-connection-mark=${connMarkFor(wan)} passthrough=yes " +
                                    "comment=\"$COMMENT_TAG HTTPS Sticky ${wan.name} ($idx/$denominator)\""
                            )
                        }
                    }

                    activeBuckets.forEachIndexed { idx, wan ->
                        sb.appendLine(
                            "add chain=prerouting dst-address-list=!LOCAL_LAN connection-mark=no-mark " +
                                "per-connection-classifier=${plan.pccClassifier.rosValue}:$denominator/$idx " +
                                "action=mark-connection new-connection-mark=${connMarkFor(wan)} passthrough=yes " +
                                "comment=\"$COMMENT_TAG PCC ${wan.name} ($idx/$denominator)\""
                        )
                    }
                }
                MultiWanStrategy.NTH_ROUND_ROBIN -> {
                    val count = primaryWans.size.coerceAtLeast(1)
                    primaryWans.forEachIndexed { idx, wan ->
                        sb.appendLine(
                            "add chain=prerouting dst-address-list=!LOCAL_LAN connection-mark=no-mark " +
                                "nth=$count,${idx + 1} action=mark-connection new-connection-mark=${connMarkFor(wan)} " +
                                "passthrough=yes comment=\"$COMMENT_TAG NTH ${wan.name} (${idx + 1}/$count)\""
                        )
                    }
                }
                MultiWanStrategy.FAILOVER_ONLY -> {
                    val mainWan = primaryWans.first()
                    sb.appendLine(
                        "add chain=prerouting dst-address-list=!LOCAL_LAN connection-mark=no-mark " +
                            "action=mark-connection new-connection-mark=${connMarkFor(mainWan)} passthrough=yes " +
                            "comment=\"$COMMENT_TAG Main ${mainWan.name}\""
                    )
                }
                MultiWanStrategy.ECMP -> {}
            }

            // Mark routing for marked connections from LAN
            for (wan in allRoutingWans) {
                sb.appendLine(
                    "add chain=prerouting src-address-list=LOCAL_LAN connection-mark=${connMarkFor(wan)} " +
                        "action=mark-routing new-routing-mark=${routingMarkFor(wan)} passthrough=yes " +
                        "comment=\"$COMMENT_TAG Route ${wan.name}\""
                )
            }
            sb.appendLine()
        }

        // 5. NAT Masquerade for all WANs
        if (plan.masqueradeAllWans) {
            sb.appendLine("# --- 5. NAT Masquerade Multi-WAN ---")
            sb.appendLine("/ip firewall nat")
            for (wan in enabledWans) {
                val iface = effectiveOutInterface(wan)
                sb.appendLine("add chain=srcnat out-interface=$iface action=masquerade comment=\"$COMMENT_TAG NAT ${wan.name}\"")
            }
            sb.appendLine()
        }

        // 6. IP Routes (Recursive Gateway Healthcheck or Standard Ping)
        sb.appendLine("# --- 6. Routage Multi-WAN & Failover Récursif ---")
        sb.appendLine("/ip route")
        val tableParam = if (plan.isRosV7) "routing-table" else "routing-mark"

        if (plan.strategy == MultiWanStrategy.ECMP) {
            val gwList = primaryWans.joinToString(",") { gwExpr(it) }
            sb.appendLine("add dst-address=0.0.0.0/0 gateway=$gwList check-gateway=ping distance=1 comment=\"$COMMENT_TAG ECMP Pool\"")
            enabledWans.filter { it.isBackupOnly }.forEachIndexed { bIdx, backupWan ->
                sb.appendLine("add dst-address=0.0.0.0/0 gateway=${gwExpr(backupWan)} check-gateway=ping distance=${10 + bIdx} comment=\"$COMMENT_TAG ECMP Backup ${backupWan.name}\"")
            }
        } else {
            // Specific /32 probe host routes for recursive gateway health check
            if (plan.recursiveFailover) {
                enabledWans.forEach { wan ->
                    val probe = wan.checkHost.ifBlank { "1.1.1.1" }
                    sb.appendLine(
                        "add dst-address=$probe/32 gateway=${gwExpr(wan)} scope=10 " +
                            "comment=\"$COMMENT_TAG Probe ${wan.name}\""
                    )
                }
            }

            // Marked routing tables (with backup fallbacks inside each table so marked sessions survive!)
            for (wan in allRoutingWans) {
                val rTable = routingMarkFor(wan)
                val primaryGw = if (plan.recursiveFailover) wan.checkHost.ifBlank { "1.1.1.1" } else gwExpr(wan)
                val targetScope = if (plan.recursiveFailover) " target-scope=11" else ""
                sb.appendLine(
                    "add dst-address=0.0.0.0/0 gateway=$primaryGw check-gateway=ping distance=1$targetScope " +
                        "$tableParam=$rTable comment=\"$COMMENT_TAG Marked ${wan.name}\""
                )
                // Cross-backup routes in same routing table so pinned users seamlessly fall back to remaining WANs
                var fallbackDist = 2
                for (other in allRoutingWans.filter { it.id != wan.id }) {
                    val otherGw = if (plan.recursiveFailover) other.checkHost.ifBlank { "1.1.1.1" } else gwExpr(other)
                    sb.appendLine(
                        "add dst-address=0.0.0.0/0 gateway=$otherGw check-gateway=ping distance=${fallbackDist++}$targetScope " +
                            "$tableParam=$rTable comment=\"$COMMENT_TAG Fallback ${wan.name}->${other.name}\""
                    )
                }
            }

            // Main table default routes (for router itself + unmarked/fallback traffic)
            val orderedMain = enabledWans.sortedBy { if (it.isBackupOnly) 1 else 0 }
            orderedMain.forEachIndexed { idx, wan ->
                val gw = if (plan.recursiveFailover) wan.checkHost.ifBlank { "1.1.1.1" } else gwExpr(wan)
                val targetScope = if (plan.recursiveFailover) " target-scope=11" else ""
                sb.appendLine(
                    "add dst-address=0.0.0.0/0 gateway=$gw check-gateway=ping distance=${idx + 1}$targetScope " +
                        "comment=\"$COMMENT_TAG Main Distance ${idx + 1} (${wan.name})\""
                )
            }
        }
        sb.appendLine()

        // 7. Netwatch proactive alerts & logging
        if (plan.enableNetwatchScripts) {
            sb.appendLine("# --- 7. Watchdog Netwatch & Journalisation pannes FAI ---")
            sb.appendLine("/tool netwatch")
            enabledWans.forEach { wan ->
                val host = wan.checkHost.ifBlank { "1.1.1.1" }
                sb.appendLine(
                    "add host=$host interval=10s timeout=1000ms " +
                        "up-script=\":log info \\\"[$COMMENT_TAG] ${wan.name} (${wan.interfaceName}) EN LIGNE ($host)\\\"\" " +
                        "down-script=\":log warning \\\"[$COMMENT_TAG] COUPURE ${wan.name} (${wan.interfaceName}) - bascule failover active ($host)\\\"\" " +
                        "comment=\"$COMMENT_TAG Watch ${wan.name}\""
                )
            }
        }

        return sb.toString()
    }

    suspend fun deployViaApi(
        site: MikhmonSite,
        plan: MultiWanPlan,
        onStep: (MultiWanStepLog) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val enabledWans = plan.wans.filter { it.enabled }
        if (site.ip.isBlank() || enabledWans.isEmpty()) {
            onStep(MultiWanStepLog("Validation", "IP du routeur ou ports WAN manquants", false))
            return@withContext false
        }

        val client = RouterOsApiClient(site.ip, site.port, timeoutMs = 4500)
        if (!client.connectAndLogin(site.user, site.pass)) {
            onStep(MultiWanStepLog("Connexion API", "Impossible de joindre ${site.ip}:${site.port}", false))
            client.close()
            return@withContext false
        }

        var allOk = true
        try {
            suspend fun runCmd(title: String, words: List<String>, critical: Boolean = false): Boolean {
                val (ok, msg) = client.executeRawSentence(words)
                if (!ok && critical) allOk = false
                onStep(
                    MultiWanStepLog(
                        title = title,
                        detail = if (ok) "Appliqué" else msg,
                        success = ok
                    )
                )
                return ok
            }

            // 1. Clean old AfroMultiWan rules across menus
            suspend fun cleanupByComment(menu: String, label: String) {
                val items = client.queryMaps("$menu/print")
                val toRemove = items.filter { (it["comment"] ?: "").contains(COMMENT_TAG) }
                for (item in toRemove) {
                    val id = item[".id"] ?: continue
                    client.executeRawSentence(listOf("$menu/remove", "=.id=$id"))
                }
                if (toRemove.isNotEmpty()) {
                    onStep(MultiWanStepLog("Nettoyage $label", "${toRemove.size} ancienne(s) règle(s) supprimée(s)", true))
                }
            }

            cleanupByComment("/ip/firewall/mangle", "Mangle")
            cleanupByComment("/ip/firewall/nat", "NAT")
            cleanupByComment("/ip/route", "Routes")
            cleanupByComment("/tool/netwatch", "Netwatch")
            cleanupByComment("/ip/firewall/address-list", "LOCAL_LAN")
            if (plan.isRosV7) {
                cleanupByComment("/routing/table", "Tables FIB v7")
            }

            // Discover DHCP gateways if user left gateway empty for DHCP WANs
            val existingDhcpClients = client.queryMaps("/ip/dhcp-client/print")
            val resolvedGateways = mutableMapOf<String, String>()
            for (wan in enabledWans) {
                val explicit = wan.gatewayIp.trim()
                if (explicit.isNotEmpty()) {
                    resolvedGateways[wan.id] = explicit
                } else {
                    val matchedDhcp = existingDhcpClients.firstOrNull { it["interface"] == wan.interfaceName }
                    val dhcpGw = matchedDhcp?.get("gateway")?.trim().orEmpty()
                    if (dhcpGw.isNotEmpty()) {
                        resolvedGateways[wan.id] = dhcpGw
                    } else if (wan.linkType == WanAcquisitionType.PPPOE) {
                        resolvedGateways[wan.id] = "pppoe-${wan.name.lowercase(Locale.ROOT)}"
                    } else {
                        resolvedGateways[wan.id] = wan.interfaceName
                    }
                }
            }

            // 2. Ensure WANs exist (Static IP / PPPoE / DHCP Client)
            for (wan in enabledWans) {
                when (wan.linkType) {
                    WanAcquisitionType.STATIC -> {
                        if (wan.staticIpCidr.isNotBlank()) {
                            runCmd(
                                "IP Statique ${wan.name}",
                                listOf("/ip/address/add", "=address=${wan.staticIpCidr.trim()}", "=interface=${wan.interfaceName}", "=comment=$COMMENT_TAG ${wan.name}")
                            )
                        }
                    }
                    WanAcquisitionType.PPPOE -> {
                        val pppName = "pppoe-${wan.name.lowercase(Locale.ROOT)}"
                        runCmd(
                            "PPPoE ${wan.name}",
                            listOf(
                                "/interface/pppoe-client/add",
                                "=name=$pppName",
                                "=interface=${wan.interfaceName}",
                                "=user=${wan.pppoeUser}",
                                "=password=${wan.pppoePass}",
                                "=add-default-route=no",
                                "=use-peer-dns=no",
                                "=disabled=no",
                                "=comment=$COMMENT_TAG ${wan.name}"
                            )
                        )
                    }
                    WanAcquisitionType.DHCP -> {
                        val alreadyHasDhcp = existingDhcpClients.any { it["interface"] == wan.interfaceName }
                        if (alreadyHasDhcp) {
                            val existingId = existingDhcpClients.first { it["interface"] == wan.interfaceName }[".id"]
                            if (!existingId.isNullOrEmpty()) {
                                runCmd(
                                    "DHCP Client ${wan.name} (${wan.interfaceName})",
                                    listOf("/ip/dhcp-client/set", "=.id=$existingId", "=add-default-route=no", "=use-peer-dns=no")
                                )
                            }
                        } else {
                            runCmd(
                                "DHCP Client ${wan.name} (${wan.interfaceName})",
                                listOf(
                                    "/ip/dhcp-client/add",
                                    "=interface=${wan.interfaceName}",
                                    "=add-default-route=no",
                                    "=use-peer-dns=no",
                                    "=disabled=no",
                                    "=comment=$COMMENT_TAG ${wan.name}"
                                )
                            )
                        }
                    }
                }
            }

            // 3. Routing Tables v7
            if (plan.isRosV7 && plan.strategy != MultiWanStrategy.ECMP) {
                for (wan in enabledWans) {
                    runCmd(
                        "Table FIB ${routingMarkFor(wan)}",
                        listOf("/routing/table/add", "=name=${routingMarkFor(wan)}", "=fib=", "=comment=$COMMENT_TAG ${wan.name}"),
                        critical = true
                    )
                }
            }

            // 4. LOCAL_LAN address list + FastTrack safety
            for (cidr in plan.lanBypassCidrs) {
                val clean = cidr.trim()
                if (clean.isNotEmpty()) {
                    runCmd(
                        "Bypass LAN $clean",
                        listOf("/ip/firewall/address-list/add", "=list=LOCAL_LAN", "=address=$clean", "=comment=$COMMENT_TAG")
                    )
                }
            }

            if (plan.protectFastTrack) {
                val ftRules = client.queryMaps("/ip/firewall/filter/print")
                    .filter { it["action"] == "fasttrack-connection" }
                for (ft in ftRules) {
                    val id = ft[".id"] ?: continue
                    runCmd(
                        "FastTrack Safe (${id})",
                        listOf("/ip/firewall/filter/set", "=.id=$id", "=connection-mark=no-mark")
                    )
                }
            }

            // 5. Mangle rules
            val primaryWans = enabledWans.filter { !it.isBackupOnly }.ifEmpty { enabledWans }
            if (plan.strategy != MultiWanStrategy.ECMP) {
                runCmd(
                    "Mangle Bypass LAN",
                    listOf("/ip/firewall/mangle/add", "=chain=prerouting", "=dst-address-list=LOCAL_LAN", "=action=accept", "=comment=$COMMENT_TAG Bypass LAN")
                )

                for (wan in enabledWans) {
                    val iface = effectiveOutInterface(wan)
                    val cm = connMarkFor(wan)
                    val rm = routingMarkFor(wan)
                    runCmd(
                        "Mangle In ${wan.name}",
                        listOf("/ip/firewall/mangle/add", "=chain=input", "=in-interface=$iface", "=connection-mark=no-mark", "=action=mark-connection", "=new-connection-mark=$cm", "=passthrough=yes", "=comment=$COMMENT_TAG In ${wan.name}")
                    )
                    runCmd(
                        "Mangle Out ${wan.name}",
                        listOf("/ip/firewall/mangle/add", "=chain=output", "=connection-mark=$cm", "=action=mark-routing", "=new-routing-mark=$rm", "=passthrough=no", "=comment=$COMMENT_TAG Out ${wan.name}")
                    )
                }

                for (pbr in plan.pbrExceptions) {
                    val targetWan = enabledWans.firstOrNull { it.name.equals(pbr.targetWanName, ignoreCase = true) } ?: continue
                    val cmd = mutableListOf(
                        "/ip/firewall/mangle/add",
                        "=chain=prerouting",
                        "=src-address=${pbr.srcAddressOrCidr.trim()}",
                        "=dst-address-list=!LOCAL_LAN",
                        "=connection-mark=no-mark",
                        "=action=mark-connection",
                        "=new-connection-mark=${connMarkFor(targetWan)}",
                        "=passthrough=yes",
                        "=comment=$COMMENT_TAG PBR ${pbr.label}"
                    )
                    if (pbr.protocol.isNotBlank()) cmd.add("=protocol=${pbr.protocol.lowercase(Locale.ROOT)}")
                    if (pbr.dstPort.isNotBlank() && pbr.protocol.isNotBlank()) cmd.add("=dst-port=${pbr.dstPort.trim()}")
                    runCmd("Exception PBR ${pbr.label}", cmd)
                }

                when (plan.strategy) {
                    MultiWanStrategy.PCC_WEIGHTED, MultiWanStrategy.HYBRID_COMBINE_BACKUP -> {
                        val buckets = mutableListOf<WanMemberConfig>()
                        for (wan in primaryWans) {
                            repeat(wan.weight.coerceIn(1, 5)) { buckets.add(wan) }
                        }
                        val denom = buckets.size.coerceAtLeast(1)
                        if (plan.stickyHttps443 && buckets.size > 1) {
                            buckets.forEachIndexed { idx, wan ->
                                runCmd(
                                    "HTTPS Sticky ${wan.name} $idx/$denom",
                                    listOf(
                                        "/ip/firewall/mangle/add",
                                        "=chain=prerouting",
                                        "=dst-address-list=!LOCAL_LAN",
                                        "=protocol=tcp",
                                        "=dst-port=443",
                                        "=connection-mark=no-mark",
                                        "=per-connection-classifier=src-address:$denom/$idx",
                                        "=action=mark-connection",
                                        "=new-connection-mark=${connMarkFor(wan)}",
                                        "=passthrough=yes",
                                        "=comment=$COMMENT_TAG HTTPS $idx/$denom"
                                    )
                                )
                            }
                        }
                        buckets.forEachIndexed { idx, wan ->
                            runCmd(
                                "PCC ${wan.name} $idx/$denom",
                                listOf(
                                    "/ip/firewall/mangle/add",
                                    "=chain=prerouting",
                                    "=dst-address-list=!LOCAL_LAN",
                                    "=connection-mark=no-mark",
                                    "=per-connection-classifier=${plan.pccClassifier.rosValue}:$denom/$idx",
                                    "=action=mark-connection",
                                    "=new-connection-mark=${connMarkFor(wan)}",
                                    "=passthrough=yes",
                                    "=comment=$COMMENT_TAG PCC ${wan.name} $idx/$denom"
                                ),
                                critical = true
                            )
                        }
                    }
                    MultiWanStrategy.NTH_ROUND_ROBIN -> {
                        val count = primaryWans.size.coerceAtLeast(1)
                        primaryWans.forEachIndexed { idx, wan ->
                            runCmd(
                                "NTH ${wan.name} ${idx + 1}/$count",
                                listOf(
                                    "/ip/firewall/mangle/add",
                                    "=chain=prerouting",
                                    "=dst-address-list=!LOCAL_LAN",
                                    "=connection-mark=no-mark",
                                    "=nth=$count,${idx + 1}",
                                    "=action=mark-connection",
                                    "=new-connection-mark=${connMarkFor(wan)}",
                                    "=passthrough=yes",
                                    "=comment=$COMMENT_TAG NTH ${wan.name}"
                                ),
                                critical = true
                            )
                        }
                    }
                    MultiWanStrategy.FAILOVER_ONLY -> {
                        val mainWan = primaryWans.first()
                        runCmd(
                            "Mangle Failover ${mainWan.name}",
                            listOf(
                                "/ip/firewall/mangle/add",
                                "=chain=prerouting",
                                "=dst-address-list=!LOCAL_LAN",
                                "=connection-mark=no-mark",
                                "=action=mark-connection",
                                "=new-connection-mark=${connMarkFor(mainWan)}",
                                "=passthrough=yes",
                                "=comment=$COMMENT_TAG Main ${mainWan.name}"
                            ),
                            critical = true
                        )
                    }
                    MultiWanStrategy.ECMP -> {}
                }

                for (wan in enabledWans) {
                    runCmd(
                        "Mark-Routing ${wan.name}",
                        listOf(
                            "/ip/firewall/mangle/add",
                            "=chain=prerouting",
                            "=src-address-list=LOCAL_LAN",
                            "=connection-mark=${connMarkFor(wan)}",
                            "=action=mark-routing",
                            "=new-routing-mark=${routingMarkFor(wan)}",
                            "=passthrough=yes",
                            "=comment=$COMMENT_TAG Route ${wan.name}"
                        ),
                        critical = true
                    )
                }
            }

            // 6. NAT Masquerade
            if (plan.masqueradeAllWans) {
                for (wan in enabledWans) {
                    runCmd(
                        "NAT Masquerade ${wan.name}",
                        listOf("/ip/firewall/nat/add", "=chain=srcnat", "=out-interface=${effectiveOutInterface(wan)}", "=action=masquerade", "=comment=$COMMENT_TAG NAT ${wan.name}")
                    )
                }
            }

            // 7. Routes
            val tableKey = if (plan.isRosV7) "routing-table" else "routing-mark"
            if (plan.strategy == MultiWanStrategy.ECMP) {
                val gwJoined = primaryWans.joinToString(",") { resolvedGateways[it.id] ?: it.interfaceName }
                runCmd(
                    "Route ECMP Pool",
                    listOf("/ip/route/add", "=dst-address=0.0.0.0/0", "=gateway=$gwJoined", "=check-gateway=ping", "=distance=1", "=comment=$COMMENT_TAG ECMP"),
                    critical = true
                )
            } else {
                if (plan.recursiveFailover) {
                    for (wan in enabledWans) {
                        val probe = wan.checkHost.ifBlank { "1.1.1.1" }
                        val gw = resolvedGateways[wan.id] ?: wan.interfaceName
                        runCmd(
                            "Sonde Récursive ${wan.name} -> $probe",
                            listOf("/ip/route/add", "=dst-address=$probe/32", "=gateway=$gw", "=scope=10", "=comment=$COMMENT_TAG Probe ${wan.name}")
                        )
                    }
                }

                for (wan in enabledWans) {
                    val rTable = routingMarkFor(wan)
                    val primaryGw = if (plan.recursiveFailover) wan.checkHost.ifBlank { "1.1.1.1" } else (resolvedGateways[wan.id] ?: wan.interfaceName)
                    val cmd = mutableListOf(
                        "/ip/route/add",
                        "=dst-address=0.0.0.0/0",
                        "=gateway=$primaryGw",
                        "=check-gateway=ping",
                        "=distance=1",
                        "=$tableKey=$rTable",
                        "=comment=$COMMENT_TAG Marked ${wan.name}"
                    )
                    if (plan.recursiveFailover) cmd.add("=target-scope=11")
                    runCmd("Route Table $rTable", cmd, critical = true)

                    var fbDist = 2
                    for (other in enabledWans.filter { it.id != wan.id }) {
                        val otherGw = if (plan.recursiveFailover) other.checkHost.ifBlank { "1.1.1.1" } else (resolvedGateways[other.id] ?: other.interfaceName)
                        val fbCmd = mutableListOf(
                            "/ip/route/add",
                            "=dst-address=0.0.0.0/0",
                            "=gateway=$otherGw",
                            "=check-gateway=ping",
                            "=distance=${fbDist++}",
                            "=$tableKey=$rTable",
                            "=comment=$COMMENT_TAG Fallback ${wan.name}->${other.name}"
                        )
                        if (plan.recursiveFailover) fbCmd.add("=target-scope=11")
                        runCmd("Fallback $rTable -> ${other.name}", fbCmd)
                    }
                }

                val orderedMain = enabledWans.sortedBy { if (it.isBackupOnly) 1 else 0 }
                orderedMain.forEachIndexed { idx, wan ->
                    val gw = if (plan.recursiveFailover) wan.checkHost.ifBlank { "1.1.1.1" } else (resolvedGateways[wan.id] ?: wan.interfaceName)
                    val cmd = mutableListOf(
                        "/ip/route/add",
                        "=dst-address=0.0.0.0/0",
                        "=gateway=$gw",
                        "=check-gateway=ping",
                        "=distance=${idx + 1}",
                        "=comment=$COMMENT_TAG Main ${wan.name}"
                    )
                    if (plan.recursiveFailover) cmd.add("=target-scope=11")
                    runCmd("Route Principale d=${idx + 1} (${wan.name})", cmd)
                }
            }

            // 8. Netwatch
            if (plan.enableNetwatchScripts) {
                for (wan in enabledWans) {
                    val probe = wan.checkHost.ifBlank { "1.1.1.1" }
                    runCmd(
                        "Netwatch ${wan.name} ($probe)",
                        listOf(
                            "/tool/netwatch/add",
                            "=host=$probe",
                            "=interval=10s",
                            "=timeout=1000ms",
                            "=up-script=:log info \"[$COMMENT_TAG] ${wan.name} EN LIGNE\"",
                            "=down-script=:log warning \"[$COMMENT_TAG] COUPURE ${wan.name} - failover actif\"",
                            "=comment=$COMMENT_TAG Watch ${wan.name}"
                        )
                    )
                }
            }

            allOk
        } catch (e: Exception) {
            onStep(MultiWanStepLog("Erreur API", e.message ?: "Erreur inattendue", false))
            false
        } finally {
            client.close()
        }
    }

    suspend fun fetchLiveStatus(
        site: MikhmonSite,
        plan: MultiWanPlan,
        pingProbes: Boolean = false
    ): MultiWanLiveStatus = withContext(Dispatchers.IO) {
        if (site.ip.isBlank()) {
            return@withContext MultiWanLiveStatus(
                reachable = false,
                errorMessage = "Configurez d'abord l'adresse IP du routeur MikroTik cible."
            )
        }
        val client = RouterOsApiClient(site.ip, site.port, timeoutMs = 4000)
        if (!client.connectAndLogin(site.user, site.pass)) {
            client.close()
            return@withContext MultiWanLiveStatus(
                reachable = false,
                errorMessage = "API MikroTik injoignable sur ${site.ip}:${site.port}"
            )
        }
        try {
            val sys = client.getSystemResource()
            val isV7 = sys.version.trim().startsWith("7.")
            val ifaces = client.getInterfaceDetails()
            val ifaceNames = ifaces.map { it.name }.distinct()
            val dhcpClients = client.queryMaps("/ip/dhcp-client/print")
            val routes = client.queryMaps("/ip/route/print")
            val mangles = client.queryMaps("/ip/firewall/mangle/print")

            val metrics = plan.wans.filter { it.enabled }.map { wan ->
                val targetIfaceName = effectiveOutInterface(wan)
                val iface = ifaces.firstOrNull { it.name == targetIfaceName }
                    ?: ifaces.firstOrNull { it.name == wan.interfaceName }
                val liveTraffic = if (iface?.running == true && !iface.disabled) {
                    client.monitorInterfaceTraffic(iface.name)
                } else null

                val dhcpGw = dhcpClients.firstOrNull { it["interface"] == wan.interfaceName }?.get("gateway").orEmpty()
                val effectiveGw = wan.gatewayIp.ifBlank { dhcpGw }
                val markName = routingMarkFor(wan)
                val mangleStats = mangles.filter {
                    it["new-routing-mark"] == markName || it["new-connection-mark"] == connMarkFor(wan)
                }
                val totalPkts = mangleStats.sumOf { it["packets"]?.toLongOrNull() ?: 0L }
                val totalBytes = mangleStats.sumOf { it["bytes"]?.toLongOrNull() ?: 0L }

                val hasActiveRoute = routes.any { r ->
                    val active = r["active"] == "true"
                    val tableMatches = r["routing-table"] == markName || r["routing-mark"] == markName ||
                        (r["dst-address"] == "0.0.0.0/0" &&
                            ((effectiveGw.isNotBlank() && (r["gateway"] ?: "").contains(effectiveGw)) ||
                                (r["gateway"] ?: "").contains(targetIfaceName)))
                    active && tableMatches
                }

                var probeOk: Boolean? = null
                var probeRtt: Double? = null
                if (pingProbes && wan.checkHost.isNotBlank()) {
                    val samples = client.runRouterPing(wan.checkHost, count = 2)
                    val validRtts = samples.mapNotNull { it.timeMs }
                    probeOk = validRtts.isNotEmpty()
                    probeRtt = if (validRtts.isNotEmpty()) validRtts.average() else null
                }

                WanRuntimeMetric(
                    wanName = wan.name,
                    interfaceName = targetIfaceName,
                    linkUp = iface?.running ?: false,
                    disabled = iface?.disabled ?: false,
                    rxBitsPerSecond = liveTraffic?.rxBitsPerSecond ?: 0L,
                    txBitsPerSecond = liveTraffic?.txBitsPerSecond ?: 0L,
                    discoveredGateway = effectiveGw,
                    activeDefaultRoute = hasActiveRoute,
                    manglePackets = totalPkts,
                    mangleBytes = totalBytes,
                    checkHostReachable = probeOk,
                    checkHostRttMs = probeRtt
                )
            }

            val filters = client.queryMaps("/ip/firewall/filter/print")
            val natRules = client.queryMaps("/ip/firewall/nat/print")
            val netwatches = client.queryMaps("/tool/netwatch/print")
            val addrLists = client.queryMaps("/ip/firewall/address-list/print")
            val logs = client.queryMaps("/log/print")

            val pccCount = mangles.count { !it["per-connection-classifier"].isNullOrBlank() && it["disabled"] != "true" }
            val nthCount = mangles.count { !it["nth"].isNullOrBlank() && it["disabled"] != "true" }
            val activeDefaultRoutes = routes.filter {
                it["dst-address"] == "0.0.0.0/0" && it["disabled"] != "true"
            }
            val ecmpDetected = activeDefaultRoutes.any { (it["gateway"] ?: "").contains(",") }
            val recursiveDetected = routes.any {
                it["scope"] == "10" && it["disabled"] != "true"
            } && activeDefaultRoutes.any { !it["target-scope"].isNullOrBlank() }

            val fastTrackConflict = filters.any {
                it["action"] == "fasttrack-connection" &&
                    it["disabled"] != "true" &&
                    (it["connection-mark"].isNullOrBlank() || it["connection-mark"] == "any")
            }
            val hasLocalBypass = mangles.any {
                it["chain"] == "prerouting" && it["action"] == "accept" &&
                    !(it["dst-address-list"].isNullOrBlank() && it["dst-address"].isNullOrBlank())
            } || addrLists.any { it["list"] == "LOCAL_LAN" }
            val masqCount = natRules.count { it["action"] == "masquerade" && it["disabled"] != "true" }
            val hasNetwatch = netwatches.any { it["disabled"] != "true" }

            val detectedStrategyLabel = when {
                pccCount > 0 -> "PCC Load Balancing ($pccCount règles)"
                nthCount > 0 -> "NTH Round-Robin ($nthCount règles)"
                ecmpDetected -> "ECMP Multi-Gateway"
                activeDefaultRoutes.size >= 2 -> "Failover Multi-Route (${activeDefaultRoutes.size} routes)"
                activeDefaultRoutes.size == 1 -> "Mono-WAN (1 route par défaut)"
                else -> "Aucune route par défaut active"
            }

            val findings = buildList {
                var score = 100
                if (activeDefaultRoutes.size < 2 && !ecmpDetected) {
                    score -= 30
                    add(
                        MultiWanAuditFinding(
                            "Une seule route par défaut détectée",
                            "Ajoutez au moins 2 routes WAN ou déployez un plan Multi-WAN pour activer le failover/combiné.",
                            MultiWanAuditSeverity.CRITICAL
                        )
                    )
                } else {
                    add(
                        MultiWanAuditFinding(
                            "Redondance WAN active ($detectedStrategyLabel)",
                            "${activeDefaultRoutes.size} route(s) 0.0.0.0/0 configurée(s) sur le routeur.",
                            MultiWanAuditSeverity.OK
                        )
                    )
                }

                if (fastTrackConflict && (pccCount > 0 || nthCount > 0)) {
                    score -= 25
                    add(
                        MultiWanAuditFinding(
                            "Conflit FastTrack / Mangle détecté",
                            "Une règle fasttrack-connection sans connection-mark=no-mark contourne vos règles PCC/NTH !",
                            MultiWanAuditSeverity.CRITICAL
                        )
                    )
                } else {
                    add(
                        MultiWanAuditFinding(
                            "FastTrack compatible Multi-WAN",
                            "Aucun court-circuit FastTrack bloquant le marquage des connexions.",
                            MultiWanAuditSeverity.OK
                        )
                    )
                }

                if ((pccCount > 0 || nthCount > 0) && !hasLocalBypass) {
                    score -= 15
                    add(
                        MultiWanAuditFinding(
                            "Bypass LAN (LOCAL_LAN) absent",
                            "Sans exemption RFC1918 en prerouting, le trafic Hotspot/WinBox interne risque d'être routé vers Internet.",
                            MultiWanAuditSeverity.WARNING
                        )
                    )
                }

                if (!recursiveDetected && activeDefaultRoutes.isNotEmpty()) {
                    score -= 15
                    add(
                        MultiWanAuditFinding(
                            "Failover non récursif",
                            "check-gateway seul ne détecte pas si le modem reste allumé mais sans Internet. Activez le routage récursif scope 10/11.",
                            MultiWanAuditSeverity.WARNING
                        )
                    )
                } else if (recursiveDetected) {
                    add(
                        MultiWanAuditFinding(
                            "Failover récursif scope 10/11 actif",
                            "Les coupures en amont du modem déclenchent la bascule automatique.",
                            MultiWanAuditSeverity.OK
                        )
                    )
                }

                if (!hasNetwatch) {
                    score -= 10
                    add(
                        MultiWanAuditFinding(
                            "Watchdog Netwatch absent",
                            "Ajoutez /tool/netwatch pour journaliser les coupures et mesurer la disponibilité FAI.",
                            MultiWanAuditSeverity.WARNING
                        )
                    )
                } else {
                    add(
                        MultiWanAuditFinding(
                            "Watchdog Netwatch actif (${netwatches.count { it["disabled"] != "true" }} sonde(s))",
                            "Surveillance active des passerelles et écriture dans les journaux.",
                            MultiWanAuditSeverity.OK
                        )
                    )
                }

                if (masqCount < 2 && activeDefaultRoutes.size >= 2) {
                    score -= 15
                    add(
                        MultiWanAuditFinding(
                            "NAT Masquerade incomplet ($masqCount règle)",
                            "Chaque interface WAN active doit posséder sa propre règle srcnat action=masquerade.",
                            MultiWanAuditSeverity.CRITICAL
                        )
                    )
                }
                score.coerceIn(0, 100)
            }

            val computedScore = (100 -
                (if (activeDefaultRoutes.size < 2 && !ecmpDetected) 30 else 0) -
                (if (fastTrackConflict && (pccCount > 0 || nthCount > 0)) 25 else 0) -
                (if ((pccCount > 0 || nthCount > 0) && !hasLocalBypass) 15 else 0) -
                (if (!recursiveDetected) 15 else 0) -
                (if (!hasNetwatch) 10 else 0) -
                (if (masqCount < 2 && activeDefaultRoutes.size >= 2) 15 else 0)
            ).coerceIn(0, 100)

            val recentFailoverLogs = logs.asReversed().mapNotNull { entry ->
                val msg = entry["message"].orEmpty()
                val topics = entry["topics"].orEmpty()
                val time = entry["time"].orEmpty()
                if (msg.contains(COMMENT_TAG, ignoreCase = true) ||
                    msg.contains("wan", ignoreCase = true) ||
                    msg.contains("pppoe", ignoreCase = true) ||
                    msg.contains("dhcp", ignoreCase = true) ||
                    msg.contains("link", ignoreCase = true) ||
                    topics.contains("netwatch", ignoreCase = true) ||
                    topics.contains("route", ignoreCase = true)
                ) {
                    "[$time] $msg".trim()
                } else null
            }.take(15)

            val analysis = MultiWanAnalysisReport(
                score = computedScore,
                detectedStrategy = detectedStrategyLabel,
                pccRulesCount = pccCount,
                nthRulesCount = nthCount,
                activeDefaultRoutesCount = activeDefaultRoutes.size,
                fastTrackConflict = fastTrackConflict,
                hasLocalLanBypass = hasLocalBypass,
                hasRecursiveRoutes = recursiveDetected,
                hasNetwatch = hasNetwatch,
                findings = findings,
                recentFailoverLogs = recentFailoverLogs
            )

            MultiWanLiveStatus(
                reachable = true,
                routerIdentity = sys.identity,
                routerVersion = sys.version,
                isRosV7 = isV7,
                availableInterfaces = ifaceNames,
                wanMetrics = metrics,
                analysisReport = analysis
            )
        } catch (e: Exception) {
            MultiWanLiveStatus(
                reachable = false,
                errorMessage = e.message ?: "Erreur lors de l'audit Multi-WAN"
            )
        } finally {
            client.close()
        }
    }

    fun generateQosShapingScript(plan: MultiWanPlan, qos: MultiWanQosPlan): String {
        val sb = StringBuilder()
        val qosTag = "${COMMENT_TAG}Qos"
        val enabledWans = plan.wans.filter { it.enabled }
        val enabledClasses = qos.trafficClasses.filter { it.enabled }.sortedBy { it.priority }
        val scale = (qos.antiBufferbloatPercent.coerceIn(70, 100)) / 100.0

        sb.appendLine("# ==========================================================")
        sb.appendLine("# AfroWebServ · QoS & Allocation Bande Passante Dual-WAN")
        sb.appendLine("# Discipline : ${qos.discipline.title} · File : ${qos.queueAlgo.label}")
        sb.appendLine("# ==========================================================")
        sb.appendLine()
        sb.appendLine("/queue tree remove [find comment~\"$qosTag\"]")
        sb.appendLine("/queue simple remove [find comment~\"$qosTag\"]")
        sb.appendLine("/queue type remove [find comment~\"$qosTag\"]")
        sb.appendLine("/ip firewall mangle remove [find comment~\"$qosTag\"]")
        sb.appendLine()

        if (!qos.enabled || enabledWans.isEmpty()) {
            sb.appendLine("# QoS désactivé ou aucun WAN actif.")
            return sb.toString()
        }

        // Custom queue type (PCQ / CAKE / FQ-CoDel / SFQ)
        val qDownName = "afro-qos-down"
        val qUpName = "afro-qos-up"
        when (qos.queueAlgo) {
            WanQueueTypeAlgo.PCQ -> {
                sb.appendLine("/queue type add name=$qDownName kind=pcq pcq-classifier=dst-address pcq-rate=${qos.perClientDownMbps}M comment=\"$qosTag\"")
                sb.appendLine("/queue type add name=$qUpName kind=pcq pcq-classifier=src-address pcq-rate=${qos.perClientUpMbps}M comment=\"$qosTag\"")
            }
            WanQueueTypeAlgo.CAKE -> {
                sb.appendLine("/queue type add name=$qDownName kind=cake cake-flowmode=dual-dsthost cake-nat=yes comment=\"$qosTag\"")
                sb.appendLine("/queue type add name=$qUpName kind=cake cake-flowmode=dual-srchost cake-nat=yes comment=\"$qosTag\"")
            }
            WanQueueTypeAlgo.FQ_CODEL -> {
                sb.appendLine("/queue type add name=$qDownName kind=fq-codel comment=\"$qosTag\"")
                sb.appendLine("/queue type add name=$qUpName kind=fq-codel comment=\"$qosTag\"")
            }
            WanQueueTypeAlgo.SFQ -> {
                sb.appendLine("/queue type add name=$qDownName kind=sfq comment=\"$qosTag\"")
                sb.appendLine("/queue type add name=$qUpName kind=sfq comment=\"$qosTag\"")
            }
        }
        sb.appendLine()

        if (qos.discipline == WanQueueDiscipline.SIMPLE_QUEUE_PCQ) {
            val totalDown = enabledWans.sumOf { w ->
                qos.wanCaps.firstOrNull { it.wanId == w.id }?.downloadMbps ?: w.estimatedMbps
            }.coerceAtLeast(1)
            val totalUp = enabledWans.sumOf { w ->
                qos.wanCaps.firstOrNull { it.wanId == w.id }?.uploadMbps ?: (w.estimatedMbps / 2).coerceAtLeast(2)
            }.coerceAtLeast(1)
            val effDown = (totalDown * scale).toInt().coerceAtLeast(1)
            val effUp = (totalUp * scale).toInt().coerceAtLeast(1)
            sb.appendLine("# --- Simple Queue PCQ Multi-WAN Agrégée ---")
            sb.appendLine(
                "/queue simple add name=\"Afro-MultiWAN-Global\" target=10.0.0.0/8,172.16.0.0/12,192.168.0.0/16 " +
                    "max-limit=${effUp}M/${effDown}M queue=$qUpName/$qDownName comment=\"$qosTag Global\""
            )
            return sb.toString()
        }

        // HTB Queue Tree with Mangle Packet Marks
        sb.appendLine("# --- 1. Marquage des paquets par classe de service (postrouting) ---")
        sb.appendLine("/ip firewall mangle")
        enabledClasses.forEach { cls ->
            val protoPart = if (cls.protocol.isNotBlank()) " protocol=${cls.protocol.lowercase(Locale.ROOT)}" else ""
            val portPart = if (cls.dstPorts.isNotBlank() && cls.protocol.isNotBlank()) " port=${cls.dstPorts.trim()}" else ""
            sb.appendLine(
                "add chain=postrouting$protoPart$portPart packet-mark=no-mark action=mark-packet " +
                    "new-packet-mark=${cls.packetMark} passthrough=no comment=\"$qosTag ${cls.name}\""
            )
        }
        sb.appendLine()

        val totalDownMbps = enabledWans.sumOf { w ->
            qos.wanCaps.firstOrNull { it.wanId == w.id }?.downloadMbps ?: w.estimatedMbps
        }.coerceAtLeast(1)
        val effTotalDown = (totalDownMbps * scale).toInt().coerceAtLeast(1)
        val lanIface = qos.lanParentInterface.trim().ifEmpty { "bridge" }

        sb.appendLine("# --- 2. Arbre Download Global LAN ($lanIface · Max ${effTotalDown}M) ---")
        sb.appendLine("/queue tree")
        sb.appendLine("add name=\"AFRO-DOWN-MASTER\" parent=$lanIface max-limit=${effTotalDown}M queue=$qDownName comment=\"$qosTag DownMaster\"")
        enabledClasses.forEach { cls ->
            val limitAt = ((effTotalDown * cls.guaranteedPercent) / 100.0).toInt().coerceAtLeast(1)
            val maxLimit = ((effTotalDown * cls.maxBurstPercent) / 100.0).toInt().coerceAtLeast(limitAt)
            val burstExpr = if (qos.enableBurst) {
                val bThresh = ((maxLimit * qos.burstThresholdPercent) / 100.0).toInt().coerceAtLeast(1)
                " burst-limit=${effTotalDown}M burst-threshold=${bThresh}M burst-time=10s"
            } else ""
            sb.appendLine(
                "add name=\"DL-${cls.packetMark}\" parent=\"AFRO-DOWN-MASTER\" packet-mark=${cls.packetMark} " +
                    "priority=${cls.priority} limit-at=${limitAt}M max-limit=${maxLimit}M$burstExpr queue=$qDownName comment=\"$qosTag DL ${cls.name}\""
            )
        }
        sb.appendLine()

        sb.appendLine("# --- 3. Arbres Upload par Interface WAN ---")
        enabledWans.forEach { wan ->
            val cap = qos.wanCaps.firstOrNull { it.wanId == wan.id }
            val nomUp = cap?.uploadMbps ?: (wan.estimatedMbps / 2).coerceAtLeast(2)
            val effUp = (nomUp * scale).toInt().coerceAtLeast(1)
            val outIface = effectiveOutInterface(wan)
            val parentName = "AFRO-UP-${wan.name.uppercase(Locale.ROOT)}"
            sb.appendLine("add name=\"$parentName\" parent=$outIface max-limit=${effUp}M queue=$qUpName comment=\"$qosTag UpMaster ${wan.name}\"")
            enabledClasses.forEach { cls ->
                val limitAt = ((effUp * cls.guaranteedPercent) / 100.0).toInt().coerceAtLeast(1)
                val maxLimit = ((effUp * cls.maxBurstPercent) / 100.0).toInt().coerceAtLeast(limitAt)
                sb.appendLine(
                    "add name=\"UL-${wan.name}-${cls.packetMark}\" parent=\"$parentName\" packet-mark=${cls.packetMark} " +
                        "priority=${cls.priority} limit-at=${limitAt}M max-limit=${maxLimit}M queue=$qUpName comment=\"$qosTag UL ${wan.name} ${cls.name}\""
                )
            }
        }
        return sb.toString()
    }

    suspend fun deployQosViaApi(
        site: MikhmonSite,
        plan: MultiWanPlan,
        qos: MultiWanQosPlan,
        onStep: (MultiWanStepLog) -> Unit
    ): Boolean = withContext(Dispatchers.IO) {
        val qosTag = "${COMMENT_TAG}Qos"
        val enabledWans = plan.wans.filter { it.enabled }
        if (site.ip.isBlank() || enabledWans.isEmpty()) {
            onStep(MultiWanStepLog("Validation QoS", "IP routeur ou liens WAN requis", false))
            return@withContext false
        }
        val client = RouterOsApiClient(site.ip, site.port, timeoutMs = 4500)
        if (!client.connectAndLogin(site.user, site.pass)) {
            client.close()
            onStep(MultiWanStepLog("Connexion API", "Injoignable sur ${site.ip}:${site.port}", false))
            return@withContext false
        }
        var okAll = true
        try {
            suspend fun runQosCmd(title: String, cmd: List<String>, critical: Boolean = false) {
                val (ok, msg) = client.executeRawSentence(cmd)
                if (!ok && critical) okAll = false
                onStep(MultiWanStepLog(title, if (ok) "Appliqué" else msg, ok))
            }

            listOf("/queue/tree", "/queue/simple", "/queue/type", "/ip/firewall/mangle").forEach { menu ->
                client.queryMaps("$menu/print")
                    .filter { (it["comment"] ?: "").contains(qosTag) }
                    .forEach { it[".id"]?.let { id -> client.executeRawSentence(listOf("$menu/remove", "=.id=$id")) } }
            }
            onStep(MultiWanStepLog("Nettoyage QoS", "Anciennes règles $qosTag supprimées", true))

            if (!qos.enabled) {
                onStep(MultiWanStepLog("QoS désactivé", "Nettoyage uniquement effectué", true))
                return@withContext true
            }

            val qDownName = "afro-qos-down"
            val qUpName = "afro-qos-up"
            val downArgs = mutableListOf("/queue/type/add", "=name=$qDownName", "=kind=${qos.queueAlgo.rosKind}", "=comment=$qosTag")
            val upArgs = mutableListOf("/queue/type/add", "=name=$qUpName", "=kind=${qos.queueAlgo.rosKind}", "=comment=$qosTag")
            if (qos.queueAlgo == WanQueueTypeAlgo.PCQ) {
                downArgs.add("=pcq-classifier=dst-address")
                downArgs.add("=pcq-rate=${qos.perClientDownMbps}M")
                upArgs.add("=pcq-classifier=src-address")
                upArgs.add("=pcq-rate=${qos.perClientUpMbps}M")
            }
            runQosCmd("Type Queue Down (${qos.queueAlgo.rosKind})", downArgs)
            runQosCmd("Type Queue Up (${qos.queueAlgo.rosKind})", upArgs)

            val scale = qos.antiBufferbloatPercent.coerceIn(70, 100) / 100.0
            val enabledClasses = qos.trafficClasses.filter { it.enabled }.sortedBy { it.priority }

            if (qos.discipline == WanQueueDiscipline.SIMPLE_QUEUE_PCQ) {
                val totalDown = enabledWans.sumOf { w ->
                    qos.wanCaps.firstOrNull { it.wanId == w.id }?.downloadMbps ?: w.estimatedMbps
                }.coerceAtLeast(1)
                val totalUp = enabledWans.sumOf { w ->
                    qos.wanCaps.firstOrNull { it.wanId == w.id }?.uploadMbps ?: (w.estimatedMbps / 2).coerceAtLeast(2)
                }.coerceAtLeast(1)
                runQosCmd(
                    "Simple Queue Global",
                    listOf(
                        "/queue/simple/add",
                        "=name=Afro-MultiWAN-Global",
                        "=target=10.0.0.0/8,172.16.0.0/12,192.168.0.0/16",
                        "=max-limit=${(totalUp * scale).toInt().coerceAtLeast(1)}M/${(totalDown * scale).toInt().coerceAtLeast(1)}M",
                        "=queue=$qUpName/$qDownName",
                        "=comment=$qosTag Global"
                    ),
                    critical = true
                )
            } else {
                enabledClasses.forEach { cls ->
                    val cmd = mutableListOf(
                        "/ip/firewall/mangle/add",
                        "=chain=postrouting",
                        "=packet-mark=no-mark",
                        "=action=mark-packet",
                        "=new-packet-mark=${cls.packetMark}",
                        "=passthrough=no",
                        "=comment=$qosTag ${cls.name}"
                    )
                    if (cls.protocol.isNotBlank()) cmd.add("=protocol=${cls.protocol.lowercase(Locale.ROOT)}")
                    if (cls.dstPorts.isNotBlank() && cls.protocol.isNotBlank()) cmd.add("=port=${cls.dstPorts.trim()}")
                    runQosCmd("Mangle Pkt ${cls.packetMark}", cmd)
                }

                val totalDownMbps = enabledWans.sumOf { w ->
                    qos.wanCaps.firstOrNull { it.wanId == w.id }?.downloadMbps ?: w.estimatedMbps
                }.coerceAtLeast(1)
                val effTotalDown = (totalDownMbps * scale).toInt().coerceAtLeast(1)
                val lanIface = qos.lanParentInterface.trim().ifEmpty { "bridge" }

                runQosCmd(
                    "Queue Down Master ($lanIface)",
                    listOf(
                        "/queue/tree/add",
                        "=name=AFRO-DOWN-MASTER",
                        "=parent=$lanIface",
                        "=max-limit=${effTotalDown}M",
                        "=queue=$qDownName",
                        "=comment=$qosTag DownMaster"
                    ),
                    critical = true
                )
                enabledClasses.forEach { cls ->
                    val limitAt = ((effTotalDown * cls.guaranteedPercent) / 100.0).toInt().coerceAtLeast(1)
                    val maxLimit = ((effTotalDown * cls.maxBurstPercent) / 100.0).toInt().coerceAtLeast(limitAt)
                    runQosCmd(
                        "DL Prio ${cls.priority} (${cls.packetMark})",
                        listOf(
                            "/queue/tree/add",
                            "=name=DL-${cls.packetMark}",
                            "=parent=AFRO-DOWN-MASTER",
                            "=packet-mark=${cls.packetMark}",
                            "=priority=${cls.priority}",
                            "=limit-at=${limitAt}M",
                            "=max-limit=${maxLimit}M",
                            "=queue=$qDownName",
                            "=comment=$qosTag DL ${cls.name}"
                        )
                    )
                }

                enabledWans.forEach { wan ->
                    val cap = qos.wanCaps.firstOrNull { it.wanId == wan.id }
                    val nomUp = cap?.uploadMbps ?: (wan.estimatedMbps / 2).coerceAtLeast(2)
                    val effUp = (nomUp * scale).toInt().coerceAtLeast(1)
                    val parentName = "AFRO-UP-${wan.name.uppercase(Locale.ROOT)}"
                    runQosCmd(
                        "Queue Up ${wan.name}",
                        listOf(
                            "/queue/tree/add",
                            "=name=$parentName",
                            "=parent=${effectiveOutInterface(wan)}",
                            "=max-limit=${effUp}M",
                            "=queue=$qUpName",
                            "=comment=$qosTag UpMaster ${wan.name}"
                        )
                    )
                    enabledClasses.forEach { cls ->
                        val limitAt = ((effUp * cls.guaranteedPercent) / 100.0).toInt().coerceAtLeast(1)
                        val maxLimit = ((effUp * cls.maxBurstPercent) / 100.0).toInt().coerceAtLeast(limitAt)
                        runQosCmd(
                            "UL ${wan.name} Prio ${cls.priority}",
                            listOf(
                                "/queue/tree/add",
                                "=name=UL-${wan.name}-${cls.packetMark}",
                                "=parent=$parentName",
                                "=packet-mark=${cls.packetMark}",
                                "=priority=${cls.priority}",
                                "=limit-at=${limitAt}M",
                                "=max-limit=${maxLimit}M",
                                "=queue=$qUpName",
                                "=comment=$qosTag UL ${wan.name} ${cls.name}"
                            )
                        )
                    }
                }
            }
            okAll
        } catch (e: Exception) {
            onStep(MultiWanStepLog("Erreur QoS API", e.message ?: "Erreur inattendue", false))
            false
        } finally {
            client.close()
        }
    }

    private fun buildDhcpGatewaySyncScript(wan: WanMemberConfig, mark: String): String {
        return if (wan.gatewayIp.isNotBlank()) {
            ":log info \\\"[$COMMENT_TAG] Bail DHCP ${wan.name} actif sur ${wan.interfaceName}\\\""
        } else {
            ":if (\\\$bound=1) do={ /ip route set [find comment~\\\"$COMMENT_TAG\\\" gateway=\\\"${wan.interfaceName}\\\"] gateway=\\\$\\\"gateway-address\\\" ; :log info \\\"[$COMMENT_TAG] Passerelle ${wan.name} mise a jour : \\\$\\\"gateway-address\\\"\\\" }"
        }
    }

    private fun effectiveOutInterface(wan: WanMemberConfig): String =
        if (wan.linkType == WanAcquisitionType.PPPOE) "pppoe-${wan.name.lowercase(Locale.ROOT)}"
        else wan.interfaceName.trim().ifEmpty { "ether1" }

    private fun gwExpr(wan: WanMemberConfig): String =
        wan.gatewayIp.trim().ifEmpty { effectiveOutInterface(wan) }

    private fun connMarkFor(wan: WanMemberConfig): String = "${wan.name.uppercase(Locale.ROOT)}_conn"
    private fun routingMarkFor(wan: WanMemberConfig): String = "to_${wan.name.uppercase(Locale.ROOT)}"
    private fun escapeRos(s: String): String = s.replace("\"", "\\\"")
}
