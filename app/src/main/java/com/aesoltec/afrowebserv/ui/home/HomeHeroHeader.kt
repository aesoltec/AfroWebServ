package com.aesoltec.afrowebserv.ui.home

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material.icons.filled.Devices
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.network.DeviceIpInfo
import com.aesoltec.afrowebserv.data.routeros.RouterTelemetry
import com.aesoltec.afrowebserv.data.server.LocalServerStatus
import com.aesoltec.afrowebserv.data.server.ServerEngineMode
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDeep
import com.aesoltec.afrowebserv.ui.theme.AfroGreenLight
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette
import com.aesoltec.afrowebserv.ui.theme.ThemeController

@Composable
internal fun DashboardHeroHeader(
    sites: List<MikhmonSite>,
    selectedSite: MikhmonSite?,
    telemetry: RouterTelemetry?,
    localServerStatus: LocalServerStatus,
    deviceIpInfo: DeviceIpInfo?,
    isRefreshing: Boolean,
    isDiscoveringMndp: Boolean,
    lastSyncedAt: String,
    onSelectSite: (MikhmonSite) -> Unit,
    onRefresh: () -> Unit,
    onRefreshLocalIp: () -> Unit,
    onDiscoverMndp: () -> Unit,
    onToggleServer: (Boolean) -> Unit,
    onOpenLocalWeb: () -> Unit,
    onOpenServerManager: () -> Unit,
    onOpenSettings: () -> Unit = {}
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val palette = LocalAfroPalette.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(
                if (palette.isAmoledSunlight) {
                    Brush.verticalGradient(listOf(Color.Black, Color(0xFF04140D)))
                } else {
                    Brush.verticalGradient(listOf(AfroGreenDeep, AfroGreenPrimary, AfroGreenLight))
                },
                shape = RoundedCornerShape(bottomStart = 28.dp, bottomEnd = 28.dp)
            )
            .statusBarsPadding()
            .padding(horizontal = 16.dp, vertical = 14.dp)
            .testTag("hero_card")
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Box(
                    modifier = Modifier
                        .size(46.dp)
                        .clip(RoundedCornerShape(14.dp))
                        .background(
                            if (palette.isAmoledSunlight) palette.primaryContainer else Color.White.copy(alpha = 0.18f)
                        ),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Default.Router,
                        contentDescription = "AfroWebServ",
                        tint = if (palette.isAmoledSunlight) palette.primary else Color.White,
                        modifier = Modifier.size(26.dp)
                    )
                }
                Spacer(modifier = Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "AfroWebServ",
                        style = MaterialTheme.typography.headlineMedium,
                        color = Color.White
                    )
                    Text(
                        text = "Couteau Suisse Réseaux & MikroTik · par AESOLTEC",
                        style = MaterialTheme.typography.labelMedium,
                        color = if (palette.isAmoledSunlight) palette.textMuted else Color.White.copy(alpha = 0.85f)
                    )
                }
                IconButton(
                    onClick = {
                        val next = ThemeController.toggleAmoledSunlight(context)
                        Toast.makeText(
                            context,
                            if (next.name == "AMOLED_SUNLIGHT") "Mode AMOLED Plein Soleil activé" else "Thème clair restauré",
                            Toast.LENGTH_SHORT
                        ).show()
                    },
                    modifier = Modifier.testTag("btn_hero_amoled_toggle")
                ) {
                    Icon(
                        imageVector = Icons.Default.Contrast,
                        contentDescription = if (palette.isAmoledSunlight) "Désactiver AMOLED plein soleil" else "Activer AMOLED plein soleil",
                        tint = if (palette.isAmoledSunlight) palette.secondary else Color.White
                    )
                }
                IconButton(
                    onClick = onDiscoverMndp,
                    modifier = Modifier.testTag("btn_hero_mndp")
                ) {
                    if (isDiscoveringMndp) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Wifi, contentDescription = "Découvrir MNDP", tint = Color.White)
                    }
                }
                IconButton(
                    onClick = onRefresh,
                    modifier = Modifier.testTag("btn_hero_refresh")
                ) {
                    if (isRefreshing) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    } else {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualiser", tint = Color.White)
                    }
                }
                IconButton(
                    onClick = onOpenSettings,
                    modifier = Modifier.testTag("btn_hero_settings")
                ) {
                    Icon(Icons.Default.Settings, contentDescription = "Paramètres & Provisionnement", tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(12.dp))

            // Local Server Status & 127.0.0.1:8080 Bar
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Box(
                            modifier = Modifier
                                .size(9.dp)
                                .clip(CircleShape)
                                .background(
                                    when {
                                        localServerStatus.isRunning -> Color(0xFF8CFFBE)
                                        localServerStatus.isStarting -> Color(0xFFFFE082)
                                        else -> Color(0xFFFF8A65)
                                    }
                                )
                        )
                        Spacer(modifier = Modifier.width(7.dp))
                        Text(
                            text = when {
                                localServerStatus.isRunning -> {
                                    val engine = if (localServerStatus.engineMode == ServerEngineMode.NATIVE_PHP) {
                                        "PHP 7.4"
                                    } else {
                                        "Mikhmon intégré"
                                    }
                                    "Serveur actif · $engine"
                                }
                                localServerStatus.isStarting -> "Démarrage du serveur PHP…"
                                else -> localServerStatus.lastError ?: "Serveur arrêté"
                            },
                            color = Color.White,
                            style = MaterialTheme.typography.labelLarge,
                            fontWeight = FontWeight.SemiBold
                        )
                    }
                    Text(
                        text = "${localServerStatus.baseUrl}/",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 14.sp,
                        color = Color.White.copy(alpha = 0.94f),
                        modifier = Modifier
                            .clickable(enabled = localServerStatus.isRunning, onClick = onOpenLocalWeb)
                            .padding(top = 2.dp)
                    )
                }

                IconButton(
                    onClick = {
                        val url = "${localServerStatus.baseUrl}/"
                        clipboard.setText(AnnotatedString(url))
                        Toast.makeText(context, "URL copiée : $url", Toast.LENGTH_SHORT).show()
                    },
                    modifier = Modifier.testTag("btn_copy_local_url")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = "Copier URL 127.0.0.1", tint = Color.White)
                }
                IconButton(
                    onClick = onOpenServerManager,
                    modifier = Modifier.testTag("btn_open_server_manager")
                ) {
                    Icon(Icons.Default.Dns, contentDescription = "Gestionnaire Serveur (htdocs)", tint = Color.White)
                }
                IconButton(
                    onClick = onOpenLocalWeb,
                    enabled = localServerStatus.isRunning,
                    modifier = Modifier.testTag("btn_open_local_127")
                ) {
                    Icon(Icons.Default.OpenInBrowser, contentDescription = "Ouvrir 127.0.0.1", tint = Color.White)
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // Device Own IP Address Card (one-tap copy & refresh)
            Surface(
                color = Color.White.copy(alpha = 0.14f),
                shape = RoundedCornerShape(14.dp),
                border = BorderStroke(1.dp, Color.White.copy(alpha = 0.22f)),
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable {
                        onRefreshLocalIp()
                        if (deviceIpInfo != null) {
                            Toast.makeText(
                                context,
                                "IP actualisée : ${deviceIpInfo.ip} (${deviceIpInfo.connectionType})",
                                Toast.LENGTH_SHORT
                            ).show()
                        } else {
                            Toast.makeText(context, "Aucune adresse IP détectée", Toast.LENGTH_SHORT).show()
                        }
                    }
                    .testTag("device_ip_card")
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp)
                ) {
                    Icon(
                        imageVector = Icons.Default.Devices,
                        contentDescription = "Adresse IP de l'appareil",
                        tint = Color(0xFF8CFFBE),
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(10.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = if (deviceIpInfo != null) {
                                "IP de l'appareil · ${deviceIpInfo.connectionType} (${deviceIpInfo.interfaceName})"
                            } else {
                                "IP de l'appareil · Hors ligne"
                            },
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelSmall,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = deviceIpInfo?.ip ?: "Non connecté",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Bold,
                                color = Color.White,
                                modifier = Modifier.testTag("device_ip_value")
                            )
                            if (deviceIpInfo?.vpnIp != null && deviceIpInfo.vpnIp != deviceIpInfo.ip) {
                                Surface(
                                    color = Color.Black.copy(alpha = 0.25f),
                                    shape = RoundedCornerShape(6.dp)
                                ) {
                                    Text(
                                        text = "VPN ${deviceIpInfo.vpnIp}",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = Color(0xFFFFE082),
                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                    )
                                }
                            }
                        }
                    }
                    if (deviceIpInfo != null) {
                        IconButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(deviceIpInfo.ip))
                                Toast.makeText(
                                    context,
                                    "IP appareil copiée : ${deviceIpInfo.ip}",
                                    Toast.LENGTH_SHORT
                                ).show()
                            },
                            modifier = Modifier.testTag("btn_copy_device_ip")
                        ) {
                            Icon(
                                imageVector = Icons.Default.ContentCopy,
                                contentDescription = "Copier l'adresse IP de l'appareil",
                                tint = Color.White,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else {
                        Spacer(modifier = Modifier.height(48.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(10.dp))

            Button(
                onClick = { onToggleServer(!localServerStatus.isRunning) },
                enabled = !localServerStatus.isStarting,
                colors = ButtonDefaults.buttonColors(
                    containerColor = Color.White,
                    contentColor = if (localServerStatus.isRunning) AfroGreenDark else AfroGreenPrimary
                ),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .testTag("btn_toggle_local_server")
            ) {
                Text(
                    text = when {
                        localServerStatus.isStarting -> "Démarrage en cours…"
                        localServerStatus.isRunning -> "Arrêter le serveur"
                        else -> "Démarrer le serveur"
                    },
                    fontWeight = FontWeight.Bold,
                    fontSize = 15.sp
                )
            }

            if (sites.isNotEmpty()) {
                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    sites.forEach { site ->
                        val active = site.id == selectedSite?.id
                        FilterChip(
                            selected = active,
                            onClick = { onSelectSite(site) },
                            label = {
                                Text(
                                    text = site.name,
                                    fontWeight = if (active) FontWeight.Bold else FontWeight.Medium,
                                    maxLines = 1
                                )
                            },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = Color.White,
                                selectedLabelColor = AfroGreenPrimary,
                                containerColor = Color.White.copy(alpha = 0.16f),
                                labelColor = Color.White
                            ),
                            border = null
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            // MikroTik Router API Connection Status Pill
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .clip(RoundedCornerShape(24.dp))
                    .background(Color.Black.copy(alpha = 0.22f))
                    .padding(horizontal = 12.dp, vertical = 6.dp)
            ) {
                val isOnline = telemetry?.reachable == true
                val hasIp = !selectedSite?.ip.isNullOrBlank()
                Box(
                    modifier = Modifier
                        .size(9.dp)
                        .clip(CircleShape)
                        .background(
                            when {
                                isRefreshing -> Color(0xFFFFD54F)
                                isOnline -> Color(0xFF00E676)
                                !hasIp -> Color(0xFFFFD54F)
                                else -> Color(0xFFFF8A65)
                            }
                        )
                )
                Spacer(modifier = Modifier.width(8.dp))
                val statusLabel = when {
                    isRefreshing -> "Connexion à ${selectedSite?.ip ?: "..."}…"
                    isOnline -> "Routeur en ligne · ${selectedSite?.ip} (${telemetry?.latencyMs ?: 0} ms)"
                    !hasIp -> "Adresse IP routeur libre à définir"
                    else -> "Routeur hors ligne · ${selectedSite?.ip}"
                }
                Text(
                    text = statusLabel,
                    color = Color.White,
                    style = MaterialTheme.typography.labelMedium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (lastSyncedAt.isNotEmpty() && !isRefreshing) {
                    Spacer(modifier = Modifier.width(8.dp))
                    Text(
                        text = lastSyncedAt,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        color = Color.White.copy(alpha = 0.7f)
                    )
                }
            }
        }
    }
}
