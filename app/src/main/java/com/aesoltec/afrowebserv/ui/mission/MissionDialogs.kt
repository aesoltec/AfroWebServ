package com.aesoltec.afrowebserv.ui.mission

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import com.aesoltec.afrowebserv.data.mission.ParsedMissionDocument
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import com.aesoltec.afrowebserv.data.mission.MissionLot
import com.aesoltec.afrowebserv.data.mission.MissionTask
import com.aesoltec.afrowebserv.data.mission.MissionTaskStatus
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted

@Composable
fun UpdateTaskStatusDialog(
    task: MissionTask,
    onDismiss: () -> Unit,
    onConfirm: (MissionTaskStatus, String, String) -> Unit
) {
    var selectedStatus by remember(task) { mutableStateOf(task.status) }
    var commitOrDate by remember(task) { mutableStateOf(if (task.commitOrDate == "—") "" else task.commitOrDate) }
    var shortNotes by remember(task) { mutableStateOf(task.shortNotes) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Statut · ${task.id}", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(10.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(task.title, fontSize = 13.sp, color = AfroTextMuted)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MissionTaskStatus.entries.forEach { st ->
                        FilterChip(
                            selected = selectedStatus == st,
                            onClick = { selectedStatus = st },
                            label = { Text(st.label) },
                            modifier = Modifier.testTag("chip_status_${st.name.lowercase()}")
                        )
                    }
                }
                OutlinedTextField(
                    value = commitOrDate,
                    onValueChange = { commitOrDate = it },
                    label = { Text("Date ou hash commit", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    placeholder = { Text("ex: 2026-12-30 / a1b2c3d", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = shortNotes,
                    onValueChange = { shortNotes = it },
                    label = { Text("Note courte (tableau)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(selectedStatus, commitOrDate, shortNotes) },
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                modifier = Modifier.testTag("btn_confirm_task_status")
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
fun AddMissionTaskDialog(
    onDismiss: () -> Unit,
    onAdd: (id: String, lot: MissionLot, title: String, files: String, problem: String, fix: String) -> Unit
) {
    var taskId by remember { mutableStateOf("") }
    var selectedLot by remember { mutableStateOf(MissionLot.INNOVATION) }
    var title by remember { mutableStateOf("") }
    var filesConcerned by remember { mutableStateOf("") }
    var problem by remember { mutableStateOf("") }
    var expectedFix by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Nouvelle tâche / proposition", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    MissionLot.entries.filter { it != MissionLot.ALL }.forEach { lot ->
                        FilterChip(
                            selected = selectedLot == lot,
                            onClick = { selectedLot = lot },
                            label = { Text(lot.label, fontSize = 12.sp) }
                        )
                    }
                }
                OutlinedTextField(
                    value = taskId,
                    onValueChange = { taskId = it },
                    label = { Text("Identifiant (ex: CORR-06, INNOV-08)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_new_task_id")
                )
                OutlinedTextField(
                    value = title,
                    onValueChange = { title = it },
                    label = { Text("Titre de la tâche *", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_new_task_title")
                )
                OutlinedTextField(
                    value = filesConcerned,
                    onValueChange = { filesConcerned = it },
                    label = { Text("Fichiers concernés", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = problem,
                    onValueChange = { problem = it },
                    label = { Text("Problème ou valeur terrain", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = expectedFix,
                    onValueChange = { expectedFix = it },
                    label = { Text("Correction ou pistes techniques", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(taskId, selectedLot, title, filesConcerned, problem, expectedFix) },
                enabled = title.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                modifier = Modifier.testTag("btn_confirm_add_task")
            ) {
                Text("Ajouter")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
fun AddMissionLogDialog(
    onDismiss: () -> Unit,
    onAddLog: (
        taskIds: String,
        filesSummary: String,
        technicalSummary: String,
        buildStatus: String,
        testStatus: String,
        attentionPoints: String
    ) -> Unit
) {
    var taskIds by remember { mutableStateOf("") }
    var filesSummary by remember { mutableStateOf("") }
    var technicalSummary by remember { mutableStateOf("") }
    var buildStatus by remember { mutableStateOf("OK") }
    var testStatus by remember { mutableStateOf("OK") }
    var attentionPoints by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Ajouter au journal d’intervention", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                OutlinedTextField(
                    value = taskIds,
                    onValueChange = { taskIds = it },
                    label = { Text("Tâche(s) (ex: CORR-01, SEC-03)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_log_tasks")
                )
                OutlinedTextField(
                    value = filesSummary,
                    onValueChange = { filesSummary = it },
                    label = { Text("Fichiers modifiés (1 par ligne)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth().testTag("input_log_files")
                )
                OutlinedTextField(
                    value = technicalSummary,
                    onValueChange = { technicalSummary = it },
                    label = { Text("Résumé technique *", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    maxLines = 4,
                    modifier = Modifier.fillMaxWidth().testTag("input_log_summary")
                )
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = buildStatus,
                        onValueChange = { buildStatus = it },
                        label = { Text("Build", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = testStatus,
                        onValueChange = { testStatus = it },
                        label = { Text("Tests", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(
                    value = attentionPoints,
                    onValueChange = { attentionPoints = it },
                    label = { Text("Points d’attention / Reste à faire", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    maxLines = 2,
                    modifier = Modifier.fillMaxWidth()
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onAddLog(taskIds, filesSummary, technicalSummary, buildStatus, testStatus, attentionPoints)
                },
                enabled = technicalSummary.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                modifier = Modifier.testTag("btn_confirm_add_log")
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
fun ConfirmResetMissionDialog(
    onDismiss: () -> Unit,
    onConfirmReset: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Réinitialiser mission.md ?", fontWeight = FontWeight.Bold) },
        text = {
            Text(
                "Cette action supprime les modifications locales enregistrées sur l’appareil et recharge la version d’origine embarquée depuis /mission/mission.md."
            )
        },
        confirmButton = {
            Button(
                onClick = onConfirmReset,
                colors = ButtonDefaults.buttonColors(containerColor = AfroError),
                modifier = Modifier.testTag("btn_confirm_reset_mission")
            ) {
                Text("Réinitialiser")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
fun ExportMissionPdfDialog(
    doc: ParsedMissionDocument,
    onDismiss: () -> Unit,
    onPrintPdf: (technicianName: String) -> Unit,
    onExportHtml: (technicianName: String) -> Unit,
    onShareReport: (technicianName: String) -> Unit
) {
    var technicianName by remember { mutableStateOf("Technicien Réseaux & Systèmes AESOLTEC") }
    val totalTasks = doc.tasks.size
    val doneTasks = doc.tasks.count { it.status == MissionTaskStatus.DONE }
    val progressPct = if (totalTasks == 0) 100 else (doneTasks * 100) / totalTasks

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(
                    imageVector = Icons.Default.PictureAsPdf,
                    contentDescription = null,
                    tint = AfroGreenPrimary,
                    modifier = Modifier.size(24.dp)
                )
                Text("Dossier de Mission (PDF)", fontWeight = FontWeight.Bold, fontSize = 18.sp)
            }
        },
        text = {
            Column(
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.verticalScroll(rememberScrollState())
            ) {
                Text(
                    text = "Générez un rapport officiel d'audit et d'exécution technique prêt pour impression ou enregistrement PDF pour le client et la direction technique.",
                    fontSize = 12.sp,
                    color = AfroTextMuted
                )

                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = AfroGreenContainer.copy(alpha = 0.5f)),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(12.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Avancement mission.md",
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AfroTextInk
                            )
                            Text(
                                text = "$doneTasks / $totalTasks ($progressPct%)",
                                fontSize = 12.sp,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = AfroGreenPrimary
                            )
                        }
                        LinearProgressIndicator(
                            progress = { progressPct / 100f },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp)),
                            color = AfroGreenPrimary,
                            trackColor = Color.LightGray.copy(alpha = 0.3f)
                        )
                        Text(
                            text = "Inclut la synthèse par lot, les $totalTasks tâches, l'audit détaillé, le journal d'exécution et les visas de signature.",
                            fontSize = 11.sp,
                            color = AfroTextMuted
                        )
                    }
                }

                OutlinedTextField(
                    value = technicianName,
                    onValueChange = { technicianName = it },
                    label = { Text("Nom du technicien / opérateur", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    placeholder = { Text("ex: Nom & Prénom", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier
                        .fillMaxWidth()
                        .testTag("input_mission_pdf_tech_name")
                )

                // Action buttons inside dialog
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Button(
                        onClick = { onPrintPdf(technicianName.trim().ifBlank { "Technicien Réseau" }) },
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 48.dp)
                            .testTag("btn_mission_print_pdf_now")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Imprimer / Enregistrer en PDF (A4)", fontWeight = FontWeight.Bold)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = { onShareReport(technicianName.trim().ifBlank { "Technicien Réseau" }) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_mission_share_pdf_report")
                        ) {
                            Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Partager", fontSize = 12.sp)
                        }

                        OutlinedButton(
                            onClick = { onExportHtml(technicianName.trim().ifBlank { "Technicien Réseau" }) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                                .testTag("btn_mission_export_html_report")
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("HTML brut", fontSize = 12.sp)
                        }
                    }
                }
            }
        },
        confirmButton = {},
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                modifier = Modifier.testTag("btn_close_mission_pdf_dialog")
            ) {
                Text("Fermer")
            }
        }
    )
}

