package com.aesoltec.afrowebserv.ui.afrobox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.AltRoute
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Download
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Speed
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.mikhmon.VoucherPrinter
import com.aesoltec.afrowebserv.data.mikhmon.VoucherTemplate
import com.aesoltec.afrowebserv.data.printer.EscPosCommandBuilder
import com.aesoltec.afrowebserv.data.printer.EscPosPrinterManager
import com.aesoltec.afrowebserv.data.printer.PrintableVoucher
import com.aesoltec.afrowebserv.data.routeros.DhcpLease
import com.aesoltec.afrowebserv.data.routeros.HotspotActiveUser
import com.aesoltec.afrowebserv.data.routeros.HotspotHostItem
import com.aesoltec.afrowebserv.data.routeros.HotspotUser
import com.aesoltec.afrowebserv.data.routeros.InterfaceTrafficSample
import com.aesoltec.afrowebserv.data.routeros.PppActiveItem
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import com.aesoltec.afrowebserv.data.routeros.SystemResource
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import android.widget.Toast
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AfroBoxScreen(
    site: MikhmonSite,
    onNavigateBack: () -> Unit,
    onOpenHealth: () -> Unit = {},
    onOpenMultiWan: () -> Unit = {},
    onOpenThermalPrinter: () -> Unit = {},
    onExportCsv: (String, String) -> Unit = { _, _ -> },
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Tableau", "Sessions", "Tickets", "DHCP")

    var isConnecting by remember { mutableStateOf(true) }
    var liveAutoRefresh by remember { mutableStateOf(false) }
    var connectionError by remember { mutableStateOf<String?>(null) }
    var sysResource by remember { mutableStateOf(SystemResource()) }
    var profileNames by remember { mutableStateOf(listOf("default")) }

    val activeUsers = remember { mutableStateListOf<HotspotActiveUser>() }
    val hotspotHosts = remember { mutableStateListOf<HotspotHostItem>() }
    val pppActive = remember { mutableStateListOf<PppActiveItem>() }
    val hotspotUsers = remember { mutableStateListOf<HotspotUser>() }
    val dhcpLeases = remember { mutableStateListOf<DhcpLease>() }
    val interfaceStats = remember { mutableStateListOf<InterfaceTrafficSample>() }

    var showAddUserDialog by remember { mutableStateOf(false) }
    var showPrintOptionsDialog by remember { mutableStateOf(false) }
    var showConsoleDialog by remember { mutableStateOf(false) }

    fun refreshData(silent: Boolean = false) {
        scope.launch {
            if (!silent) {
                isConnecting = true
                connectionError = null
            }
            val client = RouterOsApiClient.forSite(site)
            val ok = client.connectAndLogin(site.user, site.pass)
            if (ok) {
                sysResource = client.getSystemResource()
                profileNames = client.getHotspotProfileNames().ifEmpty { listOf("default") }
                val newActive = client.getActiveUsers()
                val newHosts = client.getHotspotHosts()
                val newPpp = client.getPppActive()
                val newUsers = client.getHotspotUsers()
                val newDhcp = client.getDhcpLeases()
                val newIfaces = client.getInterfaceDetails()

                activeUsers.clear(); activeUsers.addAll(newActive)
                hotspotHosts.clear(); hotspotHosts.addAll(newHosts)
                pppActive.clear(); pppActive.addAll(newPpp)
                hotspotUsers.clear(); hotspotUsers.addAll(newUsers)
                dhcpLeases.clear(); dhcpLeases.addAll(newDhcp)
                interfaceStats.clear(); interfaceStats.addAll(newIfaces)
                connectionError = null
            } else if (!silent) {
                connectionError = "Impossible de joindre l'API MikroTik sur ${site.ip}:${site.port}. Vérifiez vos identifiants et l'activation du service API (port 8728)."
            }
            client.close()
            if (!silent) isConnecting = false
        }
    }

    LaunchedEffect(site) {
        refreshData(silent = false)
    }

    LaunchedEffect(liveAutoRefresh, site.id) {
        if (liveAutoRefresh && site.ip.isNotBlank()) {
            while (true) {
                delay(5000L)
                refreshData(silent = true)
            }
        }
    }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "AfroBox : ${site.name}",
                            style = MaterialTheme.typography.titleLarge,
                            color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            "${site.ip}:${site.port} · ${if (liveAutoRefresh) "Direct 5s" else "Manuel"}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_afrobox_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(
                        onClick = { liveAutoRefresh = !liveAutoRefresh },
                        modifier = Modifier.testTag("btn_afrobox_live")
                    ) {
                        Icon(
                            imageVector = if (liveAutoRefresh) Icons.Default.Stop else Icons.Default.PlayArrow,
                            contentDescription = if (liveAutoRefresh) "Arrêter suivi direct" else "Activer suivi direct 5s",
                            tint = if (liveAutoRefresh) AfroGoldSecondary else Color.White
                        )
                    }
                    IconButton(onClick = { showConsoleDialog = true }, modifier = Modifier.testTag("btn_afrobox_console")) {
                        Icon(Icons.Default.Terminal, contentDescription = "Console API RouterOS", tint = Color.White)
                    }
                    IconButton(onClick = { refreshData(silent = false) }, modifier = Modifier.testTag("btn_afrobox_refresh")) {
                        Icon(Icons.Default.Refresh, contentDescription = "Actualiser", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("afrobox_screen")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.White,
                contentColor = AfroGreenPrimary
            ) {
                tabs.forEachIndexed { index, title ->
                    val badge = when (index) {
                        1 -> " (${activeUsers.size + pppActive.size})"
                        2 -> " (${hotspotUsers.size})"
                        3 -> " (${dhcpLeases.size})"
                        else -> ""
                    }
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        text = {
                            Text(
                                text = "$title$badge",
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium,
                                color = if (selectedTab == index) AfroGreenPrimary else AfroTextMuted
                            )
                        }
                    )
                }
            }

            if (isConnecting) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator(color = AfroGreenPrimary)
                        Spacer(modifier = Modifier.height(14.dp))
                        Text("Interrogation du routeur MikroTik…", color = AfroTextMuted)
                    }
                }
            } else if (connectionError != null) {
                Box(
                    modifier = Modifier.fillMaxSize().padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Card(
                        colors = CardDefaults.cardColors(containerColor = AfroErrorContainer),
                        shape = RoundedCornerShape(16.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(modifier = Modifier.padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Échec de connexion API", style = MaterialTheme.typography.titleMedium, color = AfroError)
                            Spacer(modifier = Modifier.height(8.dp))
                            Text(connectionError ?: "", style = MaterialTheme.typography.bodyMedium, color = AfroTextInk)
                            Spacer(modifier = Modifier.height(16.dp))
                            Button(
                                onClick = { refreshData(silent = false) },
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                modifier = Modifier.heightIn(min = 48.dp)
                            ) {
                                Text("Réessayer")
                            }
                        }
                    }
                }
            } else {
                when (selectedTab) {
                    0 -> DashboardTab(
                        sysResource = sysResource,
                        activeUsers = activeUsers,
                        hotspotHostsCount = hotspotHosts.size,
                        pppActiveCount = pppActive.size,
                        totalUsers = hotspotUsers.size,
                        leaseCount = dhcpLeases.size,
                        interfaces = interfaceStats,
                        liveAutoRefresh = liveAutoRefresh,
                        onToggleLive = { liveAutoRefresh = it },
                        onOpenHealth = onOpenHealth,
                        onOpenMultiWan = onOpenMultiWan
                    )
                    1 -> ActiveUsersTab(
                        users = activeUsers,
                        hosts = hotspotHosts,
                        pppSessions = pppActive,
                        onDisconnectHotspot = { id ->
                            scope.launch {
                                val client = RouterOsApiClient.forSite(site)
                                if (client.connectAndLogin(site.user, site.pass)) {
                                    client.removeActiveUser(id)
                                    activeUsers.removeAll { it.id == id }
                                }
                                client.close()
                            }
                        },
                        onBypassHost = { host ->
                            scope.launch {
                                val client = RouterOsApiClient.forSite(site)
                                if (client.connectAndLogin(site.user, site.pass)) {
                                    val ok = client.addHotspotIpBinding(host.macAddress, host.address, "bypassed")
                                    if (ok) {
                                        Toast.makeText(context, "${host.address} autorisé (Bypass)", Toast.LENGTH_SHORT).show()
                                        refreshData(silent = true)
                                    }
                                }
                                client.close()
                            }
                        },
                        onDisconnectPpp = { id ->
                            scope.launch {
                                val client = RouterOsApiClient.forSite(site)
                                if (client.connectAndLogin(site.user, site.pass)) {
                                    client.removePppActive(id)
                                    pppActive.removeAll { it.id == id }
                                }
                                client.close()
                            }
                        },
                        onExportSessionsCsv = {
                            val sb = StringBuilder("Type,Utilisateur,IP,MAC,Uptime,Download_Bytes,Upload_Bytes\n")
                            activeUsers.forEach {
                                sb.append("Hotspot,${it.user},${it.address},${it.macAddress},${it.uptime},${it.bytesInRaw},${it.bytesOutRaw}\n")
                            }
                            pppActive.forEach {
                                sb.append("PPPoE,${it.name},${it.address},${it.callerId},${it.uptime},0,0\n")
                            }
                            onExportCsv(sb.toString(), "sessions-${site.name.replace(" ", "_")}.csv")
                        }
                    )
                    2 -> TicketsTab(
                        users = hotspotUsers,
                        onAddUsers = { showAddUserDialog = true },
                        onDeleteUser = { id ->
                            scope.launch {
                                val client = RouterOsApiClient.forSite(site)
                                if (client.connectAndLogin(site.user, site.pass)) {
                                    client.removeHotspotUser(id)
                                    hotspotUsers.removeAll { it.id == id }
                                }
                                client.close()
                            }
                        },
                        onPrintTickets = { showPrintOptionsDialog = true }
                    )
                    3 -> DhcpLeasesTab(leases = dhcpLeases)
                }
            }
        }
    }

    if (showAddUserDialog) {
        var prefix by remember { mutableStateOf("afro") }
        var countText by remember { mutableStateOf("5") }
        var profileText by remember { mutableStateOf(profileNames.firstOrNull() ?: "default") }
        var uptimeLimitText by remember { mutableStateOf("1h") }

        AlertDialog(
            onDismissRequest = { showAddUserDialog = false },
            title = { Text("Générer des Tickets Hotspot", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = prefix,
                        onValueChange = { prefix = it },
                        label = { Text("Préfixe du code", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = countText,
                        onValueChange = { countText = it },
                        label = { Text("Nombre de tickets", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = uptimeLimitText,
                        onValueChange = { uptimeLimitText = it },
                        label = { Text("Durée limite (ex. 1h, 24h, 7d)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = profileText,
                        onValueChange = { profileText = it },
                        label = { Text("Profil (${profileNames.joinToString(", ")})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        val count = (countText.toIntOrNull() ?: 1).coerceIn(1, 100)
                        showAddUserDialog = false
                        scope.launch {
                            val client = RouterOsApiClient.forSite(site)
                            if (client.connectAndLogin(site.user, site.pass)) {
                                val rnd = SecureRandom()
                                for (i in 1..count) {
                                    val code = "${prefix.trim()}${1000 + rnd.nextInt(9000)}"
                                    client.addHotspotUser(
                                        name = code,
                                        pass = code,
                                        profile = profileText.trim().ifEmpty { "default" },
                                        limitUptime = uptimeLimitText.trim(),
                                        comment = "AfroBox"
                                    )
                                }
                                hotspotUsers.clear()
                                hotspotUsers.addAll(client.getHotspotUsers())
                            }
                            client.close()
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text("Générer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showAddUserDialog = false }) {
                    Text("Annuler")
                }
            }
        )
    }

    if (showPrintOptionsDialog) {
        var priceText by remember { mutableStateOf("100 ${site.currency}") }
        var selectedTemplate by remember { mutableStateOf(VoucherTemplate.A4_STANDARD) }

        AlertDialog(
            onDismissRequest = { showPrintOptionsDialog = false },
            title = { Text("Imprimer ${hotspotUsers.size} ticket(s)", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = priceText,
                        onValueChange = { priceText = it },
                        label = { Text("Tarif affiché sur les tickets", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    VoucherTemplate.entries.forEach { tpl ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { selectedTemplate = tpl }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = selectedTemplate == tpl, onClick = { selectedTemplate = tpl })
                            Spacer(modifier = Modifier.width(6.dp))
                            Text(tpl.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                    OutlinedButton(
                        onClick = {
                            showPrintOptionsDialog = false
                            val manager = EscPosPrinterManager(context)
                            val cfg = manager.store.load()
                            if (!cfg.hasSelectedPrinter) {
                                Toast.makeText(
                                    context,
                                    "Sélectionnez d'abord une imprimante Bluetooth ou USB.",
                                    Toast.LENGTH_LONG
                                ).show()
                                onOpenThermalPrinter()
                            } else {
                                scope.launch {
                                    val vouchers = hotspotUsers.map { u ->
                                        PrintableVoucher(
                                            code = u.name,
                                            password = u.name,
                                            profile = u.profile,
                                            duration = u.uptimeLimit,
                                            ssid = site.hotspotName.ifBlank { cfg.defaultSsid },
                                            portalUrl = site.dnsName.takeIf { it.isNotBlank() }?.let {
                                                if (it.startsWith("http")) it else "http://$it"
                                            } ?: cfg.defaultPortalUrl,
                                            note = priceText.trim()
                                        )
                                    }
                                    val payload = EscPosCommandBuilder.buildVoucherBatch(
                                        vouchers = vouchers,
                                        paperWidth = cfg.paperWidth,
                                        autoCut = cfg.autoCut,
                                        printQr = cfg.printQr,
                                        headerTitle = site.hotspotName.ifBlank { site.name }
                                    )
                                    val res = manager.printUsingSavedDefault(payload)
                                    Toast.makeText(
                                        context,
                                        res.getOrElse { it.message ?: "Échec d'impression thermique." },
                                        Toast.LENGTH_LONG
                                    ).show()
                                }
                            }
                        },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("btn_afrobox_print_escpos")
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Imprimer thermique (ESC/POS)")
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showPrintOptionsDialog = false
                        VoucherPrinter.printTickets(
                            context = context,
                            users = hotspotUsers,
                            siteName = site.hotspotName.ifBlank { site.name },
                            dnsName = site.dnsName.ifBlank { "wifi.zone" },
                            priceLabel = priceText.trim(),
                            template = selectedTemplate
                        )
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Imprimer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPrintOptionsDialog = false }) {
                    Text("Annuler")
                }
            }
        )
    }

    if (showConsoleDialog) {
        var cmdText by remember { mutableStateOf("/system/identity/print") }
        var outputText by remember { mutableStateOf("Saisissez une commande API RouterOS (ex: /ip/hotspot/user/add =name=test =password=123)") }
        var isRunning by remember { mutableStateOf(false) }

        AlertDialog(
            onDismissRequest = { showConsoleDialog = false },
            title = { Text("Console API RouterOS", style = MaterialTheme.typography.titleLarge) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = cmdText,
                        onValueChange = { cmdText = it },
                        label = { Text("Mots API séparés par espace", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                    Surface(
                        color = Color(0xFF1A2420),
                        shape = RoundedCornerShape(10.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = outputText,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color(0xFF76E0AA),
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isRunning,
                    onClick = {
                        val words = cmdText.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
                        if (words.isEmpty()) return@Button
                        isRunning = true
                        scope.launch {
                            val client = RouterOsApiClient.forSite(site)
                            if (client.connectAndLogin(site.user, site.pass)) {
                                val (ok, msg) = client.executeRawSentence(words)
                                outputText = if (ok) "✓ Succès ($msg)" else "⚠ $msg"
                            } else {
                                outputText = "Échec de connexion API sur ${site.ip}:${site.port}"
                            }
                            client.close()
                            isRunning = false
                        }
                    },
                    modifier = Modifier.heightIn(min = 48.dp)
                ) {
                    Text(if (isRunning) "Envoi…" else "Exécuter")
                }
            },
            dismissButton = {
                TextButton(onClick = { showConsoleDialog = false }) {
                    Text("Fermer")
                }
            }
        )
    }
}

@Composable
fun DashboardTab(
    sysResource: SystemResource,
    activeUsers: List<HotspotActiveUser>,
    hotspotHostsCount: Int,
    pppActiveCount: Int,
    totalUsers: Int,
    leaseCount: Int,
    interfaces: List<InterfaceTrafficSample>,
    liveAutoRefresh: Boolean,
    onToggleLive: (Boolean) -> Unit,
    onOpenHealth: () -> Unit,
    onOpenMultiWan: () -> Unit
) {
    val totalRxBytes = activeUsers.sumOf { it.bytesInRaw }
    val totalTxBytes = activeUsers.sumOf { it.bytesOutRaw }
    val topConsumers = remember(activeUsers.toList()) {
        activeUsers.sortedByDescending { it.totalBytesRaw }.take(5)
    }
    val maxUserBytes = (topConsumers.firstOrNull()?.totalBytesRaw ?: 1L).coerceAtLeast(1L)

    LazyColumn(
        modifier = Modifier.fillMaxSize().padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(sysResource.identity, style = MaterialTheme.typography.titleLarge, color = AfroGreenPrimary)
                        Surface(color = AfroGreenContainer, shape = RoundedCornerShape(8.dp)) {
                            Text(
                                text = sysResource.version,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 11.sp,
                                color = AfroGreenPrimary,
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                            )
                        }
                    }

                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        StatPill("Modèle", sysResource.boardName)
                        StatPill("Uptime", sysResource.uptime)
                    }

                    // CPU Bar
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Charge CPU", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                            Text(
                                "${sysResource.cpuLoad}%",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                color = if (sysResource.cpuLoad > 80) AfroError else AfroTextInk
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (sysResource.cpuLoad / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = if (sysResource.cpuLoad > 80) AfroError else AfroGreenPrimary,
                            trackColor = AfroOutline
                        )
                    }

                    // RAM Bar
                    Column {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Mémoire libre / totale", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                            Text(
                                "${sysResource.freeMemory} / ${sysResource.totalMemory}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AfroTextInk
                            )
                        }
                        Spacer(modifier = Modifier.height(4.dp))
                        LinearProgressIndicator(
                            progress = { (sysResource.memoryUsedPercent / 100f).coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(4.dp)),
                            color = AfroInfo,
                            trackColor = AfroOutline
                        )
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Actualisation Direct (5s)", fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = AfroTextInk)
                            Text("Met à jour trafic Hotspot, PPP et interfaces", fontSize = 11.sp, color = AfroTextMuted)
                        }
                        Switch(
                            checked = liveAutoRefresh,
                            onCheckedChange = onToggleLive,
                            colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AfroGreenPrimary)
                        )
                    }
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    title = "Hotspot Actifs",
                    value = "${activeUsers.size}",
                    color = AfroSuccess,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "PPP / Hôtes",
                    value = "${pppActiveCount}/${hotspotHostsCount}",
                    color = AfroInfo,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "Tickets / DHCP",
                    value = "${totalUsers}/${leaseCount}",
                    color = AfroGoldDark,
                    modifier = Modifier.weight(1f)
                )
            }
        }

        // Cumulative Hotspot Traffic Card
        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("Consommation Trafic Sessions Actives", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Surface(color = AfroSuccessContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("↓ Download Total", fontSize = 11.sp, color = AfroTextMuted)
                                Text(formatTrafficBytes(totalRxBytes), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = AfroSuccess)
                            }
                        }
                        Surface(color = AfroInfoContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.weight(1f)) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text("↑ Upload Total", fontSize = 11.sp, color = AfroTextMuted)
                                Text(formatTrafficBytes(totalTxBytes), fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.ExtraBold, fontSize = 16.sp, color = AfroInfo)
                            }
                        }
                    }

                    if (topConsumers.isNotEmpty()) {
                        Text("Top Consommateurs Hotspot", style = MaterialTheme.typography.labelLarge, color = AfroTextMuted)
                        topConsumers.forEach { u ->
                            val ratio = (u.totalBytesRaw.toFloat() / maxUserBytes.toFloat()).coerceIn(0.04f, 1f)
                            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                    Text("${u.user} (${u.address})", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                                    Text("↓ ${u.bytesIn} · ↑ ${u.bytesOut}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroGreenPrimary)
                                }
                                LinearProgressIndicator(
                                    progress = { ratio },
                                    modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(3.dp)),
                                    color = AfroGreenPrimary,
                                    trackColor = AfroOutline
                                )
                            }
                        }
                    }
                }
            }
        }

        if (interfaces.isNotEmpty()) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Trafic Cumulé des Interfaces Routeur", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
                        interfaces.filter { !it.disabled }.take(6).forEach { iface ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(
                                    "${iface.name} (${if (iface.running) "UP" else "DOWN"})",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    color = if (iface.running) AfroGreenPrimary else AfroTextMuted
                                )
                                Text(
                                    "RX ${formatTrafficBytes(iface.rxTotalBytes)} · TX ${formatTrafficBytes(iface.txTotalBytes)}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = AfroTextInk
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onOpenHealth,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.Default.Speed, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Courbes Débit")
                }
                Button(
                    onClick = onOpenMultiWan,
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                ) {
                    Icon(Icons.AutoMirrored.Filled.AltRoute, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Multi-WAN")
                }
            }
        }
    }
}

