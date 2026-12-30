package com.aesoltec.afrowebserv.ui.outils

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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.AccountTree
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Route
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted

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
    onOpenExpertAdvisor: () -> Unit = {},
    onOpenMission: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(AfroBackground)
            .statusBarsPadding()
            .testTag("outils_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(modifier = Modifier.padding(bottom = 4.dp)) {
                Text(
                    text = "Boîte à Outils Réseau & IT",
                    style = MaterialTheme.typography.headlineMedium,
                    color = AfroTextInk
                )
                Text(
                    text = "Couteau suisse multi-marques du technicien réseaux & systèmes",
                    style = MaterialTheme.typography.bodyMedium,
                    color = AfroTextMuted
                )
            }
        }

        // =====================================================================
        // 1. COUTEAU SUISSE TECHNICIEN RÉSEAUX (MULTI-MARQUES)
        // =====================================================================
        item {
            OutilsSectionHeader(
                title = "Couteau Suisse Technicien Réseaux (Multi-Marques)",
                subtitle = "Outils universels indépendants de la marque d'équipement"
            )
        }

        item {
            ToolCard(
                title = "Couteau Suisse IT (DNS · SSL · TCP · WHOIS · ARP)",
                subtitle = "Résolution DNS & propagation · Certificats TLS/HTTP · Client TCP · OUI MAC · Interfaces & Mémento RJ45/PoE",
                color = AfroGreenPrimary,
                icon = Icons.Default.Build,
                testTag = "tool_swiss_knife",
                onClick = onOpenSwissKnife
            )
        }

        item {
            ToolCard(
                title = "Santé & Supervision Multi-Protocoles",
                subtitle = "SNMPv2c universel · Sonde IP/HTTP · CPU/RAM & Graphes Latence en direct",
                color = AfroSuccess,
                icon = Icons.Default.Speed,
                testTag = "tool_health",
                onClick = onOpenHealth
            )
        }

        item {
            ToolCard(
                title = "Supervision SNMP Multi-Équipements",
                subtitle = "Parc routeurs & switches (SNMPv1/v2c) · Découverte LAN · CPU, RAM & débit 64 bits Rx/Tx",
                color = AfroInfo,
                icon = Icons.Default.Hub,
                testTag = "tool_snmp_monitor",
                onClick = onOpenSnmpMonitor
            )
        }

        item {
            ToolCard(
                title = "Scanner Réseau IP & Découverte LAN",
                subtitle = "Balayage IP · Ping & latence, ports ouverts, fabricants OUI, détection OS",
                color = AfroGreenPrimary,
                icon = Icons.Default.Radar,
                testTag = "tool_scanner",
                onClick = onOpenScanner
            )
        }

        item {
            ToolCard(
                title = "Scanner Ports TCP, Bannières & ARP",
                subtitle = "Audit CIDR ou hôtes ARP · Serveurs/AD/DB · Bannières HTTP/SSH/FTP · CSV/JSON",
                color = AfroInfo,
                icon = Icons.Default.Lan,
                testTag = "tool_port_scanner",
                onClick = onOpenPortScanner
            )
        }

        item {
            ToolCard(
                title = "Calculateur VLAN & Sous-réseaux (VLSM)",
                subtitle = "CIDR · Masque binaire · Découpage VLSM · Export MikroTik, Cisco IOS, Linux & EdgeOS",
                color = AfroGreenPrimary,
                icon = Icons.Default.AccountTree,
                testTag = "tool_subnet_vlan",
                onClick = onOpenSubnetVlan
            )
        }

        item {
            ToolCard(
                title = "Test de Débit, Jitter & Courbes",
                subtitle = "Download / Upload Mbps · Jitter RFC 3550 · Pertes · Fast/Cloudflare/Custom · CSV",
                color = AfroInfo,
                icon = Icons.Default.Speed,
                testTag = "tool_speed_test",
                onClick = onOpenSpeedTest
            )
        }

        item {
            ToolCard(
                title = "Packet Tracer & Wake-on-LAN",
                subtitle = "Traceroute mobile ou routeur · Matrice ports TCP · Magic Packet & découverte ARP LAN",
                color = AfroInfo,
                icon = Icons.Default.Route,
                testTag = "tool_network_diag",
                onClick = onOpenNetworkDiag
            )
        }

        item {
            ToolCard(
                title = "Antennes & Points d'accès Multi-Marques",
                subtitle = "Ubiquiti · MikroTik · TP-Link · Cambium · Cudy · Grandstream · Teltonika · OpenWrt",
                color = AfroOrange,
                icon = Icons.Default.Wifi,
                testTag = "tool_antennes",
                onClick = onOpenAntennes
            )
        }

        item {
            ToolCard(
                title = "Alignement Antenne & Bip Audio",
                subtitle = "Wi-Fi terrain / CPE SNMP universel / RouterOS · Jauge dBm · Retour acoustique & CSV",
                color = AfroGreenPrimary,
                icon = Icons.Default.GraphicEq,
                testTag = "tool_antenna_alignment",
                onClick = onOpenAntennaAlignment
            )
        }

        item {
            ToolCard(
                title = "Journal Terrain & Synchro Hors-Ligne (Room)",
                subtitle = "Base locale SQLite/Room : mesures RF, débits, traceroutes & export lot JSON/CSV",
                color = AfroGreenPrimary,
                icon = Icons.Default.Storage,
                testTag = "tool_field_log",
                onClick = onOpenFieldLog
            )
        }

        item {
            ToolCard(
                title = "Exporter Rapport Diagnostic (CSV)",
                subtitle = "Compilation CSV : Heatmap Ping · Scan Ports · Tests Débit · Alignement Antennes",
                color = AfroSuccess,
                icon = Icons.Default.Download,
                testTag = "tool_export_diag_csv",
                onClick = onExportDiagnosticReportCsv
            )
        }

        // =====================================================================
        // 2. MULTI-WAN, LOAD BALANCING & FAILOVER
        // =====================================================================
        item {
            Spacer(modifier = Modifier.height(6.dp))
            OutilsSectionHeader(
                title = "Multi-WAN, Load Balancing & Failover",
                subtitle = "Agrégation de liens FAI, sondes pré-panne, alertes & files QoS"
            )
        }

        item {
            ToolCard(
                title = "Multi-WAN, Load Balancing & Failover",
                subtitle = "Combiner 2–3 FAI (PCC/ECMP/NTH) · Graphes débit live · QoS & Bascule backup",
                color = Color(0xFF0E7490),
                icon = Icons.AutoMirrored.Filled.AltRoute,
                testTag = "tool_multi_wan",
                onClick = onOpenMultiWan
            )
        }

        item {
            ToolCard(
                title = "Sondes ICMP & DNS Pré-Panne WAN",
                subtitle = "Ping passerelle/IP & résolution DNS :53 · Seuils latence/pertes · Netwatch .rsc",
                color = AfroGreenPrimary,
                icon = Icons.Default.Radar,
                testTag = "tool_wan_probes",
                onClick = onOpenWanProbes
            )
        }

        item {
            ToolCard(
                title = "Règles d'Alerte & Notifications Failover",
                subtitle = "Alertes coupure WAN -> backup · Pré-panne · Notifications Android & Webhook",
                color = AfroOrange,
                icon = Icons.Default.NotificationsActive,
                testTag = "tool_wan_alerts",
                onClick = onOpenWanAlerts
            )
        }

        item {
            ToolCard(
                title = "Journal Bascules & Failover WAN",
                subtitle = "Historique switchover WAN1/WAN2 · Horodatage rétablissement · Export CSV",
                color = Color(0xFF0E7490),
                icon = Icons.Default.History,
                testTag = "tool_wan_failover_log",
                onClick = onOpenFailoverLog
            )
        }

        // =====================================================================
        // 3. MIKROTIK, MIKHMON & SERVEUR LOCAL
        // =====================================================================
        item {
            Spacer(modifier = Modifier.height(6.dp))
            OutilsSectionHeader(
                title = "MikroTik, Mikhmon & Serveur Local",
                subtitle = "Administration RouterOS, scripts, flotte et serveur PHP intégré"
            )
        }

        item {
            ToolCard(
                title = "Serveur Web Local (AWebServer)",
                subtitle = "127.0.0.1 / Wi-Fi LAN · Explorateur htdocs · Éditeur · Journaux HTTP",
                color = AfroGreenPrimary,
                icon = Icons.Default.Dns,
                testTag = "tool_server_manager",
                onClick = onOpenServerManager
            )
        }

        item {
            ToolCard(
                title = "Configurer un MikroTik (Assistant)",
                subtitle = "Assistant Hotspot · PPPoE · Pages de connexion · Script .rsc",
                color = AfroGreenPrimary,
                icon = Icons.Default.Settings,
                testTag = "tool_wizard",
                onClick = onOpenWizard
            )
        }

        item {
            ToolCard(
                title = "Interface Web Administration / WebFig",
                subtitle = "Ouvrir l'interface web de votre routeur ou équipement (HTTP/HTTPS)",
                color = AfroInfo,
                icon = Icons.Default.Language,
                testTag = "tool_webfig",
                onClick = onOpenWebFig
            )
        }

        item {
            ToolCard(
                title = "AfroBox",
                subtitle = "Tableaux de gestion rapide · Utilisateurs connectés · Impression",
                color = AfroPurple,
                icon = Icons.Default.TableChart,
                testTag = "tool_afrobox",
                onClick = onOpenAfroBox
            )
        }

        item {
            ToolCard(
                title = "Audit Sécurité & Dépannage",
                subtitle = "Score /100 · Correctifs 1-clic · Diagnostic 5 étapes · Anomalies",
                color = Color(0xFFB71C1C),
                icon = Icons.Default.Security,
                testTag = "tool_security_audit",
                onClick = onOpenSecurityAudit
            )
        }

        item {
            ToolCard(
                title = "Assistant Diagnostic Expert RouterOS",
                subtitle = "Corrélation 100% hors-ligne CPU, DHCP, NAT, PPPoE/MSS, logs & correctifs CLI",
                color = AfroPurple,
                icon = Icons.Default.Psychology,
                testTag = "tool_expert_advisor",
                onClick = onOpenExpertAdvisor
            )
        }

        item {
            ToolCard(
                title = "Backups Auto, Diff, Terminal & Watchdog",
                subtitle = "Planificateur & rétention · Rapports JSON/CSV · Console API · Alertes",
                color = Color(0xFF0E7490),
                icon = Icons.Default.Terminal,
                testTag = "tool_backups_terminal",
                onClick = onOpenBackupsTerminal
            )
        }

        item {
            ToolCard(
                title = "Scripts MikroTik (.rsc)",
                subtitle = "Importer, analyser les risques, simuler & exécuter (API / FTP /import)",
                color = AfroGreenPrimary,
                icon = Icons.Default.Code,
                testTag = "tool_script_runner",
                onClick = onOpenScriptRunner
            )
        }

        item {
            ToolCard(
                title = "Déploiement Flotte Multi-Routeurs",
                subtitle = "Appliquer DNS, NTP, sécurité ou commande API sur plusieurs MikroTik",
                color = AfroPurple,
                icon = Icons.Default.CloudSync,
                testTag = "tool_fleet_deploy",
                onClick = onOpenFleetDeploy
            )
        }

        item {
            ToolCard(
                title = "Verrouillage Biométrique / PIN",
                subtitle = "Protège vos routeurs, Mikhmon et sauvegardes chiffrées .aws",
                color = AfroGreenPrimary,
                icon = Icons.Default.Fingerprint,
                testTag = "tool_app_lock",
                onClick = onOpenAppLockSettings
            )
        }

        item {
            ToolCard(
                title = "Mission & Roadmap (mission.md)",
                subtitle = "Suivi d’audit, corrections, innovations & journal d’interventions",
                color = AfroOrange,
                icon = Icons.Default.History,
                testTag = "tool_mission_manager",
                onClick = onOpenMission
            )
        }
    }
}

@Composable
private fun OutilsSectionHeader(
    title: String,
    subtitle: String
) {
    Column(modifier = Modifier.padding(top = 4.dp, bottom = 2.dp)) {
        Text(
            text = title,
            fontWeight = FontWeight.Bold,
            fontSize = 15.sp,
            color = AfroGreenPrimary
        )
        Text(
            text = subtitle,
            fontSize = 12.sp,
            color = AfroTextMuted
        )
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
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = androidx.compose.foundation.BorderStroke(1.dp, AfroOutline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(18.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(50.dp)
                    .background(color.copy(alpha = 0.12f), RoundedCornerShape(14.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(26.dp)
                )
            }
            Spacer(modifier = Modifier.width(16.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = title,
                    fontWeight = FontWeight.Bold,
                    fontSize = 16.sp,
                    color = AfroTextInk
                )
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = subtitle,
                    fontSize = 12.sp,
                    lineHeight = 17.sp,
                    color = AfroTextMuted
                )
            }
            Icon(
                imageVector = Icons.Default.ChevronRight,
                contentDescription = null,
                tint = AfroTextMuted.copy(alpha = 0.6f)
            )
        }
    }
}
