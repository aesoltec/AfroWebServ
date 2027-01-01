package com.aesoltec.afrowebserv.ui.noc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SettingsEthernet
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.routeros.WanAcquisitionType
import com.aesoltec.afrowebserv.data.routeros.WanMemberConfig
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WanMemberEditorCard(
    wan: WanMemberConfig,
    availablePorts: List<String>,
    onChange: (WanMemberConfig) -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (wan.enabled) Color.White else Color(0xFFF7F8F7)),
        border = BorderStroke(1.dp, if (wan.enabled) AfroGreenPrimary.copy(alpha = 0.4f) else AfroOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Icons.Default.SettingsEthernet, contentDescription = null, tint = if (wan.enabled) AfroGreenPrimary else AfroTextMuted)
                    Column {
                        Text(
                            "${wan.name} · ${wan.interfaceName}",
                            fontWeight = FontWeight.Bold,
                            fontSize = 15.sp,
                            color = if (wan.enabled) AfroTextInk else AfroTextMuted
                        )
                        Text(
                            if (wan.isBackupOnly) "Rôle : Backup / Secours" else "Rôle : Actif · Poids ${wan.weight}x (${wan.estimatedMbps} Mbps)",
                            fontSize = 11.sp,
                            color = if (wan.isBackupOnly) AfroWarningText else AfroGreenPrimary
                        )
                    }
                }
                Switch(
                    checked = wan.enabled,
                    onCheckedChange = { onChange(wan.copy(enabled = it)) },
                    colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AfroGreenPrimary)
                )
            }

            if (wan.enabled) {
                Text("Port / Interface physique :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                Row(
                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    availablePorts.forEach { portName ->
                        FilterChip(
                            selected = wan.interfaceName == portName,
                            onClick = { onChange(wan.copy(interfaceName = portName)) },
                            label = { Text(portName, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = wan.interfaceName,
                        onValueChange = { onChange(wan.copy(interfaceName = it)) },
                        label = { Text("Nom interface", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = wan.checkHost,
                        onValueChange = { onChange(wan.copy(checkHost = it)) },
                        label = { Text("IP Sonde Ping", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                        modifier = Modifier.weight(1f)
                    )
                }

                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    WanAcquisitionType.entries.forEach { type ->
                        FilterChip(
                            selected = wan.linkType == type,
                            onClick = { onChange(wan.copy(linkType = type)) },
                            label = { Text(type.name) }
                        )
                    }
                    FilterChip(
                        selected = wan.isBackupOnly,
                        onClick = { onChange(wan.copy(isBackupOnly = !wan.isBackupOnly)) },
                        label = { Text(if (wan.isBackupOnly) "Mode : Backup Pur ✓" else "Passer en Backup") },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroWarningBg,
                            selectedLabelColor = AfroWarningText
                        )
                    )
                }

                when (wan.linkType) {
                    WanAcquisitionType.DHCP -> {
                        OutlinedTextField(
                            value = wan.gatewayIp,
                            onValueChange = { onChange(wan.copy(gatewayIp = it)) },
                            label = { Text("Passerelle FAI (optionnel : auto via script DHCP)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                            modifier = Modifier.fillMaxWidth()
                        )
                    }
                    WanAcquisitionType.STATIC -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = wan.staticIpCidr,
                                onValueChange = { onChange(wan.copy(staticIpCidr = it)) },
                                label = { Text("IP / CIDR (ex: 192.168.10.2/24)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                singleLine = true,
                                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = wan.gatewayIp,
                                onValueChange = { onChange(wan.copy(gatewayIp = it)) },
                                label = { Text("Passerelle", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                singleLine = true,
                                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                    WanAcquisitionType.PPPOE -> {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = wan.pppoeUser,
                                onValueChange = { onChange(wan.copy(pppoeUser = it)) },
                                label = { Text("Identifiant PPPoE", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = wan.pppoePass,
                                onValueChange = { onChange(wan.copy(pppoePass = it)) },
                                label = { Text("Mot de passe", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                singleLine = true,
                                modifier = Modifier.weight(1f)
                            )
                        }
                    }
                }

                if (!wan.isBackupOnly) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Poids PCC : ${wan.weight}x", fontWeight = FontWeight.SemiBold, fontSize = 12.sp)
                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                (1..4).forEach { w ->
                                    FilterChip(
                                        selected = wan.weight == w,
                                        onClick = { onChange(wan.copy(weight = w)) },
                                        label = { Text("${w}x") }
                                    )
                                }
                            }
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        OutlinedTextField(
                            value = wan.estimatedMbps.toString(),
                            onValueChange = { txt ->
                                onChange(wan.copy(estimatedMbps = txt.toIntOrNull()?.coerceIn(1, 10000) ?: 10))
                            },
                            label = { Text("Débit FAI (Mbps)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.width(120.dp)
                        )
                    }
                }
            }
        }
    }
}
