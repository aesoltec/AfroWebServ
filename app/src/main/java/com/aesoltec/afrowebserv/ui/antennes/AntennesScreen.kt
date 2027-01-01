package com.aesoltec.afrowebserv.ui.antennes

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.GraphicEq
import androidx.compose.material.icons.filled.Router
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.network.AntennaAlignmentEngine
import com.aesoltec.afrowebserv.data.network.AntennaBrand
import com.aesoltec.afrowebserv.data.network.AntennaEngine
import com.aesoltec.afrowebserv.data.network.DiscoveredAntenna
import com.aesoltec.afrowebserv.data.network.FleetItem
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.SnmpClient
import com.aesoltec.afrowebserv.data.network.SnmpConfig
import com.aesoltec.afrowebserv.data.routeros.RouterOsApiClient
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AntennesScreen(
    onNavigateBack: () -> Unit,
    onOpenWeb: (String) -> Unit,
    onOpenAlignmentDiagnostics: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val engine = remember { AntennaEngine(context) }

    var isDetecting by remember { mutableStateOf(false) }
    var detectedList by remember { mutableStateOf<List<DiscoveredAntenna>>(emptyList()) }
    var showDetectedDialog by remember { mutableStateOf(false) }

    var isCheckingFleet by remember { mutableStateOf(false) }
    var fleetList by remember { mutableStateOf<List<FleetItem>>(emptyList()) }
    var showFleetDialog by remember { mutableStateOf(false) }

    var selectedBrandForConnect by remember { mutableStateOf<AntennaBrand?>(null) }
    var showMikrotikApDialog by remember { mutableStateOf(false) }
    var apResultScript by remember { mutableStateOf<String?>(null) }

    var isReadingRadio by remember { mutableStateOf(false) }
    var radioReport by remember { mutableStateOf<String?>(null) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Antennes & Points d'accès", fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_antennes_back")) {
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
        modifier = modifier.testTag("antennes_screen")
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // Action 1: Détecter
            item {
                Button(
                    onClick = {
                        isDetecting = true
                        scope.launch {
                            detectedList = engine.detectAntennas()
                            isDetecting = false
                            showDetectedDialog = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF1565C0)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("btn_detect_antennas")
                ) {
                    if (isDetecting) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Détection multi-marques (MNDP, Ubiquiti, HTTP/S)…")
                    } else {
                        Icon(Icons.Default.Search, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Détecter les antennes du réseau", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }

            // Action 2: Mon parc d'antennes
            item {
                Button(
                    onClick = {
                        isCheckingFleet = true
                        scope.launch {
                            fleetList = engine.getFleet()
                            isCheckingFleet = false
                            showFleetDialog = true
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF6A1B9A)),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("btn_fleet_antennas")
                ) {
                    if (isCheckingFleet) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Vérification de l'état en ligne…")
                    } else {
                        Icon(Icons.AutoMirrored.Filled.List, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Mon parc d'antennes (état en ligne)", fontWeight = FontWeight.Bold, fontSize = 15.sp)
                    }
                }
            }

            // Action 3: Alignement Radio Live Multi-marques (Wi-Fi Appareil / SNMP / MikroTik)
            item {
                Button(
                    onClick = {
                        isReadingRadio = true
                        scope.launch {
                            val sb = StringBuilder()
                            val wifi = AntennaAlignmentEngine.readDeviceWifiSignal(context)
                            if (wifi != null) {
                                sb.append("Wi-Fi Appareil (${wifi.targetName}) :\n")
                                sb.append("BSSID: ${wifi.macOrBssid} · ${wifi.channelInfo}\n")
                                sb.append("Signal: ${wifi.rssiDbm} dBm (${wifi.quality.label}) · Débit: ${wifi.txRate}\n\n")
                            }

                            val repo = MikhmonRepository(context)
                            val sites = repo.getSites().filter { it.ip.isNotBlank() }
                            val target = sites.firstOrNull { it.id == repo.getSelectedSiteId() } ?: sites.firstOrNull()
                            if (target != null) {
                                val client = RouterOsApiClient.forSite(target, timeoutMs = 2600)
                                if (client.connectAndLogin(target.user, target.pass)) {
                                    val classic = client.queryMaps("/interface/wireless/registration-table/print")
                                    val wifiV7 = if (classic.isEmpty()) client.queryMaps("/interface/wifi/registration-table/print") else emptyList()
                                    val rows = classic.ifEmpty { wifiV7 }
                                    if (rows.isEmpty()) {
                                        sb.append("${target.name} (${target.ip}) : aucune station radio dans registration-table.")
                                    } else {
                                        sb.append("${target.name} (${rows.size} liaison(s) radio) :\n\n")
                                        sb.append(
                                            rows.take(20).joinToString("\n\n") { m ->
                                                val mac = m["mac-address"] ?: "?"
                                                val sig = m["signal-strength"] ?: m["signal"] ?: "—"
                                                val snr = m["signal-to-noise"] ?: "—"
                                                val txCcq = m["tx-ccq"] ?: m["ccq"] ?: "—"
                                                val txRate = m["tx-rate"] ?: "—"
                                                val rxRate = m["rx-rate"] ?: "—"
                                                "MAC: $mac\nSignal: $sig | SNR: $snr dB | CCQ: $txCcq%\nTX/RX: $txRate / $rxRate"
                                            }
                                        )
                                    }
                                } else {
                                    val gw = target.ip
                                    val snmp = SnmpClient.pollRouter(SnmpConfig(gw, 161, "public", 1400))
                                    if (snmp.reachable) {
                                        sb.append("SNMP ${snmp.sysName} ($gw) : ${snmp.sysDescr.take(70)} · Uptime ${snmp.formattedUptime()}")
                                    } else {
                                        sb.append("${target.name} (${target.ip}) non joignable via API/SNMP.")
                                    }
                                }
                                client.close()
                            } else {
                                val gw = NetsUtil.getSuggestedRouterIp().orEmpty()
                                if (gw.isNotBlank()) {
                                    val snmp = SnmpClient.pollRouter(SnmpConfig(gw, 161, "public", 1200))
                                    if (snmp.reachable) {
                                        sb.append("Passerelle SNMP ($gw) : ${snmp.sysName} · ${snmp.interfaces.count { it.operUp }} port(s) UP")
                                    }
                                }
                            }

                            radioReport = sb.toString().trim().ifEmpty {
                                "Connectez-vous en Wi-Fi ou configurez un équipement avec IP pour lire la télémétrie radio."
                            }
                            isReadingRadio = false
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("btn_radio_align_monitor")
                ) {
                    if (isReadingRadio) {
                        CircularProgressIndicator(color = Color.White, modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(10.dp))
                        Text("Lecture Signal / CCQ / SNR…")
                    } else {
                        Icon(Icons.Default.Router, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Alignement Radio Live (Signal / SNR / CCQ)", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                    }
                }
            }

            // Action 4: Diagnostic Signal, Bip Acoustique & Journal d'Alignement
            item {
                Button(
                    onClick = onOpenAlignmentDiagnostics,
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGoldSecondary),
                    shape = RoundedCornerShape(16.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 56.dp).testTag("btn_open_alignment_diagnostics")
                ) {
                    Icon(Icons.Default.GraphicEq, contentDescription = null, modifier = Modifier.size(20.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Oscilloscope Signal Canvas, Bip Audio & Journal", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                }
            }

            item {
                Text(
                    text = "Guides de Configuration par Marque",
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold,
                    color = AfroTextInk,
                    modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
                )
            }

            // Brands list
            items(engine.brands, key = { it.name }) { brand ->
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = androidx.compose.foundation.BorderStroke(1.dp, AfroOutline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = brand.name,
                                fontSize = 18.sp,
                                fontWeight = FontWeight.Bold,
                                color = AfroGreenPrimary
                            )
                            Text(
                                text = brand.defaultIp,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = AfroGoldSecondary
                            )
                        }

                        Spacer(modifier = Modifier.height(6.dp))
                        Text(
                            text = brand.notes,
                            fontSize = 13.sp,
                            color = AfroTextMuted,
                            lineHeight = 18.sp
                        )

                        Spacer(modifier = Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    val url = if (brand.defaultIp.startsWith("http")) brand.defaultIp else "http://${brand.defaultIp}"
                                    onOpenWeb(url)
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("Ouvrir", fontSize = 13.sp)
                            }

                            OutlinedButton(
                                onClick = {
                                    engine.saveToFleet(brand.defaultIp, brand.name)
                                },
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Text("+ Parc", fontSize = 13.sp)
                            }
                        }

                        if (brand.name == "MikroTik") {
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = { showMikrotikApDialog = true },
                                shape = RoundedCornerShape(10.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGoldSecondary),
                                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.Router, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Transformer en Point d'Accès (Config Auto AP)", fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
    }

    // Detected Antennas Dialog
    if (showDetectedDialog) {
        AlertDialog(
            onDismissRequest = { showDetectedDialog = false },
            title = { Text("Antennes détectées (${detectedList.size})") },
            text = {
                if (detectedList.isEmpty()) {
                    Text("Aucune antenne détectée sur le sous-réseau actuel.", fontSize = 14.sp)
                } else {
                    LazyColumn(
                        modifier = Modifier.height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(detectedList) { item ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFF4F8F6)),
                                modifier = Modifier.fillMaxWidth().clickable {
                                    showDetectedDialog = false
                                    val scheme = if (item.info.contains("HTTPS", ignoreCase = true)) "https" else "http"
                                    onOpenWeb("$scheme://${item.ip}")
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(10.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.ip, fontWeight = FontWeight.Bold, color = AfroGreenPrimary)
                                        Text(item.info, fontSize = 12.sp, color = AfroTextInk)
                                    }
                                    IconButton(onClick = {
                                        engine.saveToFleet(item.ip, item.info)
                                    }) {
                                        Icon(
                                            Icons.Default.Add,
                                            contentDescription = "Ajouter ${item.ip} au parc",
                                            tint = AfroGreenPrimary
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showDetectedDialog = false }) {
                    Text("Fermer")
                }
            }
        )
    }

    // Fleet Dialog
    if (showFleetDialog) {
        AlertDialog(
            onDismissRequest = { showFleetDialog = false },
            title = { Text("Mon Parc d'Antennes") },
            text = {
                if (fleetList.isEmpty()) {
                    Text("Aucune antenne enregistrée dans votre parc. Utilisez « Détecter » ou « + Ajouter au parc » pour en ajouter.", fontSize = 14.sp)
                } else {
                    LazyColumn(
                        modifier = Modifier.height(280.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        items(fleetList) { item ->
                            Card(
                                colors = CardDefaults.cardColors(containerColor = Color(0xFFF4F8F6)),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Box(
                                        modifier = Modifier
                                            .size(12.dp)
                                            .clip(CircleShape)
                                            .background(if (item.isOnline) Color(0xFF00C853) else Color(0xFFD50000))
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(item.name, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                                        Text(item.ip, fontSize = 12.sp, color = AfroTextMuted)
                                    }
                                    TextButton(onClick = {
                                        showFleetDialog = false
                                        val scheme = if (item.name.contains("Ubiquiti", true) || item.name.contains("Grandstream", true) || item.name.contains("HTTPS", true)) "https" else "http"
                                        onOpenWeb("$scheme://${item.ip}")
                                    }) {
                                        Text("Ouvrir", fontSize = 12.sp)
                                    }
                                    IconButton(onClick = {
                                        engine.removeFromFleet(item.ip)
                                        fleetList = fleetList.filterNot { it.ip == item.ip }
                                    }) {
                                        Icon(
                                            Icons.Default.DeleteOutline,
                                            contentDescription = "Retirer ${item.ip} du parc",
                                            tint = Color(0xFFB71C1C),
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { showFleetDialog = false }) {
                    Text("Fermer")
                }
            }
        )
    }

    // MikroTik AP Dialog
    if (showMikrotikApDialog) {
        var apName by remember { mutableStateOf("AP-1") }
        var apSsid by remember { mutableStateOf("WIFI-ZONE") }
        var apKey by remember { mutableStateOf("") }
        var apFixedIp by remember { mutableStateOf("10.10.10.2/24") }
        var apGateway by remember { mutableStateOf("10.10.10.1") }

        AlertDialog(
            onDismissRequest = { showMikrotikApDialog = false },
            title = { Text("MikroTik en Point d'Accès") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text("Générer la configuration transparente pour relier ce MikroTik à votre routeur principal :", fontSize = 13.sp)
                    OutlinedTextField(value = apName, onValueChange = { apName = it }, label = { Text("Nom de l'antenne", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true)
                    OutlinedTextField(value = apSsid, onValueChange = { apSsid = it }, label = { Text("SSID Wi-Fi", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true)
                    OutlinedTextField(value = apKey, onValueChange = { apKey = it }, label = { Text("Clé Wi-Fi (vide = ouvert)", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true)
                    OutlinedTextField(value = apFixedIp, onValueChange = { apFixedIp = it }, label = { Text("IP fixe sur le pont", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true)
                    OutlinedTextField(value = apGateway, onValueChange = { apGateway = it }, label = { Text("Passerelle", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true)
                }
            },
            confirmButton = {
                Button(onClick = {
                    apResultScript = engine.generateMikrotikApScript(apName, apSsid, apKey, apFixedIp, apGateway)
                    showMikrotikApDialog = false
                }) {
                    Text("Générer le script")
                }
            },
            dismissButton = {
                TextButton(onClick = { showMikrotikApDialog = false }) {
                    Text("Annuler")
                }
            }
        )
    }

    // Show Generated AP Script
    apResultScript?.let { script ->
        AlertDialog(
            onDismissRequest = { apResultScript = null },
            title = { Text("Script Point d'Accès MikroTik") },
            text = {
                Text(script, fontSize = 12.sp, lineHeight = 16.sp)
            },
            confirmButton = {
                Button(onClick = { apResultScript = null }) {
                    Text("Fermer")
                }
            }
        )
    }

    radioReport?.let { rep ->
        AlertDialog(
            onDismissRequest = { radioReport = null },
            title = { Text("Diagnostic Radio / Signal Live") },
            text = { Text(rep, fontSize = 12.sp, lineHeight = 17.sp) },
            confirmButton = {
                Button(onClick = { radioReport = null }) { Text("Fermer") }
            }
        )
    }
}

