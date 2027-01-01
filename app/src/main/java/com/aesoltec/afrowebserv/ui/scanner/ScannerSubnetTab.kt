package com.aesoltec.afrowebserv.ui.scanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.NetworkInfo
import com.aesoltec.afrowebserv.data.network.ScannedHost
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily

@Composable
internal fun SubnetScannerTabContent(
    uiState: ScannerUiState,
    onSelectSubnet: (NetworkInfo) -> Unit,
    onUpdateStartIp: (String) -> Unit,
    onUpdateEndIp: (String) -> Unit,
    onToggleDepth: () -> Unit,
    onStartScan: () -> Unit,
    onStopScan: () -> Unit,
    onOpenExport: () -> Unit,
    onUpdateSearch: (String) -> Unit,
    onUpdateFilter: (ScannerFilter) -> Unit,
    onSelectHost: (ScannedHost) -> Unit,
    onQuickPing: (String) -> Unit,
    onOpenWeb: (String) -> Unit,
    onOpenWizard: ((ip: String, suggestedName: String) -> Unit)?,
    onOpenPortScan: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier.fillMaxSize()) {
        // Local subnet selector chips
        if (uiState.subnets.isNotEmpty()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                uiState.subnets.forEach { net ->
                    val isActive = NetsUtil.isIpInCidr(uiState.startIp, net.subnet)
                    FilterChip(
                        selected = isActive,
                        onClick = { onSelectSubnet(net) },
                        label = {
                            Text(
                                "${net.interfaceName}: ${net.subnet}",
                                style = MaterialTheme.typography.labelMedium
                            )
                        },
                        leadingIcon = {
                            Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroGreenContainer,
                            selectedLabelColor = AfroGreenPrimary
                        )
                    )
                }
            }
            Spacer(modifier = Modifier.height(6.dp))
        }

        // IP range inputs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = uiState.startIp,
                onValueChange = onUpdateStartIp,
                label = { Text("IP début", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 14.sp),
                modifier = Modifier.weight(1f).testTag("input_scan_start")
            )
            OutlinedTextField(
                value = uiState.endIp,
                onValueChange = onUpdateEndIp,
                label = { Text("IP fin", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                singleLine = true,
                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 14.sp),
                modifier = Modifier.weight(1f).testTag("input_scan_end")
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            FilterChip(
                selected = !uiState.extendedPortScan,
                onClick = { if (uiState.extendedPortScan) onToggleDepth() },
                label = { Text("Ports : Rapide (17)", fontSize = 12.sp) },
                enabled = !uiState.isScanning
            )
            FilterChip(
                selected = uiState.extendedPortScan,
                onClick = { if (!uiState.extendedPortScan) onToggleDepth() },
                label = { Text("Étendu (32 ports)", fontSize = 12.sp) },
                enabled = !uiState.isScanning,
                colors = FilterChipDefaults.filterChipColors(
                    selectedContainerColor = AfroGreenContainer,
                    selectedLabelColor = AfroGreenPrimary
                )
            )
        }
        Spacer(modifier = Modifier.height(6.dp))

        // Primary actions row (Scan / Stop / Export)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onStartScan,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                enabled = !uiState.isScanning,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1.2f).heightIn(min = 48.dp).testTag("btn_start_scan")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Scanner", maxLines = 1)
            }

            Button(
                onClick = onStopScan,
                colors = ButtonDefaults.buttonColors(containerColor = AfroError),
                enabled = uiState.isScanning,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_stop_scan")
            ) {
                Icon(Icons.Default.Stop, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Stop", maxLines = 1)
            }

            Button(
                onClick = onOpenExport,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGoldDark),
                enabled = uiState.filteredHosts.isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1.1f).heightIn(min = 48.dp).testTag("btn_export_scan")
            ) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Exporter", maxLines = 1)
            }
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = uiState.statusMessage,
            style = MaterialTheme.typography.labelMedium,
            color = if (uiState.rogueDhcpCount > 0) AfroError else AfroTextMuted,
            fontWeight = if (uiState.rogueDhcpCount > 0) FontWeight.Bold else FontWeight.Normal,
            modifier = Modifier.padding(horizontal = 2.dp)
        )

        // Search + Category Filters
        if (uiState.hosts.isNotEmpty() || uiState.searchQuery.isNotEmpty()) {
            Spacer(modifier = Modifier.height(6.dp))
            OutlinedTextField(
                value = uiState.searchQuery,
                onValueChange = onUpdateSearch,
                placeholder = { Text("Filtrer par IP, MAC, type, fabricant, DHCP…", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.fillMaxWidth().testTag("input_scan_filter")
            )

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ScannerFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        ScannerFilter.ALL -> uiState.hosts.size
                        ScannerFilter.ROGUE_DHCP -> uiState.rogueDhcpCount
                        ScannerFilter.DHCP_CAPABLE -> uiState.dhcpCapableCount
                        ScannerFilter.MIKROTIK -> uiState.hosts.count { it.isMikroTik }
                        ScannerFilter.PINGABLE -> uiState.hosts.count { it.ping }
                        ScannerFilter.PORTS -> uiState.hosts.count { it.ports.isNotEmpty() }
                    }
                    val selectedColor = when (filter) {
                        ScannerFilter.ROGUE_DHCP -> AfroError
                        ScannerFilter.DHCP_CAPABLE -> AfroOrange
                        else -> AfroGreenPrimary
                    }
                    FilterChip(
                        selected = uiState.selectedFilter == filter,
                        onClick = { onUpdateFilter(filter) },
                        label = { Text("${filter.label} ($count)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = selectedColor,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }

        if (uiState.arpRestricted && !uiState.isScanning && uiState.hosts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(4.dp))
            Surface(
                color = AfroWarningBg,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(
                    text = "Android limite la lecture directe de la table ARP : certaines MAC proviennent de NetBIOS/MNDP.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AfroWarningText,
                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        val displayed = uiState.filteredHosts
        if (displayed.isEmpty() && !uiState.isScanning) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                contentAlignment = Alignment.Center
            ) {
                Card(
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    shape = RoundedCornerShape(18.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            Icons.Default.Radar,
                            contentDescription = null,
                            tint = AfroGreenPrimary,
                            modifier = Modifier.size(44.dp)
                        )
                        Spacer(modifier = Modifier.height(10.dp))
                        Text(
                            text = if (uiState.hosts.isEmpty()) "Prêt à explorer le sous-réseau" else "Aucun résultat pour ce filtre",
                            style = MaterialTheme.typography.titleMedium,
                            color = AfroTextInk
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = if (uiState.hosts.isEmpty()) {
                                "Détecte les équipements actifs, types (Routeur, AP, PC, Caméra, Imprimante), serveurs DHCP possibles (orange) et DHCP non autorisés/rogue (rouge)."
                            } else {
                                "Modifiez le filtre actif ou la recherche ci-dessus."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = AfroTextMuted
                        )
                    }
                }
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(10.dp),
                contentPadding = PaddingValues(bottom = 16.dp)
            ) {
                items(displayed, key = { it.key }) { host ->
                    ScannedHostCard(
                        host = host,
                        isPinging = uiState.pingingHostIp == host.ip,
                        onClick = { onSelectHost(host) },
                        onQuickPing = { onQuickPing(host.ip) },
                        onOpenWeb = onOpenWeb,
                        onOpenWizard = onOpenWizard,
                        onOpenPortScan = { onOpenPortScan(host.ip) }
                    )
                }
            }
        }
    }
}
