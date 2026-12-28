package com.aesoltec.afrowebserv.data.server

import android.content.Context
import java.io.BufferedReader
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.FileReader
import java.io.FileWriter
import java.io.InputStream
import java.io.OutputStream
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Installs, patches, backs up and manages the real PHP Mikhmon instances
 * under filesDir/htdocs (mirroring the original AfroWebServ Installer & Brand logic).
 */
object PhpHtdocsInstaller {
    private const val INSTALL_VERSION = "9"
    private val ADDON_FILES = listOf(
        "afro.php",
        "afro-grid.js",
        "scan.php",
        "afro-scan.js",
        "scanner.php",
        "afro-menu.js",
        "routers.php",
        "afro.css",
        "wizard.php",
        "schema.png",
        "hotspot.php",
        "md5.js",
        "afrobox.php"
    )
    private val LEGACY_RENAMES = listOf(
        "AESOLTEC-AIO" to "MIKHMON-AIO",
        "aesoltec-v3" to "mikhmon-v3",
        "aesoltec-v7112" to "mikhmon-v7112",
        "aesoltec-v7135" to "mikhmon-v7135",
        "aesoltec-importe" to "mikhmon-importe"
    )
    private val DEFAULT_CONFIG_PHP = """
        <?php if(substr(${'$'}_SERVER["REQUEST_URI"], -10) == "config.php"){header("Location:./");};
        ${'$'}data['mikhmon'] = array ('1'=>'mikhmon<|<mikhmon','mikhmon>|>aWNlbA==');
        
    """.trimIndent()

    @Synchronized
    fun installAndPatch(context: Context, root: File = File(context.filesDir, "htdocs")) {
        root.mkdirs()
        for ((oldName, newName) in LEGACY_RENAMES) {
            val oldDir = File(root, oldName)
            val newDir = File(root, newName)
            if (oldDir.isDirectory && !newDir.exists()) {
                oldDir.renameTo(newDir)
            }
        }

        val done = File(root, ".installed")
        val alreadyCurrent = done.isFile && runCatching {
            BufferedReader(FileReader(done)).use { it.readLine() == INSTALL_VERSION }
        }.getOrDefault(false)

        if (!alreadyCurrent) {
            val removedNow = readRemoved(root).map { legacyFolderTarget(it) }.toSet()
            val base = root.canonicalPath + File.separator
            val newAio = !File(root, "MIKHMON-AIO").exists()

            runCatching {
                context.assets.open("htdocs.zip").use { assetStream ->
                    ZipInputStream(assetStream).use { zip ->
                        var entry = zip.nextEntry
                        while (entry != null) {
                            val name = entry.name.replace("\\", "/")
                            val topFolder = name.substringBefore("/")
                            val outFile = File(root, name)
                            if (!outFile.canonicalPath.startsWith(base)) {
                                throw SecurityException("Archive invalide: $name")
                            }
                            if (!removedNow.contains(topFolder)) {
                                if (entry.isDirectory) {
                                    outFile.mkdirs()
                                } else {
                                    val isConfig = name.endsWith("include/config.php")
                                    val existingValid = outFile.isFile && (!isConfig || runCatching {
                                        val txt = outFile.readText(Charsets.UTF_8)
                                        !txt.contains("\\x27") && (txt.contains("mikhmon<|<") || txt.contains("\$data['"))
                                    }.getOrDefault(false))
                                    if (!existingValid) {
                                        outFile.parentFile?.mkdirs()
                                        FileOutputStream(outFile).use { out -> zip.copyTo(out) }
                                    }
                                }
                            }
                            entry = zip.nextEntry
                        }
                    }
                }
            }

            // Copy v7135 router config into newly created MIKHMON-AIO if present
            val fromConfig = File(root, "mikhmon-v7135/include/config.php")
            val aioConfig = File(root, "MIKHMON-AIO/include/config.php")
            if (newAio && fromConfig.isFile && aioConfig.parentFile?.isDirectory == true) {
                runCatching {
                    val text = fromConfig.readText(Charsets.UTF_8)
                    if (text.contains("mikhmon<|<") && !text.contains("\\x27")) {
                        fromConfig.copyTo(aioConfig, overwrite = true)
                    }
                }
            }

            done.writeText(INSTALL_VERSION, Charsets.UTF_8)
        }

        // Repair any corrupted \x27 config.php and ensure every Mikhmon site has valid default mikhmon/1234 entry
        for (site in listSites(root)) {
            val cfg = File(site, "include/config.php")
            if (cfg.isFile) {
                runCatching {
                    val raw = cfg.readText(Charsets.UTF_8)
                    if (raw.contains("\\x27")) {
                        cfg.writeText(raw.replace("\\x27", "'"), Charsets.UTF_8)
                    }
                }
            }
            val validCfg = cfg.isFile && runCatching {
                val txt = cfg.readText(Charsets.UTF_8)
                !txt.contains("\\x27") && txt.contains("mikhmon<|<")
            }.getOrDefault(false)
            if (!validCfg) {
                cfg.parentFile?.mkdirs()
                cfg.writeText(DEFAULT_CONFIG_PHP, Charsets.UTF_8)
            }
        }

        deployAddons(context, root)
        ensureRootIndexPhp(root)
    }

