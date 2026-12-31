package com.aesoltec.afrowebserv.data.security.assessment

import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.Locale

enum class GuardianProfile(val label: String, val subtitle: String) {
    QUICK_AUDIT("RouterOS Quick Audit", "Contrôles essentiels : comptes, services en clair, pare-feu WAN"),
    HARDENING("RouterOS Hardening", "Profil complet CIS/MikroTik : ACLs, MNDP, DNS, NTP, logs, sauvegardes"),
    EXPOSURE_REVIEW("RouterOS Exposure Review", "Focus services exposés, NAT/redirections, SNMP et accès distants"),
    HOTSPOT_REVIEW("Hotspot Security Review", "Audit portail captif, isolation clients, walled-garden & HTTPS")
}

enum class GuardianFindingStatus(val label: String) {
    PASS("Conforme"),
    MISCONFIGURATION("Mauvaise configuration"),
    RISK("Risque théorique / Conseil"),
    OBSERVATION("Information")
}

data class GuardianCheckResult(
    val ruleId: String,
    val title: String,
    val category: String,
    val status: GuardianFindingStatus,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String,
    val previewCli: String = "",
    val cweId: String = "",
    val reference: String = "MikroTik Security Guide"
)

data class GuardianAuditReport(
    val targetLabel: String,
    val profile: GuardianProfile,
    val sourceMode: String, // "API RouterOS (lecture seule)" ou "Export .rsc hors-ligne"
    val routerOsVersion: String = "",
    val architecture: String = "",
    val boardName: String = "",
    val score: Int,
    val checks: List<GuardianCheckResult>,
    val hardeningPreviewScript: String,
    val cveAdvisoryNotice: String = "",
    val error: String? = null
)

/**
 * MikroTik Security Guardian (Section 5.B & 6.3).
 * Fonctionne en lecture seule via API/API-SSL ou hors-ligne sur un export `.rsc`.
 * - Ne tente jamais d'exploitation ni de force brute.
 * - N'inclut jamais de mots de passe dans les preuves ou rapports.
 * - Génère uniquement un aperçu `.rsc` nécessitant sauvegarde + approbation explicite avant exécution.
 */
object MikroTikSecurityGuardian {

    private val REDACT_PASSWORD_REGEX = Regex("""(password|secret|passphrase|key|community)\s*=\s*("[^"]*"|\S+)""", RegexOption.IGNORE_CASE)

