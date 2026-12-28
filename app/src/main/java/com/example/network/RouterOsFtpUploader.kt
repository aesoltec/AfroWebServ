package com.example.network

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.BufferedReader
import java.io.BufferedWriter
import java.io.IOException
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Client FTP passif binaire minimal pour envoyer le dossier portail captif
 * (sous-dossiers et fichiers binaires préservés) vers un routeur MikroTik.
 * Reprend le parcours fonctionnel de /afroClaude/assets/hotspot.php.
 */
object RouterOsFtpUploader {

    private val PASV_REGEX = Regex("\\((\\d+),(\\d+),(\\d+),(\\d+),(\\d+),(\\d+)\\)")

    suspend fun uploadBinaryTree(
        host: String,
        user: String,
        password: String,
        remoteDir: String,
        files: Map<String, ByteArray>,
        port: Int = 21,
        timeoutMs: Int = 10_000,
    ): Result<Int> = withContext(Dispatchers.IO) {
        val cleanHost = host.trim()
        val cleanDir = remoteDir.trim().trim('/')
        if (cleanHost.isEmpty()) return@withContext Result.failure(IOException("Adresse IP du routeur manquante."))
        if (cleanDir.isEmpty()) return@withContext Result.failure(IOException("Dossier distant invalide."))
        if (files.isEmpty()) return@withContext Result.failure(IOException("Aucun fichier de portail à envoyer."))

        var control: Socket? = null
        try {
            control = Socket().apply {
                connect(InetSocketAddress(cleanHost, port), timeoutMs)
                soTimeout = timeoutMs
            }
            val reader = BufferedReader(InputStreamReader(control.getInputStream(), Charsets.ISO_8859_1))
            val writer = BufferedWriter(OutputStreamWriter(control.getOutputStream(), Charsets.ISO_8859_1))

            fun readReply(): String {
                var line: String?
                var last = ""
                while (true) {
                    line = reader.readLine() ?: break
                    last = line
                    if (line.length >= 4 && line[0].isDigit() && line[1].isDigit() && line[2].isDigit() && line[3] == ' ') {
                        return last
                    }
                }
                return last
            }

            fun cmd(command: String): String {
                writer.write(command)
                writer.write("\r\n")
                writer.flush()
                return readReply()
            }

            fun ensureDir(path: String): Boolean {
                val safePath = path.trim('/')
                if (safePath.isEmpty()) return true
                val segments = safePath.split('/').filter { it.isNotBlank() }
                var built = ""
                for (seg in segments) {
                    if (seg == "." || seg == "..") return false
                    built = if (built.isEmpty()) seg else "$built/$seg"
                    val mkd = cmd("MKD $built")
                    if (mkd.startsWith("257")) continue
                    val cwd = cmd("CWD /$built")
                    if (!cwd.startsWith("250")) return false
                    cmd("CWD /")
                }
                return true
            }

            val banner = readReply()
            if (banner.isEmpty()) {
                return@withContext Result.failure(IOException("Aucune réponse FTP sur $cleanHost:$port."))
            }

            val userReply = cmd("USER $user")
            if (userReply.startsWith("4") || userReply.startsWith("5")) {
                return@withContext Result.failure(IOException("Utilisateur FTP refusé : $userReply"))
            }
            val passReply = cmd("PASS $password")
            if (!passReply.startsWith("230")) {
                return@withContext Result.failure(IOException("Identifiants FTP refusés : $passReply"))
            }

            val typeReply = cmd("TYPE I")
            if (!typeReply.startsWith("200")) {
                return@withContext Result.failure(IOException("Mode binaire FTP refusé : $typeReply"))
            }

            if (!ensureDir(cleanDir)) {
                return@withContext Result.failure(IOException("Création du dossier distant refusée : $cleanDir"))
            }

            val createdDirs = mutableSetOf(cleanDir)
            var uploaded = 0

            for ((rawName, bytes) in files.toSortedMap()) {
                val cleanName = rawName.replace('\\', '/').trimStart('/')
                if (cleanName.isEmpty() || cleanName.split('/').any { it == ".." || it.isEmpty() }) {
                    return@withContext Result.failure(IOException("Chemin de fichier refusé : $rawName"))
                }
                val parent = cleanName.substringBeforeLast('/', "")
                if (parent.isNotEmpty()) {
                    val remoteParent = "$cleanDir/$parent"
                    if (createdDirs.add(remoteParent) && !ensureDir(remoteParent)) {
                        return@withContext Result.failure(IOException("Création du sous-dossier refusée : $remoteParent"))
                    }
                }

                val pasvReply = cmd("PASV")
                val m = PASV_REGEX.find(pasvReply)
                    ?: return@withContext Result.failure(IOException("Mode passif FTP refusé pour $cleanName : $pasvReply"))
                val dataPort = m.groupValues[5].toInt() * 256 + m.groupValues[6].toInt()

                Socket().use { dataSocket ->
                    dataSocket.connect(InetSocketAddress(cleanHost, dataPort), timeoutMs)
                    dataSocket.soTimeout = timeoutMs
                    val storReply = cmd("STOR /$cleanDir/$cleanName")
                    if (!storReply.startsWith("1")) {
                        return@withContext Result.failure(IOException("Envoi refusé pour $cleanName : $storReply"))
                    }
                    dataSocket.getOutputStream().use { out ->
                        out.write(bytes)
                        out.flush()
                    }
                }

                val doneReply = readReply()
                if (!doneReply.startsWith("226") && !doneReply.startsWith("250")) {
                    return@withContext Result.failure(IOException("Transfert incomplet pour $cleanName : $doneReply"))
                }
                uploaded++
            }

            runCatching { cmd("QUIT") }
            Result.success(uploaded)
        } catch (e: Exception) {
            Result.failure(IOException("Échec FTP : ${e.localizedMessage ?: e.javaClass.simpleName}", e))
        } finally {
            runCatching { control?.close() }
        }
    }
}
