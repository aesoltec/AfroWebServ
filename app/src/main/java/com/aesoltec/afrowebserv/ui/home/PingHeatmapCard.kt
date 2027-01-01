package com.aesoltec.afrowebserv.ui.home

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.network.HeatmapCellTier
import com.aesoltec.afrowebserv.data.network.HeatmapNodeRole
import com.aesoltec.afrowebserv.data.network.HeatmapNodeState
import com.aesoltec.afrowebserv.data.network.PingHeatmapEngine
import com.aesoltec.afrowebserv.data.network.PingHeatmapSample
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

private enum class HeatmapFilter(val label: String) {
    ALL("Tous"),
    INFRA("Routeurs"),
    WAN("WAN"),
    CLIENTS("Clients")
}

private val HeatmapGood = Color(0xFF43A047)
private val HeatmapCritical = Color(0xFFE53935)
private val HeatmapLoss = Color(0xFFB71C1C)
private val HeatmapEmpty = Color(0xFFE4ECE8)

@Composable
fun PingHeatmapCard(
    nodes: List<HeatmapNodeState>,
    isProbing: Boolean,
    isLive: Boolean,
    lastUpdated: String,
    onRunProbeNow: () -> Unit,
    onToggleLive: () -> Unit,
    onAddCustomNode: (label: String, host: String) -> Unit,
    onRemoveCustomNode: (id: String) -> Unit,
    onOpenNodeWeb: (String) -> Unit,
    onExportCsv: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    var activeFilter by remember { mutableStateOf(HeatmapFilter.ALL) }
    var selectedNodeId by remember { mutableStateOf<String?>(null) }
    var selectedSampleIndex by remember { mutableStateOf<Int?>(null) }
    var showAddDialog by remember { mutableStateOf(false) }

    val filteredNodes = remember(nodes, activeFilter) {
        when (activeFilter) {
            HeatmapFilter.ALL -> nodes
            HeatmapFilter.INFRA -> nodes.filter { it.role == HeatmapNodeRole.ROUTER || it.role == HeatmapNodeRole.GATEWAY }
            HeatmapFilter.WAN -> nodes.filter { it.role == HeatmapNodeRole.WAN }
            HeatmapFilter.CLIENTS -> nodes.filter { it.role == HeatmapNodeRole.CLIENT || it.role == HeatmapNodeRole.CUSTOM }
        }
    }

    val totalSamples = remember(nodes) { nodes.sumOf { it.totalSamples } }
    val totalLost = remember(nodes) { nodes.sumOf { it.lostSamples } }
    val onlineCount = remember(nodes) {
        nodes.count { it.lastSample?.reachable == true }
    }
    val globalLossPct = remember(totalSamples, totalLost) {
        if (totalSamples == 0) 0.0 else (totalLost.toDouble() / totalSamples) * 100.0
    }
    val globalAvgMs = remember(nodes) {
        val allReachable = nodes.flatMap { it.reachableSamples }
        allReachable.takeIf { it.isNotEmpty() }?.average()
    }
    val worstNode = remember(nodes) {
        nodes
            .filter { it.totalSamples > 0 }
            .maxByOrNull { it.lossPct * 10.0 + (it.avgLatencyMs ?: 300.0) }
            ?.takeIf { it.lossPct >= 25.0 || (it.avgLatencyMs ?: 0.0) >= 150.0 }
    }

    val selectedNode = remember(nodes, selectedNodeId) {
        selectedNodeId?.let { id -> nodes.firstOrNull { it.id == id } }
    }

    val pulseTransition = rememberInfiniteTransition(label = "heatmap_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = 850, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "pulse_alpha"
    )

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, AfroOutline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("ping_heatmap_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header row
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(AfroGreenContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.GridView,
                        contentDescription = null,
                        tint = AfroGreenPrimary,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = "Heatmap Latence & Pertes",
                            style = MaterialTheme.typography.titleMedium,
                            color = AfroTextInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .alpha(if (isLive) pulseAlpha else 1f)
                                .clip(CircleShape)
                                .background(if (isLive) AfroSuccess else AfroTextMuted)
                        )
                        Text(
                            text = buildString {
                                append(if (isLive) "Direct (5s)" else "En pause")
                                if (lastUpdated.isNotEmpty()) append(" · $lastUpdated")
                            },
                            style = MaterialTheme.typography.labelSmall,
                            color = AfroTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onToggleLive,
                    modifier = Modifier.testTag("btn_heatmap_toggle_live")
                ) {
                    Icon(
                        imageVector = if (isLive) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isLive) "Mettre en pause" else "Activer le suivi en direct",
                        tint = if (isLive) AfroGreenPrimary else AfroTextMuted
                    )
                }
                IconButton(
                    onClick = onRunProbeNow,
                    enabled = !isProbing,
                    modifier = Modifier.testTag("btn_heatmap_refresh")
                ) {
                    if (isProbing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = AfroGreenPrimary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Tester les nœuds maintenant",
                            tint = AfroGreenPrimary
                        )
                    }
                }
                IconButton(
                    onClick = onExportCsv,
                    enabled = nodes.isNotEmpty(),
                    modifier = Modifier.testTag("btn_heatmap_export_csv")
                ) {
                    Icon(
                        imageVector = Icons.Default.Download,
                        contentDescription = "Exporter le résumé Heatmap en CSV",
                        tint = if (nodes.isNotEmpty()) AfroGreenPrimary else AfroTextMuted
                    )
                }
                IconButton(
                    onClick = { showAddDialog = true },
                    modifier = Modifier.testTag("btn_heatmap_add_node")
                ) {
                    Icon(
                        imageVector = Icons.Default.Add,
                        contentDescription = "Ajouter un nœud à surveiller",
                        tint = AfroGreenPrimary
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // KPI Summary Strip
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                HeatmapKpiPill(
                    label = "En ligne",
                    value = if (totalSamples == 0) "—/${nodes.size}" else "$onlineCount/${nodes.size}",
                    accent = if (totalSamples > 0 && onlineCount == nodes.size) AfroSuccess else AfroGreenPrimary,
                    background = AfroSuccessContainer.copy(alpha = 0.6f),
                    modifier = Modifier.weight(1f)
                )
                HeatmapKpiPill(
                    label = "Moyenne",
                    value = formatLatencyShort(globalAvgMs),
                    accent = tierColorForMs(globalAvgMs),
                    background = AfroBackground,
                    modifier = Modifier.weight(1f)
                )
                HeatmapKpiPill(
                    label = "Pertes",
                    value = if (totalSamples == 0) "—" else String.format(Locale.ROOT, "%.1f%%", globalLossPct),
                    accent = when {
                        totalSamples == 0 -> AfroTextMuted
                        globalLossPct == 0.0 -> AfroSuccess
                        globalLossPct < 10.0 -> AfroGoldDark
                        else -> AfroError
                    },
                    background = if (globalLossPct >= 10.0 && totalSamples > 0) AfroErrorContainer else AfroBackground,
                    modifier = Modifier.weight(1f)
                )
            }

            // Degradation alert strip if any node is dropping packets or very slow
            AnimatedVisibility(visible = worstNode != null) {
                worstNode?.let { node ->
                    Surface(
                        color = AfroWarningBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(top = 8.dp)
                            .clickable {
                                selectedNodeId = node.id
                                selectedSampleIndex = (node.samples.size - 1).takeIf { it >= 0 }
                            }
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(
                                imageVector = Icons.Default.Warning,
                                contentDescription = null,
                                tint = AfroWarningText,
                                modifier = Modifier.size(16.dp)
                            )
                            Text(
                                text = "Alerte : ${node.label} (${node.host}) — ${node.formattedLoss()} pertes, moy. ${formatLatencyShort(node.avgLatencyMs)}",
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AfroWarningText,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Role filter chips
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                HeatmapFilter.entries.forEach { filter ->
                    val count = when (filter) {
                        HeatmapFilter.ALL -> nodes.size
                        HeatmapFilter.INFRA -> nodes.count { it.role == HeatmapNodeRole.ROUTER || it.role == HeatmapNodeRole.GATEWAY }
                        HeatmapFilter.WAN -> nodes.count { it.role == HeatmapNodeRole.WAN }
                        HeatmapFilter.CLIENTS -> nodes.count { it.role == HeatmapNodeRole.CLIENT || it.role == HeatmapNodeRole.CUSTOM }
                    }
                    FilterChip(
                        selected = activeFilter == filter,
                        onClick = { activeFilter = filter },
                        label = {
                            Text(
                                text = "${filter.label} ($count)",
                                fontSize = 11.sp,
                                fontWeight = if (activeFilter == filter) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroGreenContainer,
                            selectedLabelColor = AfroGreenDark
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = activeFilter == filter,
                            borderColor = AfroOutline,
                            selectedBorderColor = AfroGreenPrimary
                        ),
                        modifier = Modifier.testTag("heatmap_filter_${filter.name.lowercase(Locale.ROOT)}")
                    )
                }
            }

            Spacer(modifier = Modifier.height(6.dp))

            if (filteredNodes.isEmpty()) {
                Surface(
                    color = AfroBackground,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.padding(18.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.GridView,
                            contentDescription = null,
                            tint = AfroTextMuted,
                            modifier = Modifier.size(28.dp)
                        )
                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = if (activeFilter == HeatmapFilter.CLIENTS) {
                                "Aucun client actif remonté pour le moment. Ajoutez une IP personnalisée ou connectez un routeur."
                            } else {
                                "Aucun nœud dans ce filtre."
                            },
                            fontSize = 12.sp,
                            color = AfroTextMuted
                        )
                        if (activeFilter == HeatmapFilter.CLIENTS) {
                            Spacer(modifier = Modifier.height(8.dp))
                            OutlinedButton(onClick = { showAddDialog = true }) {
                                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Ajouter un nœud")
                            }
                        }
                    }
                }
            } else {
                // Column time header
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "NŒUD",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = AfroTextMuted,
                        letterSpacing = 0.6.sp,
                        modifier = Modifier.width(106.dp)
                    )
                    Row(
                        modifier = Modifier.weight(1f),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text(
                            text = "← Plus ancien",
                            fontSize = 9.sp,
                            color = AfroTextMuted
                        )
                        Text(
                            text = "Récent →",
                            fontSize = 9.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AfroGreenPrimary
                        )
                    }
                    Text(
                        text = "RTT",
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        color = AfroTextMuted,
                        modifier = Modifier.width(44.dp),
                        maxLines = 1
                    )
                }

                // Heatmap matrix rows
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    filteredNodes.forEach { node ->
                        HeatmapMatrixRow(
                            node = node,
                            isSelected = node.id == selectedNodeId,
                            selectedSampleIndex = if (node.id == selectedNodeId) selectedSampleIndex else null,
                            onSelectNode = {
                                if (selectedNodeId == node.id) {
                                    selectedNodeId = null
                                    selectedSampleIndex = null
                                } else {
                                    selectedNodeId = node.id
                                    selectedSampleIndex = (node.samples.size - 1).takeIf { it >= 0 }
                                }
                            },
                            onSelectCell = { sampleIdx ->
                                selectedNodeId = node.id
                                selectedSampleIndex = sampleIdx
                            }
                        )
                    }
                }
            }

            // First-run prompt if no samples yet
            if (totalSamples == 0 && !isProbing) {
                Spacer(modifier = Modifier.height(10.dp))
                Button(
                    onClick = onRunProbeNow,
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_heatmap_start_probe")
                ) {
                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Lancer le diagnostic latence", fontWeight = FontWeight.Bold)
                }
            }

            // Selected Node / Sample Inspector Panel
            AnimatedVisibility(
                visible = selectedNode != null,
                enter = fadeIn() + expandVertically(),
                exit = fadeOut() + shrinkVertically()
            ) {
                selectedNode?.let { node ->
                    val chosenSample = selectedSampleIndex?.let { node.samples.getOrNull(it) } ?: node.lastSample
                    HeatmapNodeInspector(
                        node = node,
                        sample = chosenSample,
                        onOpenWeb = { onOpenNodeWeb(node.host) },
                        onDeleteCustom = {
                            selectedNodeId = null
                            selectedSampleIndex = null
                            onRemoveCustomNode(node.id)
                        }
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Color-scale legend
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                HeatmapLegendItem(color = AfroSuccess, label = "<15ms")
                HeatmapLegendItem(color = HeatmapGood, label = "15-50")
                HeatmapLegendItem(color = AfroGoldSecondary, label = "50-120")
                HeatmapLegendItem(color = AfroOrange, label = "120-250")
                HeatmapLegendItem(color = HeatmapCritical, label = ">250ms")
                HeatmapLegendItem(color = HeatmapLoss, label = "Perte", showSlash = true)
            }
        }
    }

    if (showAddDialog) {
        AddHeatmapNodeDialog(
            onDismiss = { showAddDialog = false },
            onAdd = { label, host ->
                onAddCustomNode(label, host)
                showAddDialog = false
            }
        )
    }
}

