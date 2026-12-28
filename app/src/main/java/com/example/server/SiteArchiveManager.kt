package com.example.server

import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

data class SiteInstanceStatus(
    val folderName: String,
    val isMikhmon: Boolean,
    val hasDefaultMikhmonPassword: Boolean,
    val isValid: Boolean,
    val diagnostic: String,
    val fileCount: Int,
    val totalSizeBytes: Long,
    val topFiles: List<String>,
    val rootLabel: String = "www",
    val absolutePath: String = "",
    val hasConfigPhp: Boolean = false,
    val hasVoucherPrint: Boolean = false,
    val mikhmonSessions: List<String> = emptyList(),
)

data class ZipImportResult(
    val importedNames: List<String>,
    val fileCount: Int,
)

/**
 * Gestion réelle et non destructive des instances Mikhmon et sites locaux sous filesDir/www
 * et filesDir/htdocs (emplacement historique /afroClaude).
 * - Aucune donnée fictive ni instance de démonstration inventée.
 * - Protection Zip-Slip stricte et limite de taille lors des imports ZIP.
 * - Préservation intégrale des sous-dossiers et fichiers binaires.
 */
object SiteArchiveManager {
    private const val MAX_UNZIP_BYTES = 300_000_000L
    private const val DEFAULT_MIKHMON_MARKER = "mikhmon>|>aWNlbA=="
    private val SAFE_NAME_REGEX = Regex("^[A-Za-z0-9._-]{1,40}$")
    private val SESSION_KEY_REGEX = Regex("\\\$data\\s*\\[\\s*['\"]([A-Za-z0-9_.-]+)['\"]\\s*\\]")

    val EXPECTED_MIKHMON_NAMES: List<String> = listOf(
        "MIKHMON-AIO",
        "mikhmon-v3",
        "mikhmon-v7112",
        "mikhmon-v7135",
    )

