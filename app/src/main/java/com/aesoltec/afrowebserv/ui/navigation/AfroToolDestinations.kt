package com.aesoltec.afrowebserv.ui.navigation

import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.ui.afrobox.AfroBoxScreen
import com.aesoltec.afrowebserv.ui.antennes.AntennaAlignmentScreen
import com.aesoltec.afrowebserv.ui.antennes.AntennesScreen
import com.aesoltec.afrowebserv.ui.browser.WebFigScreen
import com.aesoltec.afrowebserv.ui.health.RouterHealthScreen
import com.aesoltec.afrowebserv.ui.home.DashboardUiState
import com.aesoltec.afrowebserv.ui.home.DashboardViewModel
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
import com.aesoltec.afrowebserv.ui.printer.ThermalPrinterScreen
import com.aesoltec.afrowebserv.ui.scanner.ScannerScreen
import com.aesoltec.afrowebserv.ui.security.SecurityAssessmentScreen
import com.aesoltec.afrowebserv.ui.server.ServerManagerScreen
import com.aesoltec.afrowebserv.ui.snmp.SnmpMonitorScreen
import com.aesoltec.afrowebserv.ui.storage.SecureStorageScreen
import com.aesoltec.afrowebserv.ui.telemetry.FieldLogScreen
import com.aesoltec.afrowebserv.ui.tools.DeploymentProvisioningScreen
import com.aesoltec.afrowebserv.ui.tools.HelpScreen
import com.aesoltec.afrowebserv.ui.tools.ToolPluginsScreen
import com.aesoltec.afrowebserv.ui.wizard.WizardScreen

