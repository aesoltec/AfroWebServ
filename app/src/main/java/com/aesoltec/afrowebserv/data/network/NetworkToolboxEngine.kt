package com.aesoltec.afrowebserv.data.network

import android.content.Context
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.net.wifi.WifiManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStreamReader
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.HttpURLConnection
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.net.URL
import java.security.MessageDigest
import java.security.SecureRandom
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.text.SimpleDateFormat
import java.util.Collections
import java.util.Date
import java.util.Locale
import javax.net.ssl.HostnameVerifier
import javax.net.ssl.HttpsURLConnection
import javax.net.ssl.SNIHostName
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocket
import javax.net.ssl.TrustManager
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager
import kotlin.math.max

enum class DnsRecordType(val code: Int, val label: String) {
    A(1, "A"),
    AAAA(28, "AAAA"),
    MX(15, "MX"),
    NS(2, "NS"),
    TXT(16, "TXT"),
    CNAME(5, "CNAME"),
    PTR(12, "PTR")
}

data class DnsAnswerRecord(
    val name: String,
    val typeLabel: String,
    val ttlSeconds: Long,
    val value: String
)

data class DnsLookupResult(
    val queryName: String,
    val recordType: DnsRecordType,
    val resolver: String,
    val rcodeLabel: String,
    val elapsedMs: Long,
    val transport: String,
    val answers: List<DnsAnswerRecord>,
    val authorityCount: Int = 0,
    val error: String? = null
)

data class DnsPropagationEntry(
    val resolverLabel: String,
    val resolverIp: String,
    val rcodeLabel: String,
    val elapsedMs: Long,
    val values: List<String>,
    val error: String? = null
)

data class SslCertificateReport(
    val host: String,
    val port: Int,
    val protocol: String,
    val cipherSuite: String,
    val subject: String,
    val issuer: String,
    val serialHex: String,
    val validFrom: String,
    val validUntil: String,
    val daysRemaining: Long,
    val isExpired: Boolean,
    val isTrustedBySystem: Boolean,
    val signatureAlgorithm: String,
    val sha256Fingerprint: String,
    val subjectAltNames: List<String>,
    val handshakeMs: Long,
    val error: String? = null
)

data class HttpProbeReport(
    val url: String,
    val statusCode: Int,
    val statusMessage: String,
    val serverHeader: String,
    val contentType: String,
    val redirectLocation: String,
    val latencyMs: Long,
    val headersSummary: List<Pair<String, String>>,
    val error: String? = null
)

data class SslAndHttpReport(
    val httpReport: HttpProbeReport?,
    val sslReport: SslCertificateReport?
)

data class RawTcpResult(
    val host: String,
    val port: Int,
    val connected: Boolean,
    val connectMs: Long,
    val totalMs: Long,
    val bytesReceived: Int,
    val responseText: String,
    val hexPreview: String,
    val error: String? = null
)

data class MacLookupResult(
    val isValid: Boolean,
    val colonFormat: String,
    val dashFormat: String,
    val ciscoFormat: String,
    val ipv6LinkLocal: String,
    val ouiPrefix: String,
    val vendor: String,
    val isLocallyAdministered: Boolean,
    val isMulticast: Boolean
)

data class PublicIpReport(
    val ip: String,
    val isp: String,
    val org: String,
    val asn: String,
    val city: String,
    val region: String,
    val country: String,
    val timezone: String,
    val error: String? = null
)

data class WhoisReport(
    val query: String,
    val serverChain: List<String>,
    val summaryFields: List<Pair<String, String>>,
    val rawResponse: String,
    val elapsedMs: Long,
    val error: String? = null
)

data class LocalInterfaceDetail(
    val name: String,
    val mac: String,
    val mtu: Int,
    val isUp: Boolean,
    val isLoopback: Boolean,
    val isVirtualOrVpn: Boolean,
    val ipv4List: List<String>,
    val ipv6List: List<String>
)

data class ArpNeighborEntry(
    val ip: String,
    val mac: String,
    val interfaceName: String,
    val state: String,
    val vendor: String
)

data class LocalSystemNetworkSnapshot(
    val transportSummary: String,
    val activeInterface: String,
    val dnsServers: List<String>,
    val routes: List<String>,
    val searchDomains: String,
    val wifiLinkSpeedMbps: Int?,
    val wifiFrequencyMhz: Int?,
    val wifiRssiDbm: Int?,
    val interfaces: List<LocalInterfaceDetail>,
    val arpEntries: List<ArpNeighborEntry>,
    val capturedAt: String
)

data class PortReferenceItem(
    val port: String,
    val protocol: String,
    val service: String,
    val category: String,
    val description: String
)

data class PoeStandardSpec(
    val standard: String,
    val commonName: String,
    val maxSourcePower: String,
    val minPdPower: String,
    val voltageRange: String,
    val pairsUsed: String,
    val typicalUse: String
)

data class Rj45PinSpec(
    val pin: Int,
    val t568bColor: String,
    val t568aColor: String,
    val t568bHex: Long,
    val t568bStripeHex: Long?,
    val t568aHex: Long,
    val t568aStripeHex: Long?,
    val signal100M: String,
    val signal1G: String
)

data class VendorCliComparison(
    val task: String,
    val mikrotik: String,
    val ciscoIos: String,
    val linux: String,
    val edgeOs: String
)

object NetworkToolboxEngine {

    @Volatile
    private var cachedOuiMap: Map<String, String>? = null

    fun getOuiMap(context: Context): Map<String, String> {
        cachedOuiMap?.let { return it }
        val map = HashMap<String, String>(4096)
        runCatching {
            context.assets.open("oui.txt").bufferedReader().useLines { lines ->
                lines.forEach { line ->
                    val tab = line.indexOf('\t')
                    if (tab > 0) {
                        val prefix = line.substring(0, tab).trim().uppercase(Locale.ROOT)
                        val vendor = line.substring(tab + 1).trim()
                        if (prefix.length >= 6 && vendor.isNotBlank()) {
                            map[prefix.substring(0, 6)] = vendor
                        }
                    }
                }
            }
        }
        cachedOuiMap = map
        return map
    }

    fun lookupVendorForMac(context: Context, mac: String): String {
        val hex = mac.uppercase(Locale.ROOT).filter { it in '0'..'9' || it in 'A'..'F' }
        if (hex.length < 6) return ""
        return getOuiMap(context)[hex.substring(0, 6)].orEmpty()
    }

    // =========================================================================
    // 1. DNS & PROPAGATION LOOKUP (Wire-format UDP :53 + DoH HTTPS fallback)
    // =========================================================================

    fun normalizeDnsQueryName(raw: String, type: DnsRecordType): String {
        val clean = raw.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
            .trim('.')
        if (type == DnsRecordType.PTR) {
            val ipv4Parts = clean.split(".")
            if (ipv4Parts.size == 4 && ipv4Parts.all { it.toIntOrNull() in 0..255 }) {
                return ipv4Parts.reversed().joinToString(".") + ".in-addr.arpa"
            }
            if (clean.contains(":") && !clean.endsWith(".arpa", ignoreCase = true)) {
                runCatching {
                    val addr = InetAddress.getByName(clean)
                    if (addr is Inet6Address) {
                        val nibbles = addr.address.joinToString("") { "%02x".format(it) }
                        return nibbles.reversed().toCharArray().joinToString(".") + ".ip6.arpa"
                    }
                }
            }
        }
        return clean
    }

