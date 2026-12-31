package com.aesoltec.afrowebserv.data.security.assessment

import com.aesoltec.afrowebserv.data.util.CsvUtils
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale

data class DissectedPacket(
    val index: Int,
    val timestampSec: Long,
    val timestampMicros: Long,
    val lengthBytes: Int,
    val protocol: String,
    val srcIp: String,
    val srcPort: Int?,
    val dstIp: String,
    val dstPort: Int?,
    val flagsSummary: String,
    val appSummary: String
)

data class PcapSummaryReport(
    val totalPackets: Int,
    val totalBytes: Long,
    val linkTypeLabel: String,
    val protocolCounts: Map<String, Int>,
    val topTalkers: List<Pair<String, Int>>,
    val dnsQueries: List<String>,
    val httpTransactions: List<String>,
    val packets: List<DissectedPacket>,
    val error: String? = null
)

/**
 * Inspecteur & Dissecteur PCAP pur Kotlin (Mode 1 sans root).
 * Analyse les captures `.pcap` multi-sources (Wireshark, tcpdump, tshark, pare-feux, serveurs ou routeurs)
 * et génère des captures `.pcap` standards à partir des échanges diagnostiques locaux.
 */
object PcapInspectorEngine {

    private const val MAX_PACKETS_IN_MEMORY = 500
    private const val LINK_ETHERNET = 1
    private const val LINK_RAW = 101
    private const val LINK_LINUX_SLL = 113
    private const val LINK_IPV4 = 228

    fun parsePcap(bytes: ByteArray): PcapSummaryReport {
        if (bytes.size < 24) {
            return emptyReport("Fichier PCAP invalide ou trop court (${bytes.size} octets).")
        }
        val magicLE = ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.LITTLE_ENDIAN).int
        val magicBE = ByteBuffer.wrap(bytes, 0, 4).order(ByteOrder.BIG_ENDIAN).int

        val byteOrder: ByteOrder
        val isNano: Boolean
        when {
            magicLE == 0xA1B2C3D4.toInt() -> {
                byteOrder = ByteOrder.LITTLE_ENDIAN
                isNano = false
            }
            magicLE == 0xA1B23C4D.toInt() -> {
                byteOrder = ByteOrder.LITTLE_ENDIAN
                isNano = true
            }
            magicBE == 0xA1B2C3D4.toInt() -> {
                byteOrder = ByteOrder.BIG_ENDIAN
                isNano = false
            }
            magicBE == 0xA1B23C4D.toInt() -> {
                byteOrder = ByteOrder.BIG_ENDIAN
                isNano = true
            }
            else -> return emptyReport("En-tête magique PCAP non reconnu (pcapng non supporté ; exportez en format libpcap standard).")
        }

        val headerBuf = ByteBuffer.wrap(bytes, 0, 24).order(byteOrder)
        val linkType = headerBuf.getInt(20)
        val linkLabel = when (linkType) {
            LINK_ETHERNET -> "Ethernet (DLT_EN10MB)"
            LINK_RAW -> "Raw IP (DLT_RAW)"
            LINK_LINUX_SLL -> "Linux Cooked (DLT_LINUX_SLL)"
            LINK_IPV4 -> "Raw IPv4 (DLT_IPV4)"
            else -> "LinkType #$linkType"
        }

        var pos = 24
        var totalPackets = 0
        var totalBytes = 0L
        val protoCounts = linkedMapOf<String, Int>()
        val talkerCounts = hashMapOf<String, Int>()
        val dnsSet = linkedSetOf<String>()
        val httpList = mutableListOf<String>()
        val parsedPackets = mutableListOf<DissectedPacket>()

