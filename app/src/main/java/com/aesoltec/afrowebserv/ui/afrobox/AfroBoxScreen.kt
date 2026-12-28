package com.aesoltec.afrowebserv.ui.afrobox

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Print
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.mikhmon.VoucherPrinter
import com.aesoltec.afrowebserv.data.mikhmon.VoucherTemplate
import com.aesoltec.afrowebserv.data.routeros.DhcpLease
import com.aesoltec.afrowebserv.data.routeros.HotspotActiveUser
import com.aesoltec.afrowebserv.data.routeros.HotspotUser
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
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch
import java.security.SecureRandom

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AfroBoxScreen(
    site: MikhmonSite,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf("Tableau", "Actifs", "Tickets", "DHCP")

    var isConnecting by remember { mutableStateOf(true) }
    var connectionError by remember { mutableStateOf<String?>(null) }
    var sysResource by remember { mutableStateOf(SystemResource()) }
    var profileNames by remember { mutableStateOf(listOf("default")) }

    val activeUsers = remember { mutableStateListOf<HotspotActiveUser>() }
    val hotspotUsers = remember { mutableStateListOf<HotspotUser>() }
    val dhcpLeases = remember { mutableStateListOf<DhcpLease>() }

    var showAddUserDialog by remember { mutableStateOf(false) }
    var showPrintOptionsDialog by remember { mutableStateOf(false) }
    var showConsoleDialog by remember { mutableStateOf(false) }

    fun refreshData() {
        scope.launch {
            isConnecting = true
            connectionError = null
            val client = RouterOsApiClient(site.ip, site.port)
            val ok = client.connectAndLogin(site.user, site.pass)
            if (ok) {
                sysResource = client.getSystemResource()
                profileNames = client.getHotspotProfileNames().ifEmpty { listOf("default") }
                activeUsers.clear()
                activeUsers.addAll(client.getActiveUsers())
                hotspotUsers.clear()
                hotspotUsers.addAll(client.getHotspotUsers())
                dhcpLeases.clear()
                dhcpLeases.addAll(client.getDhcpLeases())
            } else {
                connectionError = "Impossible de joindre l'API MikroTik sur ${site.ip}:${site.port}. Vérifiez vos identifiants et l'activation du service API (port 8728)."
            }
            client.close()
            isConnecting = false
        }
    }

    LaunchedEffect(site) {
        refreshData()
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
                            color = Color.White
                        )
                        Text(
                            "${site.ip}:${site.port}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.8f)
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_afrobox_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(onClick = { showConsoleDialog = true }, modifier = Modifier.testTag("btn_afrobox_console")) {
                        Icon(Icons.Default.Terminal, contentDescription = "Console API RouterOS", tint = Color.White)
                    }
                    IconButton(onClick = { refreshData() }, modifier = Modifier.testTag("btn_afrobox_refresh")) {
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
                        1 -> " (${activeUsers.size})"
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
                                onClick = { refreshData() },
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                modifier = Modifier.height(48.dp)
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
                        activeCount = activeUsers.size,
                        totalUsers = hotspotUsers.size,
                        leaseCount = dhcpLeases.size
                    )
                    1 -> ActiveUsersTab(users = activeUsers) { id ->
                        scope.launch {
                            val client = RouterOsApiClient(site.ip, site.port)
                            if (client.connectAndLogin(site.user, site.pass)) {
                                client.removeActiveUser(id)
                                activeUsers.removeAll { it.id == id }
                            }
                            client.close()
                        }
                    }
                    2 -> TicketsTab(
                        users = hotspotUsers,
                        onAddUsers = { showAddUserDialog = true },
                        onDeleteUser = { id ->
                            scope.launch {
                                val client = RouterOsApiClient(site.ip, site.port)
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
                        label = { Text("Préfixe du code") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = countText,
                        onValueChange = { countText = it },
                        label = { Text("Nombre de tickets") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = uptimeLimitText,
                        onValueChange = { uptimeLimitText = it },
                        label = { Text("Durée limite (ex. 1h, 24h, 7d)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth()
                    )
                    OutlinedTextField(
                        value = profileText,
                        onValueChange = { profileText = it },
                        label = { Text("Profil (${profileNames.joinToString(", ")})") },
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
                            val client = RouterOsApiClient(site.ip, site.port)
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
                    modifier = Modifier.height(48.dp)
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
                        label = { Text("Tarif affiché sur les tickets") },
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
                    modifier = Modifier.height(48.dp)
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
                        label = { Text("Mots API séparés par espace") },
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
                            val client = RouterOsApiClient(site.ip, site.port)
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
                    modifier = Modifier.height(48.dp)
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
    activeCount: Int,
    totalUsers: Int,
    leaseCount: Int
) {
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
                }
            }
        }

        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                MetricCard(
                    title = "Connectés",
                    value = "$activeCount",
                    color = AfroSuccess,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "Tickets",
                    value = "$totalUsers",
                    color = AfroGoldDark,
                    modifier = Modifier.weight(1f)
                )
                MetricCard(
                    title = "Baux DHCP",
                    value = "$leaseCount",
                    color = AfroInfo,
                    modifier = Modifier.weight(1f)
                )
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
            Text(value, fontSize = 26.sp, fontWeight = FontWeight.ExtraBold, color = color)
            Text(title, style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
        }
    }
}

@Composable
fun ActiveUsersTab(
    users: List<HotspotActiveUser>,
    onDisconnect: (String) -> Unit
) {
    if (users.isEmpty()) {
        Box(modifier = Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Text("Aucun utilisateur actuellement connecté sur ce hotspot.", color = AfroTextMuted)
        }
    } else {
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            items(users, key = { it.id.ifEmpty { it.user } }) { user ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Row(
                        modifier = Modifier.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(user.user, style = MaterialTheme.typography.titleMedium, color = AfroGreenPrimary)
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
                        }
                        IconButton(onClick = { onDisconnect(user.id) }) {
                            Icon(Icons.Default.Delete, contentDescription = "Déconnecter", tint = AfroError)
                        }
                    }
                }
            }
        }
    }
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
                modifier = Modifier.weight(1f).height(48.dp)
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
                modifier = Modifier.weight(1f).height(48.dp)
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
            placeholder = { Text("Rechercher un code ticket…", fontSize = 13.sp) },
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
