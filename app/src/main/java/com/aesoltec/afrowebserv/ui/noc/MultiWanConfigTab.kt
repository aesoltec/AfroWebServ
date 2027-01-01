package com.aesoltec.afrowebserv.ui.noc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Shield
import androidx.compose.material.icons.filled.SwapCalls
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.routeros.MultiWanPlan
import com.aesoltec.afrowebserv.data.routeros.MultiWanStrategy
import com.aesoltec.afrowebserv.data.routeros.PccClassifier
import com.aesoltec.afrowebserv.data.routeros.WanMemberConfig
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MultiWanConfigTab(
    plan: MultiWanPlan,
    detectedPorts: List<String>,
    unreadAlertsCount: Int,
    onPlanChange: (MultiWanPlan) -> Unit,
    onAddPbr: () -> Unit,
    onOpenProbeConfig: () -> Unit,
    onOpenAlertRules: () -> Unit,
    onGoToSimulation: () -> Unit
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                OutlinedButton(
                    onClick = onOpenProbeConfig,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_open_probe_config")
                ) {
                    Icon(Icons.Default.Radar, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Sondes ICMP/DNS", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
                OutlinedButton(
                    onClick = onOpenAlertRules,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag("btn_open_alert_rules")
                ) {
                    Icon(
                        imageVector = if (unreadAlertsCount > 0) Icons.Default.NotificationsActive else Icons.Default.Notifications,
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                        tint = if (unreadAlertsCount > 0) AfroError else AfroGreenPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(
                        text = if (unreadAlertsCount > 0) "Alertes ($unreadAlertsCount)" else "Règles d'Alerte",
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold
                    )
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
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.SwapCalls, contentDescription = null, tint = AfroGreenPrimary)
                        Column {
                            Text("Modèles Rapides Multi-FAI", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
                            Text("Configure instantanément vos ports 1, 2 ou 3 en combiné ou backup", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                        }
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        PresetChip("2 FAI Combinés (P1+P2)") {
                            onPlanChange(
                                plan.copy(
                                    strategy = MultiWanStrategy.PCC_WEIGHTED,
                                    wans = plan.wans.mapIndexed { idx, w ->
                                        when (idx) {
                                            0 -> w.copy(enabled = true, isBackupOnly = false, interfaceName = w.interfaceName.ifBlank { "ether1" })
                                            1 -> w.copy(enabled = true, isBackupOnly = false, interfaceName = w.interfaceName.ifBlank { "ether2" })
                                            else -> w.copy(enabled = false)
                                        }
                                    }
                                )
                            )
                        }
                        PresetChip("P1 Principal + P2 Backup") {
                            onPlanChange(
                                plan.copy(
                                    strategy = MultiWanStrategy.FAILOVER_ONLY,
                                    wans = plan.wans.mapIndexed { idx, w ->
                                        when (idx) {
                                            0 -> w.copy(enabled = true, isBackupOnly = false, interfaceName = "ether1")
                                            1 -> w.copy(enabled = true, isBackupOnly = true, interfaceName = "ether2")
                                            else -> w.copy(enabled = false)
                                        }
                                    }
                                )
                            )
                        }
                        PresetChip("P1+P2 Combinés + P3 Secours") {
                            onPlanChange(
                                plan.copy(
                                    strategy = MultiWanStrategy.HYBRID_COMBINE_BACKUP,
                                    wans = plan.wans.mapIndexed { idx, w ->
                                        when (idx) {
                                            0 -> w.copy(enabled = true, isBackupOnly = false, interfaceName = "ether1")
                                            1 -> w.copy(enabled = true, isBackupOnly = false, interfaceName = "ether2")
                                            else -> w.copy(enabled = true, isBackupOnly = true, interfaceName = "ether3")
                                        }
                                    }
                                )
                            )
                        }
                        PresetChip("3 FAI Combinés (P1+P2+P3)") {
                            onPlanChange(
                                plan.copy(
                                    strategy = MultiWanStrategy.PCC_WEIGHTED,
                                    wans = plan.wans.mapIndexed { idx, w ->
                                        w.copy(
                                            enabled = true,
                                            isBackupOnly = false,
                                            interfaceName = when (idx) { 0 -> "ether1"; 1 -> "ether2"; else -> "ether3" }
                                        )
                                    }
                                )
                            )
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
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Stratégie de Répartition & Failover", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
                    MultiWanStrategy.entries.forEach { strat ->
                        val selected = plan.strategy == strat
                        Surface(
                            color = if (selected) AfroGreenContainer else AfroBackground,
                            border = BorderStroke(1.dp, if (selected) AfroGreenPrimary else AfroOutline),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onPlanChange(plan.copy(strategy = strat)) }
                                .testTag("strategy_${strat.name}")
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(
                                    strat.title,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = if (selected) AfroGreenPrimary else AfroTextInk
                                )
                                Text(strat.subtitle, fontSize = 11.sp, color = AfroTextMuted)
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    "Interfaces FAI (${plan.wans.count { it.enabled }} actives)",
                    style = MaterialTheme.typography.titleMedium,
                    color = AfroTextInk
                )
                if (plan.wans.size < 4) {
                    TextButton(
                        onClick = {
                            val nextIdx = plan.wans.size + 1
                            val newWan = WanMemberConfig(
                                id = "wan$nextIdx",
                                name = "WAN$nextIdx",
                                interfaceName = "ether$nextIdx",
                                checkHost = "208.67.222.222",
                                enabled = true
                            )
                            onPlanChange(plan.copy(wans = plan.wans + newWan))
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Ajouter WAN 4")
                    }
                }
            }
        }

        items(plan.wans.size) { index ->
            val wan = plan.wans[index]
            WanMemberEditorCard(
                wan = wan,
                availablePorts = detectedPorts,
                onChange = { updated ->
                    val nextList = plan.wans.toMutableList().apply { set(index, updated) }
                    onPlanChange(plan.copy(wans = nextList))
                }
            )
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Icon(Icons.Default.Shield, contentDescription = null, tint = AfroGreenPrimary)
                        Text("Optimisations Pro & Exceptions PBR", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Version RouterOS cible", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
                            Text(if (plan.isRosV7) "RouterOS v7 (/routing/table fib)" else "RouterOS v6 (routing-mark)", fontSize = 11.sp, color = AfroTextMuted)
                        }
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            FilterChip(selected = plan.isRosV7, onClick = { onPlanChange(plan.copy(isRosV7 = true)) }, label = { Text("v7") })
                            FilterChip(selected = !plan.isRosV7, onClick = { onPlanChange(plan.copy(isRosV7 = false)) }, label = { Text("v6") })
                        }
                    }

                    if (plan.strategy == MultiWanStrategy.PCC_WEIGHTED || plan.strategy == MultiWanStrategy.HYBRID_COMBINE_BACKUP) {
                        Text("Classifieur PCC :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            PccClassifier.entries.forEach { cls ->
                                FilterChip(
                                    selected = plan.pccClassifier == cls,
                                    onClick = { onPlanChange(plan.copy(pccClassifier = cls)) },
                                    label = { Text(cls.label, fontSize = 11.sp) }
                                )
                            }
                        }
                    }

                    OptionToggleRow(
                        title = "Bascule récursive (scope 10/11)",
                        subtitle = "Ping réel vers 1.1.1.1 / 8.8.8.8 : détecte les pannes même si le modem reste allumé",
                        checked = plan.recursiveFailover,
                        onCheckedChange = { onPlanChange(plan.copy(recursiveFailover = it)) }
                    )
                    OptionToggleRow(
                        title = "Persistance HTTPS / Banques (:443)",
                        subtitle = "Évite les déconnexions bancaires, Mobile Money et sessions web sécurisées",
                        checked = plan.stickyHttps443,
                        onCheckedChange = { onPlanChange(plan.copy(stickyHttps443 = it)) }
                    )
                    OptionToggleRow(
                        title = "Compatibilité FastTrack",
                        subtitle = "Restreint FastTrack à connection-mark=no-mark pour ne pas casser le PCC",
                        checked = plan.protectFastTrack,
                        onCheckedChange = { onPlanChange(plan.copy(protectFastTrack = it)) }
                    )
                    OptionToggleRow(
                        title = "Watchdog Netwatch & Logs",
                        subtitle = "Inscrit les coupures et retours FAI dans /log print",
                        checked = plan.enableNetwatchScripts,
                        onCheckedChange = { onPlanChange(plan.copy(enableNetwatchScripts = it)) }
                    )

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Routage ciblé PBR (${plan.pbrExceptions.size})", fontWeight = FontWeight.Bold, fontSize = 13.sp)
                        OutlinedButton(onClick = onAddPbr, modifier = Modifier.heightIn(min = 48.dp)) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Exception")
                        }
                    }

                    plan.pbrExceptions.forEach { rule ->
                        Surface(
                            color = AfroBackground,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text("${rule.label} -> ${rule.targetWanName}", fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AfroGreenPrimary)
                                    Text(
                                        buildString {
                                            append("Src: ${rule.srcAddressOrCidr}")
                                            if (rule.protocol.isNotBlank()) append(" · ${rule.protocol}:${rule.dstPort}")
                                        },
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = AfroTextMuted
                                    )
                                }
                                IconButton(onClick = {
                                    onPlanChange(plan.copy(pbrExceptions = plan.pbrExceptions.filterNot { it.id == rule.id }))
                                }) {
                                    Icon(Icons.Default.Delete, contentDescription = "Supprimer exception", tint = AfroError)
                                }
                            }
                        }
                    }
                }
            }
        }

        item {
            Button(
                onClick = onGoToSimulation,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                shape = RoundedCornerShape(14.dp),
                modifier = Modifier.fillMaxWidth().heightIn(min = 50.dp).testTag("btn_multiwan_to_sim")
            ) {
                Icon(Icons.Default.PlayArrow, contentDescription = null)
                Spacer(modifier = Modifier.width(8.dp))
                Text("Simuler Failover & Déployer .rsc", fontWeight = FontWeight.Bold)
            }
        }
    }
}

@Composable
private fun PresetChip(label: String, onClick: () -> Unit) {
    OutlinedButton(
        onClick = onClick,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.heightIn(min = 48.dp)
    ) {
        Icon(Icons.AutoMirrored.Filled.AltRoute, contentDescription = null, modifier = Modifier.size(16.dp))
        Spacer(modifier = Modifier.width(6.dp))
        Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun OptionToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onCheckedChange(!checked) }
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = AfroTextInk)
            Text(subtitle, fontSize = 11.sp, color = AfroTextMuted)
        }
        Spacer(modifier = Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AfroGreenPrimary)
        )
    }
}