    suspend fun auditLiveSite(
        site: MikhmonSite,
        profile: GuardianProfile
    ): GuardianAuditReport = withContext(Dispatchers.IO) {
        if (site.ip.isBlank()) {
            return@withContext GuardianAuditReport(
                targetLabel = site.name,
                profile = profile,
                sourceMode = "API RouterOS (lecture seule)",
                score = 0,
                checks = emptyList(),
                hardeningPreviewScript = "",
                error = "Adresse IP du routeur non configurée."
            )
        }
        val client = RouterOsApiClient.forSite(site, timeoutMs = 4500)
        if (!client.connectAndLogin(site.user, site.pass)) {
            client.close()
            return@withContext GuardianAuditReport(
                targetLabel = "${site.name} (${site.ip})",
                profile = profile,
                sourceMode = "API RouterOS (lecture seule)",
                score = 0,
                checks = emptyList(),
                hardeningPreviewScript = "",
                error = "Connexion API lecture seule refusée sur ${site.ip}:${site.port}"
            )
        }

        try {
            val res = client.getSystemResource()
            val services = client.queryMaps("/ip/service/print")
            val users = client.queryMaps("/user/print")
            val filters = client.queryMaps("/ip/firewall/filter/print")
            val nats = client.queryMaps("/ip/firewall/nat/print")
            val dns = client.queryMaps("/ip/dns/print").firstOrNull() ?: emptyMap()
            val snmp = client.queryMaps("/snmp/print").firstOrNull() ?: emptyMap()
            val snmpComms = client.queryMaps("/snmp/community/print")
            val ntp = client.queryMaps("/system/ntp/client/print").firstOrNull() ?: emptyMap()
            val discovery = client.queryMaps("/ip/neighbor/discovery-settings/print").firstOrNull() ?: emptyMap()
            val macWinbox = client.queryMaps("/tool/mac-server/mac-winbox/print").firstOrNull() ?: emptyMap()
            val hotspots = client.queryMaps("/ip/hotspot/print")
            val hotspotProfiles = client.queryMaps("/ip/hotspot/profile/print")

            val checks = mutableListOf<GuardianCheckResult>()

            // 1. RouterOS version & advisory
            val ver = res.version.trim()
            val isV6 = ver.startsWith("6.")
            val isOldV7 = ver.startsWith("7.1.") || ver.startsWith("7.2.") || ver.startsWith("7.3.") || ver.startsWith("7.4.")
            checks += GuardianCheckResult(
                ruleId = "ROS-VER-01",
                title = "Version RouterOS et cycle de support",
                category = "Système",
                status = if (isV6 || isOldV7) GuardianFindingStatus.RISK else GuardianFindingStatus.PASS,
                severity = if (isV6 || isOldV7) FindingSeverity.HIGH else FindingSeverity.INFO,
                evidence = "Version détectée : ${ver.ifBlank { "Inconnue" }} (${res.boardName})",
                remediation = "Maintenir RouterOS sur la branche Stable/Long-term v7 récente et mettre à jour le bootloader RouterBOARD.",
                cweId = "CWE-1104"
            )

            // 2. Cleartext admin services
            val enabledCleartext = services.filter {
                it["disabled"] != "true" && it["name"] in setOf("telnet", "ftp", "www", "api")
            }
            checks += GuardianCheckResult(
                ruleId = "ROS-SVC-01",
                title = "Services d'administration en clair",
                category = "Services",
                status = if (enabledCleartext.isNotEmpty()) GuardianFindingStatus.MISCONFIGURATION else GuardianFindingStatus.PASS,
                severity = FindingSeverity.CRITICAL,
                evidence = if (enabledCleartext.isNotEmpty()) {
                    "Actifs en clair : ${enabledCleartext.joinToString { "${it["name"]}:${it["port"]}" }}"
                } else {
                    "telnet, ftp, www et api (8728) sont désactivés."
                },
                remediation = "Désactiver telnet, ftp, www et api ; privilégier ssh, www-ssl et api-ssl (8729).",
                previewCli = if (enabledCleartext.isNotEmpty()) {
                    enabledCleartext.joinToString("\n") { "/ip service disable ${it["name"]}" }
                } else "",
                cweId = "CWE-319"
            )

            // 3. Unrestricted service address ACL
            val openAcl = services.filter {
                it["disabled"] != "true" && it["address"].isNullOrBlank()
            }
            if (profile != GuardianProfile.HOTSPOT_REVIEW) {
                checks += GuardianCheckResult(
                    ruleId = "ROS-SVC-02",
                    title = "Restriction IP (address=) sur /ip service",
                    category = "Services",
                    status = if (openAcl.isNotEmpty()) GuardianFindingStatus.MISCONFIGURATION else GuardianFindingStatus.PASS,
                    severity = FindingSeverity.HIGH,
                    evidence = if (openAcl.isNotEmpty()) {
                        "Sans filtre IP : ${openAcl.joinToString { it["name"].orEmpty() }}"
                    } else {
                        "Tous les services actifs restreignent les adresses sources."
                    },
                    remediation = "Limiter winbox, ssh et api-ssl au sous-réseau d'administration uniquement.",
                    previewCli = if (openAcl.isNotEmpty()) {
                        openAcl.joinToString("\n") { "/ip service set ${it["name"]} address=192.168.88.0/24" }
                    } else "",
                    cweId = "CWE-284"
                )
            }

            // 4. Default admin user
            val activeDefaultAdmin = users.any { it["name"] == "admin" && it["disabled"] != "true" }
            checks += GuardianCheckResult(
                ruleId = "ROS-AUTH-01",
                title = "Compte par défaut « admin » actif",
                category = "Authentification",
                status = if (activeDefaultAdmin) GuardianFindingStatus.MISCONFIGURATION else GuardianFindingStatus.PASS,
                severity = FindingSeverity.CRITICAL,
                evidence = if (activeDefaultAdmin) "Utilisateur « admin » actif (${users.size} compte(s) total)." else "Compte « admin » désactivé ou remplacé.",
                remediation = "Créer un compte nominatif groupe full puis désactiver « admin ».",
                previewCli = if (activeDefaultAdmin) "/user add name=netadmin group=full password=\"<MOT_DE_PASSE_FORT>\"\n/user disable admin" else "",
                cweId = "CWE-798"
            )

            // 5. Firewall WAN input drop & rule ordering
            val inputRules = filters.filter { it["chain"] == "input" && it["disabled"] != "true" }
            val hasWanDrop = inputRules.any {
                it["action"] == "drop" && (it["in-interface-list"]?.contains("WAN", true) == true || it["in-interface"]?.contains("ether1", true) == true)
            }
            val estRelIdx = inputRules.indexOfFirst { it["connection-state"]?.contains("established") == true }
            val dropIdx = inputRules.indexOfFirst { it["action"] == "drop" }
            val badOrder = estRelIdx >= 0 && dropIdx in 0 until estRelIdx
            checks += GuardianCheckResult(
                ruleId = "ROS-FW-01",
                title = "Pare-feu WAN (chaîne input) et ordre des règles",
                category = "Pare-feu",
                status = when {
                    !hasWanDrop -> GuardianFindingStatus.MISCONFIGURATION
                    badOrder -> GuardianFindingStatus.MISCONFIGURATION
                    else -> GuardianFindingStatus.PASS
                },
                severity = FindingSeverity.CRITICAL,
                evidence = when {
                    !hasWanDrop -> "Aucune règle drop explicite détectée sur l'interface WAN en chaîne input."
                    badOrder -> "Une règle drop précède accept established,related (index $dropIdx < $estRelIdx)."
                    else -> "Chaîne input structurée avec accept established,related puis drop WAN."
                },
                remediation = "Placer accept established,related avant le drop WAN par défaut sur /ip firewall filter.",
                previewCli = if (!hasWanDrop) {
                    "/ip firewall filter add chain=input connection-state=established,related action=accept comment=\"AfroGuardian Est/Rel\"\n" +
                        "/ip firewall filter add chain=input in-interface-list=WAN action=drop comment=\"AfroGuardian Drop WAN\""
                } else "",
                cweId = "CWE-284"
            )

            // 6. Open DNS resolver check
            val remoteDns = dns["allow-remote-requests"] == "true"
            val wanDnsBlocked = filters.any {
                it["chain"] == "input" && it["disabled"] != "true" && it["action"] == "drop" &&
                    (it["dst-port"] == "53" || it["in-interface-list"]?.contains("WAN", true) == true)
            }
            checks += GuardianCheckResult(
                ruleId = "ROS-DNS-01",
                title = "Exposition du résolveur DNS (port 53)",
                category = "DNS",
                status = if (remoteDns && !wanDnsBlocked) GuardianFindingStatus.MISCONFIGURATION else GuardianFindingStatus.PASS,
                severity = FindingSeverity.HIGH,
                evidence = "allow-remote-requests=${dns["allow-remote-requests"] ?: "false"}, protection WAN=${if (wanDnsBlocked) "Oui" else "Non confirmée"}",
                remediation = "Bloquer UDP/TCP 53 en entrée depuis l'interface WAN pour éviter toute amplification DNS.",
                previewCli = if (remoteDns && !wanDnsBlocked) {
                    "/ip firewall filter add chain=input protocol=udp dst-port=53 in-interface-list=WAN action=drop comment=\"Block WAN DNS\""
                } else "",
                cweId = "CWE-406"
            )

            if (profile == GuardianProfile.HARDENING || profile == GuardianProfile.EXPOSURE_REVIEW) {
                // 7. MNDP & MAC-Winbox
                val mndpOpen = discovery["discover-interface-list"].let { it.isNullOrBlank() || it.equals("all", true) }
                val macOpen = macWinbox["allowed-interface-list"].let { it.isNullOrBlank() || it.equals("all", true) }
                checks += GuardianCheckResult(
                    ruleId = "ROS-DISC-01",
                    title = "Découverte MNDP et MAC-Winbox restreints",
                    category = "Exposition L2",
                    status = if (mndpOpen || macOpen) GuardianFindingStatus.MISCONFIGURATION else GuardianFindingStatus.PASS,
                    severity = FindingSeverity.MEDIUM,
                    evidence = "MNDP=${discovery["discover-interface-list"] ?: "all"}, MAC-Winbox=${macWinbox["allowed-interface-list"] ?: "all"}",
                    remediation = "Restreindre MNDP et MAC-Server à une interface-list=MGMT.",
                    previewCli = if (mndpOpen || macOpen) {
                        "/ip neighbor discovery-settings set discover-interface-list=LAN\n/tool mac-server mac-winbox set allowed-interface-list=LAN"
                    } else "",
                    cweId = "CWE-200"
                )

                // 8. SNMP communities
                val snmpEnabled = snmp["enabled"] == "true"
                val defaultComm = snmpComms.filter {
                    val n = it["name"].orEmpty().lowercase(Locale.ROOT)
                    (n == "public" || n == "private") && it["disabled"] != "true"
                }
                checks += GuardianCheckResult(
                    ruleId = "ROS-SNMP-01",
                    title = "Configuration SNMP et communautés par défaut",
                    category = "SNMP",
                    status = when {
                        !snmpEnabled -> GuardianFindingStatus.PASS
                        defaultComm.isNotEmpty() -> GuardianFindingStatus.MISCONFIGURATION
                        else -> GuardianFindingStatus.OBSERVATION
                    },
                    severity = if (defaultComm.isNotEmpty()) FindingSeverity.HIGH else FindingSeverity.INFO,
                    evidence = if (!snmpEnabled) "SNMP désactivé." else "SNMP actif · communautés par défaut : ${defaultComm.joinToString { it["name"].orEmpty() }.ifBlank { "Aucune" }}",
                    remediation = "Supprimer « public »/« private », restreindre par IP ou migrer vers SNMPv3 (auth+priv).",
                    cweId = "CWE-798"
                )

                // 9. NAT dst-nat exposure review
                val dstNats = nats.filter { it["chain"] == "dstnat" && it["disabled"] != "true" }
                if (dstNats.isNotEmpty()) {
                    checks += GuardianCheckResult(
                        ruleId = "ROS-NAT-01",
                        title = "Inventaire des redirections de ports (dstnat)",
                        category = "NAT",
                        status = GuardianFindingStatus.OBSERVATION,
                        severity = FindingSeverity.MEDIUM,
                        evidence = "${dstNats.size} règle(s) dst-nat active(s) : " + dstNats.take(5).joinToString {
                            "${it["protocol"] ?: "any"}:${it["dst-port"] ?: "*"}->${it["to-addresses"] ?: "?"}"
                        },
                        remediation = "Vérifier que chaque redirection est justifiée et restreinte par src-address si possible."
                    )
                }

                // 10. NTP synchronization
                val ntpEnabled = ntp["enabled"] == "true"
                checks += GuardianCheckResult(
                    ruleId = "ROS-NTP-01",
                    title = "Horodatage NTP pour corrélation des journaux",
                    category = "Journaux",
                    status = if (ntpEnabled) GuardianFindingStatus.PASS else GuardianFindingStatus.RISK,
                    severity = FindingSeverity.LOW,
                    evidence = "NTP client enabled=${ntp["enabled"] ?: "false"}",
                    remediation = "Activer /system ntp client pour garantir l'exactitude des logs.",
                    previewCli = if (!ntpEnabled) "/system ntp client set enabled=yes" else ""
                )
            }

            if (profile == GuardianProfile.HOTSPOT_REVIEW || hotspots.isNotEmpty()) {
                val insecureLogin = hotspotProfiles.filter {
                    val by = it["login-by"].orEmpty()
                    !by.contains("https", true) && by.isNotBlank()
                }
                checks += GuardianCheckResult(
                    ruleId = "ROS-HS-01",
                    title = "Sécurité du portail Hotspot (HTTPS & isolation)",
                    category = "Hotspot",
                    status = if (hotspots.isEmpty()) GuardianFindingStatus.OBSERVATION else if (insecureLogin.isNotEmpty()) GuardianFindingStatus.MISCONFIGURATION else GuardianFindingStatus.PASS,
                    severity = if (insecureLogin.isNotEmpty()) FindingSeverity.HIGH else FindingSeverity.INFO,
                    evidence = if (hotspots.isEmpty()) "Aucun serveur Hotspot actif." else "${hotspots.size} Hotspot(s), profils sans login HTTPS : ${insecureLogin.size}",
                    remediation = "Activer login-by=https avec certificat TLS et isoler les clients Wi-Fi (default-forwarding=no).",
                    cweId = "CWE-319"
                )
            }

            val preview = buildHardeningScript(site.name, checks)
            GuardianAuditReport(
                targetLabel = "${site.name} (${site.ip})",
                profile = profile,
                sourceMode = "API RouterOS (lecture seule)",
                routerOsVersion = ver,
                architecture = res.architectureName,
                boardName = res.boardName,
                score = computeScore(checks),
                checks = checks,
                hardeningPreviewScript = preview,
                cveAdvisoryNotice = "Correspondance version purement informative basée sur la branche RouterOS (${ver.ifBlank { "N/A" }}). Aucune tentative d'exploitation effectuée."
            )
        } finally {
            client.close()
        }
    }

