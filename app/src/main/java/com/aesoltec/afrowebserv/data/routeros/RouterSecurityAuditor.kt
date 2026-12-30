package com.aesoltec.afrowebserv.data.routeros

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

enum class AuditSeverity { PASS, WARNING, CRITICAL }

data class SecurityCheckItem(
    val id: String,
    val title: String,
    val category: String,
    val severity: AuditSeverity,
    val detail: String,
    val recommendation: String,
    val weight: Int,
    val fixCommand: List<String>? = null,
    val fixLabel: String? = null
)

data class SecurityAuditReport(
    val routerName: String,
    val host: String,
    val rosVersion: String,
    val score: Int,
    val checks: List<SecurityCheckItem>,
    val reachable: Boolean = true,
    val errorMessage: String? = null
)

data class AnomalyItem(
    val id: String,
    val type: String,
    val severity: AuditSeverity,
    val title: String,
    val detail: String,
    val targetValue: String = "",
    val actionLabel: String? = null,
    val actionCommand: List<String>? = null
)

data class TroubleshootStep(
    val stepNumber: Int,
    val title: String,
    val status: AuditSeverity,
    val detail: String,
    val fixLabel: String? = null,
    val fixCommand: List<String>? = null
)

data class TroubleshootReport(
    val reachable: Boolean,
    val summary: String,
    val steps: List<TroubleshootStep>,
    val errorMessage: String? = null
)

object RouterSecurityAuditor {

