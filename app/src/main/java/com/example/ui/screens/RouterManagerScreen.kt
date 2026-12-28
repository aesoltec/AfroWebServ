package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Add
import androidx.compose.material.icons.rounded.ArrowDownward
import androidx.compose.material.icons.rounded.ArrowUpward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.Cable
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.DataUsage
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Devices
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.LinkOff
import androidx.compose.material.icons.rounded.Login
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.NetworkPing
import androidx.compose.material.icons.rounded.PauseCircle
import androidx.compose.material.icons.rounded.PlayCircle
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Send
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Update
import androidx.compose.material.icons.rounded.Visibility
import androidx.compose.material.icons.rounded.VisibilityOff
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.MainViewModel
import com.example.RouterManagerState
import com.example.data.RouterEntity
import com.example.network.PppSecret
import com.example.ui.components.AfroTopBar
import com.example.ui.components.EmptyStateCard
import com.example.ui.components.StatusPill
import com.example.ui.components.formatBytes
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald700
import com.example.ui.theme.Gold100
import com.example.ui.theme.Gold700
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.InfoBlueContainer
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.RoseStatus

@Composable
fun RouterManagerScreen(
    viewModel: MainViewModel,
    routers: List<RouterEntity>,
    state: RouterManagerState,
    onBack: () -> Unit,
    onOpenInBrowser: (String) -> Unit = {},
    onPingIp: (String) -> Unit = {},
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var tab by remember { mutableIntStateOf(0) }
    var search by remember { mutableStateOf("") }
    var dhcpSearch by remember { mutableStateOf("") }
    var page by remember { mutableIntStateOf(0) }
    var showAddHsDialog by remember { mutableStateOf(false) }
    var showAddPppDialog by remember { mutableStateOf(false) }
    var pppSubTab by remember { mutableIntStateOf(0) }
    var pppSearch by remember { mutableStateOf("") }
    var quotaDialogTarget by remember { mutableStateOf<PppSecret?>(null) }
    var consoleCmd by remember { mutableStateOf("/system/resource/print") }

    // Direct login form state
    var loginHost by remember { mutableStateOf(routers.firstOrNull()?.host ?: "192.168.88.1") }
    var loginPort by remember { mutableStateOf((routers.firstOrNull()?.apiPort ?: 8728).toString()) }
    var loginUser by remember { mutableStateOf(routers.firstOrNull()?.username ?: "admin") }
    var loginPass by remember { mutableStateOf("") }
    var loginName by remember { mutableStateOf("") }
    var saveToList by remember { mutableStateOf(true) }
    var showPassword by remember { mutableStateOf(false) }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AfroTopBar(
            title = state.selectedRouter?.sessionName ?: "MikroTik API",
            subtitle = state.diagnostic?.let { "${it.boardName} • ROS ${it.version}" }
                ?: "Tableau de bord, interfaces & baux DHCP",
            onBack = {
                viewModel.disconnectRouter()
                onBack()
            },
            actions = {
                if (state.isConnected) {
                    IconButton(
                        onClick = { viewModel.refreshRouterData() },
                        modifier = Modifier.testTag("router_refresh_button"),
                    ) {
                        Icon(Icons.Rounded.Refresh, contentDescription = "Actualiser")
                    }
                    IconButton(
                        onClick = { viewModel.disconnectRouter() },
                        modifier = Modifier.testTag("router_disconnect_button"),
                    ) {
                        Icon(Icons.Rounded.LinkOff, contentDescription = "Déconnecter")
                    }
                }
            },
        )

        if (state.selectedRouter == null || (!state.isConnected && !state.isConnecting)) {
            LazyColumn(
                contentPadding = PaddingValues(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (state.error != null) {
                    item {
                        Surface(
                            color = RoseContainer,
                            shape = RoundedCornerShape(14.dp),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Text(
                                state.error,
                                color = RoseStatus,
                                style = MaterialTheme.typography.bodySmall,
                                modifier = Modifier.padding(12.dp),
                            )
                        }
                    }
                }

                // Direct Router Login Card
                item {
                    Surface(
                        shape = RoundedCornerShape(18.dp),
                        color = MaterialTheme.colorScheme.surface,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        Column(
                            modifier = Modifier.padding(16.dp),
                            verticalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    Icons.Rounded.Login,
                                    contentDescription = null,
                                    tint = MaterialTheme.colorScheme.primary,
                                )
                                Text(
                                    "Connexion directe API MikroTik",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = loginHost,
                                    onValueChange = { loginHost = it },
                                    label = { Text("IP / VPN") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1.7f)
                                        .testTag("router_login_host"),
                                )
                                OutlinedTextField(
                                    value = loginPort,
                                    onValueChange = { loginPort = it.filter(Char::isDigit) },
                                    label = { Text("Port API") },
                                    singleLine = true,
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("router_login_port"),
                                )
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = loginUser,
                                    onValueChange = { loginUser = it },
                                    label = { Text("Utilisateur") },
                                    singleLine = true,
                                    modifier = Modifier
                                        .weight(1f)
                                        .testTag("router_login_user"),
                                )
                                OutlinedTextField(
                                    value = loginPass,
                                    onValueChange = { loginPass = it },
                                    label = { Text("Mot de passe") },
                                    singleLine = true,
                                    visualTransformation = if (showPassword) VisualTransformation.None else PasswordVisualTransformation(),
                                    trailingIcon = {
                                        IconButton(onClick = { showPassword = !showPassword }) {
                                            Icon(
                                                if (showPassword) Icons.Rounded.VisibilityOff else Icons.Rounded.Visibility,
                                                contentDescription = if (showPassword) "Masquer" else "Afficher",
                                            )
                                        }
                                    },
                                    modifier = Modifier
                                        .weight(1.2f)
                                        .testTag("router_login_password"),
                                )
                            }
                            if (saveToList) {
                                OutlinedTextField(
                                    value = loginName,
                                    onValueChange = { loginName = it },
                                    label = { Text("Nom de session (optionnel)") },
                                    placeholder = { Text("ex: Site Principal") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Checkbox(
                                    checked = saveToList,
                                    onCheckedChange = { saveToList = it },
                                    modifier = Modifier.testTag("router_login_save_checkbox"),
                                )
                                Text(
                                    "Enregistrer dans mes routeurs",
                                    style = MaterialTheme.typography.bodySmall,
                                )
                            }
                            Button(
                                onClick = {
                                    val host = loginHost.trim()
                                    val port = loginPort.toIntOrNull()?.coerceIn(1, 65535) ?: 8728
                                    val user = loginUser.trim().ifEmpty { "admin" }
                                    if (host.isEmpty()) {
                                        viewModel.notify("Saisissez une adresse IP valide")
                                        return@Button
                                    }
                                    val sName = loginName.trim().ifEmpty { "MikroTik $host" }
                                    val entity = RouterEntity(
                                        sessionName = sName,
                                        hotspotName = sName,
                                        host = host,
                                        apiPort = port,
                                        username = user,
                                        password = loginPass,
                                    )
                                    if (saveToList) viewModel.saveRouter(entity)
                                    viewModel.connectToRouter(entity)
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .testTag("router_login_connect_button"),
                            ) {
                                Icon(Icons.Rounded.Router, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(8.dp))
                                Text("Se connecter au routeur")
                            }
                        }
                    }
                }

                if (routers.isEmpty()) {
                    item {
                        EmptyStateCard(
                            icon = Icons.Rounded.Router,
                            title = "Aucun routeur enregistré",
                            message = "Connectez-vous ci-dessus ou ajoutez un routeur via le Scanner IP / MNDP.",
                        )
                    }
                } else {
                    item {
                        Text(
                            "Routeurs enregistrés (${routers.size})",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    items(routers, key = { it.id }) { r ->
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(r.sessionName, style = MaterialTheme.typography.titleMedium)
                                    Text(
                                        "${r.host}:${r.apiPort} • ${r.username}",
                                        fontFamily = JetBrainsMono,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Button(
                                    onClick = { viewModel.connectToRouter(r) },
                                    modifier = Modifier.testTag("router_saved_connect_${r.id}"),
                                ) {
                                    Text("Connecter")
                                }
                            }
                        }
                    }
                }
            }
            return@Column
        }

        if (state.isConnecting) {
            Column(
                modifier = Modifier.fillMaxSize(),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                CircularProgressIndicator()
                Spacer(Modifier.height(12.dp))
                Text("Connexion à ${state.selectedRouter.host}:${state.selectedRouter.apiPort}…")
            }
            return@Column
        }

        val tabs = listOf("Tableau", "DHCP", "Hotspot", "Actifs", "PPP / PPPoE", "Audit", "Console")
        PrimaryScrollableTabRow(selectedTabIndex = tab, edgePadding = 12.dp) {
            tabs.forEachIndexed { idx, label ->
                Tab(
                    selected = tab == idx,
                    onClick = {
                        tab = idx
                        page = 0
                    },
                    text = { Text(label) },
                    modifier = Modifier.testTag("router_tab_$idx"),
                )
            }
        }

        when (tab) {
            // 0. Dashboard & Interface Status Monitoring
            0 -> {
                val diag = state.diagnostic
                val cpuPct = diag?.cpuLoad?.filter(Char::isDigit)?.toIntOrNull()?.coerceIn(0, 100) ?: 0
                val totalMem = diag?.totalMemoryBytes ?: 0L
                val usedMem = if (diag != null && totalMem > 0L) (totalMem - diag.freeMemoryBytes).coerceAtLeast(0L) else 0L
                val ramPct = if (totalMem > 0L) ((usedMem * 100) / totalMem).toInt().coerceIn(0, 100) else 0
                val upIfaces = diag?.interfaces?.count { it.running && !it.disabled } ?: 0
                val totalIfaces = diag?.interfaces?.size ?: 0
                val boundLeases = state.dhcpLeases.count { it.status.equals("bound", true) }

                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    if (state.error != null) {
                        item {
                            Surface(color = RoseContainer, shape = RoundedCornerShape(12.dp), modifier = Modifier.fillMaxWidth()) {
                                Text(state.error, color = RoseStatus, style = MaterialTheme.typography.bodySmall, modifier = Modifier.padding(12.dp))
                            }
                        }
                    }

                    // Identity & Health Hero Card
                    item {
                        Surface(
                            shape = RoundedCornerShape(18.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            diag?.identity?.ifBlank { state.selectedRouter.sessionName }
                                                ?: state.selectedRouter.sessionName,
                                            style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                        Text(
                                            "${diag?.boardName ?: "RouterBOARD"} • RouterOS ${diag?.version ?: "—"} (${diag?.architecture ?: "—"})",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    StatusPill(
                                        label = "Connecté",
                                        color = Emerald700,
                                        containerColor = Emerald100,
                                    )
                                }
                                Text(
                                    "Uptime : ${diag?.uptime ?: "—"} • Hôte : ${state.selectedRouter.host}:${state.selectedRouter.apiPort}",
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.labelSmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                                // CPU Bar
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Rounded.Speed, null, modifier = Modifier.size(16.dp), tint = MaterialTheme.colorScheme.primary)
                                            Text("Charge CPU", style = MaterialTheme.typography.labelMedium)
                                        }
                                        Text("$cpuPct %", fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelMedium.copy(fontWeight = FontWeight.Bold))
                                    }
                                    LinearProgressIndicator(
                                        progress = { cpuPct / 100f },
                                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)),
                                        color = when {
                                            cpuPct >= 85 -> RoseStatus
                                            cpuPct >= 60 -> Gold700
                                            else -> Emerald700
                                        },
                                    )
                                }
                                // RAM Bar
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Rounded.Memory, null, modifier = Modifier.size(16.dp), tint = InfoBlue)
                                            Text("Mémoire RAM", style = MaterialTheme.typography.labelMedium)
                                        }
                                        Text(
                                            if (totalMem > 0L) "${formatBytes(usedMem)} / ${formatBytes(totalMem)} ($ramPct %)" else "—",
                                            fontFamily = JetBrainsMono,
                                            style = MaterialTheme.typography.labelSmall,
                                        )
                                    }
                                    LinearProgressIndicator(
                                        progress = { ramPct / 100f },
                                        modifier = Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(99.dp)),
                                        color = InfoBlue,
                                    )
                                }
                            }
                        }
                    }

                    // KPI Grid
                    item {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                StatBox("Interfaces UP", "$upIfaces/$totalIfaces", Emerald700, Modifier.weight(1f))
                                StatBox("Baux DHCP", "$boundLeases/${state.dhcpLeases.size}", InfoBlue, Modifier.weight(1f))
                                StatBox("Hotspot actifs", state.hotspotActive.size.toString(), Gold700, Modifier.weight(1f))
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                StatBox("Comptes HS", state.hotspotUsers.size.toString(), Emerald700, Modifier.weight(1f))
                                StatBox("PPP connectés", state.pppSecrets.count { it.isActive }.toString(), InfoBlue, Modifier.weight(1f))
                                StatBox("Alertes audit", state.auditChecks.count { !it.ok }.toString(), RoseStatus, Modifier.weight(1f))
                            }
                        }
                    }

                    // Interfaces Monitoring Header
                    item {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                        ) {
                            Icon(Icons.Rounded.Cable, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp))
                            Text(
                                "Surveillance des interfaces ($totalIfaces)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                            )
                        }
                    }

                    val ifaces = diag?.interfaces.orEmpty()
                    if (ifaces.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.Cable,
                                title = "Aucune interface remontée",
                                message = "Appuyez sur actualiser pour relire /interface/print.",
                            )
                        }
                    } else {
                        items(ifaces, key = { it.name }) { iface ->
                            val (statusLabel, fg, bg) = when {
                                iface.disabled -> Triple("Désactivée", RoseStatus, RoseContainer)
                                iface.running -> Triple("UP", Emerald700, Emerald100)
                                else -> Triple("OFF", Gold700, Gold100)
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                iface.name,
                                                fontFamily = JetBrainsMono,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            )
                                            Text(
                                                "${iface.type}${if (iface.macAddress.isNotBlank()) " • ${iface.macAddress}" else ""}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        StatusPill(label = statusLabel, color = fg, containerColor = bg)
                                    }
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Rounded.ArrowDownward, "Rx", tint = Emerald700, modifier = Modifier.size(14.dp))
                                            Text(
                                                "Rx : ${formatBytes(iface.rxBytes)}",
                                                fontFamily = JetBrainsMono,
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Icon(Icons.Rounded.ArrowUpward, "Tx", tint = InfoBlue, modifier = Modifier.size(14.dp))
                                            Text(
                                                "Tx : ${formatBytes(iface.txBytes)}",
                                                fontFamily = JetBrainsMono,
                                                style = MaterialTheme.typography.labelSmall,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 1. Active DHCP Leases
            1 -> {
                val filteredLeases = state.dhcpLeases.filter { l ->
                    dhcpSearch.isBlank() ||
                        l.address.contains(dhcpSearch, true) ||
                        l.macAddress.contains(dhcpSearch, true) ||
                        l.hostName.contains(dhcpSearch, true) ||
                        l.server.contains(dhcpSearch, true) ||
                        l.comment.contains(dhcpSearch, true)
                }
                val boundCount = state.dhcpLeases.count { it.status.equals("bound", true) }
                val staticCount = state.dhcpLeases.count { !it.dynamic }

                LazyColumn(
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StatBox("Total baux", state.dhcpLeases.size.toString(), MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                            StatBox("Bound", boundCount.toString(), Emerald700, Modifier.weight(1f))
                            StatBox("Statiques", staticCount.toString(), InfoBlue, Modifier.weight(1f))
                        }
                    }
                    item {
                        OutlinedTextField(
                            value = dhcpSearch,
                            onValueChange = { dhcpSearch = it },
                            label = { Text("Filtrer IP, MAC ou hôte (${filteredLeases.size})") },
                            leadingIcon = { Icon(Icons.Rounded.Search, null) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("dhcp_search_input"),
                        )
                    }
                    if (filteredLeases.isEmpty()) {
                        item {
                            EmptyStateCard(
                                icon = Icons.Rounded.Devices,
                                title = "Aucun bail DHCP trouvé",
                                message = if (state.dhcpLeases.isEmpty()) {
                                    "Aucun appareil n’a encore reçu d’adresse DHCP sur ce routeur."
                                } else {
                                    "Aucun bail ne correspond au filtre « $dhcpSearch »."
                                },
                            )
                        }
                    } else {
                        items(filteredLeases, key = { it.id.ifEmpty { it.address + it.macAddress } }) { lease ->
                            val (lbl, fg, bg) = when {
                                lease.status.equals("bound", true) -> Triple("bound", Emerald700, Emerald100)
                                lease.status.equals("waiting", true) -> Triple("waiting", Gold700, Gold100)
                                !lease.dynamic -> Triple("statique", InfoBlue, InfoBlueContainer)
                                else -> Triple(lease.status.ifBlank { "actif" }, Gold700, Gold100)
                            }
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text(
                                                lease.address.ifBlank { "—" },
                                                fontFamily = JetBrainsMono,
                                                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                            )
                                            Text(
                                                lease.hostName.ifBlank { "Appareil sans nom" },
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurface,
                                                maxLines = 1,
                                                overflow = TextOverflow.Ellipsis,
                                            )
                                        }
                                        StatusPill(label = lbl, color = fg, containerColor = bg)
                                    }
                                    Text(
                                        "MAC : ${lease.macAddress} • Serveur : ${lease.server.ifBlank { "—" }}",
                                        fontFamily = JetBrainsMono,
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        Text(
                                            buildString {
                                                append(if (lease.dynamic) "Dynamique" else "Statique")
                                                if (lease.expiresAfter.isNotBlank()) append(" • Exp : ${lease.expiresAfter}")
                                            },
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                        if (lease.address.isNotBlank()) {
                                            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                                TextButton(onClick = { onPingIp(lease.address) }) {
                                                    Icon(Icons.Rounded.NetworkPing, null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Ping")
                                                }
                                                TextButton(onClick = { onOpenInBrowser("http://${lease.address}") }) {
                                                    Icon(Icons.Rounded.Language, null, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Web")
                                                }
                                            }
                                        }
                                    }
                                    if (lease.comment.isNotBlank()) {
                                        Text(
                                            lease.comment,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.primary,
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 2. Hotspot Users
            2 -> {
                val filtered = state.hotspotUsers.filter {
                    search.isBlank() || it.name.contains(search, true) || it.profile.contains(search, true) || it.comment.contains(search, true)
                }
                val pageSize = 50
                val totalPages = ((filtered.size + pageSize - 1) / pageSize).coerceAtLeast(1)
                val safePage = page.coerceIn(0, totalPages - 1)
                val slice = filtered.drop(safePage * pageSize).take(pageSize)

                LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = search,
                                onValueChange = { search = it; page = 0 },
                                label = { Text("Rechercher (${filtered.size})") },
                                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                            )
                            Button(onClick = { showAddHsDialog = true }, modifier = Modifier.testTag("afrobox_add_hs_user")) {
                                Icon(Icons.Rounded.Add, "Ajouter utilisateur Hotspot")
                            }
                        }
                    }
                    item {
                        Surface(color = MaterialTheme.colorScheme.surfaceVariant, shape = RoundedCornerShape(10.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 10.dp, vertical = 8.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                            ) {
                                Text("Nom", Modifier.width(100.dp), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                Text("Profil", Modifier.width(90.dp), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                Text("Uptime", Modifier.width(70.dp), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                Text("Données", Modifier.width(80.dp), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                                Text("État", Modifier.width(64.dp), style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                    items(slice, key = { it.id.ifEmpty { it.name } }) { u ->
                        Surface(
                            shape = RoundedCornerShape(12.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(Modifier.padding(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(u.name, Modifier.width(100.dp), fontFamily = JetBrainsMono, style = MaterialTheme.typography.bodySmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                    Text(u.profile, Modifier.width(90.dp), style = MaterialTheme.typography.bodySmall, maxLines = 1)
                                    Text(u.uptime, Modifier.width(70.dp), style = MaterialTheme.typography.bodySmall)
                                    Text(formatBytes(u.bytesIn + u.bytesOut), Modifier.width(80.dp), style = MaterialTheme.typography.bodySmall)
                                    StatusPill(
                                        label = if (u.disabled) "Off" else "On",
                                        color = if (u.disabled) RoseStatus else Emerald700,
                                        containerColor = if (u.disabled) RoseContainer else Emerald100,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.End, modifier = Modifier.fillMaxWidth()) {
                                    TextButton(onClick = { viewModel.toggleHotspotUser(u) }) {
                                        Text(if (u.disabled) "Activer" else "Désactiver")
                                    }
                                    TextButton(onClick = { viewModel.deleteHotspotUser(u) }) {
                                        Text("Supprimer", color = RoseStatus)
                                    }
                                }
                            }
                        }
                    }
                    if (totalPages > 1) {
                        item {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(onClick = { page = (safePage - 1).coerceAtLeast(0) }, enabled = safePage > 0) { Text("Préc.") }
                                Text("Page ${safePage + 1}/$totalPages", style = MaterialTheme.typography.labelMedium)
                                OutlinedButton(onClick = { page = (safePage + 1).coerceAtMost(totalPages - 1) }, enabled = safePage < totalPages - 1) { Text("Suiv.") }
                            }
                        }
                    }
                }
            }

            // 3. Hotspot Active Sessions
            3 -> {
                LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (state.hotspotActive.isEmpty()) {
                        item { EmptyStateCard(Icons.Rounded.Router, "Aucune session active", "Aucun client Hotspot connecté actuellement.") }
                    } else {
                        items(state.hotspotActive, key = { it.id.ifEmpty { it.user + it.address } }) { s ->
                            Surface(
                                shape = RoundedCornerShape(14.dp),
                                color = MaterialTheme.colorScheme.surface,
                                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            ) {
                                Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(s.user, style = MaterialTheme.typography.titleSmall, fontFamily = JetBrainsMono)
                                        Text("${s.address} • ${s.macAddress}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text("Uptime ${s.uptime} • ${formatBytes(s.bytesIn + s.bytesOut)}", style = MaterialTheme.typography.labelSmall)
                                    }
                                    IconButton(onClick = { viewModel.kickHotspotActive(s) }) {
                                        Icon(Icons.Rounded.LinkOff, "Déconnecter", tint = RoseStatus)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 4. PPP / PPPoE Session & Quota Manager
            4 -> {
                val activeSessions = state.pppActiveSessions
                val secretByName = state.pppSecrets.associateBy { it.name }
                val totalTrafficBytes = activeSessions.sumOf { it.totalBytes }
                val quotaAlerts = activeSessions.count { s ->
                    val qBytes = secretByName[s.name]?.quotaBytes ?: 0L
                    qBytes > 0L && (s.totalBytes.toDouble() / qBytes.toDouble()) >= 0.85
                }
                val expiredCount = state.pppSecrets.count { it.isExpired }
                val disabledCount = state.pppSecrets.count { it.disabled }

                LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            StatBox("Actifs", activeSessions.size.toString(), Emerald700, Modifier.weight(1f))
                            StatBox("Trafic", formatBytes(totalTrafficBytes), InfoBlue, Modifier.weight(1f))
                            StatBox("Alerte Q.", quotaAlerts.toString(), Gold700, Modifier.weight(1f))
                            StatBox("Expirés", expiredCount.toString(), RoseStatus, Modifier.weight(1f))
                        }
                    }
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            FilterChip(
                                selected = pppSubTab == 0,
                                onClick = { pppSubTab = 0 },
                                label = { Text("Sessions actives (${activeSessions.size})") },
                                modifier = Modifier.testTag("ppp_subtab_sessions"),
                            )
                            FilterChip(
                                selected = pppSubTab == 1,
                                onClick = { pppSubTab = 1 },
                                label = { Text("Comptes & Quotas (${state.pppSecrets.size})") },
                                modifier = Modifier.testTag("ppp_subtab_accounts"),
                            )
                            FilterChip(
                                selected = pppSubTab == 2,
                                onClick = { pppSubTab = 2 },
                                label = { Text("Serveurs (${state.pppoeServers.size})") },
                                modifier = Modifier.testTag("ppp_subtab_servers"),
                            )
                        }
                    }
                    item {
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            OutlinedTextField(
                                value = pppSearch,
                                onValueChange = { pppSearch = it },
                                label = { Text("Filtrer client PPP / IP / MAC") },
                                leadingIcon = { Icon(Icons.Rounded.Search, null) },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("ppp_search_input"),
                            )
                            OutlinedButton(
                                onClick = { viewModel.analyzePppWithAi() },
                                modifier = Modifier.testTag("ppp_ai_analyze_button"),
                            ) {
                                Icon(Icons.Rounded.AutoAwesome, "Analyse IA", modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("IA")
                            }
                        }
                    }

                    when (pppSubTab) {
                        // Active PPP / PPPoE Sessions
                        0 -> {
                            val filtered = activeSessions.filter { s ->
                                pppSearch.isBlank() ||
                                    s.name.contains(pppSearch, true) ||
                                    s.address.contains(pppSearch, true) ||
                                    s.callerId.contains(pppSearch, true) ||
                                    s.service.contains(pppSearch, true)
                            }
                            if (filtered.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        icon = Icons.Rounded.Cable,
                                        title = "Aucune session PPP active",
                                        message = if (activeSessions.isEmpty()) {
                                            "Aucun client PPP/PPPoE n’est connecté actuellement sur ce routeur."
                                        } else {
                                            "Aucune session ne correspond à « $pppSearch »."
                                        },
                                    )
                                }
                            } else {
                                items(filtered, key = { it.id.ifEmpty { it.name + it.address } }) { s ->
                                    val sec = secretByName[s.name]
                                    val quotaGb = sec?.quotaGb ?: 0.0
                                    val quotaBytes = sec?.quotaBytes ?: 0L
                                    val usedRatio = if (quotaBytes > 0L) (s.totalBytes.toDouble() / quotaBytes.toDouble()).toFloat() else 0f
                                    val pct = (usedRatio * 100).toInt().coerceAtLeast(0)
                                    val (qLabel, qColor, qBg) = when {
                                        quotaBytes > 0L && usedRatio >= 1f -> Triple("Quota dépassé ($pct%)", RoseStatus, RoseContainer)
                                        quotaBytes > 0L && usedRatio >= 0.85f -> Triple("Alerte $pct%", Gold700, Gold100)
                                        else -> Triple(s.service.uppercase(), Emerald700, Emerald100)
                                    }
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.fillMaxWidth()) {
                                                Column(Modifier.weight(1f)) {
                                                    Text(
                                                        s.name,
                                                        fontFamily = JetBrainsMono,
                                                        style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold),
                                                    )
                                                    Text(
                                                        "${s.address.ifBlank { "—" }} • ${s.callerId.ifBlank { "—" }}",
                                                        fontFamily = JetBrainsMono,
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        maxLines = 1,
                                                        overflow = TextOverflow.Ellipsis,
                                                    )
                                                }
                                                StatusPill(qLabel, qColor, qBg)
                                            }
                                            Row(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                                Text("Uptime : ${s.uptime}", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Icon(Icons.Rounded.ArrowDownward, "Rx", tint = Emerald700, modifier = Modifier.size(13.dp))
                                                    Text(formatBytes(s.bytesIn), fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelSmall)
                                                }
                                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
                                                    Icon(Icons.Rounded.ArrowUpward, "Tx", tint = InfoBlue, modifier = Modifier.size(13.dp))
                                                    Text(formatBytes(s.bytesOut), fontFamily = JetBrainsMono, style = MaterialTheme.typography.labelSmall)
                                                }
                                            }
                                            if (quotaGb > 0.0) {
                                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                                        Text("Quota utilisé", style = MaterialTheme.typography.labelSmall)
                                                        Text(
                                                            "${formatBytes(s.totalBytes)} / ${if (quotaGb % 1.0 == 0.0) quotaGb.toInt() else quotaGb} Go ($pct%)",
                                                            fontFamily = JetBrainsMono,
                                                            style = MaterialTheme.typography.labelSmall.copy(fontWeight = FontWeight.Bold),
                                                        )
                                                    }
                                                    LinearProgressIndicator(
                                                        progress = { usedRatio.coerceIn(0f, 1f) },
                                                        modifier = Modifier.fillMaxWidth().height(7.dp).clip(RoundedCornerShape(99.dp)),
                                                        color = when {
                                                            usedRatio >= 1f -> RoseStatus
                                                            usedRatio >= 0.85f -> Gold700
                                                            else -> Emerald700
                                                        },
                                                    )
                                                }
                                            }
                                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                                                if (s.address.isNotBlank()) {
                                                    TextButton(onClick = { onPingIp(s.address) }) {
                                                        Icon(Icons.Rounded.NetworkPing, null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Ping")
                                                    }
                                                }
                                                if (sec != null) {
                                                    TextButton(onClick = { quotaDialogTarget = sec }) {
                                                        Icon(Icons.Rounded.DataUsage, null, modifier = Modifier.size(16.dp))
                                                        Spacer(Modifier.width(4.dp))
                                                        Text("Quota")
                                                    }
                                                }
                                                TextButton(onClick = { viewModel.kickPppSession(s) }) {
                                                    Icon(Icons.Rounded.LinkOff, null, tint = RoseStatus, modifier = Modifier.size(16.dp))
                                                    Spacer(Modifier.width(4.dp))
                                                    Text("Couper", color = RoseStatus)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // Accounts & Quotas
                        1 -> {
                            item {
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                    ) {
                                        Column(Modifier.weight(1f)) {
                                            Text("Expiration auto par le routeur", style = MaterialTheme.typography.labelLarge)
                                            Text("Tâche afro-ppp-expire • $disabledCount suspendu(s)", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Switch(
                                            checked = state.hasPppAutoExpire,
                                            onCheckedChange = { viewModel.toggleAutoExpireScheduler(it) },
                                        )
                                    }
                                }
                            }
                            item {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(onClick = { showAddPppDialog = true }, modifier = Modifier.weight(1f).testTag("ppp_add_secret_button")) {
                                        Icon(Icons.Rounded.Add, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Nouvel abonné")
                                    }
                                    OutlinedButton(onClick = { viewModel.suspendAllExpiredPpp() }, modifier = Modifier.weight(1f)) {
                                        Text("Suspendre expirés", maxLines = 1)
                                    }
                                }
                            }
                            val filteredSecrets = state.pppSecrets.filter { p ->
                                pppSearch.isBlank() ||
                                    p.name.contains(pppSearch, true) ||
                                    p.profile.contains(pppSearch, true) ||
                                    p.comment.contains(pppSearch, true)
                            }
                            items(filteredSecrets, key = { it.id.ifEmpty { it.name } }) { p ->
                                val live = activeSessions.firstOrNull { it.name == p.name }
                                val usedBytes = live?.totalBytes ?: 0L
                                val ratio = if (p.quotaBytes > 0L) (usedBytes.toDouble() / p.quotaBytes.toDouble()).toFloat() else 0f
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    color = MaterialTheme.colorScheme.surface,
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                ) {
                                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(p.name, style = MaterialTheme.typography.titleSmall, fontFamily = JetBrainsMono)
                                                Text("Profil : ${p.profile} • ${p.service}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                                if (p.expireDate.isNotBlank()) {
                                                    Text("Exp : ${p.expireDate}${if (p.autoExpire) " (Auto)" else ""}", style = MaterialTheme.typography.labelSmall, color = if (p.isExpired) RoseStatus else Emerald700)
                                                }
                                                if (p.quotaGb > 0.0) {
                                                    Text(
                                                        "Quota : ${formatBytes(usedBytes)} / ${if (p.quotaGb % 1.0 == 0.0) p.quotaGb.toInt() else p.quotaGb} Go",
                                                        fontFamily = JetBrainsMono,
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = if (ratio >= 1f) RoseStatus else InfoBlue,
                                                    )
                                                }
                                            }
                                            StatusPill(
                                                label = when {
                                                    p.disabled -> "Suspendu"
                                                    p.isExpired -> "Expiré"
                                                    p.isActive -> "Connecté"
                                                    else -> "Hors ligne"
                                                },
                                                color = when {
                                                    p.disabled || p.isExpired -> RoseStatus
                                                    p.isActive -> Emerald700
                                                    else -> Gold700
                                                },
                                                containerColor = when {
                                                    p.disabled || p.isExpired -> RoseContainer
                                                    p.isActive -> Emerald100
                                                    else -> Gold100
                                                },
                                            )
                                        }
                                        if (p.quotaGb > 0.0 && live != null) {
                                            LinearProgressIndicator(
                                                progress = { ratio.coerceIn(0f, 1f) },
                                                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(99.dp)),
                                                color = when {
                                                    ratio >= 1f -> RoseStatus
                                                    ratio >= 0.85f -> Gold700
                                                    else -> InfoBlue
                                                },
                                            )
                                        }
                                        Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.CenterVertically) {
                                            TextButton(onClick = { viewModel.renewPpp30Days(p) }) {
                                                Icon(Icons.Rounded.Update, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text("+30 j")
                                            }
                                            TextButton(onClick = { quotaDialogTarget = p }) {
                                                Icon(Icons.Rounded.DataUsage, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text("Quota")
                                            }
                                            TextButton(onClick = { viewModel.suspendPppSecret(p, !p.disabled) }) {
                                                Icon(if (p.disabled) Icons.Rounded.PlayCircle else Icons.Rounded.PauseCircle, null, modifier = Modifier.size(16.dp))
                                                Spacer(Modifier.width(3.dp))
                                                Text(if (p.disabled) "Activer" else "Stop")
                                            }
                                            if (p.phone.isNotBlank()) {
                                                IconButton(onClick = {
                                                    val msg = Uri.encode("Bonjour, votre abonnement PPPoE (${p.name}) arrive à échéance le ${p.expireDate}. Merci de renouveler. AESOLTEC AFRIQUE.")
                                                    runCatching {
                                                        context.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/${p.phone.replace("+", "")}?text=$msg")))
                                                    }
                                                }) {
                                                    Icon(Icons.Rounded.Message, "Rappel WhatsApp", tint = Emerald700)
                                                }
                                            }
                                            IconButton(onClick = { viewModel.deletePppSecret(p) }) {
                                                Icon(Icons.Rounded.Delete, "Supprimer", tint = RoseStatus)
                                            }
                                        }
                                    }
                                }
                            }
                        }

                        // PPPoE Servers
                        2 -> {
                            if (state.pppoeServers.isEmpty()) {
                                item {
                                    EmptyStateCard(
                                        icon = Icons.Rounded.Router,
                                        title = "Aucun serveur PPPoE",
                                        message = "Configurez un serveur PPPoE via l’assistant MikroTik ou WinBox.",
                                    )
                                }
                            } else {
                                items(state.pppoeServers, key = { it.id.ifEmpty { it.serviceName + it.iface } }) { srv ->
                                    Surface(
                                        shape = RoundedCornerShape(14.dp),
                                        color = MaterialTheme.colorScheme.surface,
                                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Row(Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Column(Modifier.weight(1f)) {
                                                Text(srv.serviceName.ifBlank { "service-pppoe" }, style = MaterialTheme.typography.titleSmall, fontFamily = JetBrainsMono)
                                                Text("Interface : ${srv.iface} • Profil : ${srv.defaultProfile}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                            StatusPill(
                                                label = if (srv.disabled) "Désactivé" else "Actif",
                                                color = if (srv.disabled) RoseStatus else Emerald700,
                                                containerColor = if (srv.disabled) RoseContainer else Emerald100,
                                            )
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 5. Audit
            5 -> {
                LazyColumn(contentPadding = PaddingValues(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(state.auditChecks) { chk ->
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Icon(
                                    imageVector = when {
                                        chk.ok -> Icons.Rounded.CheckCircle
                                        chk.isWarning -> Icons.Rounded.Warning
                                        else -> Icons.Rounded.Error
                                    },
                                    contentDescription = null,
                                    tint = when {
                                        chk.ok -> Emerald700
                                        chk.isWarning -> Gold700
                                        else -> RoseStatus
                                    },
                                )
                                Column {
                                    Text(chk.label, style = MaterialTheme.typography.titleSmall)
                                    Text(chk.detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }

            // 6. API Console
            6 -> {
                Column(Modifier.fillMaxSize().padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = consoleCmd,
                            onValueChange = { consoleCmd = it },
                            label = { Text("Commande API RouterOS") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                        )
                        Button(onClick = { viewModel.runConsoleCommand(consoleCmd) }) {
                            Icon(Icons.Rounded.Send, "Exécuter")
                        }
                    }
                    Surface(
                        color = Color(0xFF0F1E17),
                        shape = RoundedCornerShape(14.dp),
                        modifier = Modifier.fillMaxWidth().weight(1f),
                    ) {
                        LazyColumn(contentPadding = PaddingValues(12.dp)) {
                            item {
                                Text(
                                    state.consoleOutput.ifBlank {
                                        "Exemples :\n/system/resource/print\n/ip/address/print\n/ip/dhcp-server/lease/print\n/interface/print"
                                    },
                                    fontFamily = JetBrainsMono,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color(0xFFD9F3E6),
                                )
                            }
                        }
                    }
                }
            }
        }
    }

    if (showAddHsDialog) {
        var name by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        var profile by remember { mutableStateOf(state.hotspotProfiles.firstOrNull() ?: "default") }
        var limit by remember { mutableStateOf("1h") }
        AlertDialog(
            onDismissRequest = { showAddHsDialog = false },
            title = { Text("Nouvel utilisateur Hotspot") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Code / Utilisateur") }, singleLine = true)
                    OutlinedTextField(pass, { pass = it }, label = { Text("Mot de passe (vide = identique)") }, singleLine = true)
                    OutlinedTextField(profile, { profile = it }, label = { Text("Profil") }, singleLine = true)
                    OutlinedTextField(limit, { limit = it }, label = { Text("Limite temps (ex: 1h, 1d)") }, singleLine = true)
                }
            },
            dismissButton = { TextButton(onClick = { showAddHsDialog = false }) { Text("Annuler") } },
            confirmButton = {
                Button(onClick = {
                    val u = name.trim()
                    if (u.isNotEmpty()) viewModel.addHotspotUser(u, pass.ifBlank { u }, profile.trim(), limit.trim(), "AfroWebServ")
                    showAddHsDialog = false
                }) { Text("Créer") }
            },
        )
    }

    if (showAddPppDialog) {
        var name by remember { mutableStateOf("") }
        var pass by remember { mutableStateOf("") }
        var profile by remember { mutableStateOf(state.pppProfiles.firstOrNull()?.name ?: "default") }
        var exp by remember { mutableStateOf("") }
        var phone by remember { mutableStateOf("") }
        var quotaText by remember { mutableStateOf("") }
        var autoExp by remember { mutableStateOf(false) }
        AlertDialog(
            onDismissRequest = { showAddPppDialog = false },
            title = { Text("Nouvel abonné PPP / PPPoE") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(name, { name = it }, label = { Text("Identifiant") }, singleLine = true)
                    OutlinedTextField(pass, { pass = it }, label = { Text("Mot de passe") }, singleLine = true)
                    OutlinedTextField(profile, { profile = it }, label = { Text("Profil PPP") }, singleLine = true)
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedTextField(exp, { exp = it }, label = { Text("Expiration (AAAA-MM-JJ)") }, singleLine = true, modifier = Modifier.weight(1.3f))
                        OutlinedTextField(
                            quotaText,
                            { quotaText = it.filter { c -> c.isDigit() || c == '.' } },
                            label = { Text("Quota Go") },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                            modifier = Modifier.weight(0.9f),
                        )
                    }
                    OutlinedTextField(phone, { phone = it }, label = { Text("Téléphone WhatsApp") }, singleLine = true)
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Checkbox(checked = autoExp, onCheckedChange = { autoExp = it })
                        Text("Expiration automatique par le routeur", style = MaterialTheme.typography.bodySmall)
                    }
                }
            },
            dismissButton = { TextButton(onClick = { showAddPppDialog = false }) { Text("Annuler") } },
            confirmButton = {
                Button(onClick = {
                    val q = quotaText.toDoubleOrNull() ?: 0.0
                    if (name.isNotBlank()) viewModel.addPppSecret(name.trim(), pass, profile.trim(), exp.trim(), phone.trim(), autoExp, "", q)
                    showAddPppDialog = false
                }) { Text("Créer") }
            },
        )
    }

    quotaDialogTarget?.let { target ->
        var qInput by remember(target.id) { mutableStateOf(if (target.quotaGb > 0.0) target.quotaGb.toString().removeSuffix(".0") else "") }
        AlertDialog(
            onDismissRequest = { quotaDialogTarget = null },
            title = { Text("Quota de ${target.name}") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Définissez le volume mensuel en Go (stocké dans le commentaire RouterOS QUOTA:X). Laissez vide ou 0 pour illimité.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedTextField(
                        value = qInput,
                        onValueChange = { qInput = it.filter { c -> c.isDigit() || c == '.' } },
                        label = { Text("Quota (Go)") },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                        modifier = Modifier.fillMaxWidth().testTag("ppp_quota_input"),
                    )
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf("10", "30", "50", "100").forEach { preset ->
                            FilterChip(
                                selected = qInput == preset,
                                onClick = { qInput = preset },
                                label = { Text("${preset}G") },
                            )
                        }
                    }
                }
            },
            dismissButton = { TextButton(onClick = { quotaDialogTarget = null }) { Text("Annuler") } },
            confirmButton = {
                Button(onClick = {
                    viewModel.updatePppQuota(target, qInput.toDoubleOrNull() ?: 0.0)
                    quotaDialogTarget = null
                }) { Text("Enregistrer") }
            },
        )
    }
}

@Composable
private fun StatBox(label: String, value: String, color: Color, modifier: Modifier) {
    Surface(
        modifier = modifier,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
    ) {
        Column(modifier = Modifier.padding(10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), color = color)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}