    suspend fun queryDns(
        rawName: String,
        recordType: DnsRecordType,
        resolverIp: String = "1.1.1.1",
        allowDohFallback: Boolean = true
    ): DnsLookupResult = withContext(Dispatchers.IO) {
        val qName = normalizeDnsQueryName(rawName, recordType)
        if (qName.isBlank()) {
            return@withContext DnsLookupResult(
                queryName = rawName,
                recordType = recordType,
                resolver = resolverIp,
                rcodeLabel = "INVALID",
                elapsedMs = 0L,
                transport = "UDP:53",
                answers = emptyList(),
                error = "Nom de domaine ou IP invalide."
            )
        }
        val cleanResolver = resolverIp.trim().ifBlank { "1.1.1.1" }
        val startNs = System.nanoTime()
        val udpAttempt = runCatching { queryDnsUdp(qName, recordType, cleanResolver) }
        val udpResult = udpAttempt.getOrNull()
        if (udpResult != null && udpResult.error == null) {
            return@withContext udpResult
        }
        if (allowDohFallback && (cleanResolver == "1.1.1.1" || cleanResolver == "8.8.8.8" || cleanResolver == "9.9.9.9")) {
            val dohAttempt = runCatching { queryDnsOverHttps(qName, recordType, cleanResolver) }.getOrNull()
            if (dohAttempt != null && dohAttempt.error == null) {
                return@withContext dohAttempt
            }
        }
        val elapsed = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
        udpResult ?: DnsLookupResult(
            queryName = qName,
            recordType = recordType,
            resolver = cleanResolver,
            rcodeLabel = "ERREUR",
            elapsedMs = elapsed,
            transport = "UDP:53",
            answers = emptyList(),
            error = udpAttempt.exceptionOrNull()?.message ?: "Délai dépassé ou port UDP 53 bloqué"
        )
    }

    suspend fun checkDnsPropagation(
        rawName: String,
        recordType: DnsRecordType,
        gatewayIp: String? = null
    ): List<DnsPropagationEntry> = coroutineScope {
        val resolvers = buildList {
            add("Cloudflare" to "1.1.1.1")
            add("Google DNS" to "8.8.8.8")
            add("Quad9" to "9.9.9.9")
            add("OpenDNS" to "208.67.222.222")
            if (!gatewayIp.isNullOrBlank()) {
                add("Passerelle LAN" to gatewayIp.trim())
            }
        }.distinctBy { it.second }

        resolvers.map { (label, ip) ->
            async(Dispatchers.IO) {
                val res = queryDns(rawName, recordType, ip, allowDohFallback = (ip != gatewayIp))
                DnsPropagationEntry(
                    resolverLabel = label,
                    resolverIp = ip,
                    rcodeLabel = res.rcodeLabel,
                    elapsedMs = res.elapsedMs,
                    values = res.answers.map { "${it.value} (TTL ${it.ttlSeconds}s)" },
                    error = res.error
                )
            }
        }.awaitAll()
    }

    private fun queryDnsUdp(qName: String, recordType: DnsRecordType, resolverIp: String): DnsLookupResult {
        val txId = (System.nanoTime() and 0xFFFF).toInt()
        val packetBytes = buildDnsQueryPacket(qName, recordType.code, txId)
        val startNs = System.nanoTime()
        DatagramSocket().use { socket ->
            socket.soTimeout = 2800
            val address = InetAddress.getByName(resolverIp)
            socket.send(DatagramPacket(packetBytes, packetBytes.size, address, 53))
            val rxBuf = ByteArray(2048)
            val rxPacket = DatagramPacket(rxBuf, rxBuf.size)
            socket.receive(rxPacket)
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            return parseDnsResponse(
                data = rxBuf,
                length = rxPacket.length,
                qName = qName,
                recordType = recordType,
                resolver = resolverIp,
                elapsedMs = elapsedMs
            )
        }
    }

    private fun buildDnsQueryPacket(qName: String, qType: Int, txId: Int): ByteArray {
        val out = ByteArrayOutputStream()
        // Header (12 bytes)
        out.write((txId shr 8) and 0xFF)
        out.write(txId and 0xFF)
        out.write(0x01) // Flags: RD=1
        out.write(0x00)
        out.write(0x00); out.write(0x01) // QDCOUNT = 1
        out.write(0x00); out.write(0x00) // ANCOUNT = 0
        out.write(0x00); out.write(0x00) // NSCOUNT = 0
        out.write(0x00); out.write(0x00) // ARCOUNT = 0

        qName.split(".").filter { it.isNotEmpty() }.forEach { label ->
            val bytes = label.toByteArray(Charsets.UTF_8)
            val len = bytes.size.coerceAtMost(63)
            out.write(len)
            out.write(bytes, 0, len)
        }
        out.write(0x00)
        // QTYPE
        out.write((qType shr 8) and 0xFF)
        out.write(qType and 0xFF)
        // QCLASS IN (1)
        out.write(0x00); out.write(0x01)
        return out.toByteArray()
    }

    private fun parseDnsResponse(
        data: ByteArray,
        length: Int,
        qName: String,
        recordType: DnsRecordType,
        resolver: String,
        elapsedMs: Long
    ): DnsLookupResult {
        if (length < 12) {
            return DnsLookupResult(qName, recordType, resolver, "TRUNCATED", elapsedMs, "UDP:53", emptyList(), error = "Réponse DNS tronquée")
        }
        val flags = ((data[2].toInt() and 0xFF) shl 8) or (data[3].toInt() and 0xFF)
        val rcode = flags and 0x0F
        val rcodeLabel = when (rcode) {
            0 -> "NOERROR"
            1 -> "FORMERR"
            2 -> "SERVFAIL"
            3 -> "NXDOMAIN"
            4 -> "NOTIMP"
            5 -> "REFUSED"
            else -> "RCODE_$rcode"
        }
        val qdCount = ((data[4].toInt() and 0xFF) shl 8) or (data[5].toInt() and 0xFF)
        val anCount = ((data[6].toInt() and 0xFF) shl 8) or (data[7].toInt() and 0xFF)
        val nsCount = ((data[8].toInt() and 0xFF) shl 8) or (data[9].toInt() and 0xFF)

        var offset = 12
        repeat(qdCount) {
            val (_, next) = readDnsName(data, length, offset)
            offset = (next + 4).coerceAtMost(length)
        }

        val answers = mutableListOf<DnsAnswerRecord>()
        repeat(anCount) {
            if (offset + 10 > length) return@repeat
            val (name, afterName) = readDnsName(data, length, offset)
            offset = afterName
            if (offset + 10 > length) return@repeat
            val type = ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
            val ttl = ((data[offset + 4].toLong() and 0xFF) shl 24) or
                ((data[offset + 5].toLong() and 0xFF) shl 16) or
                ((data[offset + 6].toLong() and 0xFF) shl 8) or
                (data[offset + 7].toLong() and 0xFF)
            val rdLen = ((data[offset + 8].toInt() and 0xFF) shl 8) or (data[offset + 9].toInt() and 0xFF)
            offset += 10
            if (offset + rdLen > length) return@repeat
            val value = decodeDnsRdata(data, length, offset, rdLen, type)
            offset += rdLen
            answers.add(
                DnsAnswerRecord(
                    name = name.ifBlank { qName },
                    typeLabel = dnsTypeName(type),
                    ttlSeconds = ttl,
                    value = value
                )
            )
        }

        return DnsLookupResult(
            queryName = qName,
            recordType = recordType,
            resolver = resolver,
            rcodeLabel = rcodeLabel,
            elapsedMs = elapsedMs,
            transport = "UDP:53",
            answers = answers,
            authorityCount = nsCount
        )
    }