    /**
     * Analyse 100% hors-ligne d'un export texte `.rsc` RouterOS (sans aucune connexion réseau).
     * Expurge automatiquement tout mot de passe dans les preuves affichées.
     */
    fun auditRscExport(
        rscText: String,
        profile: GuardianProfile = GuardianProfile.HARDENING
    ): GuardianAuditReport {
        val lines = rscText.lines()
        val checks = mutableListOf<GuardianCheckResult>()
        val cleanText = redactSecrets(rscText)

        fun hasMatch(regex: Regex) = lines.any { !it.trimStart().startsWith("#") && regex.containsMatchIn(it) }

        // Check cleartext services disabled
        val cleartextDisabled = listOf("telnet", "ftp", "www", "api").filter { svc ->
            hasMatch(Regex("""/ip\s+service.*set.*\b$svc\b.*disabled=yes""", RegexOption.IGNORE_CASE)) ||
                hasMatch(Regex("""set\s+\[\s*find\s+name=$svc\s*\].*disabled=yes""", RegexOption.IGNORE_CASE))
        }
        val missingDisable = listOf("telnet", "ftp", "www", "api") - cleartextDisabled.toSet()
        checks += GuardianCheckResult(
            ruleId = "RSC-SVC-01",
            title = "Désactivation des services en clair dans l'export .rsc",
            category = "Services",
            status = if (missingDisable.isNotEmpty()) GuardianFindingStatus.RISK else GuardianFindingStatus.PASS,
            severity = FindingSeverity.HIGH,
            evidence = if (missingDisable.isNotEmpty()) "Non désactivés explicitement : ${missingDisable.joinToString()}" else "telnet, ftp, www, api désactivés dans le .rsc.",
            remediation = "Inclure la désactivation explicite de telnet, ftp, www et api.",
            previewCli = missingDisable.joinToString("\n") { "/ip service disable $it" },
            cweId = "CWE-319"
        )

        // Check WAN drop firewall
        val hasInputDrop = hasMatch(Regex("""chain=input.*action=drop""", RegexOption.IGNORE_CASE))
        checks += GuardianCheckResult(
            ruleId = "RSC-FW-01",
            title = "Règles de filtrage input dans le .rsc",
            category = "Pare-feu",
            status = if (hasInputDrop) GuardianFindingStatus.PASS else GuardianFindingStatus.MISCONFIGURATION,
            severity = FindingSeverity.CRITICAL,
            evidence = if (hasInputDrop) "Règle chain=input action=drop présente." else "Aucune règle chain=input action=drop détectée.",
            remediation = "Ajouter un pare-feu input WAN drop par défaut.",
            previewCli = if (!hasInputDrop) "/ip firewall filter add chain=input in-interface-list=WAN action=drop comment=\"AfroGuardian Drop WAN\"" else "",
            cweId = "CWE-284"
        )

        // Check plain password lines in export
        val hasInlinePwd = lines.any {
            !it.trimStart().startsWith("#") &&
                Regex("""password\s*=\s*"?(admin|1234|12345|password|""|)"?(\s|$)""", RegexOption.IGNORE_CASE).containsMatchIn(it)
        }
        checks += GuardianCheckResult(
            ruleId = "RSC-AUTH-01",
            title = "Détection de mots de passe faibles/vides dans le .rsc",
            category = "Authentification",
            status = if (hasInlinePwd) GuardianFindingStatus.MISCONFIGURATION else GuardianFindingStatus.PASS,
            severity = FindingSeverity.CRITICAL,
            evidence = if (hasInlinePwd) "Mot de passe faible ou vide repéré (valeur expurgée par sécurité)." else "Aucun mot de passe trivial détecté.",
            remediation = "Remplacer tout mot de passe par défaut avant déploiement.",
            cweId = "CWE-798"
        )

        // Check SNMP public community
        val hasPublicSnmp = hasMatch(Regex("""/snmp\s+community.*name=public""", RegexOption.IGNORE_CASE))
        checks += GuardianCheckResult(
            ruleId = "RSC-SNMP-01",
            title = "Communauté SNMP « public » exposée",
            category = "SNMP",
            status = if (hasPublicSnmp) GuardianFindingStatus.MISCONFIGURATION else GuardianFindingStatus.PASS,
            severity = FindingSeverity.HIGH,
            evidence = if (hasPublicSnmp) "Entrée /snmp community name=public détectée." else "Aucune communauté « public » trouvée.",
            remediation = "Désactiver ou renommer la communauté SNMP.",
            cweId = "CWE-798"
        )

        // Check DNS remote requests without protection hint
        val hasDnsRemote = hasMatch(Regex("""allow-remote-requests=yes""", RegexOption.IGNORE_CASE))
        val hasDnsBlock = hasMatch(Regex("""dst-port=53.*action=drop""", RegexOption.IGNORE_CASE))
        checks += GuardianCheckResult(
            ruleId = "RSC-DNS-01",
            title = "DNS distant & filtrage port 53",
            category = "DNS",
            status = if (hasDnsRemote && !hasDnsBlock) GuardianFindingStatus.MISCONFIGURATION else GuardianFindingStatus.PASS,
            severity = FindingSeverity.HIGH,
            evidence = "allow-remote-requests=yes=${hasDnsRemote}, blocage port 53=${hasDnsBlock}",
            remediation = "Ajouter une règle drop UDP/TCP 53 sur in-interface-list=WAN.",
            previewCli = if (hasDnsRemote && !hasDnsBlock) "/ip firewall filter add chain=input protocol=udp dst-port=53 in-interface-list=WAN action=drop" else "",
            cweId = "CWE-406"
        )

        val lineCount = cleanText.lines().size
        return GuardianAuditReport(
            targetLabel = "Export .rsc hors-ligne ($lineCount lignes)",
            profile = profile,
            sourceMode = "Analyse statique .rsc (secrets expurgés)",
            score = computeScore(checks),
            checks = checks,
            hardeningPreviewScript = buildHardeningScript("Export-RSC", checks),
            cveAdvisoryNotice = "Analyse statique hors-ligne : les secrets ont été automatiquement expurgés des preuves."
        )
    }

