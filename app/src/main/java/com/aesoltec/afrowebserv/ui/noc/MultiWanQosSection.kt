package com.aesoltec.afrowebserv.ui.noc

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Tune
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.MultiWanEngine
import com.aesoltec.afrowebserv.data.routeros.MultiWanPlan
import com.aesoltec.afrowebserv.data.routeros.MultiWanQosPlan
import com.aesoltec.afrowebserv.data.routeros.MultiWanStepLog
import com.aesoltec.afrowebserv.data.routeros.WanBandwidthCap
import com.aesoltec.afrowebserv.data.routeros.WanQueueDiscipline
import com.aesoltec.afrowebserv.data.routeros.WanQueueTypeAlgo
import com.aesoltec.afrowebserv.data.routeros.WanTrafficClassRule
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun MultiWanQosTab(
    site: MikhmonSite,
    plan: MultiWanPlan,
    qosPlan: MultiWanQosPlan,
    onQosPlanChange: (MultiWanQosPlan) -> Unit,
    onPickRouter: () -> Unit,
    onExportScript: (String, String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var showAddClassDialog by remember { mutableStateOf(false) }
    var isDeployingQos by remember { mutableStateOf(false) }
    var qosDeployOk by remember { mutableStateOf<Boolean?>(null) }
    val qosLogs = remember { mutableStateListOf<MultiWanStepLog>() }

    val enabledWans = plan.wans.filter { it.enabled }
    val scriptPreview = remember(plan, qosPlan) {
        MultiWanEngine.generateQosShapingScript(plan, qosPlan)
    }

    LazyColumn(
        modifier = Modifier
            .fillMaxSize()
            .testTag("multiwan_qos_tab"),
        contentPadding = PaddingValues(14.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // 1. QoS Discipline & Queue Algorithm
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
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Tune, contentDescription = null, tint = AfroGreenPrimary)
                            Column {
                                Text("QoS & Shaping Dual-WAN", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
                                Text("Contrôle anti-saturation & priorités multi-FAI", fontSize = 11.sp, color = AfroTextMuted)
                            }
                        }
                        Switch(
                            checked = qosPlan.enabled,
                            onCheckedChange = { onQosPlanChange(qosPlan.copy(enabled = it)) },
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AfroGreenPrimary)
                        )
                    }

                    if (qosPlan.enabled) {
                        Text("Architecture de File :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                        FlowRow(
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalArrangement = Arrangement.spacedBy(6.dp)
                        ) {
                            WanQueueDiscipline.entries.forEach { d ->
                                FilterChip(
                                    selected = qosPlan.discipline == d,
                                    onClick = { onQosPlanChange(qosPlan.copy(discipline = d)) },
                                    label = { Text(d.title, fontSize = 11.sp) },
                                    colors = FilterChipDefaults.filterChipColors(
                                        selectedContainerColor = AfroGreenContainer,
                                        selectedLabelColor = AfroGreenPrimary
                                    )
                                )
                            }
                        }
                        Text(qosPlan.discipline.subtitle, fontSize = 11.sp, color = AfroTextMuted)

                        Text("Algorithme d'équité / Anti-Bufferbloat :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            WanQueueTypeAlgo.entries.forEach { algo ->
                                FilterChip(
                                    selected = qosPlan.queueAlgo == algo,
                                    onClick = { onQosPlanChange(qosPlan.copy(queueAlgo = algo)) },
                                    label = { Text(algo.label, fontSize = 11.sp) }
                                )
                            }
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedTextField(
                                value = qosPlan.lanParentInterface,
                                onValueChange = { onQosPlanChange(qosPlan.copy(lanParentInterface = it)) },
                                label = { Text("Interface LAN Parent", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                singleLine = true,
                                textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                                modifier = Modifier.weight(1f)
                            )
                            OutlinedTextField(
                                value = qosPlan.antiBufferbloatPercent.toString(),
                                onValueChange = { txt ->
                                    val v = txt.toIntOrNull()?.coerceIn(70, 100) ?: return@OutlinedTextField
                                    onQosPlanChange(qosPlan.copy(antiBufferbloatPercent = v))
                                },
                                label = { Text("Plafond Utile (%)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                singleLine = true,
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (qosPlan.queueAlgo == WanQueueTypeAlgo.PCQ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = qosPlan.perClientDownMbps.toString(),
                                    onValueChange = { txt ->
                                        val v = txt.toIntOrNull()?.coerceIn(1, 1000) ?: return@OutlinedTextField
                                        onQosPlanChange(qosPlan.copy(perClientDownMbps = v))
                                    },
                                    label = { Text("Limite PCQ ↓/client (M)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                                OutlinedTextField(
                                    value = qosPlan.perClientUpMbps.toString(),
                                    onValueChange = { txt ->
                                        val v = txt.toIntOrNull()?.coerceIn(1, 1000) ?: return@OutlinedTextField
                                        onQosPlanChange(qosPlan.copy(perClientUpMbps = v))
                                    },
                                    label = { Text("Limite PCQ ↑/client (M)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f)
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Mode Burst Dynamique (10s)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = AfroTextInk)
                                Text("Accorde des pointes de débit pour le chargement rapide des pages web", fontSize = 11.sp, color = AfroTextMuted)
                            }
                            Switch(
                                checked = qosPlan.enableBurst,
                                onCheckedChange = { onQosPlanChange(qosPlan.copy(enableBurst = it)) },
                                colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AfroGreenPrimary)
                            )
                        }
                    }
                }
            }
        }

        if (qosPlan.enabled) {
            // 2. Per-WAN Upload/Download Bandwidth Caps
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            Icon(Icons.Default.Speed, contentDescription = null, tint = AfroGreenPrimary)
                            Column {
                                Text("Allouer Bande Passante par Lien WAN", style = MaterialTheme.typography.titleSmall, color = AfroTextInk)
                                Text(
                                    "Plafonds retenus à ${qosPlan.antiBufferbloatPercent}% pour prévenir la latence sous charge",
                                    fontSize = 11.sp,
                                    color = AfroTextMuted
                                )
                            }
                        }

                        enabledWans.forEach { wan ->
                            val existing = qosPlan.wanCaps.firstOrNull { it.wanId == wan.id }
                                ?: WanBandwidthCap(wan.id, wan.name, wan.interfaceName, wan.estimatedMbps, (wan.estimatedMbps / 2).coerceAtLeast(2))

                            Surface(color = AfroBackground, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Text(
                                        text = "${wan.name} (${wan.interfaceName}) · Eff : ${(existing.downloadMbps * qosPlan.antiBufferbloatPercent / 100)}M ↓ / ${(existing.uploadMbps * qosPlan.antiBufferbloatPercent / 100)}M ↑",
                                        fontWeight = FontWeight.Bold,
                                        fontSize = 12.sp,
                                        color = AfroGreenPrimary
                                    )
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        OutlinedTextField(
                                            value = existing.downloadMbps.toString(),
                                            onValueChange = { txt ->
                                                val v = txt.toIntOrNull()?.coerceIn(1, 10000) ?: return@OutlinedTextField
                                                val nextCaps = qosPlan.wanCaps.filterNot { it.wanId == wan.id } + existing.copy(downloadMbps = v)
                                                onQosPlanChange(qosPlan.copy(wanCaps = nextCaps))
                                            },
                                            label = { Text("Download FAI (Mbps)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(1f)
                                        )
                                        OutlinedTextField(
                                            value = existing.uploadMbps.toString(),
                                            onValueChange = { txt ->
                                                val v = txt.toIntOrNull()?.coerceIn(1, 10000) ?: return@OutlinedTextField
                                                val nextCaps = qosPlan.wanCaps.filterNot { it.wanId == wan.id } + existing.copy(uploadMbps = v)
                                                onQosPlanChange(qosPlan.copy(wanCaps = nextCaps))
                                            },
                                            label = { Text("Upload FAI (Mbps)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                            singleLine = true,
                                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Priority Traffic Classes (HTB)
            if (qosPlan.discipline == WanQueueDiscipline.HTB_QUEUE_TREE) {
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Classes de Trafic & Priorités HTB", style = MaterialTheme.typography.titleSmall, color = AfroTextInk)
                                OutlinedButton(
                                    onClick = { showAddClassDialog = true },
                                    modifier = Modifier.heightIn(min = 48.dp).testTag("btn_add_qos_class")
                                ) {
                                    Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Classe", fontSize = 12.sp)
                                }
                            }

                            qosPlan.trafficClasses.forEachIndexed { idx, cls ->
                                Surface(
                                    color = if (cls.enabled) AfroBackground else Color(0xFFF6F8F7),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically,
                                            horizontalArrangement = Arrangement.SpaceBetween
                                        ) {
                                            Column(modifier = Modifier.weight(1f)) {
                                                Text(
                                                    "P${cls.priority} · ${cls.name}",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 13.sp,
                                                    color = AfroTextInk
                                                )
                                                Text(
                                                    text = buildString {
                                                        append("Garanti ${cls.guaranteedPercent}% · Max ${cls.maxBurstPercent}%")
                                                        if (cls.protocol.isNotBlank()) append(" · ${cls.protocol.uppercase(Locale.ROOT)}:${cls.dstPorts}")
                                                    },
                                                    fontFamily = JetBrainsMonoFontFamily,
                                                    fontSize = 10.sp,
                                                    color = AfroTextMuted
                                                )
                                            }
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                if (qosPlan.trafficClasses.size > 1) {
                                                    IconButton(onClick = {
                                                        onQosPlanChange(qosPlan.copy(trafficClasses = qosPlan.trafficClasses.filterNot { it.id == cls.id }))
                                                    }) {
                                                        Icon(Icons.Default.Delete, contentDescription = "Supprimer classe", tint = AfroError, modifier = Modifier.size(18.dp))
                                                    }
                                                }
                                                Switch(
                                                    checked = cls.enabled,
                                                    onCheckedChange = { en ->
                                                        val next = qosPlan.trafficClasses.toMutableList().apply { set(idx, cls.copy(enabled = en)) }
                                                        onQosPlanChange(qosPlan.copy(trafficClasses = next))
                                                    }
                                                )
                                            }
                                        }
                                        if (cls.enabled) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                                OutlinedTextField(
                                                    value = cls.guaranteedPercent.toString(),
                                                    onValueChange = { txt ->
                                                        val v = txt.toIntOrNull()?.coerceIn(5, 100) ?: return@OutlinedTextField
                                                        val next = qosPlan.trafficClasses.toMutableList().apply { set(idx, cls.copy(guaranteedPercent = v)) }
                                                        onQosPlanChange(qosPlan.copy(trafficClasses = next))
                                                    },
                                                    label = { Text("Min %", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = cls.maxBurstPercent.toString(),
                                                    onValueChange = { txt ->
                                                        val v = txt.toIntOrNull()?.coerceIn(5, 100) ?: return@OutlinedTextField
                                                        val next = qosPlan.trafficClasses.toMutableList().apply { set(idx, cls.copy(maxBurstPercent = v)) }
                                                        onQosPlanChange(qosPlan.copy(trafficClasses = next))
                                                    },
                                                    label = { Text("Max %", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    modifier = Modifier.weight(1f)
                                                )
                                                OutlinedTextField(
                                                    value = cls.priority.toString(),
                                                    onValueChange = { txt ->
                                                        val v = txt.toIntOrNull()?.coerceIn(1, 8) ?: return@OutlinedTextField
                                                        val next = qosPlan.trafficClasses.toMutableList().apply { set(idx, cls.copy(priority = v)) }
                                                        onQosPlanChange(qosPlan.copy(trafficClasses = next))
                                                    },
                                                    label = { Text("Prio 1-8", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                                    singleLine = true,
                                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                    modifier = Modifier.weight(1f)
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
        }

        // 4. Deploy QoS API & Export .rsc
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Button(
                        onClick = {
                            if (site.ip.isBlank()) {
                                onPickRouter()
                            } else {
                                isDeployingQos = true
                                qosDeployOk = null
                                qosLogs.clear()
                                scope.launch {
                                    qosDeployOk = MultiWanEngine.deployQosViaApi(site, plan, qosPlan) { step ->
                                        qosLogs.add(step)
                                    }
                                    isDeployingQos = false
                                }
                            }
                        },
                        enabled = !isDeployingQos,
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_deploy_qos_api")
                    ) {
                        if (isDeployingQos) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("Application QoS sur ${site.ip}…")
                        } else {
                            Icon(Icons.Default.PlayArrow, contentDescription = null)
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(
                                if (site.ip.isNotBlank()) "Déployer QoS Multi-WAN sur ${site.name}"
                                else "Choisir un routeur et Déployer QoS",
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedButton(
                            onClick = {
                                clipboard.setText(AnnotatedString(scriptPreview))
                                Toast.makeText(context, "Script QoS (.rsc) copié", Toast.LENGTH_SHORT).show()
                            },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Copier .rsc")
                        }
                        OutlinedButton(
                            onClick = { onExportScript(scriptPreview, "multiwan-qos-shaping.rsc") },
                            modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                        ) {
                            Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Exporter .rsc")
                        }
                    }

                    if (qosLogs.isNotEmpty()) {
                        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                            qosLogs.forEach { log ->
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Icon(
                                        imageVector = if (log.success) Icons.Default.CheckCircle else Icons.Default.Error,
                                        contentDescription = null,
                                        tint = if (log.success) AfroSuccess else AfroError,
                                        modifier = Modifier.size(15.dp)
                                    )
                                    Text("${log.title} : ${log.detail}", fontSize = 11.sp, color = if (log.success) AfroTextInk else AfroError)
                                }
                            }
                        }
                    }
                }
            }
        }

        // 5. Script Preview
        item {
            Surface(color = Color(0xFF141E1A), shape = RoundedCornerShape(16.dp), modifier = Modifier.fillMaxWidth()) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Script QoS / Queue Tree RouterOS (.rsc)", color = Color(0xFF76E0AA), fontWeight = FontWeight.Bold, fontSize = 13.sp)
                    Spacer(modifier = Modifier.height(6.dp))
                    Text(
                        text = scriptPreview,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = Color(0xFFE0ECE7)
                    )
                }
            }
        }
    }

    if (showAddClassDialog) {
        var name by remember { mutableStateOf("Jeux / SSH / VPN") }
        var prioStr by remember { mutableStateOf("2") }
        var minStr by remember { mutableStateOf("20") }
        var maxStr by remember { mutableStateOf("60") }
        var proto by remember { mutableStateOf("udp") }
        var ports by remember { mutableStateOf("1194,51820") }

        AlertDialog(
            onDismissRequest = { showAddClassDialog = false },
            title = { Text("Nouvelle Classe QoS", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text("Nom de la classe", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = prioStr,
                            onValueChange = { prioStr = it },
                            label = { Text("Prio (1-8)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = minStr,
                            onValueChange = { minStr = it },
                            label = { Text("Min %", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = maxStr,
                            onValueChange = { maxStr = it },
                            label = { Text("Max %", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f)
                        )
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        OutlinedTextField(
                            value = proto,
                            onValueChange = { proto = it },
                            label = { Text("Protocole (tcp/udp)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = ports,
                            onValueChange = { ports = it },
                            label = { Text("Ports (ex: 5060,51820)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier.weight(1f)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val slug = UUID.randomUUID().toString().take(6)
                        val added = WanTrafficClassRule(
                            id = "cls_$slug",
                            name = name.trim().ifEmpty { "Classe QoS" },
                            priority = prioStr.toIntOrNull()?.coerceIn(1, 8) ?: 4,
                            guaranteedPercent = minStr.toIntOrNull()?.coerceIn(5, 100) ?: 20,
                            maxBurstPercent = maxStr.toIntOrNull()?.coerceIn(5, 100) ?: 60,
                            protocol = proto.trim(),
                            dstPorts = ports.trim(),
                            packetMark = "afro_pkt_$slug"
                        )
                        onQosPlanChange(qosPlan.copy(trafficClasses = qosPlan.trafficClasses + added))
                        showAddClassDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Ajouter")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddClassDialog = false }, modifier = Modifier.height(48.dp)) {
                    Text("Annuler")
                }
            }
        )
    }
}