        while (pos + 16 <= bytes.size) {
            val recBuf = ByteBuffer.wrap(bytes, pos, 16).order(byteOrder)
            val tsSec = recBuf.int.toLong() and 0xFFFFFFFFL
            val tsFrac = recBuf.int.toLong() and 0xFFFFFFFFL
            val inclLen = recBuf.int
            val origLen = recBuf.int
            pos += 16

            if (inclLen < 0 || pos + inclLen > bytes.size) break
            val pktData = bytes.copyOfRange(pos, pos + inclLen)
            pos += inclLen

            totalPackets++
            totalBytes += origLen.coerceAtLeast(inclLen)

            val pkt = dissectFrame(
                index = totalPackets,
                tsSec = tsSec,
                tsMicros = if (isNano) tsFrac / 1000L else tsFrac,
                origLen = origLen.coerceAtLeast(inclLen),
                linkType = linkType,
                data = pktData
            )

            protoCounts[pkt.protocol] = (protoCounts[pkt.protocol] ?: 0) + 1
            if (pkt.srcIp.isNotBlank()) talkerCounts[pkt.srcIp] = (talkerCounts[pkt.srcIp] ?: 0) + 1
            if (pkt.protocol == "DNS" && pkt.appSummary.isNotBlank()) dnsSet += pkt.appSummary
            if (pkt.protocol == "HTTP" && pkt.appSummary.isNotBlank() && httpList.size < 40) {
                httpList += "${pkt.srcIp} -> ${pkt.dstIp}: ${pkt.appSummary}"
            }
            if (parsedPackets.size < MAX_PACKETS_IN_MEMORY) {
                parsedPackets += pkt
            }
        }

        val topTalkers = talkerCounts.entries
            .sortedByDescending { it.value }
            .take(8)
            .map { it.key to it.value }