    fun redactSecrets(input: String): String =
        REDACT_PASSWORD_REGEX.replace(input) { m -> "${m.groupValues[1]}=[EXPURGÉ]" }

    private fun computeScore(checks: List<GuardianCheckResult>): Int {
        if (checks.isEmpty()) return 0
        var penalty = 0
        checks.forEach { c ->
            if (c.status == GuardianFindingStatus.MISCONFIGURATION || c.status == GuardianFindingStatus.RISK) {
                penalty += when (c.severity) {
                    FindingSeverity.CRITICAL -> 22
                    FindingSeverity.HIGH -> 14
                    FindingSeverity.MEDIUM -> 8
                    FindingSeverity.LOW -> 4
                    FindingSeverity.INFO -> 0
                }
            }
        }
        return (100 - penalty).coerceIn(0, 100)
    }

    private fun buildHardeningScript(siteLabel: String, checks: List<GuardianCheckResult>): String {
        val snippets = checks.mapNotNull { c -> c.previewCli.takeIf { it.isNotBlank() }?.let { "# [${c.ruleId}] ${c.title}\n$it" } }
        if (snippets.isEmpty()) return "# Aucune instruction de durcissement supplémentaire suggérée pour $siteLabel."
        return buildString {
            appendLine("# =============================================================")
            appendLine("# PREVISUALISATION DURCISSEMENT MIKROTIK - AFROWEBSERV GUARDIAN")
            appendLine("# Cible : $siteLabel")
            appendLine("# IMPORTANT : Effectuez d'abord /system backup save avant toute application.")
            appendLine("# =============================================================")
            snippets.forEach {
                appendLine()
                appendLine(it)
            }
        }
    }
}
