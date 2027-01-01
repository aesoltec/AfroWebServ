package com.aesoltec.afrowebserv

import android.Manifest
import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.os.SystemClock
import android.provider.Settings
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aesoltec.afrowebserv.data.routeros.RouterTlsConfig
import com.aesoltec.afrowebserv.data.security.AppLockManager
import com.aesoltec.afrowebserv.data.server.LocalMikhmonServer
import com.aesoltec.afrowebserv.data.server.LocalServerService
import com.aesoltec.afrowebserv.data.server.PhpHtdocsInstaller
import com.aesoltec.afrowebserv.data.vault.VaultCrypto
import com.aesoltec.afrowebserv.ui.navigation.AfroNavShell
import com.aesoltec.afrowebserv.ui.navigation.AppDocumentActions
import com.aesoltec.afrowebserv.ui.security.AppLockOverlay
import com.aesoltec.afrowebserv.ui.theme.AfroWebServTheme
import com.aesoltec.afrowebserv.ui.theme.ThemeController
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.InputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

class MainActivity : ComponentActivity() {

    private var pendingExportData: String? = null
    private var pendingExportZip: ByteArray? = null
    private var pendingVaultPassword = ""
    private var pendingVaultExportJson: (() -> String)? = null
    private var pendingVaultImportJson: ((String) -> Int)? = null
    private var pendingZipImport: ((InputStream) -> Int)? = null
    private var pendingMarkdownImportCallback: ((InputStream) -> Unit)? = null

    private fun writePendingText(dest: Uri, data: String?, successMsg: String) {
        data?.let { text ->
            try {
                contentResolver.openOutputStream(dest)?.use { out ->
                    out.write(text.toByteArray(Charsets.UTF_8))
                }
                Toast.makeText(this, successMsg, Toast.LENGTH_SHORT).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Erreur d'export : ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val createExportDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/plain")
    ) { uri: Uri? ->
        uri?.let { writePendingText(it, pendingExportData, "Fichier exporté avec succès") }
        pendingExportData = null
    }

    private val createJsonDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        uri?.let { writePendingText(it, pendingExportData, "Rapport JSON enregistré avec succès") }
        pendingExportData = null
    }

    private val createCsvDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        uri?.let { writePendingText(it, pendingExportData, "Rapport CSV enregistré avec succès") }
        pendingExportData = null
    }

