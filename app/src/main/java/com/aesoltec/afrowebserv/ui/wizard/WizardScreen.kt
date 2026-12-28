package com.aesoltec.afrowebserv.ui.wizard

import android.content.Context
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.network.DiscoveredRouter
import com.aesoltec.afrowebserv.data.network.MndpDiscovery
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import com.aesoltec.afrowebserv.data.routeros.RouterOsWizardEngine
import com.aesoltec.afrowebserv.data.routeros.WizardConfig
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WizardScreen(
    onNavigateBack: () -> Unit,
    onExportPortalZip: (ByteArray) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("wizard_prefs", Context.MODE_PRIVATE) }
    var config by remember {
        mutableStateOf(
            WizardConfig(
                ip = prefs.getString("ip", "192.168.88.1") ?: "192.168.88.1",
                user = prefs.getString("user", "admin") ?: "admin",
                routerName = prefs.getString("routerName", "AFRO-ZONE") ?: "AFRO-ZONE",
                wanPort = prefs.getString("wanPort", "ether1") ?: "ether1",
                bridgeName = prefs.getString("bridgeName", "bridge1") ?: "bridge1",
                routerIpWithMask = prefs.getString("routerIpWithMask", "10.10.10.1/24") ?: "10.10.10.1/24",
                hotspotDns = prefs.getString("hotspotDns", "wifi.zone") ?: "wifi.zone",
                hotspotName = prefs.getString("hotspotName", "AES WIFI ZONE") ?: "AES WIFI ZONE",
                slogan = prefs.getString("slogan", "Internet rapide, simple et abordable") ?: "Internet rapide, simple et abordable",
                ownerName = prefs.getString("ownerName", "") ?: "",
                ownerPhone = prefs.getString("ownerPhone", "") ?: "",
                tariffPlans = prefs.getString("tariffPlans", "1 heure = 100 F\n24 heures = 200 F\n7 jours = 1000 F")
                    ?: "1 heure = 100 F\n24 heures = 200 F\n7 jours = 1000 F"
            )
        )
    }

    // Persist non-secret fields cleanly
    LaunchedEffect(
        config.ip, config.user, config.routerName, config.wanPort, config.bridgeName,
        config.routerIpWithMask, config.hotspotDns, config.hotspotName, config.slogan,
        config.ownerName, config.ownerPhone, config.tariffPlans
    ) {
        prefs.edit()
            .putString("ip", config.ip)
            .putString("user", config.user)
            .putString("routerName", config.routerName)
            .putString("wanPort", config.wanPort)
            .putString("bridgeName", config.bridgeName)
            .putString("routerIpWithMask", config.routerIpWithMask)
            .putString("hotspotDns", config.hotspotDns)
            .putString("hotspotName", config.hotspotName)
            .putString("slogan", config.slogan)
            .putString("ownerName", config.ownerName)
            .putString("ownerPhone", config.ownerPhone)
            .putString("tariffPlans", config.tariffPlans)
            .apply()
    }

    val scope = rememberCoroutineScope()
    val clipboardManager: ClipboardManager = LocalClipboardManager.current

    var isDiscoveringMndp by remember { mutableStateOf(false) }
    var discoveredRouters by remember { mutableStateOf<List<DiscoveredRouter>>(emptyList()) }
    var showMndpDialog by remember { mutableStateOf(false) }

    var isDiagnosing by remember { mutableStateOf(false) }
    var diagSuccess by remember { mutableStateOf<Boolean?>(null) }
    var diagMessage by remember { mutableStateOf<String?>(null) }
    var availableInterfaces by remember {
        mutableStateOf(listOf("ether1", "ether2", "ether3", "ether4", "ether5", "wlan1"))
    }

    var isApplying by remember { mutableStateOf(false) }
    var applyStatusMsg by remember { mutableStateOf<String?>(null) }
    var generatedScriptText by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "Assistant MikroTik",
                        style = MaterialTheme.typography.titleLarge,
                        color = Color.White
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_wizard_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("wizard_screen")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .verticalScroll(rememberScrollState())
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            // Section 1: Connexion & Diagnostic
            WizardSectionCard(title = "1. Connexion & Diagnostic API") {
                OutlinedTextField(
                    value = config.ip,
                    onValueChange = { config = config.copy(ip = it) },
                    label = { Text("Adresse IP du routeur") },
                    textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 14.sp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_wizard_ip")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = config.user,
                        onValueChange = { config = config.copy(user = it) },
                        label = { Text("Utilisateur") },
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("input_wizard_user")
                    )
                    OutlinedTextField(
                        value = config.pass,
                        onValueChange = { config = config.copy(pass = it) },
                        label = { Text("Mot de passe") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.weight(1f).testTag("input_wizard_pass")
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            isDiscoveringMndp = true
                            scope.launch {
                                val bcasts = NetsUtil.getLocalNetworks().map { it.broadcast } + listOf("255.255.255.255")
                                discoveredRouters = MndpDiscovery.discover(bcasts)
                                isDiscoveringMndp = false
                                showMndpDialog = true
                            }
                        },
                        modifier = Modifier.weight(1f).height(48.dp).testTag("btn_wizard_mndp"),
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        if (isDiscoveringMndp) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("MNDP", maxLines = 1)
                        }
                    }

                    OutlinedButton(
                        onClick = {
                            isDiagnosing = true
                            diagMessage = null
                            scope.launch {
                                val client = RouterOsApiClient(config.ip.trim())
                                val ok = client.connectAndLogin(config.user.trim(), config.pass)
                                if (ok) {
                                    val res = client.getSystemResource()
                                    val ifaces = client.getInterfaces()
                                    if (ifaces.isNotEmpty()) {
                                        availableInterfaces = ifaces.distinct()
                                        val suggestedLan = ifaces.filter { it != config.wanPort && !it.startsWith("bridge") }
                                        if (suggestedLan.isNotEmpty()) {
                                            config = config.copy(lanPorts = suggestedLan)
                                        }
                                    }
                                    diagSuccess = true
                                    diagMessage = "✓ ${res.identity} (${res.boardName} · ROS ${res.version}) · ${ifaces.size} interfaces détectées"
                                } else {
                                    diagSuccess = false
                                    diagMessage = "Impossible d'ouvrir l'API sur ${config.ip.trim()}:8728. Vérifiez le mot de passe ou activez /ip service api."
                                }
                                client.close()
                                isDiagnosing = false
                            }
                        },
                        enabled = !isDiagnosing,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f).height(48.dp).testTag("btn_wizard_diagnose")
                    ) {
                        if (isDiagnosing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        } else {
                            Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Tester API", maxLines = 1)
                        }
                    }
                }

                if (diagMessage != null) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Surface(
                        color = if (diagSuccess == true) AfroSuccessContainer else AfroErrorContainer,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = diagMessage ?: "",
                            style = MaterialTheme.typography.labelMedium,
                            color = AfroTextInk,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            }

            // Section 2: Réseau & Interfaces
            WizardSectionCard(title = "2. Réseau, Pont LAN & Wi-Fi") {
                OutlinedTextField(
                    value = config.routerName,
                    onValueChange = { config = config.copy(routerName = it) },
                    label = { Text("Nom du routeur (Identity)") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_wizard_router_name")
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = config.wanPort,
                        onValueChange = { config = config.copy(wanPort = it) },
                        label = { Text("Port WAN (Internet)") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = config.bridgeName,
                        onValueChange = { config = config.copy(bridgeName = it) },
                        label = { Text("Nom du pont LAN") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(10.dp))
                Text(
                    "Ports inclus dans le pont LAN :",
                    style = MaterialTheme.typography.labelMedium,
                    color = AfroTextMuted
                )
                Spacer(modifier = Modifier.height(6.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availableInterfaces.filter { it != config.wanPort }.forEach { iface ->
                        val selected = config.lanPorts.contains(iface)
                        FilterChip(
                            selected = selected,
                            onClick = {
                                val next = if (selected) config.lanPorts - iface else config.lanPorts + iface
                                config = config.copy(lanPorts = next)
                            },
                            label = { Text(iface, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AfroGreenContainer,
                                selectedLabelColor = AfroGreenPrimary
                            )
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = config.routerIpWithMask,
                    onValueChange = { config = config.copy(routerIpWithMask = it) },
                    label = { Text("Adresse IP locale / Masque") },
                    textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 14.sp),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                WizardCheckboxRow(
                    text = "Activer le Wi-Fi intégré du routeur",
                    checked = config.enableWifi,
                    onCheckedChange = { config = config.copy(enableWifi = it) }
                )
                if (config.enableWifi) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = config.wifiSsid,
                        onValueChange = { config = config.copy(wifiSsid = it) },
                        label = { Text("Nom du réseau Wi-Fi (SSID)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = config.wifiKey,
                        onValueChange = { config = config.copy(wifiKey = it) },
                        label = { Text("Clé WPA2 (laisser vide pour réseau ouvert Hotspot)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            // Section 3: Serveur Hotspot
            WizardSectionCard(title = "3. Serveur Hotspot") {
                WizardCheckboxRow(
                    text = "Créer le serveur Hotspot sur le pont local",
                    checked = config.enableHotspot,
                    onCheckedChange = { config = config.copy(enableHotspot = it) }
                )
                if (config.enableHotspot) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = config.hotspotDns,
                        onValueChange = { config = config.copy(hotspotDns = it) },
                        label = { Text("Nom DNS du portail captif") },
                        placeholder = { Text("wifi.zone") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = config.rateLimit,
                            onValueChange = { config = config.copy(rateLimit = it) },
                            label = { Text("Débit (ex. 2M/5M)") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = config.sharedUsers,
                            onValueChange = { config = config.copy(sharedUsers = it) },
                            label = { Text("Appareils / ticket") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Spacer(modifier = Modifier.height(8.dp))
                    WizardCheckboxRow("Authentification HTTP CHAP", config.httpChap) { config = config.copy(httpChap = it) }
                    WizardCheckboxRow("Authentification HTTP PAP (QR codes)", config.httpPap) { config = config.copy(httpPap = it) }
                    WizardCheckboxRow("Cookies de session", config.cookie) { config = config.copy(cookie = it) }
                    WizardCheckboxRow("Anti-partage de connexion (TTL=1)", config.blockSharingTtl) { config = config.copy(blockSharingTtl = it) }
                    WizardCheckboxRow("Pare-feu de protection avancé", config.secureFirewall) { config = config.copy(secureFirewall = it) }
                }
            }

            // Section 4: Portail Captif
            WizardSectionCard(title = "4. Pages de Connexion (Portail)") {
                OutlinedTextField(
                    value = config.hotspotName,
                    onValueChange = { config = config.copy(hotspotName = it) },
                    label = { Text("Nom affiché sur le portail") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = config.slogan,
                    onValueChange = { config = config.copy(slogan = it) },
                    label = { Text("Slogan") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(modifier = Modifier.height(8.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = config.ownerName,
                        onValueChange = { config = config.copy(ownerName = it) },
                        label = { Text("Nom du gérant") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = config.ownerPhone,
                        onValueChange = { config = config.copy(ownerPhone = it) },
                        label = { Text("Téléphone") },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = config.tariffPlans,
                    onValueChange = { config = config.copy(tariffPlans = it) },
                    label = { Text("Forfaits (durée = prix)") },
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }

            // Section 5: PPPoE & RADIUS
            WizardSectionCard(title = "5. PPPoE & Services Avancés") {
                WizardCheckboxRow("Créer un serveur PPPoE", config.enablePppoe) { config = config.copy(enablePppoe = it) }
                if (config.enablePppoe) {
                    Spacer(modifier = Modifier.height(8.dp))
                    OutlinedTextField(
                        value = config.pppoeService,
                        onValueChange = { config = config.copy(pppoeService = it) },
                        label = { Text("Nom du service PPPoE") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
                WizardCheckboxRow("Authentification RADIUS externe", config.enableRadius) { config = config.copy(enableRadius = it) }
                if (config.enableRadius) {
                    Spacer(modifier = Modifier.height(8.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = config.radiusIp,
                            onValueChange = { config = config.copy(radiusIp = it) },
                            label = { Text("IP RADIUS") },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = config.radiusSecret,
                            onValueChange = { config = config.copy(radiusSecret = it) },
                            label = { Text("Secret") },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            }

            // Section 6: Appliquer & Exporter
            WizardSectionCard(title = "6. Appliquer et Exporter") {
                WizardCheckboxRow(
                    text = "Effacer la config Hotspot existante (.rsc Wipe)",
                    checked = config.wipeExisting,
                    onCheckedChange = { config = config.copy(wipeExisting = it) }
                )
                Spacer(modifier = Modifier.height(12.dp))

                Button(
                    onClick = { generatedScriptText = RouterOsWizardEngine.generateScript(config) },
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_view_script"),
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Voir le script RouterOS (.rsc)")
                }

                Spacer(modifier = Modifier.height(8.dp))

                OutlinedButton(
                    onClick = { onExportPortalZip(RouterOsWizardEngine.generateHotspotPortalZip(config)) },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_export_portal_zip")
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Exporter les pages captif (ZIP)")
                }

                Spacer(modifier = Modifier.height(8.dp))

                Button(
                    onClick = {
                        isApplying = true
                        scope.launch {
                            val client = RouterOsApiClient(config.ip.trim())
                            val ok = client.connectAndLogin(config.user.trim(), config.pass)
                            if (ok) {
                                val log = mutableListOf<String>()
                                val (idOk, idMsg) = client.executeRawSentence(
                                    listOf("/system/identity/set", "=name=${config.routerName}")
                                )
                                log.add("Identité (${config.routerName}) : ${if (idOk) "OK" else idMsg}")

                                val (dnsOk, dnsMsg) = client.executeRawSentence(
                                    listOf("/ip/dns/set", "=allow-remote-requests=yes", "=servers=8.8.8.8,1.1.1.1")
                                )
                                log.add("DNS : ${if (dnsOk) "OK" else dnsMsg}")

                                val (natOk, natMsg) = client.executeRawSentence(
                                    listOf(
                                        "/ip/firewall/nat/add",
                                        "=chain=srcnat",
                                        "=out-interface=${config.wanPort}",
                                        "=action=masquerade",
                                        "=comment=AfroWebServ NAT"
                                    )
                                )
                                log.add("NAT Masquerade (${config.wanPort}) : ${if (natOk) "OK" else natMsg}")

                                applyStatusMsg = "Connexion API établie sur ${config.ip} :\n\n" +
                                    log.joinToString("\n• ", prefix = "• ") +
                                    "\n\nPour appliquer la création complète du pont, du DHCP et du Hotspot d'un coup, copiez le script .rsc dans le terminal WebFig/WinBox."
                            } else {
                                applyStatusMsg = "Échec de connexion API à ${config.ip}:8728. Vérifiez le Wi-Fi et l'activation du service API."
                            }
                            client.close()
                            isApplying = false
                        }
                    },
                    enabled = !isApplying,
                    modifier = Modifier.fillMaxWidth().height(48.dp).testTag("btn_apply_to_router"),
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGoldDark),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    if (isApplying) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Envoi via API…")
                    } else {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Appliquer paramètres de base (API)")
                    }
                }
            }
        }
    }

    if (showMndpDialog) {
        AlertDialog(
            onDismissRequest = { showMndpDialog = false },
            title = { Text("Routeurs découverts (MNDP)") },
            text = {
                if (discoveredRouters.isEmpty()) {
                    Text("Aucun routeur MikroTik détecté. Vérifiez que votre Wi-Fi est relié au routeur.")
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        for (r in discoveredRouters) {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = AfroBackground),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        config = config.copy(ip = r.ip, mac = r.mac, routerName = r.identity)
                                        showMndpDialog = false
                                    }
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(r.identity, fontWeight = FontWeight.Bold, color = AfroGreenPrimary)
                                    Text("IP : ${r.ip} · MAC : ${r.mac}", fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp)
                                    if (r.boardName.isNotEmpty()) {
                                        Text("${r.boardName} (ROS ${r.version})", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showMndpDialog = false }) { Text("Fermer") }
            }
        )
    }

    if (generatedScriptText != null) {
        AlertDialog(
            onDismissRequest = { generatedScriptText = null },
            title = { Text("Script RouterOS (.rsc)") },
            text = {
                Column(
                    modifier = Modifier
                        .height(340.dp)
                        .verticalScroll(rememberScrollState())
                        .background(Color(0xFF1A2420), RoundedCornerShape(10.dp))
                        .padding(12.dp)
                ) {
                    Text(
                        text = generatedScriptText ?: "",
                        color = Color(0xFF76E0AA),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        lineHeight = 16.sp
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        generatedScriptText?.let { clipboardManager.setText(AnnotatedString(it)) }
                    }
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copier")
                }
            },
            dismissButton = {
                TextButton(onClick = { generatedScriptText = null }) { Text("Fermer") }
            }
        )
    }

    if (applyStatusMsg != null) {
        AlertDialog(
            onDismissRequest = { applyStatusMsg = null },
            title = { Text("Résultat API RouterOS") },
            text = { Text(applyStatusMsg ?: "", style = MaterialTheme.typography.bodyMedium) },
            confirmButton = {
                TextButton(onClick = { applyStatusMsg = null }) { Text("OK") }
            }
        )
    }
}

@Composable
fun WizardSectionCard(
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleMedium,
                color = AfroGreenPrimary
            )
            Spacer(modifier = Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
fun WizardCheckboxRow(
    text: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 2.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Checkbox(checked = checked, onCheckedChange = onCheckedChange)
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = text, style = MaterialTheme.typography.bodyMedium, color = AfroTextInk)
    }
}
