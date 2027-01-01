package com.aesoltec.afrowebserv.ui.wizard

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.network.DiscoveredRouter
import com.aesoltec.afrowebserv.data.network.MndpDiscovery
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.routeros.FtpPortalUploader
import com.aesoltec.afrowebserv.data.routeros.MultiWanMode
import com.aesoltec.afrowebserv.data.routeros.QosMode
import com.aesoltec.afrowebserv.data.routeros.RouterCapabilities
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import com.aesoltec.afrowebserv.data.routeros.RouterOsWizardEngine
import com.aesoltec.afrowebserv.data.routeros.WizardApplyLog
import com.aesoltec.afrowebserv.data.routeros.WizardConfig
import com.aesoltec.afrowebserv.data.routeros.WizardStepStatus
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WizardScreen(
    initialIp: String = "",
    initialName: String = "",
    onNavigateBack: () -> Unit,
    onExportPortalZip: (ByteArray) -> Unit,
    onExportScriptRsc: (String) -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences("wizard_prefs", Context.MODE_PRIVATE) }
    val savedSites = remember { MikhmonRepository(context).getSites() }

    var config by remember {
        val defaultIp = initialIp.ifBlank {
            prefs.getString("ip", "").orEmpty().ifBlank {
                com.aesoltec.afrowebserv.data.network.NetsUtil.getSuggestedRouterIp().orEmpty()
            }
        }
        val defaultName = initialName.ifBlank { prefs.getString("routerName", "AFRO-ZONE") ?: "AFRO-ZONE" }
        val defaultLan = prefs.getString("routerIpWithMask", "10.10.10.1/24") ?: "10.10.10.1/24"
        val (pStart, pEnd) = RouterOsWizardEngine.suggestPoolForCidr(defaultLan)
        mutableStateOf(
            WizardConfig(
                ip = defaultIp,
                user = prefs.getString("user", "admin") ?: "admin",
                routerName = defaultName,
                wanPort = prefs.getString("wanPort", "ether1") ?: "ether1",
                bridgeName = prefs.getString("bridgeName", "bridge1") ?: "bridge1",
                routerIpWithMask = defaultLan,
                dhcpPoolStart = pStart,
                dhcpPoolEnd = pEnd,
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

    // 0 = Sélection & Connexion Routeur, 1 = Configuration Expert, 2 = Déploiement & Export
    var currentStep by remember { mutableIntStateOf(0) }
    val scrollState = rememberScrollState()

    // Scroll back to top smoothly when changing step
    LaunchedEffect(currentStep) {
        scrollState.scrollTo(0)
    }

    // Handle Android back button across steps
    BackHandler(enabled = currentStep > 0) {
        currentStep -= 1
    }

    // Persist non-secret fields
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
    var mndpStatusText by remember { mutableStateOf<String?>(null) }
    var discoveredRouters by remember { mutableStateOf<List<DiscoveredRouter>>(emptyList()) }

    var isInspecting by remember { mutableStateOf(false) }
    var capabilities by remember { mutableStateOf<RouterCapabilities?>(null) }
    var inspectError by remember { mutableStateOf<String?>(null) }
    var availableInterfaces by remember {
        mutableStateOf(listOf("ether1", "ether2", "ether3", "ether4", "ether5"))
    }

    var isApplying by remember { mutableStateOf(false) }
    var applyFinishedSuccess by remember { mutableStateOf<Boolean?>(null) }
    val applyLogs = remember { mutableStateListOf<WizardApplyLog>() }
    var generatedScriptText by remember { mutableStateOf<String?>(null) }
    var isUploadingFtp by remember { mutableStateOf(false) }
    var ftpStatusMsg by remember { mutableStateOf<String?>(null) }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Assistant MikroTik Pro",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            when (currentStep) {
                                0 -> "Étape 1/3 · Sélection & Connexion"
                                1 -> "Étape 2/3 · Configuration Réseau"
                                else -> "Étape 3/3 · Déploiement & Export"
                            },
                            style = MaterialTheme.typography.labelMedium,
                            color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = {
                            if (currentStep > 0) currentStep -= 1 else onNavigateBack()
                        },
                        modifier = Modifier.testTag("btn_wizard_back")
                    ) {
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
        ) {
            // Stepper Bar
            WizardStepperHeader(
                currentStep = currentStep,
                canJumpToConfig = capabilities?.connected == true || currentStep >= 1,
                onStepSelected = { target ->
                    if (target == 0 || capabilities?.connected == true || currentStep >= 1) {
                        currentStep = target
                    }
                }
            )

            // Body Content
            Column(
                modifier = Modifier
                    .weight(1f)
                    .verticalScroll(scrollState)
                    .padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                when (currentStep) {
                    0 -> {
                        WizardRouterSelectionStep(
                            config = config,
                            savedSites = savedSites,
                            discoveredRouters = discoveredRouters,
                            isDiscoveringMndp = isDiscoveringMndp,
                            mndpStatusText = mndpStatusText,
                            isInspecting = isInspecting,
                            capabilities = capabilities,
                            inspectError = inspectError,
                            onConfigChange = {
                                config = it
                                inspectError = null
                            },
                            onRunMndpScan = {
                                isDiscoveringMndp = true
                                mndpStatusText = "Initialisation du scan hybride…"
                                scope.launch {
                                    val found = MndpDiscovery.discoverWithLanFallback(
                                        context = context,
                                        timeoutMs = 2800,
                                        onStatus = { msg -> mndpStatusText = msg }
                                    )
                                    discoveredRouters = found
                                    mndpStatusText = if (found.isEmpty()) {
                                        "Aucun routeur trouvé en MNDP ni sur WinBox/API (8291/8728)."
                                    } else {
                                        "${found.size} routeur(s) MikroTik détecté(s) sur votre réseau."
                                    }
                                    isDiscoveringMndp = false
                                }
                            },
                            onConnectAndInspect = {
                                isInspecting = true
                                inspectError = null
                                scope.launch {
                                    val client = RouterOsApiClient(config.ip.trim(), config.apiPort, useTls = (config.apiPort == 8729))
                                    val caps = client.inspectRouterCapabilities(config.user.trim(), config.pass)
                                    if (caps.connected) {
                                        capabilities = caps
                                        availableInterfaces = caps.ethernetInterfaces.ifEmpty { caps.allInterfaces }
                                        val suggestedLan = availableInterfaces.filter {
                                            it != config.wanPort && !it.startsWith("bridge") && !it.startsWith("wlan") && !it.startsWith("wifi")
                                        }
                                        val tz = if (caps.currentTimeZone.isNotBlank() && caps.currentTimeZone != "manual") {
                                            caps.currentTimeZone
                                        } else config.timeZoneName
                                        config = config.copy(
                                            routerName = caps.systemResource.identity.ifBlank { config.routerName },
                                            isRosV7 = caps.isRosV7,
                                            lanPorts = suggestedLan.ifEmpty { config.lanPorts },
                                            enableWifi = caps.wifiInterfaces.isNotEmpty(),
                                            enableDualBand = caps.hasDualBandWifi,
                                            wifiDriver = if (caps.wifiDriver != "none") caps.wifiDriver else config.wifiDriver,
                                            timeZoneName = tz,
                                            enableZeroTier = caps.hasZeroTierPackage && config.zeroTierId.isNotBlank()
                                        )
                                    } else {
                                        capabilities = null
                                        inspectError = caps.errorMessage
                                    }
                                    isInspecting = false
                                }
                            },
                            onContinueToConfig = { currentStep = 1 },
                            onSkipOfflineMode = { currentStep = 1 }
                        )
                    }

                    1 -> {
                        // Connected router compact banner
                        Surface(
                            color = if (capabilities?.connected == true) AfroSuccessContainer else AfroGreenContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { currentStep = 0 }
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(Icons.Default.Router, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(20.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        if (capabilities?.connected == true) {
                                            "${capabilities!!.systemResource.identity} (${config.ip})"
                                        } else {
                                            "Mode hors-ligne · Cible : ${config.routerName}"
                                        },
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = AfroTextInk
                                    )
                                    Text(
                                        if (capabilities?.connected == true) {
                                            "ROS ${capabilities!!.systemResource.version} · ${if (capabilities!!.hasDualBandWifi) "Double bande" else "Standard"}"
                                        } else {
                                            "Touchez pour sélectionner / connecter un routeur"
                                        },
                                        fontSize = 11.sp,
                                        color = AfroTextMuted
                                    )
                                }
                                Text("Changer", fontSize = 12.sp, fontWeight = FontWeight.Bold, color = AfroGreenPrimary)
                            }
                        }

                        WizardIdentityClockSection(config = config, onChange = { config = it })
                        WizardNetworkDhcpSection(config = config, availableInterfaces = availableInterfaces, onChange = { config = it })
                        WizardWifiDualBandSection(config = config, caps = capabilities, onChange = { config = it })
                        WizardHotspotSection(config = config, onChange = { config = it })
                        WizardVpnSection(config = config, caps = capabilities, onChange = { config = it })
                        WizardSecurityApiSection(config = config, onChange = { config = it })
                        WizardPortalSection(config = config, onChange = { config = it })
                        WizardMultiWanQosSection(config = config, onChange = { config = it })

                        Button(
                            onClick = { currentStep = 2 },
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("btn_wizard_to_deploy")
                        ) {
                            Text("Vérifier & Déployer", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                            Spacer(modifier = Modifier.width(6.dp))
                            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }

                    2 -> {
                        // Summary Card
                        WizardSectionCard(
                            title = "Résumé avant déploiement",
                            subtitle = "Vérifiez vos paramètres clés avant d'appliquer ou d'exporter"
                        ) {
                            FlowRow(
                                horizontalArrangement = Arrangement.spacedBy(6.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                SummaryBadge("Identité : ${config.routerName}")
                                SummaryBadge(if (config.isRosV7) "RouterOS v7" else "RouterOS v6")
                                SummaryBadge("LAN : ${config.routerIpWithMask}")
                                SummaryBadge("DHCP : ${config.dhcpPoolStart}–${config.dhcpPoolEnd}")
                                if (config.enableNtpClient) SummaryBadge("NTP : Actif (${config.timeZoneName})")
                                if (config.enableWifi) SummaryBadge(if (config.enableDualBand) "Wi-Fi 2.4+5G" else "Wi-Fi ${config.wifiSsid24}")
                                if (config.enableHotspot) SummaryBadge("DNS : ${config.hotspotDns}")
                                if (config.enableHotspot && config.initialUser.isNotBlank()) SummaryBadge("User : ${config.initialUser}")
                                if (config.enableWireguard) SummaryBadge("WireGuard ✓")
                                if (config.enableL2tp) SummaryBadge("L2TP/IPsec ✓")
                                if (config.enableZeroTier) SummaryBadge("ZeroTier ✓")
                                if (config.fasttrackBypass) SummaryBadge("FastTrack Bypass ✓")
                                if (config.multiWanMode != MultiWanMode.DISABLED) SummaryBadge("Multi-WAN : ${config.multiWanMode.name}")
                                if (config.qosMode != QosMode.NONE) SummaryBadge("QoS : ${config.qosMode.name}")
                            }
                        }

                        // Action Buttons Card
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, AfroOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(
                                modifier = Modifier.padding(16.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp)
                            ) {
                                Button(
                                    onClick = {
                                        isApplying = true
                                        applyFinishedSuccess = null
                                        applyLogs.clear()
                                        scope.launch {
                                            val ok = RouterOsWizardEngine.applyViaApi(
                                                config = config,
                                                caps = capabilities,
                                                onStep = { log -> applyLogs.add(log) }
                                            )
                                            applyFinishedSuccess = ok
                                            isApplying = false
                                        }
                                    },
                                    enabled = !isApplying,
                                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("btn_wizard_apply_live")
                                ) {
                                    if (isApplying) {
                                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Application en cours sur ${config.ip}…")
                                    } else {
                                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(20.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Appliquer en direct via API (${config.ip})", fontWeight = FontWeight.Bold)
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    OutlinedButton(
                                        onClick = { generatedScriptText = RouterOsWizardEngine.generateScript(config) },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_wizard_view_rsc")
                                    ) {
                                        Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Voir .rsc", maxLines = 1)
                                    }
                                    OutlinedButton(
                                        onClick = {
                                            val script = RouterOsWizardEngine.generateScript(config)
                                            onExportScriptRsc(script)
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_wizard_export_rsc")
                                    ) {
                                        Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Exporter .rsc", maxLines = 1)
                                    }
                                }

                                OutlinedButton(
                                    onClick = {
                                        val zipBytes = RouterOsWizardEngine.generateHotspotPortalZip(config)
                                        onExportPortalZip(zipBytes)
                                    },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_wizard_export_zip")
                                ) {
                                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Exporter le portail captif (pages-hotspot.zip)")
                                }

                                Button(
                                    onClick = {
                                        isUploadingFtp = true
                                        ftpStatusMsg = "Connexion FTP à ${config.ip}:21…"
                                        scope.launch {
                                            val zipBytes = RouterOsWizardEngine.generateHotspotPortalZip(config)
                                            val res = FtpPortalUploader.uploadPortalZip(
                                                host = config.ip,
                                                user = config.user,
                                                pass = config.pass,
                                                targetDir = "hotspot",
                                                zipBytes = zipBytes,
                                                onProgress = { msg -> ftpStatusMsg = msg }
                                            )
                                            ftpStatusMsg = if (res.success) "✓ ${res.message}" else "✗ ${res.message}"
                                            isUploadingFtp = false
                                        }
                                    },
                                    enabled = !isUploadingFtp && config.ip.isNotBlank(),
                                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF0E7490)),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_wizard_ftp_deploy")
                                ) {
                                    if (isUploadingFtp) {
                                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                        Spacer(modifier = Modifier.width(8.dp))
                                        Text("Envoi FTP en cours…")
                                    } else {
                                        Text("Déployer le portail captif par FTP → /hotspot", fontWeight = FontWeight.Bold)
                                    }
                                }

                                if (ftpStatusMsg != null) {
                                    Surface(
                                        color = if (ftpStatusMsg!!.startsWith("✓")) AfroSuccessContainer else AfroBackground,
                                        shape = RoundedCornerShape(8.dp),
                                        modifier = Modifier.fillMaxWidth()
                                    ) {
                                        Text(
                                            text = ftpStatusMsg ?: "",
                                            fontSize = 11.sp,
                                            color = AfroTextInk,
                                            modifier = Modifier.padding(10.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // Live API Execution Log
                        if (applyLogs.isNotEmpty()) {
                            val appliedCount = applyLogs.count { it.status == WizardStepStatus.APPLIED }
                            val updatedCount = applyLogs.count { it.status == WizardStepStatus.UPDATED }
                            val skippedCount = applyLogs.count { it.status == WizardStepStatus.SKIPPED }
                            val failedCount = applyLogs.count { it.status == WizardStepStatus.FAILED }
                            val summaryParts = buildList {
                                if (appliedCount > 0) add("$appliedCount appliqué(s)")
                                if (updatedCount > 0) add("$updatedCount mis à jour")
                                if (skippedCount > 0) add("$skippedCount déjà présent(s)")
                                if (failedCount > 0) add("$failedCount erreur(s)")
                            }.joinToString(" · ")

                            WizardSectionCard(
                                title = "Journal d'application en direct",
                                subtitle = when (applyFinishedSuccess) {
                                    true -> "Terminé sur ${config.ip} — $summaryParts"
                                    false -> "Terminé avec erreur(s) — $summaryParts"
                                    null -> "Exécution en cours… ($summaryParts)"
                                }
                            ) {
                                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                    applyLogs.forEach { log ->
                                        val (icon, tint, detailColor) = when (log.status) {
                                            WizardStepStatus.APPLIED -> Triple(Icons.Default.CheckCircle, AfroSuccess, AfroTextMuted)
                                            WizardStepStatus.UPDATED -> Triple(Icons.Default.Sync, AfroInfo, AfroInfo)
                                            WizardStepStatus.SKIPPED -> Triple(Icons.Default.Info, AfroWarningText, AfroWarningText)
                                            WizardStepStatus.FAILED -> Triple(Icons.Default.Error, AfroError, AfroError)
                                        }
                                        Row(
                                            verticalAlignment = Alignment.Top,
                                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                                            modifier = Modifier.fillMaxWidth()
                                        ) {
                                            Icon(
                                                imageVector = icon,
                                                contentDescription = log.status.name,
                                                tint = tint,
                                                modifier = Modifier.padding(top = 1.dp).size(16.dp)
                                            )
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(log.stepTitle, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk)
                                                if (log.detail.isNotBlank() && !(log.status == WizardStepStatus.APPLIED && log.detail == "Appliqué")) {
                                                    Text(log.detail, fontSize = 11.sp, color = detailColor)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
                Spacer(modifier = Modifier.height(16.dp))
            }
        }
    }

    // Script (.rsc) Preview Dialog
    generatedScriptText?.let { script ->
        AlertDialog(
            onDismissRequest = { generatedScriptText = null },
            title = { Text("Script RouterOS (.rsc)") },
            text = {
                Column(modifier = Modifier.heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    Text(
                        text = script,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = AfroTextInk
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        clipboardManager.setText(AnnotatedString(script))
                        generatedScriptText = null
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Copier")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    onExportScriptRsc(script)
                    generatedScriptText = null
                }) {
                    Text("Exporter .rsc")
                }
            }
        )
    }
}

@Composable
private fun WizardStepperHeader(
    currentStep: Int,
    canJumpToConfig: Boolean,
    onStepSelected: (Int) -> Unit
) {
    val steps = listOf("Routeur", "Config", "Déployer")
    Surface(
        color = Color.White,
        shadowElevation = 2.dp,
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            steps.forEachIndexed { idx, label ->
                val active = currentStep == idx
                val done = currentStep > idx
                val clickable = idx == 0 || canJumpToConfig
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = clickable) { onStepSelected(idx) }
                        .padding(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    active -> AfroGreenPrimary
                                    done -> AfroSuccess
                                    else -> AfroOutline
                                }
                            )
                    ) {
                        Text(
                            text = if (done) "✓" else "${idx + 1}",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (active || done) Color.White else AfroTextMuted
                        )
                    }
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = label,
                        fontSize = 13.sp,
                        fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                        color = if (active) AfroGreenPrimary else if (done) AfroTextInk else AfroTextMuted
                    )
                }
            }
        }
    }
}

@Composable
private fun SummaryBadge(text: String) {
    Surface(
        color = AfroGreenContainer,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = AfroGreenPrimary,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}
