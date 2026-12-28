package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.VerifiedUser
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.MainViewModel
import com.example.WizardState
import com.example.network.MikroTikSetupEngine
import com.example.ui.components.AfroTopBar
import com.example.ui.components.ScriptViewerDialog
import com.example.ui.theme.Emerald700
import com.example.ui.theme.Gold700
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RoseStatus

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SetupWizardScreen(
    viewModel: MainViewModel,
    state: WizardState,
    onBack: () -> Unit,
    onOpenScanner: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cfg = state.config
    var showScript by remember { mutableStateOf(false) }
    var showApplyConfirm by remember { mutableStateOf(false) }
    var showModeConfirm by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AfroTopBar(
            title = "Configurer un MikroTik",
            subtitle = "Assistant Hotspot, PPPoE, NTP & VPN",
            onBack = onBack,
        )
        if (state.isBusy) {
            LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
        }
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 1. Connexion & Diagnostic
            item {
                WizardSection("1. Routeur cible & Diagnostic") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cfg.routerHost,
                            onValueChange = { viewModel.updateWizardConfig { c -> c.copy(routerHost = it) } },
                            label = { Text("IP / VPN") },
                            singleLine = true,
                            modifier = Modifier.weight(2f),
                        )
                        OutlinedTextField(
                            value = cfg.routerPort.toString(),
                            onValueChange = { v -> viewModel.updateWizardConfig { c -> c.copy(routerPort = v.filter(Char::isDigit).toIntOrNull() ?: 8728) } },
                            label = { Text("API") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cfg.routerUser,
                            onValueChange = { viewModel.updateWizardConfig { c -> c.copy(routerUser = it) } },
                            label = { Text("Utilisateur") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.routerPassword,
                            onValueChange = { viewModel.updateWizardConfig { c -> c.copy(routerPassword = it) } },
                            label = { Text("Mot de passe") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = onOpenScanner,
                            modifier = Modifier.weight(1f),
                        ) {
                            Icon(Icons.Rounded.TravelExplore, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Découvrir", maxLines = 1)
                        }
                        Button(
                            onClick = { viewModel.diagnoseWizardRouter() },
                            enabled = !state.isBusy,
                            modifier = Modifier.weight(1f).testTag("wizard_diagnose_button"),
                        ) {
                            Icon(Icons.Rounded.Search, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Diagnostiquer", maxLines = 1)
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { viewModel.auditWizardRouter() },
                            enabled = !state.isBusy,
                            modifier = Modifier.weight(1f).testTag("wizard_audit_button"),
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Audit (lecture)", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { showModeConfirm = true },
                            enabled = !state.isBusy,
                            modifier = Modifier.weight(1f).testTag("wizard_device_mode_button"),
                        ) {
                            Icon(Icons.Rounded.Warning, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Mode avancé", maxLines = 1)
                        }
                    }
                    if (state.statusLog.isNotBlank()) {
                        val isErrorLog = state.statusLog.contains("Échec", ignoreCase = true) ||
                            state.statusLog.contains("BLOQUÉ") ||
                            state.statusLog.contains("⚠") ||
                            state.statusLog.contains("refusé", ignoreCase = true)
                        Surface(
                            color = if (isErrorLog) RoseStatus.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
                            border = if (isErrorLog) BorderStroke(1.dp, RoseStatus.copy(alpha = 0.4f)) else null,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                text = state.statusLog,
                                fontFamily = JetBrainsMono,
                                color = if (isErrorLog) RoseStatus else MaterialTheme.colorScheme.onSurface,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(10.dp),
                            )
                        }
                    }
                    state.diagnostic?.let { d ->
                        val blocker = d.deviceModeBlockerMessage(cfg.enableHotspot)
                        Surface(
                            color = if (blocker != null) RoseStatus.copy(alpha = 0.12f) else MaterialTheme.colorScheme.primaryContainer,
                            border = if (blocker != null) BorderStroke(1.dp, RoseStatus) else null,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text("${d.boardName} • RouterOS ${d.version} (${d.architecture})", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "Radios Wi-Fi : ${if (d.wirelessInterfaces.isEmpty()) "Aucune carte détectée (AP externe requis)" else d.wirelessInterfaces.joinToString()}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                Text(
                                    "Planificateur : ${if (d.schedulerAllowed) "autorisé" else "BLOQUÉ"} • Hotspot : ${if (d.hotspotAllowed) "autorisé" else "BLOQUÉ"}",
                                    style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.SemiBold),
                                    color = if (d.schedulerAllowed && d.hotspotAllowed) Emerald700 else RoseStatus,
                                )
                                Text(
                                    "ZeroTier : ${if (d.hasZeroTierPackage) "Paquet installé" else "Paquet absent"} • Mode : ${d.deviceModeSummary}",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                                if (blocker != null) {
                                    Spacer(Modifier.height(4.dp))
                                    Text(
                                        blocker,
                                        style = MaterialTheme.typography.bodySmall.copy(fontWeight = FontWeight.Bold),
                                        color = RoseStatus,
                                    )
                                }
                            }
                        }
                    }
                }
            }

            // 2. Identité, Bridge, Ports & Adressage
            item {
                WizardSection("2. Réseau, Bridge & Ports") {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cfg.hostname,
                            onValueChange = { viewModel.updateWizardConfig { c -> c.copy(hostname = it) } },
                            label = { Text("Nom du routeur") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.bridgeName,
                            onValueChange = { viewModel.updateWizardConfig { c -> c.copy(bridgeName = it) } },
                            label = { Text("Bridge") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cfg.wanInterface,
                            onValueChange = { viewModel.updateWizardConfig { c -> c.copy(wanInterface = it) } },
                            label = { Text("Port WAN") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.gatewayIp,
                            onValueChange = { viewModel.updateWizardConfig { c -> c.copy(gatewayIp = it, dnsPrimary = it) } },
                            label = { Text("IP Passerelle") },
                            singleLine = true,
                            modifier = Modifier.weight(1.4f),
                        )
                        OutlinedTextField(
                            value = "/${cfg.subnetMaskBits}",
                            onValueChange = { v -> viewModel.updateWizardConfig { c -> c.copy(subnetMaskBits = v.filter(Char::isDigit).toIntOrNull()?.coerceIn(8, 30) ?: 24) } },
                            label = { Text("Masque") },
                            singleLine = true,
                            modifier = Modifier.weight(0.8f),
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = cfg.dnsPrimary,
                            onValueChange = { viewModel.updateWizardConfig { c -> c.copy(dnsPrimary = it) } },
                            label = { Text("DNS 1 (routeur)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedTextField(
                            value = cfg.dnsSecondary,
                            onValueChange = { viewModel.updateWizardConfig { c -> c.copy(dnsSecondary = it) } },
                            label = { Text("DNS 2") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                    }
                    Text("Ports LAN à intégrer au bridge :", style = MaterialTheme.typography.labelMedium)
                    val availableEth = state.diagnostic?.interfaces?.filter { it.type == "ether" }?.map { it.name }
                        ?.ifEmpty { listOf("ether1", "ether2", "ether3", "ether4", "ether5") }
                        ?: listOf("ether1", "ether2", "ether3", "ether4", "ether5")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        availableEth.filter { it != cfg.wanInterface }.forEach { port ->
                            val selected = cfg.lanPorts.contains(port)
                            FilterChip(
                                selected = selected,
                                onClick = {
                                    viewModel.updateWizardConfig { c ->
                                        val next = if (selected) c.lanPorts - port else c.lanPorts + port
                                        c.copy(lanPorts = next)
                                    }
                                },
                                label = { Text(port) },
                            )
                        }
                    }
                    OutlinedTextField(
                        value = cfg.wifiSsid,
                        onValueChange = { viewModel.updateWizardConfig { c -> c.copy(wifiSsid = it) } },
                        label = { Text("SSID Wi-Fi (2.4 & 5 GHz)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = cfg.wifiWpa2Password,
                        onValueChange = { viewModel.updateWizardConfig { c -> c.copy(wifiWpa2Password = it) } },
                        label = { Text("Clé WPA2 (laisser vide = Wi-Fi ouvert pour tickets)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
            }

            // 3. Horloge & NTP
            item {
                WizardSection("3. Horloge & NTP (Expiration des tickets)") {
                    OutlinedTextField(
                        value = cfg.timezone,
                        onValueChange = { viewModel.updateWizardConfig { c -> c.copy(timezone = it) } },
                        label = { Text("Fuseau horaire manuel") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    ToggleRow("Activer NTP Client & Serveur", cfg.enableNtpClientAndServer) {
                        viewModel.updateWizardConfig { c -> c.copy(enableNtpClientAndServer = it) }
                    }
                }
            }

            // 4. Hotspot
            item {
                WizardSection("4. Serveur Hotspot") {
                    ToggleRow("Activer le serveur Hotspot", cfg.enableHotspot) {
                        viewModel.updateWizardConfig { c -> c.copy(enableHotspot = it) }
                    }
                    if (cfg.enableHotspot) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = cfg.hotspotDnsName,
                                onValueChange = { viewModel.updateWizardConfig { c -> c.copy(hotspotDnsName = it) } },
                                label = { Text("Nom DNS portail") },
                                singleLine = true,
                                modifier = Modifier.weight(2f),
                            )
                            OutlinedTextField(
                                value = cfg.addressesPerMac.toString(),
                                onValueChange = { v -> viewModel.updateWizardConfig { c -> c.copy(addressesPerMac = v.filter(Char::isDigit).toIntOrNull()?.coerceIn(1, 10) ?: 2) } },
                                label = { Text("Addr/MAC") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = cfg.firstHotspotUser,
                                onValueChange = { viewModel.updateWizardConfig { c -> c.copy(firstHotspotUser = it) } },
                                label = { Text("1er utilisateur") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = cfg.firstHotspotPassword,
                                onValueChange = { viewModel.updateWizardConfig { c -> c.copy(firstHotspotPassword = it) } },
                                label = { Text("Mot de passe") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        Text("Méthodes de connexion :", style = MaterialTheme.typography.labelMedium)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(cfg.loginByHttpPap, { viewModel.updateWizardConfig { c -> c.copy(loginByHttpPap = !c.loginByHttpPap) } }, { Text("HTTP PAP") })
                            FilterChip(cfg.loginByHttpChap, { viewModel.updateWizardConfig { c -> c.copy(loginByHttpChap = !c.loginByHttpChap) } }, { Text("HTTP CHAP") })
                            FilterChip(cfg.loginByCookie, { viewModel.updateWizardConfig { c -> c.copy(loginByCookie = !c.loginByCookie) } }, { Text("Cookie") })
                            FilterChip(cfg.loginByMac, { viewModel.updateWizardConfig { c -> c.copy(loginByMac = !c.loginByMac) } }, { Text("MAC") })
                            FilterChip(cfg.loginByMacCookie, { viewModel.updateWizardConfig { c -> c.copy(loginByMacCookie = !c.loginByMacCookie) } }, { Text("MAC Cookie") })
                            FilterChip(cfg.loginByHttps, { viewModel.updateWizardConfig { c -> c.copy(loginByHttps = !c.loginByHttps) } }, { Text("HTTPS") })
                        }
                        ToggleRow("Anti-partage de connexion (Mangle TTL=1)", cfg.enableAntiShareTtl) {
                            viewModel.updateWizardConfig { c -> c.copy(enableAntiShareTtl = it) }
                        }
                        OutlinedTextField(
                            value = cfg.walledGardenHosts,
                            onValueChange = { viewModel.updateWizardConfig { c -> c.copy(walledGardenHosts = it) } },
                            label = { Text("Walled Garden (domaines séparés par virgule)") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }
                }
            }

            // 5. PPPoE & VPN
            item {
                WizardSection("5. PPPoE, RADIUS, ZeroTier & L2TP") {
                    ToggleRow("Activer le serveur PPPoE", cfg.enablePppoe) {
                        viewModel.updateWizardConfig { c -> c.copy(enablePppoe = it) }
                    }
                    if (cfg.enablePppoe) {
                        OutlinedTextField(
                            value = cfg.pppoeServiceName,
                            onValueChange = { viewModel.updateWizardConfig { c -> c.copy(pppoeServiceName = it) } },
                            label = { Text("Nom du service PPPoE") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = cfg.pppoeGateway,
                                onValueChange = { viewModel.updateWizardConfig { c -> c.copy(pppoeGateway = it) } },
                                label = { Text("Passerelle PPP") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            OutlinedTextField(
                                value = cfg.pppoeRateLimit,
                                onValueChange = { viewModel.updateWizardConfig { c -> c.copy(pppoeRateLimit = it) } },
                                label = { Text("Débit") },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                        }
                        ToggleRow("Installer tâche expiration auto PPP (1h)", cfg.enablePppAutoExpireScheduler) {
                            viewModel.updateWizardConfig { c -> c.copy(enablePppAutoExpireScheduler = it) }
                        }
                    }
                    ToggleRow("Activer RADIUS", cfg.enableRadius) {
                        viewModel.updateWizardConfig { c -> c.copy(enableRadius = it) }
                    }
                    if (cfg.enableRadius) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(cfg.radiusAddress, { v -> viewModel.updateWizardConfig { c -> c.copy(radiusAddress = v) } }, label = { Text("IP RADIUS") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(cfg.radiusSecret, { v -> viewModel.updateWizardConfig { c -> c.copy(radiusSecret = v) } }, label = { Text("Secret") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                    ToggleRow("Activer ZeroTier (paquet requis)", cfg.enableZeroTier) {
                        viewModel.updateWizardConfig { c -> c.copy(enableZeroTier = it) }
                    }
                    if (cfg.enableZeroTier) {
                        OutlinedTextField(cfg.zeroTierNetworkId, { v -> viewModel.updateWizardConfig { c -> c.copy(zeroTierNetworkId = v) } }, label = { Text("Network ID ZeroTier") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                    }
                    ToggleRow("Activer client VPN L2TP", cfg.enableL2tp) {
                        viewModel.updateWizardConfig { c -> c.copy(enableL2tp = it) }
                    }
                    if (cfg.enableL2tp) {
                        OutlinedTextField(cfg.l2tpServerHost, { v -> viewModel.updateWizardConfig { c -> c.copy(l2tpServerHost = v) } }, label = { Text("Serveur L2TP") }, singleLine = true, modifier = Modifier.fillMaxWidth())
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(cfg.l2tpUser, { v -> viewModel.updateWizardConfig { c -> c.copy(l2tpUser = v) } }, label = { Text("Utilisateur") }, singleLine = true, modifier = Modifier.weight(1f))
                            OutlinedTextField(cfg.l2tpPassword, { v -> viewModel.updateWizardConfig { c -> c.copy(l2tpPassword = v) } }, label = { Text("Mot de passe") }, singleLine = true, modifier = Modifier.weight(1f))
                        }
                    }
                }
            }

            // 6. Sécurité & Actions
            item {
                WizardSection("6. Sécurité & Exécution") {
                    ToggleRow("Créer une sauvegarde avant-afro", cfg.createBackupFirst) {
                        viewModel.updateWizardConfig { c -> c.copy(createBackupFirst = it) }
                    }
                    ToggleRow("Bloquer WinBox/API/SSH depuis le WAN", cfg.hardenServices) {
                        viewModel.updateWizardConfig { c -> c.copy(hardenServices = it) }
                    }
                    ToggleRow("Redémarrage quotidien à 04h00", cfg.enableDailyReboot) {
                        viewModel.updateWizardConfig { c -> c.copy(enableDailyReboot = it) }
                    }
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(
                            checked = cfg.wipeExistingConfig,
                            onCheckedChange = { v -> viewModel.updateWizardConfig { c -> c.copy(wipeExistingConfig = v) } },
                        )
                        Text(
                            "Effacer la configuration existante (décoché par sécurité)",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (cfg.wipeExistingConfig) RoseStatus else MaterialTheme.colorScheme.onSurface,
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { showScript = true },
                            modifier = Modifier.weight(1f).testTag("wizard_view_script_button"),
                        ) {
                            Icon(Icons.Rounded.Code, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Voir le script", maxLines = 1)
                        }
                        OutlinedButton(
                            onClick = { viewModel.verifyWizardRouter() },
                            enabled = !state.isBusy,
                            modifier = Modifier.weight(1f).testTag("wizard_verify_button"),
                        ) {
                            Icon(Icons.Rounded.VerifiedUser, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(4.dp))
                            Text("Vérifier", maxLines = 1)
                        }
                    }
                    Button(
                        onClick = { showApplyConfirm = true },
                        enabled = !state.isBusy,
                        colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.primary),
                        modifier = Modifier.fillMaxWidth().testTag("wizard_apply_button"),
                    ) {
                        Icon(Icons.Rounded.PlayArrow, null)
                        Spacer(Modifier.width(6.dp))
                        Text("Appliquer via API MikroTik")
                    }
                }
            }

            if (state.verifyChecks.isNotEmpty()) {
                item {
                    WizardSection("Résultat de vérification") {
                        state.verifyChecks.forEach { chk ->
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    imageVector = when {
                                        chk.ok -> Icons.Rounded.CheckCircle
                                        chk.isWarning -> Icons.Rounded.Warning
                                        else -> Icons.Rounded.Error
                                    },
                                    contentDescription = null,
                                    tint = when {
                                        chk.ok -> Emerald700
                                        chk.isWarning -> Gold700
                                        else -> RoseStatus
                                    },
                                    modifier = Modifier.size(20.dp),
                                )
                                Column {
                                    Text(chk.label, style = MaterialTheme.typography.labelLarge)
                                    Text(chk.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            item { Spacer(Modifier.height(18.dp)) }
        }
    }

    if (showScript) {
        val isRos7 = state.diagnostic?.version?.startsWith("7") ?: true
        val script = MikroTikSetupEngine.generateScript(cfg, isRos7)
        ScriptViewerDialog(
            title = "Script RouterOS (.rsc)",
            scriptText = script,
            onDismiss = { showScript = false },
            onCopied = { viewModel.notify(it) },
        )
    }

    if (showApplyConfirm) {
        AlertDialog(
            onDismissRequest = { showApplyConfirm = false },
            title = { Text("Appliquer au routeur ${cfg.routerHost} ?") },
            text = {
                Text(
                    "Vérifiez d’abord le diagnostic : Planificateur et Hotspot doivent être autorisés. " +
                        "Si RouterOS les bloque, activez le mode avancé puis confirmez-le physiquement dans les 5 minutes.\n\n" +
                        "Une sauvegarde préalable (avant-afro.backup) sera vérifiée avant toute modification."
                )
            },
            dismissButton = { TextButton(onClick = { showApplyConfirm = false }) { Text("Annuler") } },
            confirmButton = {
                Button(onClick = {
                    showApplyConfirm = false
                    viewModel.applyWizardViaScheduler()
                }) { Text("Continuer") }
            },
        )
    }

    if (showModeConfirm) {
        AlertDialog(
            onDismissRequest = { showModeConfirm = false },
            title = { Text("Activer le mode avancé RouterOS ?") },
            text = {
                Text(
                    "La commande /system/device-mode/update (advanced / enterprise) sera envoyée au routeur.\n\n" +
                        "Dans les 5 minutes suivantes, DÉBRANCHEZ l’alimentation puis rebranchez (ou appuyez brièvement sur Mode/Reset). " +
                        "Un simple redémarrage logiciel annule la demande."
                )
            },
            dismissButton = { TextButton(onClick = { showModeConfirm = false }) { Text("Annuler") } },
            confirmButton = {
                Button(onClick = {
                    showModeConfirm = false
                    viewModel.enableAdvancedDeviceMode()
                }) { Text("Envoyer la demande") }
            },
        )
    }
}

@Composable
private fun WizardSection(title: String, content: @Composable () -> Unit) {
    Surface(
        shape = RoundedCornerShape(18.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.primary)
            content()
        }
    }
}

@Composable
private fun ToggleRow(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}