    @Synchronized
    fun deployAddons(context: Context, root: File = File(context.filesDir, "htdocs")) {
        root.mkdirs()
        for (assetName in ADDON_FILES) {
            runCatching {
                context.assets.open(assetName).use { input ->
                    FileOutputStream(File(root, assetName)).use { output ->
                        input.copyTo(output)
                    }
                }
            }
        }
        for (site in listSites(root)) {
            securePpp(site)
            injectScript(File(site, "include/menu.php"), "afro-menu.js")
            injectScript(File(site, "voucher/print.php"), "afro-grid.js")
            injectScript(File(site, "settings/settings.php"), "afro-scan.js")
        }
    }

    fun listSites(root: File): List<File> {
        val all = root.listFiles() ?: return emptyList()
        return all.filter { it.isDirectory && File(it, "admin.php").isFile }
            .sortedWith(
                compareBy<File> { !it.name.equals("MIKHMON-AIO", ignoreCase = true) }
                    .thenBy { it.name.lowercase(Locale.ROOT) }
            )
    }

    fun hasWeakDefaultPassword(siteDir: File): Boolean {
        val cfg = File(siteDir, "include/config.php")
        if (!cfg.isFile) return false
        return runCatching {
            cfg.readText(Charsets.ISO_8859_1).contains("mikhmon>|>aWNlbA==")
        }.getOrDefault(false)
    }

    fun importSitesZip(context: Context, source: InputStream, root: File, workDir: File): Int {
        workDir.deleteRecursively()
        workDir.mkdirs()
        return try {
            unzipSafe(source, workDir)
            val found = mutableListOf<File>()
            findSites(workDir, 0, found)
            for (site in found) {
                var name = if (site == workDir) {
                    "mikhmon-importe"
                } else {
                    site.name.replace(Regex("[^A-Za-z0-9._-]"), "-")
                }
                if (name.startsWith(".")) name = "mikhmon-importe"
                val target = File(root, name)
                val backupOld = File(workDir.parentFile, "ancien-$name")
                backupOld.deleteRecursively()
                if (target.exists() && !target.renameTo(backupOld)) {
                    throw IllegalStateException("Remplacement impossible de $name")
                }
                if (!site.renameTo(target)) {
                    backupOld.renameTo(target)
                    throw IllegalStateException("Copie impossible de $name")
                }
                backupOld.deleteRecursively()
            }
            if (found.isNotEmpty()) {
                deployAddons(context, root)
            }
            found.size
        } finally {
            workDir.deleteRecursively()
        }
    }

    fun backupConfigs(root: File, out: OutputStream) {
        ZipOutputStream(out).use { zip ->
            for (site in listSites(root)) {
                val cfg = File(site, "include/config.php")
                if (!cfg.isFile) continue
                zip.putNextEntry(ZipEntry("${site.name}/include/config.php"))
                FileInputStream(cfg).use { it.copyTo(zip) }
                zip.closeEntry()
            }
        }
    }

    fun restoreConfigs(source: InputStream, root: File, workDir: File): Int {
        workDir.deleteRecursively()
        workDir.mkdirs()
        return try {
            unzipSafe(source, workDir)
            var count = 0
            for (site in listSites(root)) {
                var saved = File(workDir, "${site.name}/include/config.php")
                if (!saved.isFile) {
                    for ((oldName, newName) in LEGACY_RENAMES) {
                        if (newName == site.name) {
                            val alt = File(workDir, "$oldName/include/config.php")
                            if (alt.isFile) {
                                saved = alt
                                break
                            }
                        }
                    }
                }
                if (!saved.isFile) continue
                val dest = File(site, "include/config.php")
                dest.parentFile?.mkdirs()
                saved.copyTo(dest, overwrite = true)
                count++
            }
            if (count == 0) {
                throw IllegalStateException("Aucune configuration Mikhmon reconnue dans ce fichier")
            }
            count
        } finally {
            workDir.deleteRecursively()
        }
    }

