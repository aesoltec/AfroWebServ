package com.aesoltec.afrowebserv.ui.wizard

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.routeros.L2tpMode
import com.aesoltec.afrowebserv.data.routeros.MultiWanMode
import com.aesoltec.afrowebserv.data.routeros.QosMode
import com.aesoltec.afrowebserv.data.routeros.RouterCapabilities
import com.aesoltec.afrowebserv.data.routeros.RouterOsWizardEngine
import com.aesoltec.afrowebserv.data.routeros.WifiDualBandMode
import com.aesoltec.afrowebserv.data.routeros.WizardConfig
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily

@Composable
fun WizardSectionCard(
    title: String,
    subtitle: String? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = AfroGreenPrimary,
                fontWeight = FontWeight.Bold
            )
            if (!subtitle.isNullOrBlank()) {
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = AfroTextMuted
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
fun WizardCheckRow(label: String, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(vertical = 2.dp)
    ) {
        Checkbox(checked = checked, onCheckedChange = onToggle)
        Spacer(modifier = Modifier.width(4.dp))
        Text(label, style = MaterialTheme.typography.bodyMedium, color = AfroTextInk)
    }
}

@Composable
fun WizardSwitchRow(label: String, description: String? = null, checked: Boolean, onToggle: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onToggle(!checked) }
            .padding(vertical = 4.dp)
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Text(label, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, color = AfroTextInk)
            if (!description.isNullOrBlank()) {
                Text(description, style = MaterialTheme.typography.bodySmall, color = AfroTextMuted)
            }
        }
        Switch(checked = checked, onCheckedChange = onToggle)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WizardIdentityClockSection(
    config: WizardConfig,
    onChange: (WizardConfig) -> Unit
) {
    WizardSectionCard(
        title = "1. Identité, Horloge & NTP",
        subtitle = "Synchronisation horaire indispensable pour les logs et l'expiration des tickets (v6 & v7)"
    ) {
        OutlinedTextField(
            value = config.routerName,
            onValueChange = { onChange(config.copy(routerName = it)) },
            label = { Text("Nom du routeur (System Identity)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth().testTag("input_wizard_router_name")
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Version RouterOS cible :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
            FilterChip(
                selected = config.isRosV7,
                onClick = { onChange(config.copy(isRosV7 = true)) },
                label = { Text("v7 (Moderne)") },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AfroGreenContainer, selectedLabelColor = AfroGreenPrimary)
            )
            FilterChip(
                selected = !config.isRosV7,
                onClick = { onChange(config.copy(isRosV7 = false)) },
                label = { Text("v6 (Legacy)") },
                colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AfroGreenContainer, selectedLabelColor = AfroGreenPrimary)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        WizardSwitchRow(
            label = "Fuseau horaire automatique",
            description = "Détection via IP publique (time-zone-autodetect)",
            checked = config.autoTimezone,
            onToggle = { onChange(config.copy(autoTimezone = it)) }
        )
        if (!config.autoTimezone) {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = config.timeZoneName,
                onValueChange = { onChange(config.copy(timeZoneName = it)) },
                label = { Text("Fuseau horaire (time-zone-name)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf("Africa/Abidjan", "Africa/Dakar", "Africa/Douala", "Africa/Bamako", "Africa/Lome", "Africa/Cotonou", "Europe/Paris", "UTC").forEach { tz ->
                    FilterChip(
                        selected = config.timeZoneName == tz,
                        onClick = { onChange(config.copy(timeZoneName = tz)) },
                        label = { Text(tz, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AfroGreenContainer, selectedLabelColor = AfroGreenPrimary)
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        WizardSwitchRow(
            label = "Client NTP (Synchronisation Internet)",
            description = "Gère automatiquement la syntaxe v7 (servers) et v6",
            checked = config.enableNtpClient,
            onToggle = { onChange(config.copy(enableNtpClient = it)) }
        )
        if (config.enableNtpClient) {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = config.ntpServers,
                onValueChange = { onChange(config.copy(ntpServers = it)) },
                label = { Text("Serveurs NTP (séparés par virgule)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
        WizardSwitchRow(
            label = "Serveur NTP local",
            description = "Distribue l'heure exacte aux antennes et AP du LAN",
            checked = config.enableNtpServer,
            onToggle = { onChange(config.copy(enableNtpServer = it)) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WizardNetworkDhcpSection(
    config: WizardConfig,
    availableInterfaces: List<String>,
    onChange: (WizardConfig) -> Unit
) {
    WizardSectionCard(
        title = "2. Réseau, Bridge & Serveur DHCP",
        subtitle = "Adressage LAN, pool d'adresses dynamique, bail et DNS"
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = config.wanPort,
                onValueChange = { onChange(config.copy(wanPort = it)) },
                label = { Text("Port WAN (Internet)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = config.bridgeName,
                onValueChange = { onChange(config.copy(bridgeName = it)) },
                label = { Text("Nom du Bridge", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Text("Ports LAN inclus dans ${config.bridgeName} :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
        Spacer(modifier = Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            availableInterfaces.filter { it != config.wanPort && it != config.bridgeName && !it.startsWith("wlan") && !it.startsWith("wifi") }.forEach { iface ->
                val selected = config.lanPorts.contains(iface)
                FilterChip(
                    selected = selected,
                    onClick = {
                        val updated = if (selected) config.lanPorts - iface else config.lanPorts + iface
                        onChange(config.copy(lanPorts = updated))
                    },
                    label = { Text(iface, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AfroGreenContainer, selectedLabelColor = AfroGreenPrimary)
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = config.routerIpWithMask,
                onValueChange = { newIp ->
                    val (start, end) = RouterOsWizardEngine.suggestPoolForCidr(newIp)
                    val ipOnly = RouterOsWizardEngine.ipWithoutMask(newIp)
                    onChange(
                        config.copy(
                            routerIpWithMask = newIp,
                            dhcpPoolStart = start,
                            dhcpPoolEnd = end,
                            dhcpDnsServers = "$ipOnly,8.8.8.8,1.1.1.1"
                        )
                    )
                },
                label = { Text("IP LAN / Masque", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                singleLine = true,
                modifier = Modifier.weight(1.4f).testTag("input_wizard_lan_ip")
            )
            OutlinedButton(
                onClick = {
                    val (start, end) = RouterOsWizardEngine.suggestPoolForCidr(config.routerIpWithMask)
                    val ipOnly = RouterOsWizardEngine.ipWithoutMask(config.routerIpWithMask)
                    onChange(config.copy(dhcpPoolStart = start, dhcpPoolEnd = end, dhcpDnsServers = "$ipOnly,8.8.8.8,1.1.1.1"))
                },
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Auto pool", fontSize = 11.sp)
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = config.dhcpPoolStart,
                onValueChange = { onChange(config.copy(dhcpPoolStart = it)) },
                label = { Text("Début pool DHCP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = config.dhcpPoolEnd,
                onValueChange = { onChange(config.copy(dhcpPoolEnd = it)) },
                label = { Text("Fin pool DHCP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = config.dhcpLeaseTime,
                onValueChange = { onChange(config.copy(dhcpLeaseTime = it)) },
                label = { Text("Bail DHCP (lease-time)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = config.dhcpDomain,
                onValueChange = { onChange(config.copy(dhcpDomain = it)) },
                label = { Text("Domaine local", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf("30m", "1h", "6h", "12h", "1d").forEach { lease ->
                FilterChip(
                    selected = config.dhcpLeaseTime == lease,
                    onClick = { onChange(config.copy(dhcpLeaseTime = lease)) },
                    label = { Text(lease, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AfroGreenContainer, selectedLabelColor = AfroGreenPrimary)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = config.dhcpDnsServers,
            onValueChange = { onChange(config.copy(dhcpDnsServers = it)) },
            label = { Text("Serveurs DNS distribués par DHCP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        WizardSwitchRow(
            label = "DHCP Authoritative",
            description = "Empêche les serveurs DHCP pirates sur le LAN",
            checked = config.dhcpAuthoritative,
            onToggle = { onChange(config.copy(dhcpAuthoritative = it)) }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WizardWifiDualBandSection(
    config: WizardConfig,
    caps: RouterCapabilities?,
    onChange: (WizardConfig) -> Unit
) {
    WizardSectionCard(
        title = "3. Wi-Fi & Double Bande (2.4 / 5 GHz)",
        subtitle = "Compatible wireless classique (v6) et wifi / wifiwave2 (v7)"
    ) {
        if (caps != null && caps.wifiInterfaces.isNotEmpty()) {
            Surface(
                color = AfroInfoContainer,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    "Détecté sur le routeur : ${caps.wifiInterfaces.joinToString(", ") { "${it.name} (${if (it.is5Ghz) "5G" else "2.4G"})" }} · pilote ${caps.wifiDriver}",
                    fontSize = 11.sp,
                    color = AfroInfo,
                    modifier = Modifier.padding(8.dp)
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
        }

        WizardSwitchRow(
            label = "Activer et configurer le Wi-Fi intégré",
            checked = config.enableWifi,
            onToggle = { onChange(config.copy(enableWifi = it)) }
        )

        if (config.enableWifi) {
            WizardSwitchRow(
                label = "Mode Double Bande (2.4 GHz + 5 GHz)",
                description = "Active la configuration distincte ou unifiée des deux radios",
                checked = config.enableDualBand,
                onToggle = { onChange(config.copy(enableDualBand = it)) }
            )

            Spacer(modifier = Modifier.height(6.dp))
            Text("Pilote RouterOS :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("auto" to "Auto", "wireless" to "wireless (v6)", "wifi" to "wifi (v7.13+)", "wifiwave2" to "wifiwave2").forEach { (key, label) ->
                    FilterChip(
                        selected = config.wifiDriver == key,
                        onClick = { onChange(config.copy(wifiDriver = key)) },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AfroGreenContainer, selectedLabelColor = AfroGreenPrimary)
                    )
                }
            }

            if (config.enableDualBand) {
                Spacer(modifier = Modifier.height(8.dp))
                Text("Stratégie Double Bande :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                Spacer(modifier = Modifier.height(4.dp))
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    WifiDualBandMode.entries.forEach { mode ->
                        val selected = config.wifiMode == mode
                        Surface(
                            color = if (selected) AfroGreenContainer else Color(0xFFF6F9F7),
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, if (selected) AfroGreenPrimary else AfroOutline),
                            modifier = Modifier.fillMaxWidth().clickable { onChange(config.copy(wifiMode = mode)) }
                        ) {
                            Column(modifier = Modifier.padding(10.dp)) {
                                Text(mode.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (selected) AfroGreenPrimary else AfroTextInk)
                                Text(mode.description, fontSize = 11.sp, color = AfroTextMuted)
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            OutlinedTextField(
                value = config.wifiSsid24,
                onValueChange = { onChange(config.copy(wifiSsid24 = it, wifiSsid = it)) },
                label = { Text(if (config.enableDualBand && config.wifiMode != WifiDualBandMode.UNIFIED) "SSID 2.4 GHz (Hotspot)" else "Nom du réseau Wi-Fi (SSID)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            if (config.enableDualBand && config.wifiMode != WifiDualBandMode.UNIFIED) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = config.wifiSsid5,
                    onValueChange = { onChange(config.copy(wifiSsid5 = it)) },
                    label = { Text("SSID 5 GHz (${if (config.wifiMode == WifiDualBandMode.STAFF_GUEST) "Réseau Staff privé" else "Rapide"})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            Spacer(modifier = Modifier.height(8.dp))
            Text("Sécurité Wi-Fi (2.4 GHz) :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf("none" to "Ouvert (Hotspot)", "wpa2-psk" to "WPA2-PSK", "wpa3-psk" to "WPA2/WPA3").forEach { (key, label) ->
                    FilterChip(
                        selected = config.wifiSecurity == key,
                        onClick = { onChange(config.copy(wifiSecurity = key)) },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AfroGreenContainer, selectedLabelColor = AfroGreenPrimary)
                    )
                }
            }

            if (config.wifiSecurity != "none") {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = config.wifiKey,
                    onValueChange = { onChange(config.copy(wifiKey = it)) },
                    label = { Text("Clé Wi-Fi (min 8 caractères)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            if (config.enableDualBand && config.wifiMode == WifiDualBandMode.STAFF_GUEST) {
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = config.wifiStaffKey,
                    onValueChange = { onChange(config.copy(wifiStaffKey = it)) },
                    label = { Text("Clé Wi-Fi 5 GHz Staff (WPA2 privé)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = config.wifiCountry,
                onValueChange = { onChange(config.copy(wifiCountry = it)) },
                label = { Text("Pays / Réglementation radio (country)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun WizardHotspotSection(
    config: WizardConfig,
    onChange: (WizardConfig) -> Unit
) {
    WizardSectionCard(
        title = "4. Hotspot, DNS & 1er Utilisateur",
        subtitle = "Crée automatiquement l'entrée /ip dns static et le premier compte de test"
    ) {
        WizardSwitchRow(
            label = "Activer le serveur Hotspot",
            checked = config.enableHotspot,
            onToggle = { onChange(config.copy(enableHotspot = it)) }
        )
        if (config.enableHotspot) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = config.hotspotDns,
                onValueChange = { onChange(config.copy(hotspotDns = it)) },
                label = { Text("Nom DNS du portail Hotspot (ex: wifi.zone)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth().testTag("input_wizard_hotspot_dns")
            )
            Text(
                "Une entrée DNS statique résoudra automatiquement ${config.hotspotDns.ifBlank { "wifi.zone" }} vers ${RouterOsWizardEngine.ipWithoutMask(config.routerIpWithMask)} même hors connexion Internet.",
                style = MaterialTheme.typography.labelSmall,
                color = AfroTextMuted,
                modifier = Modifier.padding(top = 4.dp)
            )
            Spacer(modifier = Modifier.height(10.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = config.addressesPerMac,
                    onValueChange = { onChange(config.copy(addressesPerMac = it)) },
                    label = { Text("IP / MAC", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = config.sharedUsers,
                    onValueChange = { onChange(config.copy(sharedUsers = it)) },
                    label = { Text("Appareils/Ticket", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = config.rateLimit,
                    onValueChange = { onChange(config.copy(rateLimit = it)) },
                    label = { Text("Débit défaut", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1.2f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = AfroOutline)
            Spacer(modifier = Modifier.height(10.dp))
            Text("Premier utilisateur Hotspot par défaut", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = AfroGreenPrimary)
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = config.initialUser,
                    onValueChange = { onChange(config.copy(initialUser = it)) },
                    label = { Text("Identifiant", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("input_wizard_init_user")
                )
                OutlinedTextField(
                    value = config.initialPass,
                    onValueChange = { onChange(config.copy(initialPass = it)) },
                    label = { Text("Mot de passe", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f).testTag("input_wizard_init_pass")
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = config.initialUserProfile,
                    onValueChange = { onChange(config.copy(initialUserProfile = it)) },
                    label = { Text("Profil", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = config.initialUserUptime,
                    onValueChange = { onChange(config.copy(initialUserUptime = it)) },
                    label = { Text("Limite durée (0 = illimité)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = AfroOutline)
            Spacer(modifier = Modifier.height(6.dp))
            Text("Méthodes d'authentification (login-by)", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
            Row(modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.weight(1f)) {
                    WizardCheckRow("HTTP CHAP", config.httpChap) { onChange(config.copy(httpChap = it)) }
                    WizardCheckRow("HTTP PAP", config.httpPap) { onChange(config.copy(httpPap = it)) }
                    WizardCheckRow("Cookie", config.cookie) { onChange(config.copy(cookie = it)) }
                }
                Column(modifier = Modifier.weight(1f)) {
                    WizardCheckRow("MAC Cookie", config.macCookie) { onChange(config.copy(macCookie = it)) }
                    WizardCheckRow("Auth MAC", config.macAuth) { onChange(config.copy(macAuth = it)) }
                    WizardCheckRow("HTTPS Login", config.httpsAuth) { onChange(config.copy(httpsAuth = it)) }
                }
            }
            WizardSwitchRow(
                label = "Anti-partage de connexion (TTL=1)",
                description = "Empêche un client de repartager son ticket en point d'accès",
                checked = config.blockSharingTtl,
                onToggle = { onChange(config.copy(blockSharingTtl = it)) }
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = config.walledGardenDomains,
                onValueChange = { onChange(config.copy(walledGardenDomains = it)) },
                label = { Text("Walled Garden (domaines libres, séparés par virgule)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun WizardVpnSection(
    config: WizardConfig,
    caps: RouterCapabilities?,
    onChange: (WizardConfig) -> Unit
) {
    WizardSectionCard(
        title = "5. Accès distant & VPNs",
        subtitle = "WireGuard, L2TP/IPsec et ZeroTier pour administrer le routeur à distance"
    ) {
        // WireGuard
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween, modifier = Modifier.fillMaxWidth()) {
            Column(modifier = Modifier.weight(1f)) {
                Text("WireGuard (RouterOS v7)", fontWeight = FontWeight.Bold, color = AfroTextInk)
                Text(
                    if (caps != null && !caps.isRosV7) "Non supporté sur RouterOS v6 détecté" else "Tunnel moderne ultra-rapide UDP",
                    fontSize = 11.sp,
                    color = if (caps != null && !caps.isRosV7) AfroWarningText else AfroTextMuted
                )
            }
            Switch(
                checked = config.enableWireguard,
                onCheckedChange = { onChange(config.copy(enableWireguard = it)) }
            )
        }
        if (config.enableWireguard) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = config.wireguardName,
                    onValueChange = { onChange(config.copy(wireguardName = it)) },
                    label = { Text("Interface", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = config.wireguardPort,
                    onValueChange = { onChange(config.copy(wireguardPort = it)) },
                    label = { Text("Port UDP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = config.wireguardAddress,
                onValueChange = { onChange(config.copy(wireguardAddress = it)) },
                label = { Text("Adresse IP Tunnel (ex: 10.200.200.2/24)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = config.wireguardPeerPublicKey,
                onValueChange = { onChange(config.copy(wireguardPeerPublicKey = it)) },
                label = { Text("Clé publique du Peer (optionnel)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = config.wireguardPeerEndpoint,
                    onValueChange = { onChange(config.copy(wireguardPeerEndpoint = it)) },
                    label = { Text("Endpoint IP:Port", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = config.wireguardPeerAllowedIps,
                    onValueChange = { onChange(config.copy(wireguardPeerAllowedIps = it)) },
                    label = { Text("Allowed IPs", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = AfroOutline)
        Spacer(modifier = Modifier.height(10.dp))

        // L2TP / IPsec
        WizardSwitchRow(
            label = "L2TP / IPsec",
            description = "Compatible RouterOS v6 et v7 (client ou serveur VPN)",
            checked = config.enableL2tp,
            onToggle = { onChange(config.copy(enableL2tp = it)) }
        )
        if (config.enableL2tp) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                L2tpMode.entries.forEach { mode ->
                    FilterChip(
                        selected = config.l2tpMode == mode,
                        onClick = { onChange(config.copy(l2tpMode = mode)) },
                        label = { Text(if (mode == L2tpMode.CLIENT) "Client" else "Serveur", fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AfroGreenContainer, selectedLabelColor = AfroGreenPrimary)
                    )
                }
            }
            if (config.l2tpMode == L2tpMode.CLIENT) {
                Spacer(modifier = Modifier.height(6.dp))
                OutlinedTextField(
                    value = config.l2tpConnectTo,
                    onValueChange = { onChange(config.copy(l2tpConnectTo = it)) },
                    label = { Text("Adresse du serveur VPN (connect-to)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = config.l2tpUser,
                    onValueChange = { onChange(config.copy(l2tpUser = it)) },
                    label = { Text("Utilisateur L2TP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = config.l2tpPassword,
                    onValueChange = { onChange(config.copy(l2tpPassword = it)) },
                    label = { Text("Mot de passe", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = config.l2tpIpsecSecret,
                onValueChange = { onChange(config.copy(l2tpIpsecSecret = it)) },
                label = { Text("Clé partagée IPsec (optionnel)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                visualTransformation = PasswordVisualTransformation(),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = AfroOutline)
        Spacer(modifier = Modifier.height(10.dp))

        // ZeroTier
        WizardSwitchRow(
            label = "ZeroTier VPN (v7 ARM / ARM64 / x86)",
            description = when {
                caps?.hasZeroTierPackage == true -> "Paquet ZeroTier installé et prêt ✓"
                caps?.zeroTierCompatibleArch == true -> "Architecture compatible (installez le paquet zerotier)"
                caps != null -> "Non disponible sur cette architecture (${caps.systemResource.architectureName})"
                else -> "Nécessite RouterOS v7 avec paquet zerotier"
            },
            checked = config.enableZeroTier,
            onToggle = { onChange(config.copy(enableZeroTier = it)) }
        )
        if (config.enableZeroTier) {
            if (caps != null && !caps.hasZeroTierPackage) {
                Surface(
                    color = AfroWarningBg,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(bottom = 6.dp)
                ) {
                    Text(
                        "Attention : le paquet ZeroTier n'est pas actif sur ce routeur. Le script ignorera l'erreur sans bloquer.",
                        fontSize = 11.sp,
                        color = AfroWarningText,
                        modifier = Modifier.padding(8.dp)
                    )
                }
            }
            OutlinedTextField(
                value = config.zeroTierId,
                onValueChange = { onChange(config.copy(zeroTierId = it)) },
                label = { Text("Network ID ZeroTier (16 hex)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
fun WizardSecurityApiSection(
    config: WizardConfig,
    onChange: (WizardConfig) -> Unit
) {
    WizardSectionCard(
        title = "6. Sécurité, FastTrack & API Mikhmon",
        subtitle = "Protection WAN, intégrité des queues Hotspot et compte API dédié"
    ) {
        WizardSwitchRow(
            label = "Pare-feu WAN sécurisé",
            description = "Bloque les accès non sollicités depuis le port Internet",
            checked = config.secureFirewall,
            onToggle = { onChange(config.copy(secureFirewall = it)) }
        )
        WizardSwitchRow(
            label = "Bypass FastTrack pour le Hotspot",
            description = "Indispensable pour le comptage exact des données & débits",
            checked = config.fasttrackBypass,
            onToggle = { onChange(config.copy(fasttrackBypass = it)) }
        )
        WizardSwitchRow(
            label = "Créer un compte API dédié (Mikhmon)",
            description = "Évite de partager le compte admin principal",
            checked = config.createMikhmonApiUser,
            onToggle = { onChange(config.copy(createMikhmonApiUser = it)) }
        )
        if (config.createMikhmonApiUser) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = config.mikhmonApiUser,
                    onValueChange = { onChange(config.copy(mikhmonApiUser = it)) },
                    label = { Text("User API", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = config.mikhmonApiPass,
                    onValueChange = { onChange(config.copy(mikhmonApiPass = it)) },
                    label = { Text("Mot de passe API", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = config.newAdminPass,
            onValueChange = { onChange(config.copy(newAdminPass = it)) },
            label = { Text("Nouveau mot de passe admin (laisser vide = inchangé)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            visualTransformation = PasswordVisualTransformation(),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        WizardCheckRow("Activer aussi un serveur PPPoE", config.enablePppoe) { onChange(config.copy(enablePppoe = it)) }
        WizardCheckRow("Nettoyer l'ancienne config Hotspot/DHCP (PRUDENCE)", config.wipeExisting) { onChange(config.copy(wipeExisting = it)) }
    }
}

@Composable
fun WizardPortalSection(
    config: WizardConfig,
    onChange: (WizardConfig) -> Unit
) {
    WizardSectionCard(
        title = "7. Portail Captif & Forfaits",
        subtitle = "Personnalise les pages HTML (login, alogin, status) exportées en ZIP"
    ) {
        OutlinedTextField(
            value = config.hotspotName,
            onValueChange = { onChange(config.copy(hotspotName = it)) },
            label = { Text("Nom commercial de la zone Wi-Fi", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = config.slogan,
            onValueChange = { onChange(config.copy(slogan = it)) },
            label = { Text("Slogan", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(
                value = config.ownerName,
                onValueChange = { onChange(config.copy(ownerName = it)) },
                label = { Text("Nom du gérant", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
            OutlinedTextField(
                value = config.ownerPhone,
                onValueChange = { onChange(config.copy(ownerPhone = it)) },
                label = { Text("Téléphone support", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = config.tariffPlans,
            onValueChange = { onChange(config.copy(tariffPlans = it)) },
            label = { Text("Forfaits (un par ligne : Durée = Prix)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
            minLines = 3,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WizardMultiWanQosSection(
    config: WizardConfig,
    onChange: (WizardConfig) -> Unit
) {
    WizardSectionCard(
        title = "8. Multi-WAN Failover / PCC & QoS",
        subtitle = "Combinez Starlink + Fibre/4G avec bascule auto et file anti-saturation"
    ) {
        Text("Mode Multi-WAN :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
        Spacer(modifier = Modifier.height(4.dp))
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            MultiWanMode.entries.forEach { mode ->
                val selected = config.multiWanMode == mode
                Surface(
                    color = if (selected) AfroGreenContainer else Color(0xFFF6F9F7),
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, if (selected) AfroGreenPrimary else AfroOutline),
                    modifier = Modifier.fillMaxWidth().clickable { onChange(config.copy(multiWanMode = mode)) }
                ) {
                    Column(modifier = Modifier.padding(10.dp)) {
                        Text(mode.label, fontSize = 13.sp, fontWeight = FontWeight.Bold, color = if (selected) AfroGreenPrimary else AfroTextInk)
                        Text(mode.description, fontSize = 11.sp, color = AfroTextMuted)
                    }
                }
            }
        }

        if (config.multiWanMode != MultiWanMode.DISABLED) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = config.wan2Port,
                onValueChange = { onChange(config.copy(wan2Port = it)) },
                label = { Text("Port WAN2 secondaire (ex: ether2)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = config.wan1Gateway,
                    onValueChange = { onChange(config.copy(wan1Gateway = it)) },
                    label = { Text("Passerelle WAN1", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = config.wan2Gateway,
                    onValueChange = { onChange(config.copy(wan2Gateway = it)) },
                    label = { Text("Passerelle WAN2", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = config.wan1CheckHost,
                    onValueChange = { onChange(config.copy(wan1CheckHost = it)) },
                    label = { Text("Sonde WAN1", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = config.wan2CheckHost,
                    onValueChange = { onChange(config.copy(wan2CheckHost = it)) },
                    label = { Text("Sonde WAN2", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = AfroOutline)
        Spacer(modifier = Modifier.height(10.dp))

        Text("QoS Globale (Anti-saturation) :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
        Spacer(modifier = Modifier.height(4.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            QosMode.entries.forEach { q ->
                FilterChip(
                    selected = config.qosMode == q,
                    onClick = { onChange(config.copy(qosMode = q)) },
                    label = { Text(q.label, fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(selectedContainerColor = AfroGreenContainer, selectedLabelColor = AfroGreenPrimary)
                )
            }
        }
        if (config.qosMode != QosMode.NONE) {
            Spacer(modifier = Modifier.height(6.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = config.qosDownloadLimit,
                    onValueChange = { onChange(config.copy(qosDownloadLimit = it)) },
                    label = { Text("Download Max (ex: 100M)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = config.qosUploadLimit,
                    onValueChange = { onChange(config.copy(qosUploadLimit = it)) },
                    label = { Text("Upload Max (ex: 50M)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }
        }
    }
}

