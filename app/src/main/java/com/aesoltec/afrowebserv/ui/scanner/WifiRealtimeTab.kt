package com.aesoltec.afrowebserv.ui.scanner

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.network.ConnectedWifiInfo
import com.aesoltec.afrowebserv.data.network.WifiAccessPointItem
import com.aesoltec.afrowebserv.data.network.WifiBand
import com.aesoltec.afrowebserv.data.network.WifiRealtimeScanner
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDeep
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily

@Composable
fun WifiRealtimeTabContent(
    uiState: ScannerUiState,
    onRefreshNow: () -> Unit,
    onToggleLive: () -> Unit,
    onSelectBand: (WifiBand) -> Unit,
    onPingGateway: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) {
        onRefreshNow()
    }

    val snap = uiState.wifiSnapshot
    val conn = snap.connected
    val filteredAps = uiState.filteredWifiAps

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
        contentPadding = PaddingValues(bottom = 20.dp)
    ) {
        // 1. Permission request card if OS location / nearby Wi-Fi not yet granted
        if (!snap.hasLocationPermission) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = AfroWarningBg),
                    border = BorderStroke(1.dp, AfroOrange),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Icon(Icons.Default.Security, contentDescription = null, tint = AfroOrange)
                            Text(
                                text = "Permission Wi-Fi requise par Android",
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp,
                                color = AfroWarningText
                            )
                        }
                        Text(
                            text = "Android exige l'accès à la localisation au premier plan pour lister les points d'accès Wi-Fi environnants, leurs canaux et le niveau de signal RSSI.",
                            fontSize = 12.sp,
                            color = AfroTextInk
                        )
                        Button(
                            onClick = {
                                val perms = buildList {
                                    add(Manifest.permission.ACCESS_FINE_LOCATION)
                                    add(Manifest.permission.ACCESS_COARSE_LOCATION)
                                    if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                        add(Manifest.permission.NEARBY_WIFI_DEVICES)
                                    }
                                }.toTypedArray()
                                permissionLauncher.launch(perms)
                            },
                            colors = ButtonDefaults.buttonColors(containerColor = AfroOrange),
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_grant_wifi_permission")
                        ) {
                            Text("Autoriser le scan Wi-Fi temps réel", fontWeight = FontWeight.Bold, color = Color.White)
                        }
                    }
                }
            }
        }

        // 2. Hero Connected Wi-Fi Card with live Signal Gauge & RSSI Sparkline
        item {
            ConnectedWifiHeroCard(
                connected = conn,
                rssiHistory = uiState.wifiRssiHistory,
                isLive = uiState.isWifiLive,
                isWifiEnabled = snap.isWifiEnabled,
                onPingGateway = onPingGateway
            )
        }

        // 3. Controls & Notice
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Button(
                    onClick = onRefreshNow,
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_wifi_scan_now")
                ) {
                    Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Scanner Wi-Fi", fontWeight = FontWeight.Bold, maxLines = 1)
                }

                OutlinedButton(
                    onClick = onToggleLive,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_wifi_toggle_live")
                ) {
                    Icon(
                        imageVector = if (uiState.isWifiLive) Icons.Default.Pause else Icons.Default.PlayArrow,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = if (uiState.isWifiLive) AfroOrange else AfroGreenPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        if (uiState.isWifiLive) "Direct (ON)" else "En pause",
                        fontWeight = FontWeight.SemiBold,
                        color = if (uiState.isWifiLive) AfroOrange else AfroGreenPrimary
                    )
                }
            }
        }

        snap.scanThrottledOrNotice?.let { note ->
            if (snap.hasLocationPermission) {
                item {
                    Surface(
                        color = AfroWarningBg,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = note,
                            fontSize = 11.sp,
                            color = AfroWarningText,
                            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
                        )
                    }
                }
            }
        }

        // 4. Band Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                WifiBand.entries.forEach { band ->
                    val count = if (band == WifiBand.ALL) snap.accessPoints.size
                    else snap.accessPoints.count { it.band == band }
                    FilterChip(
                        selected = uiState.wifiBandFilter == band,
                        onClick = { onSelectBand(band) },
                        label = { Text("${band.label} ($count)") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroGreenPrimary,
                            selectedLabelColor = Color.White
                        )
                    )
                }
            }
        }

        // 4b. Universal Wi-Fi Channel Congestion Analyzer (2.4 / 5 / 6 GHz — INNOV-16)
        item {
            WifiChannelAnalyzerCard(
                accessPoints = snap.accessPoints,
                connected = conn,
                selectedBandFilter = uiState.wifiBandFilter
            )
        }

        // 5. Nearby Access Points List
        if (filteredAps.isEmpty()) {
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
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Icon(
                            imageVector = if (snap.isWifiEnabled) Icons.Default.Wifi else Icons.Default.WifiOff,
                            contentDescription = null,
                            tint = AfroTextMuted,
                            modifier = Modifier.size(38.dp)
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = if (!snap.isWifiEnabled) "Wi-Fi désactivé" else "Aucun point d'accès listé",
                            fontWeight = FontWeight.Bold,
                            color = AfroTextInk
                        )
                        Text(
                            text = "Appuyez sur « Scanner Wi-Fi » pour actualiser la détection des réseaux autour de vous.",
                            fontSize = 12.sp,
                            color = AfroTextMuted
                        )
                    }
                }
            }
        } else {
            items(filteredAps, key = { it.bssid }) { ap ->
                WifiAccessPointCard(ap = ap)
            }
        }
    }
}