    suspend fun runSecurityAudit(
        host: String,
        port: Int,
        user: String,
        pass: String,
        useTls: Boolean = (port == 8729)
    ): SecurityAuditReport = withContext(Dispatchers.IO) {
        val client = RouterOsApiClient(host.trim(), port, useTls = useTls)
        if (!client.connectAndLogin(user.trim(), pass)) {
            client.close()
            return@withContext SecurityAuditReport(
                routerName = host,
                host = host,
                rosVersion = "",
                score = 0,
                checks = emptyList(),
                reachable = false,
                errorMessage = "Impossible de joindre l'API MikroTik sur $host:$port"
            )
        }

        val checks = mutableListOf<SecurityCheckItem>()
        try {
            val res = client.getSystemResource()
            val services = client.queryMaps("/ip/service/print")
            val users = client.queryMaps("/user/print")
            val dnsMap = client.queryMaps("/ip/dns/print").firstOrNull() ?: emptyMap()
            val filters = client.queryMaps("/ip/firewall/filter/print")
            val mangle = client.queryMaps("/ip/firewall/mangle/print")
            val clock = client.queryMaps("/system/clock/print").firstOrNull() ?: emptyMap()
            val rb = client.queryMaps("/system/routerboard/print").firstOrNull() ?: emptyMap()
            val hotspots = client.queryMaps("/ip/hotspot/print")

            // 1. Telnet disabled (15 pts)
            val telnet = services.firstOrNull { it["name"] == "telnet" }
            val telnetDisabled = telnet?.get("disabled") == "true"
            checks.add(
                SecurityCheckItem(
                    id = "svc_telnet",
                    title = "Service Telnet désactivé",
                    category = "Services",
                    severity = if (telnetDisabled) AuditSeverity.PASS else AuditSeverity.CRITICAL,
                    detail = if (telnetDisabled) "Telnet est bien désactivé." else "Telnet (port 23) est actif en clair sur le routeur !",
                    recommendation = "Désactivez Telnet pour empêcher l'interception des identifiants.",
                    weight = 15,
                    fixCommand = if (!telnetDisabled) listOf("/ip/service/set", "=numbers=telnet", "=disabled=yes") else null,
                    fixLabel = "Désactiver Telnet"
                )
            )

            // 2. FTP disabled or restricted (10 pts)
            val ftp = services.firstOrNull { it["name"] == "ftp" }
            val ftpDisabled = ftp?.get("disabled") == "true"
            val ftpRestricted = !ftp?.get("address").isNullOrBlank()
            checks.add(
                SecurityCheckItem(
                    id = "svc_ftp",
                    title = "Service FTP sécurisé",
                    category = "Services",
                    severity = when {
                        ftpDisabled -> AuditSeverity.PASS
                        ftpRestricted -> AuditSeverity.WARNING
                        else -> AuditSeverity.WARNING
                    },
                    detail = when {
                        ftpDisabled -> "FTP est désactivé."
                        ftpRestricted -> "FTP est limité à ${ftp?.get("address")}."
                        else -> "FTP (port 21) est ouvert sans restriction IP."
                    },
                    recommendation = "Désactivez FTP après le déploiement de votre portail captif.",
                    weight = 10,
                    fixCommand = if (!ftpDisabled) listOf("/ip/service/set", "=numbers=ftp", "=disabled=yes") else null,
                    fixLabel = "Désactiver FTP"
                )
            )

            // 3. API restricted (10 pts)
            val apiSvc = services.firstOrNull { it["name"] == "api" }
            val apiAddr = apiSvc?.get("address").orEmpty()
            checks.add(
                SecurityCheckItem(
                    id = "svc_api",
                    title = "Restriction IP de l'API RouterOS",
                    category = "Services",
                    severity = if (apiAddr.isNotBlank()) AuditSeverity.PASS else AuditSeverity.WARNING,
                    detail = if (apiAddr.isNotBlank()) "API limitée à $apiAddr." else "L'API (port ${apiSvc?.get("port") ?: "8728"}) accepte toutes les IP.",
                    recommendation = "Limitez l'API aux sous-réseaux LAN/VPN (ex: 192.168.0.0/16,10.0.0.0/8).",
                    weight = 10,
                    fixCommand = if (apiAddr.isBlank()) listOf("/ip/service/set", "=numbers=api", "=address=192.168.0.0/16,10.0.0.0/8,172.16.0.0/12") else null,
                    fixLabel = "Restreindre au LAN"
                )
            )

            // 4. DNS Amplification protection (15 pts)
            val remoteDns = dnsMap["allow-remote-requests"] == "true"
            val hasWanDnsDrop = filters.any { f ->
                f["chain"] == "input" && f["action"] == "drop" &&
                    ((f["dst-port"]?.contains("53") == true) || f["in-interface"]?.contains("wan", true) == true || f["in-interface"] == "ether1" || f["in-interface-list"] == "WAN")
            }
            val dnsSafe = !remoteDns || hasWanDnsDrop
            checks.add(
                SecurityCheckItem(
                    id = "dns_amp",
                    title = "Protection DNS ouvert (WAN)",
                    category = "Pare-feu",
                    severity = if (dnsSafe) AuditSeverity.PASS else AuditSeverity.CRITICAL,
                    detail = if (dnsSafe) "Requêtes DNS externes protégées." else "allow-remote-requests=yes sans règle drop WAN sur UDP/TCP 53.",
                    recommendation = "Bloquez le port 53 en entrée depuis l'interface WAN.",
                    weight = 15,
                    fixCommand = if (!dnsSafe) listOf("/ip/firewall/filter/add", "=chain=input", "=protocol=udp", "=dst-port=53", "=in-interface=ether1", "=action=drop", "=comment=AfroWebServ Drop DNS WAN") else null,
                    fixLabel = "Bloquer DNS WAN"
                )
            )

            // 5. Default admin user exposure (15 pts)
            val hasDefaultAdmin = users.any { it["name"] == "admin" && it["disabled"] != "true" }
            val hasExtraAdmin = users.size > 1
            checks.add(
                SecurityCheckItem(
                    id = "user_admin",
                    title = "Compte par défaut 'admin'",
                    category = "Accès",
                    severity = when {
                        !hasDefaultAdmin -> AuditSeverity.PASS
                        hasExtraAdmin -> AuditSeverity.WARNING
                        else -> AuditSeverity.WARNING
                    },
                    detail = when {
                        !hasDefaultAdmin -> "Le compte 'admin' par défaut est désactivé ou supprimé."
                        hasExtraAdmin -> "Un autre compte existe mais 'admin' reste actif."
                        else -> "Seul le compte 'admin' par défaut est actif."
                    },
                    recommendation = "Créez un compte personnel (groupe full) et désactivez 'admin'.",
                    weight = 15
                )
            )

            // 6. Firewall input drop rule (15 pts)
            val hasInputDrop = filters.any { it["chain"] == "input" && it["action"] == "drop" && it["disabled"] != "true" }
            checks.add(
                SecurityCheckItem(
                    id = "fw_input",
                    title = "Pare-feu Input actif",
                    category = "Pare-feu",
                    severity = if (hasInputDrop) AuditSeverity.PASS else AuditSeverity.CRITICAL,
                    detail = if (hasInputDrop) "Au moins une règle drop protège la chaîne input." else "Aucune règle de blocage (drop) sur la chaîne input !",
                    recommendation = "Activez la protection WAN sur la chaîne input.",
                    weight = 15,
                    fixCommand = if (!hasInputDrop) listOf("/ip/firewall/filter/add", "=chain=input", "=connection-state=invalid", "=action=drop", "=comment=AfroWebServ Drop Invalid") else null,
                    fixLabel = "Ajouter Drop Invalid"
                )
            )

            // 7. FastTrack vs Hotspot conflict (10 pts)
            val hasFasttrack = filters.any { it["action"] == "fasttrack-connection" && it["disabled"] != "true" }
            val hasHsBypass = mangle.any { it["new-connection-mark"]?.contains("hotspot", true) == true } ||
                filters.any { it["action"] == "fasttrack-connection" && it["connection-mark"]?.startsWith("!") == true }
            val ftOk = hotspots.isEmpty() || !hasFasttrack || hasHsBypass
            checks.add(
                SecurityCheckItem(
                    id = "hs_fasttrack",
                    title = "Cohérence FastTrack / Hotspot",
                    category = "Performance",
                    severity = if (ftOk) AuditSeverity.PASS else AuditSeverity.WARNING,
                    detail = when {
                        hotspots.isEmpty() -> "Aucun serveur Hotspot actif."
                        !hasFasttrack -> "FastTrack désactivé (comptage exact)."
                        hasHsBypass -> "FastTrack actif avec bypass Hotspot."
                        else -> "FastTrack actif sans bypass : les queues et comptages tickets peuvent être faussés !"
                    },
                    recommendation = "Ajoutez un marquage de connexion bypass avant FastTrack.",
                    weight = 10
                )
            )

            // 8. Firmware RouterBOOT alignment (5 pts)
            val currentFw = rb["current-firmware"].orEmpty()
            val upgradeFw = rb["upgrade-firmware"].orEmpty()
            val fwOk = currentFw.isBlank() || upgradeFw.isBlank() || currentFw == upgradeFw
            checks.add(
                SecurityCheckItem(
                    id = "sys_fw",
                    title = "Firmware RouterBOOT à jour",
                    category = "Système",
                    severity = if (fwOk) AuditSeverity.PASS else AuditSeverity.WARNING,
                    detail = if (fwOk) "Firmware aligné ($currentFw)." else "Courant : $currentFw · Disponible : $upgradeFw",
                    recommendation = "Exécutez /system routerboard upgrade puis redémarrez en maintenance.",
                    weight = 5,
                    fixCommand = if (!fwOk) listOf("/system/routerboard/upgrade") else null,
                    fixLabel = "Mettre à niveau"
                )
            )

            // 9. Timezone / Clock sanity (5 pts)
            val tz = clock["time-zone-name"].orEmpty()
            val tzOk = tz.isNotBlank() && tz != "manual"
            checks.add(
                SecurityCheckItem(
                    id = "sys_clock",
                    title = "Fuseau horaire configuré",
                    category = "Système",
                    severity = if (tzOk) AuditSeverity.PASS else AuditSeverity.WARNING,
                    detail = if (tzOk) "Fuseau : $tz (${clock["time"] ?: ""})." else "Fuseau horaire manuel ou non défini.",
                    recommendation = "Définissez votre fuseau horaire et activez NTP.",
                    weight = 5
                )
            )

            val totalWeight = checks.sumOf { it.weight }.coerceAtLeast(1)
            val earned = checks.sumOf {
                when (it.severity) {
                    AuditSeverity.PASS -> it.weight
                    AuditSeverity.WARNING -> it.weight / 2
                    AuditSeverity.CRITICAL -> 0
                }
            }
            val score = ((earned.toDouble() / totalWeight) * 100).toInt().coerceIn(0, 100)

            SecurityAuditReport(
                routerName = res.identity,
                host = host,
                rosVersion = res.version,
                score = score,
                checks = checks
            )
        } catch (e: Exception) {
            SecurityAuditReport(
                routerName = host,
                host = host,
                rosVersion = "",
                score = 0,
                checks = checks,
                reachable = false,
                errorMessage = e.message
            )
        } finally {
            client.close()
        }
    }

