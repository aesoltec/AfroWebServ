package com.aesoltec.afrowebserv.data.security.assessment

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.util.Locale

enum class SocketProto(val label: String) {
    TCP("TCP"),
    UDP("UDP")
}

data class SocketExchangeResult(
    val success: Boolean,
    val protocol: SocketProto,
    val targetHost: String,
    val targetPort: Int,
    val latencyMs: Long,
    val bytesSent: Int,
    val bytesReceived: Int,
    val responseAscii: String,
    val responseHex: String,
    val sentBytesRaw: ByteArray = ByteArray(0),
    val receivedBytesRaw: ByteArray = ByteArray(0),
    val error: String? = null
)

/**
 * Testeur diagnostique de sockets TCP/UDP (style Netcat défensif, Mode 1 Kotlin pur).
 * - Valide systématiquement la cible via [ScopePolicyValidator] (anti-SSRF).
 * - Permet la lecture de bannière, l'envoi de requêtes texte/hexadécimales et l'écoute TCP non privilégiée (>= 1024).
 */
object DiagnosticSocketEngine {

    private const val MAX_READ_BYTES = 8192

    suspend fun probeTcpExchange(
        rawHost: String,
        port: Int,
        scope: AuditScopePolicy?,
        explicitAuthorizationConfirmed: Boolean,
        payloadText: String,
        hexMode: Boolean = false,
        appendCrlf: Boolean = true,
        timeoutMs: Int = 2500
    ): SocketExchangeResult = withContext(Dispatchers.IO) {
        if (port !in 1..65535) {
            return@withContext errorResult(SocketProto.TCP, rawHost, port, "Port TCP invalide ($port).")
        }
        val validation = ScopePolicyValidator.validateTarget(
            rawTarget = "$rawHost:$port",
            scope = scope,
            explicitAuthorizationConfirmed = explicitAuthorizationConfirmed,
            resolveDns = true
        )
        if (!validation.allowed) {
            return@withContext errorResult(
                SocketProto.TCP,
                rawHost,
                port,
                validation.rejectionReason ?: "Cible hors périmètre autorisé."
            )
        }
        val host = validation.normalizedTarget
        val outBytes = encodePayload(payloadText, hexMode, appendCrlf)
            ?: return@withContext errorResult(SocketProto.TCP, host, port, "Charge hexadécimale invalide.")

        val t0 = System.currentTimeMillis()
        try {
            Socket().use { socket ->
                socket.soTimeout = timeoutMs.coerceIn(300, 10000)
                socket.connect(InetSocketAddress(host, port), timeoutMs.coerceIn(300, 10000))
                if (outBytes.isNotEmpty()) {
                    socket.getOutputStream().write(outBytes)
                    socket.getOutputStream().flush()
                }
                val received = readAvailableBytes(socket.getInputStream(), MAX_READ_BYTES)
                val latency = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                SocketExchangeResult(
                    success = true,
                    protocol = SocketProto.TCP,
                    targetHost = host,
                    targetPort = port,
                    latencyMs = latency,
                    bytesSent = outBytes.size,
                    bytesReceived = received.size,
                    responseAscii = toPrintableAscii(received),
                    responseHex = toHexString(received),
                    sentBytesRaw = outBytes,
                    receivedBytesRaw = received
                )
            }
        } catch (e: Exception) {
            errorResult(SocketProto.TCP, host, port, e.message ?: "Échec connexion TCP.")
        }
    }