    fun changeSite(root: File, site: File, newName: String?) {
        val oldName = site.name
        if (newName == null) {
            site.deleteRecursively()
        } else {
            val trimmed = newName.trim()
            val target = File(root, trimmed)
            if (!trimmed.matches(Regex("[A-Za-z0-9_-]{1,40}")) || target.exists() || !site.renameTo(target)) {
                throw IllegalArgumentException("Nom refusé ou déjà utilisé (lettres, chiffres, - et _)")
            }
        }
        FileWriter(File(root, ".removed"), true).use { it.write("$oldName\n") }
    }

    private fun ensureRootIndexPhp(root: File) {
        val indexPhp = File(root, "index.php")
        if (indexPhp.exists()) return
        indexPhp.writeText(
            """
            <?php
            ${'$'}sites = array_filter(glob('*/admin.php') ?: []);
            sort(${'$'}sites);
            ?><!doctype html>
            <html lang="fr">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width,initial-scale=1">
              <title>AfroWebServ · Serveur Local PHP</title>
              <link rel="stylesheet" href="/afro.css">
            </head>
            <body>
              <h2>AfroWebServ · PHP <?= htmlspecialchars(PHP_VERSION) ?></h2>
              <div class="c">
                <b>Instances Mikhmon installées</b>
                <?php foreach (${'$'}sites as ${'$'}p): ${'$'}d = dirname(${'$'}p); ?>
                  <a class="b" href="/<?= rawurlencode(${'$'}d) ?>/"><?= htmlspecialchars(${'$'}d) ?></a>
                <?php endforeach; ?>
              </div>
              <div class="c">
                <b>Outils PHP locaux</b>
                <a class="b" href="/afrobox.php">AfroBox (API MikroTik)</a>
                <a class="b" href="/wizard.php">Configurer un MikroTik (Wizard)</a>
                <a class="b" href="/scanner.php">Scanner des routeurs</a>
              </div>
            </body>
            </html>
            """.trimIndent(),
            Charsets.UTF_8
        )
    }

    private fun legacyFolderTarget(name: String): String {
        return LEGACY_RENAMES.firstOrNull { it.first == name }?.second ?: name
    }

    private fun readRemoved(root: File): Set<String> {
        val file = File(root, ".removed")
        if (!file.isFile) return emptySet()
        return runCatching {
            file.readLines(Charsets.UTF_8).map { it.trim() }.filter { it.isNotEmpty() }.toSet()
        }.getOrDefault(emptySet())
    }

    private fun unzipSafe(source: InputStream, target: File) {
        val base = target.canonicalPath + File.separator
        var total = 0L
        val buf = ByteArray(8192)
        ZipInputStream(source).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val out = File(target, entry.name)
                if (!out.canonicalPath.startsWith(base)) {
                    throw SecurityException("Archive invalide")
                }
                if (entry.isDirectory) {
                    out.mkdirs()
                } else {
                    out.parentFile?.mkdirs()
                    FileOutputStream(out).use { os ->
                        var n: Int
                        while (zip.read(buf).also { n = it } > 0) {
                            total += n
                            if (total > 300_000_000L) throw IllegalStateException("Archive trop grande")
                            os.write(buf, 0, n)
                        }
                    }
                }
                entry = zip.nextEntry
            }
        }
    }

    private fun findSites(dir: File, depth: Int, found: MutableList<File>) {
        if (File(dir, "admin.php").isFile) {
            found.add(dir)
            return
        }
        if (depth >= 4) return
        dir.listFiles()?.filter { it.isDirectory }?.forEach { sub ->
            findSites(sub, depth + 1, found)
        }
    }

    private fun securePpp(site: File) {
        if (!File(site, "ppp").isDirectory) return
        for (dirName in listOf("ppp", "process")) {
            val all = File(site, dirName).listFiles() ?: continue
            for (f in all) {
                val n = f.name.lowercase(Locale.ROOT)
                if (!n.endsWith(".php") || (dirName == "process" && !n.matches(Regex(".*(secret|ppp|pactive).*")))) {
                    continue
                }
                val tab = when {
                    n.contains("active") -> "actifs"
                    n.contains("profile") -> "profils"
                    n.startsWith("add") -> "edit"
                    else -> "abonnes"
                }
                val stub = "<script>location.replace('/afro.php?v=${site.name}&t=$tab" +
                    "&s='+encodeURIComponent(new URLSearchParams(location.search).get('session')||''))</script>"
                f.writeText(stub, Charsets.UTF_8)
            }
        }
    }

    private fun injectScript(page: File, scriptName: String) {
        if (!page.isFile) return
        val content = runCatching {
            val baos = ByteArrayOutputStream()
            FileInputStream(page).use { it.copyTo(baos) }
            baos.toString("ISO-8859-1")
        }.getOrNull() ?: return
        if (content.contains(scriptName)) return
        FileOutputStream(page, true).use { out ->
            out.write("\n<script src=\"/$scriptName\"></script>\n".toByteArray(Charsets.UTF_8))
        }
    }
}
