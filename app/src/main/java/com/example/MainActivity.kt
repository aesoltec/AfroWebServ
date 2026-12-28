package com.example

import android.Manifest
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Build
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.GridView
import androidx.compose.material.icons.rounded.Home
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.example.ai.AiInsightState
import com.example.ai.configureAppCheck
import com.example.server.ServerStatus
import com.example.ui.navigation.Routes
import com.example.ui.screens.AntennasScreen
import com.example.ui.screens.HomeScreen
import com.example.ui.screens.MoreAboutScreen
import com.example.ui.screens.MoreBackupScreen
import com.example.ui.screens.MoreContactScreen
import com.example.ui.screens.MoreHelpScreen
import com.example.ui.screens.MoreLegalScreen
import com.example.ui.screens.MoreMenuScreen
import com.example.ui.screens.MoreServicesScreen
import com.example.ui.screens.NetworkDiagnosticsScreen
import com.example.ui.screens.PortalBuilderScreen
import com.example.ui.screens.RouterManagerScreen
import com.example.ui.screens.ScannerScreen
import com.example.ui.screens.SetupWizardScreen
import com.example.ui.screens.ToolsScreen
import com.example.ui.screens.WebBrowserScreen
import com.example.ui.screens.WebSitesScreen
import com.example.ui.theme.AfroWebServTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        configureAppCheck(this, intent)
        enableEdgeToEdge()
        setContent {
            val vm: MainViewModel = viewModel()
            val settings by vm.settings.collectAsStateWithLifecycle()
            AfroWebServTheme(darkTheme = settings.darkMode) {
                AfroWebServAppContent(vm)
            }
        }
    }
}