    suspend fun probeUdpExchange(
        rawHost: String,
        port: Int,
        scope: AuditScopePolicy?,
        explicitAuthorizationConfirmed: Boolean,
        payloadText: String,
        hexMode: Boolean = false,
        timeoutMs: Int = 2000
    ): SocketExchangeResult = withContext(Dispatchers.IO) {
        if (port !in 1..65535) {
            return@withContext errorResult(SocketProto.UDP, rawHost, port, "Port UDP invalide ($port).")
        }
        val validation = ScopePolicyValidator.validateTarget(
            rawTarget = "$rawHost:$port",
            scope = scope,
            explicitAuthorizationConfirmed = explicitAuthorizationConfirmed,
            resolveDns = true
        )
        if (!validation.allowed) {
            return@withContext errorResult(
                SocketProto.UDP,
                rawHost,
                port,
                validation.rejectionReason ?: "Cible hors périmètre autorisé."
            )
        }
        val host = validation.normalizedTarget
        val outBytes = encodePayload(payloadText, hexMode, appendCrlf = false)
            ?: return@withContext errorResult(SocketProto.UDP, host, port, "Charge hexadécimale invalide.")
        val sendBytes = if (outBytes.isEmpty()) byteArrayOf(0x00) else outBytes

        val t0 = System.currentTimeMillis()
        try {
            val addr = InetAddress.getByName(host)
            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs.coerceIn(300, 8000)
                socket.send(DatagramPacket(sendBytes, sendBytes.size, addr, port))
                val buf = ByteArray(MAX_READ_BYTES)
                val reply = DatagramPacket(buf, buf.size)
                val received = try {
                    socket.receive(reply)
                    buf.copyOf(reply.length)
                } catch (_: Exception) {
                    ByteArray(0)
                }
                val latency = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                SocketExchangeResult(
                    success = true,
                    protocol = SocketProto.UDP,
                    targetHost = host,
                    targetPort = port,
                    latencyMs = latency,
                    bytesSent = sendBytes.size,
                    bytesReceived = received.size,
                    responseAscii = toPrintableAscii(received),
                    responseHex = toHexString(received),
                    sentBytesRaw = sendBytes,
                    receivedBytesRaw = received
                )
            }
        } catch (e: Exception) {
            errorResult(SocketProto.UDP, host, port, e.message ?: "Échec échange UDP.")
        }
    }

    /**
     * Écouteur TCP diagnostique non privilégié (>= 1024) avec arrêt automatique.
     * Utile pour vérifier une règle NAT/pare-feu ou un client sur le LAN.
     */
    suspend fun listenSingleTcpConnection(
        port: Int,
        timeoutMs: Int = 15000,
        replyBanner: String = "AfroWebServ-Diag-OK\r\n"
    ): Result<String> = withContext(Dispatchers.IO) {
        if (port !in 1024..65535) {
            return@withContext Result.failure(IllegalArgumentException("Sous Android sans root, utilisez un port >= 1024."))
        }
        runCatching {
            ServerSocket().use { server ->
                server.reuseAddress = true
                server.soTimeout = timeoutMs.coerceIn(2000, 30000)
                server.bind(InetSocketAddress(port))
                server.accept().use { client ->
                    client.soTimeout = 2500
                    val remote = "${client.inetAddress.hostAddress}:${client.port}"
                    val received = readAvailableBytes(client.getInputStream(), 4096)
                    if (replyBanner.isNotEmpty()) {
                        client.getOutputStream().write(replyBanner.toByteArray(Charsets.UTF_8))
                        client.getOutputStream().flush()
                    }
                    "Connexion reçue de $remote (${received.size} o) :\n${toPrintableAscii(received).ifBlank { "<vide>" }}"
                }
            }
        }
    }

    fun encodePayload(input: String, hexMode: Boolean, appendCrlf: Boolean): ByteArray? {
        if (input.isEmpty()) return ByteArray(0)
        if (!hexMode) {
            val normalized = input.replace("\\r", "\r").replace("\\n", "\n")
            val text = if (appendCrlf && !normalized.endsWith("\n")) "$normalized\r\n" else normalized
            return text.toByteArray(Charsets.UTF_8)
        }
        val clean = input.replace(Regex("[^0-9A-Fa-f]"), "")
        if (clean.length % 2 != 0) return null
        return ByteArray(clean.length / 2) { i ->
            clean.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
    }

    private fun readAvailableBytes(stream: InputStream, maxBytes: Int): ByteArray {
        val buf = ByteArray(maxBytes)
        return try {
            val n = stream.read(buf)
            if (n > 0) buf.copyOf(n) else ByteArray(0)
        } catch (_: Exception) {
            ByteArray(0)
        }
    }

    fun toPrintableAscii(bytes: ByteArray): String = buildString(bytes.size) {
        bytes.forEach { b ->
            val c = b.toInt() and 0xFF
            when {
                c == 10 -> append('\n')
                c == 13 -> {}
                c == 9 || c in 32..126 -> append(c.toChar())
                else -> append('.')
            }
        }
    }

    fun toHexString(bytes: ByteArray, limit: Int = 256): String =
        bytes.take(limit).joinToString(" ") { String.format(Locale.ROOT, "%02X", it.toInt() and 0xFF) } +
            if (bytes.size > limit) " … (+${bytes.size - limit} o)" else ""

    private fun errorResult(proto: SocketProto, host: String, port: Int, err: String) = SocketExchangeResult(
        success = false,
        protocol = proto,
        targetHost = host,
        targetPort = port,
        latencyMs = 0L,
        bytesSent = 0,
        bytesReceived = 0,
        responseAscii = "",
        responseHex = "",
        error = err
    )
}
