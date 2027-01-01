package com.aesoltec.afrowebserv.ui.navigation

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.Settings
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination.Companion.hasRoute
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.ui.home.DashboardViewModel
import com.aesoltec.afrowebserv.ui.security.SecurityLockSettingsDialog
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette
import java.io.InputStream

/**
 * Typed callbacks connecting Compose navigation destinations to Activity-scoped
 * document pickers and system settings without leaking a ViewModel reference.
 */
class AppDocumentActions(
    val onExportText: (content: String, filename: String) -> Unit,
    val onExportCsv: (csv: String, filename: String) -> Unit,
    val onExportJson: (json: String, filename: String) -> Unit,
    val onExportZip: (zipBytes: ByteArray, filename: String) -> Unit,
    val onImportZip: (onStream: (InputStream) -> Int) -> Unit,
    val onBackupVault: (password: String, filename: String, exportSitesJson: () -> String) -> Unit,
    val onRestoreVault: (password: String, importSitesJson: (String) -> Int) -> Unit,
    val onImportMarkdown: (onLoaded: (InputStream) -> Unit) -> Unit,
    val onRequestBatteryExemption: () -> Unit,
    val onShowToast: (message: String) -> Unit
)

private val TabBackStackSaver = listSaver<TopLevelTabBackStack, String>(
    save = { stack -> stack.snapshot().map { it.name } },
    restore = { saved ->
        TopLevelTabBackStack().apply {
            saved.forEach { name ->
                runCatching { TopLevelTabKey.valueOf(name) }.getOrNull()?.let { visit(it) }
            }
        }
    }
)

internal fun resolveSiteForRoute(
    siteId: String,
    sites: List<MikhmonSite>,
    selectedSite: MikhmonSite?,
    gatewayIp: String?,
    defaultName: String
): MikhmonSite =
    sites.firstOrNull { it.id == siteId }
        ?: selectedSite
        ?: MikhmonSite(
            id = "default",
            name = defaultName,
            ip = gatewayIp.orEmpty()
        )

@Composable
fun AfroNavShell(
    actions: AppDocumentActions,
    dashboardViewModel: DashboardViewModel = viewModel()
) {
    val navController = rememberNavController()
    val dashboardState by dashboardViewModel.uiState.collectAsStateWithLifecycle()
    val localServerStatus by dashboardViewModel.localServerStatus.collectAsStateWithLifecycle()
    val navBackStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = navBackStackEntry?.destination
    var showAppLockSettings by remember { mutableStateOf(false) }

    val isTopLevelTab = currentDestination == null ||
        currentDestination.hasRoute<HomeRoute>() ||
        currentDestination.hasRoute<OutilsRoute>() ||
        currentDestination.hasRoute<PlusRoute>()

    val tabBackStack = rememberSaveable(saver = TabBackStackSaver) { TopLevelTabBackStack() }
    var canPopTopTab by remember(tabBackStack) { mutableStateOf(tabBackStack.canGoBack) }

    fun routeForTab(tab: TopLevelTabKey): Any = when (tab) {
        TopLevelTabKey.HOME -> HomeRoute
        TopLevelTabKey.OUTILS -> OutilsRoute
        TopLevelTabKey.PLUS -> PlusRoute
    }

    fun navigateNavToTab(route: Any) {
        navController.navigate(route) {
            popUpTo(navController.graph.findStartDestination().id) {
                saveState = true
            }
            launchSingleTop = true
            restoreState = true
        }
    }

    fun navigateToTopTab(tab: TopLevelTabKey) {
        tabBackStack.visit(tab)
        canPopTopTab = tabBackStack.canGoBack
        navigateNavToTab(routeForTab(tab))
    }

    fun safeNavigateBack() {
        val currentEntry = navController.currentBackStackEntry ?: return
        if (currentEntry.lifecycle.currentState.isAtLeast(Lifecycle.State.RESUMED) &&
            navController.previousBackStackEntry != null
        ) {
            navController.popBackStack()
        }
    }

    BackHandler(enabled = isTopLevelTab && canPopTopTab) {
        val previousTab = tabBackStack.pop()
        canPopTopTab = tabBackStack.canGoBack
        if (previousTab != null) {
            navigateNavToTab(routeForTab(previousTab))
        }
    }

    val palette = LocalAfroPalette.current
    val navItems = listOf(
        Triple(TopLevelTabKey.HOME, "Accueil", Icons.Default.Home),
        Triple(TopLevelTabKey.OUTILS, "Outils", Icons.Default.Build),
        Triple(TopLevelTabKey.PLUS, "Paramètres", Icons.Default.Settings)
    )

    fun isTabSelected(tab: TopLevelTabKey): Boolean = when (tab) {
        TopLevelTabKey.HOME -> currentDestination?.hasRoute<HomeRoute>() ?: true
        TopLevelTabKey.OUTILS -> currentDestination?.hasRoute<OutilsRoute>() == true
        TopLevelTabKey.PLUS -> currentDestination?.hasRoute<PlusRoute>() == true
    }

    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        val useNavRail = maxWidth >= 600.dp

        Scaffold(
            containerColor = palette.background,
            contentWindowInsets = WindowInsets(0),
            bottomBar = {
                if (isTopLevelTab && !useNavRail) {
                    NavigationBar(
                        containerColor = palette.navBarContainer,
                        contentColor = palette.primary,
                        modifier = Modifier.windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        navItems.forEach { (tab, label, icon) ->
                            val selected = isTabSelected(tab)
                            NavigationBarItem(
                                selected = selected,
                                onClick = { navigateToTopTab(tab) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = {
                                    Text(
                                        label,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal
                                    )
                                },
                                colors = NavigationBarItemDefaults.colors(
                                    selectedIconColor = palette.primary,
                                    selectedTextColor = palette.primary,
                                    unselectedIconColor = palette.textMuted,
                                    unselectedTextColor = palette.textMuted,
                                    indicatorColor = palette.primaryContainer
                                )
                            )
                        }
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
                        containerColor = palette.navBarContainer,
                        modifier = Modifier
                            .fillMaxHeight()
                            .statusBarsPadding()
                            .windowInsetsPadding(WindowInsets.navigationBars)
                    ) {
                        Spacer(modifier = Modifier.weight(1f))
                        navItems.forEach { (tab, label, icon) ->
                            NavigationRailItem(
                                selected = isTabSelected(tab),
                                onClick = { navigateToTopTab(tab) },
                                icon = { Icon(icon, contentDescription = label) },
                                label = { Text(label) },
                                colors = NavigationRailItemDefaults.colors(
                                    selectedIconColor = palette.primary,
                                    selectedTextColor = palette.primary,
                                    unselectedIconColor = palette.textMuted,
                                    unselectedTextColor = palette.textMuted,
                                    indicatorColor = palette.primaryContainer
                                )
                            )
                        }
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
                        afroPrimaryDestinations(
                            navController = navController,
                            dashboardViewModel = dashboardViewModel,
                            dashboardState = dashboardState,
                            localServerStatus = localServerStatus,
                            actions = actions,
                            onShowAppLockSettings = { showAppLockSettings = true },
                            onNavigateBack = { safeNavigateBack() }
                        )
                        afroToolDestinations(
                            navController = navController,
                            dashboardViewModel = dashboardViewModel,
                            dashboardState = dashboardState,
                            actions = actions,
                            onNavigateBack = { safeNavigateBack() }
                        )
                    }
                }
            }
        }
        if (showAppLockSettings) {
            SecurityLockSettingsDialog(onDismiss = { showAppLockSettings = false })
        }
    }
}