    suspend fun detectNetworkAnomalies(
        host: String,
        port: Int,
        user: String,
        pass: String,
        useTls: Boolean = (port == 8729)
    ): Pair<Boolean, List<AnomalyItem>> = withContext(Dispatchers.IO) {
        val client = RouterOsApiClient(host.trim(), port, useTls = useTls)
        if (!client.connectAndLogin(user.trim(), pass)) {
            client.close()
            return@withContext false to emptyList()
        }
        val items = mutableListOf<AnomalyItem>()
        try {
            // 1. Rogue DHCP alerts
            val dhcpAlerts = client.queryMaps("/ip/dhcp-server/alert/print")
            if (dhcpAlerts.isEmpty()) {
                items.add(
                    AnomalyItem(
                        id = "dhcp_alert_missing",
                        type = "DHCP",
                        severity = AuditSeverity.WARNING,
                        title = "Surveillance DHCP pirate inactive",
                        detail = "Aucune sonde /ip dhcp-server alert n'est configurée pour détecter un routeur parasite branché à l'envers.",
                        actionLabel = "Activer sur bridge1",
                        actionCommand = listOf("/ip/dhcp-server/alert/add", "=interface=bridge1", "=disabled=no", "=alert-timeout=1m")
                    )
                )
            } else {
                dhcpAlerts.forEach { a ->
                    val unknown = a["unknown-server"].orEmpty()
                    if (unknown.isNotBlank()) {
                        items.add(
                            AnomalyItem(
                                id = "rogue_${a["interface"]}",
                                type = "Rogue DHCP",
                                severity = AuditSeverity.CRITICAL,
                                title = "Serveur DHCP pirate détecté !",
                                detail = "Interface ${a["interface"]} · Serveur inconnu : $unknown",
                                targetValue = unknown
                            )
                        )
                    }
                }
            }

            // 2. Duplicate MAC across different IPs in ARP (possible conflict / spoofing / repeater)
            val arps = client.queryMaps("/ip/arp/print").filter { !it["mac-address"].isNullOrBlank() && it["invalid"] != "true" }
            val byMac = arps.groupBy { it["mac-address"]?.uppercase(Locale.ROOT) ?: "" }
            byMac.filter { it.key.isNotBlank() && it.value.mapNotNull { r -> r["address"] }.distinct().size > 2 }.forEach { (mac, rows) ->
                val ips = rows.mapNotNull { it["address"] }.distinct().joinToString(", ")
                items.add(
                    AnomalyItem(
                        id = "dup_mac_$mac",
                        type = "ARP",
                        severity = AuditSeverity.WARNING,
                        title = "MAC multiple IP ($mac)",
                        detail = "Associée à ${rows.size} IP ($ips) — possible répéteur, partage ou spoofing.",
                        targetValue = mac
                    )
                )
            }

            // 3. Anti-sharing TTL=1 check
            val mangle = client.queryMaps("/ip/firewall/mangle/print")
            val hasTtlRule = mangle.any { it["action"] == "change-ttl" && it["disabled"] != "true" }
            if (!hasTtlRule) {
                items.add(
                    AnomalyItem(
                        id = "ttl_missing",
                        type = "Anti-partage",
                        severity = AuditSeverity.WARNING,
                        title = "Protection anti-partage TTL=1 absente",
                        detail = "Les clients peuvent repartager leur ticket Wi-Fi via le partage de connexion mobile.",
                        actionLabel = "Bloquer partage (TTL=1)",
                        actionCommand = listOf(
                            "/ip/firewall/mangle/add",
                            "=chain=postrouting",
                            "=out-interface=bridge1",
                            "=action=change-ttl",
                            "=new-ttl=set:1",
                            "=passthrough=yes",
                            "=comment=Anti-partage AfroWebServ"
                        )
                    )
                )
            }

            // 4. High bandwidth Hotspot users (top consumers > 500 MB)
            val active = client.getActiveUsers()
            active.forEach { u ->
                val mbOut = parseFormattedToMb(u.bytesOut)
                if (mbOut >= 500.0) {
                    items.add(
                        AnomalyItem(
                            id = "hog_${u.id}",
                            type = "Trafic élevé",
                            severity = AuditSeverity.WARNING,
                            title = "Forte conso : ${u.user} (${u.bytesOut})",
                            detail = "IP ${u.address} · MAC ${u.macAddress} · Uptime ${u.uptime}",
                            targetValue = u.id,
                            actionLabel = "Déconnecter",
                            actionCommand = listOf("/ip/hotspot/active/remove", "=.id=${u.id}")
                        )
                    )
                }
            }

            // 5. Bridge ports disabled/loop check
            val bPorts = client.queryMaps("/interface/bridge/port/print")
            bPorts.filter { it["status"] == "in-loop" || it["role"] == "alternate-port" }.forEach { bp ->
                items.add(
                    AnomalyItem(
                        id = "loop_${bp["interface"]}",
                        type = "Boucle STP",
                        severity = AuditSeverity.CRITICAL,
                        title = "Boucle / port bloqué STP : ${bp["interface"]}",
                        detail = "Bridge ${bp["bridge"]} · Rôle : ${bp["role"] ?: bp["status"]}"
                    )
                )
            }

            true to items
        } catch (_: Exception) {
            false to items
        } finally {
            client.close()
        }
    }

