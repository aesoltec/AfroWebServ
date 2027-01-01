package com.aesoltec.afrowebserv.ui.home

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ErrorOutline
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.RouterTelemetry
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily

@Composable
internal fun MikroTikStatusCard(
    site: MikhmonSite?,
    telemetry: RouterTelemetry?,
    isRefreshing: Boolean,
    localSubnet: String,
    onConfigureRouter: () -> Unit,
    onOpenAfroBox: () -> Unit,
    onRefresh: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
        elevation = CardDefaults.cardElevation(defaultElevation = 2.dp),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("mikrotik_status_card")
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(
                        modifier = Modifier
                            .size(38.dp)
                            .clip(RoundedCornerShape(10.dp))
                            .background(
                                if (telemetry?.reachable == true) AfroSuccessContainer else AfroErrorContainer
                            ),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            imageVector = if (telemetry?.reachable == true) Icons.Default.NetworkCheck else Icons.Default.ErrorOutline,
                            contentDescription = null,
                            tint = if (telemetry?.reachable == true) AfroSuccess else AfroError,
                            modifier = Modifier.size(22.dp)
                        )
                    }
                    Spacer(modifier = Modifier.width(12.dp))
                    Column {
                        Text(
                            text = if (telemetry?.reachable == true) {
                                telemetry.systemResource.identity
                            } else {
                                site?.hotspotName ?: "Statut Hotspot MikroTik"
                            },
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = if (telemetry?.reachable == true) {
                                "${telemetry.systemResource.boardName} · ROS ${telemetry.systemResource.version}"
                            } else {
                                "Sous-réseau local : $localSubnet"
                            },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }

                // Hotspot Server status badge
                val hsServer = telemetry?.hotspotServers?.firstOrNull()
                val hasIp = !site?.ip.isNullOrBlank()
                Surface(
                    color = when {
                        telemetry?.reachable == true && hsServer != null && !hsServer.disabled -> AfroSuccessContainer
                        telemetry?.reachable == true -> AfroGoldContainer
                        !hasIp -> AfroGoldContainer
                        else -> AfroErrorContainer
                    },
                    shape = RoundedCornerShape(20.dp)
                ) {
                    Text(
                        text = when {
                            telemetry?.reachable == true && hsServer != null && !hsServer.disabled -> "Hotspot Actif"
                            telemetry?.reachable == true -> "API Prête"
                            !hasIp -> "IP à définir"
                            else -> "Déconnecté"
                        },
                        color = when {
                            telemetry?.reachable == true && hsServer != null && !hsServer.disabled -> AfroGreenDark
                            telemetry?.reachable == true -> AfroGoldDark
                            !hasIp -> AfroGoldDark
                            else -> AfroError
                        },
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 5.dp)
                    )
                }
            }

            if (telemetry?.reachable == true) {
                Spacer(modifier = Modifier.height(14.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // CPU Bar
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("CPU", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                            Text(
                                "${telemetry.systemResource.cpuLoad}%",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = AfroTextInk
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (telemetry.systemResource.cpuLoad / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = if (telemetry.systemResource.cpuLoad > 80) AfroError else AfroGreenPrimary,
                            trackColor = AfroGreenContainer
                        )
                    }

                    // RAM Bar
                    Column(modifier = Modifier.weight(1f)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text("RAM", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                            Text(
                                "${telemetry.systemResource.memoryUsedPercent}%",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Bold,
                                color = AfroTextInk
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (telemetry.systemResource.memoryUsedPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = AfroGoldSecondary,
                            trackColor = AfroGoldContainer
                        )
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Uptime : ${telemetry.systemResource.uptime} · Libre : ${telemetry.systemResource.freeMemory}",
                        style = MaterialTheme.typography.labelSmall,
                        color = AfroTextMuted
                    )
                    TextButton(onClick = onOpenAfroBox) {
                        Text("Gérer →", fontWeight = FontWeight.Bold)
                    }
                }
            } else {
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = when {
                        site == null || site.ip.isBlank() ->
                            "Aucune adresse IP routeur figée : touchez « Configurer IP / API » pour saisir librement l'IP de votre MikroTik ou utilisez la découverte MNDP."
                        telemetry?.errorMessage != null -> telemetry.errorMessage
                        else -> "Activez le service API (port ${site.port}) sur ${site.ip} ou vérifiez la connexion Wi-Fi."
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    color = AfroTextMuted
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedButton(
                        onClick = onConfigureRouter,
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Configurer IP / API", fontSize = 13.sp)
                    }
                    Button(
                        onClick = onRefresh,
                        enabled = !isRefreshing,
                        shape = RoundedCornerShape(10.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Tester la connexion", fontSize = 13.sp)
                    }
                }
            }
        }
    }
}
