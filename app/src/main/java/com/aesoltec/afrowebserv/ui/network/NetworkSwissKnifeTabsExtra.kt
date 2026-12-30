package com.aesoltec.afrowebserv.ui.network

import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Cable
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.DevicesOther
import androidx.compose.material.icons.filled.ElectricBolt
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.network.LocalSystemNetworkSnapshot
import com.aesoltec.afrowebserv.data.network.MacLookupResult
import com.aesoltec.afrowebserv.data.network.NetworkToolboxEngine
import com.aesoltec.afrowebserv.data.network.PublicIpReport
import com.aesoltec.afrowebserv.data.network.Rj45PinSpec
import com.aesoltec.afrowebserv.data.network.WhoisReport
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldDark
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun MacWhoisPublicIpTab(
    context: Context,
    clipboard: ClipboardManager
) {
    val scope = rememberCoroutineScope()
    var macInput by remember { mutableStateOf("") }
    var macResult by remember { mutableStateOf<MacLookupResult?>(null) }

    var publicIp by remember { mutableStateOf<PublicIpReport?>(null) }
    var isLoadingPublicIp by remember { mutableStateOf(false) }

    var whoisQuery by remember { mutableStateOf("cloudflare.com") }
    var isWhoisLoading by remember { mutableStateOf(false) }
    var whoisReport by remember { mutableStateOf<WhoisReport?>(null) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp)
    ) {
        // Public IP & ASN Card
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Public, contentDescription = null, tint = AfroInfo, modifier = Modifier.size(22.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("IP Publique WAN, ASN & FAI", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    isLoadingPublicIp = true
                                    publicIp = NetworkToolboxEngine.fetchPublicIpInfo()
                                    isLoadingPublicIp = false
                                }
                            },
                            modifier = Modifier.testTag("btn_fetch_public_ip")
                        ) {
                            if (isLoadingPublicIp) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = "Détecter IP publique", modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Détecter")
                        }
                    }

                    val ip = publicIp
                    if (ip == null) {
                        Text(
                            "Interroge votre sortie WAN réelle (IPv4 publique, ASN, FAI, ville/pays).",
                            fontSize = 12.sp,
                            color = AfroTextMuted
                        )
                    } else if (ip.error != null) {
                        Text(ip.error, color = AfroError, fontSize = 12.sp)
                    } else {
                        Surface(
                            color = AfroInfoContainer,
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(ip.ip, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 18.sp, color = AfroInfo)
                                    val loc = listOf(ip.city, ip.region, ip.country).filter { it.isNotBlank() }.joinToString(", ")
                                    if (loc.isNotBlank()) Text(loc, fontSize = 12.sp, color = AfroTextInk)
                                }
                                IconButton(onClick = {
                                    clipboard.setText(AnnotatedString(ip.ip))
                                    Toast.makeText(context, "IP publique copiée", Toast.LENGTH_SHORT).show()
                                }) {
                                    Icon(Icons.Default.ContentCopy, contentDescription = "Copier IP publique", tint = AfroInfo)
                                }
                            }
                        }
                        if (ip.asn.isNotBlank() || ip.isp.isNotBlank()) {
                            Text(
                                "${ip.asn} ${ip.isp}".trim(),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                color = AfroTextInk
                            )
                        }
                        if (ip.timezone.isNotBlank()) {
                            Text("Fuseau : ${ip.timezone}", fontSize = 12.sp, color = AfroTextMuted)
                        }
                    }
                }
            }
        }

        // MAC OUI Lookup & Format Converter
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.DevicesOther, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(22.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Inspecteur MAC & Fabricant OUI", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
                    }
                    OutlinedTextField(
                        value = macInput,
                        onValueChange = {
                            macInput = it
                            macResult = if (it.isNotBlank()) NetworkToolboxEngine.inspectMacAddress(context, it) else null
                        },
                        label = { Text("Adresse MAC ou préfixe OUI") },
                        placeholder = { Text("ex: D4:CA:6D:11:22:33 ou d4ca.6d11.2233") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_mac_oui")
                    )

                    val mac = macResult
                    if (mac != null) {
                        Surface(
                            color = AfroGreenContainer.copy(alpha = 0.45f),
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Text(
                                    text = mac.vendor.ifBlank { "Fabricant inconnu dans oui.txt (OUI ${mac.ouiPrefix})" },
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp,
                                    color = if (mac.vendor.isNotBlank()) AfroGreenPrimary else AfroTextInk
                                )
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SmallTagBadge(
                                        text = if (mac.isLocallyAdministered) "MAC Aléatoire / LAA (Téléphone)" else "MAC Constructeur (UAA)",
                                        color = if (mac.isLocallyAdministered) AfroOrange else AfroSuccess
                                    )
                                    if (mac.isMulticast) {
                                        SmallTagBadge(text = "Multicast", color = AfroPurple)
                                    }
                                }
                                if (mac.isValid) {
                                    Spacer(modifier = Modifier.height(4.dp))
                                    CopyableMonoLine("Standard", mac.colonFormat, context, clipboard)
                                    CopyableMonoLine("Windows", mac.dashFormat, context, clipboard)
                                    CopyableMonoLine("Cisco IOS", mac.ciscoFormat, context, clipboard)
                                    CopyableMonoLine("IPv6 EUI-64", mac.ipv6LinkLocal, context, clipboard)
                                }
                            }
                        }
                    }
                }
            }
        }

        // WHOIS (:43) Lookup
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Text("WHOIS Domaine / IP (Port TCP 43)", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
                    OutlinedTextField(
                        value = whoisQuery,
                        onValueChange = { whoisQuery = it },
                        label = { Text("Nom de domaine ou adresse IP") },
                        placeholder = { Text("ex: exemple.com ou 8.8.8.8") },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_whois_query")
                    )
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf("cloudflare.com", "8.8.8.8", "1.1.1.1").forEach { preset ->
                            FilterChip(
                                selected = whoisQuery == preset,
                                onClick = { whoisQuery = preset },
                                label = { Text(preset, fontSize = 12.sp) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                isWhoisLoading = true
                                whoisReport = NetworkToolboxEngine.queryWhois(whoisQuery)
                                isWhoisLoading = false
                            }
                        },
                        enabled = !isWhoisLoading && whoisQuery.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_run_whois")
                    ) {
                        if (isWhoisLoading) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Interroger WHOIS")
                    }

                    val w = whoisReport
                    if (w != null) {
                        if (w.error != null) {
                            Text(w.error, color = AfroError, fontSize = 12.sp)
                        } else {
                            if (w.serverChain.isNotEmpty()) {
                                Text(
                                    "Serveurs : ${w.serverChain.joinToString(" → ")} (${w.elapsedMs} ms)",
                                    fontSize = 11.sp,
                                    color = AfroInfo
                                )
                            }
                            if (w.summaryFields.isNotEmpty()) {
                                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                    w.summaryFields.forEach { (k, v) ->
                                        Row(modifier = Modifier.fillMaxWidth()) {
                                            Text("$k : ", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = AfroTextMuted, modifier = Modifier.width(110.dp))
                                            Text(v, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = AfroTextInk, modifier = Modifier.weight(1f))
                                        }
                                    }
                                }
                            }
                            Surface(
                                color = Color(0xFF0E1D17),
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text(
                                    text = w.rawResponse.take(3500),
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = Color(0xFFD6F5E8),
                                    modifier = Modifier.padding(10.dp)
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun InterfacesArpTab(
    context: Context,
    clipboard: ClipboardManager
) {
    val scope = rememberCoroutineScope()
    var snapshot by remember { mutableStateOf<LocalSystemNetworkSnapshot?>(null) }
    var isLoading by remember { mutableStateOf(false) }

    fun refresh() {
        scope.launch {
            isLoading = true
            snapshot = NetworkToolboxEngine.collectSystemNetworkSnapshot(context)
            isLoading = false
        }
    }

    LaunchedEffect(Unit) { refresh() }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = Color.White),
                border = BorderStroke(1.dp, AfroOutline)
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text("Pile Réseau Android", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
                            Text(
                                snapshot?.let { "${it.transportSummary} · MAJ ${it.capturedAt}" } ?: "Lecture en cours…",
                                fontSize = 12.sp,
                                color = AfroTextMuted
                            )
                        }
                        OutlinedButton(onClick = { refresh() }, enabled = !isLoading, modifier = Modifier.testTag("btn_refresh_ifaces")) {
                            if (isLoading) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                            } else {
                                Icon(Icons.Default.Refresh, contentDescription = "Actualiser interfaces", modifier = Modifier.size(18.dp))
                            }
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Actualiser")
                        }
                    }

                    val snap = snapshot
                    if (snap != null) {
                        HorizontalDivider(color = AfroOutline)
                        if (snap.activeInterface.isNotBlank()) {
                            CopyableMonoLine("Interface active", snap.activeInterface, context, clipboard)
                        }
                        if (snap.dnsServers.isNotEmpty()) {
                            CopyableMonoLine("Serveurs DNS", snap.dnsServers.joinToString(", "), context, clipboard)
                        }
                        if (snap.wifiLinkSpeedMbps != null || snap.wifiFrequencyMhz != null) {
                            val freqBand = snap.wifiFrequencyMhz?.let { f ->
                                when {
                                    f in 2400..2500 -> "${f} MHz (2.4 GHz)"
                                    f in 4900..5900 -> "${f} MHz (5 GHz)"
                                    f >= 5925 -> "${f} MHz (6 GHz)"
                                    else -> "$f MHz"
                                }
                            }.orEmpty()
                            Text(
                                "Lien Wi-Fi : ${snap.wifiLinkSpeedMbps ?: "?"} Mbps · $freqBand · RSSI ${snap.wifiRssiDbm ?: "?"} dBm",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = AfroGreenPrimary,
                                fontWeight = FontWeight.SemiBold
                            )
                        }
                        if (snap.routes.isNotEmpty()) {
                            Text("Routes actives :", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = AfroTextMuted)
                            snap.routes.forEach { r ->
                                Text("• $r", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextInk)
                            }
                        }
                    }
                }
            }
        }

        val snap = snapshot
        if (snap != null) {
            item {
                Text(
                    "Interfaces Système (${snap.interfaces.size})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AfroTextInk
                )
            }
            items(snap.interfaces, key = { it.name }) { iface ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(iface.name, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                SmallTagBadge(
                                    text = if (iface.isUp) "UP" else "DOWN",
                                    color = if (iface.isUp) AfroSuccess else AfroError
                                )
                                if (iface.isVirtualOrVpn) {
                                    SmallTagBadge(text = "VPN", color = AfroPurple)
                                }
                                if (iface.mtu > 0) {
                                    SmallTagBadge(text = "MTU ${iface.mtu}", color = AfroInfo)
                                }
                            }
                        }
                        if (iface.mac.isNotBlank()) {
                            Text("MAC : ${iface.mac}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                        }
                        iface.ipv4List.forEach { ip ->
                            Text("IPv4 : $ip", fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = AfroGreenPrimary)
                        }
                        iface.ipv6List.take(3).forEach { ip6 ->
                            Text("IPv6 : $ip6", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        }
                    }
                }
            }

            item {
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Table ARP / Voisins Noyau (${snap.arpEntries.size})",
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp,
                    color = AfroTextInk
                )
            }
            if (snap.arpEntries.isEmpty()) {
                item {
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline)
                    ) {
                        Text(
                            "Aucune entrée ARP/NDP dans le cache local (ou restriction SELinux sur Android récent). Utilisez le Scanner IP pour peupler et découvrir le LAN.",
                            fontSize = 12.sp,
                            color = AfroTextMuted,
                            modifier = Modifier.padding(14.dp)
                        )
                    }
                }
            } else {
                items(snap.arpEntries, key = { "${it.ip}_${it.mac}" }) { arp ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text(arp.ip, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                                Text("${arp.mac} · ${arp.interfaceName}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                                if (arp.vendor.isNotBlank()) {
                                    Text(arp.vendor, fontSize = 12.sp, fontWeight = FontWeight.Medium, color = AfroGreenPrimary)
                                }
                            }
                            SmallTagBadge(text = arp.state, color = AfroInfo)
                            IconButton(onClick = {
                                clipboard.setText(AnnotatedString("${arp.ip} ${arp.mac}"))
                                Toast.makeText(context, "Entrée ARP copiée", Toast.LENGTH_SHORT).show()
                            }) {
                                Icon(Icons.Default.ContentCopy, contentDescription = "Copier entrée ARP", tint = AfroTextMuted, modifier = Modifier.size(18.dp))
                            }
                        }
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ItMementoTab(
    context: Context,
    clipboard: ClipboardManager
) {
    var selectedSection by remember { mutableStateOf(0) }
    val sections = listOf("Ports TCP/UDP", "Câblage RJ45", "Normes PoE", "CLI Multi-Marques")
    var portSearch by remember { mutableStateOf("") }
    var useT568A by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                sections.forEachIndexed { idx, label ->
                    FilterChip(
                        selected = selectedSection == idx,
                        onClick = { selectedSection = idx },
                        label = { Text(label, fontSize = 12.sp) },
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = AfroGreenContainer,
                            selectedLabelColor = AfroGreenPrimary
                        )
                    )
                }
            }
        }

        when (selectedSection) {
            0 -> {
                item {
                    OutlinedTextField(
                        value = portSearch,
                        onValueChange = { portSearch = it },
                        label = { Text("Filtrer port, protocole ou service (ex: 443, RADIUS, SSH)") },
                        leadingIcon = { Icon(Icons.Default.Search, contentDescription = null) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_memento_port_filter")
                    )
                }
                val filtered = NetworkToolboxEngine.portReferenceList.filter { p ->
                    val q = portSearch.trim()
                    q.isEmpty() || p.port.contains(q, true) || p.service.contains(q, true) ||
                        p.category.contains(q, true) || p.description.contains(q, true)
                }
                items(filtered, key = { "${it.port}_${it.service}" }) { p ->
                    Card(
                        shape = RoundedCornerShape(14.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Surface(
                                color = AfroGreenContainer,
                                shape = RoundedCornerShape(10.dp)
                            ) {
                                Text(
                                    text = p.port,
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 13.sp,
                                    color = AfroGreenPrimary,
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Text(p.service, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                                    Text("${p.protocol} · ${p.category}", fontSize = 11.sp, color = AfroInfo)
                                }
                                Text(p.description, fontSize = 12.sp, color = AfroTextMuted)
                            }
                        }
                    }
                }
            }

            1 -> {
                item {
                    Card(
                        shape = RoundedCornerShape(18.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline)
                    ) {
                        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.Cable, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(20.dp))
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Text("Schéma Brochage RJ45 (Languette en bas)", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                                }
                            }
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                FilterChip(
                                    selected = !useT568A,
                                    onClick = { useT568A = false },
                                    label = { Text("T568B (Standard actuel)") }
                                )
                                FilterChip(
                                    selected = useT568A,
                                    onClick = { useT568A = true },
                                    label = { Text("T568A") }
                                )
                            }
                            Rj45VisualDiagram(pins = NetworkToolboxEngine.rj45Pinouts, useT568A = useT568A)
                            Text(
                                "Câble droit : T568B ↔ T568B (recommandé). Câble croisé 100M : T568A ↔ T568B (auto-MDI/MDI-X géré en Gigabit).",
                                fontSize = 11.sp,
                                color = AfroTextMuted
                            )
                        }
                    }
                }
                items(NetworkToolboxEngine.rj45Pinouts, key = { it.pin }) { pin ->
                    val label = if (useT568A) pin.t568aColor else pin.t568bColor
                    val mainColor = Color(if (useT568A) pin.t568aHex else pin.t568bHex)
                    val stripeColor = (if (useT568A) pin.t568aStripeHex else pin.t568bStripeHex)?.let { Color(it) }
                    Card(
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 12.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Pin ${pin.pin}", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk, modifier = Modifier.width(52.dp))
                            Box(
                                modifier = Modifier
                                    .size(22.dp)
                                    .background(stripeColor ?: mainColor, CircleShape)
                                    .padding(4.dp)
                            ) {
                                if (stripeColor != null) {
                                    Box(modifier = Modifier.fillMaxSize().background(Color.White.copy(alpha = 0.75f), CircleShape))
                                }
                            }
                            Spacer(modifier = Modifier.width(10.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(label, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = AfroTextInk)
                                Text("100M: ${pin.signal100M} · 1G: ${pin.signal1G}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                            }
                        }
                    }
                }
            }

            2 -> {
                items(NetworkToolboxEngine.poeStandards, key = { "${it.standard}_${it.commonName}" }) { poe ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(Icons.Default.ElectricBolt, contentDescription = null, tint = AfroOrange, modifier = Modifier.size(18.dp))
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("${poe.standard} · ${poe.commonName}", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                                }
                                SmallTagBadge(text = poe.maxSourcePower, color = AfroGreenPrimary)
                            }
                            Text("Puissance PD garantie : ${poe.minPdPower} · Tension : ${poe.voltageRange}", fontSize = 12.sp, color = AfroInfo, fontWeight = FontWeight.Medium)
                            Text("Paires : ${poe.pairsUsed}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                            Text("Usages : ${poe.typicalUse}", fontSize = 12.sp, color = AfroTextInk)
                        }
                    }
                }
            }

            else -> {
                items(NetworkToolboxEngine.vendorCliComparisons, key = { it.task }) { item ->
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.Terminal, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(item.task, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            }
                            CliVendorSnippet("MikroTik", item.mikrotik, AfroGreenPrimary, context, clipboard)
                            CliVendorSnippet("Cisco IOS", item.ciscoIos, AfroInfo, context, clipboard)
                            CliVendorSnippet("Linux", item.linux, AfroOrange, context, clipboard)
                            CliVendorSnippet("EdgeOS / VyOS", item.edgeOs, AfroPurple, context, clipboard)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun Rj45VisualDiagram(pins: List<Rj45PinSpec>, useT568A: Boolean) {
    Canvas(
        modifier = Modifier
            .fillMaxWidth()
            .height(92.dp)
            .background(Color(0xFFF6FBF8), RoundedCornerShape(12.dp))
    ) {
        val marginX = 24f
        val bodyW = size.width - marginX * 2f
        val bodyH = size.height - 18f
        drawRoundRect(
            color = Color(0xFFDCE7E2),
            topLeft = Offset(marginX, 8f),
            size = Size(bodyW, bodyH),
            cornerRadius = CornerRadius(18f, 18f),
            style = Stroke(width = 3f)
        )
        val slotW = bodyW / 8f
        pins.forEachIndexed { idx, p ->
            val left = marginX + idx * slotW + 8f
            val w = (slotW - 16f).coerceAtLeast(12f)
            val baseColor = Color(if (useT568A) p.t568aHex else p.t568bHex)
            val stripe = (if (useT568A) p.t568aStripeHex else p.t568bStripeHex)?.let { Color(it) }
            // Wire lead
            drawRoundRect(
                color = stripe ?: baseColor,
                topLeft = Offset(left, 20f),
                size = Size(w, bodyH - 26f),
                cornerRadius = CornerRadius(6f, 6f)
            )
            if (stripe != null) {
                drawRect(
                    color = Color.White.copy(alpha = 0.78f),
                    topLeft = Offset(left + w * 0.25f, 22f),
                    size = Size(w * 0.5f, bodyH - 30f)
                )
            }
            // Gold contact tip at top
            drawRect(
                color = Color(0xFFF2A900),
                topLeft = Offset(left + 2f, 10f),
                size = Size(w - 4f, 12f)
            )
        }
    }
}

@Composable
private fun CliVendorSnippet(
    vendor: String,
    cmd: String,
    accent: Color,
    context: Context,
    clipboard: ClipboardManager
) {
    Surface(
        color = accent.copy(alpha = 0.08f),
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth()
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(vendor, fontWeight = FontWeight.Bold, fontSize = 11.sp, color = accent)
                Text(cmd, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextInk)
            }
            IconButton(onClick = {
                clipboard.setText(AnnotatedString(cmd))
                Toast.makeText(context, "Commande $vendor copiée", Toast.LENGTH_SHORT).show()
            }) {
                Icon(Icons.Default.ContentCopy, contentDescription = "Copier commande $vendor", tint = accent, modifier = Modifier.size(16.dp))
            }
        }
    }
}

@Composable
internal fun CopyableMonoLine(
    label: String,
    value: String,
    context: Context,
    clipboard: ClipboardManager
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text("$label : ", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextMuted)
        Text(
            value,
            fontFamily = JetBrainsMonoFontFamily,
            fontSize = 12.sp,
            color = AfroTextInk,
            modifier = Modifier.weight(1f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        IconButton(onClick = {
            clipboard.setText(AnnotatedString(value))
            Toast.makeText(context, "$label copié", Toast.LENGTH_SHORT).show()
        }) {
            Icon(Icons.Default.ContentCopy, contentDescription = "Copier $label", tint = AfroGreenPrimary, modifier = Modifier.size(16.dp))
        }
    }
}

@Composable
internal fun SmallTagBadge(text: String, color: Color) {
    Surface(
        color = color.copy(alpha = 0.12f),
        shape = RoundedCornerShape(8.dp)
    ) {
        Text(
            text = text,
            color = color,
            fontWeight = FontWeight.Bold,
            fontSize = 11.sp,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
        )
    }
}