    private fun readDnsName(data: ByteArray, length: Int, startOffset: Int): Pair<String, Int> {
        val sb = StringBuilder()
        var pos = startOffset
        var jumped = false
        var returnOffset = startOffset
        var guard = 0

        while (pos < length && guard++ < 40) {
            val len = data[pos].toInt() and 0xFF
            if (len == 0) {
                if (!jumped) returnOffset = pos + 1
                break
            }
            if ((len and 0xC0) == 0xC0) {
                if (pos + 1 >= length) break
                val ptr = ((len and 0x3F) shl 8) or (data[pos + 1].toInt() and 0xFF)
                if (!jumped) returnOffset = pos + 2
                pos = ptr
                jumped = true
            } else {
                pos++
                if (pos + len > length) break
                if (sb.isNotEmpty()) sb.append('.')
                sb.append(String(data, pos, len, Charsets.UTF_8))
                pos += len
                if (!jumped) returnOffset = pos
            }
        }
        return sb.toString() to returnOffset
    }

    private fun decodeDnsRdata(data: ByteArray, length: Int, offset: Int, rdLen: Int, type: Int): String {
        return when (type) {
            1 -> if (rdLen == 4) {
                "${data[offset].toInt() and 0xFF}.${data[offset + 1].toInt() and 0xFF}.${data[offset + 2].toInt() and 0xFF}.${data[offset + 3].toInt() and 0xFF}"
            } else "${rdLen}B"
            28 -> if (rdLen == 16) {
                InetAddress.getByAddress(data.copyOfRange(offset, offset + 16)).hostAddress ?: "${rdLen}B"
            } else "${rdLen}B"
            2, 5, 12 -> readDnsName(data, length, offset).first
            15 -> {
                if (rdLen > 2) {
                    val pref = ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
                    val target = readDnsName(data, length, offset + 2).first
                    "$pref $target"
                } else "${rdLen}B"
            }
            16 -> {
                val out = StringBuilder()
                var p = offset
                val end = offset + rdLen
                while (p < end) {
                    val txtLen = data[p].toInt() and 0xFF
                    p++
                    val actual = txtLen.coerceAtMost(end - p)
                    if (actual > 0) {
                        out.append(String(data, p, actual, Charsets.UTF_8))
                        p += actual
                    }
                }
                out.toString()
            }
            else -> data.copyOfRange(offset, offset + rdLen.coerceAtMost(32))
                .joinToString(" ") { "%02X".format(it) }
        }
    }

    private fun dnsTypeName(type: Int): String = when (type) {
        1 -> "A"
        2 -> "NS"
        5 -> "CNAME"
        6 -> "SOA"
        12 -> "PTR"
        15 -> "MX"
        16 -> "TXT"
        28 -> "AAAA"
        else -> "TYPE$type"
    }

