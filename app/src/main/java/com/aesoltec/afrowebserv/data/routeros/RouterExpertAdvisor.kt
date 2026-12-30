package com.aesoltec.afrowebserv.data.routeros

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

enum class ExpertSeverity(val label: String) {
    CRITICAL("CRITIQUE"),
    WARNING("AVERTISSEMENT"),
    INFO("OBSERVATION"),
    OK("SAIN")
}

data class ExpertFinding(
    val id: String,
    val category: String,
    val title: String,
    val severity: ExpertSeverity,
    val confidencePercent: Int,
    val rootCause: String,
    val evidence: List<String>,
    val recommendation: String,
    val cliPreview: String? = null,
    val fixSentence: List<String>? = null,
    val fixLabel: String? = null
)

data class ExpertAdvisorReport(
    val reachable: Boolean,
    val routerName: String,
    val host: String,
    val rosVersion: String,
    val boardName: String,
    val cpuLoadPct: Int,
    val freeMemoryPct: Int,
    val uptime: String,
    val healthScore: Int,
    val findings: List<ExpertFinding>,
    val errorMessage: String? = null
)

object RouterExpertAdvisor {

    suspend fun analyzeRouter(
        host: String,
        port: Int,
        user: String,
        pass: String,
        useTls: Boolean = (port == 8729)
    ): ExpertAdvisorReport = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        if (cleanHost.isBlank()) {
            return@withContext ExpertAdvisorReport(
                reachable = false,
                routerName = "Non configuré",
                host = "",
                rosVersion = "",
                boardName = "",
                cpuLoadPct = 0,
                freeMemoryPct = 0,
                uptime = "",
                healthScore = 0,
                findings = emptyList(),
                errorMessage = "Aucune adresse IP définie pour ce routeur."
            )
        }

        val client = RouterOsApiClient(
            host = cleanHost,
            port = port,
            timeoutMs = 4500,
            useTls = useTls || port == 8729
        )
        if (!client.connectAndLogin(user.trim(), pass)) {
            client.close()
            return@withContext ExpertAdvisorReport(
                reachable = false,
                routerName = cleanHost,
                host = cleanHost,
                rosVersion = "",
                boardName = "",
                cpuLoadPct = 0,
                freeMemoryPct = 0,
                uptime = "",
                healthScore = 0,
                findings = emptyList(),
                errorMessage = "Échec de connexion API RouterOS vers $cleanHost:$port (vérifiez IP, port API/API-SSL ou identifiants)."
            )
        }

