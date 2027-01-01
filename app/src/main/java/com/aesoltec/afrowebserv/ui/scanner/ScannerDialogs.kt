package com.aesoltec.afrowebserv.ui.scanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.network.DhcpSiteDiffReport
import com.aesoltec.afrowebserv.data.storage.IpScanSessionWithHosts
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
internal fun ScannerHistoryDialog(
    scanHistory: List<IpScanSessionWithHosts>,
    lastDiffReport: DhcpSiteDiffReport?,
    hasCurrentHosts: Boolean,
    onDeleteSession: (Long) -> Unit,
    onRestoreSession: (IpScanSessionWithHosts) -> Unit,
    onCompareSession: (IpScanSessionWithHosts) -> Unit,
    onClearHistory: () -> Unit,
    onDismiss: () -> Unit
) {
    val dateFmt = remember { SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Historique Scans IP (${scanHistory.size})", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                lastDiffReport?.let { diff ->
                    Surface(
                        color = if (diff.newRogueDhcpIps.isNotEmpty() || diff.macChanges.isNotEmpty()) AfroErrorContainer else AfroGreenContainer,
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(
                            1.dp,
                            if (diff.newRogueDhcpIps.isNotEmpty() || diff.macChanges.isNotEmpty()) AfroError else AfroGreenPrimary
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("scanner_diff_report_card")
                    ) {
                        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = "Comparatif Avant / Après (${dateFmt.format(Date(diff.baselineTimestampMs))})",
                                fontWeight = FontWeight.Bold,
                                fontSize = 11.5.sp,
                                color = AfroTextInk
                            )
                            Text(
                                text = diff.summaryLine,
                                fontSize = 11.sp,
                                color = AfroTextInk
                            )
                            if (diff.newRogueDhcpIps.isNotEmpty()) {
                                Text(
                                    text = "Nouveaux Rogue : ${diff.newRogueDhcpIps.joinToString(", ")}",
                                    fontSize = 10.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = AfroError
                                )
                            }
                            if (diff.macChanges.isNotEmpty()) {
                                Text(
                                    text = "MAC modifiée : ${diff.macChanges.joinToString(", ") { "${it.ip} (${it.previousMac} → ${it.currentMac})" }}",
                                    fontSize = 10.sp,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    color = AfroError
                                )
                            }
                        }
                    }
                }
                if (scanHistory.isEmpty()) {
                    Text(
                        "Aucun scan archivé pour le moment. Chaque scan IP terminé est sauvegardé automatiquement dans Room.",
                        fontSize = 12.sp,
                        color = AfroTextMuted
                    )
                } else {
                    scanHistory.forEach { item ->
                        val s = item.session
                        Surface(
                            color = AfroBackground,
                            shape = RoundedCornerShape(12.dp),
                            border = BorderStroke(1.dp, AfroOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "${s.startIp} → ${s.endIp}",
                                            fontWeight = FontWeight.Bold,
                                            fontSize = 13.sp,
                                            fontFamily = JetBrainsMonoFontFamily,
                                            color = AfroTextInk
                                        )
                                        Text(
                                            dateFmt.format(Date(s.scannedAtMs)),
                                            fontSize = 11.sp,
                                            color = AfroTextMuted
                                        )
                                    }
                                    IconButton(onClick = { onDeleteSession(s.id) }) {
                                        Icon(Icons.Default.DeleteOutline, contentDescription = "Supprimer archive", tint = AfroError)
                                    }
                                }
                                Text(
                                    s.summary.ifBlank { "${s.hostCount} hôte(s)" },
                                    fontSize = 11.sp,
                                    color = AfroTextInk
                                )
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                                ) {
                                    TextButton(
                                        onClick = {
                                            onRestoreSession(item)
                                            onDismiss()
                                        },
                                        modifier = Modifier.weight(1f)
                                    ) {
                                        Text("Charger", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                    }
                                    if (hasCurrentHosts) {
                                        TextButton(
                                            onClick = { onCompareSession(item) },
                                            modifier = Modifier
                                                .weight(1f)
                                                .testTag("btn_diff_session_${s.id}")
                                        ) {
                                            Text("Comparer", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fermer") }
        },
        dismissButton = {
            if (scanHistory.isNotEmpty()) {
                TextButton(onClick = onClearHistory) {
                    Text("Purger", color = AfroError)
                }
            }
        }
    )
}

@Composable
internal fun ScannerExportFormatDialog(
    hostCount: Int,
    onExportCsv: () -> Unit,
    onExportTxt: () -> Unit,
    onExportXml: () -> Unit,
    onOpenThermalPrinter: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Exporter ($hostCount hôtes)") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(
                    onClick = {
                        onDismiss()
                        onExportCsv()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Tableau CSV (Excel / LibreOffice)")
                }
                Button(
                    onClick = {
                        onDismiss()
                        onExportTxt()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Rapport Texte (.txt)")
                }
                Button(
                    onClick = {
                        onDismiss()
                        onExportXml()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                ) {
                    Text("Données structurées XML (.xml)")
                }
                OutlinedButton(
                    onClick = {
                        onDismiss()
                        onOpenThermalPrinter()
                    },
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_scanner_print_escpos")
                ) {
                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Imprimer rapport thermique (ESC/POS)")
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("Annuler")
            }
        }
    )
}
