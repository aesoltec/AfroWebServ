package com.aesoltec.afrowebserv.ui.noc

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Error
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.launch

enum class FleetTask(val label: String, val defaultArg: String, val hint: String) {
    SET_DNS("Mettre à jour DNS", "8.8.8.8,1.1.1.1", "Serveurs DNS (virgule)"),
    SET_NTP("Synchroniser NTP (v7)", "pool.ntp.org,time.google.com", "Serveurs NTP (virgule)"),
    ANTI_BRUTE("Durcir Services (Drop Telnet)", "telnet", "Service à désactiver"),
    CUSTOM_CMD("Commande API personnalisée", "/ip/dns/cache/flush", "Ex: /ip/dns/cache/flush")
}

private data class FleetResult(val ok: Boolean, val detail: String)

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun FleetDeployScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val sites = remember { MikhmonRepository(context).getSites() }

    val selectedIds = remember { mutableStateMapOf<String, Boolean>().apply { sites.forEach { put(it.id, true) } } }
    val results = remember { mutableStateMapOf<String, FleetResult>() }
    var selectedTask by remember { mutableStateOf(FleetTask.SET_DNS) }
    var paramText by remember { mutableStateOf(FleetTask.SET_DNS.defaultArg) }
    var isDeploying by remember { mutableStateOf(false) }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Déploiement Flotte", color = Color.White, style = MaterialTheme.typography.titleLarge, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text("Multi-routeurs · Action simultanée", color = Color.White.copy(alpha = 0.85f), fontSize = 11.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("fleet_deploy_screen")
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(innerPadding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text("1. Action à déployer", fontWeight = FontWeight.Bold, color = AfroGreenPrimary)
                        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FleetTask.entries.forEach { t ->
                                FilterChip(
                                    selected = selectedTask == t,
                                    onClick = {
                                        selectedTask = t
                                        paramText = t.defaultArg
                                    },
                                    label = { Text(t.label, fontSize = 11.sp) }
                                )
                            }
                        }
                        OutlinedTextField(
                            value = paramText,
                            onValueChange = { paramText = it },
                            label = { Text(selectedTask.hint, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 13.sp),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                        Button(
                            onClick = {
                                val targets = sites.filter { selectedIds[it.id] == true }
                                if (targets.isEmpty()) return@Button
                                isDeploying = true
                                results.clear()
                                scope.launch {
                                    targets.map { site ->
                                        async {
                                            val client = RouterOsApiClient.forSite(site, timeoutMs = 3000)
                                            val res = if (!client.connectAndLogin(site.user, site.pass)) {
                                                FleetResult(false, "API injoignable")
                                            } else {
                                                val cmd = when (selectedTask) {
                                                    FleetTask.SET_DNS -> listOf("/ip/dns/set", "=allow-remote-requests=yes", "=servers=${paramText.trim()}")
                                                    FleetTask.SET_NTP -> listOf("/system/ntp/client/set", "=enabled=yes", "=servers=${paramText.trim()}")
                                                    FleetTask.ANTI_BRUTE -> listOf("/ip/service/set", "=numbers=${paramText.trim().ifBlank { "telnet" }}", "=disabled=yes")
                                                    FleetTask.CUSTOM_CMD -> paramText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                                                }
                                                val (ok, msg) = client.executeRawSentence(cmd)
                                                FleetResult(ok, if (ok) "Appliqué" else msg)
                                            }
                                            client.close()
                                            results[site.id] = res
                                        }
                                    }.awaitAll()
                                    isDeploying = false
                                }
                            },
                            enabled = !isDeploying && sites.any { selectedIds[it.id] == true },
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            if (isDeploying) {
                                CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Déploiement parallèle…")
                            } else {
                                Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(8.dp))
                                Text("Exécuter sur ${sites.count { selectedIds[it.id] == true }} routeur(s)", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                Text("2. Routeurs cibles (${sites.size})", fontWeight = FontWeight.Bold, color = AfroTextInk)
            }

            items(sites, key = { it.id }) { site ->
                val checked = selectedIds[site.id] == true
                val r = results[site.id]
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = if (checked) AfroGreenContainer.copy(alpha = 0.45f) else Color.White),
                    border = BorderStroke(1.dp, if (checked) AfroGreenPrimary.copy(alpha = 0.5f) else AfroOutline),
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { selectedIds[site.id] = !checked }
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(checked = checked, onCheckedChange = { selectedIds[site.id] = it })
                        Column(modifier = Modifier.weight(1f)) {
                            Text(site.name, fontWeight = FontWeight.Bold, color = AfroTextInk)
                            Text("${site.ip}:${site.port}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                            if (r != null) {
                                Text(
                                    r.detail,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (r.ok) AfroSuccess else AfroError
                                )
                            }
                        }
                        if (r != null) {
                            Icon(
                                imageVector = if (r.ok) Icons.Default.CheckCircle else Icons.Default.Error,
                                contentDescription = null,
                                tint = if (r.ok) AfroSuccess else AfroError
                            )
                        }
                    }
                }
            }
        }
    }
}
