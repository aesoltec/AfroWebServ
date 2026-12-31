package com.aesoltec.afrowebserv

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.core.content.ContextCompat
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.MoreHoriz
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.NavigationRail
import androidx.compose.material3.NavigationRailItem
import androidx.compose.material3.NavigationRailItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.toRoute
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.RouterTlsConfig
import com.aesoltec.afrowebserv.data.server.LocalMikhmonServer
import com.aesoltec.afrowebserv.data.server.LocalServerService
import com.aesoltec.afrowebserv.data.vault.VaultCrypto
import com.aesoltec.afrowebserv.ui.afrobox.AfroBoxScreen
import com.aesoltec.afrowebserv.ui.antennes.AntennaAlignmentScreen
import com.aesoltec.afrowebserv.ui.antennes.AntennesScreen
import com.aesoltec.afrowebserv.ui.browser.WebFigScreen
import com.aesoltec.afrowebserv.ui.health.RouterHealthScreen
import com.aesoltec.afrowebserv.ui.home.DashboardViewModel
import com.aesoltec.afrowebserv.ui.home.HomeScreen
import com.aesoltec.afrowebserv.ui.mission.MissionScreen
import com.aesoltec.afrowebserv.ui.more.AProposScreen
import com.aesoltec.afrowebserv.ui.more.CharteScreen
import com.aesoltec.afrowebserv.ui.more.ContactScreen
import com.aesoltec.afrowebserv.ui.more.FaqScreen
import com.aesoltec.afrowebserv.ui.more.LibresScreen
import com.aesoltec.afrowebserv.ui.more.LicenceScreen
import com.aesoltec.afrowebserv.ui.more.PlusHubScreen
import com.aesoltec.afrowebserv.ui.more.ServicesScreen
import com.aesoltec.afrowebserv.data.network.DiagnosticCsvExporter
import com.aesoltec.afrowebserv.data.security.AppLockManager
import com.aesoltec.afrowebserv.ui.network.NetworkDiagnosticsScreen
import com.aesoltec.afrowebserv.ui.network.NetworkSwissKnifeScreen
import com.aesoltec.afrowebserv.ui.network.SpeedTestScreen
import com.aesoltec.afrowebserv.ui.network.SubnetPortScannerScreen
import com.aesoltec.afrowebserv.ui.network.SubnetVlanScreen
import com.aesoltec.afrowebserv.ui.noc.BackupsTerminalScreen
import com.aesoltec.afrowebserv.ui.noc.FleetDeployScreen
import com.aesoltec.afrowebserv.ui.noc.MultiWanScreen
import com.aesoltec.afrowebserv.ui.noc.RouterExpertAdvisorScreen
import com.aesoltec.afrowebserv.ui.noc.ScriptRunnerScreen
import com.aesoltec.afrowebserv.ui.noc.SecurityAuditScreen
import com.aesoltec.afrowebserv.ui.noc.WanAlertRulesScreen
import com.aesoltec.afrowebserv.ui.noc.WanFailoverLogScreen
import com.aesoltec.afrowebserv.ui.noc.WanProbeConfigScreen
import com.aesoltec.afrowebserv.ui.outils.OutilsScreen
import com.aesoltec.afrowebserv.ui.scanner.ScannerScreen
import com.aesoltec.afrowebserv.ui.security.AppLockOverlay
import com.aesoltec.afrowebserv.ui.security.SecurityAssessmentScreen
import com.aesoltec.afrowebserv.ui.security.SecurityLockSettingsDialog
import com.aesoltec.afrowebserv.ui.server.ServerManagerScreen
import com.aesoltec.afrowebserv.ui.printer.ThermalPrinterScreen
import com.aesoltec.afrowebserv.ui.snmp.SnmpMonitorScreen
import com.aesoltec.afrowebserv.ui.storage.SecureStorageScreen
import com.aesoltec.afrowebserv.ui.telemetry.FieldLogScreen
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroWebServTheme
import com.aesoltec.afrowebserv.ui.wizard.WizardScreen
import kotlinx.serialization.Serializable

@Serializable object HomeRoute
@Serializable object OutilsRoute
@Serializable object PlusRoute
@Serializable data class WizardRoute(val initialIp: String = "", val initialName: String = "")
@Serializable object ScannerRoute
@Serializable data class PortScannerRoute(val initialTarget: String = "")
@Serializable data class SpeedTestRoute(val initialHost: String = "")
@Serializable object AntennesRoute
@Serializable data class AntennaAlignmentRoute(val siteId: String = "")
@Serializable object ServerManagerRoute
@Serializable data class WebFigRoute(val url: String)
@Serializable data class AfroBoxRoute(val siteId: String)
@Serializable data class RouterHealthRoute(val siteId: String)
@Serializable data class SecurityAuditRoute(val siteId: String)
@Serializable object SecurityAssessmentRoute
@Serializable data class BackupsTerminalRoute(val siteId: String)
@Serializable data class NetworkDiagRoute(val siteId: String)
@Serializable object SubnetVlanRoute
@Serializable object SwissKnifeRoute
@Serializable data class ScriptRunnerRoute(val siteId: String)
@Serializable data class MultiWanRoute(val siteId: String = "")
@Serializable data class WanProbeConfigRoute(val siteId: String = "")
@Serializable data class WanAlertRulesRoute(val siteId: String = "")
@Serializable data class WanFailoverLogRoute(val siteId: String = "")
@Serializable object FleetDeployRoute
@Serializable data class SnmpMonitorRoute(val initialHost: String = "")
@Serializable object FieldLogRoute
@Serializable object SecureStorageRoute
@Serializable data class ThermalPrinterRoute(val initialTab: Int = 0)
@Serializable data class ExpertAdvisorRoute(val siteId: String = "")
@Serializable object MissionRoute
@Serializable data class MoreDetailRoute(val page: String)

