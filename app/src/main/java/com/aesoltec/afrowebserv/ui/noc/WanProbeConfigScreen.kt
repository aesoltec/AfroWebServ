package com.aesoltec.afrowebserv.ui.noc

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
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
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.NetworkCheck
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Save
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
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
import com.aesoltec.afrowebserv.data.routeros.MultiWanMonitorEngine
import com.aesoltec.afrowebserv.data.routeros.WanAlertStore
import com.aesoltec.afrowebserv.data.routeros.WanLinkHealthState
import com.aesoltec.afrowebserv.data.routeros.WanProbeHealthResult
import com.aesoltec.afrowebserv.data.routeros.WanProbeMode
import com.aesoltec.afrowebserv.data.routeros.WanProbeProfile
import com.aesoltec.afrowebserv.data.routeros.WanProbeStore
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WanProbeConfigScreen(
    site: MikhmonSite,
    onNavigateBack: () -> Unit,
    onExportScript: (String, String) -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val scope = rememberCoroutineScope()

    var profiles by remember { mutableStateOf(WanProbeStore.getProfiles(context)) }
    val probeResults = remember { mutableStateMapOf<String, WanProbeHealthResult>() }
    val runningProbeIds = remember { mutableStateMapOf<String, Boolean>() }
    var isTestingAll by remember { mutableStateOf(false) }
    var isDeploying by remember { mutableStateOf(false) }
    var deployFeedback by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    var showScriptDialog by remember { mutableStateOf(false) }
    var showAddProbeDialog by remember { mutableStateOf(false) }

    fun saveAll(updated: List<WanProbeProfile>, toast: Boolean = false) {
        profiles = updated
        WanProbeStore.saveProfiles(context, updated)
        if (toast) {
            Toast.makeText(context, "Configuration des sondes enregistrée", Toast.LENGTH_SHORT).show()
        }
    }

    fun runSingleProbe(profile: WanProbeProfile) {
        scope.launch {
            runningProbeIds[profile.id] = true
            val result = MultiWanMonitorEngine.runProbeCheck(site, profile)
            probeResults[profile.id] = result
            runningProbeIds[profile.id] = false
        }
    }

    fun runAllEnabledProbes() {
        scope.launch {
            isTestingAll = true
            val enabled = profiles.filter { it.enabled }
            enabled.forEach { p -> runningProbeIds[p.id] = true }
            enabled.forEach { p ->
                val result = MultiWanMonitorEngine.runProbeCheck(site, p)
                probeResults[p.id] = result
                runningProbeIds[p.id] = false
            }
            isTestingAll = false
        }
    }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Sondes ICMP & DNS Pré-Panne",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (site.ip.isNotBlank()) "${site.name} (${site.ip})" else "Mode sonde locale Android + Script .rsc",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_probe_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { showAddProbeDialog = true },
                        modifier = Modifier.testTag("btn_probe_add")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Ajouter une sonde WAN", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            saveAll(WanProbeStore.defaultProfiles(), toast = false)
                            Toast.makeText(context, "Profils sondes réinitialisés", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("btn_probe_reset")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = "Réinitialiser les sondes", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("wan_probe_config_screen")
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // Top Command & Deployment Card
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            Icon(Icons.Default.NetworkCheck, contentDescription = null, tint = AfroGreenPrimary)
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    "Détection précoce avant coupure FAI",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = AfroTextInk
                                )
                                Text(
                                    "Combine ping ICMP et résolution DNS port 53 pour anticiper latence critique ou perte de paquets.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = AfroTextMuted
                                )
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = { runAllEnabledProbes() },
                                enabled = !isTestingAll,
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_probe_test_all")
                            ) {
                                if (isTestingAll) {
                                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Test…")
                                } else {
                                    Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Tester Tout", fontWeight = FontWeight.Bold)
                                }
                            }

                            OutlinedButton(
                                onClick = { saveAll(profiles, toast = true) },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_probe_save")
                            ) {
                                Icon(Icons.Default.Save, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Enregistrer")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    if (site.ip.isBlank()) {
                                        Toast.makeText(context, "Aucun routeur MikroTik configuré — exportez le .rsc", Toast.LENGTH_SHORT).show()
                                        showScriptDialog = true
                                    } else {
                                        isDeploying = true
                                        deployFeedback = null
                                        scope.launch {
                                            saveAll(profiles, toast = false)
                                            deployFeedback = MultiWanMonitorEngine.deployProbesViaApi(site, profiles)
                                            isDeploying = false
                                        }
                                    }
                                },
                                enabled = !isDeploying,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_probe_deploy_api")
                            ) {
                                if (isDeploying) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Envoi…")
                                } else {
                                    Icon(Icons.Default.Dns, contentDescription = null, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(4.dp))
                                    Text("Déployer API", fontSize = 12.sp)
                                }
                            }

                            OutlinedButton(
                                onClick = { showScriptDialog = true },
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_probe_view_rsc")
                            ) {
                                Icon(Icons.Default.Code, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(4.dp))
                                Text("Script .rsc", fontSize = 12.sp)
                            }
                        }

                        deployFeedback?.let { (ok, msg) ->
                            Surface(
                                color = if (ok) AfroSuccessContainer else AfroErrorContainer,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(
                                        imageVector = if (ok) Icons.Default.CheckCircle else Icons.Default.Error,
                                        contentDescription = null,
                                        tint = if (ok) AfroSuccess else AfroError,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Text(msg, fontSize = 12.sp, color = if (ok) AfroSuccess else AfroError)
                                }
                            }
                        }
                    }
                }
            }

            items(profiles.size, key = { profiles[it].id }) { index ->
                val profile = profiles[index]
                WanProbeProfileCard(
                    profile = profile,
                    result = probeResults[profile.id],
                    isRunning = runningProbeIds[profile.id] == true,
                    canDelete = profiles.size > 1,
                    onChange = { updated ->
                        val next = profiles.toMutableList().apply { set(index, updated) }
                        saveAll(next, toast = false)
                    },
                    onRunProbe = { runSingleProbe(profile) },
                    onDelete = {
                        val next = profiles.filterNot { it.id == profile.id }
                        saveAll(next, toast = true)
                    }
                )
            }
        }
    }

    if (showScriptDialog) {
        val rules = remember { WanAlertStore.getRules(context) }
        val script = remember(profiles, rules) {
            MultiWanMonitorEngine.generateProbeWatchdogScript(profiles, rules)
        }
        AlertDialog(
            onDismissRequest = { showScriptDialog = false },
            title = { Text("Script Sondes Netwatch & DNS (.rsc)", style = MaterialTheme.typography.titleMedium) },
            text = {
                Surface(
                    color = Color(0xFF141E1A),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = script,
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 10.sp,
                        lineHeight = 14.sp,
                        color = Color(0xFFE0ECE7),
                        modifier = Modifier.padding(10.dp)
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        onExportScript(script, "afro-sondes-multiwan.rsc")
                        showScriptDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Exporter .rsc")
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    TextButton(
                        onClick = {
                            clipboard.setText(AnnotatedString(script))
                            Toast.makeText(context, "Script copié", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.height(48.dp)
                    ) {
                        Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text("Copier")
                    }
                    TextButton(onClick = { showScriptDialog = false }, modifier = Modifier.height(48.dp)) {
                        Text("Fermer")
                    }
                }
            }
        )
    }

    if (showAddProbeDialog) {
        val nextNum = profiles.size + 1
        var wanName by remember { mutableStateOf("WAN$nextNum") }
        var ifaceName by remember { mutableStateOf("ether$nextNum") }
        var icmpHost by remember { mutableStateOf("208.67.222.222") }
        var dnsServer by remember { mutableStateOf("208.67.222.222") }

        AlertDialog(
            onDismissRequest = { showAddProbeDialog = false },
            title = { Text("Nouvelle Sonde WAN", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = wanName,
                        onValueChange = { wanName = it },
                        label = { Text("Nom du lien (ex: WAN4 / LTE)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = ifaceName,
                        onValueChange = { ifaceName = it },
                        label = { Text("Interface MikroTik (ex: lte1, ether4)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = icmpHost,
                        onValueChange = { icmpHost = it },
                        label = { Text("IP Cible ICMP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = dnsServer,
                        onValueChange = { dnsServer = it },
                        label = { Text("Serveur DNS de sonde", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val added = WanProbeProfile(
                            id = UUID.randomUUID().toString(),
                            wanName = wanName.trim().ifEmpty { "WAN$nextNum" },
                            interfaceName = ifaceName.trim().ifEmpty { "ether$nextNum" },
                            icmpTargetHost = icmpHost.trim().ifEmpty { "1.1.1.1" },
                            dnsServerIp = dnsServer.trim().ifEmpty { "1.1.1.1" }
                        )
                        saveAll(profiles + added, toast = true)
                        showAddProbeDialog = false
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Ajouter")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddProbeDialog = false }, modifier = Modifier.height(48.dp)) {
                    Text("Annuler")
                }
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WanProbeProfileCard(
    profile: WanProbeProfile,
    result: WanProbeHealthResult?,
    isRunning: Boolean,
    canDelete: Boolean,
    onChange: (WanProbeProfile) -> Unit,
    onRunProbe: () -> Unit,
    onDelete: () -> Unit
) {
    val quickInterfaces = listOf("ether1", "ether2", "ether3", "ether4", "sfp1", "lte1", "pppoe-out1")
    val quickTargets = listOf("1.1.1.1", "8.8.8.8", "9.9.9.9", "208.67.222.222")

    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (profile.enabled) Color.White else Color(0xFFF6F8F7)),
        border = BorderStroke(
            width = 1.dp,
            color = when (result?.state) {
                WanLinkHealthState.DOWN -> AfroError.copy(alpha = 0.6f)
                WanLinkHealthState.DEGRADED -> AfroWarningText.copy(alpha = 0.6f)
                WanLinkHealthState.HEALTHY -> AfroSuccess.copy(alpha = 0.5f)
                null -> if (profile.enabled) AfroGreenPrimary.copy(alpha = 0.35f) else AfroOutline
            }
        ),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("probe_card_${profile.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "${profile.wanName} · ${profile.interfaceName}",
                        fontWeight = FontWeight.Bold,
                        fontSize = 16.sp,
                        color = AfroTextInk
                    )
                    Text(
                        text = "Intervalle ${profile.intervalSec}s · Seuil dégradation ${profile.degradedLatencyMs}ms / ${profile.degradedLossPercent}%",
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 11.sp,
                        color = AfroTextMuted
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (canDelete) {
                        IconButton(onClick = onDelete, modifier = Modifier.testTag("btn_delete_probe_${profile.id}")) {
                            Icon(Icons.Default.Delete, contentDescription = "Supprimer sonde", tint = AfroError, modifier = Modifier.size(20.dp))
                        }
                    }
                    Switch(
                        checked = profile.enabled,
                        onCheckedChange = { onChange(profile.copy(enabled = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AfroGreenPrimary)
                    )
                }
            }

            if (result != null) {
                val (bg, fg, icon) = when (result.state) {
                    WanLinkHealthState.HEALTHY -> Triple(AfroSuccessContainer, AfroSuccess, Icons.Default.CheckCircle)
                    WanLinkHealthState.DEGRADED -> Triple(AfroWarningBg, AfroWarningText, Icons.Default.Warning)
                    WanLinkHealthState.DOWN -> Triple(AfroErrorContainer, AfroError, Icons.Default.Error)
                }
                Surface(color = bg, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.padding(10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(icon, contentDescription = null, tint = fg, modifier = Modifier.size(18.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "${result.state.label} · ${result.timestampLabel}",
                                fontWeight = FontWeight.Bold,
                                fontSize = 12.sp,
                                color = fg
                            )
                            Text(
                                text = result.summary,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = AfroTextInk
                            )
                        }
                    }
                }
            }

            if (profile.enabled) {
                Text("Mode de sonde :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    WanProbeMode.entries.forEach { mode ->
                        FilterChip(
                            selected = profile.probeMode == mode,
                            onClick = { onChange(profile.copy(probeMode = mode)) },
                            label = { Text(mode.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AfroGreenContainer,
                                selectedLabelColor = AfroGreenPrimary
                            )
                        )
                    }
                }

                Text("Interface WAN :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    quickInterfaces.forEach { iface ->
                        FilterChip(
                            selected = profile.interfaceName == iface,
                            onClick = { onChange(profile.copy(interfaceName = iface)) },
                            label = { Text(iface, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = profile.interfaceName,
                        onValueChange = { onChange(profile.copy(interfaceName = it)) },
                        label = { Text("Interface", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = profile.gatewayIp,
                        onValueChange = { onChange(profile.copy(gatewayIp = it)) },
                        label = { Text("Passerelle (opt.)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                        modifier = Modifier.weight(1f)
                    )
                }

                if (profile.probeMode != WanProbeMode.DNS_ONLY) {
                    Text("Cible Ping ICMP :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        quickTargets.forEach { ip ->
                            FilterChip(
                                selected = profile.icmpTargetHost == ip,
                                onClick = { onChange(profile.copy(icmpTargetHost = ip)) },
                                label = { Text(ip, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = profile.icmpTargetHost,
                        onValueChange = { onChange(profile.copy(icmpTargetHost = it)) },
                        label = { Text("IP ou Hôte de sonde ICMP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }

                if (profile.probeMode != WanProbeMode.ICMP_ONLY) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(
                            value = profile.dnsServerIp,
                            onValueChange = { onChange(profile.copy(dnsServerIp = it)) },
                            label = { Text("Serveur DNS (:53)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                            modifier = Modifier.weight(1f)
                        )
                        OutlinedTextField(
                            value = profile.dnsQueryDomain,
                            onValueChange = { onChange(profile.copy(dnsQueryDomain = it)) },
                            label = { Text("Domaine test DNS", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                            modifier = Modifier.weight(1f)
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = profile.intervalSec.toString(),
                        onValueChange = { txt ->
                            val v = txt.toIntOrNull()?.coerceIn(3, 120) ?: return@OutlinedTextField
                            onChange(profile.copy(intervalSec = v))
                        },
                        label = { Text("Intervalle (s)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = profile.timeoutMs.toString(),
                        onValueChange = { txt ->
                            val v = txt.toIntOrNull()?.coerceIn(200, 5000) ?: return@OutlinedTextField
                            onChange(profile.copy(timeoutMs = v))
                        },
                        label = { Text("Timeout (ms)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = profile.degradedLatencyMs.toString(),
                        onValueChange = { txt ->
                            val v = txt.toIntOrNull()?.coerceIn(20, 2000) ?: return@OutlinedTextField
                            onChange(profile.copy(degradedLatencyMs = v))
                        },
                        label = { Text("Seuil Latence Pré-Panne (ms)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = profile.degradedLossPercent.toString(),
                        onValueChange = { txt ->
                            val v = txt.toIntOrNull()?.coerceIn(5, 100) ?: return@OutlinedTextField
                            onChange(profile.copy(degradedLossPercent = v))
                        },
                        label = { Text("Seuil Pertes (%)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = profile.failureThresholdCount.toString(),
                        onValueChange = { txt ->
                            val v = txt.toIntOrNull()?.coerceIn(1, 10) ?: return@OutlinedTextField
                            onChange(profile.copy(failureThresholdCount = v))
                        },
                        label = { Text("Échecs avant Bascule", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = profile.recoveryThresholdCount.toString(),
                        onValueChange = { txt ->
                            val v = txt.toIntOrNull()?.coerceIn(1, 10) ?: return@OutlinedTextField
                            onChange(profile.copy(recoveryThresholdCount = v))
                        },
                        label = { Text("Succès rétablissement", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Lier le ping à l'interface WAN", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = AfroTextInk)
                        Text("Force le routeur à émettre l'ICMP strictement par ${profile.interfaceName}", fontSize = 11.sp, color = AfroTextMuted)
                    }
                    Switch(
                        checked = profile.bindToWanInterface,
                        onCheckedChange = { onChange(profile.copy(bindToWanInterface = it)) },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AfroGreenPrimary)
                    )
                }

                Button(
                    onClick = onRunProbe,
                    enabled = !isRunning,
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .testTag("btn_run_probe_${profile.id}")
                ) {
                    if (isRunning) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Sonde ICMP/DNS en cours…")
                    } else {
                        Icon(Icons.Default.PlayArrow, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Tester Sonde ${profile.wanName}", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}
