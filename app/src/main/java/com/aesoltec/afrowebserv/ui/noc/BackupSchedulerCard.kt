package com.aesoltec.afrowebserv.ui.noc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoDelete
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.routeros.BackupSchedulerEngine
import com.aesoltec.afrowebserv.data.routeros.BackupSchedulerStore
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun BackupSchedulerCard(
    onSnapshotsChanged: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    var cfg by remember { mutableStateOf(BackupSchedulerStore.loadConfig(context)) }
    var maxCountText by remember { mutableStateOf(cfg.maxSnapshotsPerRouter.toString()) }
    var maxAgeText by remember { mutableStateOf(cfg.maxAgeDays.toString()) }
    var maxMbText by remember { mutableStateOf(cfg.maxTotalStorageMb.toString()) }
    var logs by remember { mutableStateOf(BackupSchedulerStore.getLogs(context)) }
    var storageStats by remember { mutableStateOf(BackupSchedulerEngine.getTotalStorageStats(context)) }
    var statusMsg by remember { mutableStateOf<String?>(null) }

    fun saveAndReschedule(newCfg: com.aesoltec.afrowebserv.data.routeros.ScheduledBackupConfig) {
        val finalCfg = newCfg.copy(
            maxSnapshotsPerRouter = maxCountText.toIntOrNull()?.coerceIn(1, 200) ?: 10,
            maxAgeDays = maxAgeText.toIntOrNull()?.coerceIn(1, 365) ?: 30,
            maxTotalStorageMb = maxMbText.toIntOrNull()?.coerceIn(2, 500) ?: 25
        )
        cfg = BackupSchedulerEngine.applySchedule(context, finalCfg)
        statusMsg = if (cfg.enabled) {
            "Planificateur actif · prochaine exécution : ${BackupSchedulerEngine.formatEpochShort(cfg.nextRunEpochMs)}"
        } else {
            "Planificateur désactivé."
        }
    }

    val usedBytes = storageStats.second
    val limitBytes = (cfg.maxTotalStorageMb.coerceAtLeast(2) * 1_048_576L).toFloat()
    val usageRatio = (usedBytes / limitBytes).coerceIn(0f, 1f)

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = modifier
            .fillMaxWidth()
            .testTag("card_backup_scheduler")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Schedule,
                    contentDescription = null,
                    tint = AfroGreenPrimary,
                    modifier = Modifier.size(20.dp)
                )
                Spacer(modifier = Modifier.width(8.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Sauvegardes auto & Rétention",
                        fontWeight = FontWeight.Bold,
                        color = AfroTextInk,
                        fontSize = 14.sp
                    )
                    Text(
                        text = if (cfg.enabled) {
                            "Actif (toutes les ${cfg.intervalHours}h) · Suivant : ${BackupSchedulerEngine.formatEpochShort(cfg.nextRunEpochMs)}"
                        } else {
                            "Inactif · planification automatique désactivée"
                        },
                        fontSize = 11.sp,
                        color = if (cfg.enabled) AfroSuccess else AfroTextMuted
                    )
                }
                Switch(
                    checked = cfg.enabled,
                    onCheckedChange = { enabled ->
                        saveAndReschedule(cfg.copy(enabled = enabled))
                    },
                    modifier = Modifier.testTag("switch_backup_scheduler")
                )
            }

            // Storage quota progress bar
            Surface(
                color = AfroBackground,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(
                            text = "Stockage local : ${storageStats.first} snapshot(s)",
                            fontSize = 11.sp,
                            color = AfroTextInk,
                            fontWeight = FontWeight.Medium
                        )
                        Text(
                            text = "${BackupSchedulerEngine.formatBytesShort(usedBytes)} / ${cfg.maxTotalStorageMb} Mo",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (usageRatio > 0.85f) AfroError else AfroGreenPrimary
                        )
                    }
                    LinearProgressIndicator(
                        progress = { usageRatio },
                        modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                        color = if (usageRatio > 0.85f) AfroError else AfroGreenPrimary,
                        trackColor = AfroOutline
                    )
                    if (cfg.lastRunEpochMs > 0L) {
                        Text(
                            text = "Dernière exécution : ${BackupSchedulerEngine.formatEpochShort(cfg.lastRunEpochMs)}",
                            fontSize = 10.sp,
                            color = AfroTextMuted
                        )
                    }
                }
            }

            // Interval selector
            Text("Fréquence", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk)
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                listOf(1 to "1 h", 6 to "6 h", 12 to "12 h", 24 to "24 h", 168 to "7 j").forEach { (hours, label) ->
                    FilterChip(
                        selected = cfg.intervalHours == hours,
                        onClick = { saveAndReschedule(cfg.copy(intervalHours = hours)) },
                        label = { Text(label, fontSize = 11.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroGreenContainer,
                            selectedLabelColor = AfroGreenPrimary
                        )
                    )
                }
            }

            // Options row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilterChip(
                    selected = cfg.wifiOnly,
                    onClick = { saveAndReschedule(cfg.copy(wifiOnly = !cfg.wifiOnly)) },
                    label = { Text("Wi-Fi seul", fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AfroInfoContainer,
                        selectedLabelColor = AfroInfo
                    ),
                    modifier = Modifier.weight(1f)
                )
                FilterChip(
                    selected = cfg.saveOnRouterToo,
                    onClick = { saveAndReschedule(cfg.copy(saveOnRouterToo = !cfg.saveOnRouterToo)) },
                    label = { Text("+ .backup routeur", fontSize = 11.sp) },
                    colors = FilterChipDefaults.filterChipColors(
                        selectedContainerColor = AfroGreenContainer,
                        selectedLabelColor = AfroGreenPrimary
                    ),
                    modifier = Modifier.weight(1f)
                )
            }

            // Retention policy limits
            Text("Politique de rétention locale", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextInk)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                OutlinedTextField(
                    value = maxCountText,
                    onValueChange = { maxCountText = it.filter { c -> c.isDigit() } },
                    label = { Text("Max/routeur", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = maxAgeText,
                    onValueChange = { maxAgeText = it.filter { c -> c.isDigit() } },
                    label = { Text("Âge (j)", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
                OutlinedTextField(
                    value = maxMbText,
                    onValueChange = { maxMbText = it.filter { c -> c.isDigit() } },
                    label = { Text("Quota Mo", fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.weight(1f)
                )
            }

            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                Button(
                    onClick = {
                        saveAndReschedule(cfg)
                        BackupSchedulerEngine.triggerImmediateRun(context, ignoreWifiConstraint = true)
                        statusMsg = "Sauvegarde périodique lancée en arrière-plan…"
                        logs = BackupSchedulerStore.getLogs(context)
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_run_scheduled_backup_now")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Lancer", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                OutlinedButton(
                    onClick = {
                        val updatedCfg = cfg.copy(
                            maxSnapshotsPerRouter = maxCountText.toIntOrNull()?.coerceIn(1, 200) ?: 10,
                            maxAgeDays = maxAgeText.toIntOrNull()?.coerceIn(1, 365) ?: 30,
                            maxTotalStorageMb = maxMbText.toIntOrNull()?.coerceIn(2, 500) ?: 25
                        )
                        BackupSchedulerStore.saveConfig(context, updatedCfg)
                        cfg = updatedCfg
                        val res = BackupSchedulerEngine.applyRetentionPolicies(context, updatedCfg)
                        storageStats = res.remainingCount to res.remainingBytes
                        logs = BackupSchedulerStore.getLogs(context)
                        onSnapshotsChanged()
                        statusMsg = "Rétention appliquée : ${res.prunedCount} supprimé(s), ${BackupSchedulerEngine.formatBytesShort(res.freedBytes)} libérés."
                    },
                    shape = RoundedCornerShape(10.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp).testTag("btn_apply_retention_now")
                ) {
                    Icon(Icons.Default.AutoDelete, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Purger", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
            }

            if (statusMsg != null) {
                Surface(
                    color = AfroInfoContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(statusMsg ?: "", fontSize = 11.sp, color = AfroInfo, modifier = Modifier.padding(8.dp))
                }
            }

            if (logs.isNotEmpty()) {
                Text("Journal des tâches planifiées", fontSize = 11.sp, fontWeight = FontWeight.Bold, color = AfroTextMuted)
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    logs.take(5).forEach { entry ->
                        val (bg, fg) = when (entry.status) {
                            "OK" -> AfroSuccessContainer to AfroSuccess
                            "ERR" -> AfroErrorContainer to AfroError
                            "PRUNE" -> AfroWarningBg to AfroWarningText
                            else -> AfroBackground to AfroTextMuted
                        }
                        Surface(color = bg, shape = RoundedCornerShape(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Column(modifier = Modifier.padding(8.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${entry.status} · ${entry.routerName}", fontSize = 10.sp, fontWeight = FontWeight.Bold, color = fg)
                                    Text(entry.timestamp, fontFamily = JetBrainsMonoFontFamily, fontSize = 9.sp, color = AfroTextMuted)
                                }
                                Text(entry.message, fontSize = 10.sp, color = AfroTextInk)
                            }
                        }
                    }
                }
            }
        }
    }
}
