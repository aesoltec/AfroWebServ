package com.aesoltec.afrowebserv.ui.antennes

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.aesoltec.afrowebserv.data.network.AntennaReportSummary
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroGoldContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted

@Composable
internal fun ClearAlignmentLogsDialog(
    logCount: Int,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Effacer le journal ?") },
        text = { Text("Toutes les mesures d'alignement enregistrées ($logCount) seront supprimées de cet appareil.") },
        confirmButton = {
            Button(
                onClick = onConfirm,
                colors = ButtonDefaults.buttonColors(containerColor = AfroError)
            ) {
                Text("Effacer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
internal fun AntennaPdfReportDialog(
    previewSummary: AntennaReportSummary,
    hasFresnel: Boolean,
    reportClientName: String,
    onClientNameChange: (String) -> Unit,
    reportTechName: String,
    onTechNameChange: (String) -> Unit,
    reportNote: String,
    onNoteChange: (String) -> Unit,
    isGeneratingPdf: Boolean,
    onSharePdf: () -> Unit,
    onSavePdf: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = { if (!isGeneratingPdf) onDismiss() },
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.PictureAsPdf, contentDescription = null, tint = AfroGreenPrimary)
                Text("Rapport PDF client", fontWeight = FontWeight.Bold)
            }
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Surface(
                    color = if (previewSummary.isThresholdMet) AfroSuccessContainer else AfroGoldContainer,
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = buildString {
                            append("Statut : ${previewSummary.validationLabel}")
                            previewSummary.bestRssiDbm?.let { append(" · Pic $it dBm") }
                            append(" · ${previewSummary.sampleCount} éch. / ${previewSummary.logCount} pt(s)")
                            if (hasFresnel) append(" · Fresnel inclus")
                        },
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.SemiBold,
                        color = if (previewSummary.isThresholdMet) AfroSuccess else AfroGoldDark,
                        modifier = Modifier.padding(10.dp)
                    )
                }
                OutlinedTextField(
                    value = reportClientName,
                    onValueChange = onClientNameChange,
                    label = { Text("Client / Nom du site", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_pdf_client_name")
                )
                OutlinedTextField(
                    value = reportTechName,
                    onValueChange = onTechNameChange,
                    label = { Text("Technicien installateur", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_pdf_tech_name")
                )
                OutlinedTextField(
                    value = reportNote,
                    onValueChange = onNoteChange,
                    label = { Text("Observations de recette", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth().testTag("input_pdf_notes")
                )
                Text(
                    text = "Le PDF A4 inclut le graphique RSSI/CCQ, la boussole d'azimut, le profil Fresnel (si calculé), les relevés validés et le bloc signature.",
                    style = MaterialTheme.typography.labelSmall,
                    color = AfroTextMuted
                )
            }
        },
        confirmButton = {
            Button(
                onClick = onSharePdf,
                enabled = !isGeneratingPdf,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                modifier = Modifier.testTag("btn_pdf_share")
            ) {
                Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (isGeneratingPdf) "Génération…" else "Partager PDF")
            }
        },
        dismissButton = {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                TextButton(
                    onClick = onSavePdf,
                    enabled = !isGeneratingPdf,
                    modifier = Modifier.testTag("btn_pdf_save_saf")
                ) {
                    Text("Enregistrer")
                }
                TextButton(
                    onClick = onDismiss,
                    enabled = !isGeneratingPdf
                ) {
                    Text("Fermer")
                }
            }
        }
    )
}
