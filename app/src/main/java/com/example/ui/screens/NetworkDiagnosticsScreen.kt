package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Router
import androidx.compose.material.icons.rounded.Search
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.Stop
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.example.network.NetworkScanner
import com.example.ui.components.AfroTopBar
import com.example.ui.components.StatusPill
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald700
import com.example.ui.theme.Gold100
import com.example.ui.theme.Gold700
import com.example.ui.theme.InfoBlue
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RoseContainer
import com.example.ui.theme.RoseStatus
import com.example.ui.theme.SapphireAccent
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI
import java.net.URL
import java.util.Locale

private data class DnsRecordResult(
    val query: String,
    val canonicalHost: String,
    val elapsedMs: Long,
    val addresses: List<Pair<String, String>>, // (ip, IPv4/IPv6)
    val error: String? = null,
)

@Composable
fun NetworkDiagnosticsScreen(
    serverUrl: String,
    serverRunning: Boolean,
    dhcpLeaseCount: Int,
    onBack: () -> Unit,
    onOpenDhcpLeases: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var activeJob by remember { mutableStateOf<Job?>(null) }

    // Speed test real measurement state
    var targetUrl by remember(serverUrl) {
        mutableStateOf(if (serverRunning && serverUrl.isNotBlank()) serverUrl else "http://192.168.88.1/")
    }
    var includeUploadProbe by remember { mutableStateOf(false) }
    var isTesting by remember { mutableStateOf(false) }
    var testStatus by remember { mutableStateOf("Prêt — aucune donnée simulée. Indiquez un hôte HTTP joignable.") }
    var testError by remember { mutableStateOf<String?>(null) }
    val pingSeries = remember { mutableStateListOf<Float>() }
    val downSeries = remember { mutableStateListOf<Float>() }
    val upSeries = remember { mutableStateListOf<Float>() }
    var avgPingMs by remember { mutableStateOf<Float?>(null) }
    var downMbps by remember { mutableStateOf<Float?>(null) }
    var upMbps by remember { mutableStateOf<Float?>(null) }

    // Local DNS resolver state
    var dnsQuery by remember { mutableStateOf("router.lan") }
    var isResolving by remember { mutableStateOf(false) }
    var dnsResult by remember { mutableStateOf<DnsRecordResult?>(null) }

    fun startSpeedTest() {
        val cleanUrl = targetUrl.trim()
        val parsedUri = runCatching { URI(cleanUrl) }.getOrNull()
        val host = parsedUri?.host?.takeIf { it.isNotBlank() }
        if (parsedUri == null || host == null || (parsedUri.scheme != "http" && parsedUri.scheme != "https")) {
            testError = "URL invalide : utilisez http:// ou https:// (ex. http://192.168.88.1/)."
            return
        }
        activeJob?.cancel()
        pingSeries.clear()
        downSeries.clear()
        upSeries.clear()
        avgPingMs = null
        downMbps = null
        upMbps = null
        testError = null
        isTesting = true
        testStatus = "1/3 Mesure de latence réelle vers $host…"

        activeJob = scope.launch {
            try {
                // 1. Real latency probes (ICMP / TCP fallback)
                val samples = NetworkScanner.pingHostDetailed(host, 5) { sample ->
                    scope.launch(Dispatchers.Main) {
                        sample.latencyMs?.let { ms ->
                            pingSeries.add(ms.toFloat())
                            avgPingMs = pingSeries.average().toFloat()
                        }
                    }
                }
                if (samples.none { it.success }) {
                    testStatus = "Hôte $host injoignable (ping/ports courants)."
                }

                // 2. Real HTTP download throughput probe
                if (!isActive) return@launch
                testStatus = "2/3 Mesure de téléchargement HTTP vers $cleanUrl…"
                val downRes = withContext(Dispatchers.IO) {
                    measureHttpDownload(cleanUrl) { mbps ->
                        scope.launch(Dispatchers.Main) {
                            downSeries.add(mbps)
                            downMbps = mbps
                        }
                    }
                }
                downRes.onSuccess { total ->
                    downMbps = total.finalMbps
                    testStatus = "Téléchargement mesuré : ${formatMbps(total.finalMbps)} (${total.bytesRead / 1024} Ko en ${total.elapsedMs} ms)."
                }.onFailure { ex ->
                    testError = "Téléchargement : ${ex.localizedMessage ?: "échec réseau"}"
                }

                // 3. Optional real HTTP POST upload probe
                if (includeUploadProbe && isActive) {
                    testStatus = "3/3 Mesure d’envoi HTTP POST (256 Ko)…"
                    val upRes = withContext(Dispatchers.IO) {
                        measureHttpUpload(cleanUrl) { mbps ->
                            scope.launch(Dispatchers.Main) {
                                upSeries.add(mbps)
                                upMbps = mbps
                            }
                        }
                    }
                    upRes.onSuccess { total ->
                        upMbps = total.finalMbps
                        testStatus = "Test terminé (envoi HTTP ${total.httpCode} — ${formatMbps(total.finalMbps)})."
                    }.onFailure { ex ->
                        val prev = testError?.let { "$it\n" } ?: ""
                        testError = "${prev}Envoi POST : ${ex.localizedMessage ?: "refusé ou inaccessible"}"
                        testStatus = "Test terminé avec avertissement d’envoi."
                    }
                } else if (testError == null) {
                    testStatus = "Test réel terminé."
                }
            } finally {
                isTesting = false
            }
        }
    }

    fun runDnsLookup() {
        val query = dnsQuery.trim()
        if (query.isEmpty()) return
        isResolving = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                val t0 = System.nanoTime()
                runCatching {
                    val all = InetAddress.getAllByName(query)
                    val elapsed = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                    val list = all.map { addr ->
                        val kind = when (addr) {
                            is Inet4Address -> "IPv4"
                            is Inet6Address -> "IPv6"
                            else -> "IP"
                        }
                        (addr.hostAddress ?: "") to kind
                    }.filter { it.first.isNotEmpty() }.distinct()
                    DnsRecordResult(
                        query = query,
                        canonicalHost = all.firstOrNull()?.canonicalHostName ?: query,
                        elapsedMs = elapsed,
                        addresses = list,
                    )
                }.getOrElse { ex ->
                    val elapsed = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                    DnsRecordResult(
                        query = query,
                        canonicalHost = "",
                        elapsedMs = elapsed,
                        addresses = emptyList(),
                        error = ex.localizedMessage ?: "Nom introuvable",
                    )
                }
            }
            dnsResult = result
            isResolving = false
        }
    }

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AfroTopBar(
            title = "Débit, DNS & DHCP",
            subtitle = "Mesures réseau réelles & diagnostic local",
            onBack = onBack,
        )

        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Card 1: Real Speed Test & Latency Graphs (native Compose Canvas)
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Speed, null, tint = MaterialTheme.colorScheme.primary)
                            Text(
                                "Test de latence & débit HTTP (réel)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = MaterialTheme.colorScheme.primary,
                            )
                        }
                        OutlinedTextField(
                            value = targetUrl,
                            onValueChange = { targetUrl = it },
                            label = { Text("URL HTTP/HTTPS cible") },
                            supportingText = { Text("Serveur local, routeur ou endpoint autorisé") },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth().testTag("diag_speed_url_input"),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("Inclure test d’envoi (POST 256 Ko)", style = MaterialTheme.typography.labelLarge)
                                Text(
                                    "Certains serveurs statiques répondent 405/501.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                            Switch(
                                checked = includeUploadProbe,
                                onCheckedChange = { includeUploadProbe = it },
                                modifier = Modifier.testTag("diag_upload_toggle"),
                            )
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            Button(
                                onClick = { startSpeedTest() },
                                enabled = !isTesting,
                                modifier = Modifier.weight(1f).testTag("diag_speed_start_button"),
                            ) {
                                if (isTesting) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Icon(Icons.Rounded.PlayArrow, null, modifier = Modifier.size(18.dp))
                                }
                                Spacer(Modifier.width(6.dp))
                                Text(if (isTesting) "Test en cours…" else "Lancer le test")
                            }
                            if (isTesting) {
                                OutlinedButton(
                                    onClick = {
                                        activeJob?.cancel()
                                        isTesting = false
                                        testStatus = "Test interrompu."
                                    },
                                    modifier = Modifier.testTag("diag_speed_stop_button"),
                                ) {
                                    Icon(Icons.Rounded.Stop, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(4.dp))
                                    Text("Stop")
                                }
                            }
                        }

                        Text(
                            testStatus,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        testError?.let { err ->
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = RoseContainer,
                                modifier = Modifier.fillMaxWidth(),
                            ) {
                                Text(
                                    err,
                                    color = RoseStatus,
                                    style = MaterialTheme.typography.bodySmall,
                                    modifier = Modifier.padding(10.dp),
                                )
                            }
                        }

                        // Metric summary pills
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                            MetricTile(
                                label = "Ping moy.",
                                value = avgPingMs?.let { String.format(Locale.US, "%.0f ms", it) } ?: "—",
                                color = SapphireAccent,
                                modifier = Modifier.weight(1f),
                            )
                            MetricTile(
                                label = "Descendant",
                                value = downMbps?.let { formatMbps(it) } ?: "—",
                                color = Emerald700,
                                modifier = Modifier.weight(1f),
                            )
                            MetricTile(
                                label = "Montant",
                                value = upMbps?.let { formatMbps(it) } ?: "—",
                                color = Gold700,
                                modifier = Modifier.weight(1f),
                            )
                        }

                        NativeLineChartCard(
                            title = "Latence Ping (ms)",
                            values = pingSeries,
                            lineColor = SapphireAccent,
                            unitSuffix = " ms",
                        )
                        NativeLineChartCard(
                            title = "Débit Téléchargement (Mbps)",
                            values = downSeries,
                            lineColor = Emerald700,
                            unitSuffix = " Mbps",
                            icon = Icons.Rounded.Download,
                        )
                        if (upSeries.isNotEmpty() || includeUploadProbe) {
                            NativeLineChartCard(
                                title = "Débit Envoi POST (Mbps)",
                                values = upSeries,
                                lineColor = Gold700,
                                unitSuffix = " Mbps",
                                icon = Icons.Rounded.Upload,
                            )
                        }
                    }
                }
            }

            // Card 2: Real Local DNS Resolver
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Dns, null, tint = InfoBlue)
                            Text(
                                "Résolveur DNS local",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = InfoBlue,
                            )
                        }
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            OutlinedTextField(
                                value = dnsQuery,
                                onValueChange = { dnsQuery = it },
                                label = { Text("Nom d’hôte ou domaine") },
                                singleLine = true,
                                modifier = Modifier.weight(1f).testTag("diag_dns_input"),
                            )
                            Button(
                                onClick = { runDnsLookup() },
                                enabled = !isResolving && dnsQuery.isNotBlank(),
                                modifier = Modifier.testTag("diag_dns_resolve_button"),
                            ) {
                                if (isResolving) {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(16.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onPrimary,
                                    )
                                } else {
                                    Icon(Icons.Rounded.Search, contentDescription = "Résoudre DNS")
                                }
                            }
                        }

                        dnsResult?.let { res ->
                            if (res.error != null) {
                                Surface(
                                    shape = RoundedCornerShape(10.dp),
                                    color = RoseContainer,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Text(
                                        "Échec DNS (${res.elapsedMs} ms) : ${res.error}",
                                        color = RoseStatus,
                                        style = MaterialTheme.typography.bodySmall,
                                        modifier = Modifier.padding(10.dp),
                                    )
                                }
                            } else {
                                Surface(
                                    shape = RoundedCornerShape(12.dp),
                                    color = MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.fillMaxWidth(),
                                ) {
                                    Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            horizontalArrangement = Arrangement.SpaceBetween,
                                            verticalAlignment = Alignment.CenterVertically,
                                        ) {
                                            Text(
                                                "Canonique : ${res.canonicalHost}",
                                                style = MaterialTheme.typography.labelMedium,
                                            )
                                            StatusPill("${res.elapsedMs} ms", Emerald700, Emerald100)
                                        }
                                        res.addresses.forEach { (ip, family) ->
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(ip, fontFamily = JetBrainsMono, style = MaterialTheme.typography.bodySmall)
                                                StatusPill(family, SapphireAccent, MaterialTheme.colorScheme.surface)
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // Card 3: DHCP Leases Management Shortcut (uses real MikroTik API via AfroBox)
            item {
                Surface(
                    shape = RoundedCornerShape(18.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Icon(Icons.Rounded.Router, null, tint = Gold700)
                            Text(
                                "Baux DHCP (MikroTik)",
                                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                color = Gold700,
                            )
                        }
                        Text(
                            if (dhcpLeaseCount > 0) {
                                "$dhcpLeaseCount bail(aux) DHCP chargé(s) depuis votre routeur connecté. AfroWebServ ne simule pas de serveur DHCP Android sans privilèges root."
                            } else {
                                "La gestion réelle des baux DHCP s’effectue via l’API RouterOS dans AfroBox (onglet DHCP). Aucun bail simulé n’est affiché."
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        if (serverRunning) {
                            StatusPill("Serveur HTTP actif : $serverUrl", Emerald700, Emerald100)
                        } else {
                            StatusPill("Serveur HTTP arrêté", Gold700, Gold100)
                        }
                        Button(
                            onClick = onOpenDhcpLeases,
                            modifier = Modifier.fillMaxWidth().testTag("diag_open_dhcp_button"),
                        ) {
                            Icon(Icons.Rounded.Router, null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("Ouvrir les baux DHCP dans AfroBox")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun MetricTile(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier,
    ) {
        Column(
            modifier = Modifier.padding(vertical = 10.dp, horizontal = 8.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(value, style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold), color = color)
        }
    }
}

@Composable
private fun NativeLineChartCard(
    title: String,
    values: List<Float>,
    lineColor: Color,
    unitSuffix: String,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null,
) {
    Surface(
        shape = RoundedCornerShape(12.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.55f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (icon != null) Icon(icon, null, tint = lineColor, modifier = Modifier.size(14.dp))
                    Text(title, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                }
                val latest = values.lastOrNull()
                Text(
                    if (latest != null) String.format(Locale.US, "%.2f%s", latest, unitSuffix) else "Aucune mesure",
                    style = MaterialTheme.typography.labelSmall,
                    fontFamily = JetBrainsMono,
                    color = lineColor,
                )
            }
            Box(
                modifier = Modifier.fillMaxWidth().height(76.dp),
                contentAlignment = Alignment.Center,
            ) {
                if (values.isEmpty()) {
                    Text(
                        "En attente de mesures réelles…",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    val gridColor = MaterialTheme.colorScheme.outlineVariant
                    Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 4.dp)) {
                        val maxVal = (values.maxOrNull() ?: 1f).coerceAtLeast(0.1f) * 1.15f
                        val h = size.height
                        val w = size.width
                        // Baseline & mid grid
                        drawLine(gridColor, Offset(0f, h), Offset(w, h), strokeWidth = 1.5f)
                        drawLine(gridColor, Offset(0f, h / 2f), Offset(w, h / 2f), strokeWidth = 1f)
                        if (values.size == 1) {
                            val y = h - (values[0] / maxVal) * h
                            drawCircle(lineColor, radius = 6f, center = Offset(w / 2f, y))
                        } else {
                            val stepX = w / (values.size - 1).coerceAtLeast(1)
                            val path = Path()
                            values.forEachIndexed { idx, v ->
                                val x = idx * stepX
                                val y = (h - (v / maxVal) * h).coerceIn(0f, h)
                                if (idx == 0) path.moveTo(x, y) else path.lineTo(x, y)
                            }
                            drawPath(
                                path = path,
                                color = lineColor,
                                style = Stroke(width = 4f, cap = StrokeCap.Round, join = StrokeJoin.Round),
                            )
                            values.forEachIndexed { idx, v ->
                                val x = idx * stepX
                                val y = (h - (v / maxVal) * h).coerceIn(0f, h)
                                drawCircle(lineColor, radius = 5f, center = Offset(x, y))
                            }
                        }
                    }
                }
            }
        }
    }
}

private data class TransferResult(
    val bytesRead: Long,
    val elapsedMs: Long,
    val finalMbps: Float,
    val httpCode: Int = 200,
)

private fun measureHttpDownload(
    urlString: String,
    onSampleMbps: (Float) -> Unit,
): Result<TransferResult> = runCatching {
    val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        requestMethod = "GET"
        connectTimeout = 5000
        readTimeout = 5000
        useCaches = false
        setRequestProperty("Accept-Encoding", "identity")
    }
    try {
        val code = conn.responseCode
        val stream: InputStream = if (code in 200..399) {
            conn.inputStream
        } else {
            throw IllegalStateException("HTTP $code")
        }
        val buf = ByteArray(16 * 1024)
        val t0 = System.nanoTime()
        var lastReport = t0
        var totalBytes = 0L
        val maxBytes = 4L * 1024L * 1024L
        val maxNanos = 4_000_000_000L
        stream.use { input ->
            while (totalBytes < maxBytes) {
                val n = input.read(buf)
                if (n <= 0) break
                totalBytes += n
                val now = System.nanoTime()
                val elapsedNanos = (now - t0).coerceAtLeast(1L)
                if (now - lastReport >= 120_000_000L || totalBytes >= maxBytes) {
                    val mbps = ((totalBytes * 8.0) / (elapsedNanos / 1_000_000_000.0) / 1_000_000.0).toFloat()
                    onSampleMbps(mbps)
                    lastReport = now
                }
                if (elapsedNanos >= maxNanos) break
            }
        }
        val elapsedNanos = (System.nanoTime() - t0).coerceAtLeast(1_000_000L)
        val finalMbps = ((totalBytes * 8.0) / (elapsedNanos / 1_000_000_000.0) / 1_000_000.0).toFloat()
        if (totalBytes > 0) onSampleMbps(finalMbps)
        TransferResult(
            bytesRead = totalBytes,
            elapsedMs = (elapsedNanos / 1_000_000L).coerceAtLeast(1L),
            finalMbps = finalMbps,
            httpCode = code,
        )
    } finally {
        conn.disconnect()
    }
}

private fun measureHttpUpload(
    urlString: String,
    onSampleMbps: (Float) -> Unit,
): Result<TransferResult> = runCatching {
    val payload = ByteArray(256 * 1024) { 0x41 }
    val conn = (URL(urlString).openConnection() as HttpURLConnection).apply {
        requestMethod = "POST"
        doOutput = true
        connectTimeout = 5000
        readTimeout = 5000
        setFixedLengthStreamingMode(payload.size)
        setRequestProperty("Content-Type", "application/octet-stream")
    }
    try {
        val t0 = System.nanoTime()
        var sent = 0L
        val chunk = 16 * 1024
        conn.outputStream.use { out ->
            while (sent < payload.size) {
                val n = minOf(chunk, payload.size - sent.toInt())
                out.write(payload, sent.toInt(), n)
                sent += n
                val elapsedNanos = (System.nanoTime() - t0).coerceAtLeast(1_000_000L)
                val mbps = ((sent * 8.0) / (elapsedNanos / 1_000_000_000.0) / 1_000_000.0).toFloat()
                onSampleMbps(mbps)
            }
            out.flush()
        }
        val code = conn.responseCode
        val elapsedNanos = (System.nanoTime() - t0).coerceAtLeast(1_000_000L)
        if (code >= 400) {
            throw IllegalStateException("HTTP $code (POST refusé par le serveur)")
        }
        val finalMbps = ((sent * 8.0) / (elapsedNanos / 1_000_000_000.0) / 1_000_000.0).toFloat()
        TransferResult(
            bytesRead = sent,
            elapsedMs = (elapsedNanos / 1_000_000L).coerceAtLeast(1L),
            finalMbps = finalMbps,
            httpCode = code,
        )
    } finally {
        conn.disconnect()
    }
}

private fun formatMbps(mbps: Float): String = String.format(Locale.US, "%.2f Mbps", mbps)
