package com.aesoltec.afrowebserv.ui.security

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Save
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.security.assessment.PcapInspectorEngine
import com.aesoltec.afrowebserv.data.security.assessment.SocketProto
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily

@Composable
internal fun SocketsAndPcapTab(
    uiState: SecurityAssessmentUiState,
    onSocketFieldsChange: (String, String, SocketProto, String, Boolean) -> Unit,
    onRunSocketExchange: () -> Unit,
    onListenPortChange: (String) -> Unit,
    onStartTcpListener: () -> Unit,
    onInspectSocketAsPcap: () -> Unit,
    onExportSocketPcap: () -> Unit,
    onImportPcapFile: () -> Unit,
    onPcapFilterChange: (String, String) -> Unit,
    onExportPcapCsv: () -> Unit
) {
    LazyColumn(
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        // 1. Universal Diagnostic Socket Tester (TCP/UDP client & listener)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Cable, contentDescription = null, tint = AfroGreenPrimary)
                        Spacer(Modifier.width(8.dp))
                        Text("Testeur Sockets TCP / UDP Universel", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    }
                    Text(
                        "Vérifie la joignabilité d'un port sur tout équipement (Linux, Windows, routeur, serveur Web/API), lit la bannière ou teste une requête brute dans le périmètre.",
                        fontSize = 11.sp,
                        color = AfroTextMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = uiState.socketHost,
                            onValueChange = { onSocketFieldsChange(it, uiState.socketPort, uiState.socketProto, uiState.socketPayload, uiState.socketHexMode) },
                            label = { Text("IP / Hôte", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.weight(1f).testTag("diag_socket_host")
                        )
                        OutlinedTextField(
                            value = uiState.socketPort,
                            onValueChange = { onSocketFieldsChange(uiState.socketHost, it, uiState.socketProto, uiState.socketPayload, uiState.socketHexMode) },
                            label = { Text("Port", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.width(96.dp).testTag("diag_socket_port")
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        SocketProto.entries.forEach { proto ->
                            FilterChip(
                                selected = uiState.socketProto == proto,
                                onClick = { onSocketFieldsChange(uiState.socketHost, uiState.socketPort, proto, uiState.socketPayload, uiState.socketHexMode) },
                                label = { Text(proto.label) }
                            )
                        }
                        Spacer(Modifier.weight(1f))
                        Text("Hex", fontSize = 12.sp, color = AfroTextInk)
                        Switch(
                            checked = uiState.socketHexMode,
                            onCheckedChange = { onSocketFieldsChange(uiState.socketHost, uiState.socketPort, uiState.socketProto, uiState.socketPayload, it) }
                        )
                    }
                    OutlinedTextField(
                        value = uiState.socketPayload,
                        onValueChange = { onSocketFieldsChange(uiState.socketHost, uiState.socketPort, uiState.socketProto, it, uiState.socketHexMode) },
                        label = { Text(if (uiState.socketHexMode) "Octets hex (ex: 00 01 00 00)" else "Charge diagnostique (ex: HEAD / HTTP/1.0\\r\\n\\r\\n)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        maxLines = 3,
                        modifier = Modifier.fillMaxWidth().testTag("diag_socket_payload")
                    )
                    Button(
                        onClick = onRunSocketExchange,
                        enabled = !uiState.isProbingSocket && uiState.socketHost.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_run_socket_exchange")
                    ) {
                        if (uiState.isProbingSocket) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), color = Color.White, strokeWidth = 2.dp)
                            Spacer(Modifier.width(8.dp))
                        }
                        Text("Envoyer & Lire réponse")
                    }

                    uiState.socketResult?.let { res ->
                        Surface(
                            color = if (res.success) AfroSuccessContainer else AfroErrorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                if (res.error != null) {
                                    Text("Erreur : ${res.error}", fontSize = 12.sp, color = AfroTextInk)
                                } else {
                                    Text(
                                        "${res.protocol.label} ${res.targetHost}:${res.targetPort} · ${res.latencyMs} ms · Envoyé ${res.bytesSent} o / Reçu ${res.bytesReceived} o",
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        res.responseAscii.ifBlank { "(Aucune donnée retournée)" },
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp
                                    )
                                    if (res.responseHex.isNotBlank()) {
                                        Text("HEX: ${res.responseHex}", fontFamily = JetBrainsMonoFontFamily, fontSize = 10.sp, color = AfroTextMuted)
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedButton(onClick = onInspectSocketAsPcap, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                            Text("Disséquer PCAP", fontSize = 11.sp)
                                        }
                                        OutlinedButton(onClick = onExportSocketPcap, modifier = Modifier.weight(1f).heightIn(min = 48.dp)) {
                                            Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(14.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Sauver .pcap", fontSize = 11.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }

                    HorizontalDivider()
                    Text("Écouteur TCP diagnostique (port non privilégié >= 1024)", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = uiState.tcpListenPort,
                            onValueChange = onListenPortChange,
                            label = { Text("Port local", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.width(120.dp)
                        )
                        OutlinedButton(
                            onClick = onStartTcpListener,
                            enabled = !uiState.isListeningTcp,
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_start_tcp_listener")
                        ) {
                            Text(if (uiState.isListeningTcp) "En écoute (15s)..." else "Écouter 1 connexion")
                        }
                    }
                    uiState.tcpListenResult?.let { msg ->
                        Surface(color = AfroInfoContainer, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Text(msg, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, modifier = Modifier.padding(8.dp))
                        }
                    }
                }
            }
        }

        // 2. Universal Offline PCAP Binary Dissector (Wireshark, tcpdump, tshark, firewalls, routers, sockets)
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.GraphicEq, contentDescription = null, tint = AfroInfo)
                        Spacer(Modifier.width(8.dp))
                        Text("Inspecteur & Dissecteur .pcap Universel", fontWeight = FontWeight.Bold, color = AfroTextInk)
                    }
                    Text(
                        "Analyse toute capture libpcap (.pcap) multi-sources (Wireshark, tcpdump, tshark, Linux, pare-feux, routeurs ou sessions socket locales).",
                        fontSize = 11.sp,
                        color = AfroTextMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(
                            onClick = onImportPcapFile,
                            enabled = !uiState.isParsingPcap,
                            colors = ButtonDefaults.buttonColors(containerColor = AfroInfo),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_import_pcap")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ouvrir .pcap", fontSize = 12.sp)
                        }
                        if (uiState.lastCapturedPcapBytes.isNotEmpty()) {
                            OutlinedButton(
                                onClick = onExportSocketPcap,
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_save_active_pcap")
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Sauver .pcap", fontSize = 12.sp)
                            }
                        }
                    }
                }
            }
        }

        uiState.pcapReport?.takeIf { it.error == null }?.let { rep ->
            val filteredPackets = PcapInspectorEngine.filterPackets(
                packets = rep.packets,
                protocolFilter = uiState.pcapProtocolFilter,
                queryFilter = uiState.pcapQueryFilter
            )
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            "${rep.totalPackets} paquet(s) · ${rep.totalBytes} octets · ${rep.linkTypeLabel}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = AfroTextInk
                        )
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            item {
                                FilterChip(
                                    selected = uiState.pcapProtocolFilter == "ALL",
                                    onClick = { onPcapFilterChange("ALL", uiState.pcapQueryFilter) },
                                    label = { Text("Tous (${rep.totalPackets})", fontSize = 11.sp) }
                                )
                            }
                            items(rep.protocolCounts.entries.toList(), key = { "proto_${it.key}" }) { (proto, count) ->
                                FilterChip(
                                    selected = uiState.pcapProtocolFilter.equals(proto, ignoreCase = true),
                                    onClick = { onPcapFilterChange(proto, uiState.pcapQueryFilter) },
                                    label = { Text("$proto: $count", fontSize = 11.sp) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = uiState.pcapQueryFilter,
                            onValueChange = { onPcapFilterChange(uiState.pcapProtocolFilter, it) },
                            label = { Text("Filtrer par IP, port ou mot-clé HTTP/DNS", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("pcap_query_filter")
                        )
                        if (rep.dnsQueries.isNotEmpty()) {
                            Text("Requêtes DNS observées : ${rep.dnsQueries.take(8).joinToString()}", fontSize = 11.sp, color = AfroGreenPrimary)
                        }
                        if (rep.httpTransactions.isNotEmpty()) {
                            Text("HTTP en clair : ${rep.httpTransactions.take(4).joinToString(" | ")}", fontSize = 11.sp, color = AfroInfo)
                        }
                        OutlinedButton(
                            onClick = onExportPcapCsv,
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_export_pcap_csv")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Exporter paquets filtrés en CSV (${filteredPackets.size})", fontSize = 12.sp)
                        }
                    }
                }
            }

            items(filteredPackets.take(80), key = { "pkt_${it.index}" }) { pkt ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline)
                ) {
                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(
                            "#${pkt.index} [${pkt.protocol}] ${pkt.srcIp}${pkt.srcPort?.let { ":$it" } ?: ""} -> ${pkt.dstIp}${pkt.dstPort?.let { ":$it" } ?: ""} (${pkt.lengthBytes} o)",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                        if (pkt.flagsSummary.isNotBlank() || pkt.appSummary.isNotBlank()) {
                            Text(
                                listOf(pkt.flagsSummary, pkt.appSummary).filter { it.isNotBlank() }.joinToString(" · "),
                                fontSize = 10.sp,
                                color = AfroTextMuted
                            )
                        }
                    }
                }
            }
        }
    }
}
