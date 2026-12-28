package com.example.network

object MikroTikSetupEngine {
    /**
     * Generates a complete, auditable RouterOS script (v6 & v7 compatible).
     * Fixes the v10.3 bug by explicitly creating /interface pppoe-server server.
     * Supports 0, 1, or 2 wireless radios (2.4 & 5 GHz).
     */
    fun generateScript(cfg: SetupConfig, isRouterOs7: Boolean = true): String {
        val sb = StringBuilder()
        val subnetBase = cfg.gatewayIp.substringBeforeLast(".")
        val poolStart = "$subnetBase.10"
        val poolEnd = "$subnetBase.250"
        val networkAddr = "$subnetBase.0"
        val loginMethods = buildList {
            if (cfg.loginByHttpPap) add("http-pap")
            if (cfg.loginByHttpChap) add("http-chap")
            if (cfg.loginByCookie) add("cookie")
            if (cfg.loginByMac) add("mac")
            if (cfg.loginByMacCookie) add("mac-cookie")
            if (cfg.loginByHttps) add("https")
        }.ifEmpty { listOf("http-pap", "http-chap", "cookie") }.joinToString(",")

        sb.appendLine("# ==========================================================")
        sb.appendLine("# Script AfroWebServ — AESOLTEC AFRIQUE")
        sb.appendLine("# ATTENTION : Vérifiez ce script avant exécution.")
        sb.appendLine("# Ne partagez pas ce script s'il contient des mots de passe.")
        sb.appendLine("# ==========================================================")
        sb.appendLine(":global afroFailed false")
        sb.appendLine()

        if (cfg.createBackupFirst) {
            sb.appendLine("# 1. Sauvegarde préalable")
            sb.appendLine(":do { /system backup save name=avant-afro dont-encrypt=yes } on-error={ :log warning \"AfroSetup échec backup\" }")
            sb.appendLine()
        }

        if (cfg.wipeExistingConfig) {
            sb.appendLine("# 2. Nettoyage de la configuration (demandé explicitement)")
            sb.appendLine(":do { /ip hotspot remove [find] } on-error={}")
            sb.appendLine(":do { /ip dhcp-server remove [find] } on-error={}")
            sb.appendLine(":do { /interface bridge port remove [find] } on-error={}")
            sb.appendLine(":do { /interface bridge remove [find name!=\"${cfg.bridgeName}\"] } on-error={}")
            sb.appendLine()
        }

        sb.appendLine("# 3. Identité & Horloge (critique pour l'expiration des tickets)")
        sb.appendLine("/system identity set name=\"${esc(cfg.hostname)}\"")
        sb.appendLine("/system clock set time-zone-autodetect=no time-zone-name=\"${esc(cfg.timezone)}\"")
        if (cfg.enableNtpClientAndServer) {
            if (isRouterOs7) {
                sb.appendLine(":do { /system ntp client set enabled=yes servers=pool.ntp.org,time.google.com } on-error={ :log warning \"AfroSetup échec NTP client\" }")
                sb.appendLine(":do { /system ntp server set enabled=yes } on-error={ :log warning \"AfroSetup échec NTP server\" }")
            } else {
                sb.appendLine(":do { /system ntp client set enabled=yes primary-ntp=129.6.15.28 secondary-ntp=216.239.35.0 } on-error={}")
            }
        }
        sb.appendLine()

        sb.appendLine("# 4. Bridge (${cfg.bridgeName}) et ports LAN / Wi-Fi")
        sb.appendLine(":if ([:len [/interface bridge find name=\"${esc(cfg.bridgeName)}\"]] = 0) do={ /interface bridge add name=\"${esc(cfg.bridgeName)}\" }")
        for (port in cfg.lanPorts.distinct()) {
            if (port != cfg.wanInterface && port.isNotBlank()) {
                sb.appendLine(":do { /interface bridge port add bridge=\"${esc(cfg.bridgeName)}\" interface=\"${esc(port)}\" } on-error={ :log warning \"AfroSetup port $port déjà affecté\" }")
            }
        }
        if (cfg.wifiPorts.isNotEmpty()) {
            sb.appendLine("# Configuration des radios Wi-Fi détectées (${cfg.wifiPorts.size} radio(s))")
            if (cfg.wifiWpa2Password.isNotBlank()) {
                sb.appendLine(":do { /interface wireless security-profiles set [find default=yes] mode=dynamic-keys authentication-types=wpa2-psk wpa2-pre-shared-key=\"${esc(cfg.wifiWpa2Password)}\" } on-error={}")
            } else {
                sb.appendLine(":do { /interface wireless security-profiles set [find default=yes] mode=none } on-error={}")
            }
            for (w in cfg.wifiPorts.distinct()) {
                sb.appendLine(":do { /interface wireless set [find name=\"${esc(w)}\"] mode=ap-bridge ssid=\"${esc(cfg.wifiSsid)}\" disabled=no } on-error={ :log warning \"AfroSetup Wi-Fi $w ignoré (wifiwave2/absente)\" }")
                sb.appendLine(":do { /interface bridge port add bridge=\"${esc(cfg.bridgeName)}\" interface=\"${esc(w)}\" } on-error={}")
            }
        } else {
            sb.appendLine("# Aucune carte Wi-Fi intégrée sélectionnée (utilisez un AP externe sur un port coché)")
        }
        sb.appendLine()

        sb.appendLine("# 5. WAN (DHCP Client), Adressage LAN, DNS et DHCP Server")
        sb.appendLine(":do { /ip dhcp-client add interface=\"${esc(cfg.wanInterface)}\" disabled=no } on-error={}")
        sb.appendLine(":do { /ip address add address=${cfg.gatewayIp}/${cfg.subnetMaskBits} interface=\"${esc(cfg.bridgeName)}\" comment=\"AfroWebServ LAN\" } on-error={}")
        sb.appendLine("/ip dns set servers=${cfg.dnsPrimary},${cfg.dnsSecondary} allow-remote-requests=yes")
        sb.appendLine(":do { /ip pool add name=pool-hotspot ranges=$poolStart-$poolEnd } on-error={}")
        sb.appendLine(":do { /ip dhcp-server network add address=$networkAddr/${cfg.subnetMaskBits} gateway=${cfg.gatewayIp} dns-server=${cfg.gatewayIp},8.8.8.8 } on-error={}")
        sb.appendLine(":do { /ip dhcp-server add name=dhcp-hotspot interface=\"${esc(cfg.bridgeName)}\" address-pool=pool-hotspot disabled=no } on-error={}")
        sb.appendLine(":do { /ip firewall nat add chain=srcnat out-interface=\"${esc(cfg.wanInterface)}\" action=masquerade comment=\"AfroWebServ NAT\" } on-error={}")
        sb.appendLine()

        if (cfg.enableHotspot) {
            sb.appendLine("# 6. Serveur Hotspot (addresses-per-mac=${cfg.addressesPerMac})")
            sb.appendLine(":do { /ip hotspot profile add name=hsprof-afro hotspot-address=${cfg.gatewayIp} dns-name=\"${esc(cfg.hotspotDnsName)}\" html-directory=hotspot login-by=$loginMethods ${if (cfg.enableRadius) "use-radius=yes" else "use-radius=no"} } on-error={ :set afroFailed true; :log error \"AfroSetup échec: profil hotspot\" }")
            sb.appendLine(":do { /ip hotspot add name=hs-afro interface=\"${esc(cfg.bridgeName)}\" address-pool=pool-hotspot profile=hsprof-afro addresses-per-mac=${cfg.addressesPerMac} disabled=no } on-error={ :set afroFailed true; :log error \"AfroSetup échec: serveur hotspot\" }")
            sb.appendLine(":do { /ip hotspot user profile set [find default=yes] shared-users=${cfg.hotspotSharedUsers} rate-limit=\"${esc(cfg.hotspotDefaultRateLimit)}\" } on-error={ :set afroFailed true; :log error \"AfroSetup échec: profil utilisateur hotspot\" }")
            if (cfg.firstHotspotUser.isNotBlank()) {
                sb.appendLine(":do { /ip hotspot user add name=\"${esc(cfg.firstHotspotUser)}\" password=\"${esc(cfg.firstHotspotPassword)}\" profile=default comment=\"Premier utilisateur test AfroWebServ\" } on-error={ :log warning \"AfroSetup échec: premier utilisateur (existe déjà ?)\" }")
            }
            cfg.walledGardenHosts.split(",", ";", "\n").map { it.trim() }.filter { it.isNotBlank() }.forEach { host ->
                sb.appendLine(":do { /ip hotspot walled-garden add dst-host=\"${esc(host)}\" action=allow } on-error={ :set afroFailed true; :log error \"AfroSetup échec: walled-garden $host\" }")
            }
            sb.appendLine()
        }

        if (cfg.enableAntiShareTtl) {
            sb.appendLine("# 7. Anti-partage de connexion (Mangle TTL)")
            sb.appendLine(":do { /ip firewall mangle add chain=postrouting out-interface=\"${esc(cfg.bridgeName)}\" action=change-ttl new-ttl=set:1 passthrough=yes comment=\"AfroWebServ Anti-Partage TTL\" } on-error={}")
            sb.appendLine()
        }

        if (cfg.enablePppoe) {
            val pppBase = cfg.pppoeGateway.substringBeforeLast(".")
            sb.appendLine("# 8. Serveur PPPoE (création explicite /interface pppoe-server server)")
            sb.appendLine(":do { /ip pool add name=pool-pppoe ranges=${cfg.pppoePoolStart}-${cfg.pppoePoolEnd} } on-error={}")
            sb.appendLine(":do { /ppp profile add name=prof-pppoe-afro local-address=${cfg.pppoeGateway} remote-address=pool-pppoe dns-server=${cfg.gatewayIp},8.8.8.8 rate-limit=\"${esc(cfg.pppoeRateLimit)}\" only-one=yes } on-error={}")
            sb.appendLine(":do { /interface pppoe-server server add service-name=\"${esc(cfg.pppoeServiceName)}\" interface=\"${esc(cfg.bridgeName)}\" default-profile=prof-pppoe-afro authentication=pap,chap,mschap1,mschap2 one-session-per-host=yes disabled=no } on-error={ :log warning \"AfroSetup échec serveur PPPoE\" }")
            sb.appendLine(":do { /ip firewall nat add chain=srcnat src-address=$pppBase.0/24 out-interface=\"${esc(cfg.wanInterface)}\" action=masquerade comment=\"AfroWebServ NAT PPPoE\" } on-error={}")
            if (cfg.enablePppAutoExpireScheduler) {
                val expireScript = esc(buildPppExpireScript(isRouterOs7))
                sb.appendLine(":do { /system scheduler add name=afro-ppp-expire interval=01:00:00 start-time=startup on-event=\"$expireScript\" comment=\"AfroWebServ PPP expiration auto\" } on-error={}")
            }
            sb.appendLine()
        }

        if (cfg.enableRadius && cfg.radiusAddress.isNotBlank()) {
            sb.appendLine("# 9. Serveur RADIUS")
            sb.appendLine(":do { /radius add service=hotspot,ppp address=${cfg.radiusAddress} secret=\"${esc(cfg.radiusSecret)}\" timeout=3000ms } on-error={}")
            sb.appendLine()
        }

        if (cfg.enableZeroTier && cfg.zeroTierNetworkId.isNotBlank()) {
            sb.appendLine("# 10. ZeroTier (paquet zerotier requis)")
            sb.appendLine(":do { /zerotier enable zt1; /zerotier interface add network=${cfg.zeroTierNetworkId} instance=zt1 } on-error={ :log warning \"AfroSetup ZeroTier non installé ou mode bloqué\" }")
            sb.appendLine()
        }

        if (cfg.enableL2tp && cfg.l2tpServerHost.isNotBlank()) {
            sb.appendLine("# 11. Client VPN L2TP")
            sb.appendLine(":do { /interface l2tp-client add name=l2tp-afro connect-to=\"${esc(cfg.l2tpServerHost)}\" user=\"${esc(cfg.l2tpUser)}\" password=\"${esc(cfg.l2tpPassword)}\" disabled=no } on-error={}")
            sb.appendLine()
        }

        if (cfg.hardenServices) {
            sb.appendLine("# 12. Sécurisation des accès depuis le WAN")
            sb.appendLine(":do { /ip service disable telnet,ftp,api-ssl } on-error={}")
            sb.appendLine(":do { /ip firewall filter add chain=input in-interface=\"${esc(cfg.wanInterface)}\" protocol=tcp dst-port=21,22,23,80,8291,8728 action=drop comment=\"AfroWebServ Protection WAN\" } on-error={}")
            sb.appendLine()
        }

        if (cfg.enableDailyReboot) {
            sb.appendLine("# 13. Redémarrage quotidien de maintenance (04:00)")
            sb.appendLine(":do { /system scheduler add name=afro-reboot-04h interval=1d start-time=04:00:00 on-event=\"/system reboot\" } on-error={}")
            sb.appendLine()
        }

        sb.appendLine(":if (\$afroFailed) do={ :log error \"AfroSetup terminé avec erreurs : consulter le journal\" } else={ :log info \"AfroSetup terminé avec succès\" }")
        return sb.toString()
    }

