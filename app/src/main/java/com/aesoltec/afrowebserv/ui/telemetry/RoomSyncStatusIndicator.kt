package com.aesoltec.afrowebserv.ui.telemetry

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.OpenInNew
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aesoltec.afrowebserv.data.telemetry.FieldLogRepository
import com.aesoltec.afrowebserv.data.telemetry.FieldMetricCategory
import com.aesoltec.afrowebserv.data.telemetry.FieldSyncStatus
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Reusable UI component to monitor offline Room database synchronization progress.
 * Provides both an expandable dashboard card ([RoomSyncStatusCard]) and a compact
 * indicator pill ([RoomSyncStatusPill]) for headers and quick action bars.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoomSyncStatusCard(
    modifier: Modifier = Modifier,
    onOpenJournal: () -> Unit,
    repository: FieldLogRepository = FieldLogRepository.getInstance(LocalContext.current)
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()

    val allMetrics by repository.observeAllMetrics().collectAsStateWithLifecycle(initialValue = emptyList())
    val pendingCount by repository.observePendingCount().collectAsStateWithLifecycle(initialValue = 0)

    val totalCount = allMetrics.size
    val syncedCount = allMetrics.count { it.syncStatus == FieldSyncStatus.SYNCED }

    var isSyncing by remember { mutableStateOf(false) }
    var syncFeedbackMessage by remember { mutableStateOf<String?>(null) }

    val lastSyncedMetric = remember(allMetrics) {
        allMetrics.filter { it.syncStatus == FieldSyncStatus.SYNCED && it.syncedAtMs != null }
            .maxByOrNull { it.syncedAtMs ?: 0L }
    }

    val isOnline = remember(isSyncing, pendingCount) { isNetworkAvailable(context) }

    val transition = rememberInfiniteTransition(label = "sync_pulse")
    val syncRotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )

    val progressFraction = if (totalCount == 0) 1f else (syncedCount.toFloat() / totalCount).coerceIn(0f, 1f)

    val cardBg = when {
        isSyncing -> AfroInfoContainer
        pendingCount > 0 -> AfroGoldContainer.copy(alpha = 0.55f)
        totalCount == 0 -> Color.White
        else -> AfroGreenContainer.copy(alpha = 0.45f)
    }

    val cardBorder = when {
        isSyncing -> AfroInfo
        pendingCount > 0 -> AfroGoldDark
        else -> AfroOutline
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(1.dp, cardBorder),
        modifier = modifier
            .fillMaxWidth()
            .testTag("room_sync_status_card")
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            // Header Row: Status icon + title + connectivity chip
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isSyncing -> AfroInfo.copy(alpha = 0.15f)
                                    pendingCount > 0 -> AfroGoldDark.copy(alpha = 0.15f)
                                    else -> AfroGreenPrimary.copy(alpha = 0.15f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isSyncing) {
                            Icon(
                                imageVector = Icons.Default.CloudSync,
                                contentDescription = "Synchronisation en cours",
                                tint = AfroInfo,
                                modifier = Modifier
                                    .size(20.dp)
                                    .rotate(syncRotation)
                            )
                        } else if (pendingCount > 0) {
                            Icon(
                                imageVector = Icons.Default.CloudQueue,
                                contentDescription = "Mesures en attente",
                                tint = AfroGoldDark,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = "Télémétrie synchronisée",
                                tint = AfroGreenPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column {
                        Text(
                            text = when {
                                isSyncing -> "Synchronisation en cours…"
                                pendingCount > 0 -> "$pendingCount mesure(s) hors-ligne en attente"
                                totalCount == 0 -> "Télémétrie Room inactive (aucun log)"
                                else -> "Base Room 100% synchronisée"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = AfroTextInk
                        )
                        Text(
                            text = when {
                                isSyncing -> "Transmission du lot vers le point central"
                                pendingCount > 0 -> "Données persistées en SQLite local (Room)"
                                lastSyncedMetric != null -> "Dernière synchro : ${formatEpoch(lastSyncedMetric.syncedAtMs ?: 0L)}"
                                else -> "Prêt pour capture terrain hors-ligne"
                            },
                            fontSize = 11.sp,
                            color = AfroTextMuted
                        )
                    }
                }

                // Connectivity indicator badge
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = if (isOnline) AfroGreenContainer else AfroErrorContainer,
                    border = BorderStroke(1.dp, if (isOnline) AfroGreenPrimary else AfroError),
                    modifier = Modifier.testTag("badge_connectivity_status")
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Icon(
                            imageVector = if (isOnline) Icons.Default.Wifi else Icons.Default.WifiOff,
                            contentDescription = if (isOnline) "En ligne" else "Hors ligne",
                            tint = if (isOnline) AfroGreenPrimary else AfroError,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (isOnline) "En ligne" else "Hors-ligne",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isOnline) AfroGreenPrimary else AfroError
                        )
                    }
                }
            }

            // Sync Progress Indicator
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Progression : $syncedCount / $totalCount enregistrement(s)",
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = AfroTextMuted
                    )
                    Text(
                        text = "${(progressFraction * 100).toInt()}%",
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (pendingCount > 0) AfroGoldDark else AfroGreenPrimary
                    )
                }

                if (isSyncing) {
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = AfroInfo,
                        trackColor = AfroInfo.copy(alpha = 0.2f)
                    )
                } else {
                    LinearProgressIndicator(
                        progress = { progressFraction },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp)),
                        color = if (pendingCount > 0) AfroGoldDark else AfroGreenPrimary,
                        trackColor = Color.LightGray.copy(alpha = 0.3f)
                    )
                }
            }

            // Breakdown by category chips (RF, Débit, Diag, Audit)
            if (totalCount > 0) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val countRf = allMetrics.count { it.category == FieldMetricCategory.ANTENNA_ALIGNMENT }
                    val countSpeed = allMetrics.count { it.category == FieldMetricCategory.SPEED_TEST }
                    val countDiag = allMetrics.count { it.category == FieldMetricCategory.NET_DIAG }
                    val countAudit = allMetrics.count { it.category == FieldMetricCategory.ROUTEROS_AUDIT }

                    if (countRf > 0) {
                        CategoryPill("Antennes RF", countRf)
                    }
                    if (countSpeed > 0) {
                        CategoryPill("Débit / Jitter", countSpeed)
                    }
                    if (countDiag > 0) {
                        CategoryPill("Diag IP / Ports", countDiag)
                    }
                    if (countAudit > 0) {
                        CategoryPill("Audit RouterOS", countAudit)
                    }
                }
            }

            // Optional Feedback message
            AnimatedVisibility(visible = syncFeedbackMessage != null) {
                Surface(
                    color = AfroSuccessContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = AfroSuccess,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = syncFeedbackMessage.orEmpty(),
                            fontSize = 11.sp,
                            color = AfroTextInk
                        )
                    }
                }
            }

            // Action Buttons Row (min 48.dp touch target)
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Button(
                    onClick = {
                        if (pendingCount == 0) {
                            Toast.makeText(context, "Aucune mesure en attente de synchronisation.", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        scope.launch {
                            isSyncing = true
                            syncFeedbackMessage = null
                            // Simulated sync latency to give clear visual feedback
                            delay(1100)
                            repository.markAllPendingSynced()
                            isSyncing = false
                            syncFeedbackMessage = "$pendingCount mesure(s) synchronisée(s) avec succès."
                            Toast.makeText(context, "Synchronisation du lot Room réussie.", Toast.LENGTH_SHORT).show()
                        }
                    },
                    enabled = !isSyncing && pendingCount > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AfroGreenPrimary,
                        disabledContainerColor = Color(0xFFD6E2DC)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .height(48.dp)
                        .testTag("btn_room_sync_now")
                ) {
                    if (isSyncing) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Synchro…", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (pendingCount > 0) "Synchroniser ($pendingCount)" else "Synchronisé",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenJournal,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = AfroGreenPrimary),
                    border = BorderStroke(1.dp, AfroGreenPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .height(48.dp)
                        .testTag("btn_room_sync_view_log")
                ) {
                    Icon(Icons.Default.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Journal", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/**
 * Compact chip pill variant for app bars, headers or tool cards.
 */
@Composable
fun RoomSyncStatusPill(
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    repository: FieldLogRepository = FieldLogRepository.getInstance(LocalContext.current)
) {
    val pendingCount by repository.observePendingCount().collectAsStateWithLifecycle(initialValue = 0)
    val hasPending = pendingCount > 0

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (hasPending) AfroGoldContainer else AfroGreenContainer,
        border = BorderStroke(1.dp, if (hasPending) AfroGoldDark else AfroGreenPrimary),
        modifier = modifier
            .clip(RoundedCornerShape(16.dp))
            .clickable { onClick() }
            .testTag("room_sync_status_pill")
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = if (hasPending) Icons.Default.CloudQueue else Icons.Default.CloudDone,
                contentDescription = if (hasPending) "$pendingCount en attente" else "Synchronisé",
                tint = if (hasPending) AfroGoldDark else AfroGreenPrimary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (hasPending) "$pendingCount en attente" else "Room Sync OK",
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                color = if (hasPending) AfroGoldDark else AfroGreenPrimary
            )
        }
    }
}

@Composable
private fun CategoryPill(label: String, count: Int) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = Color.White,
        border = BorderStroke(0.5.dp, Color(0xFFD4DFDA))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                color = AfroTextMuted
            )
            Text(
                text = count.toString(),
                fontSize = 10.sp,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.Bold,
                color = AfroGreenPrimary
            )
        }
    }
}

private fun isNetworkAvailable(context: Context): Boolean {
    val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager ?: return false
    val activeNet = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(activeNet) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

private fun formatEpoch(epochMs: Long): String {
    if (epochMs <= 0L) return "Jamais"
    return SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(Date(epochMs))
}
