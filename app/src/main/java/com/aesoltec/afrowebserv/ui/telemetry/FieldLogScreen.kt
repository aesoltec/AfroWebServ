package com.aesoltec.afrowebserv.ui.telemetry

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudQueue
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.aesoltec.afrowebserv.data.telemetry.FieldMetricCategory
import com.aesoltec.afrowebserv.data.telemetry.FieldMetricEntity
import com.aesoltec.afrowebserv.data.telemetry.FieldSyncStatus
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroGoldContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDeep
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FieldLogScreen(
    onNavigateBack: () -> Unit,
    onExportJson: (json: String, filename: String) -> Unit,
    onExportCsv: (csv: String, filename: String) -> Unit,
    modifier: Modifier = Modifier,
    viewModel: FieldLogViewModel = viewModel()
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    var showClearDialog by remember { mutableStateOf(false) }
    var showHandoverDialog by remember { mutableStateOf(false) }

    BackHandler { onNavigateBack() }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Journal Terrain (Room Sync)",
                            color = Color.White,
                            style = MaterialTheme.typography.titleMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "Base locale hors-ligne · ${uiState.pendingCount} en attente de synchro",
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("btn_field_log_back")
                    ) {
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowBack,
                            contentDescription = "Retour",
                            tint = Color.White
                        )
                    }
                },
                actions = {
                    RoomSyncStatusPill(modifier = Modifier.padding(end = 4.dp))
                    IconButton(
                        onClick = {
                            if (uiState.filteredMetrics.isEmpty()) {
                                Toast.makeText(context, "Aucune métrique à exporter", Toast.LENGTH_SHORT).show()
                            } else {
                                val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(Date())
                                onExportCsv(viewModel.buildCsvReport(), "journal-terrain-$stamp.csv")
                            }
                        },
                        modifier = Modifier.testTag("btn_field_log_export_csv")
                    ) {
                        Icon(
                            imageVector = Icons.Default.Download,
                            contentDescription = "Exporter le journal en CSV",
                            tint = Color.White
                        )
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AfroGreenPrimary)
            )
        },
        modifier = modifier.testTag("field_log_screen")
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 1. Offline Sync Status Summary Card
            item {
                Card(
                    shape = RoundedCornerShape(20.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.Transparent),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(
                                Brush.horizontalGradient(listOf(AfroGreenDeep, AfroGreenPrimary)),
                                shape = RoundedCornerShape(20.dp)
                            )
                            .padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Storage,
                                contentDescription = null,
                                tint = Color.White,
                                modifier = Modifier.size(24.dp)
                            )
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = "File de Synchronisation Hors-Ligne",
                                    color = Color.White,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 15.sp
                                )
                                Text(
                                    text = "Enregistre automatiquement mesures RF, débits, traces et diagnostics RouterOS.",
                                    color = Color.White.copy(alpha = 0.8f),
                                    fontSize = 11.sp
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            SyncStatTile(
                                label = "Total Room",
                                value = "${uiState.allMetrics.size}",
                                accent = Color.White,
                                modifier = Modifier.weight(1f)
                            )
                            SyncStatTile(
                                label = "En attente",
                                value = "${uiState.pendingCount}",
                                accent = Color(0xFFFFE082),
                                modifier = Modifier.weight(1f)
                            )
                            SyncStatTile(
                                label = "Synchronisés",
                                value = "${uiState.syncedCount}",
                                accent = Color(0xFF8CFFBE),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val targetCount = if (uiState.pendingCount > 0) uiState.pendingCount else uiState.allMetrics.size
                                    if (targetCount == 0) {
                                        Toast.makeText(context, "Aucune entrée à empaqueter.", Toast.LENGTH_SHORT).show()
                                    } else {
                                        val stamp = SimpleDateFormat("yyyyMMdd_HHmm", Locale.ROOT).format(Date())
                                        onExportJson(
                                            viewModel.buildSyncBundleJson(pendingOnly = uiState.pendingCount > 0),
                                            "sync-lot-terrain-$stamp.json"
                                        )
                                    }
                                },
                                enabled = uiState.allMetrics.isNotEmpty(),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = Color.White,
                                    contentColor = AfroGreenPrimary
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_export_sync_bundle")
                            ) {
                                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(
                                    text = if (uiState.pendingCount > 0) "Lot Sync JSON (${uiState.pendingCount})" else "Exporter JSON",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 12.sp
                                )
                            }

                            OutlinedButton(
                                onClick = {
                                    viewModel.markAllPendingSynced()
                                    Toast.makeText(
                                        context,
                                        "Enregistrements marqués comme synchronisés",
                                        Toast.LENGTH_SHORT
                                    ).show()
                                },
                                enabled = uiState.pendingCount > 0,
                                colors = ButtonDefaults.outlinedButtonColors(contentColor = Color.White),
                                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.6f)),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_mark_all_synced")
                            ) {
                                Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Marquer synchro", fontWeight = FontWeight.Bold, fontSize = 12.sp)
                            }
                        }

                        OutlinedButton(
                            onClick = { showHandoverDialog = true },
                            colors = ButtonDefaults.outlinedButtonColors(
                                containerColor = Color.White.copy(alpha = 0.14f),
                                contentColor = Color.White
                            ),
                            border = BorderStroke(1.dp, Color.White.copy(alpha = 0.7f)),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_field_log_handover_pv")
                        ) {
                            Icon(Icons.Default.Description, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "Générer le PV de Réception (PDF / .zip + .rsc)",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp
                            )
                        }
                    }
                }
            }

            // 2. Category & Sync Status Filters
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        val categories: List<Pair<String?, String>> = listOf(
                            null to "Toutes catégories",
                            FieldMetricCategory.ANTENNA_ALIGNMENT to "Alignement RF",
                            FieldMetricCategory.SPEED_TEST to "Test Débit",
                            FieldMetricCategory.NET_DIAG to "Diagnostic IP",
                            FieldMetricCategory.ROUTEROS_AUDIT to "Expert RouterOS"
                        )
                        categories.forEach { (cat, label) ->
                            val selected = uiState.selectedCategory == cat
                            FilterChip(
                                selected = selected,
                                onClick = { viewModel.setCategoryFilter(cat) },
                                label = { Text(label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AfroGreenContainer,
                                    selectedLabelColor = AfroGreenDark
                                ),
                                modifier = Modifier.testTag("chip_cat_${cat ?: "all"}")
                            )
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            SyncFilterOption.entries.forEach { opt ->
                                FilterChip(
                                    selected = uiState.syncFilter == opt,
                                    onClick = { viewModel.setSyncFilter(opt) },
                                    label = { Text(opt.label, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AfroInfoContainer,
                                        selectedLabelColor = AfroInfo
                                    )
                                )
                            }
                        }
                        if (uiState.allMetrics.isNotEmpty()) {
                            TextButton(
                                onClick = { showClearDialog = true },
                                modifier = Modifier.testTag("btn_clear_field_logs")
                            ) {
                                Text("Purger", color = AfroError, fontSize = 12.sp)
                            }
                        }
                    }
                }
            }

            // 3. Metrics List
            if (uiState.filteredMetrics.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(24.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.CloudQueue,
                                contentDescription = null,
                                tint = AfroTextMuted,
                                modifier = Modifier.size(36.dp)
                            )
                            Text(
                                text = "Aucune télémétrie enregistrée",
                                fontWeight = FontWeight.Bold,
                                color = AfroTextInk
                            )
                            Text(
                                text = "Les mesures d'alignement d'antenne, tests de débit, traceroutes et analyses RouterOS apparaîtront ici hors-ligne.",
                                style = MaterialTheme.typography.bodySmall,
                                color = AfroTextMuted
                            )
                        }
                    }
                }
            } else {
                items(uiState.filteredMetrics, key = { it.id }) { metric ->
                    FieldMetricRecordCard(
                        metric = metric,
                        onMarkSynced = { viewModel.markMetricSynced(metric.id) },
                        onDelete = { viewModel.deleteMetric(metric.id) }
                    )
                }
            }
        }
    }

    if (showClearDialog) {
        AlertDialog(
            onDismissRequest = { showClearDialog = false },
            title = { Text("Nettoyer le journal Room ?") },
            text = { Text("Supprimer uniquement les entrées déjà synchronisées ou toute la base locale ?") },
            confirmButton = {
                Button(
                    onClick = {
                        viewModel.clearAll()
                        showClearDialog = false
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroError)
                ) {
                    Text("Tout supprimer")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (uiState.syncedCount > 0) {
                        TextButton(onClick = {
                            viewModel.clearSynced()
                            showClearDialog = false
                        }) {
                            Text("Purger synchro")
                        }
                    }
                    TextButton(onClick = { showClearDialog = false }) {
                        Text("Annuler")
                    }
                }
            }
        )
    }

    if (showHandoverDialog) {
        SiteHandoverDialog(
            metrics = uiState.filteredMetrics.ifEmpty { uiState.allMetrics },
            onDismiss = { showHandoverDialog = false }
        )
    }
}

