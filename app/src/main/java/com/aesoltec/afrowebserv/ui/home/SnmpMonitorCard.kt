package com.aesoltec.afrowebserv.ui.home

import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.Memory
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.network.SnmpConfig
import com.aesoltec.afrowebserv.data.network.SnmpInterfaceMetric
import com.aesoltec.afrowebserv.data.network.SnmpSnapshot
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

@Composable
fun SnmpMonitorCard(
    config: SnmpConfig,
    snapshot: SnmpSnapshot?,
    cpuHistory: List<Int>,
    memHistory: List<Int>,
    isPolling: Boolean,
    isLive: Boolean,
    defaultHost: String,
    suggestedGateway: String = "",
    onPollNow: () -> Unit,
    onToggleLive: () -> Unit,
    onSaveConfig: (SnmpConfig) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    var showSettingsDialog by remember { mutableStateOf(false) }
    var showAllInterfaces by remember { mutableStateOf(false) }
    var expandedIfIndex by remember { mutableStateOf<Int?>(null) }

    val activeHost = config.host.ifBlank { defaultHost }
    val rosEnableCmd = "/snmp set enabled=yes contact=\"AfroWebServ\"\n/snmp community set [find default=yes] name=${config.community.ifBlank { "public" }} addresses=0.0.0.0/0"

    val pulseTransition = rememberInfiniteTransition(label = "snmp_pulse")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 0.25f,
        animationSpec = infiniteRepeatable(
            animation = tween(900, easing = LinearEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "snmp_alpha"
    )

    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, AfroOutline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = modifier
            .fillMaxWidth()
            .testTag("snmp_monitor_card")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(AfroInfoContainer),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Speed,
                        contentDescription = null,
                        tint = AfroInfo,
                        modifier = Modifier.size(21.dp)
                    )
                }
                Spacer(modifier = Modifier.width(10.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Supervision SNMP v2c",
                        style = MaterialTheme.typography.titleMedium,
                        color = AfroTextInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        val isReachable = snapshot?.reachable == true
                        Box(
                            modifier = Modifier
                                .size(7.dp)
                                .alpha(if (isLive && isReachable) pulseAlpha else 1f)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        isReachable -> AfroSuccess
                                        snapshot != null -> AfroError
                                        else -> AfroTextMuted
                                    }
                                )
                        )
                        Text(
                            text = buildString {
                                append(activeHost.ifBlank { "Non configuré" })
                                append(":${config.port}")
                                if (snapshot != null && snapshot.reachable) {
                                    append(" · ${snapshot.responseMs} ms")
                                }
                            },
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = AfroTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                }
                IconButton(
                    onClick = onToggleLive,
                    modifier = Modifier.testTag("btn_snmp_toggle_live")
                ) {
                    Icon(
                        imageVector = if (isLive) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = if (isLive) "Mettre en pause SNMP" else "Activer SNMP live",
                        tint = if (isLive) AfroInfo else AfroTextMuted
                    )
                }
                IconButton(
                    onClick = onPollNow,
                    enabled = !isPolling,
                    modifier = Modifier.testTag("btn_snmp_refresh")
                ) {
                    if (isPolling) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = AfroInfo
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.Refresh,
                            contentDescription = "Interroger SNMP",
                            tint = AfroInfo
                        )
                    }
                }
                IconButton(
                    onClick = { showSettingsDialog = true },
                    modifier = Modifier.testTag("btn_snmp_settings")
                ) {
                    Icon(
                        imageVector = Icons.Default.Settings,
                        contentDescription = "Paramètres SNMP",
                        tint = AfroTextMuted
                    )
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            when {
                snapshot == null -> {
                    // Initial empty state
                    Surface(
                        color = AfroBackground,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.padding(16.dp)
                        ) {
                            Icon(Icons.Default.Memory, contentDescription = null, tint = AfroInfo, modifier = Modifier.size(28.dp))
                            Spacer(modifier = Modifier.height(6.dp))
                            Text(
                                text = "Suivez CPU, mémoire RAM et taux d'erreurs des interfaces via UDP ${config.port}.",
                                fontSize = 12.sp,
                                color = AfroTextMuted
                            )
                            Spacer(modifier = Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    if (activeHost.isBlank()) showSettingsDialog = true else onPollNow()
                                },
                                colors = ButtonDefaults.buttonColors(containerColor = AfroInfo),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Text(
                                    if (activeHost.isBlank()) "Configurer l'IP SNMP" else "Lancer le relevé SNMP",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                    }
                }

                !snapshot.reachable -> {
                    // Actionable unreachable/setup card
                    Surface(
                        color = AfroWarningBg,
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.ErrorOutline, contentDescription = null, tint = AfroWarningText, modifier = Modifier.size(18.dp))
                                Text(
                                    text = snapshot.errorMessage ?: "Agent SNMP inaccessible",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = AfroWarningText,
                                    modifier = Modifier.weight(1f)
                                )
                            }
                            Text(
                                text = "Activez SNMP sur votre MikroTik :",
                                fontSize = 10.sp,
                                color = AfroTextMuted
                            )
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(8.dp),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.padding(start = 10.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
                                ) {
                                    Text(
                                        text = rosEnableCmd,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 9.sp,
                                        lineHeight = 13.sp,
                                        color = AfroTextInk,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(
                                        onClick = {
                                            clipboard.setText(AnnotatedString(rosEnableCmd))
                                            Toast.makeText(context, "Commande SNMP copiée", Toast.LENGTH_SHORT).show()
                                        }
                                    ) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copier la commande SNMP", tint = AfroGreenPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedButton(
                                    onClick = { showSettingsDialog = true },
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("Configurer", fontSize = 12.sp)
                                }
                                Button(
                                    onClick = onPollNow,
                                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                                ) {
                                    Text("Réessayer", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                }

                else -> {
                    // Live SNMP Metrics
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = snapshot.sysName.ifBlank { snapshot.host },
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            color = AfroTextInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "Uptime : ${snapshot.formattedUptime()}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = AfroTextMuted
                        )
                    }

                    Spacer(modifier = Modifier.height(10.dp))

                    // CPU & Memory Arc Gauges with Sparklines
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SnmpGaugeTile(
                            title = "CPU",
                            percent = snapshot.cpuLoadAvg,
                            subtitle = if (snapshot.cpuCores.size > 1) {
                                "${snapshot.cpuCores.size} cœurs"
                            } else "Charge moy.",
                            color = gaugeColor(snapshot.cpuLoadAvg),
                            history = cpuHistory,
                            modifier = Modifier.weight(1f)
                        )
                        SnmpGaugeTile(
                            title = "Mémoire RAM",
                            percent = snapshot.memUsedPct,
                            subtitle = if (snapshot.memTotalBytes > 0L) {
                                "${formatMb(snapshot.memUsedBytes)} / ${formatMb(snapshot.memTotalBytes)}"
                            } else "Indisponible",
                            color = gaugeColor(snapshot.memUsedPct),
                            history = memHistory,
                            modifier = Modifier.weight(1f)
                        )
                    }

                    // Per-core CPU chips when multi-core
                    if (snapshot.cpuCores.size > 1) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            snapshot.cpuCores.forEachIndexed { idx, load ->
                                Surface(
                                    color = gaugeColor(load).copy(alpha = 0.12f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "C$idx $load%",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        color = gaugeColor(load),
                                        modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Total Interface Error Rate Summary Strip
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (snapshot.totalErrorRatePerSec > 0.0) AfroErrorContainer else AfroSuccessContainer.copy(alpha = 0.65f))
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text(
                                text = "Taux d'erreurs global",
                                fontSize = 10.sp,
                                color = AfroTextMuted
                            )
                            Text(
                                text = "${String.format(Locale.ROOT, "%.2f", snapshot.totalErrorRatePerSec)} err/s",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Bold,
                                color = if (snapshot.totalErrorRatePerSec > 0.0) AfroError else AfroSuccess
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                text = "Cumul Erreurs / Drops",
                                fontSize = 10.sp,
                                color = AfroTextMuted
                            )
                            Text(
                                text = "${snapshot.totalErrors} err · ${snapshot.totalDiscards} drop",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AfroTextInk
                            )
                        }
                    }

                    // Interface Error Rates List
                    if (snapshot.interfaces.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "INTERFACES (${snapshot.interfaces.size})",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = AfroTextMuted,
                                letterSpacing = 0.6.sp
                            )
                            Text(
                                text = "ERR/S  ·  CUMUL",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = AfroTextMuted,
                                letterSpacing = 0.6.sp
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))

                        val visibleIfaces = if (showAllInterfaces) snapshot.interfaces else snapshot.interfaces.take(5)
                        visibleIfaces.forEachIndexed { idx, metric ->
                            SnmpInterfaceRow(
                                metric = metric,
                                expanded = expandedIfIndex == metric.index,
                                onToggle = {
                                    expandedIfIndex = if (expandedIfIndex == metric.index) null else metric.index
                                }
                            )
                            if (idx < visibleIfaces.lastIndex) {
                                HorizontalDivider(color = AfroOutline.copy(alpha = 0.6f))
                            }
                        }

                        if (snapshot.interfaces.size > 5) {
                            TextButton(
                                onClick = { showAllInterfaces = !showAllInterfaces },
                                modifier = Modifier.align(Alignment.CenterHorizontally)
                            ) {
                                Text(
                                    if (showAllInterfaces) "Réduire la liste"
                                    else "Voir les ${snapshot.interfaces.size - 5} autre(s) interface(s)",
                                    fontSize = 12.sp,
                                    color = AfroInfo
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showSettingsDialog) {
        SnmpSettingsDialog(
            initial = config.copy(host = activeHost),
            suggestedGateway = suggestedGateway,
            onDismiss = { showSettingsDialog = false },
            onSave = { updated ->
                onSaveConfig(updated)
                showSettingsDialog = false
            }
        )
    }
}

@Composable
private fun SnmpGaugeTile(
    title: String,
    percent: Int,
    subtitle: String,
    color: Color,
    history: List<Int>,
    modifier: Modifier = Modifier
) {
    Surface(
        color = AfroBackground,
        shape = RoundedCornerShape(14.dp),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = modifier
    ) {
        Column(
            horizontalAlignment = Alignment.CenterHorizontally,
            modifier = Modifier.padding(10.dp)
        ) {
            Box(
                contentAlignment = Alignment.Center,
                modifier = Modifier.size(72.dp)
            ) {
                Canvas(modifier = Modifier.fillMaxSize()) {
                    val stroke = 8.dp.toPx()
                    val pad = stroke / 2f
                    val arcSize = Size(size.width - stroke, size.height - stroke)
                    // Track arc (240° sweep)
                    drawArc(
                        color = AfroOutline,
                        startAngle = 150f,
                        sweepAngle = 240f,
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                    // Value arc
                    drawArc(
                        color = color,
                        startAngle = 150f,
                        sweepAngle = 240f * (percent.coerceIn(0, 100) / 100f),
                        useCenter = false,
                        topLeft = Offset(pad, pad),
                        size = arcSize,
                        style = Stroke(width = stroke, cap = StrokeCap.Round)
                    )
                }
                Text(
                    text = "$percent%",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.Bold,
                    color = AfroTextInk
                )
            }
            Text(
                text = title,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                color = AfroTextInk,
                maxLines = 1
            )
            Text(
                text = subtitle,
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 9.sp,
                color = AfroTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            if (history.size >= 2) {
                Spacer(modifier = Modifier.height(6.dp))
                Canvas(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(22.dp)
                        .padding(horizontal = 2.dp)
                ) {
                    val stepX = size.width / (history.size - 1).coerceAtLeast(1)
                    val path = Path()
                    val fillPath = Path()
                    history.forEachIndexed { i, v ->
                        val x = i * stepX
                        val y = size.height - (v.coerceIn(0, 100) / 100f) * (size.height - 2f) - 1f
                        if (i == 0) {
                            path.moveTo(x, y)
                            fillPath.moveTo(x, size.height)
                            fillPath.lineTo(x, y)
                        } else {
                            path.lineTo(x, y)
                            fillPath.lineTo(x, y)
                        }
                    }
                    fillPath.lineTo(size.width, size.height)
                    fillPath.close()
                    drawPath(
                        path = fillPath,
                        brush = Brush.verticalGradient(
                            colors = listOf(color.copy(alpha = 0.25f), Color.Transparent)
                        )
                    )
                    drawPath(
                        path = path,
                        color = color,
                        style = Stroke(width = 2.dp.toPx(), cap = StrokeCap.Round)
                    )
                }
            }
        }
    }
}

@Composable
private fun SnmpInterfaceRow(
    metric: SnmpInterfaceMetric,
    expanded: Boolean,
    onToggle: () -> Unit
) {
    val errColor = when {
        metric.errorRatePerSec >= 1.0 -> AfroError
        metric.totalErrors > 0L -> AfroGoldDark
        else -> AfroSuccess
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onToggle)
            .padding(vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(if (metric.operUp) AfroSuccess else AfroOutline)
            )
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = metric.name,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = AfroTextInk,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f)
            )
            Surface(
                color = errColor.copy(alpha = 0.12f),
                shape = RoundedCornerShape(6.dp)
            ) {
                Text(
                    text = "${String.format(Locale.ROOT, "%.1f", metric.errorRatePerSec)}/s",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                    color = errColor,
                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                )
            }
            Spacer(modifier = Modifier.width(8.dp))
            Text(
                text = "${metric.totalErrors}",
                fontFamily = JetBrainsMonoFontFamily,
                fontSize = 11.sp,
                color = if (metric.totalErrors > 0L) AfroError else AfroTextMuted
            )
        }

        AnimatedVisibility(visible = expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp, start = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "IN err: ${metric.inErrors} · drop: ${metric.inDiscards}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = AfroTextMuted
                )
                Text(
                    text = "OUT err: ${metric.outErrors} · drop: ${metric.outDiscards}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = AfroTextMuted
                )
            }
        }
    }
}

