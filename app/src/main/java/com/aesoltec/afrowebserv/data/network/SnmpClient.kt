package com.aesoltec.afrowebserv.data.network

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.concurrent.atomic.AtomicInteger

data class SnmpConfig(
    val host: String = "",
    val port: Int = 161,
    val community: String = "public",
    val timeoutMs: Int = 1800
)

data class SnmpInterfaceMetric(
    val index: Int,
    val name: String,
    val operUp: Boolean,
    val inErrors: Long,
    val outErrors: Long,
    val inDiscards: Long,
    val outDiscards: Long,
    val inOctets: Long,
    val outOctets: Long,
    val errorRatePerSec: Double = 0.0,
    val discardRatePerSec: Double = 0.0
) {
    val totalErrors: Long get() = inErrors + outErrors
    val totalDiscards: Long get() = inDiscards + outDiscards
}

data class SnmpSnapshot(
    val host: String,
    val sysName: String = "",
    val sysDescr: String = "",
    val uptimeTicks: Long = 0L,
    val cpuLoadAvg: Int = 0,
    val cpuCores: List<Int> = emptyList(),
    val memUsedBytes: Long = 0L,
    val memTotalBytes: Long = 0L,
    val memUsedPct: Int = 0,
    val interfaces: List<SnmpInterfaceMetric> = emptyList(),
    val totalErrorRatePerSec: Double = 0.0,
    val totalErrors: Long = 0L,
    val totalDiscards: Long = 0L,
    val timestampMs: Long = System.currentTimeMillis(),
    val responseMs: Long = 0L,
    val reachable: Boolean = true,
    val errorMessage: String? = null
) {
    fun formattedUptime(): String {
        val totalSec = uptimeTicks / 100L
        if (totalSec <= 0L) return "—"
        val days = totalSec / 86400
        val hours = (totalSec % 86400) / 3600
        val mins = (totalSec % 3600) / 60
        return when {
            days > 0 -> "${days}j ${hours}h ${mins}m"
            hours > 0 -> "${hours}h ${mins}m"
            else -> "${mins}m ${totalSec % 60}s"
        }
    }

    fun formattedTime(): String =
        SimpleDateFormat("HH:mm:ss", Locale.getDefault()).format(Date(timestampMs))
}

object SnmpConfigStore {
    private const val PREFS = "afro_snmp_prefs"
    private const val KEY_JSON = "snmp_config_json"

    fun load(context: Context): SnmpConfig {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_JSON, null) ?: return SnmpConfig()
        return runCatching {
            val o = JSONObject(raw)
            SnmpConfig(
                host = o.optString("host", ""),
                port = o.optInt("port", 161).coerceIn(1, 65535),
                community = o.optString("community", "public").ifBlank { "public" },
                timeoutMs = o.optInt("timeoutMs", 1800).coerceIn(500, 6000)
            )
        }.getOrDefault(SnmpConfig())
    }

    fun save(context: Context, config: SnmpConfig) {
        val o = JSONObject().apply {
            put("host", config.host.trim())
            put("port", config.port.coerceIn(1, 65535))
            put("community", config.community.trim().ifBlank { "public" })
            put("timeoutMs", config.timeoutMs.coerceIn(500, 6000))
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_JSON, o.toString())
            .apply()
    }
}

/**
 * Pure-Kotlin zero-dependency SNMPv2c (RFC 3416) BER client over UDP.
 * Fetches system identity, CPU per core (HOST-RESOURCES-MIB), RAM storage usage,
 * and IF-MIB interface error/discard counters with real-time delta rate calculation.
 */
object SnmpClient {
    private const val OID_SYS_DESCR = "1.3.6.1.2.1.1.1.0"
    private const val OID_SYS_UPTIME = "1.3.6.1.2.1.1.3.0"
    private const val OID_SYS_NAME = "1.3.6.1.2.1.1.5.0"