        return PcapSummaryReport(
            totalPackets = totalPackets,
            totalBytes = totalBytes,
            linkTypeLabel = linkLabel,
            protocolCounts = protoCounts,
            topTalkers = topTalkers,
            dnsQueries = dnsSet.take(40),
            httpTransactions = httpList,
            packets = parsedPackets
        )
    }

    /**
     * Génère un fichier `.pcap` binaire (Ethernet + IPv4 + TCP/UDP) à partir d'un échange diagnostique local.
     */
    fun buildPcapFromSocketExchange(exchange: SocketExchangeResult): ByteArray {
        val out = ByteArrayOutputStream()
        // Global PCAP Header (24 bytes, little endian, LINKTYPE_ETHERNET = 1)
        val gh = ByteBuffer.allocate(24).order(ByteOrder.LITTLE_ENDIAN)
        gh.putInt(0xA1B2C3D4.toInt())
        gh.putShort(2) // major
        gh.putShort(4) // minor
        gh.putInt(0) // thiszone
        gh.putInt(0) // sigfigs
        gh.putInt(65535) // snaplen
        gh.putInt(LINK_ETHERNET)
        out.write(gh.array())

        val dstIp = parseIpv4OrFallback(exchange.targetHost, byteArrayOf(192.toByte(), 168.toByte(), 88.toByte(), 1))
        val srcIp = byteArrayOf(10, 0, 2, 15)
        val nowSec = (System.currentTimeMillis() / 1000L).toInt()

        if (exchange.sentBytesRaw.isNotEmpty()) {
            val frame = wrapEthernetIpv4Transport(
                isTcp = exchange.protocol == SocketProto.TCP,
                srcIp = srcIp,
                dstIp = dstIp,
                srcPort = 54321,
                dstPort = exchange.targetPort,
                payload = exchange.sentBytesRaw
            )
            writePacketRecord(out, nowSec, 1000, frame)
        }
        if (exchange.receivedBytesRaw.isNotEmpty()) {
            val frame = wrapEthernetIpv4Transport(
                isTcp = exchange.protocol == SocketProto.TCP,
                srcIp = dstIp,
                dstIp = srcIp,
                srcPort = exchange.targetPort,
                dstPort = 54321,
                payload = exchange.receivedBytesRaw
            )
            writePacketRecord(out, nowSec, (exchange.latencyMs * 1000L).toInt().coerceAtLeast(2000), frame)
        }
        return out.toByteArray()
    }

    private fun dissectFrame(
        index: Int,
        tsSec: Long,
        tsMicros: Long,
        origLen: Int,
        linkType: Int,
        data: ByteArray
    ): DissectedPacket {
        var ipOffset = 0
        var etherType = 0x0800

        when (linkType) {
            LINK_ETHERNET -> {
                if (data.size < 14) {
                    return DissectedPacket(index, tsSec, tsMicros, origLen, "RAW", "", null, "", null, "", "Trame < 14 o")
                }
                etherType = ((data[12].toInt() and 0xFF) shl 8) or (data[13].toInt() and 0xFF)
                ipOffset = 14
                if (etherType == 0x8100 && data.size >= 18) { // 802.1Q VLAN
                    etherType = ((data[16].toInt() and 0xFF) shl 8) or (data[17].toInt() and 0xFF)
                    ipOffset = 18
                }
            }
            LINK_LINUX_SLL -> {
                if (data.size < 16) {
                    return DissectedPacket(index, tsSec, tsMicros, origLen, "SLL", "", null, "", null, "", "")
                }
                etherType = ((data[14].toInt() and 0xFF) shl 8) or (data[15].toInt() and 0xFF)
                ipOffset = 16
            }
            LINK_RAW, LINK_IPV4 -> {
                if (data.isNotEmpty() && ((data[0].toInt() ushr 4) and 0x0F) == 6) {
                    etherType = 0x86DD
                }
                ipOffset = 0
            }
        }

        if (etherType == 0x0806) {
            return DissectedPacket(index, tsSec, tsMicros, origLen, "ARP", "", null, "", null, "", "ARP discovery/resolution")
        }

        if (etherType == 0x86DD && data.size >= ipOffset + 40) {
            val nextHdr = data[ipOffset + 6].toInt() and 0xFF
            val src = formatIpv6(data, ipOffset + 8)
            val dst = formatIpv6(data, ipOffset + 24)
            return dissectTransport(index, tsSec, tsMicros, origLen, nextHdr, src, dst, data, ipOffset + 40)
        }

        if (etherType != 0x0800 || data.size < ipOffset + 20) {
            return DissectedPacket(index, tsSec, tsMicros, origLen, "ETH-0x${etherType.toString(16)}", "", null, "", null, "", "")
        }

        val ihl = (data[ipOffset].toInt() and 0x0F) * 4
        if (ihl < 20 || data.size < ipOffset + ihl) {
            return DissectedPacket(index, tsSec, tsMicros, origLen, "IPv4-MALFORMED", "", null, "", null, "", "")
        }
        val proto = data[ipOffset + 9].toInt() and 0xFF
        val srcIp = "${data[ipOffset + 12].toInt() and 0xFF}.${data[ipOffset + 13].toInt() and 0xFF}.${data[ipOffset + 14].toInt() and 0xFF}.${data[ipOffset + 15].toInt() and 0xFF}"
        val dstIp = "${data[ipOffset + 16].toInt() and 0xFF}.${data[ipOffset + 17].toInt() and 0xFF}.${data[ipOffset + 18].toInt() and 0xFF}.${data[ipOffset + 19].toInt() and 0xFF}"
        return dissectTransport(index, tsSec, tsMicros, origLen, proto, srcIp, dstIp, data, ipOffset + ihl)
    }

    private fun dissectTransport(
        index: Int,
        tsSec: Long,
        tsMicros: Long,
        origLen: Int,
        ipProto: Int,
        srcIp: String,
        dstIp: String,
        data: ByteArray,
        offset: Int
    ): DissectedPacket {
        return when (ipProto) {
            1, 58 -> DissectedPacket(index, tsSec, tsMicros, origLen, "ICMP", srcIp, null, dstIp, null, "", "ICMP")
            6 -> { // TCP
                if (data.size < offset + 20) {
                    return DissectedPacket(index, tsSec, tsMicros, origLen, "TCP", srcIp, null, dstIp, null, "", "")
                }
                val srcPort = ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
                val dstPort = ((data[offset + 2].toInt() and 0xFF) shl 8) or (data[offset + 3].toInt() and 0xFF)
                val tcpLen = ((data[offset + 12].toInt() ushr 4) and 0x0F) * 4
                val flags = data[offset + 13].toInt() and 0xFF
                val flagStr = buildString {
                    if ((flags and 0x02) != 0) append("SYN ")
                    if ((flags and 0x10) != 0) append("ACK ")
                    if ((flags and 0x08) != 0) append("PSH ")
                    if ((flags and 0x01) != 0) append("FIN ")
                    if ((flags and 0x04) != 0) append("RST ")
                }.trim()
                val payloadStart = (offset + tcpLen).coerceAtMost(data.size)
                val payload = data.copyOfRange(payloadStart, data.size)
                val httpHint = extractHttpLine(payload)
                val protoName = when {
                    httpHint != null -> "HTTP"
                    srcPort == 443 || dstPort == 443 || srcPort == 8729 || dstPort == 8729 -> "TLS"
                    srcPort == 22 || dstPort == 22 -> "SSH"
                    srcPort == 8291 || dstPort == 8291 -> "WinBox"
                    else -> "TCP"
                }
                DissectedPacket(index, tsSec, tsMicros, origLen, protoName, srcIp, srcPort, dstIp, dstPort, flagStr, httpHint.orEmpty())
            }
            17 -> { // UDP
                if (data.size < offset + 8) {
                    return DissectedPacket(index, tsSec, tsMicros, origLen, "UDP", srcIp, null, dstIp, null, "", "")
                }
                val srcPort = ((data[offset].toInt() and 0xFF) shl 8) or (data[offset + 1].toInt() and 0xFF)
                val dstPort = ((data[offset + 2].toInt() and 0xFF) shl 8) or (data[offset + 3].toInt() and 0xFF)
                val payload = data.copyOfRange(offset + 8, data.size)
                val dnsName = if (srcPort == 53 || dstPort == 53 || dstPort == 5353) extractDnsQuestion(payload) else null
                val protoName = when {
                    srcPort == 53 || dstPort == 53 -> "DNS"
                    srcPort == 67 || srcPort == 68 || dstPort == 67 || dstPort == 68 -> "DHCP"
                    srcPort == 161 || dstPort == 161 -> "SNMP"
                    srcPort == 5678 || dstPort == 5678 -> "MNDP"
                    else -> "UDP"
                }
                DissectedPacket(index, tsSec, tsMicros, origLen, protoName, srcIp, srcPort, dstIp, dstPort, "", dnsName.orEmpty())
            }
            else -> DissectedPacket(index, tsSec, tsMicros, origLen, "IP#$ipProto", srcIp, null, dstIp, null, "", "")
        }
    }

    private fun extractHttpLine(payload: ByteArray): String? {
        if (payload.size < 8) return null
        val text = String(payload, 0, payload.size.coerceAtMost(120), Charsets.US_ASCII)
        val firstLine = text.lineSequence().firstOrNull()?.trim().orEmpty()
        val isHttp = firstLine.startsWith("GET ") || firstLine.startsWith("POST ") ||
            firstLine.startsWith("HEAD ") || firstLine.startsWith("PUT ") ||
            firstLine.startsWith("HTTP/1.") || firstLine.startsWith("HTTP/2")
        return if (isHttp) firstLine.take(90) else null
    }

    private fun extractDnsQuestion(payload: ByteArray): String? {
        if (payload.size < 14) return null
        val qdCount = ((payload[4].toInt() and 0xFF) shl 8) or (payload[5].toInt() and 0xFF)
        if (qdCount == 0) return null
        val labels = mutableListOf<String>()
        var idx = 12
        while (idx < payload.size) {
            val len = payload[idx].toInt() and 0xFF
            if (len == 0 || (len and 0xC0) != 0) break
            idx++
            if (idx + len > payload.size) break
            labels += String(payload, idx, len, Charsets.US_ASCII)
            idx += len
        }
        return labels.takeIf { it.isNotEmpty() }?.joinToString(".")
    }

    private fun formatIpv6(data: ByteArray, start: Int): String =
        (0 until 8).joinToString(":") { i ->
            val v = ((data[start + i * 2].toInt() and 0xFF) shl 8) or (data[start + i * 2 + 1].toInt() and 0xFF)
            v.toString(16)
        }

    private fun parseIpv4OrFallback(host: String, fallback: ByteArray): ByteArray {
        val parts = host.split('.')
        if (parts.size != 4) return fallback
        val nums = parts.mapNotNull { it.toIntOrNull()?.takeIf { n -> n in 0..255 }?.toByte() }
        return if (nums.size == 4) nums.toByteArray() else fallback
    }

    private fun wrapEthernetIpv4Transport(
        isTcp: Boolean,
        srcIp: ByteArray,
        dstIp: ByteArray,
        srcPort: Int,
        dstPort: Int,
        payload: ByteArray
    ): ByteArray {
        val transportHeaderLen = if (isTcp) 20 else 8
        val totalIpLen = 20 + transportHeaderLen + payload.size
        val out = ByteArrayOutputStream(14 + totalIpLen)
        // Ethernet (14 bytes)
        out.write(byteArrayOf(0x02, 0x00, 0x00, 0x00, 0x00, 0x01))
        out.write(byteArrayOf(0x02, 0x00, 0x00, 0x00, 0x00, 0x02))
        out.write(byteArrayOf(0x08, 0x00)) // IPv4

        // IPv4 Header (20 bytes)
        val ip = ByteBuffer.allocate(20).order(ByteOrder.BIG_ENDIAN)
        ip.put(0x45)
        ip.put(0)
        ip.putShort(totalIpLen.toShort())
        ip.putShort(1)
        ip.putShort(0)
        ip.put(64)
        ip.put((if (isTcp) 6 else 17).toByte())
        ip.putShort(0)
        ip.put(srcIp)
        ip.put(dstIp)
        out.write(ip.array())

        if (isTcp) {
            val tcp = ByteBuffer.allocate(20).order(ByteOrder.BIG_ENDIAN)
            tcp.putShort(srcPort.toShort())
            tcp.putShort(dstPort.toShort())
            tcp.putInt(1)
            tcp.putInt(1)
            tcp.put((0x50).toByte()) // 20 bytes header
            tcp.put((0x18).toByte()) // PSH+ACK
            tcp.putShort(65535.toShort())
            tcp.putShort(0)
            tcp.putShort(0)
            out.write(tcp.array())
        } else {
            val udp = ByteBuffer.allocate(8).order(ByteOrder.BIG_ENDIAN)
            udp.putShort(srcPort.toShort())
            udp.putShort(dstPort.toShort())
            udp.putShort((8 + payload.size).toShort())
            udp.putShort(0)
            out.write(udp.array())
        }
        out.write(payload)
        return out.toByteArray()
    }

    private fun writePacketRecord(out: ByteArrayOutputStream, tsSec: Int, tsMicros: Int, frame: ByteArray) {
        val rec = ByteBuffer.allocate(16).order(ByteOrder.LITTLE_ENDIAN)
        rec.putInt(tsSec)
        rec.putInt(tsMicros)
        rec.putInt(frame.size)
        rec.putInt(frame.size)
        out.write(rec.array())
        out.write(frame)
    }

    fun filterPackets(
        packets: List<DissectedPacket>,
        protocolFilter: String = "ALL",
        queryFilter: String = ""
    ): List<DissectedPacket> {
        val protoClean = protocolFilter.trim().uppercase(Locale.ROOT)
        val qClean = queryFilter.trim().lowercase(Locale.ROOT)
        return packets.filter { pkt ->
            val protoMatch = protoClean.isBlank() || protoClean == "ALL" ||
                pkt.protocol.equals(protoClean, ignoreCase = true)
            val queryMatch = qClean.isBlank() ||
                pkt.srcIp.lowercase(Locale.ROOT).contains(qClean) ||
                pkt.dstIp.lowercase(Locale.ROOT).contains(qClean) ||
                pkt.appSummary.lowercase(Locale.ROOT).contains(qClean) ||
                (pkt.srcPort?.toString() == qClean) ||
                (pkt.dstPort?.toString() == qClean)
            protoMatch && queryMatch
        }
    }

    fun exportDissectedPacketsCsv(
        report: PcapSummaryReport,
        protocolFilter: String = "ALL",
        queryFilter: String = ""
    ): String {
        val rows = filterPackets(report.packets, protocolFilter, queryFilter)
        return buildString {
            append("index,timestamp_sec,protocol,src_ip,src_port,dst_ip,dst_port,length_bytes,flags,summary\n")
            rows.forEach { p ->
                append(p.index).append(',')
                append(p.timestampSec).append(',')
                append(CsvUtils.quote(p.protocol)).append(',')
                append(CsvUtils.quote(p.srcIp)).append(',')
                append(p.srcPort?.toString().orEmpty()).append(',')
                append(CsvUtils.quote(p.dstIp)).append(',')
                append(p.dstPort?.toString().orEmpty()).append(',')
                append(p.lengthBytes).append(',')
                append(CsvUtils.quote(p.flagsSummary)).append(',')
                append(CsvUtils.quote(p.appSummary)).append('\n')
            }
        }
    }

    private fun emptyReport(err: String) = PcapSummaryReport(
        totalPackets = 0,
        totalBytes = 0L,
        linkTypeLabel = "—",
        protocolCounts = emptyMap(),
        topTalkers = emptyList(),
        dnsQueries = emptyList(),
        httpTransactions = emptyList(),
        packets = emptyList(),
        error = err
    )
}