@Composable
fun StatPill(label: String, value: String) {
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
        Text(value, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, color = AfroTextInk)
    }
}

@Composable
fun MetricCard(title: String, value: String, color: Color, modifier: Modifier = Modifier) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = modifier.height(94.dp)
    ) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            verticalArrangement = Arrangement.Center
        ) {
            Text(value, fontSize = 22.sp, fontWeight = FontWeight.ExtraBold, color = color)
            Text(title, style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
        }
    }
}

@Composable
fun ActiveUsersTab(
    users: List<HotspotActiveUser>,
    hosts: List<HotspotHostItem>,
    pppSessions: List<PppActiveItem>,
    onDisconnectHotspot: (String) -> Unit,
    onBypassHost: (HotspotHostItem) -> Unit,
    onDisconnectPpp: (String) -> Unit,
    onExportSessionsCsv: () -> Unit
) {
    var subMode by remember { mutableIntStateOf(0) } // 0=Hotspot Actifs, 1=Hôtes LAN, 2=PPPoE
    var query by remember { mutableStateOf("") }
    var sortByTraffic by remember { mutableStateOf(true) }

    val filteredActive = remember(users.toList(), query, sortByTraffic) {
        val q = query.trim().lowercase(Locale.ROOT)
        val base = if (q.isEmpty()) users else users.filter {
            it.user.lowercase(Locale.ROOT).contains(q) ||
                it.address.contains(q) ||
                it.macAddress.lowercase(Locale.ROOT).contains(q)
        }
        if (sortByTraffic) base.sortedByDescending { it.totalBytesRaw } else base.sortedBy { it.user.lowercase(Locale.ROOT) }
    }
    val maxBytes = (filteredActive.maxOfOrNull { it.totalBytesRaw } ?: 1L).coerceAtLeast(1L)

    Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilterChip(
                selected = subMode == 0,
                onClick = { subMode = 0 },
                label = { Text("Hotspot (${users.size})") }
            )
            FilterChip(
                selected = subMode == 1,
                onClick = { subMode = 1 },
                label = { Text("Hôtes (${hosts.size})") }
            )
            FilterChip(
                selected = subMode == 2,
                onClick = { subMode = 2 },
                label = { Text("PPP / PPPoE (${pppSessions.size})") }
            )
            OutlinedButton(onClick = onExportSessionsCsv, shape = RoundedCornerShape(10.dp), modifier = Modifier.heightIn(min = 48.dp)) {
                Icon(Icons.Default.Download, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("CSV")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            OutlinedTextField(
                value = query,
                onValueChange = { query = it },
                placeholder = { Text("Filtrer utilisateur, IP, MAC…", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
                singleLine = true,
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f)
            )
            if (subMode == 0) {
                FilterChip(
                    selected = sortByTraffic,
                    onClick = { sortByTraffic = !sortByTraffic },
                    label = { Text(if (sortByTraffic) "Trafic ↓" else "Nom A-Z") }
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        when (subMode) {
            0 -> {
                if (filteredActive.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("Aucune session Hotspot active correspondante.", color = AfroTextMuted)
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredActive, key = { it.id.ifEmpty { it.user + it.address } }) { user ->
                            val usageRatio = (user.totalBytesRaw.toFloat() / maxBytes.toFloat()).coerceIn(0.03f, 1f)
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(user.user, style = MaterialTheme.typography.titleMedium, color = AfroGreenPrimary)
                                            if (user.loginBy.isNotBlank()) {
                                                Surface(color = AfroGreenContainer, shape = RoundedCornerShape(6.dp)) {
                                                    Text(user.loginBy, fontSize = 10.sp, color = AfroGreenPrimary, modifier = Modifier.padding(horizontal = 5.dp, vertical = 1.dp))
                                                }
                                            }
                                        }
                                        Text(
                                            "IP : ${user.address} · MAC : ${user.macAddress}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = AfroTextMuted
                                        )
                                        Text(
                                            "Durée : ${user.uptime} · ↓ ${user.bytesIn} · ↑ ${user.bytesOut}",
                                            style = MaterialTheme.typography.labelMedium,
                                            color = AfroTextInk
                                        )
                                        LinearProgressIndicator(
                                            progress = { usageRatio },
                                            modifier = Modifier.fillMaxWidth().height(5.dp).clip(RoundedCornerShape(3.dp)),
                                            color = AfroGreenPrimary,
                                            trackColor = AfroOutline
                                        )
                                    }
                                    IconButton(onClick = { onDisconnectHotspot(user.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Déconnecter session", tint = AfroError)
                                    }
                                }
                            }
                        }
                    }
                }
            }
            1 -> {
                val filteredHosts = hosts.filter {
                    val q = query.trim().lowercase(Locale.ROOT)
                    q.isEmpty() || it.address.contains(q) || it.macAddress.lowercase(Locale.ROOT).contains(q) || it.comment.lowercase(Locale.ROOT).contains(q)
                }.sortedByDescending { it.totalBytesRaw }
                if (filteredHosts.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("Aucun hôte détecté sur le bridge Hotspot.", color = AfroTextMuted)
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredHosts, key = { it.id.ifEmpty { it.macAddress + it.address } }) { host ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Text(host.address, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, color = AfroTextInk)
                                            Surface(
                                                color = when {
                                                    host.bypassed -> AfroInfoContainer
                                                    host.authorized -> AfroSuccessContainer
                                                    else -> AfroWarningBg
                                                },
                                                shape = RoundedCornerShape(6.dp)
                                            ) {
                                                Text(
                                                    text = when {
                                                        host.bypassed -> "BYPASS"
                                                        host.authorized -> "AUTH"
                                                        else -> "NON AUTH"
                                                    },
                                                    fontSize = 10.sp,
                                                    fontWeight = FontWeight.Bold,
                                                    color = when {
                                                        host.bypassed -> AfroInfo
                                                        host.authorized -> AfroSuccess
                                                        else -> AfroWarningText
                                                    },
                                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                )
                                            }
                                        }
                                        Text("MAC : ${host.macAddress} · Uptime : ${host.uptime}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                                        Text("↓ ${host.bytesIn} · ↑ ${host.bytesOut}", style = MaterialTheme.typography.labelMedium, color = AfroGreenPrimary)
                                    }
                                    if (!host.bypassed && host.macAddress.isNotBlank()) {
                                        IconButton(onClick = { onBypassHost(host) }) {
                                            Icon(Icons.Default.VerifiedUser, contentDescription = "Autoriser Bypass", tint = AfroGreenPrimary)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
            else -> {
                val filteredPpp = pppSessions.filter {
                    val q = query.trim().lowercase(Locale.ROOT)
                    q.isEmpty() || it.name.lowercase(Locale.ROOT).contains(q) || it.address.contains(q) || it.callerId.lowercase(Locale.ROOT).contains(q)
                }
                if (filteredPpp.isEmpty()) {
                    Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                        Text("Aucune session PPP / PPPoE active.", color = AfroTextMuted)
                    }
                } else {
                    LazyColumn(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        items(filteredPpp, key = { it.id.ifEmpty { it.name + it.address } }) { p ->
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(p.name, style = MaterialTheme.typography.titleMedium, color = AfroInfo)
                                        Text("IP : ${p.address} · Caller : ${p.callerId}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                                        Text("Durée session : ${p.uptime}", style = MaterialTheme.typography.labelMedium, color = AfroTextInk)
                                    }
                                    IconButton(onClick = { onDisconnectPpp(p.id) }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Couper PPPoE", tint = AfroError)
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

private fun formatTrafficBytes(bytes: Long): String = when {
    bytes >= 1_073_741_824L -> String.format(Locale.ROOT, "%.2f Go", bytes / 1_073_741_824.0)
    bytes >= 1_048_576L -> String.format(Locale.ROOT, "%.1f Mo", bytes / 1_048_576.0)
    bytes >= 1_024L -> String.format(Locale.ROOT, "%.0f Ko", bytes / 1024.0)
    else -> "$bytes o"
}

@Composable
fun TicketsTab(
    users: List<HotspotUser>,
    onAddUsers: () -> Unit,
    onDeleteUser: (String) -> Unit,
    onPrintTickets: () -> Unit
) {
    var search by remember { mutableStateOf("") }
    val filtered = remember(users.toList(), search) {
        val q = search.trim().lowercase()
        if (q.isEmpty()) users else users.filter {
            it.name.lowercase().contains(q) || it.profile.lowercase().contains(q) || it.comment.lowercase().contains(q)
        }
    }

    Column(modifier = Modifier.fillMaxSize().padding(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onAddUsers,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Générer")
            }
            Button(
                onClick = onPrintTickets,
                colors = ButtonDefaults.buttonColors(containerColor = AfroGoldDark),
                enabled = users.isNotEmpty(),
                shape = RoundedCornerShape(12.dp),
                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
            ) {
                Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text("Imprimer (${users.size})")
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        OutlinedTextField(
            value = search,
            onValueChange = { search = it },
            placeholder = { Text("Rechercher un code ticket…", fontSize = 13.sp, maxLines = 1, overflow = TextOverflow.Ellipsis) },
            leadingIcon = { Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(18.dp)) },
            singleLine = true,
            shape = RoundedCornerShape(12.dp),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.weight(1f).fillMaxWidth(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(filtered, key = { it.id.ifEmpty { it.name } }) { user ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(12.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                user.name,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = AfroTextInk
                            )
                            Text(
                                "Profil : ${user.profile} · Limite : ${user.uptimeLimit}",
                                style = MaterialTheme.typography.labelMedium,
                                color = AfroGreenPrimary
                            )
                            if (user.comment.isNotEmpty()) {
                                Text(user.comment, style = MaterialTheme.typography.labelSmall, color = AfroTextMuted)
                            }
                        }
                        IconButton(onClick = { onDeleteUser(user.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = AfroTextMuted)
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun DhcpLeasesTab(leases: List<DhcpLease>) {
    if (leases.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Aucun bail DHCP enregistré.", color = AfroTextMuted)
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(leases, key = { it.id.ifEmpty { it.macAddress + it.address } }) { lease ->
                Card(
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(
                                lease.address,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontWeight = FontWeight.Bold,
                                fontSize = 15.sp,
                                color = AfroTextInk
                            )
                            Text(lease.status, style = MaterialTheme.typography.labelMedium, color = AfroGreenPrimary)
                        }
                        Text(
                            "MAC : ${lease.macAddress}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = AfroTextMuted
                        )
                        if (lease.hostName.isNotEmpty()) {
                            Text("Appareil : ${lease.hostName}", style = MaterialTheme.typography.bodyMedium, color = AfroTextInk)
                        }
                    }
                }
            }
        }
    }
}
