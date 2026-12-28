package com.aesoltec.afrowebserv.data.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.SocketTimeoutException
import java.util.Locale

data class DiscoveredRouter(
    val ip: String,
    val mac: String,
    val identity: String,
    val version: String,
    val boardName: String,
    val interfaceName: String
)

object MndpDiscovery {
    private const val MNDP_PORT = 5678

    suspend fun discover(broadcastAddresses: List<String>, timeoutMs: Int = 3000): List<DiscoveredRouter> = withContext(Dispatchers.IO) {
        val routers = mutableMapOf<String, DiscoveredRouter>()

        try {
            DatagramSocket().use { socket ->
                socket.broadcast = true
                socket.soTimeout = 400

                // Trigger probe packet
                val probe = byteArrayOf(0, 0, 0, 0)
                for (bcast in broadcastAddresses) {
                    try {
                        socket.send(DatagramPacket(probe, probe.size, InetAddress.getByName(bcast), MNDP_PORT))
                    } catch (_: Exception) { }
                }

                val endTime = System.currentTimeMillis() + timeoutMs
                val buf = ByteArray(2048)

                while (System.currentTimeMillis() < endTime) {
                    val packet = DatagramPacket(buf, buf.size)
                    try {
                        socket.receive(packet)
                    } catch (_: SocketTimeoutException) {
                        continue
                    } catch (_: Exception) {
                        break
                    }

                    val senderIp = packet.address?.hostAddress ?: ""
                    val len = packet.length
                    if (len < 4) continue

                    val parsed = parseMndpPacket(packet.data, len, senderIp)
                    if (parsed != null) {
                        routers[parsed.mac.ifEmpty { parsed.ip }] = parsed
                    }
                }
            }
        } catch (_: Exception) { }

        routers.values.toList()
    }

    private fun parseMndpPacket(data: ByteArray, length: Int, senderIp: String): DiscoveredRouter? {
        var mac = ""
        var identity = ""
        var version = ""
        var board = ""
        var iface = ""

        var idx = 0
        // Header may be 4 bytes
        if (length > 4 && data[0].toInt() == 0 && data[1].toInt() == 0) {
            idx = 4
        }

        while (idx + 4 <= length) {
            val type = ((data[idx].toInt() and 0xFF) shl 8) or (data[idx + 1].toInt() and 0xFF)
            val tLen = ((data[idx + 2].toInt() and 0xFF) shl 8) or (data[idx + 3].toInt() and 0xFF)
            idx += 4
            if (idx + tLen > length) break

            when (type) {
                1 -> { // MAC address (6 bytes)
                    if (tLen == 6) {
                        mac = String.format(
                            Locale.ROOT,
                            "%02X:%02X:%02X:%02X:%02X:%02X",
                            data[idx].toInt() and 0xFF,
                            data[idx + 1].toInt() and 0xFF,
                            data[idx + 2].toInt() and 0xFF,
                            data[idx + 3].toInt() and 0xFF,
                            data[idx + 4].toInt() and 0xFF,
                            data[idx + 5].toInt() and 0xFF
                        )
                    }
                }
                5 -> { // Identity
                    identity = String(data, idx, tLen, Charsets.UTF_8)
                }
                7 -> { // Version
                    version = String(data, idx, tLen, Charsets.UTF_8)
                }
                8 -> { // Platform / Board
                    board = String(data, idx, tLen, Charsets.UTF_8)
                }
                10 -> { // Interface name
                    iface = String(data, idx, tLen, Charsets.UTF_8)
                }
            }
            idx += tLen
        }

        if (identity.isNotEmpty() || mac.isNotEmpty() || board.isNotEmpty()) {
            return DiscoveredRouter(
                ip = senderIp,
                mac = mac,
                identity = identity.ifEmpty { "MikroTik" },
                version = version,
                boardName = board,
                interfaceName = iface
            )
        }
        return null
    }
}