@Composable
private fun HeatmapMatrixRow(
    node: HeatmapNodeState,
    isSelected: Boolean,
    selectedSampleIndex: Int?,
    onSelectNode: () -> Unit,
    onSelectCell: (Int) -> Unit
) {
    val maxSlots = PingHeatmapEngine.MAX_HISTORY_SAMPLES
    val emptyPrefixCount = (maxSlots - node.samples.size).coerceAtLeast(0)
    val lastColor = when (val s = node.lastSample) {
        null -> AfroTextMuted
        else -> if (!s.reachable) AfroError else colorForTier(s.tier)
    }

    Surface(
        color = if (isSelected) AfroGreenContainer.copy(alpha = 0.45f) else Color.Transparent,
        shape = RoundedCornerShape(8.dp),
        border = if (isSelected) BorderStroke(1.dp, AfroGreenPrimary.copy(alpha = 0.5f)) else null,
        modifier = Modifier
            .fillMaxWidth()
            .minimumInteractiveComponentSize()
            .clickable(onClick = onSelectNode)
            .padding(vertical = 2.dp, horizontal = 2.dp)
            .testTag("heatmap_row_${node.id}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Left node info column
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.width(102.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(roleColor(node.role))
                )
                Spacer(modifier = Modifier.width(6.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = node.label,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AfroTextInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = node.host,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 9.sp,
                        color = AfroTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            // Matrix cells (right-aligned rolling buffer with tap-to-inspect coordinate mapping)
            Row(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 4.dp)
                    .pointerInput(node.id, node.samples.size) {
                        detectTapGestures { offset ->
                            if (size.width <= 0 || node.samples.isEmpty()) {
                                onSelectNode()
                            } else {
                                val slot = ((offset.x / size.width.toFloat()) * maxSlots)
                                    .toInt()
                                    .coerceIn(0, maxSlots - 1)
                                val sampleIdx = slot - emptyPrefixCount
                                if (sampleIdx in node.samples.indices) {
                                    onSelectCell(sampleIdx)
                                } else {
                                    onSelectNode()
                                }
                            }
                        }
                    },
                horizontalArrangement = Arrangement.spacedBy(2.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                repeat(emptyPrefixCount) {
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(24.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(HeatmapEmpty)
                    )
                }
                node.samples.forEachIndexed { idx, sample ->
                    val isNewest = idx == node.samples.lastIndex
                    val isCellSelected = selectedSampleIndex == idx
                    val cellColor = colorForTier(sample.tier)
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(24.dp)
                            .clip(RoundedCornerShape(4.dp))
                            .background(cellColor)
                            .then(
                                when {
                                    isCellSelected -> Modifier.border(2.dp, AfroTextInk, RoundedCornerShape(4.dp))
                                    isNewest -> Modifier.border(1.dp, Color.White.copy(alpha = 0.85f), RoundedCornerShape(4.dp))
                                    else -> Modifier
                                }
                            )
                    ) {
                        if (sample.tier == HeatmapCellTier.LOSS) {
                            Canvas(modifier = Modifier.fillMaxSize().padding(3.dp)) {
                                drawLine(
                                    color = Color.White.copy(alpha = 0.9f),
                                    start = Offset(0f, size.height),
                                    end = Offset(size.width, 0f),
                                    strokeWidth = 1.6f,
                                    cap = StrokeCap.Round
                                )
                            }
                        }
                    }
                }
            }

            // Right RTT / Loss summary column
            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.width(44.dp)
            ) {
                Text(
                    text = when {
                        node.lastSample == null -> "—"
                        !node.lastSample!!.reachable -> "LOSS"
                        else -> formatLatencyCompact(node.lastSample!!.latencyMs)
                    },
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = lastColor,
                    maxLines = 1
                )
                if (node.totalSamples > 0) {
                    Text(
                        text = node.formattedLoss(),
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 8.sp,
                        color = if (node.lossPct > 0.0) AfroError else AfroTextMuted,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun HeatmapNodeInspector(
    node: HeatmapNodeState,
    sample: PingHeatmapSample?,
    onOpenWeb: () -> Unit,
    onDeleteCustom: () -> Unit
) {
    Surface(
        color = AfroBackground,
        shape = RoundedCornerShape(12.dp),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 10.dp)
            .testTag("heatmap_node_inspector")
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Text(
                            text = node.label,
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = AfroTextInk
                        )
                        Surface(
                            color = roleColor(node.role).copy(alpha = 0.14f),
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = node.role.label,
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = roleColor(node.role),
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                    Text(
                        text = buildString {
                            append(node.host)
                            if (sample != null) {
                                append(" · ${sample.formattedTime()} · ${sample.source}")
                            }
                        },
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = AfroTextMuted
                    )
                }
                if (sample != null) {
                    Surface(
                        color = colorForTier(sample.tier).copy(alpha = 0.16f),
                        shape = RoundedCornerShape(8.dp)
                    ) {
                        Text(
                            text = sample.formattedLatency(),
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = colorForTier(sample.tier),
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                InspectorStat("Moy", formatLatencyShort(node.avgLatencyMs), Modifier.weight(1f))
                InspectorStat("Min", formatLatencyShort(node.minLatencyMs), Modifier.weight(1f))
                InspectorStat("Max", formatLatencyShort(node.maxLatencyMs), Modifier.weight(1f))
                InspectorStat("Jitter", formatLatencyShort(node.jitterMs), Modifier.weight(1f))
                InspectorStat(
                    "Pertes",
                    "${node.lostSamples}/${node.totalSamples}",
                    Modifier.weight(1f),
                    highlightError = node.lostSamples > 0
                )
            }

            if (node.role != HeatmapNodeRole.WAN || node.isCustom) {
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    if (node.role != HeatmapNodeRole.WAN) {
                        OutlinedButton(
                            onClick = onOpenWeb,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Ouvrir Web", fontSize = 12.sp)
                        }
                    }
                    if (node.isCustom) {
                        OutlinedButton(
                            onClick = onDeleteCustom,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(1.dp, AfroError.copy(alpha = 0.5f)),
                            modifier = Modifier
                                .weight(1f)
                                .heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.DeleteOutline, contentDescription = null, tint = AfroError, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Retirer", color = AfroError, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun InspectorStat(
    label: String,
    value: String,
    modifier: Modifier = Modifier,
    highlightError: Boolean = false
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.White)
            .padding(vertical = 6.dp, horizontal = 2.dp)
    ) {
        Text(text = label, fontSize = 9.sp, color = AfroTextMuted)
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            fontWeight = FontWeight.Bold,
            color = if (highlightError) AfroError else AfroTextInk,
            maxLines = 1
        )
    }
}

@Composable
private fun HeatmapKpiPill(
    label: String,
    value: String,
    accent: Color,
    background: Color,
    modifier: Modifier = Modifier
) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = modifier
            .clip(RoundedCornerShape(10.dp))
            .background(background)
            .padding(vertical = 7.dp, horizontal = 6.dp)
    ) {
        Text(text = label, fontSize = 10.sp, color = AfroTextMuted, maxLines = 1)
        Text(
            text = value,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 13.sp,
            fontWeight = FontWeight.Bold,
            color = accent,
            maxLines = 1
        )
    }
}

@Composable
private fun HeatmapLegendItem(
    color: Color,
    label: String,
    showSlash: Boolean = false
) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(10.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(color)
        ) {
            if (showSlash) {
                Canvas(modifier = Modifier.fillMaxSize().padding(1.5.dp)) {
                    drawLine(
                        color = Color.White,
                        start = Offset(0f, size.height),
                        end = Offset(size.width, 0f),
                        strokeWidth = 1.4f,
                        cap = StrokeCap.Round
                    )
                }
            }
        }
        Text(text = label, fontSize = 9.sp, color = AfroTextMuted)
    }
}

@Composable
private fun AddHeatmapNodeDialog(
    onDismiss: () -> Unit,
    onAdd: (label: String, host: String) -> Unit
) {
    var label by remember { mutableStateOf("") }
    var host by remember { mutableStateOf("") }
    val validHost = host.trim().matches(Regex("""^[A-Za-z0-9.\-:]{3,}$"""))

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Surveiller un nœud") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    "Ajoutez une adresse IP ou un nom d'hôte (antenne, point d'accès, caméra, serveur DNS) à la heatmap.",
                    style = MaterialTheme.typography.bodySmall,
                    color = AfroTextMuted
                )
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Adresse IP / Hôte", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    placeholder = { Text("IP libre ou nom d'hôte", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_heatmap_host")
                )
                OutlinedTextField(
                    value = label,
                    onValueChange = { label = it },
                    label = { Text("Libellé (optionnel)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    placeholder = { Text("ex: Antenne Nord", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_heatmap_label")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(label.trim(), host.trim()) },
                enabled = validHost,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                modifier = Modifier.minimumInteractiveComponentSize().testTag("btn_confirm_add_heatmap_node")
            ) {
                Text("Ajouter")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

private fun colorForTier(tier: HeatmapCellTier): Color = when (tier) {
    HeatmapCellTier.EXCELLENT -> AfroSuccess
    HeatmapCellTier.GOOD -> HeatmapGood
    HeatmapCellTier.MODERATE -> AfroGoldSecondary
    HeatmapCellTier.HIGH -> AfroOrange
    HeatmapCellTier.CRITICAL -> HeatmapCritical
    HeatmapCellTier.LOSS -> HeatmapLoss
    HeatmapCellTier.EMPTY -> HeatmapEmpty
}

private fun tierColorForMs(ms: Double?): Color = when {
    ms == null -> AfroTextMuted
    ms < 15.0 -> AfroSuccess
    ms < 50.0 -> HeatmapGood
    ms < 120.0 -> AfroGoldDark
    ms < 250.0 -> AfroOrange
    else -> HeatmapCritical
}

private fun roleColor(role: HeatmapNodeRole): Color = when (role) {
    HeatmapNodeRole.ROUTER -> AfroGreenPrimary
    HeatmapNodeRole.GATEWAY -> AfroInfo
    HeatmapNodeRole.WAN -> AfroPurple
    HeatmapNodeRole.CLIENT -> AfroGoldDark
    HeatmapNodeRole.CUSTOM -> AfroOrange
}

private fun formatLatencyShort(ms: Double?): String {
    if (ms == null) return "—"
    return when {
        ms < 1.0 -> String.format(Locale.ROOT, "%.2f ms", ms)
        ms < 10.0 -> String.format(Locale.ROOT, "%.1f ms", ms)
        else -> String.format(Locale.ROOT, "%.0f ms", ms)
    }
}

private fun formatLatencyCompact(ms: Double?): String {
    if (ms == null) return "—"
    return when {
        ms < 10.0 -> String.format(Locale.ROOT, "%.1f", ms)
        else -> String.format(Locale.ROOT, "%.0f", ms)
    }
}
