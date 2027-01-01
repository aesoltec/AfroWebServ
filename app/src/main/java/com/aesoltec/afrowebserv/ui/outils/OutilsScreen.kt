package com.aesoltec.afrowebserv.ui.outils

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.MonitorHeart
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette
import java.util.Locale

enum class ToolCategoryId(
    val shortLabel: String,
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val accentColor: Color
) {
    DIAGNOSTIC(
        shortLabel = "Diagnostic",
        title = "Diagnostic & Mesure Réseau",
        subtitle = "DNS, SSL, traceroute, débit, jitter & rapports CSV",
        icon = Icons.Default.Speed,
        accentColor = AfroInfo
    ),
    DISCOVERY(
        shortLabel = "Scan & IP",
        title = "Découverte IP, Ports & VLAN",
        subtitle = "Scanner LAN, carte DHCP/Rogue, ports TCP & VLSM",
        icon = Icons.Default.Radar,
        accentColor = AfroGreenPrimary
    ),
    RADIO(
        shortLabel = "Radio & Wi-Fi",
        title = "Antennes, Radio & Points d'Accès",
        subtitle = "Pointage acoustique, oscilloscope RF & guides multi-marques",
        icon = Icons.Default.Wifi,
        accentColor = AfroOrange
    ),
    SUPERVISION(
        shortLabel = "Supervision",
        title = "Supervision NOC & Multi-WAN",
        subtitle = "SNMP multi-équipements, sondes FAI, alertes & failover",
        icon = Icons.Default.MonitorHeart,
        accentColor = Color(0xFF0E7490)
    ),
    MIKROTIK(
        shortLabel = "MikroTik",
        title = "Administration MikroTik & Serveur",
        subtitle = "RouterOS, Mikhmon, WebFig, AfroBox, scripts & flotte",
        icon = Icons.Default.Router,
        accentColor = AfroPurple
    ),
    SECURITY(
        shortLabel = "Sécurité & Coffre",
        title = "Sécurité, Coffres & Sauvegardes",
        subtitle = "Base Room chiffrée, audits, backups auto & verrouillage PIN",
        icon = Icons.Default.Security,
        accentColor = Color(0xFFB71C1C)
    ),
    FIELD(
        shortLabel = "Terrain & Suivi",
        title = "Terrain, Journaux & Suivi Chantier",
        subtitle = "Télémétrie hors-ligne Room, synchro & feuille de route",
        icon = Icons.Default.Storage,
        accentColor = AfroSuccess
    )
}

private data class CategorizedToolItem(
    val category: ToolCategoryId,
    val title: String,
    val subtitle: String,
    val color: Color,
    val icon: ImageVector,
    val testTag: String,
    val keywords: String = "",
    val onClick: () -> Unit
)

