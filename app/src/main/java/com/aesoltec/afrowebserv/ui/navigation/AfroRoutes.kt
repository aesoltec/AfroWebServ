package com.aesoltec.afrowebserv.ui.navigation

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
@Serializable object ToolPluginsRoute
@Serializable object DeploymentProvisioningRoute
@Serializable object HelpRoute
@Serializable object MissionRoute
@Serializable data class MoreDetailRoute(val page: String)