internal fun NavGraphBuilder.afroToolDestinations(
    navController: NavController,
    dashboardViewModel: DashboardViewModel,
    dashboardState: DashboardUiState,
    actions: AppDocumentActions,
    onNavigateBack: () -> Unit
) {
    fun siteFor(siteId: String, defaultName: String = "MikroTik"): MikhmonSite =
        resolveSiteForRoute(
            siteId = siteId,
            sites = dashboardState.sites,
            selectedSite = dashboardState.selectedSite,
            gatewayIp = dashboardState.deviceIpInfo?.gatewayIp,
            defaultName = defaultName
        )

    composable<WizardRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<WizardRoute>()
        WizardScreen(
            initialIp = route.initialIp,
            initialName = route.initialName,
            onNavigateBack = onNavigateBack,
            onExportScriptRsc = { rscText ->
                actions.onExportText(rscText, "config-mikrotik.rsc")
            },
            onExportPortalZip = { zipBytes ->
                actions.onExportZip(zipBytes, "pages-hotspot.zip")
            }
        )
    }

    composable<ScannerRoute> {
        ScannerScreen(
            onNavigateBack = onNavigateBack,
            onOpenWeb = { url -> navController.navigate(WebFigRoute(url)) },
            onExportFile = actions.onExportText,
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
                actions.onShowToast("$suggestedName ($ip) ajouté au tableau de bord")
            }
        )
    }

    composable<PortScannerRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<PortScannerRoute>()
        SubnetPortScannerScreen(
            initialTarget = route.initialTarget,
            onNavigateBack = onNavigateBack,
            onOpenWeb = { url -> navController.navigate(WebFigRoute(url)) },
            onExportCsv = actions.onExportCsv,
            onExportJson = actions.onExportJson
        )
    }

    composable<SpeedTestRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<SpeedTestRoute>()
        SpeedTestScreen(
            initialHost = route.initialHost,
            onNavigateBack = onNavigateBack,
            onExportCsv = actions.onExportCsv,
            onExportJson = actions.onExportJson
        )
    }

    composable<AntennesRoute> {
        AntennesScreen(
            onNavigateBack = onNavigateBack,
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
            onNavigateBack = onNavigateBack,
            onExportCsv = actions.onExportCsv,
            onExportJson = actions.onExportJson
        )
    }

    composable<ServerManagerRoute> {
        ServerManagerScreen(
            onNavigateBack = onNavigateBack,
            onOpenUrl = { url -> navController.navigate(WebFigRoute(url)) },
            onImportZip = {
                actions.onImportZip { stream -> dashboardViewModel.importFromZip(stream) }
            }
        )
    }

    composable<WebFigRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<WebFigRoute>()
        WebFigScreen(
            initialUrl = route.url,
            onClose = onNavigateBack
        )
    }

    composable<AfroBoxRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<AfroBoxRoute>()
        val site = siteFor(route.siteId)
        AfroBoxScreen(
            site = site,
            onNavigateBack = onNavigateBack,
            onOpenHealth = { navController.navigate(RouterHealthRoute(site.id)) },
            onOpenMultiWan = { navController.navigate(MultiWanRoute(site.id)) },
            onOpenThermalPrinter = { navController.navigate(ThermalPrinterRoute(0)) },
            onExportCsv = actions.onExportCsv
        )
    }

    composable<RouterHealthRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<RouterHealthRoute>()
        RouterHealthScreen(
            site = siteFor(route.siteId, defaultName = "Passerelle / Équipement"),
            onNavigateBack = onNavigateBack,
            onExportCsv = actions.onExportCsv,
            onExportJson = actions.onExportJson
        )
    }

    composable<SecurityAuditRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<SecurityAuditRoute>()
        SecurityAuditScreen(
            site = siteFor(route.siteId),
            onNavigateBack = onNavigateBack
        )
    }

    composable<SecurityAssessmentRoute> {
        SecurityAssessmentScreen(
            onNavigateBack = onNavigateBack,
            onExportCsv = actions.onExportCsv,
            onExportTxt = actions.onExportText,
            onExportJson = actions.onExportJson
        )
    }

    composable<BackupsTerminalRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<BackupsTerminalRoute>()
        BackupsTerminalScreen(
            site = siteFor(route.siteId),
            onNavigateBack = onNavigateBack,
            onExportJson = actions.onExportJson,
            onExportCsv = actions.onExportCsv
        )
    }

    composable<NetworkDiagRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<NetworkDiagRoute>()
        NetworkDiagnosticsScreen(
            site = siteFor(route.siteId, defaultName = "Passerelle / Équipement"),
            onNavigateBack = onNavigateBack,
            onExportCsv = actions.onExportCsv
        )
    }

    composable<SubnetVlanRoute> {
        SubnetVlanScreen(
            onNavigateBack = onNavigateBack,
            onExportScript = actions.onExportText
        )
    }

    composable<SwissKnifeRoute> {
        NetworkSwissKnifeScreen(
            onNavigateBack = onNavigateBack
        )
    }

    composable<ScriptRunnerRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<ScriptRunnerRoute>()
        val site = siteFor(route.siteId)
        ScriptRunnerScreen(
            site = site,
            allSites = dashboardState.sites.ifEmpty { listOf(site) },
            onNavigateBack = onNavigateBack,
            onExportScript = actions.onExportText
        )
    }

    composable<MultiWanRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<MultiWanRoute>()
        val site = siteFor(route.siteId)
        MultiWanScreen(
            site = site,
            allSites = dashboardState.sites.ifEmpty { listOf(site) },
            onNavigateBack = onNavigateBack,
            onExportScript = actions.onExportText,
            onOpenProbeConfig = { navController.navigate(WanProbeConfigRoute(site.id)) },
            onOpenAlertRules = { navController.navigate(WanAlertRulesRoute(site.id)) },
            onOpenFailoverLog = { navController.navigate(WanFailoverLogRoute(site.id)) }
        )
    }

    composable<WanProbeConfigRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<WanProbeConfigRoute>()
        WanProbeConfigScreen(
            site = siteFor(route.siteId),
            onNavigateBack = onNavigateBack,
            onExportScript = actions.onExportText
        )
    }

    composable<WanAlertRulesRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<WanAlertRulesRoute>()
        WanAlertRulesScreen(
            site = siteFor(route.siteId),
            onNavigateBack = onNavigateBack
        )
    }

    composable<WanFailoverLogRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<WanFailoverLogRoute>()
        WanFailoverLogScreen(
            site = siteFor(route.siteId),
            onNavigateBack = onNavigateBack,
            onExportCsv = actions.onExportCsv
        )
    }

    composable<FleetDeployRoute> {
        FleetDeployScreen(onNavigateBack = onNavigateBack)
    }

    composable<SnmpMonitorRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<SnmpMonitorRoute>()
        SnmpMonitorScreen(
            initialHost = route.initialHost,
            onNavigateBack = onNavigateBack,
            onExportCsv = actions.onExportCsv
        )
    }

    composable<FieldLogRoute> {
        FieldLogScreen(
            onNavigateBack = onNavigateBack,
            onExportJson = actions.onExportJson,
            onExportCsv = actions.onExportCsv
        )
    }

    composable<SecureStorageRoute> {
        SecureStorageScreen(onNavigateBack = onNavigateBack)
    }

    composable<ThermalPrinterRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<ThermalPrinterRoute>()
        ThermalPrinterScreen(
            initialTab = route.initialTab,
            onNavigateBack = onNavigateBack
        )
    }

    composable<ExpertAdvisorRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<ExpertAdvisorRoute>()
        RouterExpertAdvisorScreen(
            initialSiteId = route.siteId,
            onNavigateBack = onNavigateBack
        )
    }

    composable<ToolPluginsRoute> {
        ToolPluginsScreen(
            onNavigateBack = onNavigateBack,
            onOpenHelp = { navController.navigate(HelpRoute) },
            onShowToast = actions.onShowToast
        )
    }

    composable<DeploymentProvisioningRoute> {
        DeploymentProvisioningScreen(
            onNavigateBack = onNavigateBack,
            onOpenToolCatalog = {
                navController.navigate(ToolPluginsRoute) {
                    launchSingleTop = true
                }
            },
            onOpenHelp = {
                navController.navigate(HelpRoute) {
                    launchSingleTop = true
                }
            },
            onOpenServerManager = {
                navController.navigate(ServerManagerRoute) {
                    launchSingleTop = true
                }
            }
        )
    }

    composable<HelpRoute> {
        HelpScreen(
            onNavigateBack = onNavigateBack,
            onOpenToolCatalog = {
                navController.navigate(ToolPluginsRoute) {
                    launchSingleTop = true
                }
            }
        )
    }
}