    fun listInstances(sitesRoot: File, rootLabel: String = "www"): List<SiteInstanceStatus> {
        if (!sitesRoot.isDirectory) return emptyList()
        val dirs = sitesRoot.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }
            ?.sortedBy { it.name.lowercase() }.orEmpty()
        return dirs.map { inspectInstance(it, rootLabel) }
    }

    /**
     * Inspecte toutes les racines réelles (ex. htdocs et www) sans jamais déplacer,
     * copier ni créer de dossier fictif.
     */
    fun listInstancesAcrossRoots(roots: Map<String, File>): List<SiteInstanceStatus> {
        val out = mutableListOf<SiteInstanceStatus>()
        for ((label, root) in roots) {
            out.addAll(listInstances(root, label))
        }
        return out.sortedWith(compareBy({ !it.isMikhmon }, { it.folderName.lowercase() }, { it.rootLabel }))
    }

    fun missingExpectedMikhmon(instances: List<SiteInstanceStatus>): List<String> {
        val presentNames = instances.filter { it.isMikhmon }.map { it.folderName.lowercase() }.toSet()
        return EXPECTED_MIKHMON_NAMES.filter { it.lowercase() !in presentNames }
    }

    fun inspectInstance(dir: File, rootLabel: String = "www"): SiteInstanceStatus {
        val allFiles = dir.walkTopDown().filter { it.isFile }.toList()
        val topFiles = dir.listFiles()
            ?.sortedWith(compareBy({ !it.isDirectory }, { it.name.lowercase() }))
            ?.map { if (it.isDirectory) "${it.name}/" else it.name }
            .orEmpty()
        val hasAdminPhp = File(dir, "admin.php").isFile
        val hasConfigPhp = File(dir, "include/config.php").isFile
        val hasVoucherPrint = File(dir, "voucher/print.php").isFile
        val hasIndexHtml = File(dir, "index.html").isFile
        val hasLoginHtml = File(dir, "login.html").isFile
        val hasIndexPhp = File(dir, "index.php").isFile
        val defaultPwd = hasAdminPhp && hasDefaultMikhmonPassword(dir)
        val sessions = if (hasAdminPhp && hasConfigPhp) parseMikhmonSessionNames(dir) else emptyList()

        val (isValid, diag) = when {
            allFiles.isEmpty() -> false to "Dossier vide — importez une archive ZIP valide."
            hasAdminPhp && !hasConfigPhp ->
                false to "Instance Mikhmon incomplète : include/config.php absent."
            hasAdminPhp && defaultPwd ->
                true to "Instance Mikhmon • Mot de passe par défaut 1234 détecté !"
            hasAdminPhp ->
                true to buildString {
                    append("Instance Mikhmon valide")
                    if (sessions.isNotEmpty()) {
                        append(" • ${sessions.size} session(s) détectée(s)")
                    } else {
                        append(" • 0 serveur enregistré (ajoutez vos routeurs localement)")
                    }
                }
            hasIndexHtml || hasLoginHtml ->
                true to if (hasLoginHtml && !hasIndexHtml) "Portail captif Hotspot (login.html)" else "Site web statique prêt"
            hasIndexPhp ->
                true to "Site PHP détecté (exécuté via le moteur PHP local si disponible)."
            else ->
                false to "Incomplet : index.html, login.html ou admin.php introuvable."
        }

        return SiteInstanceStatus(
            folderName = dir.name,
            isMikhmon = hasAdminPhp,
            hasDefaultMikhmonPassword = defaultPwd,
            isValid = isValid,
            diagnostic = diag,
            fileCount = allFiles.size,
            totalSizeBytes = allFiles.sumOf { it.length() },
            topFiles = topFiles,
            rootLabel = rootLabel,
            absolutePath = dir.absolutePath,
            hasConfigPhp = hasConfigPhp,
            hasVoucherPrint = hasVoucherPrint,
            mikhmonSessions = sessions,
        )
    }

    /**
     * Extrait UNIQUEMENT les noms de sessions routeurs déclarés dans include/config.php
     * sans jamais lire ni retourner de mot de passe ou de clé API.
     */
    fun parseMikhmonSessionNames(siteDir: File): List<String> {
        val cfg = File(siteDir, "include/config.php")
        if (!cfg.isFile) return emptyList()
        return runCatching {
            val found = linkedSetOf<String>()
            cfg.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.forEach { line ->
                    SESSION_KEY_REGEX.findAll(line).forEach { m ->
                        val name = m.groupValues[1].trim()
                        if (name.isNotEmpty() && !name.equals("mikhmon", ignoreCase = true)) {
                            found.add(name)
                        }
                    }
                }
            }
            found.toList()
        }.getOrDefault(emptyList())
    }

    fun hasDefaultMikhmonPassword(siteDir: File): Boolean {
        val cfg = File(siteDir, "include/config.php")
        if (!cfg.isFile) return false
        return runCatching {
            cfg.bufferedReader(Charsets.UTF_8).useLines { lines ->
                lines.any { it.contains(DEFAULT_MIKHMON_MARKER) }
            }
        }.getOrDefault(false)
    }

    /**
     * Extrait un ZIP dans [workDir] avec protection Zip-Slip stricte.
     */
    fun unzipSafe(source: InputStream, targetDir: File): Int {
        targetDir.mkdirs()
        val base = targetDir.canonicalPath + File.separator
        var totalBytes = 0L
        var fileCount = 0
        val buffer = ByteArray(8192)

        ZipInputStream(source).use { zip ->
            var entry: ZipEntry? = zip.nextEntry
            while (entry != null) {
                val entryName = entry.name.replace('\\', '/')
                if (entryName.isBlank() || entryName.startsWith("/") || entryName.split('/').any { it == ".." }) {
                    throw IOException("Archive invalide : chemin non autorisé ($entryName)")
                }
                val outFile = File(targetDir, entryName)
                val canonical = outFile.canonicalPath
                if (canonical != targetDir.canonicalPath && !canonical.startsWith(base)) {
                    throw IOException("Archive invalide : tentative de sortie du répertoire ($entryName)")
                }
                if (entry.isDirectory) {
                    outFile.mkdirs()
                } else {
                    outFile.parentFile?.mkdirs()
                    FileOutputStream(outFile).use { out ->
                        var read: Int
                        while (zip.read(buffer).also { read = it } > 0) {
                            totalBytes += read
                            if (totalBytes > MAX_UNZIP_BYTES) {
                                throw IOException("Archive trop volumineuse (> 300 Mo)")
                            }
                            out.write(buffer, 0, read)
                        }
                    }
                    fileCount++
                }
                zip.closeEntry()
                entry = zip.nextEntry
            }
        }
        return fileCount
    }

    /**
     * Importe une ou plusieurs instances Mikhmon (contenant admin.php) ou un site statique
     * (contenant index.html/login.html) depuis une archive ZIP sans jamais supprimer les autres dossiers.
     * En cas d'échec de remplacement d'un dossier existant, l'ancien dossier est restauré.
     */
    fun importZipSite(
        source: InputStream,
        sitesRoot: File,
        workDir: File,
        fallbackName: String = "site-importe",
    ): ZipImportResult {
        sitesRoot.mkdirs()
        deleteRecursive(workDir)
        workDir.mkdirs()
        try {
            val extractedFiles = unzipSafe(source, workDir)
            if (extractedFiles == 0) {
                throw IOException("Archive ZIP vide.")
            }

            // Detect Mikhmon folders first (matching /afroClaude/Installer.java)
            val mikhmonDirs = mutableListOf<File>()
            findMikhmonDirs(workDir, 0, mikhmonDirs)

            val candidates = if (mikhmonDirs.isNotEmpty()) {
                mikhmonDirs
            } else {
                // Single root site or top-level subdirectories containing index/login
                val topChildren = workDir.listFiles().orEmpty()
                val topDirs = topChildren.filter { it.isDirectory }
                val topFiles = topChildren.filter { it.isFile }
                when {
                    topFiles.any { it.name in setOf("index.html", "login.html", "index.php") } -> listOf(workDir)
                    topDirs.isNotEmpty() -> topDirs
                    else -> listOf(workDir)
                }
            }

            val imported = mutableListOf<String>()
            for (src in candidates) {
                val rawName = if (src == workDir) fallbackName else src.name
                val safeName = sanitizeFolderName(rawName)
                val target = File(sitesRoot, safeName)
                val backup = File(workDir.parentFile ?: sitesRoot, ".backup-$safeName-${System.nanoTime()}")

                var movedOld = false
                try {
                    if (target.exists()) {
                        if (!target.renameTo(backup)) {
                            throw IOException("Remplacement impossible pour $safeName")
                        }
                        movedOld = true
                    }
                    copyDirectoryBinary(src, target)
                    if (movedOld) deleteRecursive(backup)
                    imported.add(safeName)
                } catch (e: Exception) {
                    if (movedOld && !target.exists()) {
                        backup.renameTo(target)
                    } else if (movedOld && backup.exists()) {
                        deleteRecursive(target)
                        backup.renameTo(target)
                    }
                    throw e
                }
            }

            return ZipImportResult(imported, extractedFiles)
        } finally {
            deleteRecursive(workDir)
        }
    }

    /**
     * Exporte un dossier complet en ZIP binaire en préservant tous les sous-dossiers.
     */
    fun exportFolderToZip(folder: File, out: OutputStream, wrapInRootName: Boolean = true): Int {
        if (!folder.isDirectory) throw IOException("Dossier introuvable : ${folder.name}")
        val basePath = folder.canonicalPath + File.separator
        val prefix = if (wrapInRootName) "${folder.name}/" else ""
        var count = 0
        ZipOutputStream(out).use { zip ->
            folder.walkTopDown()
                .filter { it.isFile }
                .sortedBy { it.canonicalPath }
                .forEach { file ->
                    val rel = file.canonicalPath.removePrefix(basePath).replace(File.separatorChar, '/')
                    zip.putNextEntry(ZipEntry(prefix + rel))
                    FileInputStream(file).use { it.copyTo(zip) }
                    zip.closeEntry()
                    count++
                }
        }
        return count
    }

    /**
     * Exporte la sauvegarde ZIP de tous les dossiers présents dans [sitesRoot].
     * Pour les instances Mikhmon, inclut l'arborescence complète ou les configs selon [configsOnly].
     */
    fun exportBackupZip(sitesRoot: File, out: OutputStream, configsOnly: Boolean = false): Int =
        exportBackupZipAcrossRoots(mapOf("" to sitesRoot), out, configsOnly)

    /**
     * Exporte la sauvegarde ZIP de tous les dossiers présents dans plusieurs racines réelles
     * (ex. htdocs et www) sans mélanger leurs chemins.
     */
    fun exportBackupZipAcrossRoots(roots: Map<String, File>, out: OutputStream, configsOnly: Boolean = false): Int {
        val entries = mutableListOf<Triple<String, File, File>>() // (zipPrefix, rootDir, siteDir)
        for ((label, root) in roots) {
            if (!root.isDirectory) continue
            root.listFiles()?.filter { it.isDirectory && !it.name.startsWith(".") }
                ?.sortedBy { it.name.lowercase() }
                ?.forEach { dir ->
                    val prefix = if (label.isBlank()) dir.name else "$label/${dir.name}"
                    entries.add(Triple(prefix, root, dir))
                }
        }
        if (entries.isEmpty()) throw IOException("Aucune instance ou site à sauvegarder.")
        var count = 0
        ZipOutputStream(out).use { zip ->
            for ((prefix, _, dir) in entries) {
                val base = dir.canonicalPath + File.separator
                if (configsOnly && File(dir, "admin.php").isFile) {
                    val cfg = File(dir, "include/config.php")
                    if (cfg.isFile) {
                        zip.putNextEntry(ZipEntry("$prefix/include/config.php"))
                        FileInputStream(cfg).use { it.copyTo(zip) }
                        zip.closeEntry()
                        count++
                    }
                } else {
                    dir.walkTopDown()
                        .filter { it.isFile }
                        .sortedBy { it.canonicalPath }
                        .forEach { f ->
                            val rel = f.canonicalPath.removePrefix(base).replace(File.separatorChar, '/')
                            zip.putNextEntry(ZipEntry("$prefix/$rel"))
                            FileInputStream(f).use { it.copyTo(zip) }
                            zip.closeEntry()
                            count++
                        }
                }
            }
        }
        if (count == 0) throw IOException("Aucun fichier de configuration trouvé à sauvegarder.")
        return count
    }

    fun exportBackupZipBytes(sitesRoot: File, configsOnly: Boolean = false): ByteArray {
        val bos = ByteArrayOutputStream()
        exportBackupZip(sitesRoot, bos, configsOnly)
        return bos.toByteArray()
    }

    fun renameSite(sitesRoot: File, oldName: String, newName: String): Result<String> {
        val cleanNew = newName.trim()
        if (!SAFE_NAME_REGEX.matches(cleanNew) || cleanNew.startsWith(".")) {
            return Result.failure(IOException("Nom refusé : utilisez lettres, chiffres, point, - ou _ (max 40)."))
        }
        val src = File(sitesRoot, oldName)
        val dst = File(sitesRoot, cleanNew)
        if (!src.isDirectory) return Result.failure(IOException("Dossier source introuvable : $oldName"))
        if (dst.exists()) return Result.failure(IOException("Un dossier nommé '$cleanNew' existe déjà."))
        return if (src.renameTo(dst)) Result.success(cleanNew)
        else Result.failure(IOException("Impossible de renommer '$oldName' en '$cleanNew'."))
    }

    fun deleteSite(sitesRoot: File, name: String): Result<Unit> {
        val base = sitesRoot.canonicalPath + File.separator
        val target = File(sitesRoot, name)
        if (!target.canonicalPath.startsWith(base)) {
            return Result.failure(IOException("Chemin de suppression refusé."))
        }
        if (!target.exists()) return Result.failure(IOException("Dossier introuvable : $name"))
        deleteRecursive(target)
        return if (!target.exists()) Result.success(Unit)
        else Result.failure(IOException("Suppression incomplète pour $name."))
    }

    fun listEditableFiles(siteDir: File): List<String> {
        if (!siteDir.isDirectory) return emptyList()
        val base = siteDir.canonicalPath + File.separator
        val editableExts = setOf("html", "htm", "css", "js", "json", "txt", "xml", "xsd", "svg", "php")
        return siteDir.walkTopDown()
            .filter { it.isFile && it.extension.lowercase() in editableExts && it.length() <= 512_000L }
            .map { it.canonicalPath.removePrefix(base).replace(File.separatorChar, '/') }
            .sorted()
            .toList()
    }

    fun sanitizeFolderName(raw: String): String {
        val cleaned = raw.trim().replace(Regex("[^A-Za-z0-9._-]"), "-").trim('-', '.')
        return cleaned.take(40).ifEmpty { "site-importe" }
    }

    private fun findMikhmonDirs(dir: File, depth: Int, found: MutableList<File>) {
        if (File(dir, "admin.php").isFile) {
            found.add(dir)
            return
        }
        if (depth >= 4) return
        dir.listFiles()?.filter { it.isDirectory }?.sortedBy { it.name.lowercase() }?.forEach { child ->
            findMikhmonDirs(child, depth + 1, found)
        }
    }

    private fun copyDirectoryBinary(src: File, dst: File) {
        val base = src.canonicalPath + File.separator
        dst.mkdirs()
        src.walkTopDown().forEach { item ->
            val rel = if (item == src) "" else item.canonicalPath.removePrefix(base)
            val target = if (rel.isEmpty()) dst else File(dst, rel)
            if (item.isDirectory) {
                target.mkdirs()
            } else {
                target.parentFile?.mkdirs()
                FileInputStream(item).use { input ->
                    FileOutputStream(target).use { output -> input.copyTo(output) }
                }
            }
        }
    }

    fun deleteRecursive(file: File) {
        if (!file.exists()) return
        file.listFiles()?.forEach { deleteRecursive(it) }
        file.delete()
    }
}
