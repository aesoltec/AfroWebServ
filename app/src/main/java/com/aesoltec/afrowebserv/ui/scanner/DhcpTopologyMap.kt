package com.aesoltec.afrowebserv.ui.scanner

import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTransformGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CenterFocusStrong
import androidx.compose.material.icons.filled.GppBad
import androidx.compose.material.icons.filled.GridView
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Smartphone
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.network.ActiveDhcpContext
import com.aesoltec.afrowebserv.data.network.ConnectedWifiInfo
import com.aesoltec.afrowebserv.data.network.DhcpStatus
import com.aesoltec.afrowebserv.data.network.NetworkDeviceType
import com.aesoltec.afrowebserv.data.network.ScannedHost
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

private data class PositionedNode(
    val host: ScannedHost,
    val center: Offset,
    val isCore: Boolean = false
)

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DhcpTopologyMapContent(
    uiState: ScannerUiState,
    onSelectHost: (ScannedHost) -> Unit,
    onStartScan: () -> Unit,
    onToggleLayoutMode: () -> Unit,
    onFilterRogue: () -> Unit,
    onFilterCapable: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        // 1. Live DHCP Security Status Banner (Red for Rogue, Orange for Capable, Green for Clean)
        DhcpRiskBanner(
            dhcpContext = uiState.dhcpContext,
            rogueCount = uiState.rogueDhcpCount,
            capableCount = uiState.dhcpCapableCount,
            hostCount = uiState.hosts.size,
            onFilterRogue = onFilterRogue,
            onFilterCapable = onFilterCapable
        )

        // 2. Color Legend Strip
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LegendChip(color = AfroGreenPrimary, label = "DHCP Autorisé")
            LegendChip(color = AfroOrange, label = "DHCP Possible")
            LegendChip(color = AfroError, label = "Rogue / Illégal")
            LegendChip(color = Color(0xFF00796B), label = "AP Wi-Fi")
            LegendChip(color = Color(0xFF3949AB), label = "Switch")
            LegendChip(color = AfroPurple, label = "Serveur/NAS")
            LegendChip(color = Color(0xFF00838F), label = "Caméra/IoT")
            LegendChip(color = AfroInfo, label = "Mobile")
            LegendChip(color = Color(0xFF37474F), label = "PC")
            LegendChip(color = Color(0xFF5D4037), label = "Imprimante")
        }

        // 3. Map Surface or Empty State
        if (uiState.hosts.isEmpty() && !uiState.isScanning) {
            MapEmptyState(
                connectedWifi = uiState.wifiSnapshot.connected,
                dhcpContext = uiState.dhcpContext,
                onStartScan = onStartScan,
                modifier = Modifier.weight(1f)
            )
        } else {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(
                    1.dp,
                    if (uiState.rogueDhcpCount > 0) AfroError.copy(alpha = 0.6f)
                    else if (uiState.dhcpCapableCount > 0) AfroOrange.copy(alpha = 0.5f)
                    else AfroOutline
                ),
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .testTag("dhcp_topology_map_card")
            ) {
                Box(modifier = Modifier.fillMaxSize()) {
                    if (uiState.layoutMode == TopologyLayoutMode.RADIAL) {
                        RadialTopologyCanvas(
                            hosts = uiState.hosts,
                            connectedWifi = uiState.wifiSnapshot.connected,
                            dhcpContext = uiState.dhcpContext,
                            pingingHostIp = uiState.pingingHostIp,
                            onSelectHost = onSelectHost,
                            modifier = Modifier.fillMaxSize()
                        )
                    } else {
                        GroupedTopologyGrid(
                            hosts = uiState.hosts,
                            onSelectHost = onSelectHost,
                            modifier = Modifier.fillMaxSize()
                        )
                    }

                    // Top-right floating map controls
                    Row(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .padding(8.dp),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.94f),
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, AfroOutline)
                        ) {
                            IconButton(
                                onClick = onToggleLayoutMode,
                                modifier = Modifier.testTag("btn_toggle_map_layout")
                            ) {
                                Icon(
                                    imageVector = if (uiState.layoutMode == TopologyLayoutMode.RADIAL) {
                                        Icons.Default.GridView
                                    } else {
                                        Icons.Default.Hub
                                    },
                                    contentDescription = "Changer la vue de la carte",
                                    tint = AfroGreenPrimary
                                )
                            }
                        }
                    }

                    // Bottom-left DHCP & signal pill overlay
                    if (uiState.wifiSnapshot.connected.isConnected) {
                        val conn = uiState.wifiSnapshot.connected
                        val sigColor = DeviceVisuals.signalColor(conn.rssiDbm)
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = Color.White.copy(alpha = 0.92f),
                            shadowElevation = 2.dp,
                            border = BorderStroke(1.dp, sigColor.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .align(Alignment.BottomStart)
                                .padding(8.dp)
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(6.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Default.Wifi,
                                    contentDescription = null,
                                    tint = sigColor,
                                    modifier = Modifier.size(14.dp)
                                )
                                Text(
                                    text = "${conn.rssiDbm} dBm · ${conn.band}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = sigColor
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun DhcpRiskBanner(
    dhcpContext: ActiveDhcpContext,
    rogueCount: Int,
    capableCount: Int,
    hostCount: Int,
    onFilterRogue: () -> Unit,
    onFilterCapable: () -> Unit
) {
    when {
        rogueCount > 0 -> {
            Surface(
                color = AfroErrorContainer,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.5.dp, AfroError),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onFilterRogue)
                    .testTag("banner_rogue_dhcp_alert")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.GppBad,
                        contentDescription = "Alerte Rogue DHCP",
                        tint = AfroError,
                        modifier = Modifier.size(24.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "ALERTE : $rogueCount DHCP Non Autorisé / Rogue détecté !",
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = AfroError
                        )
                        Text(
                            text = "Serveurs en rouge sur la carte · Touchez pour filtrer et isoler.",
                            fontSize = 11.sp,
                            color = AfroTextInk
                        )
                    }
                }
            }
        }
        capableCount > 0 -> {
            Surface(
                color = AfroWarningBg,
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AfroOrange),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onFilterCapable)
                    .testTag("banner_dhcp_capable_warning")
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 9.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Warning,
                        contentDescription = "Avertissement DHCP possible",
                        tint = AfroOrange,
                        modifier = Modifier.size(22.dp)
                    )
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "$capableCount équipement(s) peuvent diffuser du DHCP",
                            fontWeight = FontWeight.Bold,
                            fontSize = 12.sp,
                            color = AfroWarningText
                        )
                        Text(
                            text = "En orange sur la carte · DHCP réf : ${dhcpContext.dhcpServerIp ?: dhcpContext.gatewayIp ?: "Auto"}",
                            fontSize = 11.sp,
                            color = AfroTextInk
                        )
                    }
                }
            }
        }
        else -> {
            Surface(
                color = AfroGreenContainer.copy(alpha = 0.7f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, AfroGreenPrimary.copy(alpha = 0.35f)),
                modifier = Modifier.fillMaxWidth()
            ) {
                Row(
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Router,
                        contentDescription = null,
                        tint = AfroGreenPrimary,
                        modifier = Modifier.size(18.dp)
                    )
                    Text(
                        text = if (hostCount > 0) {
                            "Aucun DHCP rogue détecté · Réf : ${dhcpContext.dhcpServerIp ?: dhcpContext.gatewayIp ?: "—"}"
                        } else {
                            "DHCP actif : ${dhcpContext.dhcpServerIp ?: "—"} · Passerelle : ${dhcpContext.gatewayIp ?: "—"}"
                        },
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = AfroGreenPrimary
                    )
                }
            }
        }
    }
}