        try {
            val res = client.getSystemResource()
            val interfaces = client.queryMaps("/interface/print")
            val addresses = client.queryMaps("/ip/address/print")
            val routes = client.queryMaps("/ip/route/print")
            val dnsMap = client.queryMaps("/ip/dns/print").firstOrNull().orEmpty()
            val pools = client.queryMaps("/ip/pool/print")
            val dhcpServers = client.queryMaps("/ip/dhcp-server/print")
            val leases = client.queryMaps("/ip/dhcp-server/lease/print")
            val arpEntries = client.queryMaps("/ip/arp/print")
            val queues = client.queryMaps("/queue/simple/print")
            val hotspots = client.queryMaps("/ip/hotspot/print")
            val pppActive = client.queryMaps("/ppp/active/print")
            val filters = client.queryMaps("/ip/firewall/filter/print")
            val mangle = client.queryMaps("/ip/firewall/mangle/print")
            val natRules = client.queryMaps("/ip/firewall/nat/print")
            val logs = client.queryMaps("/log/print").takeLast(80)

            val findings = mutableListOf<ExpertFinding>()
            var score = 100

            val cpu = res.cpuLoad
            val freeMemPct = if (res.totalMemoryBytes > 0L) {
                ((res.freeMemoryBytes.toDouble() / res.totalMemoryBytes.toDouble()) * 100.0).toInt().coerceIn(0, 100)
            } else {
                100
            }

            // 1. CPU & Queue/FastTrack Saturation
            val activeSimpleQueues = queues.count { it["disabled"] != "true" }
            val hasFasttrack = filters.any { it["action"] == "fasttrack-connection" && it["disabled"] != "true" }
            if (cpu >= 85) {
                score -= 22
                val conf = if (activeSimpleQueues > 30 || !hasFasttrack) 94 else 82
                findings += ExpertFinding(
                    id = "exp_cpu_high",
                    category = "CPU / Ressources",
                    title = "Saturation processeur ($cpu%)",
                    severity = ExpertSeverity.CRITICAL,
                    confidencePercent = conf,
                    rootCause = if (activeSimpleQueues > 30) {
                        "Le traitement simultané de $activeSimpleQueues Simple Queues sans accélération matérielle sature le CPU."
                    } else {
                        "Charge CPU critique pouvant provoquer perte de paquets Hotspot/PPPoE et latence élevée."
                    },
                    evidence = listOf(
                        "CPU instantané : $cpu% (${res.boardName})",
                        "Simple Queues actives : $activeSimpleQueues",
                        "FastTrack actif : ${if (hasFasttrack) "Oui" else "Non"}"
                    ),
                    recommendation = "Réduisez les files inutiles, évitez le logging excessif des paquets ou activez FastTrack (avec bypass Hotspot si nécessaire)."
                )
            } else if (cpu >= 65) {
                score -= 10
                findings += ExpertFinding(
                    id = "exp_cpu_warn",
                    category = "CPU / Ressources",
                    title = "Charge processeur soutenue ($cpu%)",
                    severity = ExpertSeverity.WARNING,
                    confidencePercent = 78,
                    rootCause = "Marge CPU réduite en pointe de trafic.",
                    evidence = listOf("CPU : $cpu%", "Queues : $activeSimpleQueues"),
                    recommendation = "Surveillez l'évolution en heure de pointe et consolidez les règles pare-feu par address-list."
                )
            }

            // 2. RAM Pressure
            if (freeMemPct <= 14) {
                score -= 18
                findings += ExpertFinding(
                    id = "exp_mem_low",
                    category = "CPU / Ressources",
                    title = "Mémoire vive critique ($freeMemPct% libre)",
                    severity = ExpertSeverity.CRITICAL,
                    confidencePercent = 92,
                    rootCause = "Risque d'arrêt brutal de processus RouterOS (OOM) sur ${res.boardName}.",
                    evidence = listOf(
                        "RAM libre : ${res.freeMemoryBytes / (1024L * 1024L)} Mo / ${res.totalMemoryBytes / (1024L * 1024L)} Mo ($freeMemPct%)",
                        "Entrées ARP : ${arpEntries.size} · Baux DHCP : ${leases.size}"
                    ),
                    recommendation = "Limitez la taille du journal mémoire (/system logging action) et purgez les sessions ou files inactives."
                )
            }

            // 3. Default Route / WAN Connectivity
            val activeDefaultRoutes = routes.filter {
                it["dst-address"] == "0.0.0.0/0" && it["disabled"] != "true" && it["active"] == "true"
            }
            val configuredDefaultRoutes = routes.filter { it["dst-address"] == "0.0.0.0/0" && it["disabled"] != "true" }
            if (configuredDefaultRoutes.isEmpty()) {
                score -= 25
                findings += ExpertFinding(
                    id = "exp_no_default_route",
                    category = "DNS / Routage",
                    title = "Aucune route par défaut (0.0.0.0/0)",
                    severity = ExpertSeverity.CRITICAL,
                    confidencePercent = 98,
                    rootCause = "Le routeur n'a aucune passerelle par défaut configurée pour atteindre Internet.",
                    evidence = listOf("Routes totales : ${routes.size}", "Routes 0.0.0.0/0 : 0"),
                    recommendation = "Activez add-default-route=yes sur le client DHCP/PPPoE WAN ou ajoutez une route statique vers votre passerelle FAI."
                )
            } else if (activeDefaultRoutes.isEmpty()) {
                score -= 22
                findings += ExpertFinding(
                    id = "exp_inactive_default_route",
                    category = "DNS / Routage",
                    title = "Route par défaut inactive / passerelle injoignable",
                    severity = ExpertSeverity.CRITICAL,
                    confidencePercent = 95,
                    rootCause = "Une route 0.0.0.0/0 existe mais est marquée inactive (interface WAN coupée ou check-gateway en échec).",
                    evidence = configuredDefaultRoutes.take(3).map {
                        "Gateway=${it["gateway"] ?: "?"} · active=${it["active"] ?: "false"}"
                    },
                    recommendation = "Vérifiez l'état physique de l'interface WAN, l'authentification PPPoE et la joignabilité de la passerelle FAI."
                )
            }

            // 4. DNS Configuration & Remote Requests
            val dnsServers = dnsMap["servers"].orEmpty()
            val dynamicServers = dnsMap["dynamic-servers"].orEmpty()
            val allowRemote = dnsMap["allow-remote-requests"] == "true"
            if (dnsServers.isBlank() && dynamicServers.isBlank()) {
                score -= 15
                findings += ExpertFinding(
                    id = "exp_dns_missing",
                    category = "DNS / Routage",
                    title = "Aucun serveur DNS configuré",
                    severity = ExpertSeverity.CRITICAL,
                    confidencePercent = 96,
                    rootCause = "Les clients Hotspot/LAN ne peuvent pas résoudre les noms de domaine ni afficher le portail captif DNS.",
                    evidence = listOf("servers=(vide)", "dynamic-servers=(vide)"),
                    recommendation = "Configurez des résolveurs fiables (ex: 1.1.1.1,8.8.8.8) sur RouterOS.",
                    cliPreview = "/ip dns set servers=1.1.1.1,8.8.8.8 allow-remote-requests=yes",
                    fixSentence = listOf("/ip/dns/set", "=servers=1.1.1.1,8.8.8.8", "=allow-remote-requests=yes"),
                    fixLabel = "Configurer DNS 1.1.1.1 / 8.8.8.8"
                )
            } else if (!allowRemote && (dhcpServers.isNotEmpty() || hotspots.isNotEmpty())) {
                val wanDnsBlocked = filters.any { r ->
                    r["chain"] == "input" &&
                        r["disabled"] != "true" &&
                        (r["action"] == "drop" || r["action"] == "reject") &&
                        (r["dst-port"]?.split(',')?.any { it.trim() == "53" } == true) &&
                        (r["in-interface-list"]?.contains("WAN", ignoreCase = true) == true ||
                            r["in-interface-list"]?.contains("!LAN", ignoreCase = true) == true ||
                            r["in-interface"]?.contains("wan", ignoreCase = true) == true ||
                            r["in-interface"]?.contains("pppoe", ignoreCase = true) == true)
                }
                score -= 10
                findings += ExpertFinding(
                    id = "exp_dns_remote_off",
                    category = "DNS / Routage",
                    title = "Relais DNS local désactivé (allow-remote-requests=no)",
                    severity = ExpertSeverity.WARNING,
                    confidencePercent = 88,
                    rootCause = "Le DHCP ou Hotspot utilise souvent l'IP du routeur comme DNS, mais le routeur refuse les requêtes clientes.",
                    evidence = listOf(
                        "allow-remote-requests=false",
                        "Serveurs DHCP : ${dhcpServers.size}",
                        "Blocage pare-feu port 53 WAN : ${if (wanDnsBlocked) "détecté" else "NON détecté"}"
                    ),
                    recommendation = if (wanDnsBlocked) {
                        "Le port 53 WAN est déjà filtré : vous pouvez activer allow-remote-requests=yes."
                    } else {
                        "Sécurité : bloquez d'abord UDP/TCP 53 en entrée depuis l'interface WAN avant d'activer allow-remote-requests=yes (risque de résolveur ouvert)."
                    },
                    cliPreview = if (wanDnsBlocked) {
                        "/ip dns set allow-remote-requests=yes"
                    } else {
                        "/ip firewall filter add chain=input protocol=udp dst-port=53 in-interface-list=WAN action=drop\n/ip firewall filter add chain=input protocol=tcp dst-port=53 in-interface-list=WAN action=drop\n/ip dns set allow-remote-requests=yes"
                    },
                    fixSentence = if (wanDnsBlocked) listOf("/ip/dns/set", "=allow-remote-requests=yes") else emptyList(),
                    fixLabel = if (wanDnsBlocked) "Activer relais DNS LAN" else ""
                )
            }

            // 5. NAT Masquerade Check
            val hasMasquerade = natRules.any {
                it["chain"] == "srcnat" && it["disabled"] != "true" &&
                    (it["action"] == "masquerade" || it["action"] == "src-nat")
            }
            if (!hasMasquerade && routes.isNotEmpty()) {
                score -= 18
                findings += ExpertFinding(
                    id = "exp_no_nat",
                    category = "Pare-feu",
                    title = "Aucune règle NAT Masquerade active",
                    severity = ExpertSeverity.CRITICAL,
                    confidencePercent = 91,
                    rootCause = "Le routeur ping Internet mais les postes LAN/Hotspot n'ont aucun accès sortant faute de translation d'adresse.",
                    evidence = listOf("Règles NAT totales : ${natRules.size}", "srcnat active : aucune"),
                    recommendation = "Ajoutez une règle srcnat masquerade vers votre interface ou liste d'interfaces WAN."
                )
            }

            // 6. DHCP Pool Exhaustion Correlation
            val boundLeases = leases.count { it["status"] == "bound" }
            val poolCapacity = estimatePoolSize(pools)
            if (poolCapacity > 0 && boundLeases >= (poolCapacity * 0.88).toInt()) {
                score -= 16
                findings += ExpertFinding(
                    id = "exp_dhcp_full",
                    category = "DHCP / IP",
                    title = "Saturation imminente du pool DHCP ($boundLeases / ~$poolCapacity IP)",
                    severity = if (boundLeases >= poolCapacity - 2) ExpertSeverity.CRITICAL else ExpertSeverity.WARNING,
                    confidencePercent = 93,
                    rootCause = "Les nouveaux appareils n'obtiennent plus d'adresse IP locale faute d'adresses libres dans le pool.",
                    evidence = listOf(
                        "Baux actifs (bound) : $boundLeases",
                        "Capacité cumulée estimée des pools : ~$poolCapacity adresses",
                        "Durée de bail : ${dhcpServers.firstOrNull()?.get("lease-time") ?: "par défaut"}"
                    ),
                    recommendation = "Élargissez la plage /23 ou /22 sur le pont Hotspot/LAN ou réduisez le lease-time DHCP (ex: 30m ou 1h)."
                )
            }

            // 7. ARP Anomaly / Flood Check
            val incompleteArp = arpEntries.count { it["complete"] == "false" || it["mac-address"].isNullOrBlank() }
            if (incompleteArp >= 45 || arpEntries.size >= 400) {
                score -= 10
                findings += ExpertFinding(
                    id = "exp_arp_flood",
                    category = "DHCP / IP",
                    title = "Table ARP anormalement chargée (${arpEntries.size} entrées, $incompleteArp incomplètes)",
                    severity = ExpertSeverity.WARNING,
                    confidencePercent = 84,
                    rootCause = "Possible scan réseau sur le LAN, boucle L2 ou équipement mal configuré saturant les requêtes ARP.",
                    evidence = listOf(
                        "Entrées ARP : ${arpEntries.size}",
                        "Entrées sans MAC (incomplètes) : $incompleteArp"
                    ),
                    recommendation = "Isolez l'interface générant les requêtes et activez l'isolation client (client-isolation / port-isolation) sur les AP."
                )
            }

            // 8. Hotspot vs FastTrack Conflict
            val activeHotspots = hotspots.filter { it["disabled"] != "true" }
            val hasHsBypass = mangle.any { it["new-connection-mark"]?.contains("hotspot", true) == true } ||
                filters.any { it["action"] == "fasttrack-connection" && it["connection-mark"]?.startsWith("!") == true }
            if (activeHotspots.isNotEmpty() && hasFasttrack && !hasHsBypass) {
                score -= 14
                findings += ExpertFinding(
                    id = "exp_hotspot_fasttrack",
                    category = "Hotspot / PPPoE",
                    title = "Conflit FastTrack / Hotspot détecté",
                    severity = ExpertSeverity.WARNING,
                    confidencePercent = 95,
                    rootCause = "FastTrack court-circuite les Simple Queues et compteurs de trafic du Hotspot RouterOS.",
                    evidence = listOf(
                        "Serveurs Hotspot actifs : ${activeHotspots.size}",
                        "FastTrack actif sans marquage de contournement"
                    ),
                    recommendation = "Ajoutez un marquage de contournement Hotspot dans Mangle ou désactivez FastTrack pour garantir la limitation de débit."
                )
            }

            // 9. PPPoE MTU / MSS Clamping Check
            val pppoeIfaces = interfaces.filter {
                it["type"]?.contains("pppoe", ignoreCase = true) == true && it["disabled"] != "true"
            }
            val hasMssClamp = mangle.any {
                it["action"] == "change-mss" && it["disabled"] != "true"
            }
            if (pppoeIfaces.isNotEmpty() && !hasMssClamp) {
                score -= 9
                findings += ExpertFinding(
                    id = "exp_pppoe_mss",
                    category = "Hotspot / PPPoE",
                    title = "Absence de règle TCP MSS Clamping sur lien PPPoE",
                    severity = ExpertSeverity.WARNING,
                    confidencePercent = 87,
                    rootCause = "Avec une MTU PPPoE de 1480/1492 octets, certains sites HTTPS/bancaires restent bloqués (PMTU blackhole).",
                    evidence = listOf(
                        "Interfaces PPPoE : ${pppoeIfaces.joinToString { it["name"] ?: "pppoe" }}",
                        "Règle mangle change-mss : absente"
                    ),
                    recommendation = "Ajoutez une règle Mangle forward TCP SYN change-mss=clamp-to-pmtu.",
                    cliPreview = "/ip firewall mangle add chain=forward protocol=tcp tcp-flags=syn action=change-mss new-mss=clamp-to-pmtu comment=\"AfroWebServ MSS Clamp\"",
                    fixSentence = listOf(
                        "/ip/firewall/mangle/add",
                        "=chain=forward",
                        "=protocol=tcp",
                        "=tcp-flags=syn",
                        "=action=change-mss",
                        "=new-mss=clamp-to-pmtu",
                        "=comment=AfroWebServ MSS Clamp"
                    ),
                    fixLabel = "Ajouter MSS Clamp-to-PMTU"
                )
            }

            // 10. Interface Link Flaps / Hardware Errors
            val flakyIfaces = interfaces.filter { iface ->
                val downs = iface["link-downs"]?.toIntOrNull() ?: 0
                val rxErr = iface["rx-error"]?.toLongOrNull() ?: 0L
                val txDrop = iface["tx-drop"]?.toLongOrNull() ?: 0L
                iface["disabled"] != "true" && (downs >= 5 || rxErr >= 50 || txDrop >= 200)
            }
            if (flakyIfaces.isNotEmpty()) {
                score -= 10
                findings += ExpertFinding(
                    id = "exp_iface_flaps",
                    category = "Interfaces / L1",
                    title = "Instabilité couche physique sur ${flakyIfaces.size} interface(s)",
                    severity = ExpertSeverity.WARNING,
                    confidencePercent = 89,
                    rootCause = "Câble RJ45 défectueux, alimentation PoE insuffisante ou négociation Ethernet instable (100M/1G).",
                    evidence = flakyIfaces.take(4).map { i ->
                        "${i["name"] ?: "?"} : link-downs=${i["link-downs"] ?: "0"}, rx-err=${i["rx-error"] ?: "0"}, tx-drop=${i["tx-drop"] ?: "0"}"
                    },
                    recommendation = "Contrôlez les connecteurs RJ45, l'injecteur PoE et forcez la négociation si la distance dépasse 80m."
                )
            }

            // 11. Log Anomaly Correlation (Auth brute-force, RADIUS timeouts, DHCP exhausted)
            val loginFails = logs.count { it["message"]?.contains("login failure", ignoreCase = true) == true }
            val radiusTimeouts = logs.count { it["message"]?.contains("radius", ignoreCase = true) == true && it["message"]?.contains("timeout", ignoreCase = true) == true }
            val dhcpPoolEmptyLogs = logs.count { it["message"]?.contains("failed to give out IP", ignoreCase = true) == true }

            if (loginFails >= 5) {
                score -= 8
                findings += ExpertFinding(
                    id = "exp_log_bruteforce",
                    category = "Pare-feu",
                    title = "Tentatives d'intrusion détectées dans les journaux ($loginFails échecs)",
                    severity = ExpertSeverity.WARNING,
                    confidencePercent = 90,
                    rootCause = "Des connexions SSH/Winbox/API non autorisées ciblent le routeur.",
                    evidence = listOf("$loginFails événements 'login failure' dans les 80 derniers logs"),
                    recommendation = "Restreignez /ip service aux adresses LAN/VPN et bloquez les ports d'administration sur l'interface WAN."
                )
            }
            if (radiusTimeouts > 0) {
                score -= 10
                findings += ExpertFinding(
                    id = "exp_log_radius",
                    category = "Hotspot / PPPoE",
                    title = "Timeouts RADIUS détectés ($radiusTimeouts)",
                    severity = ExpertSeverity.CRITICAL,
                    confidencePercent = 92,
                    rootCause = "Le serveur d'authentification RADIUS/UserManager ne répond pas dans les délais.",
                    evidence = listOf("$radiusTimeouts timeout(s) RADIUS dans les journaux récents"),
                    recommendation = "Vérifiez le secret RADIUS, la route vers le serveur et augmentez le timeout RADIUS à 3000ms si le lien WAN est lent."
                )
            }
            if (dhcpPoolEmptyLogs > 0) {
                score -= 10
                findings += ExpertFinding(
                    id = "exp_log_dhcp_exhausted",
                    category = "DHCP / IP",
                    title = "Refus d'attribution DHCP enregistrés ($dhcpPoolEmptyLogs)",
                    severity = ExpertSeverity.CRITICAL,
                    confidencePercent = 97,
                    rootCause = "RouterOS a journalisé 'failed to give out IP address' suite à l'épuisement d'une plage DHCP.",
                    evidence = listOf("$dhcpPoolEmptyLogs échec(s) d'allocation DHCP récent(s)"),
                    recommendation = "Agrandissez immédiatement le pool IP ou réduisez le lease-time DHCP."
                )
            }

            if (findings.isEmpty()) {
                findings += ExpertFinding(
                    id = "exp_all_healthy",
                    category = "Synthèse",
                    title = "Aucune anomalie critique corrélée",
                    severity = ExpertSeverity.OK,
                    confidencePercent = 96,
                    rootCause = "CPU, RAM, routage par défaut, DNS, NAT, DHCP, interfaces et journaux RouterOS sont cohérents.",
                    evidence = listOf(
                        "CPU : $cpu% · RAM libre : $freeMemPct%",
                        "Hotspot actifs : ${hotspots.size} · PPP actifs : ${pppActive.size} · Baux DHCP : $boundLeases"
                    ),
                    recommendation = "Pensez à archiver une sauvegarde .rsc de référence dans le Journal Terrain."
                )
            }

            val sorted = findings.sortedWith(
                compareBy<ExpertFinding> { it.severity.ordinal }.thenByDescending { it.confidencePercent }
            )

            ExpertAdvisorReport(
                reachable = true,
                routerName = res.identity.ifBlank { cleanHost },
                host = cleanHost,
                rosVersion = res.version,
                boardName = res.boardName,
                cpuLoadPct = cpu,
                freeMemoryPct = freeMemPct,
                uptime = res.uptime,
                healthScore = score.coerceIn(0, 100),
                findings = sorted
            )
        } catch (e: Exception) {
            ExpertAdvisorReport(
                reachable = false,
                routerName = cleanHost,
                host = cleanHost,
                rosVersion = "",
                boardName = "",
                cpuLoadPct = 0,
                freeMemoryPct = 0,
                uptime = "",
                healthScore = 0,
                findings = emptyList(),
                errorMessage = "Erreur pendant l'analyse RouterOS : ${e.message ?: "inconnue"}"
            )
        } finally {
            client.close()
        }
    }

    suspend fun applyFixCommand(
        host: String,
        port: Int,
        user: String,
        pass: String,
        useTls: Boolean,
        sentence: List<String>
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val client = RouterOsApiClient(
            host = host.trim(),
            port = port,
            timeoutMs = 4000,
            useTls = useTls || port == 8729
        )
        try {
            if (!client.connectAndLogin(user.trim(), pass)) {
                return@withContext false to "Impossible de se connecter à $host:$port"
            }
            if (sentence.firstOrNull() == "/ip/firewall/mangle/add" && sentence.contains("=action=change-mss")) {
                val existingMangle = client.queryMaps("/ip/firewall/mangle/print")
                val alreadyExists = existingMangle.any {
                    it["action"] == "change-mss" &&
                        it["disabled"] != "true" &&
                        it["comment"] == "AfroWebServ MSS Clamp"
                }
                if (alreadyExists) {
                    return@withContext true to "Règle MSS Clamp déjà présente sur $host (aucun doublon créé)."
                }
            }
            val (ok, msg) = client.executeRawSentence(sentence)
            if (ok) {
                true to "Correctif appliqué sur $host"
            } else {
                false to "Refus RouterOS : ${msg.ifBlank { "erreur commande" }}"
            }
        } catch (e: Exception) {
            false to "Erreur réseau : ${e.message ?: "inconnue"}"
        } finally {
            client.close()
        }
    }

    private fun estimatePoolSize(pools: List<Map<String, String>>): Int {
        var total = 0
        for (p in pools) {
            val ranges = p["ranges"].orEmpty().split(',')
            for (r in ranges) {
                val parts = r.trim().split('-')
                if (parts.size == 2) {
                    val start = ipv4ToLong(parts[0].trim())
                    val end = ipv4ToLong(parts[1].trim())
                    if (start != null && end != null && end >= start) {
                        val diff = (end - start + 1).coerceAtMost(65536L)
                        total += diff.toInt()
                    }
                }
            }
        }
        return total
    }

    private fun ipv4ToLong(ip: String): Long? {
        val segs = ip.split('.')
        if (segs.size != 4) return null
        var acc = 0L
        for (s in segs) {
            val v = s.toLongOrNull() ?: return null
            if (v !in 0..255) return null
            acc = (acc shl 8) or v
        }
        return acc
    }
}