@Composable
private fun SyncStatTile(
    label: String,
    value: String,
    accent: Color,
    modifier: Modifier = Modifier
) {
    Surface(
        color = Color.White.copy(alpha = 0.12f),
        shape = RoundedCornerShape(12.dp),
        modifier = modifier
    ) {
        Column(modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp)) {
            Text(label, fontSize = 10.sp, color = Color.White.copy(alpha = 0.78f))
            Text(
                text = value,
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 18.sp,
                color = accent
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FieldMetricRecordCard(
    metric: FieldMetricEntity,
    onMarkSynced: () -> Unit,
    onDelete: () -> Unit
) {
    val isPending = metric.syncStatus == FieldSyncStatus.PENDING
    val statusBg = if (isPending) AfroGoldContainer else AfroSuccessContainer
    val statusFg = if (isPending) AfroGoldDark else AfroSuccess

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("field_metric_card_${metric.id}")
    ) {
        Column(
            modifier = Modifier.padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier.weight(1f)
                ) {
                    Surface(color = AfroInfoContainer, shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = FieldMetricCategory.labelFor(metric.category),
                            fontSize = 10.sp,
                            fontWeight = FontWeight.Bold,
                            color = AfroInfo,
                            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                        )
                    }
                    Text(
                        text = metric.siteName,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = AfroTextInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Surface(color = statusBg, shape = RoundedCornerShape(8.dp)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                    ) {
                        Icon(
                            imageVector = if (isPending) Icons.Default.CloudQueue else Icons.Default.CloudDone,
                            contentDescription = null,
                            tint = statusFg,
                            modifier = Modifier.size(12.dp)
                        )
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            text = if (isPending) "EN ATTENTE" else "SYNCHRO",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = statusFg
                        )
                    }
                }
            }

            Text(
                text = "${metric.formattedTimestamp()} · Cible : ${metric.targetHost.ifBlank { "Locale" }}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = AfroTextMuted
            )

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                metric.rssiDbm?.let { MetricPill("RSSI", "$it dBm") }
                metric.snrDb?.let { MetricPill("SNR", "$it dB") }
                metric.ccqPercent?.let { MetricPill("CCQ", "$it%") }
                metric.downloadMbps?.let { MetricPill("↓", String.format(Locale.ROOT, "%.1f Mbps", it)) }
                metric.uploadMbps?.let { MetricPill("↑", String.format(Locale.ROOT, "%.1f Mbps", it)) }
                metric.latencyMs?.let { MetricPill("RTT", String.format(Locale.ROOT, "%.1f ms", it)) }
                metric.jitterMs?.let { MetricPill("Jitter", String.format(Locale.ROOT, "%.1f ms", it)) }
                metric.packetLossPct?.let { MetricPill("Pertes", "$it%") }
            }

            Text(
                text = metric.summary,
                fontSize = 12.sp,
                color = AfroTextInk,
                lineHeight = 17.sp
            )

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.End,
                verticalAlignment = Alignment.CenterVertically
            ) {
                if (isPending) {
                    TextButton(onClick = onMarkSynced) {
                        Icon(Icons.Default.CloudDone, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Marquer synchro", fontSize = 12.sp)
                    }
                }
                IconButton(onClick = onDelete) {
                    Icon(
                        imageVector = Icons.Default.DeleteOutline,
                        contentDescription = "Supprimer cette entrée",
                        tint = AfroError
                    )
                }
            }
        }
    }
}

@Composable
private fun MetricPill(label: String, value: String) {
    Surface(
        color = AfroGreenContainer.copy(alpha = 0.6f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = "$label: $value",
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.SemiBold,
            color = AfroGreenDark,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}