    /**
     * Hourly RouterOS scheduler script that disables & disconnects PPP secrets tagged AUTOEXP:1
     * whose EXP:YYYY-MM-DD date has passed. Works on both RouterOS 6 & 7 (ISO & legacy date formats).
     */
    fun buildPppExpireScript(isRos710Plus: Boolean): String = if (isRos710Plus) {
        ":local d [/system clock get date]; " +
            ":foreach s in=[/ppp secret find disabled=no] do={ " +
            ":local c [/ppp secret get \$s comment]; " +
            ":if ([:find \$c \"AUTOEXP:1\"] >= 0 && [:find \$c \"EXP:\"] >= 0) do={ " +
            ":local p ([:find \$c \"EXP:\"] + 4); " +
            ":local exp [:pick \$c \$p (\$p + 10)]; " +
            ":if (\$exp < \$d) do={ " +
            ":local n [/ppp secret get \$s name]; " +
            "/ppp secret set \$s disabled=yes; " +
            "/ppp active remove [find name=\$n]; " +
            ":log warning (\"AfroPPP expiré: \" . \$n); } } }"
    } else {
        ":local raw [/system clock get date]; " +
            ":local mos \"janfebmaraprmayjunjulaugsepoctnovdec\"; " +
            ":local mm (([:find \$mos [:pick \$raw 0 3]] / 3) + 1); " +
            ":if (\$mm < 10) do={ :set mm (\"0\" . \$mm) }; " +
            ":local d ([:pick \$raw 7 11] . \"-\" . \$mm . \"-\" . [:pick \$raw 4 6]); " +
            ":foreach s in=[/ppp secret find disabled=no] do={ " +
            ":local c [/ppp secret get \$s comment]; " +
            ":if ([:find \$c \"AUTOEXP:1\"] >= 0 && [:find \$c \"EXP:\"] >= 0) do={ " +
            ":local p ([:find \$c \"EXP:\"] + 4); " +
            ":local exp [:pick \$c \$p (\$p + 10)]; " +
            ":if (\$exp < \$d) do={ " +
            ":local n [/ppp secret get \$s name]; " +
            "/ppp secret set \$s disabled=yes; " +
            "/ppp active remove [find name=\$n]; " +
            ":log warning (\"AfroPPP expiré: \" . \$n); } } }"
    }

    private fun esc(s: String): String = s.replace("\\", "\\\\").replace("\"", "\\\"").replace("$", "\\$")
}