@Composable
private fun AfroWebServAppContent(vm: MainViewModel) {
    val navController = rememberNavController()
    val snackbarHostState = remember { SnackbarHostState() }
    val backStack by navController.currentBackStackEntryAsState()
    val currentRoute = backStack?.destination?.route ?: Routes.HOME

    val settings by vm.settings.collectAsStateWithLifecycle()
    val routers by vm.routers.collectAsStateWithLifecycle()
    val antennas by vm.antennas.collectAsStateWithLifecycle()
    val serverState by vm.serverState.collectAsStateWithLifecycle()
    val routerMgr by vm.routerMgr.collectAsStateWithLifecycle()
    val scanState by vm.scanState.collectAsStateWithLifecycle()
    val wizardState by vm.wizardState.collectAsStateWithLifecycle()
    val browserUrl by vm.browserUrl.collectAsStateWithLifecycle()
    val sites by vm.sites.collectAsStateWithLifecycle()
    val prefillRouter by vm.prefillRouter.collectAsStateWithLifecycle()
    val aiInsight by vm.aiInsight.collectAsStateWithLifecycle()

    val notifLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    LaunchedEffect(Unit) {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            notifLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
    }

    LaunchedEffect(Unit) {
        vm.messages.collect { msg ->
            snackbarHostState.showSnackbar(msg)
        }
    }

    val topLevelRoutes = setOf(Routes.HOME, Routes.TOOLS, Routes.MORE)
    val showBottomBar = currentRoute in topLevelRoutes

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        snackbarHost = { SnackbarHost(snackbarHostState) },
        bottomBar = {
            if (showBottomBar) {
                NavigationBar {
                    NavigationBarItem(
                        selected = currentRoute == Routes.HOME,
                        onClick = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.HOME) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            Icon(
                                if (currentRoute == Routes.HOME) Icons.Rounded.Home else Icons.Outlined.Home,
                                contentDescription = "Accueil",
                            )
                        },
                        label = { Text("Accueil") },
                        modifier = Modifier.testTag("nav_home"),
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.TOOLS,
                        onClick = {
                            navController.navigate(Routes.TOOLS) {
                                popUpTo(Routes.HOME)
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            Icon(
                                if (currentRoute == Routes.TOOLS) Icons.Rounded.Build else Icons.Outlined.Build,
                                contentDescription = "Outils",
                            )
                        },
                        label = { Text("Outils") },
                        modifier = Modifier.testTag("nav_tools"),
                    )
                    NavigationBarItem(
                        selected = currentRoute == Routes.MORE,
                        onClick = {
                            navController.navigate(Routes.MORE) {
                                popUpTo(Routes.HOME)
                                launchSingleTop = true
                            }
                        },
                        icon = {
                            Icon(
                                if (currentRoute == Routes.MORE) Icons.Rounded.GridView else Icons.Outlined.GridView,
                                contentDescription = "Plus",
                            )
                        },
                        label = { Text("Plus") },
                        modifier = Modifier.testTag("nav_more"),
                    )
                }
            }
        },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.HOME,
            modifier = Modifier
                .padding(innerPadding)
                .then(if (!showBottomBar) Modifier.navigationBarsPadding() else Modifier),
        ) {
            composable(Routes.HOME) {
                HomeScreen(
                    viewModel = vm,
                    serverState = serverState,
                    routers = routers,
                    prefillRouter = prefillRouter,
                    onOpenSetupWizard = { navController.navigate(Routes.SETUP_WIZARD) },
                    onOpenRouterManager = { router ->
                        vm.connectToRouter(router)
                        navController.navigate(Routes.ROUTER_MANAGER)
                    },
                    onOpenWebFig = { url ->
                        vm.openInBrowser(url)
                        navController.navigate(Routes.BROWSER)
                    },
                    onOpenWebSites = {
                        vm.refreshLocalSites()
                        navController.navigate(Routes.WEB_SITES)
                    },
                    onOpenPortalBuilder = { navController.navigate(Routes.PORTAL_BUILDER) },
                    onOpenScanner = { navController.navigate(Routes.SCANNER) },
                    onOpenAntennas = { navController.navigate(Routes.ANTENNAS) },
                )
            }
            composable(Routes.TOOLS) {
                ToolsScreen(
                    onOpenSetupWizard = { navController.navigate(Routes.SETUP_WIZARD) },
                    onOpenRouterManager = { navController.navigate(Routes.ROUTER_MANAGER) },
                    onOpenWebFig = {
                        val defaultHost = routers.firstOrNull()?.host ?: "192.168.88.1"
                        vm.openInBrowser("http://$defaultHost")
                        navController.navigate(Routes.BROWSER)
                    },
                    onOpenAntennas = { navController.navigate(Routes.ANTENNAS) },
                    onOpenScanner = { navController.navigate(Routes.SCANNER) },
                    onOpenPortalBuilder = { navController.navigate(Routes.PORTAL_BUILDER) },
                    onOpenWebSites = {
                        vm.refreshLocalSites()
                        navController.navigate(Routes.WEB_SITES)
                    },
                    onOpenNetworkDiagnostics = {
                        navController.navigate(Routes.NETWORK_DIAGNOSTICS)
                    },
                )
            }
            composable(Routes.MORE) {
                MoreMenuScreen(
                    settings = settings,
                    onToggleDarkMode = { vm.setDarkMode(it) },
                    onNavigateAbout = { navController.navigate(Routes.MORE_ABOUT) },
                    onNavigateServices = { navController.navigate(Routes.MORE_SERVICES) },
                    onNavigateContact = { navController.navigate(Routes.MORE_CONTACT) },
                    onNavigateHelp = { navController.navigate(Routes.MORE_HELP) },
                    onNavigateLegal = { navController.navigate(Routes.MORE_LEGAL) },
                    onNavigateBackup = { navController.navigate(Routes.MORE_BACKUP) },
                )
            }
            composable(Routes.SETUP_WIZARD) {
                SetupWizardScreen(
                    viewModel = vm,
                    state = wizardState,
                    onBack = { navController.popBackStack() },
                    onOpenScanner = { navController.navigate(Routes.SCANNER) },
                )
            }
            composable(Routes.ROUTER_MANAGER) {
                RouterManagerScreen(
                    viewModel = vm,
                    routers = routers,
                    state = routerMgr,
                    onBack = { navController.popBackStack() },
                    onOpenInBrowser = { url ->
                        vm.openInBrowser(url)
                        navController.navigate(Routes.BROWSER)
                    },
                    onPingIp = { ip ->
                        vm.updatePingConfig(ip, 4)
                        vm.startPingTest(ip)
                        navController.navigate(Routes.SCANNER)
                    },
                )
            }
            composable(Routes.SCANNER) {
                ScannerScreen(
                    viewModel = vm,
                    state = scanState,
                    onBack = { navController.popBackStack() },
                    onOpenInBrowser = { url ->
                        vm.openInBrowser(url)
                        navController.navigate(Routes.BROWSER)
                    },
                    onAddRouter = { prefill ->
                        vm.stagePrefillRouter(prefill)
                        navController.navigate(Routes.HOME) {
                            popUpTo(Routes.HOME) { inclusive = true }
                            launchSingleTop = true
                        }
                    },
                )
            }
            composable(Routes.ANTENNAS) {
                AntennasScreen(
                    viewModel = vm,
                    antennas = antennas,
                    onBack = { navController.popBackStack() },
                    onOpenBrowser = { url ->
                        vm.openInBrowser(url)
                        navController.navigate(Routes.BROWSER)
                    },
                )
            }
            composable(Routes.BROWSER) {
                WebBrowserScreen(
                    initialUrl = browserUrl,
                    onBack = { navController.popBackStack() },
                )
            }
            composable(Routes.PORTAL_BUILDER) {
                val activeRouter = routerMgr.selectedRouter ?: routers.firstOrNull()
                PortalBuilderScreen(
                    viewModel = vm,
                    initialConfig = settings.portalConfig,
                    serverUrl = serverState.displayUrl,
                    onBack = { navController.popBackStack() },
                    onPreviewInBrowser = { url ->
                        vm.openInBrowser(url)
                        navController.navigate(Routes.BROWSER)
                    },
                    routerProfiles = if (routerMgr.isConnected) routerMgr.hotspotProfiles else emptyList(),
                    defaultRouterHost = activeRouter?.host ?: "192.168.88.1",
                    defaultRouterApiPort = activeRouter?.apiPort ?: 8728,
                    defaultRouterUser = activeRouter?.username ?: "admin",
                )
            }
            composable(Routes.NETWORK_DIAGNOSTICS) {
                NetworkDiagnosticsScreen(
                    serverUrl = serverState.displayUrl,
                    serverRunning = serverState.status == ServerStatus.RUNNING,
                    dhcpLeaseCount = routerMgr.dhcpLeases.size,
                    onBack = { navController.popBackStack() },
                    onOpenDhcpLeases = { navController.navigate(Routes.ROUTER_MANAGER) },
                )
            }
            composable(Routes.WEB_SITES) {
                WebSitesScreen(
                    viewModel = vm,
                    settings = settings,
                    serverState = serverState,
                    sites = sites,
                    onBack = { navController.popBackStack() },
                    onOpenBrowser = { url ->
                        vm.openInBrowser(url)
                        navController.navigate(Routes.BROWSER)
                    },
                )
            }
            composable(Routes.MORE_ABOUT) { MoreAboutScreen { navController.popBackStack() } }
            composable(Routes.MORE_SERVICES) { MoreServicesScreen { navController.popBackStack() } }
            composable(Routes.MORE_CONTACT) { MoreContactScreen { navController.popBackStack() } }
            composable(Routes.MORE_HELP) { MoreHelpScreen { navController.popBackStack() } }
            composable(Routes.MORE_LEGAL) { MoreLegalScreen { navController.popBackStack() } }
            composable(Routes.MORE_BACKUP) { MoreBackupScreen(vm) { navController.popBackStack() } }
        }
    }

    when (val ai = aiInsight) {
        is AiInsightState.Idle -> Unit
        is AiInsightState.Loading -> AlertDialog(
            onDismissRequest = { vm.dismissAiInsight() },
            title = { Text(ai.title) },
            text = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    CircularProgressIndicator()
                    Spacer(Modifier.width(14.dp))
                    Text("Analyse en cours…")
                }
            },
            confirmButton = { TextButton(onClick = { vm.dismissAiInsight() }) { Text("Fermer") } },
        )
        is AiInsightState.Streaming -> AlertDialog(
            onDismissRequest = { vm.dismissAiInsight() },
            title = { Text(ai.title) },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    Text(ai.text, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { vm.dismissAiInsight() }) { Text("Fermer") } },
        )
        is AiInsightState.Success -> AlertDialog(
            onDismissRequest = { vm.dismissAiInsight() },
            title = { Text(ai.title) },
            text = {
                Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                    Text(ai.text, style = MaterialTheme.typography.bodySmall)
                }
            },
            confirmButton = { TextButton(onClick = { vm.dismissAiInsight() }) { Text("Fermer") } },
        )
        is AiInsightState.Error -> AlertDialog(
            onDismissRequest = { vm.dismissAiInsight() },
            title = { Text(ai.title) },
            text = {
                Text(ai.message, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
            },
            confirmButton = { TextButton(onClick = { vm.dismissAiInsight() }) { Text("Fermer") } },
        )
    }
}