    private const val OID_HR_PROCESSOR_LOAD = "1.3.6.1.2.1.25.3.3.1.2"
    private const val OID_HR_STORAGE_TYPE = "1.3.6.1.2.1.25.2.3.1.2"
    private const val OID_HR_STORAGE_DESCR = "1.3.6.1.2.1.25.2.3.1.3"
    private const val OID_HR_STORAGE_ALLOC_UNITS = "1.3.6.1.2.1.25.2.3.1.4"
    private const val OID_HR_STORAGE_SIZE = "1.3.6.1.2.1.25.2.3.1.5"
    private const val OID_HR_STORAGE_USED = "1.3.6.1.2.1.25.2.3.1.6"
    private const val OID_HR_STORAGE_RAM = "1.3.6.1.2.1.25.2.1.2"

    private const val OID_IF_DESCR = "1.3.6.1.2.1.2.2.1.2"
    private const val OID_IF_OPER_STATUS = "1.3.6.1.2.1.2.2.1.8"
    private const val OID_IF_IN_OCTETS = "1.3.6.1.2.1.2.2.1.10"
    private const val OID_IF_IN_DISCARDS = "1.3.6.1.2.1.2.2.1.13"
    private const val OID_IF_IN_ERRORS = "1.3.6.1.2.1.2.2.1.14"
    private const val OID_IF_OUT_OCTETS = "1.3.6.1.2.1.2.2.1.16"
    private const val OID_IF_OUT_DISCARDS = "1.3.6.1.2.1.2.2.1.19"
    private const val OID_IF_OUT_ERRORS = "1.3.6.1.2.1.2.2.1.20"

    private const val TAG_INTEGER = 0x02
    private const val TAG_OCTET_STRING = 0x04
    private const val TAG_NULL = 0x05
    private const val TAG_OID = 0x06
    private const val TAG_SEQUENCE = 0x30
    private const val TAG_COUNTER32 = 0x41
    private const val TAG_GAUGE32 = 0x42
    private const val TAG_TIMETICKS = 0x43
    private const val TAG_COUNTER64 = 0x46
    private const val TAG_NO_SUCH_OBJECT = 0x80
    private const val TAG_NO_SUCH_INSTANCE = 0x81
    private const val TAG_END_OF_MIB = 0x82
    private const val PDU_GET_REQUEST = 0xA0
    private const val PDU_GET_NEXT_REQUEST = 0xA1
    private const val PDU_GET_RESPONSE = 0xA2

    private val requestIdSeq = AtomicInteger(100)

    private sealed class BerValue {
        data class IntVal(val value: Long) : BerValue()
        data class StrVal(val value: String) : BerValue()
        data class OidVal(val oid: String) : BerValue()
        data object Missing : BerValue()
    }

    private data class VarBind(val oid: String, val value: BerValue)