class MainActivity : ComponentActivity() {

    private var activeDashboardVm: DashboardViewModel? = null
    private var pendingExportData: String? = null
    private var pendingExportZip: ByteArray? = null
    private var pendingMarkdownImportCallback: ((java.io.InputStream) -> Unit)? = null
    private var pendingVaultPassword = ""

    private fun writePendingText(dest: Uri, data: String?, successMsg: String) {
        data?.let { text ->
            try {
                contentResolver.openOutputStream(dest)?.use { out ->
                    out.write(text.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(this, successMsg, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Erreur d'export : ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val createExportDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        uri?.let { writePendingText(it, pendingExportData, "Fichier exporté avec succès") }
        pendingExportData = null
    }

    private val createJsonDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        uri?.let { writePendingText(it, pendingExportData, "Rapport JSON enregistré avec succès") }
        pendingExportData = null
    }

    private val createCsvDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        uri?.let { writePendingText(it, pendingExportData, "Rapport CSV enregistré avec succès") }
        pendingExportData = null
    }

    private val createZipDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        uri?.let { dest ->
            pendingExportZip?.let { zipBytes ->
                try {
                    contentResolver.openOutputStream(dest)?.use { out ->
                        out.write(zipBytes)
                    }
                    Toast.makeText(this, "Archive enregistrée avec succès", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "Erreur d'export : ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
        pendingExportZip = null
    }

    private val createVaultDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        uri?.let { dest ->
            try {
                val htdocsRoot = java.io.File(filesDir, "htdocs")
                val phpSites = com.aesoltec.afrowebserv.data.server.PhpHtdocsInstaller.listSites(htdocsRoot)
                val plainBytes = if (phpSites.isNotEmpty()) {
                    java.io.ByteArrayOutputStream().use { baos ->
                        java.util.zip.ZipOutputStream(baos).use { zip ->
                            for (siteDir in phpSites) {
                                val cfg = java.io.File(siteDir, "include/config.php")
                                if (cfg.isFile) {
                                    zip.putNextEntry(java.util.zip.ZipEntry("${siteDir.name}/include/config.php"))
                                    cfg.inputStream().use { it.copyTo(zip) }
                                    zip.closeEntry()
                                }
                            }
                            val json = (activeDashboardVm?.exportSitesJson() ?: "[]").toByteArray(Charsets.UTF_8)
                            zip.putNextEntry(java.util.zip.ZipEntry("afrowebserv-sites.json"))
                            zip.write(json)
                            zip.closeEntry()
                        }
                        baos.toByteArray()
                    }
                } else {
                    (activeDashboardVm?.exportSitesJson() ?: "[]").toByteArray(Charsets.UTF_8)
                }
                val sealed = VaultCrypto.seal(plainBytes, pendingVaultPassword)
                contentResolver.openOutputStream(dest)?.use { out ->
                    out.write(sealed)
                }
                Toast.makeText(this, "Sauvegarde chiffrée enregistrée (.aws)", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Échec de sauvegarde : ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
        pendingVaultPassword = ""
    }

    private val openVaultDocLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { source ->
            try {
                val bytes = contentResolver.openInputStream(source)?.use { it.readBytes() }
                if (bytes != null) {
                    val plain = if (VaultCrypto.isEncrypted(bytes)) {
                        VaultCrypto.open(bytes, pendingVaultPassword)
                    } else {
                        bytes
                    }
                    val isZip = plain.size >= 2 && plain[0] == 'P'.code.toByte() && plain[1] == 'K'.code.toByte()
                    val count = if (isZip) {
                        val htdocsRoot = java.io.File(filesDir, "htdocs").apply { mkdirs() }
                        val workDir = java.io.File(filesDir, "travail")
                        val restoredPhp = com.aesoltec.afrowebserv.data.server.PhpHtdocsInstaller.restoreConfigs(
                            java.io.ByteArrayInputStream(plain),
                            htdocsRoot,
                            workDir
                        )
                        // Also restore JSON metadata if present inside the ZIP
                        runCatching {
                            java.util.zip.ZipInputStream(java.io.ByteArrayInputStream(plain)).use { zis ->
                                var entry = zis.nextEntry
                                while (entry != null) {
                                    if (entry.name == "afrowebserv-sites.json") {
                                        val jsonStr = zis.bufferedReader(Charsets.UTF_8).readText()
                                        activeDashboardVm?.importFromJson(jsonStr)
                                        break
                                    }
                                    entry = zis.nextEntry
                                }
                            }
                        }
                        LocalMikhmonServer.refreshInstalledApps(applicationContext)
                        restoredPhp
                    } else {
                        val jsonStr = String(plain, Charsets.UTF_8)
                        activeDashboardVm?.importFromJson(jsonStr) ?: 0
                    }
                    Toast.makeText(this, "$count configuration(s) restaurée(s) avec succès", Toast.LENGTH_LONG).show()
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Mot de passe incorrect ou fichier invalide", Toast.LENGTH_LONG).show()
            }
        }
        pendingVaultPassword = ""
    }

    private val openZipDocLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { source ->
            try {
                val count = contentResolver.openInputStream(source)?.use { stream ->
                    activeDashboardVm?.importFromZip(stream) ?: 0
                } ?: 0
                val msg = if (count > 0) {
                    "$count profil(s) Mikhmon importé(s) depuis l'archive."
                } else {
                    "Aucune configuration Mikhmon (config.php) détectée dans cette archive."
                }
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Erreur de lecture ZIP : ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val openMarkdownDocLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        uri?.let { source ->
            try {
                contentResolver.openInputStream(source)?.use { stream ->
                    pendingMarkdownImportCallback?.invoke(stream)
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Erreur de lecture Markdown : ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
        pendingMarkdownImportCallback = null
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RouterTlsConfig.init(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        enableEdgeToEdge()
        setContent {
            AfroWebServTheme {
                var unlocked by remember { mutableStateOf(!AppLockManager.isLockEnabled(this)) }
                var backgroundedAtMs by remember { mutableLongStateOf(0L) }
                val lifecycleOwner = LocalLifecycleOwner.current

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_STOP -> {
                                if (!isChangingConfigurations) {
                                    backgroundedAtMs = SystemClock.elapsedRealtime()
                                }
                            }
                            Lifecycle.Event.ON_START -> {
                                if (AppLockManager.isLockEnabled(this@MainActivity) &&
                                    backgroundedAtMs > 0L &&
                                    SystemClock.elapsedRealtime() - backgroundedAtMs > 8_000L
                                ) {
                                    unlocked = false
                                }
                                backgroundedAtMs = 0L
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                LaunchedEffect(unlocked) {
                    if (unlocked) {
                        LocalMikhmonServer.start(applicationContext)
                        LocalServerService.startService(applicationContext)
                    }
                }

                if (unlocked) {
                    AppShell()
                } else {
                    AppLockOverlay(onUnlocked = { unlocked = true })
                }
            }
        }
    }

    private fun requestBatteryOptimizationExemption() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        try {
            if (pm.isIgnoringBatteryOptimizations(packageName)) {
                Toast.makeText(
                    this,
                    "Déjà autorisé. Sur Xiaomi, Tecno ou Infinix, activez aussi le démarrage automatique.",
                    Toast.LENGTH_LONG
                ).show()
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                )
            } else {
                Toast.makeText(
                    this,
                    "Sélectionnez AfroWebServ puis « Non restreint » pour éviter l'arrêt en arrière-plan.",
                    Toast.LENGTH_LONG
                ).show()
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Paramètres d'alimentation indisponibles sur cet appareil.", Toast.LENGTH_SHORT).show()
        }
    }

    @Composable
    fun AppShell() {
        val navController = rememberNavController()
        val dashboardViewModel: DashboardViewModel = viewModel()
        activeDashboardVm = dashboardViewModel

        val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
        val localServerStatus by dashboardViewModel.localServerStatus.collectAsStateWithLifecycle()
        val navBackStackEntry by navController.currentBackStackEntryAsState()
        val currentDestination = navBackStackEntry?.destination
        var showAppLockSettings by remember { mutableStateOf(false) }

        val isTopLevelTab = currentDestination == null ||
            currentDestination.hasRoute<HomeRoute>() ||
            currentDestination.hasRoute<OutilsRoute>() ||
            currentDestination.hasRoute<PlusRoute>()

        fun navigateToTopTab(route: Any) {
            navController.navigate(route) {
                popUpTo(navController.graph.findStartDestination().id) {
                    saveState = true
                }
                launchSingleTop = true
                restoreState = true
            }
        }

        BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
            val useNavRail = maxWidth >= 600.dp

            Scaffold(
                contentWindowInsets = WindowInsets(0),
                bottomBar = {
                    if (isTopLevelTab && !useNavRail) {
                        NavigationBar(
                            containerColor = Color.White,
                            contentColor = AfroGreenPrimary,
                            modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            NavigationBarItem(
                                selected = currentDestination?.hasRoute<HomeRoute>() ?: true,
                                onClick = { navigateToTopTab(HomeRoute) },
                                icon = { Icon(Icons.Default.Home, contentDescription = "Accueil") },
                                label = {
                                    val selected = currentDestination?.hasRoute<HomeRoute>() ?: true
                                    Text("Accueil", fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AfroGreenPrimary,
                                    selectedTextColor = AfroGreenPrimary,
                                    indicatorColor = AfroGreenContainer
                                )
                            )
                            NavigationBarItem(
                                selected = currentDestination?.hasRoute<OutilsRoute>() == true,
                                onClick = { navigateToTopTab(OutilsRoute) },
                                icon = { Icon(Icons.Default.Build, contentDescription = "Outils") },
                                label = {
                                    val selected = currentDestination?.hasRoute<OutilsRoute>() == true
                                    Text("Outils", fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AfroGreenPrimary,
                                    selectedTextColor = AfroGreenPrimary,
                                    indicatorColor = AfroGreenContainer
                                )
                            )
                            NavigationBarItem(
                                selected = currentDestination?.hasRoute<PlusRoute>() == true,
                                onClick = { navigateToTopTab(PlusRoute) },
                                icon = { Icon(Icons.Default.MoreHoriz, contentDescription = "Plus") },
                                label = {
                                    val selected = currentDestination?.hasRoute<PlusRoute>() == true
                                    Text("Plus", fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = AfroGreenPrimary,
                                    selectedTextColor = AfroGreenPrimary,
                                    indicatorColor = AfroGreenContainer
                                )
                            )
                        }
                    }
                }
            ) { innerPadding ->
                Row(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(innerPadding)
                ) {
                    if (isTopLevelTab && useNavRail) {
                        NavigationRail(
                            containerColor = Color.White,
                            modifier = Modifier
                                .fillMaxHeight()
                                .statusBarsPadding()
                                .windowInsetsPadding(WindowInsets.navigationBars)
                        ) {
                            Spacer(modifier = Modifier.weight(1f))
                            NavigationRailItem(
                                selected = currentDestination?.hasRoute<HomeRoute>() ?: true,
                                onClick = { navigateToTopTab(HomeRoute) },
                                icon = { Icon(Icons.Default.Home, contentDescription = "Accueil") },
                                label = { Text("Accueil") },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = AfroGreenPrimary,
                                    selectedTextColor = AfroGreenPrimary,
                                    indicatorColor = AfroGreenContainer
                                )
                            )
                            NavigationRailItem(
                                selected = currentDestination?.hasRoute<OutilsRoute>() == true,
                                onClick = { navigateToTopTab(OutilsRoute) },
                                icon = { Icon(Icons.Default.Build, contentDescription = "Outils") },
                                label = { Text("Outils") },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = AfroGreenPrimary,
                                    selectedTextColor = AfroGreenPrimary,
                                    indicatorColor = AfroGreenContainer
                                )
                            )
                            NavigationRailItem(
                                selected = currentDestination?.hasRoute<PlusRoute>() == true,
                                onClick = { navigateToTopTab(PlusRoute) },
                                icon = { Icon(Icons.Default.MoreHoriz, contentDescription = "Plus") },
                                label = { Text("Plus") },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = AfroGreenPrimary,
                                    selectedTextColor = AfroGreenPrimary,
                                    indicatorColor = AfroGreenContainer
                                )
                            )
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }

                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .fillMaxHeight(),
                        contentAlignment = Alignment.TopCenter
                    ) {
                        NavHost(
                            navController = navController,
                            startDestination = HomeRoute,
                            modifier = Modifier
                                .fillMaxSize()
                                .widthIn(max = 960.dp)
                        ) {
                            composable<HomeRoute> {
                                HomeScreen(
                                    uiState = dashboardState,
                                    localServerStatus = localServerStatus,
                                    onToggleLocalServer = { enable -> dashboardViewModel.toggleLocalServer(enable) },
                                    onOpenLocalWeb = { url -> navController.navigate(WebFigRoute(url)) },
                                    onOpenLocalMikhmon = { site ->
                                        if (!localServerStatus.isRunning) {
                                            LocalMikhmonServer.start(applicationContext)
                                        }
                                        navController.navigate(WebFigRoute(LocalMikhmonServer.mikhmonAdminUrlForInstance(site.name)))
                                    },
                                    onOpenServerManager = {
                                        navController.navigate(ServerManagerRoute)
                                    },
                                    onSelectSite = { dashboardViewModel.selectSite(it) },
                                    onRefreshTelemetry = { dashboardViewModel.refreshTelemetry() },
                                    onRefreshLocalIp = { dashboardViewModel.refreshLocalNetworks() },
                                    onRunHeatmapProbe = { dashboardViewModel.runHeatmapProbe() },
                                    onToggleHeatmapLive = { dashboardViewModel.toggleHeatmapLive() },
                                    onHeatmapVisibilityChanged = { dashboardViewModel.setHeatmapVisible(it) },
                                    onAddCustomHeatmapNode = { label, host -> dashboardViewModel.addCustomHeatmapNode(label, host) },
                                    onRemoveCustomHeatmapNode = { id -> dashboardViewModel.removeCustomHeatmapNode(id) },
                                    onPollSnmpNow = { dashboardViewModel.pollSnmpNow() },
                                    onToggleSnmpLive = { dashboardViewModel.toggleSnmpLive() },
                                    onSaveSnmpConfig = { config -> dashboardViewModel.saveSnmpConfig(config) },
                                    onOpenSubnetVlan = { navController.navigate(SubnetVlanRoute) },
                                    onOpenSpeedTest = { navController.navigate(SpeedTestRoute()) },
                                    onOpenMultiWan = {
                                        val siteId = dashboardState.selectedSite?.id.orEmpty()
                                        navController.navigate(MultiWanRoute(siteId))
                                    },
                                    onRefreshMultiWanWidget = { dashboardViewModel.refreshMultiWanWidget() },
                                    onOpenWanProbes = {
                                        val siteId = dashboardState.selectedSite?.id.orEmpty()
                                        navController.navigate(WanProbeConfigRoute(siteId))
                                    },
                                    onOpenFailoverLog = {
                                        val siteId = dashboardState.selectedSite?.id.orEmpty()
                                        navController.navigate(WanFailoverLogRoute(siteId))
                                    },
                                    onOpenPortScanner = { navController.navigate(PortScannerRoute()) },
                                    onOpenSwissKnife = { navController.navigate(SwissKnifeRoute) },
                                    onOpenFieldLog = { navController.navigate(FieldLogRoute) },
                                    onExportHeatmapCsv = {
                                        pendingExportData = dashboardViewModel.exportHeatmapCsv()
                                        createCsvDocLauncher.launch("heatmap-ping-resume.csv")
                                    },
                                    onDiscoverMndp = { dashboardViewModel.discoverMikroTikMndp() },
                                    onDismissMndpDialog = { dashboardViewModel.dismissMndpDialog() },
                                    onOpenAfroBox = { site ->
                                        navController.navigate(AfroBoxRoute(site.id))
                                    },
                                    onOpenWebFig = { ip ->
                                        navController.navigate(WebFigRoute(ip))
                                    },
                                    onOpenScanner = {
                                        navController.navigate(ScannerRoute)
                                    },
                                    onOpenWizard = {
                                        navController.navigate(WizardRoute())
                                    },
                                    onOpenHealth = { site ->
                                        navController.navigate(RouterHealthRoute(site.id))
                                    },
                                    onAddZip = {
                                        openZipDocLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                                    },
                                    onBackupVault = { pwd ->
                                        pendingVaultPassword = pwd
                                        createVaultDocLauncher.launch("afrowebserv-routeurs.aws")
                                    },
                                    onRestoreVault = { pwd ->
                                        pendingVaultPassword = pwd
                                        openVaultDocLauncher.launch(arrayOf("*/*"))
                                    },
                                    onKeepAlive = {
                                        requestBatteryOptimizationExemption()
                                    },
                                    onSaveSite = { updatedSite ->
                                        dashboardViewModel.addOrUpdateSite(updatedSite)
                                    },
                                    onRenameSite = { id, newName ->
                                        dashboardViewModel.renameSite(id, newName)
                                    },
                                    onDeleteSite = { id ->
                                        dashboardViewModel.deleteSite(id)
                                    },
                                    onLoadExistingTickets = {
                                        dashboardViewModel.loadExistingRouterTickets()
                                    },
                                    onGenerateAndPrintBatch = { prefix, count, uptime, profile, price, template, push ->
                                        dashboardViewModel.generateAndPrintBatch(
                                            prefix = prefix,
                                            count = count,
                                            uptimeLimit = uptime,
                                            profile = profile,
                                            priceLabel = price,
                                            template = template,
                                            pushToRouter = push
                                        )
                                    },
                                    onPrintExistingTickets = { price, template ->
                                        dashboardViewModel.printExistingRouterTickets(price, template)
                                    },
                                    onClearBanner = {
                                        dashboardViewModel.clearBanner()
                                    }
                                )
                            }

                            composable<OutilsRoute> {
                                fun fallbackSite(): MikhmonSite =
                                    dashboardState.selectedSite
                                        ?: dashboardState.sites.firstOrNull { it.ip.isNotBlank() }
                                        ?: MikhmonSite(
                                            id = "default",
                                            name = "Passerelle / Équipement",
                                            ip = dashboardState.deviceIpInfo?.gatewayIp.orEmpty()
                                        )
                                OutilsScreen(
                                    onOpenServerManager = { navController.navigate(ServerManagerRoute) },
                                    onOpenWizard = { navController.navigate(WizardRoute()) },
                                    onOpenMultiWan = { navController.navigate(MultiWanRoute(fallbackSite().id)) },
                                    onOpenWanProbes = { navController.navigate(WanProbeConfigRoute(fallbackSite().id)) },
                                    onOpenWanAlerts = { navController.navigate(WanAlertRulesRoute(fallbackSite().id)) },
                                    onOpenFailoverLog = { navController.navigate(WanFailoverLogRoute(fallbackSite().id)) },
                                    onOpenWebFig = {
                                        val target = dashboardState.selectedSite?.ip?.takeIf { it.isNotBlank() }
                                            ?: dashboardState.deviceIpInfo?.gatewayIp.orEmpty()
                                        navController.navigate(WebFigRoute(target))
                                    },
                                    onOpenAfroBox = { navController.navigate(AfroBoxRoute(fallbackSite().id)) },
                                    onOpenHealth = { navController.navigate(RouterHealthRoute(fallbackSite().id)) },
                                    onOpenScanner = { navController.navigate(ScannerRoute) },
                                    onOpenPortScanner = { navController.navigate(PortScannerRoute()) },
                                    onOpenAntennes = { navController.navigate(AntennesRoute) },
                                    onOpenAntennaAlignment = {
                                        val siteId = dashboardState.selectedSite?.id.orEmpty()
                                        navController.navigate(AntennaAlignmentRoute(siteId))
                                    },
                                    onOpenSecurityAudit = { navController.navigate(SecurityAuditRoute(fallbackSite().id)) },
                                    onOpenSecurityAssessment = { navController.navigate(SecurityAssessmentRoute) },
                                    onOpenBackupsTerminal = { navController.navigate(BackupsTerminalRoute(fallbackSite().id)) },
                                    onOpenNetworkDiag = { navController.navigate(NetworkDiagRoute(fallbackSite().id)) },
                                    onOpenSubnetVlan = { navController.navigate(SubnetVlanRoute) },
                                    onOpenSpeedTest = { navController.navigate(SpeedTestRoute()) },
                                    onOpenSwissKnife = { navController.navigate(SwissKnifeRoute) },
                                    onExportDiagnosticReportCsv = {
                                        pendingExportData = DiagnosticCsvExporter.buildUnifiedReportCsv(
                                            context = applicationContext,
                                            heatmapNodes = dashboardState.heatmapNodes,
                                            deviceIpInfo = dashboardState.deviceIpInfo
                                        )
                                        createCsvDocLauncher.launch("rapport-diagnostic-complet.csv")
                                    },
                                    onOpenScriptRunner = { navController.navigate(ScriptRunnerRoute(fallbackSite().id)) },
                                    onOpenFleetDeploy = { navController.navigate(FleetDeployRoute) },
                                    onOpenSnmpMonitor = { navController.navigate(SnmpMonitorRoute()) },
                                    onOpenAppLockSettings = { showAppLockSettings = true },
                                    onOpenFieldLog = { navController.navigate(FieldLogRoute) },
                                    onOpenSecureStorage = { navController.navigate(SecureStorageRoute) },
                                    onOpenThermalPrinter = { navController.navigate(ThermalPrinterRoute(0)) },
                                    onOpenExpertAdvisor = { navController.navigate(ExpertAdvisorRoute(fallbackSite().id)) },
                                    onOpenMission = { navController.navigate(MissionRoute) }
                                )
                            }

                            composable<PlusRoute> {
                                PlusHubScreen(
                                    onOpenApropos = { navController.navigate(MoreDetailRoute("apropos")) },
                                    onOpenServices = { navController.navigate(MoreDetailRoute("services")) },
                                    onOpenContact = { navController.navigate(MoreDetailRoute("contact")) },
                                    onOpenFaq = { navController.navigate(MoreDetailRoute("faq")) },
                                    onOpenLicence = { navController.navigate(MoreDetailRoute("licence")) },
                                    onOpenCharte = { navController.navigate(MoreDetailRoute("charte")) },
                                    onOpenLibres = { navController.navigate(MoreDetailRoute("libres")) },
                                    onOpenMission = { navController.navigate(MissionRoute) }
                                )
                            }

                            composable<WizardRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<WizardRoute>()
                                WizardScreen(
                                    initialIp = route.initialIp,
                                    initialName = route.initialName,
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportScriptRsc = { rscText ->
                                        pendingExportData = rscText
                                        createExportDocLauncher.launch("config-mikrotik.rsc")
                                    },
                                    onExportPortalZip = { zipBytes ->
                                        pendingExportZip = zipBytes
                                        createZipDocLauncher.launch("pages-hotspot.zip")
                                    }
                                )
                            }

                            composable<ScannerRoute> {
                                ScannerScreen(
                                    onNavigateBack = { navController.popBackStack() },
                                    onOpenWeb = { url -> navController.navigate(WebFigRoute(url)) },
                                    onExportFile = { data, filename ->
                                        pendingExportData = data
                                        createExportDocLauncher.launch(filename)
                                    },
                                    onOpenWizard = { ip, name ->
                                        navController.navigate(WizardRoute(initialIp = ip, initialName = name))
                                    },
                                    onOpenPortScanner = { rangeSpec ->
                                        navController.navigate(PortScannerRoute(rangeSpec))
                                    },
                                    onOpenThermalPrinter = {
                                        navController.navigate(ThermalPrinterRoute(2))
                                    },
                                    onAddRouterFromScanner = { ip, suggestedName ->
                                        val site = MikhmonSite(
                                            id = "scan_${ip.replace(".", "_")}",
                                            name = suggestedName,
                                            ip = ip
                                        )
                                        dashboardViewModel.addOrUpdateSite(site, selectAfter = true)
                                        Toast.makeText(
                                            this@MainActivity,
                                            "$suggestedName ($ip) ajouté au tableau de bord",
                                            Toast.LENGTH_SHORT
                                        ).show()
                                    }
                                )
                            }

                            composable<PortScannerRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<PortScannerRoute>()
                                SubnetPortScannerScreen(
                                    initialTarget = route.initialTarget,
                                    onNavigateBack = { navController.popBackStack() },
                                    onOpenWeb = { url -> navController.navigate(WebFigRoute(url)) },
                                    onExportCsv = { csv, filename ->
                                        pendingExportData = csv
                                        createCsvDocLauncher.launch(filename)
                                    },
                                    onExportJson = { json, filename ->
                                        pendingExportData = json
                                        createJsonDocLauncher.launch(filename)
                                    }
                                )
                            }

                            composable<SpeedTestRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<SpeedTestRoute>()
                                SpeedTestScreen(
                                    initialHost = route.initialHost,
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportCsv = { csv, filename ->
                                        pendingExportData = csv
                                        createCsvDocLauncher.launch(filename)
                                    },
                                    onExportJson = { json, filename ->
                                        pendingExportData = json
                                        createJsonDocLauncher.launch(filename)
                                    }
                                )
                            }

                            composable<AntennesRoute> {
                                AntennesScreen(
                                    onNavigateBack = { navController.popBackStack() },
                                    onOpenWeb = { url -> navController.navigate(WebFigRoute(url)) },
                                    onOpenAlignmentDiagnostics = {
                                        val siteId = dashboardState.selectedSite?.id.orEmpty()
                                        navController.navigate(AntennaAlignmentRoute(siteId))
                                    }
                                )
                            }

                            composable<AntennaAlignmentRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<AntennaAlignmentRoute>()
                                AntennaAlignmentScreen(
                                    initialSiteId = route.siteId,
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportCsv = { csv, filename ->
                                        pendingExportData = csv
                                        createCsvDocLauncher.launch(filename)
                                    },
                                    onExportJson = { json, filename ->
                                        pendingExportData = json
                                        createJsonDocLauncher.launch(filename)
                                    }
                                )
                            }

                            composable<ServerManagerRoute> {
                                ServerManagerScreen(
                                    onNavigateBack = { navController.popBackStack() },
                                    onOpenUrl = { url -> navController.navigate(WebFigRoute(url)) },
                                    onImportZip = {
                                        openZipDocLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
                                    }
                                )
                            }

                            composable<WebFigRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<WebFigRoute>()
                                WebFigScreen(
                                    initialUrl = route.url,
                                    onClose = { navController.popBackStack() }
                                )
                            }

                            composable<AfroBoxRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<AfroBoxRoute>()
                                val site = dashboardState.sites.firstOrNull { it.id == route.siteId }
                                    ?: dashboardState.selectedSite
                                    ?: MikhmonSite("default", "MikroTik", dashboardState.deviceIpInfo?.gatewayIp.orEmpty())
                                AfroBoxScreen(
                                    site = site,
                                    onNavigateBack = { navController.popBackStack() },
                                    onOpenHealth = { navController.navigate(RouterHealthRoute(site.id)) },
                                    onOpenMultiWan = { navController.navigate(MultiWanRoute(site.id)) },
                                    onOpenThermalPrinter = { navController.navigate(ThermalPrinterRoute(0)) },
                                    onExportCsv = { csv, filename ->
                                        pendingExportData = csv
                                        createCsvDocLauncher.launch(filename)
                                    }
                                )
                            }

                            composable<RouterHealthRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<RouterHealthRoute>()
                                val site = dashboardState.sites.firstOrNull { it.id == route.siteId }
                                    ?: dashboardState.selectedSite
                                    ?: MikhmonSite("default", "Passerelle / Équipement", dashboardState.deviceIpInfo?.gatewayIp.orEmpty())
                                RouterHealthScreen(
                                    site = site,
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportCsv = { csv, filename ->
                                        pendingExportData = csv
                                        createCsvDocLauncher.launch(filename)
                                    },
                                    onExportJson = { json, filename ->
                                        pendingExportData = json
                                        createJsonDocLauncher.launch(filename)
                                    }
                                )
                            }

                            composable<SecurityAuditRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<SecurityAuditRoute>()
                                val site = dashboardState.sites.firstOrNull { it.id == route.siteId }
                                    ?: dashboardState.selectedSite
                                    ?: MikhmonSite("default", "MikroTik", dashboardState.deviceIpInfo?.gatewayIp.orEmpty())
                                SecurityAuditScreen(
                                    site = site,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable<SecurityAssessmentRoute> {
                                SecurityAssessmentScreen(
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportCsv = { csv, filename ->
                                        pendingExportData = csv
                                        createCsvDocLauncher.launch(filename)
                                    },
                                    onExportTxt = { txt, filename ->
                                        pendingExportData = txt
                                        createExportDocLauncher.launch(filename)
                                    },
                                    onExportJson = { json, filename ->
                                        pendingExportData = json
                                        createJsonDocLauncher.launch(filename)
                                    }
                                )
                            }

                            composable<BackupsTerminalRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<BackupsTerminalRoute>()
                                val site = dashboardState.sites.firstOrNull { it.id == route.siteId }
                                    ?: dashboardState.selectedSite
                                    ?: MikhmonSite("default", "MikroTik", dashboardState.deviceIpInfo?.gatewayIp.orEmpty())
                                BackupsTerminalScreen(
                                    site = site,
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportJson = { json, filename ->
                                        pendingExportData = json
                                        createJsonDocLauncher.launch(filename)
                                    },
                                    onExportCsv = { csv, filename ->
                                        pendingExportData = csv
                                        createCsvDocLauncher.launch(filename)
                                    }
                                )
                            }

                            composable<NetworkDiagRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<NetworkDiagRoute>()
                                val site = dashboardState.sites.firstOrNull { it.id == route.siteId }
                                    ?: dashboardState.selectedSite
                                    ?: MikhmonSite("default", "Passerelle / Équipement", dashboardState.deviceIpInfo?.gatewayIp.orEmpty())
                                NetworkDiagnosticsScreen(
                                    site = site,
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportCsv = { csv, filename ->
                                        pendingExportData = csv
                                        createCsvDocLauncher.launch(filename)
                                    }
                                )
                            }

                            composable<SubnetVlanRoute> {
                                SubnetVlanScreen(
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportScript = { content, filename ->
                                        pendingExportData = content
                                        createExportDocLauncher.launch(filename)
                                    }
                                )
                            }

                            composable<SwissKnifeRoute> {
                                NetworkSwissKnifeScreen(
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable<ScriptRunnerRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<ScriptRunnerRoute>()
                                val site = dashboardState.sites.firstOrNull { it.id == route.siteId }
                                    ?: dashboardState.selectedSite
                                    ?: MikhmonSite("default", "MikroTik", dashboardState.deviceIpInfo?.gatewayIp.orEmpty())
                                ScriptRunnerScreen(
                                    site = site,
                                    allSites = dashboardState.sites.ifEmpty { listOf(site) },
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportScript = { content, filename ->
                                        pendingExportData = content
                                        createExportDocLauncher.launch(filename)
                                    }
                                )
                            }

                            composable<MultiWanRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<MultiWanRoute>()
                                val site = dashboardState.sites.firstOrNull { it.id == route.siteId }
                                    ?: dashboardState.selectedSite
                                    ?: MikhmonSite("default", "MikroTik", dashboardState.deviceIpInfo?.gatewayIp.orEmpty())
                                MultiWanScreen(
                                    site = site,
                                    allSites = dashboardState.sites.ifEmpty { listOf(site) },
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportScript = { content, filename ->
                                        pendingExportData = content
                                        createExportDocLauncher.launch(filename)
                                    },
                                    onOpenProbeConfig = { navController.navigate(WanProbeConfigRoute(site.id)) },
                                    onOpenAlertRules = { navController.navigate(WanAlertRulesRoute(site.id)) },
                                    onOpenFailoverLog = { navController.navigate(WanFailoverLogRoute(site.id)) }
                                )
                            }

                            composable<WanProbeConfigRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<WanProbeConfigRoute>()
                                val site = dashboardState.sites.firstOrNull { it.id == route.siteId }
                                    ?: dashboardState.selectedSite
                                    ?: MikhmonSite("default", "MikroTik", dashboardState.deviceIpInfo?.gatewayIp.orEmpty())
                                WanProbeConfigScreen(
                                    site = site,
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportScript = { content, filename ->
                                        pendingExportData = content
                                        createExportDocLauncher.launch(filename)
                                    }
                                )
                            }

                            composable<WanAlertRulesRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<WanAlertRulesRoute>()
                                val site = dashboardState.sites.firstOrNull { it.id == route.siteId }
                                    ?: dashboardState.selectedSite
                                    ?: MikhmonSite("default", "MikroTik", dashboardState.deviceIpInfo?.gatewayIp.orEmpty())
                                WanAlertRulesScreen(
                                    site = site,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable<WanFailoverLogRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<WanFailoverLogRoute>()
                                val site = dashboardState.sites.firstOrNull { it.id == route.siteId }
                                    ?: dashboardState.selectedSite
                                    ?: MikhmonSite("default", "MikroTik", dashboardState.deviceIpInfo?.gatewayIp.orEmpty())
                                WanFailoverLogScreen(
                                    site = site,
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportCsv = { csv, filename ->
                                        pendingExportData = csv
                                        createCsvDocLauncher.launch(filename)
                                    }
                                )
                            }

                            composable<FleetDeployRoute> {
                                FleetDeployScreen(onNavigateBack = { navController.popBackStack() })
                            }

                            composable<SnmpMonitorRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<SnmpMonitorRoute>()
                                SnmpMonitorScreen(
                                    initialHost = route.initialHost,
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportCsv = { csv, filename ->
                                        pendingExportData = csv
                                        createCsvDocLauncher.launch(filename)
                                    }
                                )
                            }

                            composable<FieldLogRoute> {
                                FieldLogScreen(
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportJson = { json, filename ->
                                        pendingExportData = json
                                        createJsonDocLauncher.launch(filename)
                                    },
                                    onExportCsv = { csv, filename ->
                                        pendingExportData = csv
                                        createCsvDocLauncher.launch(filename)
                                    }
                                )
                            }

                            composable<SecureStorageRoute> {
                                SecureStorageScreen(
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable<ThermalPrinterRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<ThermalPrinterRoute>()
                                ThermalPrinterScreen(
                                    initialTab = route.initialTab,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable<ExpertAdvisorRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<ExpertAdvisorRoute>()
                                RouterExpertAdvisorScreen(
                                    initialSiteId = route.siteId,
                                    onNavigateBack = { navController.popBackStack() }
                                )
                            }

                            composable<MissionRoute> {
                                MissionScreen(
                                    onNavigateBack = { navController.popBackStack() },
                                    onExportMarkdown = { md, filename ->
                                        pendingExportData = md
                                        createExportDocLauncher.launch(filename)
                                    },
                                    onImportMarkdown = { onLoaded ->
                                        pendingMarkdownImportCallback = onLoaded
                                        openMarkdownDocLauncher.launch(arrayOf("text/markdown", "text/plain", "*/*"))
                                    }
                                )
                            }

                            composable<MoreDetailRoute> { backStackEntry ->
                                val route = backStackEntry.toRoute<MoreDetailRoute>()
                                val back: () -> Unit = { navController.popBackStack() }
                                when (route.page) {
                                    "apropos" -> AProposScreen(onNavigateBack = back)
                                    "services" -> ServicesScreen(onNavigateBack = back)
                                    "contact" -> ContactScreen(onNavigateBack = back)
                                    "faq" -> FaqScreen(onNavigateBack = back)
                                    "licence" -> LicenceScreen(onNavigateBack = back)
                                    "charte" -> CharteScreen(onNavigateBack = back)
                                    "libres" -> LibresScreen(onNavigateBack = back)
                                    else -> AProposScreen(onNavigateBack = back)
                                }
                            }
                        }
                    }
                }
            }
            if (showAppLockSettings) {
                SecurityLockSettingsDialog(onDismiss = { showAppLockSettings = false })
            }
        }
    }
}
