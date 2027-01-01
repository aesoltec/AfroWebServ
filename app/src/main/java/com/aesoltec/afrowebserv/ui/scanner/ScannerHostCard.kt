package com.aesoltec.afrowebserv.ui.scanner

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.material.icons.filled.Lan
import androidx.compose.material.icons.filled.Language
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.network.DhcpStatus
import com.aesoltec.afrowebserv.data.network.LatencySource
import com.aesoltec.afrowebserv.data.network.LatencyTier
import com.aesoltec.afrowebserv.data.network.PingTestSummary
import com.aesoltec.afrowebserv.data.network.ScannedHost
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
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

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ScannedHostCard(
    host: ScannedHost,
    isPinging: Boolean,
    onClick: () -> Unit,
    onQuickPing: () -> Unit,
    onOpenWeb: (String) -> Unit = {},
    onOpenWizard: ((ip: String, suggestedName: String) -> Unit)? = null,
    onOpenPortScan: () -> Unit = {}
) {
    val visual = DeviceVisuals.forDevice(host.deviceType, host.dhcpStatus)
    val isRogue = host.dhcpStatus == DhcpStatus.ROGUE_UNAUTHORIZED
    val isCapable = host.dhcpStatus == DhcpStatus.CAPABLE_IDLE

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(
            containerColor = when {
                isRogue -> AfroErrorContainer.copy(alpha = 0.45f)
                isCapable -> AfroWarningBg.copy(alpha = 0.35f)
                else -> Color.White
            }
        ),
        border = BorderStroke(
            width = if (isRogue) 2.dp else if (isCapable) 1.5.dp else 1.dp,
            color = when {
                isRogue -> AfroError
                isCapable -> AfroOrange
                host.isMikroTik -> AfroGreenPrimary.copy(alpha = 0.45f)
                else -> AfroOutline
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag("host_card_${host.ip}")
    ) {
        Column(modifier = Modifier.padding(14.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                // Distinct device type logo avatar & color
                Box(
                    modifier = Modifier
                        .size(40.dp)
                        .clip(CircleShape)
                        .background(if (isRogue || isCapable) visual.primaryColor else visual.containerColor)
                        .border(1.5.dp, visual.primaryColor, CircleShape),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = visual.icon,
                        contentDescription = host.deviceType.label,
                        tint = if (isRogue || isCapable) Color.White else visual.primaryColor,
                        modifier = Modifier.size(21.dp)
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(
                            text = host.ip,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (isRogue) AfroError else if (isCapable) AfroWarningText else AfroTextInk
                        )
                        if (host.dhcpStatus != DhcpStatus.NONE) {
                            Surface(
                                color = visual.primaryColor,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = host.dhcpStatus.badgeText,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = Color.White,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        } else {
                            Surface(
                                color = visual.containerColor,
                                shape = RoundedCornerShape(6.dp)
                            ) {
                                Text(
                                    text = visual.shortBadge,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = visual.primaryColor,
                                    modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                                )
                            }
                        }
                    }
                    Text(
                        text = buildString {
                            append(host.name.ifEmpty { host.deviceType.label })
                            if (host.vendor.isNotEmpty() && !host.name.contains(host.vendor, ignoreCase = true)) {
                                append(" · ${host.vendor}")
                            }
                        },
                        style = MaterialTheme.typography.labelMedium,
                        color = AfroTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }

                Column(horizontalAlignment = Alignment.End, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    LatencyBadge(host = host)
                    host.signalDbm?.let { dbm ->
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                            Icon(
                                Icons.Default.Wifi,
                                contentDescription = "Signal Wi-Fi",
                                tint = DeviceVisuals.signalColor(dbm),
                                modifier = Modifier.size(11.dp)
                            )
                            Text(
                                text = "$dbm dBm",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = DeviceVisuals.signalColor(dbm)
                            )
                        }
                    }
                }
            }

            if (host.dhcpNote.isNotEmpty()) {
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = host.dhcpNote,
                    fontSize = 11.sp,
                    fontWeight = if (isRogue) FontWeight.Bold else FontWeight.Medium,
                    color = visual.primaryColor
                )
            }

            Spacer(modifier = Modifier.height(6.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "MAC: ${host.mac.ifEmpty { "—" }}",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 11.sp,
                    color = AfroTextMuted
                )
                if (host.os.isNotEmpty()) {
                    Text(
                        text = host.os,
                        style = MaterialTheme.typography.labelSmall,
                        color = AfroTextMuted,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            if (host.ports.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    host.ports.take(8).forEach { port ->
                        val portLabel = when (port) {
                            21 -> "21 FTP"
                            22 -> "22 SSH"
                            23 -> "23 Telnet"
                            53 -> "53 DNS"
                            80 -> "80 HTTP"
                            443 -> "443 HTTPS"
                            445 -> "445 SMB"
                            554 -> "554 RTSP"
                            3306 -> "3306 MySQL"
                            3389 -> "3389 RDP"
                            5060 -> "5060 SIP"
                            8080 -> "8080 Web"
                            8291 -> "8291 WinBox"
                            8728 -> "8728 API"
                            8729 -> "8729 API-SSL"
                            else -> port.toString()
                        }
                        val isRouterPort = port == 8291 || port == 8728 || port == 8729 || port == 53
                        Surface(
                            color = if (isRouterPort) visual.containerColor else AfroBackground,
                            shape = RoundedCornerShape(6.dp)
                        ) {
                            Text(
                                text = portLabel,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                fontWeight = if (isRouterPort) FontWeight.Bold else FontWeight.Normal,
                                color = if (isRouterPort) visual.primaryColor else AfroTextInk,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                    if (host.ports.size > 8) {
                        Text(
                            text = "+${host.ports.size - 8}",
                            style = MaterialTheme.typography.labelSmall,
                            color = AfroTextMuted,
                            modifier = Modifier.padding(top = 3.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onQuickPing,
                    enabled = !isPinging,
                    modifier = Modifier.weight(0.95f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    if (isPinging) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.NetworkCheck, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Ping", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }

                if (host.hasWeb) {
                    OutlinedButton(
                        onClick = { onOpenWeb(host.bestWebUrl()) },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(8.dp),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Icon(Icons.Default.Language, contentDescription = null, modifier = Modifier.size(14.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(
                            if (host.isMikroTik) "WebFig" else "Web",
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }

                OutlinedButton(
                    onClick = onOpenPortScan,
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                    shape = RoundedCornerShape(8.dp),
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Default.Lan, contentDescription = null, modifier = Modifier.size(14.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text("Ports", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }

                if (host.isMikroTik && onOpenWizard != null) {
                    Button(
                        onClick = {
                            onOpenWizard(host.ip, host.name.ifBlank { "MikroTik ${host.ip.substringAfterLast('.')}" })
                        },
                        modifier = Modifier.weight(1f).heightIn(min = 48.dp),
                        shape = RoundedCornerShape(8.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
                    ) {
                        Text("Wizard", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
internal fun PingMiniBarChart(summary: PingTestSummary) {
    Surface(
        color = AfroBackground,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(
                    "Paquets ${summary.receivedCount}/${summary.sentCount}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = AfroTextInk
                )
                Text(
                    "Min ${summary.minMs?.let { String.format(Locale.ROOT, "%.1f", it) } ?: "—"} · Max ${summary.maxMs?.let { String.format(Locale.ROOT, "%.1f", it) } ?: "—"} ms",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontSize = 10.sp,
                    color = AfroTextMuted
                )
            }
            Canvas(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(32.dp)
            ) {
                val maxVal = (summary.samplesMs.maxOrNull() ?: 50.0).coerceAtLeast(10.0)
                val barCount = summary.samplesMs.size.coerceAtLeast(1)
                val gap = 8f
                val barW = ((size.width - gap * (barCount - 1)) / barCount).coerceAtLeast(8f)
                summary.samplesMs.forEachIndexed { idx, ms ->
                    val frac = (ms / maxVal).toFloat().coerceIn(0.18f, 1f)
                    val h = size.height * frac
                    val color = when {
                        ms < 15.0 -> AfroSuccess
                        ms < 60.0 -> AfroOrange
                        else -> AfroError
                    }
                    drawRoundRect(
                        color = color,
                        topLeft = Offset(idx * (barW + gap), size.height - h),
                        size = Size(barW, h),
                        cornerRadius = CornerRadius(4f, 4f)
                    )
                }
            }
        }
    }
}

@Composable
internal fun LatencyBadge(host: ScannedHost) {
    val (bg, fg) = when {
        host.latencySource == LatencySource.MNDP && host.latencyMs == null -> AfroPurple.copy(alpha = 0.12f) to AfroPurple
        host.latencyTier == LatencyTier.EXCELLENT -> AfroSuccessContainer to AfroSuccess
        host.latencyTier == LatencyTier.GOOD -> AfroWarningBg to AfroWarningText
        host.latencyTier == LatencyTier.SLOW -> AfroErrorContainer to AfroError
        else -> AfroInfoContainer to AfroInfo
    }
    val text = when {
        host.latencySource == LatencySource.MNDP && host.latencyMs == null -> "MNDP"
        host.latencySource == LatencySource.TCP -> "TCP ${host.formattedLatency()}"
        else -> host.formattedLatency()
    }
    Surface(
        color = bg,
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            fontFamily = JetBrainsMonoFontFamily,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@Composable
internal fun DetailLine(label: String, value: String, monospace: Boolean = false) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
        Spacer(modifier = Modifier.width(8.dp))
        Text(
            text = value,
            fontFamily = if (monospace) JetBrainsMonoFontFamily else null,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = AfroTextInk,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
    }
}
