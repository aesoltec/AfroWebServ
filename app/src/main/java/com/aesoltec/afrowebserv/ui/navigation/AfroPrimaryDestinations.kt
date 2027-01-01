package com.aesoltec.afrowebserv.ui.navigation

import androidx.compose.ui.platform.LocalContext
import androidx.navigation.NavController
import androidx.navigation.NavGraphBuilder
import androidx.navigation.compose.composable
import androidx.navigation.toRoute
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.network.DiagnosticCsvExporter
import com.aesoltec.afrowebserv.data.server.LocalMikhmonServer
import com.aesoltec.afrowebserv.data.server.LocalServerStatus
import com.aesoltec.afrowebserv.ui.home.DashboardUiState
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
import com.aesoltec.afrowebserv.ui.outils.OutilsScreen

internal fun NavGraphBuilder.afroPrimaryDestinations(
    navController: NavController,
    dashboardViewModel: DashboardViewModel,
    dashboardState: DashboardUiState,
    localServerStatus: LocalServerStatus,
    actions: AppDocumentActions,
    onShowAppLockSettings: () -> Unit,
    onNavigateBack: () -> Unit
) {
    composable<HomeRoute> {
        val appContext = LocalContext.current.applicationContext
        HomeScreen(
            uiState = dashboardState,
            localServerStatus = localServerStatus,
            onToggleLocalServer = { enable -> dashboardViewModel.toggleLocalServer(enable) },
            onOpenLocalWeb = { url -> navController.navigate(WebFigRoute(url)) },
            onOpenLocalMikhmon = { site ->
                if (!localServerStatus.isRunning) {
                    LocalMikhmonServer.start(appContext)
                }
                navController.navigate(WebFigRoute(LocalMikhmonServer.mikhmonAdminUrlForInstance(site.name)))
            },
            onOpenServerManager = { navController.navigate(ServerManagerRoute) },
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
            onOpenToolPlugins = { navController.navigate(ToolPluginsRoute) },
            onOpenSecurityAssessment = { navController.navigate(SecurityAssessmentRoute) },
            onOpenDeploymentProvisioning = { navController.navigate(DeploymentProvisioningRoute) },
            onOpenSecureStorage = { navController.navigate(SecureStorageRoute) },
            onOpenSettings = {
                navController.navigate(PlusRoute) {
                    launchSingleTop = true
                }
            },
            onExportHeatmapCsv = {
                actions.onExportCsv(dashboardViewModel.exportHeatmapCsv(), "heatmap-ping-resume.csv")
            },
            onDiscoverMndp = { dashboardViewModel.discoverMikroTikMndp() },
            onDismissMndpDialog = { dashboardViewModel.dismissMndpDialog() },
            onOpenAfroBox = { site -> navController.navigate(AfroBoxRoute(site.id)) },
            onOpenWebFig = { ip -> navController.navigate(WebFigRoute(ip)) },
            onOpenScanner = { navController.navigate(ScannerRoute) },
            onOpenWizard = { navController.navigate(WizardRoute()) },
            onOpenHealth = { site -> navController.navigate(RouterHealthRoute(site.id)) },
            onAddZip = {
                actions.onImportZip { stream -> dashboardViewModel.importFromZip(stream) }
            },
            onBackupVault = { pwd ->
                actions.onBackupVault(pwd, "afrowebserv-routeurs.aws") {
                    dashboardViewModel.exportSitesJson()
                }
            },
            onRestoreVault = { pwd ->
                actions.onRestoreVault(pwd) { jsonStr -> dashboardViewModel.importFromJson(jsonStr) }
            },
            onKeepAlive = actions.onRequestBatteryExemption,
            onSaveSite = { updatedSite -> dashboardViewModel.addOrUpdateSite(updatedSite) },
            onRenameSite = { id, newName -> dashboardViewModel.renameSite(id, newName) },
            onDeleteSite = { id -> dashboardViewModel.deleteSite(id) },
            onLoadExistingTickets = { dashboardViewModel.loadExistingRouterTickets() },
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
            onClearBanner = { dashboardViewModel.clearBanner() }
        )
    }

    composable<OutilsRoute> {
        val appContext = LocalContext.current.applicationContext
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
                val csv = DiagnosticCsvExporter.buildUnifiedReportCsv(
                    context = appContext,
                    heatmapNodes = dashboardState.heatmapNodes,
                    deviceIpInfo = dashboardState.deviceIpInfo
                )
                actions.onExportCsv(csv, "rapport-diagnostic-complet.csv")
            },
            onOpenScriptRunner = { navController.navigate(ScriptRunnerRoute(fallbackSite().id)) },
            onOpenFleetDeploy = { navController.navigate(FleetDeployRoute) },
            onOpenSnmpMonitor = { navController.navigate(SnmpMonitorRoute()) },
            onOpenAppLockSettings = onShowAppLockSettings,
            onOpenFieldLog = { navController.navigate(FieldLogRoute) },
            onOpenSecureStorage = { navController.navigate(SecureStorageRoute) },
            onOpenThermalPrinter = { navController.navigate(ThermalPrinterRoute(0)) },
            onOpenExpertAdvisor = { navController.navigate(ExpertAdvisorRoute(fallbackSite().id)) },
            onOpenToolPlugins = { navController.navigate(ToolPluginsRoute) },
            onOpenDeploymentProvisioning = { navController.navigate(DeploymentProvisioningRoute) },
            onOpenToolPluginsHelp = { navController.navigate(HelpRoute) },
            onOpenMission = { navController.navigate(MissionRoute) }
        )
    }

    composable<PlusRoute> {
        PlusHubScreen(
            onOpenServerManager = { navController.navigate(ServerManagerRoute) },
            onOpenToolPlugins = { navController.navigate(ToolPluginsRoute) },
            onOpenSecurityAssessment = { navController.navigate(SecurityAssessmentRoute) },
            onOpenSecureStorage = { navController.navigate(SecureStorageRoute) },
            onOpenAppLockSettings = onShowAppLockSettings,
            onOpenApropos = { navController.navigate(MoreDetailRoute("apropos")) },
            onOpenServices = { navController.navigate(MoreDetailRoute("services")) },
            onOpenContact = { navController.navigate(MoreDetailRoute("contact")) },
            onOpenFaq = { navController.navigate(MoreDetailRoute("faq")) },
            onOpenToolPluginsHelp = { navController.navigate(HelpRoute) },
            onOpenLicence = { navController.navigate(MoreDetailRoute("licence")) },
            onOpenCharte = { navController.navigate(MoreDetailRoute("charte")) },
            onOpenLibres = { navController.navigate(MoreDetailRoute("libres")) },
            onOpenMission = { navController.navigate(MissionRoute) }
        )
    }

    composable<MissionRoute> {
        MissionScreen(
            onNavigateBack = onNavigateBack,
            onExportMarkdown = actions.onExportText,
            onImportMarkdown = actions.onImportMarkdown
        )
    }

    composable<MoreDetailRoute> { backStackEntry ->
        val route = backStackEntry.toRoute<MoreDetailRoute>()
        when (route.page) {
            "apropos" -> AProposScreen(onNavigateBack = onNavigateBack)
            "services" -> ServicesScreen(onNavigateBack = onNavigateBack)
            "contact" -> ContactScreen(onNavigateBack = onNavigateBack)
            "faq" -> FaqScreen(onNavigateBack = onNavigateBack)
            "licence" -> LicenceScreen(onNavigateBack = onNavigateBack)
            "charte" -> CharteScreen(onNavigateBack = onNavigateBack)
            "libres" -> LibresScreen(onNavigateBack = onNavigateBack)
            else -> AProposScreen(onNavigateBack = onNavigateBack)
        }
    }
}
