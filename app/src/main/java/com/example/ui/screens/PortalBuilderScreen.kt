package com.example.ui.screens

import android.annotation.SuppressLint
import android.webkit.WebView
import android.webkit.WebViewClient
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.automirrored.rounded.ArrowForward
import androidx.compose.material.icons.rounded.Archive
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.ConfirmationNumber
import androidx.compose.material.icons.rounded.Delete
import androidx.compose.material.icons.rounded.Download
import androidx.compose.material.icons.rounded.Language
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.Print
import androidx.compose.material.icons.rounded.Refresh
import androidx.compose.material.icons.rounded.Save
import androidx.compose.material.icons.rounded.Sync
import androidx.compose.material.icons.rounded.Upload
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import com.example.MainViewModel
import com.example.data.HotspotPackage
import com.example.data.PortalConfig
import com.example.portal.HotspotPortalGenerator
import com.example.portal.PortalTemplateOption
import com.example.portal.VoucherEntry
import com.example.ui.components.AfroTopBar
import com.example.ui.components.ScriptViewerDialog
import com.example.ui.components.StatusPill
import com.example.ui.theme.Emerald100
import com.example.ui.theme.Emerald700
import com.example.ui.theme.Gold100
import com.example.ui.theme.Gold700
import com.example.ui.theme.JetBrainsMono
import com.example.ui.theme.RoseStatus

