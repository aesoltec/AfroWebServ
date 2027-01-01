package com.aesoltec.afrowebserv.ui.telemetry

import android.content.Context
import android.net.ConnectivityManager
import android.net.Network
import android.net.NetworkCapabilities
import android.net.NetworkRequest
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.SaveAlt
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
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
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.data.telemetry.FieldWebhookConfigStore
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * Reusable UI component to monitor local Room database export/sync progress.
 * Because AfroWebServ operates strictly offline-first with no cloud server, pending records
 * are genuinely exported to a user-chosen JSON bundle via Android's Storage Access Framework
 * (SAF) and marked synced only after the file write succeeds.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun RoomSyncStatusCard(
    modifier: Modifier = Modifier,
    onOpenJournal: () -> Unit,
    repository: FieldLogRepository? = null
) {
    val context = LocalContext.current
    val repo = repository ?: remember(context) { FieldLogRepository.getInstance(context) }
    val scope = rememberCoroutineScope()

    val allMetrics by repo.observeAllMetrics().collectAsStateWithLifecycle(initialValue = emptyList())
    val pendingCount by repo.observePendingCount().collectAsStateWithLifecycle(initialValue = 0)

    val totalCount = allMetrics.size
    val syncedCount = remember(allMetrics) {
        allMetrics.count { it.syncStatus == FieldSyncStatus.SYNCED }
    }
    val categoryCounts = remember(allMetrics) {
        mapOf(
            FieldMetricCategory.ANTENNA_ALIGNMENT to allMetrics.count { it.category == FieldMetricCategory.ANTENNA_ALIGNMENT },
            FieldMetricCategory.SPEED_TEST to allMetrics.count { it.category == FieldMetricCategory.SPEED_TEST },
            FieldMetricCategory.NET_DIAG to allMetrics.count { it.category == FieldMetricCategory.NET_DIAG },
            FieldMetricCategory.ROUTEROS_AUDIT to allMetrics.count { it.category == FieldMetricCategory.ROUTEROS_AUDIT }
        )
    }

    var isExporting by remember { mutableStateOf(false) }
    var feedbackMessage by remember { mutableStateOf<String?>(null) }
    var feedbackIsError by remember { mutableStateOf(false) }

    val lastSyncedMetric = remember(allMetrics) {
        allMetrics.filter { it.syncStatus == FieldSyncStatus.SYNCED && it.syncedAtMs != null }
            .maxByOrNull { it.syncedAtMs ?: 0L }
    }

    val isOnline = rememberConnectivityState(context)

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri == null) {
            isExporting = false
            return@rememberLauncherForActivityResult
        }
        val pendingSnapshot = allMetrics.filter { it.syncStatus == FieldSyncStatus.PENDING }
        if (pendingSnapshot.isEmpty()) {
            isExporting = false
            return@rememberLauncherForActivityResult
        }
        scope.launch {
            isExporting = true
            feedbackMessage = null
            feedbackIsError = false
            val result = withContext(Dispatchers.IO) {
                runCatching {
                    val jsonPayload = repo.buildOfflineSyncBundleJson(pendingSnapshot)
                    val bytes = jsonPayload.toByteArray(Charsets.UTF_8)
                    val out = context.contentResolver.openOutputStream(uri)
                        ?: throw IllegalStateException("Impossible d'ouvrir le fichier cible.")
                    out.use { stream ->
                        stream.write(bytes)
                        stream.flush()
                    }
                    repo.markBatchSynced(pendingSnapshot.map { it.id })
                    Pair(pendingSnapshot.size, bytes.size)
                }
            }
            isExporting = false
            result.onSuccess { (count, sizeBytes) ->
                val kb = String.format(Locale.ROOT, "%.1f Ko", sizeBytes / 1024.0)
                feedbackIsError = false
                feedbackMessage = "$count mesure(s) exportée(s) en JSON ($kb) et marquée(s) archivée(s)."
                Toast.makeText(context, "Lot JSON exporté ($kb).", Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                feedbackIsError = true
                feedbackMessage = "Échec d'export : ${err.message ?: "écriture interrompue"}"
                Toast.makeText(context, "Export annulé : aucune mesure marquée.", Toast.LENGTH_LONG).show()
            }
        }
    }

    val progressFraction = if (totalCount == 0) 1f else (syncedCount.toFloat() / totalCount).coerceIn(0f, 1f)

    val palette = LocalAfroPalette.current
    var showWebhookDialog by remember { mutableStateOf(false) }
    val webhookConfigured = remember(showWebhookDialog) { FieldWebhookConfigStore.load(context).isConfigured }

    val cardBg = when {
        palette.isAmoledSunlight -> palette.surface
        isExporting -> palette.infoContainer
        pendingCount > 0 -> palette.secondaryContainer.copy(alpha = 0.55f)
        totalCount == 0 -> palette.surface
        else -> palette.primaryContainer.copy(alpha = 0.45f)
    }

    val cardBorder = when {
        isExporting -> palette.info
        pendingCount > 0 -> palette.secondary
        else -> palette.outline
    }

    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = cardBg),
        border = BorderStroke(palette.cardBorderWidth, cardBorder),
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
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Box(
                        modifier = Modifier
                            .size(36.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    isExporting -> AfroInfo.copy(alpha = 0.15f)
                                    pendingCount > 0 -> AfroGoldDark.copy(alpha = 0.15f)
                                    else -> AfroGreenPrimary.copy(alpha = 0.15f)
                                }
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        if (isExporting) {
                            RotatingSyncIcon()
                        } else if (pendingCount > 0) {
                            Icon(
                                imageVector = Icons.Default.CloudQueue,
                                contentDescription = "Mesures en attente d'export",
                                tint = AfroGoldDark,
                                modifier = Modifier.size(20.dp)
                            )
                        } else {
                            Icon(
                                imageVector = Icons.Default.CloudDone,
                                contentDescription = "Journal Room à jour",
                                tint = AfroGreenPrimary,
                                modifier = Modifier.size(20.dp)
                            )
                        }
                    }

                    Column {
                        Text(
                            text = when {
                                isExporting -> "Export du lot JSON en cours…"
                                pendingCount > 0 -> "$pendingCount mesure(s) locale(s) à exporter"
                                totalCount == 0 -> "Journal Room vide (prêt hors-ligne)"
                                else -> "Toutes les mesures sont archivées"
                            },
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold,
                            color = AfroTextInk
                        )
                        Text(
                            text = when {
                                isExporting -> "Écriture directe vers le fichier sélectionné"
                                pendingCount > 0 -> "Stockage SQLite local (aucun serveur distant requis)"
                                lastSyncedMetric != null -> "Dernier export : ${formatEpoch(lastSyncedMetric.syncedAtMs ?: 0L)}"
                                else -> "Capture terrain persistée en local (Room)"
                            },
                            fontSize = 11.sp,
                            color = AfroTextMuted
                        )
                    }
                }

                Spacer(modifier = Modifier.width(6.dp))

                // Real-time connectivity indicator badge via NetworkCallback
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
                            contentDescription = if (isOnline) "Réseau actif" else "Hors ligne",
                            tint = if (isOnline) AfroGreenPrimary else AfroError,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = if (isOnline) "Réseau OK" else "Hors-ligne",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = if (isOnline) AfroGreenPrimary else AfroError
                        )
                    }
                }
            }

            // Export Progress Indicator
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        text = "Archivés : $syncedCount / $totalCount mesure(s)",
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        color = AfroTextMuted
                    )
                    Text(
                        text = String.format(Locale.ROOT, "%d%%", (progressFraction * 100).toInt()),
                        fontSize = 11.sp,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontWeight = FontWeight.Bold,
                        color = if (pendingCount > 0) AfroGoldDark else AfroGreenPrimary
                    )
                }

                if (isExporting) {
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

            // Breakdown by category chips
            if (totalCount > 0) {
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    val countRf = categoryCounts[FieldMetricCategory.ANTENNA_ALIGNMENT] ?: 0
                    val countSpeed = categoryCounts[FieldMetricCategory.SPEED_TEST] ?: 0
                    val countDiag = categoryCounts[FieldMetricCategory.NET_DIAG] ?: 0
                    val countAudit = categoryCounts[FieldMetricCategory.ROUTEROS_AUDIT] ?: 0

                    if (countRf > 0) CategoryPill("Antennes RF", countRf)
                    if (countSpeed > 0) CategoryPill("Débit / Jitter", countSpeed)
                    if (countDiag > 0) CategoryPill("Diag IP / Ports", countDiag)
                    if (countAudit > 0) CategoryPill("Audit RouterOS", countAudit)
                }
            }

            // Optional feedback message
            AnimatedVisibility(visible = feedbackMessage != null) {
                Surface(
                    color = if (feedbackIsError) AfroErrorContainer else AfroSuccessContainer,
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            if (feedbackIsError) Icons.Default.ErrorOutline else Icons.Default.CheckCircle,
                            contentDescription = null,
                            tint = if (feedbackIsError) AfroError else AfroSuccess,
                            modifier = Modifier.size(14.dp)
                        )
                        Text(
                            text = feedbackMessage.orEmpty(),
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
                            Toast.makeText(context, "Aucune mesure en attente d'export.", Toast.LENGTH_SHORT).show()
                            return@Button
                        }
                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(Date())
                        runCatching {
                            exportJsonLauncher.launch("afrowebserv_room_sync_$stamp.json")
                        }.onFailure {
                            feedbackIsError = true
                            feedbackMessage = "Aucune application de fichiers disponible."
                        }
                    },
                    enabled = !isExporting && pendingCount > 0,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = AfroGreenPrimary,
                        disabledContainerColor = Color(0xFFD6E2DC)
                    ),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1.2f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_room_sync_now")
                ) {
                    if (isExporting) {
                        CircularProgressIndicator(
                            color = Color.White,
                            modifier = Modifier.size(16.dp),
                            strokeWidth = 2.dp
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Export…", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                    } else {
                        Icon(Icons.Default.SaveAlt, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(
                            text = if (pendingCount > 0) "Exporter JSON ($pendingCount)" else "À jour",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenJournal,
                    colors = ButtonDefaults.outlinedButtonColors(contentColor = palette.primary),
                    border = BorderStroke(1.dp, palette.primary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_room_sync_view_log")
                ) {
                    Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Journal", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            OutlinedButton(
                onClick = { showWebhookDialog = true },
                colors = ButtonDefaults.outlinedButtonColors(
                    contentColor = if (webhookConfigured) palette.primary else palette.textInk
                ),
                border = BorderStroke(1.dp, if (webhookConfigured) palette.primary else palette.outline),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_room_sync_webhook")
            ) {
                Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (webhookConfigured) "Webhook HTTPS (HMAC actif)" else "Configurer Webhook HTTPS (HMAC-SHA256)",
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold
                )
            }
        }
    }

    if (showWebhookDialog) {
        WebhookSyncConfigDialog(
            pendingCount = pendingCount,
            onDismiss = { showWebhookDialog = false },
            onSyncResultMessage = { msg, isErr ->
                feedbackMessage = msg
                feedbackIsError = isErr
            }
        )
    }
}

@Composable
private fun RotatingSyncIcon() {
    val transition = rememberInfiniteTransition(label = "sync_export_rotation")
    val syncRotation by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(
            animation = tween(1200, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "rotation"
    )
    Icon(
        imageVector = Icons.Default.CloudSync,
        contentDescription = "Export JSON en cours",
        tint = AfroInfo,
        modifier = Modifier
            .size(20.dp)
            .rotate(syncRotation)
    )
}

/**
 * Compact chip pill variant for app bars, headers or tool cards.
 */
@Composable
fun RoomSyncStatusPill(
    modifier: Modifier = Modifier,
    onClick: () -> Unit = {},
    repository: FieldLogRepository? = null
) {
    val context = LocalContext.current
    val repo = repository ?: remember(context) { FieldLogRepository.getInstance(context) }
    val pendingCount by repo.observePendingCount().collectAsStateWithLifecycle(initialValue = 0)
    val hasPending = pendingCount > 0

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = if (hasPending) AfroGoldContainer else AfroGreenContainer,
        border = BorderStroke(1.dp, if (hasPending) AfroGoldDark else AfroGreenPrimary),
        modifier = modifier
            .minimumInteractiveComponentSize()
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
                contentDescription = if (hasPending) "$pendingCount mesure(s) à exporter" else "Journal Room archivé",
                tint = if (hasPending) AfroGoldDark else AfroGreenPrimary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = if (hasPending) "$pendingCount à exporter" else "Room OK",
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

@Composable
private fun rememberConnectivityState(context: Context): Boolean {
    val cm = remember(context) {
        context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
    }
    var isOnline by remember { mutableStateOf(checkNetworkAvailable(cm)) }

    DisposableEffect(cm) {
        if (cm == null) return@DisposableEffect onDispose {}
        val callback = object : ConnectivityManager.NetworkCallback() {
            override fun onAvailable(network: Network) {
                isOnline = checkNetworkAvailable(cm)
            }

            override fun onLost(network: Network) {
                isOnline = checkNetworkAvailable(cm)
            }

            override fun onCapabilitiesChanged(network: Network, networkCapabilities: NetworkCapabilities) {
                isOnline = networkCapabilities.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            }
        }
        val req = NetworkRequest.Builder()
            .addCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
            .build()
        runCatching { cm.registerNetworkCallback(req, callback) }
        onDispose {
            runCatching { cm.unregisterNetworkCallback(callback) }
        }
    }
    return isOnline
}

private fun checkNetworkAvailable(cm: ConnectivityManager?): Boolean {
    cm ?: return false
    val activeNet = cm.activeNetwork ?: return false
    val caps = cm.getNetworkCapabilities(activeNet) ?: return false
    return caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_INTERNET)
}

private fun formatEpoch(epochMs: Long): String {
    if (epochMs <= 0L) return "Jamais"
    return SimpleDateFormat("dd/MM HH:mm", Locale.FRANCE).format(Date(epochMs))
}