@Composable
private fun ConnectedWifiHeroCard(
    connected: ConnectedWifiInfo,
    rssiHistory: List<Int>,
    isLive: Boolean,
    isWifiEnabled: Boolean,
    onPingGateway: (String) -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = Color.Transparent),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("connected_wifi_hero_card")
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(Brush.linearGradient(listOf(AfroGreenDeep, AfroGreenPrimary)))
                .padding(16.dp)
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(14.dp)
                ) {
                    // Radial signal strength gauge
                    SignalGaugeCircle(
                        rssiDbm = connected.rssiDbm,
                        percent = connected.signalPercent,
                        isConnected = connected.isConnected
                    )

                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .clip(CircleShape)
                                    .background(if (connected.isConnected && isLive) Color(0xFF7CFFB2) else Color.White.copy(alpha = 0.5f))
                            )
                            Text(
                                text = when {
                                    !isWifiEnabled -> "Wi-Fi hors ligne"
                                    connected.isConnected -> "Connecté · ${WifiRealtimeScanner.rssiQualityLabel(connected.rssiDbm)}"
                                    else -> "En attente de connexion"
                                },
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.85f)
                            )
                        }
                        Text(
                            text = connected.ssid.ifBlank { "Aucun réseau Wi-Fi" },
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold,
                            color = Color.White,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        if (connected.bssid.isNotEmpty()) {
                            Text(
                                text = connected.bssid,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = Color.White.copy(alpha = 0.72f)
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            HeroPill("${connected.band.ifEmpty { "—" }} · CH ${connected.channel.takeIf { it > 0 } ?: "—"}")
                            HeroPill("${connected.linkSpeedMbps} Mbps")
                        }
                    }
                }

                // Live RSSI Sparkline
                if (rssiHistory.size >= 2) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "Historique signal RSSI (temps réel)",
                                fontSize = 10.sp,
                                color = Color.White.copy(alpha = 0.75f)
                            )
                            Text(
                                text = "${rssiHistory.minOrNull()} / ${rssiHistory.maxOrNull()} dBm",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = Color(0xFF9EFFC5)
                            )
                        }
                        val sparklinePath = remember(rssiHistory) { Path() }
                        Canvas(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(42.dp)
                                .clip(RoundedCornerShape(8.dp))
                                .background(Color.White.copy(alpha = 0.08f))
                                .semantics {
                                    contentDescription = "Historique signal RSSI de ${rssiHistory.minOrNull()} à ${rssiHistory.maxOrNull()} dBm"
                                }
                        ) {
                            val minDbm = -98f
                            val maxDbm = -35f
                            val span = (maxDbm - minDbm).coerceAtLeast(1f)
                            sparklinePath.reset()
                            val stepX = size.width / (rssiHistory.size - 1).coerceAtLeast(1)
                            rssiHistory.forEachIndexed { idx, dbm ->
                                val x = idx * stepX
                                val norm = ((dbm.toFloat() - minDbm) / span).coerceIn(0f, 1f)
                                val y = size.height - (norm * (size.height - 8f) + 4f)
                                if (idx == 0) sparklinePath.moveTo(x, y) else sparklinePath.lineTo(x, y)
                            }
                            drawPath(
                                path = sparklinePath,
                                color = Color(0xFF7CFFB2),
                                style = Stroke(width = 3f, cap = StrokeCap.Round)
                            )
                            // Highlight latest sample
                            val lastNorm = ((rssiHistory.last().toFloat() - minDbm) / span).coerceIn(0f, 1f)
                            val lastY = size.height - (lastNorm * (size.height - 8f) + 4f)
                            drawCircle(
                                color = Color.White,
                                radius = 4.5f,
                                center = Offset(size.width, lastY)
                            )
                        }
                    }
                }

                // Active IP / Gateway / DHCP Summary Strip
                Surface(
                    color = Color.White.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("IP : ${connected.localIp.ifEmpty { "—" }}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = Color.White)
                            Text("DHCP : ${connected.dhcpServerIp.ifEmpty { connected.gatewayIp.ifEmpty { "—" } }}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = Color(0xFFFFE082), fontWeight = FontWeight.SemiBold)
                        }
                        if (connected.gatewayIp.isNotEmpty()) {
                            Surface(
                                color = Color.White,
                                shape = RoundedCornerShape(8.dp),
                                onClick = { onPingGateway(connected.gatewayIp) },
                                modifier = Modifier
                                    .minimumInteractiveComponentSize()
                                    .testTag("btn_wifi_ping_gw")
                            ) {
                                Text(
                                    text = "Ping GW",
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AfroGreenPrimary,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp)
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
private fun SignalGaugeCircle(
    rssiDbm: Int,
    percent: Int,
    isConnected: Boolean
) {
    val sweep = if (isConnected) (percent / 100f) * 260f else 0f
    val arcColor = when {
        !isConnected -> Color.White.copy(alpha = 0.25f)
        rssiDbm >= -55 -> Color(0xFF7CFFB2)
        rssiDbm >= -67 -> Color(0xFFB9F6CA)
        rssiDbm >= -77 -> Color(0xFFFFCA28)
        else -> Color(0xFFFF8A80)
    }
    Box(
        modifier = Modifier.size(76.dp),
        contentAlignment = Alignment.Center
    ) {
        Canvas(modifier = Modifier.fillMaxSize()) {
            val stroke = 7.dp.toPx()
            drawArc(
                color = Color.White.copy(alpha = 0.2f),
                startAngle = 140f,
                sweepAngle = 260f,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
            drawArc(
                color = arcColor,
                startAngle = 140f,
                sweepAngle = sweep,
                useCenter = false,
                style = Stroke(width = stroke, cap = StrokeCap.Round)
            )
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                text = if (isConnected) "$rssiDbm" else "—",
                fontFamily = JetBrainsMonoFontFamily,
                fontWeight = FontWeight.ExtraBold,
                fontSize = 16.sp,
                color = Color.White
            )
            Text(
                text = "dBm",
                fontSize = 9.sp,
                color = Color.White.copy(alpha = 0.78f)
            )
        }
    }
}

@Composable
private fun HeroPill(label: String) {
    Surface(
        color = Color.White.copy(alpha = 0.16f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = label,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 10.sp,
            color = Color.White,
            fontWeight = FontWeight.SemiBold,
            modifier = Modifier.padding(horizontal = 7.dp, vertical = 3.dp)
        )
    }
}

@Composable
private fun WifiAccessPointCard(ap: WifiAccessPointItem) {
    val sigColor = DeviceVisuals.signalColor(ap.rssiDbm)
    Card(
        shape = RoundedCornerShape(14.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(
            width = if (ap.isDuplicateSsidWarning) 1.5.dp else if (ap.isConnected) 1.5.dp else 1.dp,
            color = when {
                ap.isDuplicateSsidWarning -> AfroError
                ap.isConnected -> AfroGreenPrimary
                else -> AfroOutline
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("wifi_ap_${ap.bssid}")
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(12.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Custom 4-bar signal strength meter
            SignalStrengthBars(level = ap.signalLevel, color = sigColor)

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = ap.ssid,
                        fontWeight = FontWeight.Bold,
                        fontSize = 14.sp,
                        color = if (ap.isDuplicateSsidWarning) AfroError else AfroTextInk,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    if (ap.isConnected) {
                        Surface(color = AfroGreenContainer, shape = RoundedCornerShape(6.dp)) {
                            Text(
                                text = "ACTIF",
                                fontSize = 9.sp,
                                fontWeight = FontWeight.Bold,
                                color = AfroGreenPrimary,
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp)
                            )
                        }
                    }
                    if (ap.isDuplicateSsidWarning) {
                        Surface(color = AfroErrorContainer, shape = RoundedCornerShape(6.dp)) {
                            Row(
                                modifier = Modifier.padding(horizontal = 5.dp, vertical = 2.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(2.dp)
                            ) {
                                Icon(Icons.Default.Warning, contentDescription = null, tint = AfroError, modifier = Modifier.size(10.dp))
                                Text(
                                    text = "SSID MIXTE",
                                    fontSize = 8.5.sp,
                                    fontWeight = FontWeight.Bold,
                                    color = AfroError
                                )
                            }
                        }
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = ap.bssid,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = AfroTextMuted
                    )
                    if (ap.vendorHint.isNotEmpty()) {
                        Text(
                            text = "· ${ap.vendorHint}",
                            fontSize = 10.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = AfroGreenPrimary
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Surface(color = AfroOutline.copy(alpha = 0.55f), shape = RoundedCornerShape(6.dp)) {
                        Text(
                            text = "${ap.band.label} · CH ${ap.channel} · ${ap.channelWidthMhz}MHz",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 9.5.sp,
                            color = AfroTextInk,
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                        )
                    }
                    Surface(
                        color = if (ap.isOpen) AfroErrorContainer else AfroGreenContainer.copy(alpha = 0.65f),
                        shape = RoundedCornerShape(6.dp)
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(3.dp)
                        ) {
                            Icon(
                                imageVector = if (ap.isOpen) Icons.Default.LockOpen else Icons.Default.Lock,
                                contentDescription = null,
                                tint = if (ap.isOpen) AfroError else AfroGreenPrimary,
                                modifier = Modifier.size(10.dp)
                            )
                            Text(
                                text = ap.security,
                                fontSize = 9.5.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = if (ap.isOpen) AfroError else AfroGreenPrimary
                            )
                        }
                    }
                }
            }

            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${ap.rssiDbm} dBm",
                    fontFamily = JetBrainsMonoFontFamily,
                    fontWeight = FontWeight.Bold,
                    fontSize = 13.sp,
                    color = sigColor
                )
                Text(
                    text = "${ap.signalPercent}%",
                    fontSize = 10.sp,
                    color = AfroTextMuted
                )
            }
        }
    }
}

@Composable
private fun SignalStrengthBars(level: Int, color: Color) {
    Canvas(
        modifier = Modifier
            .width(28.dp)
            .height(26.dp)
    ) {
        val barCount = 4
        val gap = 3.dp.toPx()
        val barWidth = (size.width - gap * (barCount - 1)) / barCount
        for (i in 0 until barCount) {
            val fraction = (i + 1) / barCount.toFloat()
            val barHeight = size.height * (0.28f + 0.72f * fraction)
            val active = (i + 1) <= level.coerceAtLeast(if (level > 0) 1 else 0)
            drawRoundRect(
                color = if (active) color else Color.LightGray.copy(alpha = 0.4f),
                topLeft = Offset(i * (barWidth + gap), size.height - barHeight),
                size = Size(barWidth, barHeight),
                cornerRadius = CornerRadius(2.dp.toPx(), 2.dp.toPx())
            )
        }
    }
}
