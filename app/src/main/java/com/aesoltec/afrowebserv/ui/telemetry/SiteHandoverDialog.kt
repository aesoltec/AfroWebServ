package com.aesoltec.afrowebserv.ui.telemetry

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Archive
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.report.SiteHandoverInput
import com.aesoltec.afrowebserv.data.report.SiteHandoverReportGenerator
import com.aesoltec.afrowebserv.data.report.SiteHandoverSummary
import com.aesoltec.afrowebserv.data.telemetry.FieldMetricEntity
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette
import kotlinx.coroutines.launch

@Composable
fun SiteHandoverDialog(
    metrics: List<FieldMetricEntity>,
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalAfroPalette.current

    val availableSites = remember(metrics) {
        metrics.map { it.siteName.trim() }.filter { it.isNotBlank() }.distinct().sorted()
    }
    val availableBackups = remember { SiteHandoverReportGenerator.listAvailableRscBackups(context) }

    var selectedSite by remember { mutableStateOf(availableSites.firstOrNull().orEmpty()) }
    var clientName by remember { mutableStateOf("") }
    var technicianName by remember { mutableStateOf("Technicien Réseaux & Systèmes") }
    var equipmentLabel by remember { mutableStateOf("Infrastructure réseau multi-constructeurs") }
    var remarks by remember { mutableStateOf("") }
    var selectedBackupIndex by remember { mutableStateOf(if (availableBackups.isNotEmpty()) 0 else -1) }
    var isBuildingZip by remember { mutableStateOf(false) }

    val scopedMetrics = remember(metrics, selectedSite) {
        if (selectedSite.isBlank()) metrics else metrics.filter { it.siteName.trim() == selectedSite }
    }
    val summary = remember(scopedMetrics) { SiteHandoverSummary.compute(scopedMetrics) }
    val selectedBackup = availableBackups.getOrNull(selectedBackupIndex)

    fun buildInput(): SiteHandoverInput = SiteHandoverInput(
        siteName = selectedSite.ifBlank { "Ensemble des sites" },
        clientName = clientName.trim(),
        technicianName = technicianName.trim(),
        equipmentLabel = equipmentLabel.trim(),
        remarks = remarks.trim(),
        metrics = scopedMetrics,
        backupFileName = selectedBackup?.name,
        backupSizeBytes = selectedBackup?.length()
    )

    AlertDialog(
        onDismissRequest = { if (!isBuildingZip) onDismiss() },
        containerColor = palette.surface,
        icon = {
            Icon(
                imageVector = Icons.Default.Description,
                contentDescription = null,
                tint = palette.primary
            )
        },
        title = {
            Text(
                text = "PV de Réception Chantier",
                fontWeight = FontWeight.Bold,
                color = palette.textInk
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "${summary.totalRecords} mesure(s) · Statut : ${summary.status.label}",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = palette.primary
                )

                if (availableSites.size > 1) {
                    Text("Périmètre site", fontSize = 11.sp, color = palette.textMuted)
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedSite.isBlank(),
                            onClick = { selectedSite = "" },
                            label = { Text("Tous", fontSize = 11.sp) }
                        )
                        availableSites.take(2).forEach { site ->
                            FilterChip(
                                selected = selectedSite == site,
                                onClick = { selectedSite = site },
                                label = { Text(site.take(16), fontSize = 11.sp) }
                            )
                        }
                    }
                }

                OutlinedTextField(
                    value = clientName,
                    onValueChange = { clientName = it },
                    label = { Text("Client final", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_handover_client")
                )
                OutlinedTextField(
                    value = technicianName,
                    onValueChange = { technicianName = it },
                    label = { Text("Technicien installateur", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_handover_tech")
                )
                OutlinedTextField(
                    value = equipmentLabel,
                    onValueChange = { equipmentLabel = it },
                    label = { Text("Équipement / Site cible", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_handover_equipment")
                )
                OutlinedTextField(
                    value = remarks,
                    onValueChange = { remarks = it },
                    label = { Text("Observations (optionnel)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("input_handover_remarks")
                )

                if (availableBackups.isNotEmpty()) {
                    Text(
                        text = "Sauvegarde .rsc à joindre",
                        fontSize = 11.sp,
                        color = palette.textMuted
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        FilterChip(
                            selected = selectedBackupIndex == -1,
                            onClick = { selectedBackupIndex = -1 },
                            label = { Text("Aucune", fontSize = 11.sp) }
                        )
                        FilterChip(
                            selected = selectedBackupIndex == 0,
                            onClick = { selectedBackupIndex = 0 },
                            label = { Text(availableBackups.first().name.take(18), fontSize = 11.sp) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))

                Button(
                    onClick = {
                        SiteHandoverReportGenerator.printHandoverPdf(context, buildInput())
                        onDismiss()
                    },
                    enabled = !isBuildingZip,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = palette.primary,
                        contentColor = Color.White
                    ),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_handover_print_pdf")
                ) {
                    Icon(Icons.Default.PictureAsPdf, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Imprimer / PDF A4", fontWeight = FontWeight.Bold)
                }

                OutlinedButton(
                    onClick = {
                        isBuildingZip = true
                        scope.launch {
                            runCatching {
                                val zip = SiteHandoverReportGenerator.buildHandoverZipBundle(
                                    context = context,
                                    input = buildInput(),
                                    rscBackupFile = selectedBackup
                                )
                                SiteHandoverReportGenerator.shareBundleZip(
                                    context = context,
                                    zipFile = zip,
                                    siteName = selectedSite.ifBlank { "Chantier" }
                                )
                            }.onFailure { err ->
                                Toast.makeText(
                                    context,
                                    "Erreur génération ZIP : ${err.message}",
                                    Toast.LENGTH_LONG
                                ).show()
                            }.onSuccess {
                                onDismiss()
                            }
                            isBuildingZip = false
                        }
                    },
                    enabled = !isBuildingZip,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_handover_share_zip")
                ) {
                    if (isBuildingZip) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Archive, contentDescription = null, modifier = Modifier.size(18.dp))
                    }
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = if (selectedBackup != null) "Partager .zip + .rsc" else "Partager Bundle .zip",
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            Row(verticalAlignment = Alignment.CenterVertically) {
                TextButton(
                    onClick = onDismiss,
                    enabled = !isBuildingZip,
                    modifier = Modifier.testTag("btn_handover_cancel")
                ) {
                    Text("Fermer")
                }
            }
        }
    )
}