    suspend fun pollRouter(
        config: SnmpConfig,
        previous: SnmpSnapshot? = null
    ): SnmpSnapshot = withContext(Dispatchers.IO) {
        val targetHost = config.host.trim()
        if (targetHost.isEmpty()) {
            return@withContext SnmpSnapshot(
                host = "",
                reachable = false,
                errorMessage = "Aucun routeur SNMP configuré."
            )
        }

        val startMs = System.currentTimeMillis()
        try {
            val address = InetAddress.getByName(targetHost)
            DatagramSocket().use { socket ->
                socket.soTimeout = config.timeoutMs

                // 1. System scalars (single multi-varbind GET)
                val sysVars = sendGet(
                    socket, address, config.port, config.community,
                    listOf(OID_SYS_NAME, OID_SYS_DESCR, OID_SYS_UPTIME)
                )
                if (sysVars.isEmpty()) {
                    return@withContext SnmpSnapshot(
                        host = targetHost,
                        reachable = false,
                        errorMessage = "Aucune réponse SNMP v2c de $targetHost:${config.port} (communauté '${config.community}')."
                    )
                }

                val sysName = (sysVars.firstOrNull { it.oid == OID_SYS_NAME }?.value as? BerValue.StrVal)?.value.orEmpty()
                val sysDescr = (sysVars.firstOrNull { it.oid == OID_SYS_DESCR }?.value as? BerValue.StrVal)?.value.orEmpty()
                val uptimeTicks = (sysVars.firstOrNull { it.oid == OID_SYS_UPTIME }?.value as? BerValue.IntVal)?.value ?: 0L

                // 2. CPU per core (hrProcessorLoad)
                val cpuCoreVals = walkSubtree(socket, address, config.port, config.community, OID_HR_PROCESSOR_LOAD, 32)
                val cpuCores = cpuCoreVals.mapNotNull { (it.value as? BerValue.IntVal)?.value?.toInt()?.coerceIn(0, 100) }
                val cpuAvg = if (cpuCores.isNotEmpty()) cpuCores.average().toInt().coerceIn(0, 100) else 0

                // 3. RAM usage from hrStorageTable
                val storageTypes = walkSubtree(socket, address, config.port, config.community, OID_HR_STORAGE_TYPE, 24)
                val storageDescrs = walkSubtree(socket, address, config.port, config.community, OID_HR_STORAGE_DESCR, 24)
                val storageUnits = walkSubtree(socket, address, config.port, config.community, OID_HR_STORAGE_ALLOC_UNITS, 24)
                val storageSizes = walkSubtree(socket, address, config.port, config.community, OID_HR_STORAGE_SIZE, 24)
                val storageUseds = walkSubtree(socket, address, config.port, config.community, OID_HR_STORAGE_USED, 24)

                fun suffixInt(vb: VarBind, base: String): Int? =
                    vb.oid.removePrefix("$base.").toIntOrNull()

                val typeByIdx = storageTypes.associate { (suffixInt(it, OID_HR_STORAGE_TYPE) ?: -1) to (it.value as? BerValue.OidVal)?.oid }
                val descrByIdx = storageDescrs.associate { (suffixInt(it, OID_HR_STORAGE_DESCR) ?: -1) to (it.value as? BerValue.StrVal)?.value.orEmpty() }
                val unitByIdx = storageUnits.associate { (suffixInt(it, OID_HR_STORAGE_ALLOC_UNITS) ?: -1) to ((it.value as? BerValue.IntVal)?.value ?: 1L) }
                val sizeByIdx = storageSizes.associate { (suffixInt(it, OID_HR_STORAGE_SIZE) ?: -1) to ((it.value as? BerValue.IntVal)?.value ?: 0L) }
                val usedByIdx = storageUseds.associate { (suffixInt(it, OID_HR_STORAGE_USED) ?: -1) to ((it.value as? BerValue.IntVal)?.value ?: 0L) }

                val ramIdx = typeByIdx.entries.firstOrNull { it.key > 0 && it.value == OID_HR_STORAGE_RAM }?.key
                    ?: descrByIdx.entries.firstOrNull {
                        it.key > 0 && (it.value.contains("memory", ignoreCase = true) || it.value.contains("ram", ignoreCase = true))
                    }?.key

                val memTotalBytes: Long
                val memUsedBytes: Long
                if (ramIdx != null) {
                    val unit = (unitByIdx[ramIdx] ?: 1L).coerceAtLeast(1L)
                    memTotalBytes = (sizeByIdx[ramIdx] ?: 0L) * unit
                    memUsedBytes = (usedByIdx[ramIdx] ?: 0L) * unit
                } else {
                    memTotalBytes = 0L
                    memUsedBytes = 0L
                }
                val memPct = if (memTotalBytes > 0L) {
                    ((memUsedBytes.toDouble() / memTotalBytes.toDouble()) * 100.0).toInt().coerceIn(0, 100)
                } else 0

                // 4. Interface names, status, error/discard/octet counters
                val ifDescrMap = walkSubtree(socket, address, config.port, config.community, OID_IF_DESCR, 40)
                    .mapNotNull { vb ->
                        val idx = suffixInt(vb, OID_IF_DESCR) ?: return@mapNotNull null
                        val name = (vb.value as? BerValue.StrVal)?.value ?: "if$idx"
                        idx to name
                    }.toMap()
                val ifStatusMap = walkLongMap(socket, address, config.port, config.community, OID_IF_OPER_STATUS)
                val ifInErrMap = walkLongMap(socket, address, config.port, config.community, OID_IF_IN_ERRORS)
                val ifOutErrMap = walkLongMap(socket, address, config.port, config.community, OID_IF_OUT_ERRORS)
                val ifInDiscMap = walkLongMap(socket, address, config.port, config.community, OID_IF_IN_DISCARDS)
                val ifOutDiscMap = walkLongMap(socket, address, config.port, config.community, OID_IF_OUT_DISCARDS)
                val ifInOctMap = walkLongMap(socket, address, config.port, config.community, OID_IF_IN_OCTETS)
                val ifOutOctMap = walkLongMap(socket, address, config.port, config.community, OID_IF_OUT_OCTETS)

                val nowMs = System.currentTimeMillis()
                val prevByIdx = previous?.takeIf { it.reachable && it.host == targetHost }
                    ?.interfaces?.associateBy { it.index } ?: emptyMap()
                val elapsedSec = if (previous != null && previous.reachable && previous.host == targetHost) {
                    ((nowMs - previous.timestampMs) / 1000.0).coerceAtLeast(0.5)
                } else 0.0

                val ifMetrics = ifDescrMap.entries.map { (idx, name) ->
                    val inErr = ifInErrMap[idx] ?: 0L
                    val outErr = ifOutErrMap[idx] ?: 0L
                    val inDisc = ifInDiscMap[idx] ?: 0L
                    val outDisc = ifOutDiscMap[idx] ?: 0L
                    val prev = prevByIdx[idx]
                    val errDelta = if (prev != null && elapsedSec > 0.0) {
                        ((inErr + outErr) - prev.totalErrors).coerceAtLeast(0L) / elapsedSec
                    } else 0.0
                    val discDelta = if (prev != null && elapsedSec > 0.0) {
                        ((inDisc + outDisc) - prev.totalDiscards).coerceAtLeast(0L) / elapsedSec
                    } else 0.0

                    SnmpInterfaceMetric(
                        index = idx,
                        name = name,
                        operUp = (ifStatusMap[idx] ?: 2L) == 1L,
                        inErrors = inErr,
                        outErrors = outErr,
                        inDiscards = inDisc,
                        outDiscards = outDisc,
                        inOctets = ifInOctMap[idx] ?: 0L,
                        outOctets = ifOutOctMap[idx] ?: 0L,
                        errorRatePerSec = errDelta,
                        discardRatePerSec = discDelta
                    )
                }.sortedWith(
                    compareByDescending<SnmpInterfaceMetric> { it.errorRatePerSec }
                        .thenByDescending { it.totalErrors }
                        .thenByDescending { it.operUp }
                        .thenBy { it.index }
                )

                SnmpSnapshot(
                    host = targetHost,
                    sysName = sysName.ifBlank { targetHost },
                    sysDescr = sysDescr,
                    uptimeTicks = uptimeTicks,
                    cpuLoadAvg = cpuAvg,
                    cpuCores = cpuCores,
                    memUsedBytes = memUsedBytes,
                    memTotalBytes = memTotalBytes,
                    memUsedPct = memPct,
                    interfaces = ifMetrics,
                    totalErrorRatePerSec = ifMetrics.sumOf { it.errorRatePerSec },
                    totalErrors = ifMetrics.sumOf { it.totalErrors },
                    totalDiscards = ifMetrics.sumOf { it.totalDiscards },
                    timestampMs = nowMs,
                    responseMs = (nowMs - startMs).coerceAtLeast(1L),
                    reachable = true
                )
            }
        } catch (e: Exception) {
            SnmpSnapshot(
                host = targetHost,
                timestampMs = System.currentTimeMillis(),
                reachable = false,
                errorMessage = "SNMP injoignable ($targetHost:${config.port}) : ${e.message ?: "Timeout UDP"}"
            )
        }
    }

