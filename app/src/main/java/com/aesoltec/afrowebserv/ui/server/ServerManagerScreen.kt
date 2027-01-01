package com.aesoltec.afrowebserv.ui.server

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderZip
import androidx.compose.material.icons.filled.OpenInBrowser
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aesoltec.afrowebserv.data.server.LocalMikhmonServer
import com.aesoltec.afrowebserv.data.server.LocalServerService
import com.aesoltec.afrowebserv.data.server.ServerEngineMode
import com.aesoltec.afrowebserv.ui.tools.DeploymentProvisioningSection
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGoldSecondary
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import java.io.File

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ServerManagerScreen(
    onNavigateBack: () -> Unit,
    onOpenUrl: (String) -> Unit,
    onImportZip: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val status by LocalMikhmonServer.status.collectAsStateWithLifecycle()

    val htdocsRoot = remember { File(context.filesDir, "htdocs").apply { mkdirs() } }
    var currentDir by remember { mutableStateOf(htdocsRoot) }
    var fileRefreshTick by remember { mutableIntStateOf(0) }
    var portInput by remember(status.port) { mutableStateOf(status.port.toString()) }

    var editingFile by remember { mutableStateOf<File?>(null) }
    var editingContent by remember { mutableStateOf("") }
    var showNewFileDialog by remember { mutableStateOf(false) }

    val files = remember(currentDir, fileRefreshTick, status.installedApps) {
        currentDir.listFiles()
            ?.filter { !it.name.startsWith(".") }
            ?.sortedWith(compareBy<File> { !it.isDirectory }.thenBy { it.name.lowercase() })
            ?: emptyList()
    }

    val relativePath = remember(currentDir) {
        if (currentDir.canonicalPath == htdocsRoot.canonicalPath) {
            "/"
        } else {
            "/" + currentDir.canonicalPath.removePrefix(htdocsRoot.canonicalPath).trimStart(File.separatorChar).replace(File.separatorChar, '/')
        }
    }

    val navigateUpOrBack: () -> Unit = {
        if (currentDir.canonicalPath != htdocsRoot.canonicalPath) {
            currentDir = currentDir.parentFile ?: htdocsRoot
        } else {
            onNavigateBack()
        }
    }

    BackHandler(onBack = navigateUpOrBack)

    Scaffold(
        modifier = modifier.fillMaxSize().testTag("server_manager_screen"),
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Serveur Web (AWebServer)", fontWeight = FontWeight.Bold, fontSize = 18.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = "${status.baseUrl} · ${if (status.isRunning) "Actif" else "Arrêté"}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = navigateUpOrBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(
                        onClick = { onOpenUrl(status.baseUrl) },
                        enabled = status.isRunning
                    ) {
                        Icon(Icons.Default.OpenInBrowser, contentDescription = "Ouvrir 127.0.0.1", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White
                ),
                modifier = Modifier.statusBarsPadding()
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            // 1. Service & Port Configuration Card
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(
                                modifier = Modifier
                                    .size(42.dp)
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (status.isRunning) AfroSuccessContainer else AfroErrorContainer),
                                contentAlignment = Alignment.Center
                            ) {
                                Icon(
                                    Icons.Default.Dns,
                                    contentDescription = null,
                                    tint = if (status.isRunning) AfroSuccess else AfroError
                                )
                            }
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    text = if (status.isRunning) "Serveur Web En Ligne" else "Serveur Web Arrêté",
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 16.sp,
                                    color = AfroTextInk
                                )
                                Text(
                                    text = if (status.engineMode == ServerEngineMode.NATIVE_PHP) {
                                        "Moteur : PHP 7.4 Natif (libphp.so)"
                                    } else {
                                        "Moteur : HTTP + Mikhmon intégré (${status.requestsServed} req.)"
                                    },
                                    fontSize = 12.sp,
                                    color = AfroTextMuted
                                )
                            }
                        }

                        // Local & LAN URLs
                        Surface(
                            color = AfroBackground,
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Column(modifier = Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "Local : ${status.baseUrl}/",
                                        fontFamily = JetBrainsMonoFontFamily,
                                        fontSize = 13.sp,
                                        color = AfroGreenPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    IconButton(onClick = {
                                        clipboard.setText(AnnotatedString("${status.baseUrl}/"))
                                        Toast.makeText(context, "Copié : ${status.baseUrl}/", Toast.LENGTH_SHORT).show()
                                    }) {
                                        Icon(Icons.Default.ContentCopy, contentDescription = "Copier URL locale", tint = AfroTextMuted)
                                    }
                                }
                                status.lanUrl?.let { lan ->
                                    val lanWithToken = if (status.lanToken.isNotBlank()) "$lan/?token=${status.lanToken}" else "$lan/"
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            text = "Wi-Fi LAN : $lan/",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 13.sp,
                                            color = AfroTextInk,
                                            modifier = Modifier.weight(1f)
                                        )
                                        IconButton(onClick = {
                                            clipboard.setText(AnnotatedString(lanWithToken))
                                            Toast.makeText(context, "Copié avec jeton : $lanWithToken", Toast.LENGTH_SHORT).show()
                                        }) {
                                            Icon(Icons.Default.ContentCopy, contentDescription = "Copier URL LAN", tint = AfroTextMuted)
                                        }
                                    }
                                    if (status.lanToken.isNotBlank()) {
                                        Text(
                                            text = "Jeton d'accès LAN : ${status.lanToken}",
                                            fontFamily = JetBrainsMonoFontFamily,
                                            fontSize = 11.sp,
                                            color = AfroGreenPrimary
                                        )
                                    }
                                }
                            }
                        }

                        // Port + LAN Switch
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            OutlinedTextField(
                                value = portInput,
                                onValueChange = { if (it.length <= 5) portInput = it.filter { c -> c.isDigit() } },
                                label = { Text("Port HTTP", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                singleLine = true,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            )
                            Button(
                                onClick = {
                                    val p = (portInput.toIntOrNull() ?: 8080).coerceIn(1024, 65535)
                                    LocalMikhmonServer.restart(context, preferredPort = p)
                                    try { LocalServerService.startService(context) } catch (_: Exception) { }
                                },
                                modifier = Modifier.heightIn(min = 52.dp)
                            ) {
                                Text("Appliquer")
                            }
                        }

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Partager sur le réseau Wi-Fi (0.0.0.0)", fontWeight = FontWeight.Medium, fontSize = 14.sp)
                                Text("Permet aux autres appareils du réseau d'ouvrir Mikhmon", fontSize = 11.sp, color = AfroTextMuted)
                            }
                            Switch(
                                checked = status.exposeOnLan,
                                onCheckedChange = { expose ->
                                    LocalMikhmonServer.restart(context, exposeOnLan = expose)
                                    try { LocalServerService.startService(context) } catch (_: Exception) { }
                                }
                            )
                        }

                        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Button(
                                onClick = {
                                    if (status.isRunning) {
                                        LocalServerService.stopService(context)
                                        LocalMikhmonServer.stop()
                                    } else {
                                        LocalMikhmonServer.start(context)
                                        try { LocalServerService.startService(context) } catch (_: Exception) { }
                                    }
                                },
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (status.isRunning) AfroError else AfroGreenPrimary
                                ),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(
                                    if (status.isRunning) Icons.Default.Stop else Icons.Default.PlayArrow,
                                    contentDescription = null
                                )
                                Spacer(modifier = Modifier.width(6.dp))
                                Text(if (status.isRunning) "Arrêter" else "Démarrer")
                            }
                            OutlinedButton(
                                onClick = { onOpenUrl(status.baseUrl) },
                                enabled = status.isRunning,
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f).heightIn(min = 48.dp)
                            ) {
                                Icon(Icons.Default.OpenInBrowser, contentDescription = null)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Navigateur")
                            }
                        }
                    }
                }
            }

            // 2. Déploiement & Provisionnement (Pack .json/.zip & Serveur Linux distant)
            item {
                DeploymentProvisioningSection()
            }

            // 3. Document Root (htdocs) Explorer
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(modifier = Modifier.weight(1f)) {
                                Text("Document Root (htdocs)", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                                Text(
                                    text = "Chemin : htdocs$relativePath",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 11.sp,
                                    color = AfroTextMuted
                                )
                            }
                            IconButton(onClick = { showNewFileDialog = true }) {
                                Icon(Icons.Default.Add, contentDescription = "Nouveau fichier", tint = AfroGreenPrimary)
                            }
                            IconButton(onClick = onImportZip) {
                                Icon(Icons.Default.FolderZip, contentDescription = "Importer ZIP", tint = AfroGoldSecondary)
                            }
                        }

                        if (currentDir.canonicalPath != htdocsRoot.canonicalPath) {
                            OutlinedButton(
                                onClick = { currentDir = currentDir.parentFile ?: htdocsRoot },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("↑ Dossier parent")
                            }
                        }

                        if (files.isEmpty()) {
                            Text(
                                text = "Aucun fichier dans htdocs$relativePath. Importez un ZIP Mikhmon ou créez une page HTML avec +.",
                                fontSize = 13.sp,
                                color = AfroTextMuted
                            )
                        } else {
                            files.forEach { file ->
                                val itemRel = file.canonicalPath
                                    .removePrefix(htdocsRoot.canonicalPath)
                                    .trimStart(File.separatorChar)
                                    .replace(File.separatorChar, '/')
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(10.dp))
                                        .background(AfroBackground)
                                        .clickable {
                                            if (file.isDirectory) {
                                                currentDir = file
                                            } else {
                                                editingFile = file
                                                editingContent = try {
                                                    file.readText(Charsets.UTF_8)
                                                } catch (_: Exception) {
                                                    ""
                                                }
                                            }
                                        }
                                        .padding(horizontal = 10.dp, vertical = 8.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(
                                        imageVector = if (file.isDirectory) Icons.Default.Folder else Icons.Default.Description,
                                        contentDescription = null,
                                        tint = if (file.isDirectory) AfroGoldSecondary else AfroGreenPrimary,
                                        modifier = Modifier.size(22.dp)
                                    )
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = file.name,
                                            fontWeight = FontWeight.SemiBold,
                                            fontSize = 14.sp,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                        Text(
                                            text = if (file.isDirectory) "Dossier web" else "${file.length()} octets",
                                            fontSize = 11.sp,
                                            color = AfroTextMuted
                                        )
                                    }
                                    IconButton(onClick = { onOpenUrl("${status.baseUrl}/$itemRel") }) {
                                        Icon(Icons.Default.OpenInBrowser, contentDescription = "Ouvrir", tint = AfroGreenPrimary)
                                    }
                                    if (!file.isDirectory) {
                                        IconButton(onClick = {
                                            editingFile = file
                                            editingContent = try { file.readText(Charsets.UTF_8) } catch (_: Exception) { "" }
                                        }) {
                                            Icon(Icons.Default.Edit, contentDescription = "Éditer", tint = AfroTextMuted)
                                        }
                                    }
                                    IconButton(onClick = {
                                        file.deleteRecursively()
                                        fileRefreshTick++
                                        LocalMikhmonServer.refreshInstalledApps(context)
                                    }) {
                                        Icon(Icons.Default.Delete, contentDescription = "Supprimer", tint = AfroError)
                                    }
                                }
                            }
                        }
                    }
                }
            }

            // 3. Live HTTP Access Logs
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color.White),
                    border = BorderStroke(1.dp, AfroOutline)
                ) {
                    Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text("Journaux HTTP (${status.logs.size})", fontWeight = FontWeight.Bold, fontSize = 16.sp)
                            TextButton(onClick = { LocalMikhmonServer.clearLogs() }) {
                                Text("Effacer")
                            }
                        }
                        if (status.logs.isEmpty()) {
                            Text("Aucune requête enregistrée pour le moment.", fontSize = 13.sp, color = AfroTextMuted)
                        }
                    }
                }
            }

            items(status.logs.take(30)) { log ->
                Surface(
                    color = Color.White,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(1.dp, AfroOutline)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Box(
                            modifier = Modifier
                                .size(8.dp)
                                .clip(CircleShape)
                                .background(if (log.statusCode < 400) AfroSuccess else AfroError)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = "${log.timestamp} · ${log.method} ${log.path}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = AfroTextInk,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f)
                        )
                        Text(
                            text = "${log.statusCode}",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.Bold,
                            color = if (log.statusCode < 400) AfroGreenPrimary else AfroError
                        )
                    }
                }
            }
        }
    }

    // File Editor Dialog
    editingFile?.let { target ->
        AlertDialog(
            onDismissRequest = { editingFile = null },
            title = { Text("Éditer ${target.name}") },
            text = {
                OutlinedTextField(
                    value = editingContent,
                    onValueChange = { editingContent = it },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().height(260.dp),
                    textStyle = androidx.compose.ui.text.TextStyle(
                        fontFamily = JetBrainsMonoFontFamily,
                        fontSize = 12.sp
                    )
                )
            },
            confirmButton = {
                Button(onClick = {
                    try {
                        target.writeText(editingContent, Charsets.UTF_8)
                        fileRefreshTick++
                        Toast.makeText(context, "${target.name} enregistré", Toast.LENGTH_SHORT).show()
                    } catch (e: Exception) {
                        Toast.makeText(context, "Erreur : ${e.message}", Toast.LENGTH_SHORT).show()
                    }
                    editingFile = null
                }) {
                    Text("Enregistrer")
                }
            },
            dismissButton = {
                TextButton(onClick = { editingFile = null }) { Text("Annuler") }
            }
        )
    }

    // New File Dialog
    if (showNewFileDialog) {
        var fileName by remember { mutableStateOf("index.html") }
        AlertDialog(
            onDismissRequest = { showNewFileDialog = false },
            title = { Text("Créer un fichier dans htdocs") },
            text = {
                OutlinedTextField(
                    value = fileName,
                    onValueChange = { fileName = it },
                    label = { Text("Nom (ex: index.html, style.css)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth()
                )
            },
            confirmButton = {
                Button(onClick = {
                    val clean = fileName.trim().replace("..", "").replace("/", "")
                    if (clean.isNotEmpty()) {
                        val dest = File(currentDir, clean)
                        if (!dest.exists()) {
                            val template = if (clean.endsWith(".html", true)) {
                                "<!doctype html>\n<html lang='fr'>\n<head><meta charset='utf-8'><title>$clean</title></head>\n<body><h1>AfroWebServ OK</h1></body>\n</html>"
                            } else ""
                            dest.writeText(template, Charsets.UTF_8)
                            fileRefreshTick++
                        }
                        showNewFileDialog = false
                        editingFile = dest
                        editingContent = dest.readText(Charsets.UTF_8)
                    }
                }) {
                    Text("Créer")
                }
            },
            dismissButton = {
                TextButton(onClick = { showNewFileDialog = false }) { Text("Annuler") }
            }
        )
    }
}
