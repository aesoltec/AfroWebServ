package com.example.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.AutoFixHigh
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.Public
import androidx.compose.material.icons.rounded.SettingsInputAntenna
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.TravelExplore
import androidx.compose.material.icons.rounded.Web
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.ui.components.AfroTopBar
import com.example.ui.components.ElevatedToolTile
import com.example.ui.theme.CopperAccent
import com.example.ui.theme.Emerald500
import com.example.ui.theme.Emerald800
import com.example.ui.theme.Gold500
import com.example.ui.theme.Gold700
import com.example.ui.theme.IndigoAccent
import com.example.ui.theme.SapphireAccent
import com.example.ui.theme.TealAccent

@Composable
fun ToolsScreen(
    onOpenSetupWizard: () -> Unit,
    onOpenRouterManager: () -> Unit,
    onOpenWebFig: () -> Unit,
    onOpenAntennas: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenPortalBuilder: () -> Unit,
    onOpenWebSites: () -> Unit,
    onOpenNetworkDiagnostics: () -> Unit = {},
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AfroTopBar(
            title = "Outils Réseau",
            subtitle = "Administration MikroTik, Antennes & Web",
        )
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item {
                Text(
                    text = "Suite complète d’exploitation terrain",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ElevatedToolTile(
                        title = "Configurer un MikroTik",
                        subtitle = "Assistant complet Hotspot, PPPoE, NTP, TTL & script",
                        icon = Icons.Rounded.AutoFixHigh,
                        startColor = Emerald800,
                        endColor = Emerald500,
                        onClick = onOpenSetupWizard,
                        testTag = "tool_setup_wizard",
                        modifier = Modifier.weight(1f),
                    )
                    ElevatedToolTile(
                        title = "Gestion complète (WebFig)",
                        subtitle = "Interface officielle RouterOS embarquée + mode Bureau",
                        icon = Icons.Rounded.Public,
                        startColor = SapphireAccent,
                        endColor = TealAccent,
                        onClick = onOpenWebFig,
                        testTag = "tool_webfig",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ElevatedToolTile(
                        title = "AfroBox (API)",
                        subtitle = "Tableau Hotspot, PPP/PPPoE, expiration auto & console",
                        icon = Icons.Rounded.Dashboard,
                        startColor = Gold700,
                        endColor = Gold500,
                        onClick = onOpenRouterManager,
                        testTag = "tool_afrobox",
                        modifier = Modifier.weight(1f),
                    )
                    ElevatedToolTile(
                        title = "Parc d’antennes",
                        subtitle = "MikroTik, Ubiquiti, Grandstream, Cudy, Comfast, Tenda, Wavlink",
                        icon = Icons.Rounded.SettingsInputAntenna,
                        startColor = CopperAccent,
                        endColor = Gold500,
                        onClick = onOpenAntennas,
                        testTag = "tool_antennas",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ElevatedToolTile(
                        title = "Scanner IP",
                        subtitle = "Ping, ports, MNDP, noms & export CSV / TXT / XML",
                        icon = Icons.Rounded.TravelExplore,
                        startColor = IndigoAccent,
                        endColor = SapphireAccent,
                        onClick = onOpenScanner,
                        testTag = "tool_scanner",
                        modifier = Modifier.weight(1f),
                    )
                    ElevatedToolTile(
                        title = "Portail & Tickets",
                        subtitle = "Générer ZIP captif & planches de 50 tickets/page",
                        icon = Icons.Rounded.ConfirmationNumber,
                        startColor = TealAccent,
                        endColor = Emerald500,
                        onClick = onOpenPortalBuilder,
                        testTag = "tool_portal",
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            item {
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ElevatedToolTile(
                        title = "Sites locaux & Serveur HTTP",
                        subtitle = "Mikhmon, pages locales, ZIP & journaux en direct",
                        icon = Icons.Rounded.Web,
                        startColor = Emerald700Fallback,
                        endColor = TealAccent,
                        onClick = onOpenWebSites,
                        testTag = "tool_websites",
                        modifier = Modifier.weight(1f),
                    )
                    ElevatedToolTile(
                        title = "Débit, DNS & DHCP",
                        subtitle = "Test ping/débit réel, résolveur DNS local & baux DHCP",
                        icon = Icons.Rounded.Speed,
                        startColor = SapphireAccent,
                        endColor = IndigoAccent,
                        onClick = onOpenNetworkDiagnostics,
                        testTag = "tool_network_diagnostics",
                        modifier = Modifier.weight(1f),
                    )
                }
                Spacer(Modifier.height(12.dp))
            }
        }
    }
}

private val Emerald700Fallback = Emerald800