@Composable
private fun RadialTopologyCanvas(
    hosts: List<ScannedHost>,
    connectedWifi: ConnectedWifiInfo,
    dhcpContext: ActiveDhcpContext,
    pingingHostIp: String?,
    onSelectHost: (ScannedHost) -> Unit,
    modifier: Modifier = Modifier
) {
    var scale by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }
    var offsetY by remember { mutableFloatStateOf(0f) }
    val density = LocalDensity.current

    val hasActiveAlerts = remember(hosts, pingingHostIp) {
        pingingHostIp != null || hosts.any {
            it.dhcpStatus == DhcpStatus.ROGUE_UNAUTHORIZED || it.dhcpStatus == DhcpStatus.CAPABLE_IDLE
        }
    }
    var pulseProgress = 0f
    var pingDotProgress = 0f
    if (hasActiveAlerts) {
        val infiniteTransition = rememberInfiniteTransition(label = "radar_pulse")
        val pAnim by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(1600, easing = FastOutSlowInEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "pulse"
        )
        val dAnim by infiniteTransition.animateFloat(
            initialValue = 0f,
            targetValue = 1f,
            animationSpec = infiniteRepeatable(
                animation = tween(900, easing = LinearEasing),
                repeatMode = RepeatMode.Restart
            ),
            label = "ping_dot"
        )
        pulseProgress = pAnim
        pingDotProgress = dAnim
    }

    BoxWithConstraints(
        modifier = modifier
            .clip(RoundedCornerShape(18.dp))
            .background(
                Brush.radialGradient(
                    colors = listOf(Color(0xFFF6FBF9), Color(0xFFEAF2EE))
                )
            )
            .pointerInput(Unit) {
                detectTransformGestures { _, pan, zoom, _ ->
                    val newScale = (scale * zoom).coerceIn(0.6f, 2.4f)
                    scale = newScale
                    offsetX += pan.x
                    offsetY += pan.y
                }
            }
    ) {
        val widthPx = with(density) { maxWidth.toPx() }
        val heightPx = with(density) { maxHeight.toPx() }
        val center = Offset(widthPx / 2f, heightPx / 2f)
        val minDim = minOf(widthPx, heightPx)

        // Classify nodes into core, inner ring (DHCP risks + infra), and outer ring (clients)
        val coreHost = hosts.firstOrNull { it.dhcpStatus == DhcpStatus.AUTHORIZED }
            ?: hosts.firstOrNull { it.isGateway }
            ?: hosts.firstOrNull { it.isMikroTik }

        val remaining = hosts.filter { it.key != coreHost?.key }
        val innerHosts = remaining.filter {
            it.dhcpStatus == DhcpStatus.ROGUE_UNAUTHORIZED ||
                it.dhcpStatus == DhcpStatus.CAPABLE_IDLE ||
                it.deviceType == NetworkDeviceType.ACCESS_POINT ||
                it.deviceType == NetworkDeviceType.SWITCH ||
                it.deviceType == NetworkDeviceType.SERVER_NAS
        }.sortedWith(
            compareBy<ScannedHost> {
                when (it.dhcpStatus) {
                    DhcpStatus.ROGUE_UNAUTHORIZED -> 0
                    DhcpStatus.CAPABLE_IDLE -> 1
                    else -> 2
                }
            }.thenBy { it.key }
        )
        val outerHosts = remaining.filterNot { h -> innerHosts.any { it.key == h.key } }

        val innerRadius = minDim * 0.28f
        val outerRadius = minDim * 0.44f

        val positionedNodes = remember(hosts, widthPx, heightPx) {
            val list = mutableListOf<PositionedNode>()
            if (coreHost != null) {
                list.add(PositionedNode(coreHost, center, isCore = true))
            }
            innerHosts.forEachIndexed { idx, h ->
                val angle = (2.0 * PI * idx / innerHosts.size.coerceAtLeast(1)) - (PI / 2.0)
                list.add(
                    PositionedNode(
                        host = h,
                        center = Offset(
                            center.x + (innerRadius * cos(angle)).toFloat(),
                            center.y + (innerRadius * sin(angle)).toFloat()
                        )
                    )
                )
            }
            outerHosts.forEachIndexed { idx, h ->
                val angle = (2.0 * PI * idx / outerHosts.size.coerceAtLeast(1)) - (PI / 2.0) + 0.25
                list.add(
                    PositionedNode(
                        host = h,
                        center = Offset(
                            center.x + (outerRadius * cos(angle)).toFloat(),
                            center.y + (outerRadius * sin(angle)).toFloat()
                        )
                    )
                )
            }
            list
        }

        // Virtual transform layer
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer(
                    scaleX = scale,
                    scaleY = scale,
                    translationX = offsetX,
                    translationY = offsetY
                )
        ) {
            val ringStroke = remember {
                Stroke(
                    width = 1.5f,
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 10f))
                )
            }
            val capableDash = remember { PathEffect.dashPathEffect(floatArrayOf(10f, 8f)) }
            val roguePulseStroke = remember { Stroke(width = 3.5f) }
            val capablePulseStroke = remember { Stroke(width = 2f) }
            val corePulseStroke = remember { Stroke(width = 2.5f) }

            // Canvas layer: grid rings, connection lines, rogue alert pulses, ping animation
            Canvas(
                modifier = Modifier
                    .fillMaxSize()
                    .semantics {
                        contentDescription = "Carte réseau en étoile avec ${positionedNodes.size} équipement(s)"
                    }
            ) {
                val dotStep = 36f
                var gx = dotStep
                while (gx < size.width) {
                    var gy = dotStep
                    while (gy < size.height) {
                        drawCircle(
                            color = Color(0xFF0B6E4F).copy(alpha = 0.06f),
                            radius = 2f,
                            center = Offset(gx, gy)
                        )
                        gy += dotStep
                    }
                    gx += dotStep
                }

                // Concentric topology rings
                drawCircle(
                    color = Color(0xFF0B6E4F).copy(alpha = 0.16f),
                    radius = innerRadius,
                    center = center,
                    style = ringStroke
                )
                drawCircle(
                    color = Color(0xFF0B6E4F).copy(alpha = 0.11f),
                    radius = outerRadius,
                    center = center,
                    style = ringStroke
                )

                // Draw links from core to all nodes
                val corePos = positionedNodes.firstOrNull { it.isCore }?.center ?: center
                positionedNodes.forEach { node ->
                    if (!node.isCore) {
                        val visual = DeviceVisuals.forDevice(node.host.deviceType, node.host.dhcpStatus)
                        val isRogue = node.host.dhcpStatus == DhcpStatus.ROGUE_UNAUTHORIZED
                        val isCapable = node.host.dhcpStatus == DhcpStatus.CAPABLE_IDLE
                        val lineEffect = when {
                            isRogue -> PathEffect.dashPathEffect(floatArrayOf(14f, 8f), phase = -pingDotProgress * 44f)
                            isCapable -> capableDash
                            else -> null
                        }
                        drawLine(
                            color = when {
                                isRogue -> AfroError.copy(alpha = 0.85f)
                                isCapable -> AfroOrange.copy(alpha = 0.72f)
                                else -> visual.primaryColor.copy(alpha = 0.32f)
                            },
                            start = corePos,
                            end = node.center,
                            strokeWidth = when {
                                isRogue -> 4.2f
                                isCapable -> 2.8f
                                else -> 1.8f
                            },
                            cap = StrokeCap.Round,
                            pathEffect = lineEffect
                        )

                        // Animated radar ring around Rogue DHCP servers!
                        if (isRogue) {
                            drawCircle(
                                color = AfroError.copy(alpha = (1f - pulseProgress) * 0.65f),
                                radius = 34f + (pulseProgress * 48f),
                                center = node.center,
                                style = roguePulseStroke
                            )
                        } else if (isCapable) {
                            drawCircle(
                                color = AfroOrange.copy(alpha = (1f - pulseProgress) * 0.35f),
                                radius = 30f + (pulseProgress * 22f),
                                center = node.center,
                                style = capablePulseStroke
                            )
                        }

                        // Traveling ping dot when actively pinging this host
                        if (pingingHostIp == node.host.ip) {
                            val px = corePos.x + (node.center.x - corePos.x) * pingDotProgress
                            val py = corePos.y + (node.center.y - corePos.y) * pingDotProgress
                            drawCircle(
                                color = AfroGreenPrimary,
                                radius = 7f,
                                center = Offset(px, py)
                            )
                        }
                    } else if (hasActiveAlerts) {
                        // Subtle green pulse on authorized DHCP core when active monitoring pulse runs
                        drawCircle(
                            color = AfroGreenPrimary.copy(alpha = (1f - pulseProgress) * 0.30f),
                            radius = 40f + (pulseProgress * 30f),
                            center = node.center,
                            style = corePulseStroke
                        )
                    }
                }
            }

            // Placeholder core node when no gateway host has been scanned yet
            if (coreHost == null) {
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (center.x - with(density) { 42.dp.toPx() }).roundToInt(),
                                (center.y - with(density) { 42.dp.toPx() }).roundToInt()
                            )
                        }
                        .size(84.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(
                            modifier = Modifier
                                .size(48.dp)
                                .clip(CircleShape)
                                .background(AfroGreenContainer)
                                .border(2.dp, AfroGreenPrimary, CircleShape),
                            contentAlignment = Alignment.Center
                        ) {
                            Icon(Icons.Default.Router, contentDescription = "DHCP", tint = AfroGreenPrimary)
                        }
                        Text(
                            text = dhcpContext.dhcpServerIp ?: dhcpContext.gatewayIp ?: "LAN",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.sp,
                            fontWeight = FontWeight.Bold,
                            color = AfroGreenPrimary
                        )
                    }
                }
            }

            // Tappable Device Nodes with custom colors & logos
            val nodeBoxWidthDp = 82.dp
            val nodeBoxHeightDp = 76.dp
            val halfW = with(density) { (nodeBoxWidthDp / 2).toPx() }
            val halfH = with(density) { (nodeBoxHeightDp / 2).toPx() }

            positionedNodes.forEach { node ->
                val visual = DeviceVisuals.forDevice(node.host.deviceType, node.host.dhcpStatus)
                val iconCircleSize = if (node.isCore) 52.dp else 40.dp
                val isRogue = node.host.dhcpStatus == DhcpStatus.ROGUE_UNAUTHORIZED
                val isCapable = node.host.dhcpStatus == DhcpStatus.CAPABLE_IDLE
                Box(
                    modifier = Modifier
                        .offset {
                            IntOffset(
                                (node.center.x - halfW).roundToInt(),
                                (node.center.y - halfH).roundToInt()
                            )
                        }
                        .width(nodeBoxWidthDp)
                        .height(nodeBoxHeightDp)
                        .clickable { onSelectHost(node.host) }
                        .testTag("map_node_${node.host.ip}"),
                    contentAlignment = Alignment.Center
                ) {
                    Column(
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        Box(contentAlignment = Alignment.TopEnd) {
                            Box(
                                modifier = Modifier
                                    .size(iconCircleSize)
                                    .clip(CircleShape)
                                    .background(if (isRogue || isCapable || node.isCore) visual.primaryColor else visual.containerColor)
                                    .border(
                                        width = if (isRogue) 2.5.dp else if (node.isCore || isCapable) 2.dp else 1.5.dp,
                                        color = if (isRogue || node.isCore || isCapable) Color.White else visual.primaryColor,
                                        shape = CircleShape
                                    ),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    imageVector = visual.icon,
                                    contentDescription = node.host.deviceType.label,
                                    tint = if (isRogue || isCapable || node.isCore) Color.White else visual.primaryColor,
                                    modifier = Modifier.size(if (node.isCore) 26.dp else 20.dp)
                                )
                            }

                            // Mini status pill for DHCP Rogue / Capable / Authorized
                            if (node.host.dhcpStatus != DhcpStatus.NONE) {
                                Surface(
                                    color = visual.primaryColor,
                                    shape = RoundedCornerShape(6.dp),
                                    border = BorderStroke(1.dp, Color.White),
                                    modifier = Modifier.offset(x = 6.dp, y = (-4).dp)
                                ) {
                                    Text(
                                        text = when (node.host.dhcpStatus) {
                                            DhcpStatus.ROGUE_UNAUTHORIZED -> "!"
                                            DhcpStatus.CAPABLE_IDLE -> "?"
                                            DhcpStatus.AUTHORIZED -> "✓"
                                            DhcpStatus.NONE -> ""
                                        },
                                        color = Color.White,
                                        fontSize = 9.sp,
                                        fontWeight = FontWeight.ExtraBold,
                                        modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                                    )
                                }
                            }
                        }

                        // Compact label pill
                        Surface(
                            color = Color.White.copy(alpha = 0.94f),
                            shape = RoundedCornerShape(6.dp),
                            border = BorderStroke(
                                1.dp,
                                when {
                                    isRogue -> AfroError
                                    isCapable -> AfroOrange
                                    node.isCore -> AfroGreenPrimary
                                    else -> AfroOutline
                                }
                            )
                        ) {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(horizontal = 4.dp, vertical = 1.dp)
                            ) {
                                Text(
                                    text = ".${node.host.ip.substringAfterLast('.')}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 9.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = when {
                                        isRogue -> AfroError
                                        isCapable -> AfroOrange
                                        else -> AfroTextInk
                                    },
                                    maxLines = 1
                                )
                                val sub = when {
                                    isRogue -> "ROGUE"
                                    isCapable -> "DHCP?"
                                    node.isCore -> "DHCP OK"
                                    node.host.name.isNotBlank() -> node.host.name
                                    else -> visual.shortBadge
                                }
                                Text(
                                    text = sub,
                                    fontSize = 7.5.sp,
                                    fontWeight = if (isRogue || isCapable || node.isCore) FontWeight.Bold else FontWeight.Medium,
                                    color = when {
                                        isRogue -> AfroError
                                        isCapable -> AfroOrange
                                        node.isCore -> AfroGreenPrimary
                                        else -> AfroTextMuted
                                    },
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                    }
                }
            }
        }

        // Reset Zoom button
        if (scale != 1f || offsetX != 0f || offsetY != 0f) {
            Surface(
                shape = RoundedCornerShape(12.dp),
                color = Color.White.copy(alpha = 0.94f),
                shadowElevation = 2.dp,
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier
                    .align(Alignment.BottomEnd)
                    .padding(8.dp)
            ) {
                IconButton(
                    onClick = {
                        scale = 1f
                        offsetX = 0f
                        offsetY = 0f
                    },
                    modifier = Modifier.testTag("btn_reset_map_zoom")
                ) {
                    Icon(
                        imageVector = Icons.Default.CenterFocusStrong,
                        contentDescription = "Recentrer la carte",
                        tint = AfroGreenPrimary
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun GroupedTopologyGrid(
    hosts: List<ScannedHost>,
    onSelectHost: (ScannedHost) -> Unit,
    modifier: Modifier = Modifier
) {
    val grouped = remember(hosts) {
        hosts.groupBy { it.deviceType }
            .entries
            .sortedBy { entry ->
                when (entry.key) {
                    NetworkDeviceType.ROGUE_DHCP -> 0
                    NetworkDeviceType.DHCP_CAPABLE -> 1
                    NetworkDeviceType.ROUTER_GATEWAY -> 2
                    NetworkDeviceType.ACCESS_POINT -> 3
                    NetworkDeviceType.SWITCH -> 4
                    NetworkDeviceType.SERVER_NAS -> 5
                    else -> 6
                }
            }
    }

    Column(
        modifier = modifier
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        grouped.forEach { (type, groupHosts) ->
            val sample = groupHosts.first()
            val visual = DeviceVisuals.forDevice(type, sample.dhcpStatus)
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(10.dp)
                            .clip(CircleShape)
                            .background(visual.primaryColor)
                    )
                    Text(
                        text = "${type.label} (${groupHosts.size})",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = visual.primaryColor
                    )
                }
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    groupHosts.forEach { host ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = visual.containerColor.copy(alpha = 0.65f),
                            border = BorderStroke(
                                width = if (host.dhcpStatus == DhcpStatus.ROGUE_UNAUTHORIZED) 2.dp else 1.dp,
                                color = visual.primaryColor.copy(alpha = 0.7f)
                            ),
                            modifier = Modifier
                                .heightIn(min = 48.dp)
                                .clickable { onSelectHost(host) }
                                .testTag("grid_node_${host.ip}")
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Box(
                                    modifier = Modifier
                                        .size(30.dp)
                                        .clip(CircleShape)
                                        .background(visual.primaryColor),
                                    contentAlignment = Alignment.Center
                                ) {
                                    Icon(
                                        imageVector = visual.icon,
                                        contentDescription = type.label,
                                        tint = Color.White,
                                        modifier = Modifier.size(17.dp)
                                    )
                                }
                                Column {
                                    Text(
                                        text = host.ip,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = AfroTextInk
                                    )
                                    Text(
                                        text = host.name.ifBlank { host.vendor.ifBlank { host.formattedLatency() } },
                                        fontSize = 10.sp,
                                        color = AfroTextMuted,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MapEmptyState(
    connectedWifi: ConnectedWifiInfo,
    dhcpContext: ActiveDhcpContext,
    onStartScan: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        shape = RoundedCornerShape(18.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Box(
                modifier = Modifier
                    .size(72.dp)
                    .clip(CircleShape)
                    .background(AfroGreenContainer),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Default.Hub,
                    contentDescription = null,
                    tint = AfroGreenPrimary,
                    modifier = Modifier.size(38.dp)
                )
            }
            Spacer(modifier = Modifier.height(14.dp))
            Text(
                text = "Cartographie DHCP Virtuelle",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = AfroTextInk
            )
            Spacer(modifier = Modifier.height(6.dp))
            Text(
                text = "Visualisez chaque équipement avec son icône et sa couleur : vert pour le DHCP autorisé, orange pour les équipements pouvant diffuser du DHCP, et rouge clignotant pour tout serveur DHCP non autorisé (Rogue).",
                style = MaterialTheme.typography.bodySmall,
                color = AfroTextMuted,
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.height(12.dp))
            if (connectedWifi.isConnected || !dhcpContext.gatewayIp.isNullOrBlank()) {
                Surface(
                    color = AfroInfoContainer,
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Default.Smartphone,
                            contentDescription = null,
                            tint = AfroInfo,
                            modifier = Modifier.size(16.dp)
                        )
                        Text(
                            text = "IP locale : ${dhcpContext.localIp ?: "—"} · DHCP : ${dhcpContext.dhcpServerIp ?: dhcpContext.gatewayIp ?: "—"}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = AfroInfo,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                }
                Spacer(modifier = Modifier.height(14.dp))
            }
            Button(
                onClick = onStartScan,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                shape = RoundedCornerShape(12.dp),
                contentPadding = PaddingValues(horizontal = 24.dp, vertical = 12.dp),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_map_launch_scan")
            ) {
                Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(8.dp))
                Text("Cartographier le réseau", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun LegendChip(color: Color, label: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = color.copy(alpha = 0.12f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(5.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(color)
            )
            Text(
                text = label,
                fontSize = 10.sp,
                fontWeight = FontWeight.SemiBold,
                color = color
            )
        }
    }
}