@SuppressLint("SetJavaScriptEnabled")
@Composable
fun PortalBuilderScreen(
    viewModel: MainViewModel,
    initialConfig: PortalConfig,
    serverUrl: String,
    onBack: () -> Unit,
    onPreviewInBrowser: (String) -> Unit,
    routerProfiles: List<String> = emptyList(),
    defaultRouterHost: String = "192.168.88.1",
    defaultRouterApiPort: Int = 8728,
    defaultRouterUser: String = "admin",
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    var cfg by remember(initialConfig) { mutableStateOf(initialConfig) }
    var step by remember { mutableIntStateOf(0) }
    var previewPage by remember { mutableStateOf("login") }

    val realBaseAssets = remember(context) {
        HotspotPortalGenerator.loadRealPortalAssets(context.assets)
    }

    // Router FTP upload dialog state
    var showUploadDialog by remember { mutableStateOf(false) }
    var uploadHost by remember(defaultRouterHost) { mutableStateOf(defaultRouterHost) }
    var uploadApiPort by remember(defaultRouterApiPort) { mutableStateOf(defaultRouterApiPort.toString()) }
    var uploadUser by remember(defaultRouterUser) { mutableStateOf(defaultRouterUser) }
    var uploadPassword by remember { mutableStateOf("") }
    var isUploading by remember { mutableStateOf(false) }
    var uploadResultText by remember { mutableStateOf<String?>(null) }
    var uploadIsError by remember { mutableStateOf(false) }

    // Voucher generator state
    var batchPrefix by remember { mutableStateOf("AES") }
    var codeLength by remember { mutableStateOf("6") }
    var batchCount by remember { mutableStateOf("50") }
    var batchPerPage by remember { mutableStateOf("50") }
    var batchProfile by remember { mutableStateOf(routerProfiles.firstOrNull() ?: "default") }
    var batchLimit by remember { mutableStateOf("1d") }
    var batchPlan by remember { mutableStateOf(cfg.packages.firstOrNull()?.label ?: "Pass 24h") }
    var batchPrice by remember { mutableStateOf(cfg.packages.firstOrNull()?.price ?: "300 FCFA") }
    var samePassword by remember { mutableStateOf(true) }
    var generatedVouchers by remember { mutableStateOf<List<VoucherEntry>>(emptyList()) }
    var scriptDialogText by remember { mutableStateOf<String?>(null) }

    val zipLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/zip")
    ) { uri ->
        if (uri != null) {
            val routerIp = uploadHost.ifBlank { "10.10.10.1" }
            val bytes = HotspotPortalGenerator.buildZipBytes(cfg, context.assets, routerIp)
            viewModel.writeUriBytes(context, uri, bytes) { ok ->
                val msg = if (ok && realBaseAssets.isNotEmpty()) {
                    "pages-hotspot.zip exporté (${realBaseAssets.size + 1} fichiers, sous-dossiers & binaires préservés)"
                } else if (ok) {
                    "pages-hotspot.zip exporté"
                } else {
                    "Échec de l’export ZIP"
                }
                viewModel.notify(msg)
            }
        }
    }

    val csvLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("text/csv")
    ) { uri ->
        if (uri != null && generatedVouchers.isNotEmpty()) {
            val bytes = HotspotPortalGenerator.vouchersToCsv(generatedVouchers).toByteArray(Charsets.UTF_8)
            viewModel.writeUriBytes(context, uri, bytes) { ok ->
                viewModel.notify(if (ok) "CSV exporté (${generatedVouchers.size} vouchers)" else "Échec de l’export CSV")
            }
        }
    }

    val stepLabels = listOf("1. Modèle", "2. Marque", "3. Forfaits", "4. Aperçu & Vouchers")
    val colorPresets = listOf(
        "#0A6844" to "#D49B1A",
        "#1CE097" to "#F4B942",
        "#0D7A8A" to "#0A6844",
        "#1D5B9B" to "#F4B942",
        "#C45B1A" to "#0A6844",
    )

    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AfroTopBar(
            title = "Assistant Portail Captif",
            subtitle = "Modèles HTML, aperçu live & vouchers",
            onBack = onBack,
            actions = {
                IconButton(
                    onClick = { viewModel.savePortalConfig(cfg) },
                    modifier = Modifier.testTag("portal_topbar_save"),
                ) {
                    Icon(Icons.Rounded.Save, contentDescription = "Enregistrer")
                }
            },
        )

        // Horizontal Wizard Stepper
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surface)
                .horizontalScroll(rememberScrollState())
                .padding(horizontal = 12.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            stepLabels.forEachIndexed { idx, label ->
                FilterChip(
                    selected = step == idx,
                    onClick = { step = idx },
                    label = { Text(label) },
                    modifier = Modifier.testTag("portal_step_$idx"),
                )
            }
        }

        LazyColumn(
            modifier = Modifier.weight(1f),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            when (step) {
                // Step 1: Template Selection
                0 -> {
                    item {
                        Text(
                            "Choisissez un modèle HTML pour votre page d’accueil Wi-Fi :",
                            style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                        )
                    }
                    HotspotPortalGenerator.templates.forEach { tpl ->
                        item(key = tpl.id) {
                            TemplateSelectorCard(
                                template = tpl,
                                selected = cfg.templateId == tpl.id,
                                onSelect = {
                                    cfg = cfg.copy(
                                        templateId = tpl.id,
                                        primaryColorHex = tpl.defaultPrimaryHex,
                                        accentColorHex = tpl.defaultAccentHex,
                                    )
                                },
                            )
                        }
                    }
                    item {
                        Surface(
                            shape = RoundedCornerShape(14.dp),
                            color = Emerald100.copy(alpha = 0.55f),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Row(
                                modifier = Modifier.padding(12.dp),
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Icon(Icons.Rounded.Palette, null, tint = Emerald700)
                                Text(
                                    if (realBaseAssets.isNotEmpty()) {
                                        "Portail réel intégré (${realBaseAssets.size} fichiers assets/portail-hotspot) : login, status, logout, error, alogin, CHAP (md5.js), voucher/compte/QR, css/, img/, favicon.ico et xml/."
                                    } else {
                                        "Les modèles incluent login.html, status.html, logout.html et style.css prêts à déposer dans le dossier /hotspot MikroTik."
                                    },
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurface,
                                )
                            }
                        }
                    }
                }

                // Step 2: Branding & Login Modes
                1 -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Text(
                                    "Identité du portail captif",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                OutlinedTextField(
                                    cfg.hotspotName,
                                    { cfg = cfg.copy(hotspotName = it) },
                                    label = { Text("Nom du Hotspot") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth().testTag("portal_name_input"),
                                )
                                OutlinedTextField(
                                    cfg.slogan,
                                    { cfg = cfg.copy(slogan = it) },
                                    label = { Text("Slogan") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        cfg.ownerName,
                                        { cfg = cfg.copy(ownerName = it) },
                                        label = { Text("Propriétaire") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedTextField(
                                        cfg.phone,
                                        { cfg = cfg.copy(phone = it) },
                                        label = { Text("Téléphone") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                OutlinedTextField(
                                    cfg.dnsName,
                                    { cfg = cfg.copy(dnsName = it) },
                                    label = { Text("DNS Hotspot (ex: wifi.zone)") },
                                    singleLine = true,
                                    modifier = Modifier.fillMaxWidth(),
                                )

                                Text("Palette de couleurs rapide :", style = MaterialTheme.typography.labelLarge)
                                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    colorPresets.forEach { (prim, acc) ->
                                        val isCurrent = cfg.primaryColorHex.equals(prim, true)
                                        Box(
                                            modifier = Modifier
                                                .size(48.dp)
                                                .clip(CircleShape)
                                                .border(
                                                    width = if (isCurrent) 3.dp else 1.dp,
                                                    color = if (isCurrent) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outlineVariant,
                                                    shape = CircleShape,
                                                )
                                                .background(parseHexColor(prim))
                                                .clickable { cfg = cfg.copy(primaryColorHex = prim, accentColorHex = acc) },
                                            contentAlignment = Alignment.BottomEnd,
                                        ) {
                                            Box(
                                                modifier = Modifier
                                                    .size(18.dp)
                                                    .clip(CircleShape)
                                                    .background(parseHexColor(acc)),
                                            )
                                        }
                                    }
                                }

                                Text("Modes de connexion affichés :", style = MaterialTheme.typography.labelLarge)
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(cfg.enableTicketMode, { cfg = cfg.copy(enableTicketMode = it) })
                                    Text("Ticket (priorité)", style = MaterialTheme.typography.bodySmall)
                                    Spacer(Modifier.width(8.dp))
                                    Checkbox(cfg.enableUserPassMode, { cfg = cfg.copy(enableUserPassMode = it) })
                                    Text("Identifiants", style = MaterialTheme.typography.bodySmall)
                                }
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Checkbox(cfg.enableQrMode, { cfg = cfg.copy(enableQrMode = it) })
                                    Text(
                                        "Aide connexion QR Code (http://${cfg.dnsName}/login?username=CODE&password=CODE)",
                                        style = MaterialTheme.typography.bodySmall,
                                    )
                                }
                            }
                        }
                    }
                }

                // Step 3: Packages & ZIP Export
                2 -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                Text(
                                    "Forfaits & tarifs affichés",
                                    style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    color = MaterialTheme.colorScheme.primary,
                                )
                                cfg.packages.forEachIndexed { idx, pkg ->
                                    Row(
                                        horizontalArrangement = Arrangement.spacedBy(6.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        OutlinedTextField(
                                            pkg.label,
                                            { v -> cfg = cfg.copy(packages = cfg.packages.toMutableList().also { it[idx] = pkg.copy(label = v) }) },
                                            label = { Text("Nom") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1.2f),
                                        )
                                        OutlinedTextField(
                                            pkg.duration,
                                            { v -> cfg = cfg.copy(packages = cfg.packages.toMutableList().also { it[idx] = pkg.copy(duration = v) }) },
                                            label = { Text("Durée") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        OutlinedTextField(
                                            pkg.price,
                                            { v -> cfg = cfg.copy(packages = cfg.packages.toMutableList().also { it[idx] = pkg.copy(price = v) }) },
                                            label = { Text("Tarif") },
                                            singleLine = true,
                                            modifier = Modifier.weight(1f),
                                        )
                                        IconButton(onClick = {
                                            if (cfg.packages.size > 1) cfg = cfg.copy(packages = cfg.packages.filterIndexed { i, _ -> i != idx })
                                        }) {
                                            Icon(Icons.Rounded.Delete, "Retirer forfait", tint = RoseStatus)
                                        }
                                    }
                                }
                                OutlinedButton(onClick = {
                                    cfg = cfg.copy(
                                        packages = cfg.packages + HotspotPackage(
                                            "p${System.currentTimeMillis()}",
                                            "Nouveau Pass",
                                            "6 Heures",
                                            "200 ${cfg.currency.ifBlank { "FCFA" }}",
                                        )
                                    )
                                }) {
                                    Text("+ Ajouter un forfait")
                                }
                                val realRouterProfiles = remember(routerProfiles) {
                                    routerProfiles.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
                                }
                                if (realRouterProfiles.isNotEmpty()) {
                                    OutlinedButton(
                                        onClick = {
                                            val merged = HotspotPortalGenerator.mergeRealProfiles(
                                                existing = cfg.packages,
                                                routerProfiles = realRouterProfiles,
                                                currency = cfg.currency.ifBlank { "FCFA" },
                                            )
                                            cfg = cfg.copy(packages = merged)
                                            viewModel.notify("${merged.size} profil(s) MikroTik synchronisé(s) — vérifiez les tarifs")
                                        },
                                        modifier = Modifier.fillMaxWidth().testTag("portal_sync_profiles_button"),
                                    ) {
                                        Icon(Icons.Rounded.Sync, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(6.dp))
                                        Text("Synchroniser profils MikroTik (${realRouterProfiles.size})")
                                    }
                                } else {
                                    Text(
                                        "Connectez un routeur dans AfroBox pour importer les profils Hotspot réels.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = { viewModel.savePortalConfig(cfg) },
                                        modifier = Modifier.weight(1f).testTag("portal_save_button"),
                                    ) {
                                        Icon(Icons.Rounded.Save, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Enregistrer")
                                    }
                                    OutlinedButton(
                                        onClick = { zipLauncher.launch("pages-hotspot.zip") },
                                        modifier = Modifier.weight(1f).testTag("portal_export_zip_button"),
                                    ) {
                                        Icon(Icons.Rounded.Archive, null, modifier = Modifier.size(18.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Export ZIP")
                                    }
                                }
                                OutlinedButton(
                                    onClick = {
                                        uploadResultText = null
                                        showUploadDialog = true
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("portal_upload_router_button"),
                                ) {
                                    Icon(Icons.Rounded.Upload, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Envoyer au routeur (FTP)")
                                }
                                uploadResultText?.let { msg ->
                                    Surface(
                                        shape = RoundedCornerShape(10.dp),
                                        color = if (uploadIsError) RoseStatus.copy(alpha = 0.12f) else Emerald100.copy(alpha = 0.6f),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Text(
                                            text = msg,
                                            color = if (uploadIsError) RoseStatus else Emerald700,
                                            style = MaterialTheme.typography.bodySmall,
                                            modifier = Modifier.padding(10.dp),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                // Step 4: Live Splash Preview & Voucher Generation Tool
                3 -> {
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        if (realBaseAssets.isNotEmpty()) {
                                            "Aperçu portail réel (CHAP)"
                                        } else {
                                            "Aperçu en direct (${HotspotPortalGenerator.templateFor(cfg.templateId).title})"
                                        },
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                    OutlinedButton(
                                        onClick = {
                                            viewModel.savePortalConfig(cfg)
                                            viewModel.activateSite("portail-hotspot")
                                            onPreviewInBrowser("$serverUrl/sites/portail-hotspot/$previewPage.html")
                                        },
                                        modifier = Modifier.testTag("portal_preview_button"),
                                    ) {
                                        Icon(Icons.Rounded.Language, null, modifier = Modifier.size(16.dp))
                                        Spacer(Modifier.width(4.dp))
                                        Text("Plein écran")
                                    }
                                }

                                Row(
                                    modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                                ) {
                                    listOf(
                                        "login" to "login.html",
                                        "status" to "status.html",
                                        "logout" to "logout.html",
                                        "error" to "error.html",
                                        "alogin" to "alogin.html",
                                    ).forEach { (key, label) ->
                                        FilterChip(
                                            selected = previewPage == key,
                                            onClick = { previewPage = key },
                                            label = { Text(label) },
                                            modifier = Modifier.testTag("portal_preview_tab_$key"),
                                        )
                                    }
                                }

                                val realPortalTree = remember(realBaseAssets, cfg, uploadHost) {
                                    if (realBaseAssets.isNotEmpty()) {
                                        HotspotPortalGenerator.buildRealPortalTree(
                                            baseFiles = realBaseAssets,
                                            cfg = cfg,
                                            routerIp = uploadHost.ifBlank { "10.10.10.1" },
                                        )
                                    } else {
                                        emptyMap()
                                    }
                                }
                                val previewHtml = remember(realPortalTree, cfg, previewPage) {
                                    if (realPortalTree.isNotEmpty()) {
                                        HotspotPortalGenerator.buildRealPortalPreviewHtml(realPortalTree, previewPage)
                                    } else {
                                        HotspotPortalGenerator.buildInlineHtml(cfg, previewPage)
                                    }
                                }
                                if (realPortalTree.isNotEmpty()) {
                                    Text(
                                        "Balises RouterOS \$(…) neutralisées uniquement dans cet aperçu ; conservées intactes dans le ZIP et l’envoi routeur.",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                                Surface(
                                    shape = RoundedCornerShape(14.dp),
                                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                                    modifier = Modifier.fillMaxWidth().height(390.dp),
                                ) {
                                    AndroidView(
                                        factory = { ctx ->
                                            WebView(ctx).apply {
                                                settings.javaScriptEnabled = true
                                                settings.domStorageEnabled = true
                                                settings.allowFileAccess = false
                                                webViewClient = WebViewClient()
                                                loadDataWithBaseURL("http://${cfg.dnsName}/", previewHtml, "text/html", "UTF-8", null)
                                            }
                                        },
                                        update = { wv ->
                                            wv.loadDataWithBaseURL("http://${cfg.dnsName}/", previewHtml, "text/html", "UTF-8", null)
                                        },
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                }
                            }
                        }
                    }

                    // Voucher Generation Tool
                    item {
                        Surface(
                            shape = RoundedCornerShape(16.dp),
                            color = MaterialTheme.colorScheme.surface,
                            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                                ) {
                                    Icon(Icons.Rounded.ConfirmationNumber, null, tint = MaterialTheme.colorScheme.primary)
                                    Text(
                                        "Générateur de Vouchers & Planches PDF",
                                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                        color = MaterialTheme.colorScheme.primary,
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        batchPrefix,
                                        { batchPrefix = it },
                                        label = { Text("Préfixe") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedTextField(
                                        codeLength,
                                        { codeLength = it.filter(Char::isDigit) },
                                        label = { Text("Longueur") },
                                        singleLine = true,
                                        modifier = Modifier.weight(0.9f),
                                    )
                                    OutlinedTextField(
                                        batchCount,
                                        { batchCount = it.filter(Char::isDigit) },
                                        label = { Text("Quantité") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        batchProfile,
                                        { batchProfile = it },
                                        label = { Text("Profil RouterOS") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1.2f),
                                    )
                                    OutlinedTextField(
                                        batchLimit,
                                        { batchLimit = it },
                                        label = { Text("Limite (ex: 1d)") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                    OutlinedTextField(
                                        batchPerPage,
                                        { batchPerPage = it.filter(Char::isDigit) },
                                        label = { Text("/ page") },
                                        singleLine = true,
                                        modifier = Modifier.weight(0.9f),
                                    )
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                    OutlinedTextField(
                                        batchPlan,
                                        { batchPlan = it },
                                        label = { Text("Forfait affiché") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1.2f),
                                    )
                                    OutlinedTextField(
                                        batchPrice,
                                        { batchPrice = it },
                                        label = { Text("Prix affiché") },
                                        singleLine = true,
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        Text("Code = Mot de passe", style = MaterialTheme.typography.labelLarge)
                                        Text(
                                            "Désactivez pour des mots de passe séparés",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        )
                                    }
                                    Switch(checked = samePassword, onCheckedChange = { samePassword = it })
                                }

                                Button(
                                    onClick = {
                                        val list = HotspotPortalGenerator.generateVouchers(
                                            prefix = batchPrefix.ifBlank { "AES" },
                                            codeLength = codeLength.toIntOrNull() ?: 6,
                                            count = batchCount.toIntOrNull() ?: 50,
                                            samePassword = samePassword,
                                            profile = batchProfile.ifBlank { "default" },
                                            planLabel = batchPlan,
                                            price = batchPrice,
                                            limitUptime = batchLimit,
                                        )
                                        generatedVouchers = list
                                        viewModel.notify("${list.size} vouchers uniques générés")
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("voucher_generate_button"),
                                ) {
                                    Icon(Icons.Rounded.Refresh, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Générer les vouchers")
                                }

                                if (generatedVouchers.isNotEmpty()) {
                                    Surface(
                                        color = MaterialTheme.colorScheme.surfaceVariant,
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier.fillMaxWidth(),
                                    ) {
                                        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                                            Row(
                                                modifier = Modifier.fillMaxWidth(),
                                                horizontalArrangement = Arrangement.SpaceBetween,
                                                verticalAlignment = Alignment.CenterVertically,
                                            ) {
                                                Text(
                                                    "Aperçu (${generatedVouchers.size} codes prêts)",
                                                    style = MaterialTheme.typography.labelLarge,
                                                )
                                                StatusPill(label = "Prêt", color = Emerald700, containerColor = Emerald100)
                                            }
                                            generatedVouchers.take(6).forEach { v ->
                                                Text(
                                                    if (v.password == v.code) {
                                                        "${v.code}  •  ${v.profile}  •  ${v.price}"
                                                    } else {
                                                        "${v.code} / ${v.password}  •  ${v.profile}"
                                                    },
                                                    fontFamily = JetBrainsMono,
                                                    style = MaterialTheme.typography.bodySmall,
                                                )
                                            }
                                            if (generatedVouchers.size > 6) {
                                                Text(
                                                    "… et ${generatedVouchers.size - 6} autre(s) code(s)",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                )
                                            }
                                        }
                                    }
                                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                        OutlinedButton(
                                            onClick = { csvLauncher.launch("vouchers-${batchPrefix.ifBlank { "AES" }}.csv") },
                                            modifier = Modifier.weight(1f).testTag("voucher_export_csv_button"),
                                        ) {
                                            Icon(Icons.Rounded.Download, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("CSV")
                                        }
                                        OutlinedButton(
                                            onClick = {
                                                scriptDialogText = HotspotPortalGenerator.vouchersToRouterOsScript(
                                                    generatedVouchers,
                                                    cfg.dnsName,
                                                    batchLimit,
                                                )
                                            },
                                            modifier = Modifier.weight(1f).testTag("voucher_script_rsc_button"),
                                        ) {
                                            Icon(Icons.Rounded.Code, null, modifier = Modifier.size(16.dp))
                                            Spacer(Modifier.width(4.dp))
                                            Text("Script .rsc")
                                        }
                                    }
                                }

                                Button(
                                    onClick = {
                                        val list = generatedVouchers.ifEmpty {
                                            HotspotPortalGenerator.generateVouchers(
                                                prefix = batchPrefix.ifBlank { "AES" },
                                                codeLength = codeLength.toIntOrNull() ?: 6,
                                                count = batchCount.toIntOrNull() ?: 50,
                                                samePassword = samePassword,
                                                profile = batchProfile.ifBlank { "default" },
                                                planLabel = batchPlan,
                                                price = batchPrice,
                                                limitUptime = batchLimit,
                                            ).also { generatedVouchers = it }
                                        }
                                        val html = HotspotPortalGenerator.buildBatchTicketsHtml(
                                            cfg = cfg,
                                            prefix = batchPrefix.ifBlank { "AES" },
                                            count = list.size,
                                            perPage = batchPerPage.toIntOrNull() ?: 50,
                                            planLabel = batchPlan,
                                            planPrice = batchPrice,
                                            vouchers = list,
                                        )
                                        viewModel.printHtml(context, "Tickets-${cfg.hotspotName}", html)
                                    },
                                    modifier = Modifier.fillMaxWidth().testTag("portal_print_batch_button"),
                                ) {
                                    Icon(Icons.Rounded.Print, null, modifier = Modifier.size(18.dp))
                                    Spacer(Modifier.width(6.dp))
                                    Text("Imprimer la planche / PDF")
                                }
                            }
                        }
                    }
                }
            }
        }

        // Bottom Wizard Navigation Bar
        Surface(
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 4.dp,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                OutlinedButton(
                    onClick = { step = (step - 1).coerceAtLeast(0) },
                    enabled = step > 0,
                ) {
                    Icon(Icons.AutoMirrored.Rounded.ArrowBack, null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(4.dp))
                    Text("Préc.")
                }
                Text(
                    "Étape ${step + 1}/4",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (step < 3) {
                    Button(
                        onClick = {
                            viewModel.savePortalConfig(cfg)
                            step++
                        },
                        modifier = Modifier.testTag("portal_next_step_button"),
                    ) {
                        Text("Suivant")
                        Spacer(Modifier.width(4.dp))
                        Icon(Icons.AutoMirrored.Rounded.ArrowForward, null, modifier = Modifier.size(18.dp))
                    }
                } else {
                    Button(
                        onClick = { zipLauncher.launch("pages-hotspot.zip") },
                        modifier = Modifier.testTag("portal_finish_zip_button"),
                    ) {
                        Icon(Icons.Rounded.Archive, null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("Exporter ZIP")
                    }
                }
            }
        }
    }

    scriptDialogText?.let { script ->
        ScriptViewerDialog(
            title = "Script RouterOS (${generatedVouchers.size} vouchers)",
            scriptText = script,
            warningNote = "Collez ce script dans WinBox / New Terminal ou importez-le pour créer automatiquement les comptes Hotspot.",
            onDismiss = { scriptDialogText = null },
            onCopied = { viewModel.notify(it) },
        )
    }

    if (showUploadDialog) {
        AlertDialog(
            onDismissRequest = { if (!isUploading) showUploadDialog = false },
            title = { Text("Envoyer le portail au MikroTik") },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = Gold100,
                    ) {
                        Row(
                            modifier = Modifier.padding(10.dp),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Icon(Icons.Rounded.Warning, null, tint = Gold700, modifier = Modifier.size(18.dp))
                            Text(
                                "Le transfert FTP n’est pas chiffré. Utilisez-le uniquement sur votre réseau local de confiance ou via VPN.",
                                style = MaterialTheme.typography.bodySmall,
                            )
                        }
                    }
                    OutlinedTextField(
                        value = uploadHost,
                        onValueChange = { uploadHost = it.trim() },
                        label = { Text("IP du routeur") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("portal_ftp_host_input"),
                    )
                    OutlinedTextField(
                        value = uploadApiPort,
                        onValueChange = { uploadApiPort = it.filter(Char::isDigit) },
                        label = { Text("Port API (pour html-directory)") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                    )
                    OutlinedTextField(
                        value = uploadUser,
                        onValueChange = { uploadUser = it },
                        label = { Text("Utilisateur RouterOS") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth().testTag("portal_ftp_user_input"),
                    )
                    OutlinedTextField(
                        value = uploadPassword,
                        onValueChange = { uploadPassword = it },
                        label = { Text("Mot de passe RouterOS") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth().testTag("portal_ftp_password_input"),
                    )
                    if (isUploading) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                            Text("Envoi binaire FTP des fichiers et sous-dossiers…", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    enabled = !isUploading && uploadHost.isNotBlank() && uploadUser.isNotBlank(),
                    onClick = {
                        isUploading = true
                        viewModel.uploadPortalToRouter(
                            host = uploadHost,
                            apiPort = uploadApiPort.toIntOrNull() ?: 8728,
                            user = uploadUser,
                            password = uploadPassword,
                            cfg = cfg,
                        ) { res ->
                            isUploading = false
                            uploadIsError = res.isFailure
                            uploadResultText = res.getOrElse { "Échec : ${it.localizedMessage ?: "erreur inconnue"}" }
                            showUploadDialog = false
                        }
                    },
                    modifier = Modifier.testTag("portal_ftp_confirm_button"),
                ) {
                    Text("Envoyer")
                }
            },
            dismissButton = {
                TextButton(
                    enabled = !isUploading,
                    onClick = { showUploadDialog = false },
                ) {
                    Text("Annuler")
                }
            },
        )
    }
}

@Composable
private fun TemplateSelectorCard(
    template: PortalTemplateOption,
    selected: Boolean,
    onSelect: () -> Unit,
) {
    val bgColor = parseHexColor(template.bgHex)
    val cardColor = parseHexColor(template.cardHex)
    val primColor = parseHexColor(template.defaultPrimaryHex)
    val accColor = parseHexColor(template.defaultAccentHex)

    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected) 2.dp else 1.dp,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
        ),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onSelect)
            .testTag("portal_template_${template.id}"),
    ) {
        Row(
            modifier = Modifier.padding(14.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            // Miniature Splash Preview Swatch
            Box(
                modifier = Modifier
                    .width(72.dp)
                    .height(92.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgColor)
                    .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
                    .padding(6.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(5.dp), modifier = Modifier.fillMaxSize()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth(0.75f)
                            .height(6.dp)
                            .clip(RoundedCornerShape(3.dp))
                            .background(if (template.isDark) primColor else Color.White.copy(alpha = 0.85f))
                            .align(Alignment.CenterHorizontally),
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f)
                            .clip(RoundedCornerShape(6.dp))
                            .background(cardColor)
                            .padding(5.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(primColor.copy(alpha = 0.22f)),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(10.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(primColor),
                        )
                        Box(
                            modifier = Modifier
                                .fillMaxWidth(0.55f)
                                .height(6.dp)
                                .clip(RoundedCornerShape(3.dp))
                                .background(accColor),
                        )
                    }
                }
            }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(
                        template.title,
                        style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                    )
                    if (selected) {
                        Icon(
                            Icons.Rounded.CheckCircle,
                            contentDescription = "Sélectionné",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Text(
                    template.subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    Box(Modifier.size(14.dp).clip(CircleShape).background(primColor))
                    Box(Modifier.size(14.dp).clip(CircleShape).background(accColor))
                    Box(
                        Modifier
                            .size(14.dp)
                            .clip(CircleShape)
                            .background(cardColor)
                            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, CircleShape)
                    )
                }
            }
        }
    }
}

private fun parseHexColor(hex: String): Color = runCatching {
    Color(android.graphics.Color.parseColor(hex))
}.getOrDefault(Emerald700)
