package com.aesoltec.afrowebserv.data.routeros

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.ByteArrayInputStream
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.io.PrintWriter
import java.net.InetSocketAddress
import java.net.Socket
import java.util.zip.ZipInputStream

data class FtpUploadResult(
    val success: Boolean,
    val uploadedFiles: List<String> = emptyList(),
    val message: String = ""
)

/**
 * Client FTP passif minimal (RFC 959) en Kotlin pur pour déployer automatiquement
 * les pages du portail captif (login.html, alogin.html, status.html, style.css)
 * dans le dossier `hotspot/` du routeur MikroTik.
 */
object FtpPortalUploader {

    suspend fun uploadPortalZip(
        host: String,
        ftpPort: Int = 21,
        user: String,
        pass: String,
        targetDir: String = "hotspot",
        zipBytes: ByteArray,
        onProgress: (String) -> Unit = {}
    ): FtpUploadResult = withContext(Dispatchers.IO) {
        val uploaded = mutableListOf<String>()
        var controlSocket: Socket? = null
        try {
            controlSocket = Socket()
            controlSocket.connect(InetSocketAddress(host.trim(), ftpPort), 5000)
            controlSocket.soTimeout = 7000

            val reader = BufferedReader(InputStreamReader(controlSocket.getInputStream(), Charsets.UTF_8))
            val writer = PrintWriter(OutputStreamWriter(controlSocket.getOutputStream(), Charsets.UTF_8), true)

            val greeting = readFtpResponse(reader)
            if (!greeting.startsWith("220")) {
                return@withContext FtpUploadResult(false, uploaded, "Serveur FTP non prêt : $greeting")
            }

            writer.print("USER ${user.trim()}\r\n")
            writer.flush()
            val userResp = readFtpResponse(reader)
            if (userResp.startsWith("331")) {
                writer.print("PASS $pass\r\n")
                writer.flush()
                val passResp = readFtpResponse(reader)
                if (!passResp.startsWith("230")) {
                    return@withContext FtpUploadResult(false, uploaded, "Identifiants FTP refusés : $passResp")
                }
            } else if (!userResp.startsWith("230")) {
                return@withContext FtpUploadResult(false, uploaded, "Erreur USER FTP : $userResp")
            }

            // Binary transfer mode
            writer.print("TYPE I\r\n")
            writer.flush()
            readFtpResponse(reader)

            // Ensure and enter target directory (e.g., hotspot)
            val cleanDir = targetDir.trim().trim('/')
            if (cleanDir.isNotEmpty()) {
                writer.print("CWD $cleanDir\r\n")
                writer.flush()
                val cwdResp = readFtpResponse(reader)
                if (!cwdResp.startsWith("250")) {
                    writer.print("MKD $cleanDir\r\n")
                    writer.flush()
                    readFtpResponse(reader)
                    writer.print("CWD $cleanDir\r\n")
                    writer.flush()
                    readFtpResponse(reader)
                }
            }

            // Extract and upload each entry from the generated ZIP
            ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                var entry = zis.nextEntry
                while (entry != null) {
                    if (!entry.isDirectory) {
                        val fileName = entry.name.substringAfterLast('/')
                        val fileBytes = zis.readBytes()

                        withContext(Dispatchers.Main) {
                            onProgress("Envoi de $cleanDir/$fileName (${fileBytes.size} o)…")
                        }

                        val (dataHost, dataPort) = enterPassiveMode(writer, reader, host.trim())
                            ?: return@withContext FtpUploadResult(false, uploaded, "Échec du mode passif FTP (PASV)")

                        Socket().use { dataSocket ->
                            dataSocket.connect(InetSocketAddress(dataHost, dataPort), 5000)
                            dataSocket.soTimeout = 7000

                            writer.print("STOR $fileName\r\n")
                            writer.flush()
                            val storStart = readFtpResponse(reader)
                            if (!storStart.startsWith("150") && !storStart.startsWith("125")) {
                                return@withContext FtpUploadResult(false, uploaded, "Refus STOR $fileName : $storStart")
                            }

                            dataSocket.getOutputStream().use { out ->
                                out.write(fileBytes)
                                out.flush()
                            }
                        }

                        val storDone = readFtpResponse(reader)
                        if (storDone.startsWith("226") || storDone.startsWith("250")) {
                            uploaded.add(fileName)
                        } else {
                            return@withContext FtpUploadResult(false, uploaded, "Fin d'envoi inattendue : $storDone")
                        }
                    }
                    zis.closeEntry()
                    entry = zis.nextEntry
                }
            }

            writer.print("QUIT\r\n")
            writer.flush()

            FtpUploadResult(
                success = uploaded.isNotEmpty(),
                uploadedFiles = uploaded,
                message = "${uploaded.size} fichier(s) déployé(s) dans /$cleanDir sur $host"
            )
        } catch (e: Exception) {
            FtpUploadResult(
                success = false,
                uploadedFiles = uploaded,
                message = "Erreur FTP : ${e.message ?: "Vérifiez que /ip service ftp est activé"}"
            )
        } finally {
            try { controlSocket?.close() } catch (_: Exception) { }
        }
    }

    /**
     * Uploads a single raw file (e.g. a `.rsc` script) to the router's FTP root (or optional folder).
     */
    suspend fun uploadRawFile(
        host: String,
        ftpPort: Int = 21,
        user: String,
        pass: String,
        fileName: String,
        contentBytes: ByteArray,
        targetDir: String = ""
    ): FtpUploadResult = withContext(Dispatchers.IO) {
        val safeName = fileName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "script.rsc" }
        var controlSocket: Socket? = null
        try {
            controlSocket = Socket()
            controlSocket.connect(InetSocketAddress(host.trim(), ftpPort), 5000)
            controlSocket.soTimeout = 7000

            val reader = BufferedReader(InputStreamReader(controlSocket.getInputStream(), Charsets.UTF_8))
            val writer = PrintWriter(OutputStreamWriter(controlSocket.getOutputStream(), Charsets.UTF_8), true)

            val greeting = readFtpResponse(reader)
            if (!greeting.startsWith("220")) {
                return@withContext FtpUploadResult(false, emptyList(), "Serveur FTP non prêt : $greeting")
            }

            writer.print("USER ${user.trim()}\r\n")
            writer.flush()
            val userResp = readFtpResponse(reader)
            if (userResp.startsWith("331")) {
                writer.print("PASS $pass\r\n")
                writer.flush()
                val passResp = readFtpResponse(reader)
                if (!passResp.startsWith("230")) {
                    return@withContext FtpUploadResult(false, emptyList(), "Identifiants FTP refusés : $passResp")
                }
            } else if (!userResp.startsWith("230")) {
                return@withContext FtpUploadResult(false, emptyList(), "Erreur USER FTP : $userResp")
            }

            writer.print("TYPE I\r\n")
            writer.flush()
            readFtpResponse(reader)

            val cleanDir = targetDir.trim().trim('/')
            if (cleanDir.isNotEmpty()) {
                writer.print("CWD $cleanDir\r\n")
                writer.flush()
                val cwdResp = readFtpResponse(reader)
                if (!cwdResp.startsWith("250")) {
                    writer.print("MKD $cleanDir\r\n")
                    writer.flush()
                    readFtpResponse(reader)
                    writer.print("CWD $cleanDir\r\n")
                    writer.flush()
                    readFtpResponse(reader)
                }
            }

            val (dataHost, dataPort) = enterPassiveMode(writer, reader, host.trim())
                ?: return@withContext FtpUploadResult(false, emptyList(), "Échec du mode passif FTP (PASV)")

            Socket().use { dataSocket ->
                dataSocket.connect(InetSocketAddress(dataHost, dataPort), 5000)
                dataSocket.soTimeout = 7000

                writer.print("STOR $safeName\r\n")
                writer.flush()
                val storStart = readFtpResponse(reader)
                if (!storStart.startsWith("150") && !storStart.startsWith("125")) {
                    return@withContext FtpUploadResult(false, emptyList(), "Refus STOR $safeName : $storStart")
                }
                dataSocket.getOutputStream().use { out ->
                    out.write(contentBytes)
                    out.flush()
                }
            }

            val storDone = readFtpResponse(reader)
            writer.print("QUIT\r\n")
            writer.flush()

            if (storDone.startsWith("226") || storDone.startsWith("250")) {
                FtpUploadResult(true, listOf(safeName), "Fichier $safeName envoyé sur $host")
            } else {
                FtpUploadResult(false, emptyList(), "Fin d'envoi inattendue : $storDone")
            }
        } catch (e: Exception) {
            FtpUploadResult(
                false,
                emptyList(),
                "Erreur FTP : ${e.message ?: "Vérifiez que /ip service ftp est activé"}"
            )
        } finally {
            try { controlSocket?.close() } catch (_: Exception) { }
        }
    }

    private fun readFtpResponse(reader: BufferedReader): String {
        var line = reader.readLine() ?: return ""
        val first = line
        // Handle multi-line FTP replies (e.g., "220-...")
        if (first.length >= 4 && first[3] == '-') {
            val code = first.substring(0, 3)
            while (true) {
                line = reader.readLine() ?: break
                if (line.startsWith("$code ")) return line
            }
        }
        return line
    }

    private fun enterPassiveMode(
        writer: PrintWriter,
        reader: BufferedReader,
        fallbackHost: String
    ): Pair<String, Int>? {
        writer.print("PASV\r\n")
        writer.flush()
        val resp = readFtpResponse(reader)
        if (!resp.startsWith("227")) return null
        val start = resp.indexOf('(')
        val end = resp.indexOf(')')
        if (start < 0 || end <= start) return null
        val parts = resp.substring(start + 1, end).split(",").mapNotNull { it.trim().toIntOrNull() }
        if (parts.size != 6) return null
        val ip = "${parts[0]}.${parts[1]}.${parts[2]}.${parts[3]}"
        val port = (parts[4] shl 8) or parts[5]
        // Use fallbackHost if router returns a private/mismatch NAT address
        val finalHost = if (ip == "0.0.0.0" || ip.startsWith("127.")) fallbackHost else ip
        return finalHost to port
    }
}
