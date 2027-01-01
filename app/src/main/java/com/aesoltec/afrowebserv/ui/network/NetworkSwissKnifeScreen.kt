package com.aesoltec.afrowebserv.ui.network

import android.content.Context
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Https
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Warning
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
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ClipboardManager
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.network.DnsLookupResult
import com.aesoltec.afrowebserv.data.network.DnsPropagationEntry
import com.aesoltec.afrowebserv.data.network.DnsRecordType
import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.NetworkToolboxEngine
import com.aesoltec.afrowebserv.data.network.RawTcpResult
import com.aesoltec.afrowebserv.data.network.SslAndHttpReport
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOrange
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun NetworkSwissKnifeScreen(
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val deviceIpInfo = remember { NetsUtil.getDeviceIpInfo() }
    val detectedGateway = deviceIpInfo?.gatewayIp.orEmpty()

    var selectedTab by remember { mutableIntStateOf(0) }
    val tabs = listOf(
        "DNS",
        "SSL / HTTP",
        "Client TCP",
        "MAC & WHOIS",
        "Interfaces & ARP",
        "Mémento IT"
    )

    Scaffold(
        modifier = modifier
            .fillMaxSize()
            .testTag("network_swiss_knife_screen"),
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            "Couteau Suisse IT & Réseaux",
                            color = Color.White,
                            style = MaterialTheme.typography.titleLarge,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (deviceIpInfo != null) {
                                "${deviceIpInfo.connectionType} · ${deviceIpInfo.ip}" +
                                    if (detectedGateway.isNotBlank()) " · GW $detectedGateway" else ""
                            } else {
                                "DNS · SSL/HTTP · TCP · MAC/WHOIS · ARP · Mémento"
                            },
                            color = Color.White.copy(alpha = 0.85f),
                            style = MaterialTheme.typography.labelMedium,
                            maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_back_swiss_knife")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = AfroGreenPrimary)
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            ScrollableTabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.White,
                contentColor = AfroGreenPrimary,
                edgePadding = 12.dp
            ) {
                tabs.forEachIndexed { index, title ->
                    Tab(
                        selected = selectedTab == index,
                        onClick = { selectedTab = index },
                        modifier = Modifier.testTag("swiss_knife_tab_$index"),
                        text = {
                            Text(
                                text = title,
                                fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Medium,
                                fontSize = 13.sp
                            )
                        }
                    )
                }
            }

            when (selectedTab) {
                0 -> DnsToolkitTab(detectedGateway = detectedGateway, context = context, clipboard = clipboard)
                1 -> SslHttpInspectorTab(detectedGateway = detectedGateway, context = context, clipboard = clipboard)
                2 -> RawTcpClientTab(detectedGateway = detectedGateway, context = context, clipboard = clipboard)
                3 -> MacWhoisPublicIpTab(context = context, clipboard = clipboard)
                4 -> InterfacesArpTab(context = context, clipboard = clipboard)
                else -> ItMementoTab(context = context, clipboard = clipboard)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DnsToolkitTab(
    detectedGateway: String,
    context: Context,
    clipboard: ClipboardManager
) {
    val scope = rememberCoroutineScope()
    var queryInput by remember { mutableStateOf("cloudflare.com") }
    var recordType by remember { mutableStateOf(DnsRecordType.A) }
    var resolverIp by remember { mutableStateOf("1.1.1.1") }
    var isLoading by remember { mutableStateOf(false) }
    var singleResult by remember { mutableStateOf<DnsLookupResult?>(null) }
    var propagationResults by remember { mutableStateOf<List<DnsPropagationEntry>>(emptyList()) }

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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Dns, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Résolution DNS & Propagation Multi-Serveurs", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
                    }

                    OutlinedTextField(
                        value = queryInput,
                        onValueChange = { queryInput = it },
                        label = { Text("Domaine ou IP (pour PTR)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text("ex: exemple.com ou 8.8.8.8", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_dns_query")
                    )

                    Text("Type d'enregistrement", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = AfroTextMuted)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        DnsRecordType.entries.forEach { t ->
                            FilterChip(
                                selected = recordType == t,
                                onClick = { recordType = t },
                                label = { Text(t.label, fontSize = 12.sp) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = AfroGreenContainer,
                                    selectedLabelColor = AfroGreenPrimary
                                )
                            )
                        }
                    }

                    OutlinedTextField(
                        value = resolverIp,
                        onValueChange = { resolverIp = it },
                        label = { Text("Serveur DNS cible (UDP :53)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text("1.1.1.1, 8.8.8.8 ou IP passerelle", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_dns_resolver")
                    )

                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOfNotNull(
                            "1.1.1.1" to "Cloudflare",
                            "8.8.8.8" to "Google",
                            "9.9.9.9" to "Quad9",
                            detectedGateway.takeIf { it.isNotBlank() }?.let { it to "Passerelle ($it)" }
                        ).forEach { (ip, label) ->
                            FilterChip(
                                selected = resolverIp == ip,
                                onClick = { resolverIp = ip },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), modifier = Modifier.fillMaxWidth()) {
                        Button(
                            onClick = {
                                scope.launch {
                                    isLoading = true
                                    propagationResults = emptyList()
                                    singleResult = NetworkToolboxEngine.queryDns(queryInput, recordType, resolverIp)
                                    isLoading = false
                                }
                            },
                            enabled = !isLoading && queryInput.isNotBlank(),
                            colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_run_dns_lookup")
                        ) {
                            Text("Résoudre")
                        }
                        OutlinedButton(
                            onClick = {
                                scope.launch {
                                    isLoading = true
                                    singleResult = null
                                    propagationResults = NetworkToolboxEngine.checkDnsPropagation(
                                        rawName = queryInput,
                                        recordType = recordType,
                                        gatewayIp = detectedGateway.takeIf { it.isNotBlank() }
                                    )
                                    isLoading = false
                                }
                            },
                            enabled = !isLoading && queryInput.isNotBlank(),
                            modifier = Modifier
                                .weight(1f)
                                .testTag("btn_run_dns_propagation")
                        ) {
                            Text("Propagation")
                        }
                    }
                }
            }
        }

        if (isLoading) {
            item {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(10.dp))
                    Text("Requête DNS en cours…", color = AfroTextMuted, fontSize = 13.sp)
                }
            }
        }

        val res = singleResult
        if (res != null) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${res.queryName} (${res.recordType.label})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            SmallTagBadge(
                                text = "${res.rcodeLabel} · ${res.elapsedMs} ms",
                                color = if (res.rcodeLabel == "NOERROR" && res.error == null) AfroSuccess else AfroError
                            )
                        }
                        Text("Résolveur : ${res.resolver} via ${res.transport}", fontSize = 11.sp, color = AfroTextMuted)
                        if (res.error != null) {
                            Text(res.error, color = AfroError, fontSize = 12.sp)
                        } else if (res.answers.isEmpty()) {
                            Text("Aucune réponse retournée pour ${res.recordType.label}.", fontSize = 12.sp, color = AfroTextMuted)
                        } else {
                            res.answers.forEach { ans ->
                                Surface(
                                    color = AfroGreenContainer.copy(alpha = 0.45f),
                                    shape = RoundedCornerShape(10.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 8.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(ans.value, fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk)
                                            Text("${ans.typeLabel} · TTL ${ans.ttlSeconds}s · ${ans.name}", fontSize = 11.sp, color = AfroTextMuted)
                                        }
                                        IconButton(onClick = {
                                            clipboard.setText(AnnotatedString(ans.value))
                                            Toast.makeText(context, "Valeur DNS copiée", Toast.LENGTH_SHORT).show()
                                        }) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copier enregistrement DNS", tint = AfroGreenPrimary, modifier = Modifier.size(16.dp))
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }

        if (propagationResults.isNotEmpty()) {
            item {
                Text("Comparaison Multi-Résolveurs", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
            }
            items(propagationResults, key = { it.resolverIp }) { entry ->
                Card(
                    shape = RoundedCornerShape(14.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline)
                ) {
                    Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${entry.resolverLabel} (${entry.resolverIp})", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk)
                            SmallTagBadge(
                                text = "${entry.rcodeLabel} · ${entry.elapsedMs} ms",
                                color = if (entry.error == null && entry.values.isNotEmpty()) AfroSuccess else AfroOrange
                            )
                        }
                        if (entry.error != null) {
                            Text(entry.error, fontSize = 11.sp, color = AfroError)
                        } else if (entry.values.isEmpty()) {
                            Text("Aucun enregistrement", fontSize = 11.sp, color = AfroTextMuted)
                        } else {
                            entry.values.forEach { v ->
                                Text(v, fontFamily = JetBrainsMonoFontFamily, fontSize = 12.sp, color = AfroGreenPrimary)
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
private fun SslHttpInspectorTab(
    detectedGateway: String,
    context: Context,
    clipboard: ClipboardManager
) {
    val scope = rememberCoroutineScope()
    var targetInput by remember { mutableStateOf("https://cloudflare.com") }
    var customPort by remember { mutableStateOf("") }
    var isLoading by remember { mutableStateOf(false) }
    var report by remember { mutableStateOf<SslAndHttpReport?>(null) }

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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Https, contentDescription = null, tint = AfroInfo, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Inspecteur Certificat SSL/TLS & En-têtes HTTP", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = targetInput,
                            onValueChange = { targetInput = it },
                            label = { Text("URL ou hôte HTTPS", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text("ex: https://mon-routeur.lan", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_ssl_http_target")
                        )
                        OutlinedTextField(
                            value = customPort,
                            onValueChange = { customPort = it.filter(Char::isDigit).take(5) },
                            label = { Text("Port", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text("443", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .width(84.dp)
                                .testTag("input_ssl_port")
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOfNotNull(
                            "https://cloudflare.com" to "Cloudflare HTTPS",
                            "https://google.com" to "Google HTTPS",
                            detectedGateway.takeIf { it.isNotBlank() }?.let { "http://$it" to "Admin GW ($it)" }
                        ).forEach { (url, label) ->
                            FilterChip(
                                selected = targetInput == url,
                                onClick = { targetInput = url },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                    Button(
                        onClick = {
                            scope.launch {
                                isLoading = true
                                report = NetworkToolboxEngine.inspectSslAndHttp(
                                    rawInput = targetInput,
                                    customPort = customPort.toIntOrNull()
                                )
                                isLoading = false
                            }
                        },
                        enabled = !isLoading && targetInput.isNotBlank(),
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_run_ssl_http")
                    ) {
                        if (isLoading) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Inspecter HTTP & Certificat TLS")
                    }
                }
            }
        }

        val r = report
        if (r != null) {
            r.sslReport?.let { ssl ->
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (ssl.error == null && !ssl.isExpired && ssl.isTrustedBySystem) Icons.Default.CheckCircle else Icons.Default.Warning,
                                        contentDescription = null,
                                        tint = if (ssl.error == null && !ssl.isExpired && ssl.isTrustedBySystem) AfroSuccess else AfroOrange,
                                        modifier = Modifier.size(18.dp)
                                    )
                                    Spacer(modifier = Modifier.width(6.dp))
                                    Text("Certificat TLS (${ssl.host}:${ssl.port})", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                                }
                                SmallTagBadge(text = "${ssl.handshakeMs} ms", color = AfroInfo)
                            }
                            if (ssl.error != null) {
                                Text(ssl.error, color = AfroError, fontSize = 12.sp)
                            } else {
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    SmallTagBadge(text = ssl.protocol, color = AfroInfo)
                                    SmallTagBadge(
                                        text = if (ssl.isExpired) "EXPIRÉ" else "${ssl.daysRemaining} j restants",
                                        color = if (ssl.isExpired || ssl.daysRemaining < 14) AfroError else AfroSuccess
                                    )
                                    SmallTagBadge(
                                        text = if (ssl.isTrustedBySystem) "CA Reconnue" else "Auto-signé / CA Inconnue",
                                        color = if (ssl.isTrustedBySystem) AfroSuccess else AfroOrange
                                    )
                                }
                                CopyableMonoLine("Sujet", ssl.subject, context, clipboard)
                                CopyableMonoLine("Émetteur", ssl.issuer, context, clipboard)
                                Text("Validité : ${ssl.validFrom} → ${ssl.validUntil}", fontSize = 12.sp, color = AfroTextInk)
                                Text("Cipher : ${ssl.cipherSuite} (${ssl.signatureAlgorithm})", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                                if (ssl.subjectAltNames.isNotEmpty()) {
                                    Text("SANs : ${ssl.subjectAltNames.joinToString(", ")}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroGreenPrimary)
                                }
                                CopyableMonoLine("SHA-256", ssl.sha256Fingerprint, context, clipboard)
                            }
                        }
                    }
                }
            }

            r.httpReport?.let { http ->
                item {
                    Card(
                        shape = RoundedCornerShape(16.dp),
                        colors = CardDefaults.cardColors(containerColor = Color.White),
                        border = BorderStroke(1.dp, AfroOutline)
                    ) {
                        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text("Réponse HTTP", fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                                if (http.error == null) {
                                    SmallTagBadge(
                                        text = "HTTP ${http.statusCode} · ${http.latencyMs} ms",
                                        color = if (http.statusCode in 200..399) AfroSuccess else AfroOrange
                                    )
                                }
                            }
                            if (http.error != null) {
                                Text(http.error, color = AfroError, fontSize = 12.sp)
                            } else {
                                if (http.serverHeader.isNotBlank()) Text("Serveur : ${http.serverHeader}", fontSize = 12.sp, color = AfroTextInk)
                                if (http.redirectLocation.isNotBlank()) Text("Redirection : ${http.redirectLocation}", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroInfo)
                                http.headersSummary.forEach { (k, v) ->
                                    Text("$k: $v", fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                                }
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
private fun RawTcpClientTab(
    detectedGateway: String,
    context: Context,
    clipboard: ClipboardManager
) {
    val scope = rememberCoroutineScope()
    var hostInput by remember { mutableStateOf(detectedGateway.ifBlank { "1.1.1.1" }) }
    var portInput by remember { mutableStateOf("80") }
    var payloadInput by remember { mutableStateOf("HEAD / HTTP/1.0\\r\\nHost: localhost\\r\\n\\r\\n") }
    var isRunning by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<RawTcpResult?>(null) }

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
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.Terminal, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Client TCP Brut & Capture Bannière", fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                        OutlinedTextField(
                            value = hostInput,
                            onValueChange = { hostInput = it },
                            label = { Text("Hôte / IP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            placeholder = { Text("IP équipement ou domaine", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier
                                .weight(1f)
                                .testTag("input_tcp_host")
                        )
                        OutlinedTextField(
                            value = portInput,
                            onValueChange = { portInput = it.filter(Char::isDigit).take(5) },
                            label = { Text("Port", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier
                                .width(92.dp)
                                .testTag("input_tcp_port")
                        )
                    }
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        listOf(
                            Triple("SSH :22", "22", ""),
                            Triple("HTTP HEAD :80", "80", "HEAD / HTTP/1.0\\r\\n\\r\\n"),
                            Triple("SMTP :25", "25", "EHLO afrowebserv.local\\r\\n"),
                            Triple("FTP :21", "21", "QUIT\\r\\n"),
                            Triple("WinBox :8291", "8291", "")
                        ).forEach { (label, p, cmd) ->
                            FilterChip(
                                selected = portInput == p,
                                onClick = {
                                    portInput = p
                                    payloadInput = cmd
                                },
                                label = { Text(label, fontSize = 11.sp) }
                            )
                        }
                    }
                    OutlinedTextField(
                        value = payloadInput,
                        onValueChange = { payloadInput = it },
                        label = { Text("Données à envoyer (optionnel, \\r\\n supporté)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text("Laisser vide pour lire la bannière uniquement", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        minLines = 2,
                        maxLines = 4,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_tcp_payload")
                    )
                    Button(
                        onClick = {
                            scope.launch {
                                isRunning = true
                                result = NetworkToolboxEngine.runRawTcpClient(
                                    host = hostInput,
                                    port = portInput.toIntOrNull() ?: 80,
                                    payloadEscaped = payloadInput
                                )
                                isRunning = false
                            }
                        },
                        enabled = !isRunning && hostInput.isNotBlank() && (portInput.toIntOrNull() in 1..65535),
                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("btn_run_raw_tcp")
                    ) {
                        if (isRunning) {
                            CircularProgressIndicator(color = Color.White, modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                            Spacer(modifier = Modifier.width(8.dp))
                        } else {
                            Icon(Icons.AutoMirrored.Filled.Send, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                        }
                        Text("Connecter & Envoyer")
                    }
                }
            }
        }

        val r = result
        if (r != null) {
            item {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline)
                ) {
                    Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("${r.host}:${r.port}", fontFamily = JetBrainsMonoFontFamily, fontWeight = FontWeight.Bold, fontSize = 14.sp, color = AfroTextInk)
                            SmallTagBadge(
                                text = if (r.connected) "CONNECTÉ · ${r.connectMs} ms · ${r.bytesReceived} o" else "ÉCHEC",
                                color = if (r.connected) AfroSuccess else AfroError
                            )
                        }
                        if (r.error != null) {
                            Text(r.error, color = AfroError, fontSize = 12.sp)
                        } else {
                            if (r.responseText.isNotBlank()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text("Réponse ASCII / UTF-8", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = AfroTextMuted)
                                    IconButton(onClick = {
                                        clipboard.setText(AnnotatedString(r.responseText))
                                        Toast.makeText(context, "Réponse TCP copiée", Toast.LENGTH_SHORT).show()
                                    }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copier réponse TCP", tint = AfroGreenPrimary, modifier = Modifier.size(16.dp))
                                    }
                                }
                                Surface(color = Color(0xFF0E1D17), shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = r.responseText,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 11.sp,
                                        color = Color(0xFFD6F5E8),
                                        modifier = Modifier.padding(10.dp)
                                    )
                                }
                            } else {
                                Text("Port TCP ouvert (${r.connectMs} ms), mais aucun octet renvoyé dans le délai.", fontSize = 12.sp, color = AfroTextMuted)
                            }
                            if (r.hexPreview.isNotBlank()) {
                                Text("Aperçu Hexadécimal", fontWeight = FontWeight.SemiBold, fontSize = 12.sp, color = AfroTextMuted)
                                Surface(color = AfroInfoContainer, shape = RoundedCornerShape(10.dp), modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        text = r.hexPreview,
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 10.sp,
                                        color = AfroTextInk,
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
}