    private fun queryDnsOverHttps(qName: String, recordType: DnsRecordType, resolver: String): DnsLookupResult {
        val urlStr = when (resolver) {
            "8.8.8.8" -> "https://dns.google/resolve?name=$qName&type=${recordType.label}"
            else -> "https://cloudflare-dns.com/dns-query?name=$qName&type=${recordType.label}"
        }
        val startNs = System.nanoTime()
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 3500
            readTimeout = 3500
            setRequestProperty("Accept", "application/dns-json")
        }
        try {
            val code = conn.responseCode
            val body = (if (code in 200..299) conn.inputStream else conn.errorStream)
                ?.bufferedReader()?.readText().orEmpty()
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            val json = JSONObject(body)
            val status = json.optInt("Status", 0)
            val rcodeLabel = when (status) {
                0 -> "NOERROR"
                2 -> "SERVFAIL"
                3 -> "NXDOMAIN"
                else -> "RCODE_$status"
            }
            val answers = mutableListOf<DnsAnswerRecord>()
            val arr = json.optJSONArray("Answer")
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val obj = arr.optJSONObject(i) ?: continue
                    answers.add(
                        DnsAnswerRecord(
                            name = obj.optString("name", qName).trimEnd('.'),
                            typeLabel = dnsTypeName(obj.optInt("type", recordType.code)),
                            ttlSeconds = obj.optLong("TTL", 0L),
                            value = obj.optString("data", "").trim('"')
                        )
                    )
                }
            }
            return DnsLookupResult(
                queryName = qName,
                recordType = recordType,
                resolver = resolver,
                rcodeLabel = rcodeLabel,
                elapsedMs = elapsedMs,
                transport = "DoH (HTTPS)",
                answers = answers
            )
        } finally {
            conn.disconnect()
        }
    }

    // =========================================================================
    // 2. SSL/TLS & HTTP HEADERS INSPECTOR
    // =========================================================================

    suspend fun inspectSslAndHttp(rawInput: String, customPort: Int? = null): SslAndHttpReport = withContext(Dispatchers.IO) {
        val trimmed = rawInput.trim()
        if (trimmed.isBlank()) {
            return@withContext SslAndHttpReport(null, null)
        }
        val hasScheme = trimmed.startsWith("http://", ignoreCase = true) || trimmed.startsWith("https://", ignoreCase = true)
        val urlNormalized = if (hasScheme) trimmed else "https://$trimmed"
        val parsed = runCatching { URL(urlNormalized) }.getOrNull()
        val host = parsed?.host?.takeIf { it.isNotBlank() }
            ?: trimmed.removePrefix("https://").removePrefix("http://").substringBefore("/").substringBefore(":")
        val sslPort = customPort ?: parsed?.port?.takeIf { it > 0 } ?: 443

        coroutineScope {
            val httpDeferred = async { probeHttpEndpoint(urlNormalized) }
            val sslDeferred = async {
                if (urlNormalized.startsWith("http://", ignoreCase = true) && customPort == null) {
                    null
                } else {
                    inspectTlsCertificate(host, sslPort)
                }
            }
            SslAndHttpReport(httpDeferred.await(), sslDeferred.await())
        }
    }

    private fun probeHttpEndpoint(targetUrl: String): HttpProbeReport {
        val startNs = System.nanoTime()
        return try {
            val url = URL(targetUrl)
            val conn = (url.openConnection() as HttpURLConnection).apply {
                connectTimeout = 4500
                readTimeout = 4500
                instanceFollowRedirects = false
                requestMethod = "HEAD"
                setRequestProperty("User-Agent", "AfroWebServ-NetDiag/1.0")
            }
            if (conn is HttpsURLConnection) {
                val trustAll = arrayOf<TrustManager>(object : X509TrustManager {
                    override fun checkClientTrusted(c: Array<X509Certificate>?, a: String?) {}
                    override fun checkServerTrusted(c: Array<X509Certificate>?, a: String?) {}
                    override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
                })
                val sc = SSLContext.getInstance("TLS")
                sc.init(null, trustAll, SecureRandom())
                conn.sslSocketFactory = sc.socketFactory
                conn.hostnameVerifier = HostnameVerifier { _, _ -> true }
            }
            var code = conn.responseCode
            if (code == 405 || code == 501) {
                conn.disconnect()
                val getConn = (url.openConnection() as HttpURLConnection).apply {
                    connectTimeout = 4500
                    readTimeout = 4500
                    instanceFollowRedirects = false
                    requestMethod = "GET"
                }
                code = getConn.responseCode
                val msg = getConn.responseMessage ?: ""
                val headers = extractHeaders(getConn)
                getConn.disconnect()
                val elapsed = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                return HttpProbeReport(
                    url = targetUrl,
                    statusCode = code,
                    statusMessage = msg,
                    serverHeader = headers.firstOrNull { it.first.equals("Server", true) }?.second.orEmpty(),
                    contentType = headers.firstOrNull { it.first.equals("Content-Type", true) }?.second.orEmpty(),
                    redirectLocation = headers.firstOrNull { it.first.equals("Location", true) }?.second.orEmpty(),
                    latencyMs = elapsed,
                    headersSummary = headers
                )
            }
            val msg = conn.responseMessage ?: ""
            val headers = extractHeaders(conn)
            conn.disconnect()
            val elapsed = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            HttpProbeReport(
                url = targetUrl,
                statusCode = code,
                statusMessage = msg,
                serverHeader = headers.firstOrNull { it.first.equals("Server", true) }?.second.orEmpty(),
                contentType = headers.firstOrNull { it.first.equals("Content-Type", true) }?.second.orEmpty(),
                redirectLocation = headers.firstOrNull { it.first.equals("Location", true) }?.second.orEmpty(),
                latencyMs = elapsed,
                headersSummary = headers
            )
        } catch (e: Exception) {
            val elapsed = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            HttpProbeReport(
                url = targetUrl,
                statusCode = 0,
                statusMessage = "",
                serverHeader = "",
                contentType = "",
                redirectLocation = "",
                latencyMs = elapsed,
                headersSummary = emptyList(),
                error = e.message ?: "Connexion HTTP impossible"
            )
        }
    }

    private fun extractHeaders(conn: HttpURLConnection): List<Pair<String, String>> {
        val list = mutableListOf<Pair<String, String>>()
        conn.headerFields.forEach { (k, vals) ->
            if (!k.isNullOrBlank() && vals != null && list.size < 16) {
                list.add(k to vals.joinToString("; "))
            }
        }
        return list
    }

    private fun inspectTlsCertificate(host: String, port: Int): SslCertificateReport {
        val startNs = System.nanoTime()
        return try {
            var capturedChain: Array<X509Certificate> = emptyArray()
            val capturingTm = object : X509TrustManager {
                override fun checkClientTrusted(c: Array<X509Certificate>?, a: String?) {}
                override fun checkServerTrusted(c: Array<X509Certificate>?, a: String?) {
                    if (c != null) capturedChain = c
                }
                override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
            }
            val sslCtx = SSLContext.getInstance("TLS")
            sslCtx.init(null, arrayOf<TrustManager>(capturingTm), SecureRandom())
            val socket = sslCtx.socketFactory.createSocket() as SSLSocket
            socket.use { s ->
                val isIp = host.all { it.isDigit() || it == '.' || it == ':' }
                if (!isIp && Build.VERSION.SDK_INT >= Build.VERSION_CODES.N) {
                    val params = s.sslParameters
                    params.serverNames = listOf(SNIHostName(host))
                    s.sslParameters = params
                }
                s.connect(InetSocketAddress(host, port), 4500)
                s.soTimeout = 4500
                s.startHandshake()
                val handshakeMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
                val session = s.session
                val certs = if (capturedChain.isNotEmpty()) {
                    capturedChain.toList()
                } else {
                    session.peerCertificates.filterIsInstance<X509Certificate>()
                }
                val leaf = certs.firstOrNull()
                    ?: return SslCertificateReport(
                        host = host, port = port, protocol = session.protocol, cipherSuite = session.cipherSuite,
                        subject = "", issuer = "", serialHex = "", validFrom = "", validUntil = "",
                        daysRemaining = 0, isExpired = false, isTrustedBySystem = false,
                        signatureAlgorithm = "", sha256Fingerprint = "", subjectAltNames = emptyList(),
                        handshakeMs = handshakeMs, error = "Aucun certificat X.509 présenté"
                    )

                val trustedBySystem = runCatching {
                    val tmf = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
                    tmf.init(null as java.security.KeyStore?)
                    val defaultTm = tmf.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
                    defaultTm?.checkServerTrusted(certs.toTypedArray(), "RSA")
                    true
                }.getOrDefault(false)

                val df = SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.US)
                val now = System.currentTimeMillis()
                val daysRemaining = (leaf.notAfter.time - now) / 86_400_000L
                val sans = runCatching {
                    leaf.subjectAlternativeNames?.mapNotNull { entry ->
                        entry.getOrNull(1)?.toString()
                    } ?: emptyList()
                }.getOrDefault(emptyList())
                val fp = MessageDigest.getInstance("SHA-256").digest(leaf.encoded)
                    .joinToString(":") { "%02X".format(it) }

                SslCertificateReport(
                    host = host,
                    port = port,
                    protocol = session.protocol ?: "TLS",
                    cipherSuite = session.cipherSuite ?: "",
                    subject = leaf.subjectX500Principal?.name.orEmpty(),
                    issuer = leaf.issuerX500Principal?.name.orEmpty(),
                    serialHex = leaf.serialNumber.toString(16).uppercase(Locale.ROOT),
                    validFrom = df.format(leaf.notBefore),
                    validUntil = df.format(leaf.notAfter),
                    daysRemaining = daysRemaining,
                    isExpired = now > leaf.notAfter.time,
                    isTrustedBySystem = trustedBySystem,
                    signatureAlgorithm = leaf.sigAlgName ?: "",
                    sha256Fingerprint = fp,
                    subjectAltNames = sans.take(12),
                    handshakeMs = handshakeMs
                )
            }
        } catch (e: Exception) {
            val handshakeMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            SslCertificateReport(
                host = host, port = port, protocol = "", cipherSuite = "",
                subject = "", issuer = "", serialHex = "", validFrom = "", validUntil = "",
                daysRemaining = 0, isExpired = false, isTrustedBySystem = false,
                signatureAlgorithm = "", sha256Fingerprint = "", subjectAltNames = emptyList(),
                handshakeMs = handshakeMs, error = e.message ?: "Handshake TLS échoué"
            )
        }
    }

    // =========================================================================
    // 3. RAW TCP CLIENT & BANNER GRABBER
    // =========================================================================

    suspend fun runRawTcpClient(
        host: String,
        port: Int,
        payloadEscaped: String,
        readTimeoutMs: Int = 2200
    ): RawTcpResult = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        if (cleanHost.isBlank() || port !in 1..65535) {
            return@withContext RawTcpResult(
                host = cleanHost, port = port, connected = false, connectMs = 0L, totalMs = 0L,
                bytesReceived = 0, responseText = "", hexPreview = "", error = "Hôte ou port invalide (1–65535)"
            )
        }
        val t0 = System.nanoTime()
        return@withContext try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(cleanHost, port), 3500)
                val connectMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                val input = socket.getInputStream()
                val out = socket.getOutputStream()
                val captured = ByteArrayOutputStream()
                val buf = ByteArray(4096)

                // If sending payload, briefly check for an immediate server greeting (450ms) first, then write
                if (payloadEscaped.isNotEmpty()) {
                    socket.soTimeout = 450
                    runCatching {
                        val n = input.read(buf)
                        if (n > 0) captured.write(buf, 0, n)
                    }
                    val actualPayload = payloadEscaped
                        .replace("\\r", "\r")
                        .replace("\\n", "\n")
                        .replace("\\t", "\t")
                    out.write(actualPayload.toByteArray(Charsets.UTF_8))
                    out.flush()
                }

                socket.soTimeout = readTimeoutMs
                var rounds = 0
                while (rounds++ < 6 && captured.size() < 16384) {
                    val read = try {
                        input.read(buf)
                    } catch (_: Exception) {
                        -1
                    }
                    if (read <= 0) break
                    captured.write(buf, 0, read)
                    if (input.available() == 0) {
                        socket.soTimeout = 350
                    }
                }
                val totalMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
                val bytes = captured.toByteArray()
                val text = bytes.toString(Charsets.UTF_8)
                    .map { ch -> if (ch == '\r' || ch == '\n' || ch == '\t' || !ch.isISOControl()) ch else '.' }
                    .joinToString("")
                val hex = formatHexDump(bytes, limit = 256)
                RawTcpResult(
                    host = cleanHost,
                    port = port,
                    connected = true,
                    connectMs = connectMs,
                    totalMs = totalMs,
                    bytesReceived = bytes.size,
                    responseText = text,
                    hexPreview = hex
                )
            }
        } catch (e: Exception) {
            val totalMs = ((System.nanoTime() - t0) / 1_000_000L).coerceAtLeast(1L)
            RawTcpResult(
                host = cleanHost, port = port, connected = false, connectMs = 0L, totalMs = totalMs,
                bytesReceived = 0, responseText = "", hexPreview = "", error = e.message ?: "Connexion TCP refusée"
            )
        }
    }

    private fun formatHexDump(bytes: ByteArray, limit: Int): String {
        if (bytes.isEmpty()) return ""
        val slice = bytes.copyOfRange(0, bytes.size.coerceAtMost(limit))
        val sb = StringBuilder()
        var i = 0
        while (i < slice.size) {
            val end = (i + 16).coerceAtMost(slice.size)
            val hexPart = (i until end).joinToString(" ") { "%02X".format(slice[it]) }
            val asciiPart = (i until end).joinToString("") { idx ->
                val c = slice[idx].toInt() and 0xFF
                if (c in 32..126) c.toChar().toString() else "."
            }
            sb.append("%04X  %-47s  %s\n".format(i, hexPart, asciiPart))
            i += 16
        }
        if (bytes.size > limit) {
            sb.append("… (+${bytes.size - limit} octets)")
        }
        return sb.toString().trimEnd()
    }

    // =========================================================================
    // 4. MAC OUI LOOKUP, PUBLIC IP / ASN & WHOIS (:43)
    // =========================================================================

    fun inspectMacAddress(context: Context, rawMac: String): MacLookupResult {
        val hex = rawMac.uppercase(Locale.ROOT).filter { it in '0'..'9' || it in 'A'..'F' }
        if (hex.length < 6) {
            return MacLookupResult(
                isValid = false, colonFormat = "", dashFormat = "", ciscoFormat = "",
                ipv6LinkLocal = "", ouiPrefix = "", vendor = "",
                isLocallyAdministered = false, isMulticast = false
            )
        }
        val firstByte = hex.substring(0, 2).toInt(16)
        val isLaa = (firstByte and 0x02) != 0
        val isMc = (firstByte and 0x01) != 0
        val oui = hex.substring(0, 6)
        val vendor = getOuiMap(context)[oui].orEmpty()

        if (hex.length < 12) {
            val partialPairs = hex.chunked(2).joinToString(":")
            return MacLookupResult(
                isValid = false,
                colonFormat = partialPairs,
                dashFormat = hex.chunked(2).joinToString("-"),
                ciscoFormat = "",
                ipv6LinkLocal = "",
                ouiPrefix = oui.chunked(2).joinToString(":"),
                vendor = vendor,
                isLocallyAdministered = isLaa,
                isMulticast = isMc
            )
        }
        val full12 = hex.substring(0, 12)
        val pairs = full12.chunked(2)
        // Compute EUI-64 IPv6 Link-Local
        val euiFirst = (firstByte xor 0x02)
        val euiHex = "%02x".format(euiFirst) + full12.substring(2, 6).lowercase(Locale.ROOT) +
            "fffe" + full12.substring(6, 12).lowercase(Locale.ROOT)
        val ipv6Ll = "fe80::${euiHex.substring(0, 4)}:${euiHex.substring(4, 8)}:${euiHex.substring(8, 12)}:${euiHex.substring(12, 16)}"

        return MacLookupResult(
            isValid = true,
            colonFormat = pairs.joinToString(":"),
            dashFormat = pairs.joinToString("-"),
            ciscoFormat = full12.lowercase(Locale.ROOT).chunked(4).joinToString("."),
            ipv6LinkLocal = ipv6Ll,
            ouiPrefix = oui.chunked(2).joinToString(":"),
            vendor = vendor,
            isLocallyAdministered = isLaa,
            isMulticast = isMc
        )
    }

    suspend fun fetchPublicIpInfo(): PublicIpReport = withContext(Dispatchers.IO) {
        // Primary: ipwho.is (detailed ASN/ISP/Geo JSON)
        val primary = runCatching {
            val body = httpGetText("https://ipwho.is/")
            val json = JSONObject(body)
            if (!json.optBoolean("success", true)) error(json.optString("message", "ipwho.is error"))
            val conn = json.optJSONObject("connection")
            val tz = json.optJSONObject("timezone")
            PublicIpReport(
                ip = json.optString("ip"),
                isp = conn?.optString("isp").orEmpty(),
                org = conn?.optString("org").orEmpty(),
                asn = conn?.optInt("asn", 0)?.takeIf { it > 0 }?.let { "AS$it" }.orEmpty(),
                city = json.optString("city"),
                region = json.optString("region"),
                country = json.optString("country"),
                timezone = tz?.optString("id").orEmpty()
            )
        }.getOrNull()
        if (primary != null && primary.ip.isNotBlank()) return@withContext primary

        // Fallback: ipapi.co
        val secondary = runCatching {
            val body = httpGetText("https://ipapi.co/json/")
            val json = JSONObject(body)
            PublicIpReport(
                ip = json.optString("ip"),
                isp = json.optString("org"),
                org = json.optString("org"),
                asn = json.optString("asn"),
                city = json.optString("city"),
                region = json.optString("region"),
                country = json.optString("country_name"),
                timezone = json.optString("timezone")
            )
        }.getOrNull()
        if (secondary != null && secondary.ip.isNotBlank()) return@withContext secondary

        // Minimal fallback: api.ipify.org
        runCatching {
            val body = httpGetText("https://api.ipify.org?format=json")
            val json = JSONObject(body)
            PublicIpReport(
                ip = json.optString("ip"),
                isp = "", org = "", asn = "", city = "", region = "", country = "", timezone = ""
            )
        }.getOrElse { e ->
            PublicIpReport("", "", "", "", "", "", "", "", error = e.message ?: "Impossible de récupérer l'IP publique")
        }
    }

    private fun httpGetText(urlStr: String): String {
        val conn = (URL(urlStr).openConnection() as HttpURLConnection).apply {
            connectTimeout = 4500
            readTimeout = 4500
            setRequestProperty("User-Agent", "AfroWebServ-Toolbox/1.0")
        }
        try {
            val code = conn.responseCode
            val stream = if (code in 200..299) conn.inputStream else conn.errorStream
            val text = stream?.bufferedReader()?.readText().orEmpty()
            if (code !in 200..299) error("HTTP $code")
            return text
        } finally {
            conn.disconnect()
        }
    }

    suspend fun queryWhois(rawTarget: String): WhoisReport = withContext(Dispatchers.IO) {
        val clean = rawTarget.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
        if (clean.isBlank()) {
            return@withContext WhoisReport(rawTarget, emptyList(), emptyList(), "", 0L, "Domaine ou IP requis")
        }
        val startNs = System.nanoTime()
        return@withContext try {
            val chain = mutableListOf("whois.iana.org")
            var body = queryWhoisServer("whois.iana.org", clean)
            val referServer = Regex("(?im)^(?:refer|whois):\\s*(\\S+)").find(body)?.groupValues?.get(1)?.trim()
            if (!referServer.isNullOrBlank() && !referServer.equals("whois.iana.org", ignoreCase = true)) {
                chain.add(referServer)
                val referredBody = runCatching { queryWhoisServer(referServer, clean) }.getOrNull()
                if (!referredBody.isNullOrBlank()) {
                    body = referredBody
                    // Some thin registries (e.g. .com/.net Verisign) have a second "Registrar WHOIS Server:"
                    val registrarWhois = Regex("(?im)^\\s*Registrar WHOIS Server:\\s*(\\S+)").find(body)?.groupValues?.get(1)?.trim()
                    if (!registrarWhois.isNullOrBlank() && !registrarWhois.equals(referServer, true) && registrarWhois.contains(".")) {
                        runCatching { queryWhoisServer(registrarWhois, clean) }.getOrNull()?.let { deep ->
                            if (deep.length > 80) {
                                chain.add(registrarWhois)
                                body = deep
                            }
                        }
                    }
                }
            }
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            val summary = extractWhoisSummary(body)
            WhoisReport(
                query = clean,
                serverChain = chain,
                summaryFields = summary,
                rawResponse = body.trim(),
                elapsedMs = elapsedMs
            )
        } catch (e: Exception) {
            val elapsedMs = ((System.nanoTime() - startNs) / 1_000_000L).coerceAtLeast(1L)
            WhoisReport(clean, emptyList(), emptyList(), "", elapsedMs, e.message ?: "Requête WHOIS (:43) échouée")
        }
    }

    private fun queryWhoisServer(server: String, query: String): String {
        Socket().use { socket ->
            socket.connect(InetSocketAddress(server, 43), 4500)
            socket.soTimeout = 4500
            val out = socket.getOutputStream()
            val payload = if (server.contains("arin.net", true)) "n + $query\r\n" else "$query\r\n"
            out.write(payload.toByteArray(Charsets.US_ASCII))
            out.flush()
            return socket.getInputStream().bufferedReader().readText()
        }
    }

    private fun extractWhoisSummary(raw: String): List<Pair<String, String>> {
        val keys = listOf(
            "Domain Name" to "Domaine",
            "Registrar" to "Registrar",
            "Creation Date" to "Création",
            "Registry Expiry Date" to "Expiration",
            "Updated Date" to "Mise à jour",
            "Organization" to "Organisation",
            "OrgName" to "Organisation",
            "netname" to "Netname",
            "descr" to "Description",
            "country" to "Pays",
            "CIDR" to "CIDR",
            "inetnum" to "Plage IP",
            "Name Server" to "Serveurs DNS",
            "nserver" to "Serveurs DNS"
        )
        val result = mutableListOf<Pair<String, String>>()
        val seenValues = mutableSetOf<String>()
        raw.lineSequence().forEach { line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("%") || trimmed.startsWith("#")) return@forEach
            val colon = trimmed.indexOf(':')
            if (colon <= 0) return@forEach
            val k = trimmed.substring(0, colon).trim()
            val v = trimmed.substring(colon + 1).trim()
            if (v.isBlank()) return@forEach
            val matched = keys.firstOrNull { it.first.equals(k, ignoreCase = true) }
            if (matched != null && seenValues.add("${matched.second}:$v") && result.size < 14) {
                result.add(matched.second to v)
            }
        }
        return result
    }

    // =========================================================================
    // 5. LOCAL SYSTEM INTERFACES, ROUTES, DNS & ARP NEIGHBOR TABLE
    // =========================================================================

    @Suppress("DEPRECATION")
    suspend fun collectSystemNetworkSnapshot(context: Context): LocalSystemNetworkSnapshot = withContext(Dispatchers.IO) {
        val cm = context.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val activeNetwork = cm?.activeNetwork
        val caps = activeNetwork?.let { cm.getNetworkCapabilities(it) }
        val linkProps = activeNetwork?.let { cm.getLinkProperties(it) }

        val transportLabels = buildList {
            if (caps != null) {
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) add("Wi-Fi")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) add("Ethernet")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) add("Cellulaire")
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) add("VPN")
            }
        }

        val dnsServers = linkProps?.dnsServers?.mapNotNull { it.hostAddress }.orEmpty()
        val routes = linkProps?.routes?.map { r ->
            val gw = r.gateway?.hostAddress ?: "direct"
            val dest = r.destination.toString()
            "$dest via $gw (${r.getInterface() ?: linkProps.interfaceName.orEmpty()})"
        }?.take(12).orEmpty()
        val searchDomains = linkProps?.domains.orEmpty()

        val wm = context.applicationContext.getSystemService(Context.WIFI_SERVICE) as? WifiManager
        val wifiInfo = runCatching { wm?.connectionInfo }.getOrNull()
        val linkSpeed = wifiInfo?.linkSpeed?.takeIf { it > 0 }
        val freq = wifiInfo?.frequency?.takeIf { it > 0 }
        val rssi = wifiInfo?.rssi?.takeIf { it in -120..-1 }

        val interfaces = runCatching {
            Collections.list(NetworkInterface.getNetworkInterfaces()).mapNotNull { ni ->
                val ipv4 = mutableListOf<String>()
                val ipv6 = mutableListOf<String>()
                ni.interfaceAddresses.forEach { ia ->
                    val addr = ia.address
                    val hostStr = addr.hostAddress?.substringBefore("%") ?: return@forEach
                    when (addr) {
                        is Inet4Address -> ipv4.add("$hostStr/${ia.networkPrefixLength}")
                        is Inet6Address -> ipv6.add("$hostStr/${ia.networkPrefixLength}")
                    }
                }
                if (ipv4.isEmpty() && ipv6.isEmpty() && !ni.isUp) return@mapNotNull null
                val macStr = runCatching {
                    ni.hardwareAddress?.joinToString(":") { "%02X".format(it) }.orEmpty()
                }.getOrDefault("")
                val name = ni.name.orEmpty()
                val isVpn = name.startsWith("tun") || name.startsWith("wg") || name.startsWith("ppp") || name.startsWith("zt")
                LocalInterfaceDetail(
                    name = name,
                    mac = macStr,
                    mtu = runCatching { ni.mtu }.getOrDefault(0),
                    isUp = runCatching { ni.isUp }.getOrDefault(false),
                    isLoopback = runCatching { ni.isLoopback }.getOrDefault(false),
                    isVirtualOrVpn = isVpn,
                    ipv4List = ipv4,
                    ipv6List = ipv6
                )
            }.sortedWith(compareByDescending<LocalInterfaceDetail> { it.isUp }.thenBy { it.isLoopback }.thenBy { it.name })
        }.getOrDefault(emptyList())

        val arpMap = linkedMapOf<String, ArpNeighborEntry>()
        val macRegex = Regex("""([0-9a-fA-F]{2}:){5}[0-9a-fA-F]{2}""")
        runCatching {
            val proc = ProcessBuilder("/system/bin/ip", "neigh", "show").redirectErrorStream(true).start()
            val lines = BufferedReader(InputStreamReader(proc.inputStream)).use { it.readLines() }
            proc.waitFor()
            lines.forEach { line ->
                val parts = line.trim().split(Regex("\\s+"))
                val ip = parts.firstOrNull().orEmpty()
                val mac = macRegex.find(line)?.value?.uppercase(Locale.ROOT).orEmpty()
                val devIdx = parts.indexOf("dev")
                val iface = if (devIdx >= 0 && devIdx + 1 < parts.size) parts[devIdx + 1] else ""
                val state = parts.lastOrNull()?.takeIf { it in listOf("REACHABLE", "STALE", "DELAY", "PROBE", "PERMANENT", "FAILED", "INCOMPLETE") }.orEmpty()
                if (ip.isNotBlank() && mac.isNotBlank()) {
                    arpMap["$ip|$mac"] = ArpNeighborEntry(
                        ip = ip,
                        mac = mac,
                        interfaceName = iface,
                        state = state.ifBlank { "ARP" },
                        vendor = lookupVendorForMac(context, mac)
                    )
                }
            }
        }
        runCatching {
            val f = File("/proc/net/arp")
            if (f.canRead()) {
                f.readLines().drop(1).forEach { line ->
                    val cols = line.trim().split(Regex("\\s+"))
                    if (cols.size >= 6) {
                        val ip = cols[0]
                        val mac = cols[3].uppercase(Locale.ROOT)
                        val iface = cols[5]
                        if (ip.count { it == '.' } == 3 && mac != "00:00:00:00:00:00" && macRegex.matches(mac) && "$ip|$mac" !in arpMap) {
                            arpMap["$ip|$mac"] = ArpNeighborEntry(
                                ip = ip,
                                mac = mac,
                                interfaceName = iface,
                                state = if (cols[2] == "0x2") "REACHABLE" else "STALE",
                                vendor = lookupVendorForMac(context, mac)
                            )
                        }
                    }
                }
            }
        }

        LocalSystemNetworkSnapshot(
            transportSummary = transportLabels.ifEmpty { listOf("Hors ligne / Local") }.joinToString(" + "),
            activeInterface = linkProps?.interfaceName.orEmpty(),
            dnsServers = dnsServers,
            routes = routes,
            searchDomains = searchDomains,
            wifiLinkSpeedMbps = linkSpeed,
            wifiFrequencyMhz = freq,
            wifiRssiDbm = rssi,
            interfaces = interfaces,
            arpEntries = arpMap.values.toList(),
            capturedAt = SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date())
        )
    }

    // =========================================================================
    // 6. IT TECHNICIAN REFERENCE MEMENTO (Ports, PoE, RJ45, Multi-Vendor CLI)
    // =========================================================================

    val portReferenceList: List<PortReferenceItem> = listOf(
        PortReferenceItem("20 / 21", "TCP", "FTP", "Transfert", "Transfert de fichiers (données & contrôle)"),
        PortReferenceItem("22", "TCP", "SSH / SFTP / SCP", "Admin", "Administration chiffrée CLI & transfert"),
        PortReferenceItem("23", "TCP", "Telnet", "Admin", "Console texte non chiffrée (legacy switchs)"),
        PortReferenceItem("25", "TCP", "SMTP", "Mail", "Relais messagerie sortante serveur-à-serveur"),
        PortReferenceItem("53", "UDP/TCP", "DNS", "Réseau", "Résolution de noms et transferts de zone"),
        PortReferenceItem("67 / 68", "UDP", "DHCP", "Réseau", "Attribution automatique IPv4 (Serveur 67 / Client 68)"),
        PortReferenceItem("69", "UDP", "TFTP", "Réseau", "Démarrage PXE / flash firmware switch & routeur"),
        PortReferenceItem("80", "TCP", "HTTP", "Web", "Web non chiffré / WebFig / portail captif"),
        PortReferenceItem("110", "TCP", "POP3", "Mail", "Réception e-mails (995 en POP3S)"),
        PortReferenceItem("123", "UDP", "NTP", "Réseau", "Synchronisation horloge réseau"),
        PortReferenceItem("135 / 445", "TCP", "RPC / SMB", "Windows/AD", "Partage fichiers Windows, Active Directory, GPO"),
        PortReferenceItem("143 / 993", "TCP", "IMAP / IMAPS", "Mail", "Synchronisation messagerie"),
        PortReferenceItem("161 / 162", "UDP", "SNMP / Trap", "Supervision", "Supervision MIB (161) et alertes Trap (162)"),
        PortReferenceItem("179", "TCP", "BGP", "Routage", "Protocole de routage inter-AS opérateur"),
        PortReferenceItem("389 / 636", "TCP", "LDAP / LDAPS", "Windows/AD", "Annuaire Active Directory / OpenLDAP"),
        PortReferenceItem("443", "TCP/UDP", "HTTPS / QUIC", "Web", "Web TLS chiffré & HTTP/3"),
        PortReferenceItem("500 / 4500", "UDP", "IKEv2 / IPsec", "VPN", "Négociation VPN IPsec & NAT-Traversal"),
        PortReferenceItem("514", "UDP", "Syslog", "Supervision", "Collecte centralisée des journaux"),
        PortReferenceItem("554", "TCP/UDP", "RTSP", "Vidéo/IoT", "Flux caméras IP / NVR"),
        PortReferenceItem("587 / 465", "TCP", "SMTP Submission", "Mail", "Envoi authentifié TLS"),
        PortReferenceItem("1194", "UDP/TCP", "OpenVPN", "VPN", "Tunnel VPN SSL/TLS"),
        PortReferenceItem("1433", "TCP", "MS SQL Server", "Bases", "Base de données Microsoft SQL"),
        PortReferenceItem("1701 / 1723", "UDP/TCP", "L2TP / PPTP", "VPN", "Tunnels VPN legacy"),
        PortReferenceItem("1812 / 1813", "UDP", "RADIUS Auth/Acct", "Réseau", "Authentification Hotspot, PPPoE & 802.1X"),
        PortReferenceItem("1883 / 8883", "TCP", "MQTT / MQTTS", "Vidéo/IoT", "Messagerie objets connectés IoT"),
        PortReferenceItem("2049", "TCP/UDP", "NFS", "Transfert", "Partage fichiers UNIX / NAS"),
        PortReferenceItem("3306", "TCP", "MySQL / MariaDB", "Bases", "Serveur base de données SQL"),
        PortReferenceItem("3389", "TCP/UDP", "RDP", "Admin", "Bureau à distance Windows"),
        PortReferenceItem("3799", "UDP", "RADIUS CoA", "Réseau", "Déconnexion/changement profil à la volée (RFC 5176)"),
        PortReferenceItem("5060 / 5061", "UDP/TCP", "SIP / SIPS", "VoIP", "Signalisation téléphonie IPBX / Asterisk"),
        PortReferenceItem("5432", "TCP", "PostgreSQL", "Bases", "Base de données PostgreSQL"),
        PortReferenceItem("5678", "UDP", "MNDP", "Équipements", "Découverte voisins MikroTik"),
        PortReferenceItem("5900", "TCP", "VNC", "Admin", "Contrôle d'écran à distance"),
        PortReferenceItem("6379", "TCP", "Redis", "Bases", "Cache mémoire Redis"),
        PortReferenceItem("8080 / 8443", "TCP", "HTTP Alt / UniFi", "Équipements", "Tomcat, Proxy, contrôleurs Wi-Fi"),
        PortReferenceItem("8291", "TCP", "WinBox", "Équipements", "Console native MikroTik RouterOS"),
        PortReferenceItem("8728 / 8729", "TCP", "RouterOS API", "Équipements", "API binaire MikroTik / Mikhmon (8729 TLS)"),
        PortReferenceItem("9100", "TCP", "RAW Print", "Réseau", "Impression directe JetDirect / thermiques"),
        PortReferenceItem("10001", "UDP", "UBNT Discovery", "Équipements", "Découverte antennes & switchs Ubiquiti"),
        PortReferenceItem("51820", "UDP", "WireGuard", "VPN", "Tunnel VPN rapide WireGuard")
    )

    val poeStandards: List<PoeStandardSpec> = listOf(
        PoeStandardSpec(
            standard = "IEEE 802.3af",
            commonName = "PoE (Type 1)",
            maxSourcePower = "15.4 W",
            minPdPower = "12.95 W",
            voltageRange = "44 – 57 V DC",
            pairsUsed = "Mode A (1-2, 3-6) ou B (4-5, 7-8)",
            typicalUse = "Téléphones VoIP, petits AP Wi-Fi, caméras fixes"
        ),
        PoeStandardSpec(
            standard = "IEEE 802.3at",
            commonName = "PoE+ (Type 2)",
            maxSourcePower = "30.0 W",
            minPdPower = "25.5 W",
            voltageRange = "50 – 57 V DC",
            pairsUsed = "2 paires (Mode A ou Mode B)",
            typicalUse = "Bornes Wi-Fi 6/6E, caméras PTZ, petits switchs"
        ),
        PoeStandardSpec(
            standard = "IEEE 802.3bt",
            commonName = "PoE++ (Type 3)",
            maxSourcePower = "60.0 W",
            minPdPower = "51.0 W",
            voltageRange = "50 – 57 V DC",
            pairsUsed = "4 paires simultanées (1-2, 3-6, 4-5, 7-8)",
            typicalUse = "AP haute densité, visioconférence, switchs pass-through"
        ),
        PoeStandardSpec(
            standard = "IEEE 802.3bt",
            commonName = "PoE++ / UPoE (Type 4)",
            maxSourcePower = "90 – 100 W",
            minPdPower = "71.3 W",
            voltageRange = "52 – 57 V DC",
            pairsUsed = "4 paires simultanées",
            typicalUse = "Caméras chauffantes PTZ, écrans, points d'accès multi-radio"
        ),
        PoeStandardSpec(
            standard = "PoE Passif 24V",
            commonName = "Ubiquiti / MikroTik Legacy",
            maxSourcePower = "12 – 24 W",
            minPdPower = "Attention : pas de négociation !",
            voltageRange = "24 V DC fixe",
            pairsUsed = "+ sur 4-5, − sur 7-8 (2 paires)",
            typicalUse = "Antennes airMAX M/AC, CPE MikroTik LHG/SXT (ne pas brancher sur équipement non compatible)"
        )
    )

    val rj45Pinouts: List<Rj45PinSpec> = listOf(
        Rj45PinSpec(1, "Blanc / Orange", "Blanc / Vert", 0xFFFFFFFFL, 0xFFEF6C00L, 0xFFFFFFFFL, 0xFF1B8E4FL, "TX+", "BI_DA+"),
        Rj45PinSpec(2, "Orange", "Vert", 0xFFEF6C00L, null, 0xFF1B8E4FL, null, "TX−", "BI_DA−"),
        Rj45PinSpec(3, "Blanc / Vert", "Blanc / Orange", 0xFFFFFFFFL, 0xFF1B8E4FL, 0xFFFFFFFFL, 0xFFEF6C00L, "RX+", "BI_DB+"),
        Rj45PinSpec(4, "Bleu", "Bleu", 0xFF1565C0L, null, 0xFF1565C0L, null, "PoE+", "BI_DC+"),
        Rj45PinSpec(5, "Blanc / Bleu", "Blanc / Bleu", 0xFFFFFFFFL, 0xFF1565C0L, 0xFFFFFFFFL, 0xFF1565C0L, "PoE+", "BI_DC−"),
        Rj45PinSpec(6, "Vert", "Orange", 0xFF1B8E4FL, null, 0xFFEF6C00L, null, "RX−", "BI_DB−"),
        Rj45PinSpec(7, "Blanc / Marron", "Blanc / Marron", 0xFFFFFFFFL, 0xFF6D4C41L, 0xFFFFFFFFL, 0xFF6D4C41L, "PoE−", "BI_DD+"),
        Rj45PinSpec(8, "Marron", "Marron", 0xFF6D4C41L, null, 0xFF6D4C41L, null, "PoE−", "BI_DD−")
    )

    val vendorCliComparisons: List<VendorCliComparison> = listOf(
        VendorCliComparison(
            task = "Voir les interfaces & IP",
            mikrotik = "/ip/address/print\n/interface/print stats",
            ciscoIos = "show ip interface brief",
            linux = "ip -br addr show\nip -s link",
            edgeOs = "show interfaces"
        ),
        VendorCliComparison(
            task = "Table de routage",
            mikrotik = "/ip/route/print",
            ciscoIos = "show ip route",
            linux = "ip route show",
            edgeOs = "show ip route"
        ),
        VendorCliComparison(
            task = "Table ARP / Voisins",
            mikrotik = "/ip/arp/print\n/ip/neighbor/print",
            ciscoIos = "show ip arp\nshow cdp neighbors",
            linux = "ip neigh show",
            edgeOs = "show arp"
        ),
        VendorCliComparison(
            task = "Créer VLAN 20 sur port",
            mikrotik = "/interface/vlan/add name=vlan20 vlan-id=20 interface=ether2",
            ciscoIos = "vlan 20\nint g0/1.20\n encapsulation dot1Q 20",
            linux = "ip link add link eth0 name eth0.20 type vlan id 20",
            edgeOs = "set interfaces ethernet eth1 vif 20 address 10.20.0.1/24"
        ),
        VendorCliComparison(
            task = "Sauvegarder la configuration",
            mikrotik = "/export file=backup\n/system/backup/save",
            ciscoIos = "copy running-config startup-config (wr)",
            linux = "netplan apply / nft list ruleset > /etc/nftables.conf",
            edgeOs = "commit ; save"
        ),
        VendorCliComparison(
            task = "Baux DHCP actifs",
            mikrotik = "/ip/dhcp-server/lease/print",
            ciscoIos = "show ip dhcp binding",
            linux = "cat /var/lib/dhcp/dhcpd.leases",
            edgeOs = "show dhcp leases"
        )
    )
}