    data class SnmpRadioProbe(
        val reachable: Boolean,
        val sysName: String = "",
        val sysDescr: String = "",
        val valuesByOid: Map<String, Long> = emptyMap(),
        val responseMs: Long = 0L
    )

    suspend fun probeCustomOids(
        host: String,
        community: String = "public",
        port: Int = 161,
        timeoutMs: Int = 1400,
        subtreeOids: List<String>
    ): SnmpRadioProbe = withContext(Dispatchers.IO) {
        val targetHost = host.trim()
        if (targetHost.isEmpty()) return@withContext SnmpRadioProbe(reachable = false)
        val t0 = System.currentTimeMillis()
        try {
            val address = InetAddress.getByName(targetHost)
            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs
                val sysVars = sendGet(
                    socket, address, port, community.ifBlank { "public" },
                    listOf(OID_SYS_NAME, OID_SYS_DESCR)
                )
                if (sysVars.isEmpty()) return@withContext SnmpRadioProbe(reachable = false)
                val sysName = (sysVars.firstOrNull { it.oid == OID_SYS_NAME }?.value as? BerValue.StrVal)?.value.orEmpty()
                val sysDescr = (sysVars.firstOrNull { it.oid == OID_SYS_DESCR }?.value as? BerValue.StrVal)?.value.orEmpty()
                val foundInts = linkedMapOf<String, Long>()
                for (oid in subtreeOids) {
                    walkSubtree(socket, address, port, community.ifBlank { "public" }, oid, 8).forEach { vb ->
                        val v = (vb.value as? BerValue.IntVal)?.value
                        if (v != null) foundInts[vb.oid] = v
                    }
                }
                SnmpRadioProbe(
                    reachable = true,
                    sysName = sysName.ifBlank { targetHost },
                    sysDescr = sysDescr,
                    valuesByOid = foundInts,
                    responseMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                )
            }
        } catch (_: Exception) {
            SnmpRadioProbe(reachable = false)
        }
    }

    private fun walkLongMap(
        socket: DatagramSocket,
        address: InetAddress,
        port: Int,
        community: String,
        baseOid: String,
        maxItems: Int = 40
    ): Map<Int, Long> {
        val out = mutableMapOf<Int, Long>()
        walkSubtree(socket, address, port, community, baseOid, maxItems).forEach { vb ->
            val idx = vb.oid.removePrefix("$baseOid.").toIntOrNull()
            val value = (vb.value as? BerValue.IntVal)?.value
            if (idx != null && value != null) out[idx] = value
        }
        return out
    }

    private fun sendGet(
        socket: DatagramSocket,
        address: InetAddress,
        port: Int,
        community: String,
        oids: List<String>
    ): List<VarBind> {
        val reqId = requestIdSeq.incrementAndGet()
        val packetBytes = encodeSnmpRequest(PDU_GET_REQUEST, reqId, community, oids)
        val outPacket = DatagramPacket(packetBytes, packetBytes.size, address, port)
        socket.send(outPacket)

        val buf = ByteArray(8192)
        val inPacket = DatagramPacket(buf, buf.size)
        socket.receive(inPacket)
        return decodeSnmpResponse(buf.copyOf(inPacket.length), reqId)
    }

    private fun walkSubtree(
        socket: DatagramSocket,
        address: InetAddress,
        port: Int,
        community: String,
        rootOid: String,
        maxItems: Int
    ): List<VarBind> {
        val results = mutableListOf<VarBind>()
        var currentOid = rootOid
        val prefix = "$rootOid."
        var count = 0
        while (count < maxItems) {
            val reqId = requestIdSeq.incrementAndGet()
            val packetBytes = encodeSnmpRequest(PDU_GET_NEXT_REQUEST, reqId, community, listOf(currentOid))
            socket.send(DatagramPacket(packetBytes, packetBytes.size, address, port))

            val buf = ByteArray(8192)
            val inPacket = DatagramPacket(buf, buf.size)
            val vars = try {
                socket.receive(inPacket)
                decodeSnmpResponse(buf.copyOf(inPacket.length), reqId)
            } catch (_: Exception) {
                break
            }
            val vb = vars.firstOrNull() ?: break
            if (vb.value is BerValue.Missing) break
            if (!vb.oid.startsWith(prefix)) break
            if (vb.oid == currentOid) break
            results.add(vb)
            currentOid = vb.oid
            count++
        }
        return results
    }

    private fun encodeSnmpRequest(
        pduTag: Int,
        requestId: Int,
        community: String,
        oids: List<String>
    ): ByteArray {
        val varBindsBody = ByteArrayOutputStream()
        for (oid in oids) {
            val vbContent = ByteArrayOutputStream()
            writeTlv(vbContent, TAG_OID, encodeOid(oid))
            writeTlv(vbContent, TAG_NULL, ByteArray(0))
            writeTlv(varBindsBody, TAG_SEQUENCE, vbContent.toByteArray())
        }

        val pduBody = ByteArrayOutputStream()
        writeTlv(pduBody, TAG_INTEGER, encodeInt(requestId.toLong()))
        writeTlv(pduBody, TAG_INTEGER, encodeInt(0)) // error-status
        writeTlv(pduBody, TAG_INTEGER, encodeInt(0)) // error-index
        writeTlv(pduBody, TAG_SEQUENCE, varBindsBody.toByteArray())

        val msgBody = ByteArrayOutputStream()
        writeTlv(msgBody, TAG_INTEGER, encodeInt(1)) // SNMPv2c = version 1
        writeTlv(msgBody, TAG_OCTET_STRING, community.toByteArray(Charsets.UTF_8))
        writeTlv(msgBody, pduTag, pduBody.toByteArray())

        val message = ByteArrayOutputStream()
        writeTlv(message, TAG_SEQUENCE, msgBody.toByteArray())
        return message.toByteArray()
    }

    private fun decodeSnmpResponse(data: ByteArray, expectedReqId: Int): List<VarBind> {
        val reader = BerReader(data)
        val msg = reader.readTlv() ?: return emptyList()
        if (msg.tag != TAG_SEQUENCE) return emptyList()

        val mr = BerReader(msg.value)
        mr.readTlv() ?: return emptyList() // version
        mr.readTlv() ?: return emptyList() // community
        val pdu = mr.readTlv() ?: return emptyList()
        if (pdu.tag != PDU_GET_RESPONSE) return emptyList()

        val pr = BerReader(pdu.value)
        val reqIdTlv = pr.readTlv() ?: return emptyList()
        val reqId = decodeSignedInt(reqIdTlv.value)
        if (reqId.toInt() != expectedReqId) return emptyList()

        val errStatusTlv = pr.readTlv() ?: return emptyList()
        val errStatus = decodeSignedInt(errStatusTlv.value)
        pr.readTlv() ?: return emptyList() // error-index
        if (errStatus != 0L) return emptyList()

        val varBindList = pr.readTlv() ?: return emptyList()
        if (varBindList.tag != TAG_SEQUENCE) return emptyList()

        val out = mutableListOf<VarBind>()
        val vr = BerReader(varBindList.value)
        while (vr.hasRemaining()) {
            val vbSeq = vr.readTlv() ?: break
            if (vbSeq.tag != TAG_SEQUENCE) continue
            val pair = BerReader(vbSeq.value)
            val oidTlv = pair.readTlv() ?: continue
            val valTlv = pair.readTlv() ?: continue
            if (oidTlv.tag != TAG_OID) continue
            val oid = decodeOid(oidTlv.value)
            val value = when (valTlv.tag) {
                TAG_INTEGER -> BerValue.IntVal(decodeSignedInt(valTlv.value))
                TAG_COUNTER32, TAG_GAUGE32, TAG_TIMETICKS, TAG_COUNTER64 ->
                    BerValue.IntVal(decodeUnsignedInt(valTlv.value))
                TAG_OCTET_STRING -> BerValue.StrVal(String(valTlv.value, Charsets.UTF_8).trim())
                TAG_OID -> BerValue.OidVal(decodeOid(valTlv.value))
                TAG_NO_SUCH_OBJECT, TAG_NO_SUCH_INSTANCE, TAG_END_OF_MIB, TAG_NULL -> BerValue.Missing
                else -> BerValue.StrVal(String(valTlv.value, Charsets.UTF_8).trim())
            }
            out.add(VarBind(oid, value))
        }
        return out
    }

    private fun writeTlv(out: ByteArrayOutputStream, tag: Int, content: ByteArray) {
        out.write(tag)
        val len = content.size
        when {
            len < 128 -> out.write(len)
            len < 256 -> {
                out.write(0x81)
                out.write(len)
            }
            else -> {
                out.write(0x82)
                out.write((len shr 8) and 0xFF)
                out.write(len and 0xFF)
            }
        }
        out.write(content)
    }

    private fun encodeInt(value: Long): ByteArray {
        val bytes = mutableListOf<Byte>()
        var v = value
        do {
            bytes.add(0, (v and 0xFFL).toByte())
            v = v shr 8
        } while (v != 0L && v != -1L)
        if (value >= 0 && (bytes[0].toInt() and 0x80) != 0) {
            bytes.add(0, 0)
        } else if (value < 0 && (bytes[0].toInt() and 0x80) == 0) {
            bytes.add(0, 0xFF.toByte())
        }
        return bytes.toByteArray()
    }

    private fun encodeOid(oid: String): ByteArray {
        val arcs = oid.split(".").mapNotNull { it.toLongOrNull() }
        if (arcs.size < 2) return ByteArray(0)
        val out = ByteArrayOutputStream()
        out.write(((arcs[0] * 40) + arcs[1]).toInt())
        for (i in 2 until arcs.size) {
            var v = arcs[i]
            val stack = ArrayDeque<Int>()
            stack.addFirst((v and 0x7FL).toInt())
            v = v ushr 7
            while (v > 0L) {
                stack.addFirst(((v and 0x7FL) or 0x80L).toInt())
                v = v ushr 7
            }
            stack.forEach { out.write(it) }
        }
        return out.toByteArray()
    }

    private fun decodeOid(bytes: ByteArray): String {
        if (bytes.isEmpty()) return ""
        val first = bytes[0].toInt() and 0xFF
        val sb = StringBuilder()
        val arc0 = if (first < 40) 0 else if (first < 80) 1 else 2
        val arc1 = if (arc0 < 2) first - (arc0 * 40) else first - 80
        sb.append(arc0).append('.').append(arc1)
        var i = 1
        while (i < bytes.size) {
            var value = 0L
            while (i < bytes.size) {
                val b = bytes[i].toInt() and 0xFF
                i++
                value = (value shl 7) or (b and 0x7F).toLong()
                if ((b and 0x80) == 0) break
            }
            sb.append('.').append(value)
        }
        return sb.toString()
    }

    private fun decodeSignedInt(bytes: ByteArray): Long {
        if (bytes.isEmpty()) return 0L
        var result = if ((bytes[0].toInt() and 0x80) != 0) -1L else 0L
        for (b in bytes) {
            result = (result shl 8) or (b.toLong() and 0xFFL)
        }
        return result
    }

    private fun decodeUnsignedInt(bytes: ByteArray): Long {
        var result = 0L
        for (b in bytes) {
            result = (result shl 8) or (b.toLong() and 0xFFL)
        }
        return result
    }

    private data class Tlv(val tag: Int, val value: ByteArray)

    private class BerReader(private val data: ByteArray) {
        private var pos = 0

        fun hasRemaining(): Boolean = pos < data.size

        fun readTlv(): Tlv? {
            if (pos >= data.size) return null
            val tag = data[pos++].toInt() and 0xFF
            if (pos >= data.size) return null
            val firstLen = data[pos++].toInt() and 0xFF
            val len = if ((firstLen and 0x80) == 0) {
                firstLen
            } else {
                val numBytes = firstLen and 0x7F
                if (numBytes == 0 || pos + numBytes > data.size) return null
                var l = 0
                repeat(numBytes) {
                    l = (l shl 8) or (data[pos++].toInt() and 0xFF)
                }
                l
            }
            if (pos + len > data.size || len < 0) return null
            val value = data.copyOfRange(pos, pos + len)
            pos += len
            return Tlv(tag, value)
        }
    }
}