@Composable
fun OutilsScreen(
    onOpenServerManager: () -> Unit,
    onOpenWizard: () -> Unit,
    onOpenMultiWan: () -> Unit = {},
    onOpenWanProbes: () -> Unit = {},
    onOpenWanAlerts: () -> Unit = {},
    onOpenFailoverLog: () -> Unit = {},
    onOpenWebFig: () -> Unit,
    onOpenAfroBox: () -> Unit,
    onOpenHealth: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenPortScanner: () -> Unit = {},
    onOpenAntennes: () -> Unit,
    onOpenAntennaAlignment: () -> Unit = {},
    onOpenSecurityAudit: () -> Unit = {},
    onOpenSecurityAssessment: () -> Unit = {},
    onOpenBackupsTerminal: () -> Unit = {},
    onOpenNetworkDiag: () -> Unit = {},
    onOpenSubnetVlan: () -> Unit = {},
    onOpenSpeedTest: () -> Unit = {},
    onOpenSwissKnife: () -> Unit = {},
    onExportDiagnosticReportCsv: () -> Unit = {},
    onOpenScriptRunner: () -> Unit = {},
    onOpenFleetDeploy: () -> Unit = {},
    onOpenSnmpMonitor: () -> Unit = {},
    onOpenAppLockSettings: () -> Unit = {},
    onOpenFieldLog: () -> Unit = {},
    onOpenSecureStorage: () -> Unit = {},
    onOpenThermalPrinter: () -> Unit = {},
    onOpenExpertAdvisor: () -> Unit = {},
    onOpenToolPlugins: () -> Unit = {},
    onOpenDeploymentProvisioning: () -> Unit = {},
    onOpenToolPluginsHelp: () -> Unit = {},
    onOpenMission: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var searchQuery by remember { mutableStateOf("") }
    var selectedCategory by remember { mutableStateOf<ToolCategoryId?>(null) }
    val expandedState = remember {
        mutableStateMapOf<ToolCategoryId, Boolean>().apply {
            ToolCategoryId.entries.forEach { put(it, true) }
        }
    }

    val allTools = remember(
        onOpenServerManager,
        onOpenWizard,
        onOpenMultiWan,
        onOpenWanProbes,
        onOpenWanAlerts,
        onOpenFailoverLog,
        onOpenWebFig,
        onOpenAfroBox,
        onOpenHealth,
        onOpenScanner,
        onOpenPortScanner,
        onOpenAntennes,
        onOpenAntennaAlignment,
        onOpenSecurityAudit,
        onOpenSecurityAssessment,
        onOpenBackupsTerminal,
        onOpenNetworkDiag,
        onOpenSubnetVlan,
        onOpenSpeedTest,
        onOpenSwissKnife,
        onExportDiagnosticReportCsv,
        onOpenScriptRunner,
        onOpenFleetDeploy,
        onOpenSnmpMonitor,
        onOpenAppLockSettings,
        onOpenFieldLog,
        onOpenSecureStorage,
        onOpenThermalPrinter,
        onOpenExpertAdvisor,
        onOpenToolPlugins,
        onOpenDeploymentProvisioning,
        onOpenToolPluginsHelp,
        onOpenMission
    ) {
        listOf(
            // 1. DIAGNOSTIC & MESURE RÉSEAU
            CategorizedToolItem(
                category = ToolCategoryId.DIAGNOSTIC,
                title = "Profils d'Outils Dynamiques (JSON · Natif · ARM64 · SSH)",
                subtitle = "Catalogue modulaire : HTTP/TLS & Cookies · TCP/DNS · Audits SGBD & Linux/AD via SSH · Historique Room & PDF",
                color = AfroGreenPrimary,
                icon = Icons.Default.Terminal,
                testTag = "tool_dynamic_plugins",
                keywords = "plugin json outil ssh arm64 okhttp tls cookies sgbd sql ad pdf",
                onClick = onOpenToolPlugins
            ),
            CategorizedToolItem(
                category = ToolCategoryId.DIAGNOSTIC,
                title = "Couteau Suisse IT (DNS · SSL · TCP · WHOIS · ARP)",
                subtitle = "Résolution DNS & propagation · Certificats TLS/HTTP · Client TCP · OUI MAC · Interfaces & Mémento RJ45/PoE",
                color = AfroGreenPrimary,
                icon = Icons.Default.Build,
                testTag = "tool_swiss_knife",
                keywords = "dns ssl tls whois tcp arp rj45 poe",
                onClick = onOpenSwissKnife
            ),
            CategorizedToolItem(
                category = ToolCategoryId.DIAGNOSTIC,
                title = "Test de Débit, Jitter & Courbes",
                subtitle = "Download / Upload Mbps · Bandwidth-Test MikroTik · Jitter RFC 3550 · Pertes · CSV",
                color = AfroInfo,
                icon = Icons.Default.Speed,
                testTag = "tool_speed_test",
                keywords = "debit speedtest bandwidth mikrotik jitter mbps",
                onClick = onOpenSpeedTest
            ),
            CategorizedToolItem(
                category = ToolCategoryId.DIAGNOSTIC,
                title = "Packet Tracer & Wake-on-LAN",
                subtitle = "Traceroute mobile ou routeur · Matrice ports TCP · Magic Packet & découverte ARP LAN",
                color = AfroInfo,
                icon = Icons.Default.Route,
                testTag = "tool_network_diag",
                keywords = "traceroute ping wol wake on lan arp",
                onClick = onOpenNetworkDiag
            ),
            CategorizedToolItem(
                category = ToolCategoryId.DIAGNOSTIC,
                title = "Exporter Rapport Diagnostic (CSV)",
                subtitle = "Compilation CSV : Heatmap Ping · Scan Ports · Tests Débit · Alignement Antennes",
                color = AfroSuccess,
                icon = Icons.Default.Download,
                testTag = "tool_export_diag_csv",
                keywords = "csv export rapport",
                onClick = onExportDiagnosticReportCsv
            ),

            // 2. DÉCOUVERTE IP, PORTS & VLAN
            CategorizedToolItem(
                category = ToolCategoryId.DISCOVERY,
                title = "Scanner Réseau IP, Carte DHCP & Historique",
                subtitle = "Balayage IP · Carte virtuelle & détection Rogue DHCP · Wi-Fi direct · Historique Room",
                color = AfroGreenPrimary,
                icon = Icons.Default.Radar,
                testTag = "tool_scanner",
                keywords = "scanner ip dhcp rogue map carte wifi oui",
                onClick = onOpenScanner
            ),
            CategorizedToolItem(
                category = ToolCategoryId.DISCOVERY,
                title = "Scanner Ports TCP, Bannières & ARP",
                subtitle = "Audit CIDR ou hôtes ARP · Serveurs/AD/DB · Bannières HTTP/SSH/FTP · CSV/JSON",
                color = AfroInfo,
                icon = Icons.Default.Lan,
                testTag = "tool_port_scanner",
                keywords = "port tcp banniere cidr arp ssh http",
                onClick = onOpenPortScanner
            ),
            CategorizedToolItem(
                category = ToolCategoryId.DISCOVERY,
                title = "Calculateur VLAN & Sous-réseaux (VLSM)",
                subtitle = "CIDR · Masque binaire · Découpage VLSM · Export MikroTik, Cisco IOS, Linux & EdgeOS",
                color = AfroGreenPrimary,
                icon = Icons.Default.AccountTree,
                testTag = "tool_subnet_vlan",
                keywords = "vlan cidr vlsm subnet masque",
                onClick = onOpenSubnetVlan
            ),

            // 3. ANTENNES, RADIO & POINTS D'ACCÈS
            CategorizedToolItem(
                category = ToolCategoryId.RADIO,
                title = "Antennes & Points d'accès Multi-Marques",
                subtitle = "Ubiquiti · MikroTik · TP-Link · Cambium · Cudy · Grandstream · Teltonika · OpenWrt",
                color = AfroOrange,
                icon = Icons.Default.Wifi,
                testTag = "tool_antennes",
                keywords = "antenne ap ubiquiti mikrotik cambium tplink wifi",
                onClick = onOpenAntennes
            ),
            CategorizedToolItem(
                category = ToolCategoryId.RADIO,
                title = "Alignement Antenne & Bip Audio",
                subtitle = "Wi-Fi terrain / CPE SNMP universel / RouterOS · Oscilloscope dBm · Retour acoustique & CSV",
                color = AfroGreenPrimary,
                icon = Icons.Default.GraphicEq,
                testTag = "tool_antenna_alignment",
                keywords = "alignement rssi snr ccq bip oscilloscope",
                onClick = onOpenAntennaAlignment
            ),

            // 4. SUPERVISION NOC & MULTI-WAN
            CategorizedToolItem(
                category = ToolCategoryId.SUPERVISION,
                title = "Santé & Supervision Multi-Protocoles",
                subtitle = "SNMPv2c universel · Sonde IP/HTTP · CPU/RAM & Graphes Latence en direct",
                color = AfroSuccess,
                icon = Icons.Default.Speed,
                testTag = "tool_health",
                keywords = "sante cpu ram latence snmp",
                onClick = onOpenHealth
            ),
            CategorizedToolItem(
                category = ToolCategoryId.SUPERVISION,
                title = "Supervision SNMP Multi-Équipements",
                subtitle = "Parc routeurs & switches (SNMPv1/v2c) · Découverte LAN · CPU, RAM & débit 64 bits Rx/Tx",
                color = AfroInfo,
                icon = Icons.Default.Hub,
                testTag = "tool_snmp_monitor",
                keywords = "snmp switch routeur mib rx tx bande passante",
                onClick = onOpenSnmpMonitor
            ),
            CategorizedToolItem(
                category = ToolCategoryId.SUPERVISION,
                title = "Multi-WAN, Load Balancing & Failover",
                subtitle = "Combiner 2–3 FAI (PCC/ECMP/NTH) · Graphes débit live · QoS & Bascule backup",
                color = Color(0xFF0E7490),
                icon = Icons.AutoMirrored.Filled.AltRoute,
                testTag = "tool_multi_wan",
                keywords = "multiwan pcc ecmp failover fai qos",
                onClick = onOpenMultiWan
            ),
            CategorizedToolItem(
                category = ToolCategoryId.SUPERVISION,
                title = "Sondes ICMP & DNS Pré-Panne WAN",
                subtitle = "Ping passerelle/IP & résolution DNS :53 · Seuils latence/pertes · Netwatch .rsc",
                color = AfroGreenPrimary,
                icon = Icons.Default.Radar,
                testTag = "tool_wan_probes",
                keywords = "sonde netwatch dns wan icmp",
                onClick = onOpenWanProbes
            ),
            CategorizedToolItem(
                category = ToolCategoryId.SUPERVISION,
                title = "Règles d'Alerte & Notifications Failover",
                subtitle = "Alertes coupure WAN -> backup · Pré-panne · Notifications Android & Webhook",
                color = AfroOrange,
                icon = Icons.Default.NotificationsActive,
                testTag = "tool_wan_alerts",
                keywords = "alerte notification webhook failover",
                onClick = onOpenWanAlerts
            ),
            CategorizedToolItem(
                category = ToolCategoryId.SUPERVISION,
                title = "Journal Bascules & Failover WAN",
                subtitle = "Historique switchover WAN1/WAN2 · Horodatage rétablissement · Export CSV",
                color = Color(0xFF0E7490),
                icon = Icons.Default.History,
                testTag = "tool_wan_failover_log",
                keywords = "journal failover switchover wan",
                onClick = onOpenFailoverLog
            ),

            // 5. ADMINISTRATION MIKROTIK & SERVEUR
            CategorizedToolItem(
                category = ToolCategoryId.MIKROTIK,
                title = "Serveur Web Local (AWebServer)",
                subtitle = "127.0.0.1 / Wi-Fi LAN · Explorateur htdocs · Éditeur · Journaux HTTP",
                color = AfroGreenPrimary,
                icon = Icons.Default.Dns,
                testTag = "tool_server_manager",
                keywords = "php serveur local mikhmon htdocs http",
                onClick = onOpenServerManager
            ),
            CategorizedToolItem(
                category = ToolCategoryId.MIKROTIK,
                title = "Configurer un MikroTik (Assistant)",
                subtitle = "Assistant Hotspot · PPPoE · Pages de connexion · Script .rsc",
                color = AfroGreenPrimary,
                icon = Icons.Default.Settings,
                testTag = "tool_wizard",
                keywords = "wizard assistant mikrotik rsc pppoe hotspot",
                onClick = onOpenWizard
            ),
            CategorizedToolItem(
                category = ToolCategoryId.MIKROTIK,
                title = "Interface Web Administration / WebFig",
                subtitle = "Ouvrir l'interface web de votre routeur ou équipement (HTTP/HTTPS)",
                color = AfroInfo,
                icon = Icons.Default.Language,
                testTag = "tool_webfig",
                keywords = "webfig navigateur https routeros",
                onClick = onOpenWebFig
            ),
            CategorizedToolItem(
                category = ToolCategoryId.MIKROTIK,
                title = "AfroBox",
                subtitle = "Tableaux de gestion rapide · Utilisateurs connectés · Impression",
                color = AfroPurple,
                icon = Icons.Default.TableChart,
                testTag = "tool_afrobox",
                keywords = "afrobox tickets hotspot impression baux",
                onClick = onOpenAfroBox
            ),
            CategorizedToolItem(
                category = ToolCategoryId.MIKROTIK,
                title = "Scripts MikroTik (.rsc)",
                subtitle = "Importer, analyser les risques, simuler & exécuter (API / FTP /import)",
                color = AfroGreenPrimary,
                icon = Icons.Default.Code,
                testTag = "tool_script_runner",
                keywords = "script rsc api ftp",
                onClick = onOpenScriptRunner
            ),
            CategorizedToolItem(
                category = ToolCategoryId.MIKROTIK,
                title = "Déploiement Flotte Multi-Routeurs",
                subtitle = "Appliquer DNS, NTP, sécurité ou commande API sur plusieurs MikroTik",
                color = AfroPurple,
                icon = Icons.Default.CloudSync,
                testTag = "tool_fleet_deploy",
                keywords = "flotte batch deploy dns ntp",
                onClick = onOpenFleetDeploy
            ),
            CategorizedToolItem(
                category = ToolCategoryId.MIKROTIK,
                title = "Déploiement & Provisionnement (Pack .json/.zip · SSH)",
                subtitle = "Importer des packs .json/.zip dans custom_tools & provisionner le serveur Linux distant via SSH",
                color = AfroGreenPrimary,
                icon = Icons.Default.CloudUpload,
                testTag = "tool_deployment_provisioning",
                keywords = "deploiement provisionnement pack json zip ssh serveur linux apt setup_tools custom_tools",
                onClick = onOpenDeploymentProvisioning
            ),
            CategorizedToolItem(
                category = ToolCategoryId.MIKROTIK,
                title = "Guide des Profils d'Outils (.json) & Exemples",
                subtitle = "Documentation complète : emplacement custom_tools, champs JSON, variables {{cle}} & modèles",
                color = AfroInfo,
                icon = Icons.AutoMirrored.Filled.HelpOutline,
                testTag = "tool_plugins_help",
                keywords = "aide guide documentation json custom_tools exemple ping curl",
                onClick = onOpenToolPluginsHelp
            ),
            CategorizedToolItem(
                category = ToolCategoryId.MIKROTIK,
                title = "Assistant Diagnostic Expert RouterOS",
                subtitle = "Corrélation 100% hors-ligne CPU, DHCP, NAT, PPPoE/MSS, logs & correctifs CLI",
                color = AfroPurple,
                icon = Icons.Default.Psychology,
                testTag = "tool_expert_advisor",
                keywords = "expert diagnostic cpu dhcp nat pppoe mss",
                onClick = onOpenExpertAdvisor
            ),

            // 6. SÉCURITÉ, COFFRES & SAUVEGARDES
            CategorizedToolItem(
                category = ToolCategoryId.SECURITY,
                title = "Coffre-Fort & Stockage Sécurisé (Room)",
                subtitle = "Routeurs chiffrés AES-GCM · Historique scans IP · Coffres .aws & secrets Keystore",
                color = AfroGreenPrimary,
                icon = Icons.Default.EnhancedEncryption,
                testTag = "tool_secure_storage",
                keywords = "room coffre vault aws keystore aes gcm historique routeur",
                onClick = onOpenSecureStorage
            ),
            CategorizedToolItem(
                category = ToolCategoryId.SECURITY,
                title = "Audit Sécurité & Dépannage",
                subtitle = "Score /100 · Correctifs 1-clic · Diagnostic 5 étapes · Anomalies",
                color = Color(0xFFB71C1C),
                icon = Icons.Default.Security,
                testTag = "tool_security_audit",
                keywords = "audit securite score pare-feu firewall",
                onClick = onOpenSecurityAudit
            ),
            CategorizedToolItem(
                category = ToolCategoryId.SECURITY,
                title = "Évaluation Sécurité Défensive (Exposition · HTTP/TLS)",
                subtitle = "Surface de ports · En-têtes HTTP/TLS (A+..F) · Entropie mots de passe · Checklist conformité",
                color = Color(0xFFAD1457),
                icon = Icons.Default.EnhancedEncryption,
                testTag = "tool_security_assessment",
                keywords = "securite pentest audit exposition headers hsts csp tls mot de passe entropie conformite",
                onClick = onOpenSecurityAssessment
            ),
            CategorizedToolItem(
                category = ToolCategoryId.SECURITY,
                title = "Backups Auto, Diff, Terminal & Watchdog",
                subtitle = "Planificateur & rétention · Rapports JSON/CSV · Console API · Alertes",
                color = Color(0xFF0E7490),
                icon = Icons.Default.Terminal,
                testTag = "tool_backups_terminal",
                keywords = "backup sauvegarde rsc terminal ssh watchdog",
                onClick = onOpenBackupsTerminal
            ),
            CategorizedToolItem(
                category = ToolCategoryId.SECURITY,
                title = "Verrouillage Biométrique / PIN",
                subtitle = "Protège vos routeurs, Mikhmon et sauvegardes chiffrées .aws",
                color = AfroGreenPrimary,
                icon = Icons.Default.Fingerprint,
                testTag = "tool_app_lock",
                keywords = "pin biometrie applock verrouillage",
                onClick = onOpenAppLockSettings
            ),

            // 7. TERRAIN, JOURNAUX & SUIVI CHANTIER
            CategorizedToolItem(
                category = ToolCategoryId.FIELD,
                title = "Journal Terrain & Synchro Hors-Ligne (Room)",
                subtitle = "Base locale SQLite/Room : mesures RF, débits, traceroutes & export lot JSON/CSV",
                color = AfroGreenPrimary,
                icon = Icons.Default.Storage,
                testTag = "tool_field_log",
                keywords = "journal terrain room offline mesures sync",
                onClick = onOpenFieldLog
            ),
            CategorizedToolItem(
                category = ToolCategoryId.FIELD,
                title = "Imprimante Thermique ESC/POS (BT / USB)",
                subtitle = "Bluetooth Classic & USB OTG · Tickets réseau QR · Rapports scan IP 58/80 mm",
                color = AfroGreenPrimary,
                icon = Icons.Default.Print,
                testTag = "tool_thermal_printer",
                keywords = "imprimante thermique bluetooth usb esc pos ticket rapport scan 58mm 80mm",
                onClick = onOpenThermalPrinter
            ),
            CategorizedToolItem(
                category = ToolCategoryId.FIELD,
                title = "Mission & Roadmap (mission.md)",
                subtitle = "Suivi d’audit, corrections, innovations & journal d’interventions PDF",
                color = AfroOrange,
                icon = Icons.Default.History,
                testTag = "tool_mission_manager",
                keywords = "mission roadmap pdf audit changelog",
                onClick = onOpenMission
            )
        )
    }

    val normalizedQuery = searchQuery.trim().lowercase(Locale.ROOT)
    val groupedByCategory = remember(allTools, selectedCategory, normalizedQuery) {
        ToolCategoryId.entries
            .filter { selectedCategory == null || it == selectedCategory }
            .mapNotNull { cat ->
                val items = allTools.filter { item ->
                    item.category == cat && (
                        normalizedQuery.isEmpty() ||
                            item.title.lowercase(Locale.ROOT).contains(normalizedQuery) ||
                            item.subtitle.lowercase(Locale.ROOT).contains(normalizedQuery) ||
                            item.keywords.contains(normalizedQuery) ||
                            cat.title.lowercase(Locale.ROOT).contains(normalizedQuery)
                        )
                }
                if (items.isEmpty()) null else cat to items
            }
    }

    val palette = LocalAfroPalette.current

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .testTag("outils_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(bottom = 2.dp)) {
                Text(
                    text = "Boîte à Outils par Catégories",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textInk
                )
                Text(
                    text = "${allTools.size} outils regroupés en ${ToolCategoryId.entries.size} catégories techniques",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textMuted
                )
            }
        }

        // Instant Search Bar
        item {
            OutlinedTextField(
                value = searchQuery,
                onValueChange = { searchQuery = it },
                placeholder = { Text("Rechercher un outil…", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, tint = AfroGreenPrimary) },
                trailingIcon = {
                    if (searchQuery.isNotEmpty()) {
                        IconButton(onClick = { searchQuery = "" }) {
                            Icon(Icons.Default.Clear, contentDescription = "Effacer la recherche")
                        }
                    }
                },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .testTag("outils_search_input")
            )
        }

        // Horizontal Category Filter Chips
        item {
            LazyRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                item {
                    FilterChip(
                        selected = selectedCategory == null,
                        onClick = { selectedCategory = null },
                        label = { Text("Toutes (${allTools.size})", fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroGreenPrimary,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("category_chip_all")
                    )
                }
                items(ToolCategoryId.entries) { cat ->
                    val count = allTools.count { it.category == cat }
                    FilterChip(
                        selected = selectedCategory == cat,
                        onClick = {
                            selectedCategory = if (selectedCategory == cat) null else cat
                            expandedState[cat] = true
                        },
                        leadingIcon = {
                            Icon(
                                imageVector = cat.icon,
                                contentDescription = null,
                                modifier = Modifier.size(16.dp),
                                tint = if (selectedCategory == cat) Color.White else cat.accentColor
                            )
                        },
                        label = { Text("${cat.shortLabel} ($count)", fontWeight = FontWeight.SemiBold) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = cat.accentColor,
                            selectedLabelColor = Color.White
                        ),
                        modifier = Modifier.testTag("category_chip_${cat.name.lowercase(Locale.ROOT)}")
                    )
                }
            }
        }

        if (groupedByCategory.isEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = palette.surface),
                    border = BorderStroke(palette.cardBorderWidth, palette.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(22.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(Icons.Default.Search, contentDescription = null, tint = palette.textMuted, modifier = Modifier.size(30.dp))
                        Text("Aucun outil ne correspond à « $searchQuery »", fontWeight = FontWeight.Bold, color = palette.textInk)
                        Text("Effacez le filtre pour afficher toutes les catégories.", fontSize = 12.sp, color = palette.textMuted)
                    }
                }
            }
        } else {
            groupedByCategory.forEach { (category, tools) ->
                val isExpanded = if (normalizedQuery.isNotEmpty() || selectedCategory != null) {
                    true
                } else {
                    expandedState[category] ?: true
                }

                item(key = "header_${category.name}") {
                    CategorySectionHeaderCard(
                        category = category,
                        count = tools.size,
                        expanded = isExpanded,
                        onToggle = {
                            expandedState[category] = !(expandedState[category] ?: true)
                        }
                    )
                }

                item(key = "tools_${category.name}") {
                    AnimatedVisibility(visible = isExpanded) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            tools.forEach { tool ->
                                ToolCard(
                                    title = tool.title,
                                    subtitle = tool.subtitle,
                                    color = tool.color,
                                    icon = tool.icon,
                                    testTag = tool.testTag,
                                    onClick = tool.onClick
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CategorySectionHeaderCard(
    category: ToolCategoryId,
    count: Int,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val palette = LocalAfroPalette.current
    Surface(
        shape = RoundedCornerShape(14.dp),
        color = if (palette.isAmoledSunlight) palette.surface else category.accentColor.copy(alpha = 0.09f),
        border = BorderStroke(palette.cardBorderWidth, category.accentColor.copy(alpha = if (palette.isAmoledSunlight) 0.55f else 0.28f)),
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .clickable(onClick = onToggle)
            .testTag("category_header_${category.name.lowercase(Locale.ROOT)}")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(36.dp)
                    .background(category.accentColor.copy(alpha = 0.16f), RoundedCornerShape(10.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = category.icon,
                    contentDescription = null,
                    tint = category.accentColor,
                    modifier = Modifier.size(20.dp)
                )
            }
            Spacer(modifier = Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = category.title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = palette.textInk
                )
                Text(
                    text = category.subtitle,
                    fontSize = 11.sp,
                    color = palette.textMuted,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Surface(
                color = palette.surface,
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, category.accentColor.copy(alpha = 0.35f))
            ) {
                Text(
                    text = "$count",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold,
                    color = category.accentColor,
                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                )
            }
            Spacer(modifier = Modifier.width(6.dp))
            Icon(
                imageVector = if (expanded) Icons.Default.ExpandLess else Icons.Default.ExpandMore,
                contentDescription = if (expanded) "Réduire la catégorie" else "Développer la catégorie",
                tint = category.accentColor
            )
        }
    }
}

@Composable
fun ToolCard(
    title: String,
    subtitle: String,
    color: Color,
    icon: ImageVector,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalAfroPalette.current
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(palette.cardBorderWidth, palette.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = if (palette.isAmoledSunlight) 0.dp else 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(48.dp)
                    .background(color.copy(alpha = 0.12f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(24.dp)
                )
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp,
                    color = palette.textInk
                )
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = palette.textMuted
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = palette.textMuted.copy(alpha = 0.6f)
            )
        }
    }
}