    suspend fun runGuidedTroubleshooter(
        host: String,
        port: Int,
        user: String,
        pass: String,
        useTls: Boolean = (port == 8729)
    ): TroubleshootReport = withContext(Dispatchers.IO) {
        val steps = mutableListOf<TroubleshootStep>()
        val client = RouterOsApiClient(host.trim(), port, useTls = useTls)

        // Step 1: API reachability
        if (!client.connectAndLogin(user.trim(), pass)) {
            client.close()
            steps.add(
                TroubleshootStep(
                    stepNumber = 1,
                    title = "Connexion API MikroTik",
                    status = AuditSeverity.CRITICAL,
                    detail = "Le routeur $host:$port ne répond pas ou les identifiants sont refusés."
                )
            )
            return@withContext TroubleshootReport(
                reachable = false,
                summary = "Routeur injoignable. Vérifiez le câble/Wi-Fi, l'adresse IP et les identifiants.",
                steps = steps,
                errorMessage = "API refusée sur $host:$port"
            )
        }

        try {
            val res = client.getSystemResource()
            steps.add(
                TroubleshootStep(
                    stepNumber = 1,
                    title = "Connexion API & Charge routeur",
                    status = if (res.cpuLoad < 85) AuditSeverity.PASS else AuditSeverity.WARNING,
                    detail = "${res.identity} en ligne (${client.lastConnectLatencyMs} ms) · CPU ${res.cpuLoad}% · RAM ${res.memoryUsedPercent}%"
                )
            )

            // Step 2: WAN Internet connectivity (ping 8.8.8.8 from router)
            val pings = client.runRouterPing("8.8.8.8", count = 3)
            val okPings = pings.filter { it.timeMs != null }
            val wanOk = okPings.isNotEmpty()
            val avgMs = if (wanOk) okPings.mapNotNull { it.timeMs }.average() else 0.0
            steps.add(
                TroubleshootStep(
                    stepNumber = 2,
                    title = "Accès Internet WAN (ping 8.8.8.8)",
                    status = when {
                        okPings.size == 3 && avgMs < 150 -> AuditSeverity.PASS
                        wanOk -> AuditSeverity.WARNING
                        else -> AuditSeverity.CRITICAL
                    },
                    detail = if (wanOk) {
                        "${okPings.size}/3 réponses · Moyenne ${String.format(Locale.ROOT, "%.1f", avgMs)} ms"
                    } else {
                        "Aucune réponse depuis Internet (0/3). Vérifiez le modem WAN, le câble Starlink/Fibre ou la passerelle."
                    }
                )
            )

            // Step 3: DNS configuration
            val dnsMap = client.queryMaps("/ip/dns/print").firstOrNull() ?: emptyMap()
            val dnsServers = dnsMap["servers"].orEmpty().ifBlank { dnsMap["dynamic-servers"].orEmpty() }
            val allowRemote = dnsMap["allow-remote-requests"] == "true"
            val dnsOk = dnsServers.isNotBlank() && allowRemote
            steps.add(
                TroubleshootStep(
                    stepNumber = 3,
                    title = "Serveur & Résolution DNS",
                    status = if (dnsOk) AuditSeverity.PASS else AuditSeverity.CRITICAL,
                    detail = "Serveurs : ${dnsServers.ifBlank { "aucun" }} · allow-remote-requests=${if (allowRemote) "yes" else "no"}",
                    fixLabel = if (!dnsOk) "Réparer DNS (8.8.8.8 / 1.1.1.1)" else null,
                    fixCommand = if (!dnsOk) listOf("/ip/dns/set", "=allow-remote-requests=yes", "=servers=8.8.8.8,1.1.1.1") else null
                )
            )

            // Step 4: DHCP Pool saturation
            val pools = client.queryMaps("/ip/pool/print")
            val leases = client.queryMaps("/ip/dhcp-server/lease/print")
            val boundCount = leases.count { it["status"] == "bound" }
            val poolText = pools.firstOrNull()?.get("ranges") ?: "aucun"
            val estCapacity = estimatePoolSize(poolText)
            val dhcpStatus = when {
                pools.isEmpty() -> AuditSeverity.CRITICAL
                estCapacity > 0 && boundCount >= (estCapacity * 0.9) -> AuditSeverity.WARNING
                else -> AuditSeverity.PASS
            }
            steps.add(
                TroubleshootStep(
                    stepNumber = 4,
                    title = "Serveur & Pool DHCP",
                    status = dhcpStatus,
                    detail = if (pools.isEmpty()) {
                        "Aucun pool DHCP trouvé."
                    } else {
                        "$boundCount bail(s) actif(s) / ~$estCapacity IP estimées (pool: $poolText)"
                    }
                )
            )

            // Step 5: Hotspot, Clock & FastTrack
            val hs = client.getHotspotServers()
            val disabledHs = hs.any { it.disabled }
            val clock = client.queryMaps("/system/clock/print").firstOrNull() ?: emptyMap()
            val yearOk = !clock["date"].orEmpty().contains("1970") && !clock["date"].orEmpty().contains("2020")
            val hsStatus = when {
                disabledHs || !yearOk -> AuditSeverity.WARNING
                else -> AuditSeverity.PASS
            }
            steps.add(
                TroubleshootStep(
                    stepNumber = 5,
                    title = "Hotspot & Horloge système",
                    status = hsStatus,
                    detail = "${hs.count { !it.disabled }}/${hs.size} serveur(s) Hotspot actif(s) · Date : ${clock["date"] ?: "?"} ${clock["time"] ?: ""}"
                )
            )

            val crit = steps.count { it.status == AuditSeverity.CRITICAL }
            val warn = steps.count { it.status == AuditSeverity.WARNING }
            val summary = when {
                crit > 0 -> "$crit problème(s) critique(s) détecté(s). Suivez les actions proposées ci-dessous."
                warn > 0 -> "Routeur opérationnel avec $warn point(s) d'attention."
                else -> "Tout est vert ! Le routeur, Internet, DNS, DHCP et Hotspot fonctionnent normalement."
            }

            TroubleshootReport(reachable = true, summary = summary, steps = steps)
        } catch (e: Exception) {
            TroubleshootReport(
                reachable = false,
                summary = "Erreur pendant le diagnostic : ${e.message}",
                steps = steps,
                errorMessage = e.message
            )
        } finally {
            client.close()
        }
    }

    private fun estimatePoolSize(ranges: String): Int {
        if (ranges.isBlank() || !ranges.contains("-")) return 0
        return try {
            val firstRange = ranges.split(",").first().trim()
            val start = firstRange.substringBefore("-").substringAfterLast(".").toInt()
            val end = firstRange.substringAfter("-").substringAfterLast(".").toInt()
            (end - start + 1).coerceAtLeast(0)
        } catch (_: Exception) {
            240
        }
    }

    private fun parseFormattedToMb(formatted: String): Double {
        val clean = formatted.trim().lowercase(Locale.ROOT).replace(",", ".")
        return when {
            clean.endsWith("go") -> clean.removeSuffix("go").trim().toDoubleOrNull()?.times(1024.0) ?: 0.0
            clean.endsWith("mo") -> clean.removeSuffix("mo").trim().toDoubleOrNull() ?: 0.0
            else -> 0.0
        }
    }
}
