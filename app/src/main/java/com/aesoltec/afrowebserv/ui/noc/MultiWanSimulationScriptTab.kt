package com.aesoltec.afrowebserv.ui.noc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.MultiWanEngine
import com.aesoltec.afrowebserv.data.routeros.MultiWanPlan
import com.aesoltec.afrowebserv.data.routeros.MultiWanStepLog
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import java.util.Locale

@Composable
internal fun MultiWanSimulationScriptTab(
    site: MikhmonSite,
    plan: MultiWanPlan,
    simOnlineState: Map<String, Boolean>,
    wanPalette: List<Color>,
    isDeploying: Boolean,
    deployResultOk: Boolean?,
    deployLogs: List<MultiWanStepLog>,
    onToggleSimWan: (String, Boolean) -> Unit,
    onCopyScript: (String) -> Unit,
    onExportScript: (String) -> Unit,
    onDeployApi: () -> Unit
) {
    val simShares = remember(plan, simOnlineState.toMap()) {
        MultiWanEngine.computeSimulation(plan, simOnlineState)
    }
    val totalAggregatedMbps = simShares.sumOf { it.effectiveMbps.toDouble() }
    val scriptText = remember(plan) { MultiWanEngine.generateRscScript(plan) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column {
                            Text("Simulateur Coupure FAI & Charge", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
                            Text("Coupez un lien ci-dessous pour vérifier le failover", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                        }
                        Surface(color = AfroGreenContainer, shape = RoundedCornerShape(10.dp)) {
                            Text(
                                text = "${String.format(Locale.ROOT, "%.0f", totalAggregatedMbps)} Mbps dispo",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = AfroGreenPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                            )
                        }
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(14.dp)
                            .clip(RoundedCornerShape(7.dp))
                            .background(AfroOutline)
                    ) {
                        simShares.forEachIndexed { idx, share ->
                            if (share.sharePercent > 0f) {
                                Box(
                                    modifier = Modifier
                                        .weight(share.sharePercent)
                                        .fillMaxSize()
                                        .background(wanPalette[idx % wanPalette.size])
                                )
                            }
                        }
                    }

                    simShares.forEachIndexed { idx, share ->
                        val color = wanPalette[idx % wanPalette.size]
                        Surface(
                            color = if (share.online) AfroBackground else AfroErrorContainer.copy(alpha = 0.5f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(modifier = Modifier.size(10.dp).clip(CircleShape).background(if (share.online) color else AfroError))
                                Spacer(modifier = Modifier.width(10.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "${share.wan.name} (${share.wan.interfaceName}) · ${String.format(Locale.ROOT, "%.0f", share.sharePercent)}%",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 13.sp,
                                        color = AfroTextInk
                                    )
                                    Text(share.roleLabel, fontSize = 11.sp, color = if (share.online) AfroTextMuted else AfroError)
                                }
                                Switch(
                                    checked = share.online,
                                    onCheckedChange = { onToggleSimWan(share.wan.id, it) },
                                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AfroSuccess)
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = onDeployApi,
                        enabled = !isDeploying,
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("btn_multiwan_deploy")
                    ) {
                        if (isDeploying) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Déploiement sur ${site.ip}…")
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (site.ip.isNotBlank()) "Déployer sur ${site.name} (${site.ip})"
                                else "Choisir un routeur et Déployer",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = { onCopyScript(scriptText) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Copier .rsc")
                        }
                        OutlinedButton(
                            onClick = { onExportScript(scriptText) },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Exporter .rsc")
                        }
                    }

                    if (deployLogs.isNotEmpty()) {
                        Text(
                            text = when (deployResultOk) {
                                true -> "Journal API : Configuration Multi-WAN appliquée ✓"
                                false -> "Journal API : Terminé avec avertissement(s)"
                                null -> "Application en cours…"
                            },
                            fontWeight = FontWeight.Bold,
                            fontSize = 13.sp,
                            color = if (deployResultOk == false) AfroError else AfroGreenPrimary
                        )
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            deployLogs.forEach { log ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(
                                        imageVector = if (log.success) Icons.Default.CheckCircle else Icons.Default.Error,
                                        contentDescription = null,
                                        tint = if (log.success) AfroSuccess else AfroError,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text(
                                        "${log.title} : ${log.detail}",
                                        fontSize = 11.sp,
                                        color = if (log.success) AfroTextInk else AfroError
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Surface(
                color = Color(0xFF141E1A),
                shape = RoundedCornerShape(16.dp),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text(
                        "Aperçu Script RouterOS (.rsc)",
                        color = Color(0xFF76E0AA),
                        fontWeight = FontWeight.Bold,
                        fontSize = 13.sp
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = scriptText,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = Color(0xFFE0ECE7)
                    )
                }
            }
        }
    }
}