    private val createZipDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri: Uri? ->
        uri?.let { dest ->
            pendingExportZip?.let { zipBytes ->
                try {
                    contentResolver.openOutputStream(dest)?.use { out ->
                        out.write(zipBytes)
                    }
                    Toast.makeText(this, "Archive enregistrée avec succès", Toast.LENGTH_SHORT).show()
                } catch (e: Exception) {
                    Toast.makeText(this, "Erreur d'export : ${e.message}", Toast.LENGTH_LONG).show()
                }
            }
        }
        pendingExportZip = null
    }

    private val createVaultDocLauncher = registerForActivityResult(
        ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri: Uri? ->
        val jsonProvider = pendingVaultExportJson
        val password = pendingVaultPassword
        pendingVaultExportJson = null
        pendingVaultPassword = ""
        uri?.let { dest ->
            try {
                val htdocsRoot = File(filesDir, "htdocs")
                val phpSites = PhpHtdocsInstaller.listSites(htdocsRoot)
                val sitesJson = (jsonProvider?.invoke() ?: "[]").toByteArray(Charsets.UTF_8)
                val plainBytes = if (phpSites.isNotEmpty()) {
                    ByteArrayOutputStream().use { baos ->
                        ZipOutputStream(baos).use { zip ->
                            for (siteDir in phpSites) {
                                val cfg = File(siteDir, "include/config.php")
                                if (cfg.isFile) {
                                    zip.putNextEntry(ZipEntry("${siteDir.name}/include/config.php"))
                                    cfg.inputStream().use { it.copyTo(zip) }
                                    zip.closeEntry()
                                }
                            }
                            zip.putNextEntry(ZipEntry("afrowebserv-sites.json"))
                            zip.write(sitesJson)
                            zip.closeEntry()
                        }
                        baos.toByteArray()
                    }
                } else {
                    sitesJson
                }
                val sealed = VaultCrypto.seal(plainBytes, password)
                contentResolver.openOutputStream(dest)?.use { out ->
                    out.write(sealed)
                }
                Toast.makeText(this, "Sauvegarde chiffrée enregistrée (.aws)", Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Échec de sauvegarde : ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val openVaultDocLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val jsonImporter = pendingVaultImportJson
        val password = pendingVaultPassword
        pendingVaultImportJson = null
        pendingVaultPassword = ""
        uri?.let { source ->
            try {
                val bytes = contentResolver.openInputStream(source)?.use { it.readBytes() }
                if (bytes != null) {
                    val plain = if (VaultCrypto.isEncrypted(bytes)) {
                        VaultCrypto.open(bytes, password)
                    } else {
                        bytes
                    }
                    val isZip = plain.size >= 2 && plain[0] == 'P'.code.toByte() && plain[1] == 'K'.code.toByte()
                    val count = if (isZip) {
                        val htdocsRoot = File(filesDir, "htdocs").apply { mkdirs() }
                        val workDir = File(filesDir, "travail")
                        val restoredPhp = PhpHtdocsInstaller.restoreConfigs(
                            ByteArrayInputStream(plain),
                            htdocsRoot,
                            workDir
                        )
                        runCatching {
                            ZipInputStream(ByteArrayInputStream(plain)).use { zis ->
                                var entry = zis.nextEntry
                                while (entry != null) {
                                    if (entry.name == "afrowebserv-sites.json") {
                                        val jsonStr = zis.bufferedReader(Charsets.UTF_8).readText()
                                        jsonImporter?.invoke(jsonStr)
                                        break
                                    }
                                    entry = zis.nextEntry
                                }
                            }
                        }
                        LocalMikhmonServer.refreshInstalledApps(applicationContext)
                        restoredPhp
                    } else {
                        val jsonStr = String(plain, Charsets.UTF_8)
                        jsonImporter?.invoke(jsonStr) ?: 0
                    }
                    Toast.makeText(this, "$count configuration(s) restaurée(s) avec succès", Toast.LENGTH_LONG).show()
                }
            } catch (_: Exception) {
                Toast.makeText(this, "Mot de passe incorrect ou fichier invalide", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val openZipDocLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val zipImporter = pendingZipImport
        pendingZipImport = null
        uri?.let { source ->
            try {
                val count = contentResolver.openInputStream(source)?.use { stream ->
                    zipImporter?.invoke(stream) ?: 0
                } ?: 0
                val msg = if (count > 0) {
                    "$count profil(s) Mikhmon importé(s) depuis l'archive."
                } else {
                    "Aucune configuration Mikhmon (config.php) détectée dans cette archive."
                }
                Toast.makeText(this, msg, Toast.LENGTH_LONG).show()
            } catch (e: Exception) {
                Toast.makeText(this, "Erreur de lecture ZIP : ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val openMarkdownDocLauncher = registerForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        val callback = pendingMarkdownImportCallback
        pendingMarkdownImportCallback = null
        uri?.let { source ->
            try {
                contentResolver.openInputStream(source)?.use { stream ->
                    callback?.invoke(stream)
                }
            } catch (e: Exception) {
                Toast.makeText(this, "Erreur de lecture Markdown : ${e.message}", Toast.LENGTH_LONG).show()
            }
        }
    }

    private val notifPermissionLauncher = registerForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { }

    private val documentActions by lazy {
        AppDocumentActions(
            onExportText = { content, filename ->
                pendingExportData = content
                createExportDocLauncher.launch(filename)
            },
            onExportCsv = { csv, filename ->
                pendingExportData = csv
                createCsvDocLauncher.launch(filename)
            },
            onExportJson = { json, filename ->
                pendingExportData = json
                createJsonDocLauncher.launch(filename)
            },
            onExportZip = { zipBytes, filename ->
                pendingExportZip = zipBytes
                createZipDocLauncher.launch(filename)
            },
            onImportZip = { onStream ->
                pendingZipImport = onStream
                openZipDocLauncher.launch(arrayOf("application/zip", "application/octet-stream", "*/*"))
            },
            onBackupVault = { password, filename, exportSitesJson ->
                pendingVaultPassword = password
                pendingVaultExportJson = exportSitesJson
                createVaultDocLauncher.launch(filename)
            },
            onRestoreVault = { password, importSitesJson ->
                pendingVaultPassword = password
                pendingVaultImportJson = importSitesJson
                openVaultDocLauncher.launch(arrayOf("*/*"))
            },
            onImportMarkdown = { onLoaded ->
                pendingMarkdownImportCallback = onLoaded
                openMarkdownDocLauncher.launch(arrayOf("text/markdown", "text/plain", "*/*"))
            },
            onRequestBatteryExemption = { requestBatteryOptimizationExemption() },
            onShowToast = { msg -> Toast.makeText(this, msg, Toast.LENGTH_SHORT).show() }
        )
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        RouterTlsConfig.init(applicationContext)
        ThemeController.init(applicationContext)
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU &&
            ContextCompat.checkSelfPermission(this, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) {
            notifPermissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
        }
        enableEdgeToEdge()
        setContent {
            val themeMode by ThemeController.modeFlow.collectAsStateWithLifecycle()
            AfroWebServTheme(themeMode = themeMode) {
                var unlocked by remember { mutableStateOf(!AppLockManager.isLockEnabled(this)) }
                var backgroundedAtMs by remember { mutableLongStateOf(0L) }
                val lifecycleOwner = LocalLifecycleOwner.current

                DisposableEffect(lifecycleOwner) {
                    val observer = LifecycleEventObserver { _, event ->
                        when (event) {
                            Lifecycle.Event.ON_STOP -> {
                                if (!isChangingConfigurations) {
                                    backgroundedAtMs = SystemClock.elapsedRealtime()
                                }
                            }
                            Lifecycle.Event.ON_START -> {
                                if (AppLockManager.isLockEnabled(this@MainActivity) &&
                                    backgroundedAtMs > 0L &&
                                    SystemClock.elapsedRealtime() - backgroundedAtMs > 8_000L
                                ) {
                                    unlocked = false
                                }
                                backgroundedAtMs = 0L
                            }
                            else -> Unit
                        }
                    }
                    lifecycleOwner.lifecycle.addObserver(observer)
                    onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
                }

                LaunchedEffect(unlocked) {
                    if (unlocked) {
                        LocalMikhmonServer.start(applicationContext)
                        LocalServerService.startService(applicationContext)
                    }
                }

                if (unlocked) {
                    AfroNavShell(actions = documentActions)
                } else {
                    AppLockOverlay(onUnlocked = { unlocked = true })
                }
            }
        }
    }

    private fun requestBatteryOptimizationExemption() {
        val pm = getSystemService(Context.POWER_SERVICE) as PowerManager
        try {
            if (pm.isIgnoringBatteryOptimizations(packageName)) {
                Toast.makeText(
                    this,
                    "Déjà autorisé. Sur Xiaomi, Tecno ou Infinix, activez aussi le démarrage automatique.",
                    Toast.LENGTH_LONG
                ).show()
                startActivity(
                    Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS).apply {
                        data = Uri.parse("package:$packageName")
                    }
                )
            } else {
                Toast.makeText(
                    this,
                    "Sélectionnez AfroWebServ puis « Non restreint » pour éviter l'arrêt en arrière-plan.",
                    Toast.LENGTH_LONG
                ).show()
                startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
            }
        } catch (_: ActivityNotFoundException) {
            Toast.makeText(this, "Paramètres d'alimentation indisponibles sur cet appareil.", Toast.LENGTH_SHORT).show()
        }
    }
}