@Composable
private fun SnmpSettingsDialog(
    initial: SnmpConfig,
    suggestedGateway: String = "",
    onDismiss: () -> Unit,
    onSave: (SnmpConfig) -> Unit
) {
    var host by remember { mutableStateOf(initial.host) }
    var portStr by remember { mutableStateOf(initial.port.toString()) }
    var community by remember { mutableStateOf(initial.community) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configuration SNMP v2c") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = host,
                    onValueChange = { host = it },
                    label = { Text("Adresse IP / Hôte du routeur", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    placeholder = { Text("IP libre ou nom d'hôte", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_snmp_host")
                )
                if (suggestedGateway.isNotBlank() && host.trim() != suggestedGateway) {
                    FilterChip(
                        selected = false,
                        onClick = { host = suggestedGateway },
                        label = { Text("Utiliser passerelle détectée : $suggestedGateway", fontSize = 11.sp) }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = community,
                        onValueChange = { community = it },
                        label = { Text("Communauté", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.weight(1.4f).testTag("input_snmp_community")
                    )
                    OutlinedTextField(
                        value = portStr,
                        onValueChange = { portStr = it.filter { c -> c.isDigit() } },
                        label = { Text("Port UDP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.weight(0.9f).testTag("input_snmp_port")
                    )
                }
                Text(
                    "Par défaut, MikroTik écoute en UDP 161 avec la communauté 'public' une fois /snmp set enabled=yes activé.",
                    fontSize = 11.sp,
                    color = AfroTextMuted
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val p = portStr.toIntOrNull()?.coerceIn(1, 65535) ?: 161
                    onSave(
                        SnmpConfig(
                            host = host.trim(),
                            port = p,
                            community = community.trim().ifBlank { "public" },
                            timeoutMs = initial.timeoutMs
                        )
                    )
                },
                enabled = host.trim().isNotEmpty(),
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary)
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

private fun gaugeColor(pct: Int): Color = when {
    pct < 60 -> AfroSuccess
    pct < 80 -> AfroGoldSecondary
    pct < 92 -> AfroOrange
    else -> AfroError
}

private fun formatMb(bytes: Long): String {
    if (bytes <= 0L) return "0 Mo"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1024.0) String.format(Locale.ROOT, "%.1f Go", mb / 1024.0)
    else String.format(Locale.ROOT, "%.0f Mo", mb)
}
