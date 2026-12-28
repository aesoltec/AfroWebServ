package com.example.ui.screens

import android.content.Intent
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.Help
import androidx.compose.material.icons.automirrored.rounded.KeyboardArrowRight
import androidx.compose.material.icons.rounded.Call
import androidx.compose.material.icons.rounded.Code
import androidx.compose.material.icons.rounded.DarkMode
import androidx.compose.material.icons.rounded.Description
import androidx.compose.material.icons.rounded.ElectricalServices
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Lock
import androidx.compose.material.icons.rounded.Message
import androidx.compose.material.icons.rounded.Phone
import androidx.compose.material.icons.rounded.Share
import androidx.compose.material.icons.rounded.SupportAgent
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalInspectionMode
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import com.example.MainViewModel
import com.example.R
import com.example.data.AppSettings
import com.example.ui.components.AfroTopBar
import com.example.ui.theme.Emerald700
import com.example.ui.theme.Gold700
import kotlinx.coroutines.launch

private val AESOLTEC_PHONES = listOf("+226 54 94 78 78", "+226 78 01 05 90", "+226 76 90 25 02")

@Composable
fun MoreMenuScreen(
    settings: AppSettings,
    onToggleDarkMode: (Boolean) -> Unit,
    onNavigateAbout: () -> Unit,
    onNavigateServices: () -> Unit,
    onNavigateContact: () -> Unit,
    onNavigateHelp: () -> Unit,
    onNavigateLegal: () -> Unit,
    onNavigateBackup: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background),
    ) {
        AfroTopBar(title = "Plus", subtitle = "AESOLTEC AFRIQUE • v11.0")
        LazyColumn(
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            item {
                val preview = if (LocalInspectionMode.current) painterResource(R.drawable.img_aesoltec_banner) else null
                AsyncImage(
                    model = R.drawable.img_aesoltec_banner,
                    contentDescription = "Bannière AESOLTEC AFRIQUE",
                    placeholder = preview,
                    error = preview,
                    modifier = Modifier
                        .fillMaxWidth()
                        .aspectRatio(16f / 7.5f)
                        .clip(RoundedCornerShape(20.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(Icons.Rounded.DarkMode, null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(Modifier.width(12.dp))
                        Text("Thème sombre", style = MaterialTheme.typography.titleSmall, modifier = Modifier.weight(1f))
                        Switch(checked = settings.darkMode, onCheckedChange = onToggleDarkMode)
                    }
                }
            }
            item { Text("AESOLTEC AFRIQUE", style = MaterialTheme.typography.labelLarge, color = Gold700, modifier = Modifier.padding(top = 6.dp)) }
            item { MoreRow("À propos", "Présentation d’AfroWebServ & AESOLTEC", Icons.Rounded.Info, "more_about", onNavigateAbout) }
            item { MoreRow("Nos services", "Wi-Fi Zone, réseaux, électricité & devis", Icons.Rounded.ElectricalServices, "more_services", onNavigateServices) }
            item { MoreRow("Contact", "Appel, SMS, WhatsApp & partage", Icons.Rounded.SupportAgent, "more_contact", onNavigateContact) }
            item { Text("Assistance & Sécurité", style = MaterialTheme.typography.labelLarge, color = Gold700, modifier = Modifier.padding(top = 6.dp)) }
            item { MoreRow("Sauvegarde chiffrée", "Exporter / importer vos routeurs (AES-256)", Icons.Rounded.Lock, "more_backup", onNavigateBackup) }
            item { MoreRow("Aide & FAQ", "Schéma réseau Hotspot / PPPoE & guide", Icons.AutoMirrored.Rounded.Help, "more_help", onNavigateHelp) }
            item { MoreRow("Mentions & Licences", "Licence, confidentialité & logiciels libres", Icons.Rounded.Description, "more_legal", onNavigateLegal) }
        }
    }
}

@Composable
private fun MoreRow(title: String, subtitle: String, icon: ImageVector, tag: String, onClick: () -> Unit) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier
            .fillMaxWidth()
            .testTag(tag)
            .clickable(onClick = onClick),
    ) {
        Row(modifier = Modifier.padding(14.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(icon, null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(26.dp))
            Spacer(Modifier.width(12.dp))
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Icon(Icons.AutoMirrored.Rounded.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
fun MoreAboutScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AfroTopBar(title = "À propos", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                val preview = if (LocalInspectionMode.current) painterResource(R.drawable.img_aesoltec_banner) else null
                AsyncImage(
                    model = R.drawable.img_aesoltec_banner,
                    contentDescription = "AESOLTEC AFRIQUE",
                    placeholder = preview,
                    error = preview,
                    modifier = Modifier.fillMaxWidth().aspectRatio(16f / 8f).clip(RoundedCornerShape(18.dp)),
                    contentScale = ContentScale.Crop,
                )
            }
            item {
                InfoCard(
                    "AfroWebServ — v11.0",
                    "Conçu par AESOLTEC AFRIQUE pour les techniciens réseaux, opérateurs Wi-Fi Zone et installateurs MikroTik.\n\n" +
                        "Fonctionnalités intégrées en Kotlin natif :\n" +
                        "• Serveur web HTTP statique sécurisé (local 127.0.0.1 par défaut)\n" +
                        "• Connexion directe API RouterOS (Hotspot, PPP/PPPoE, Audit, Console)\n" +
                        "• Assistant de configuration MikroTik A à Z avec script .rsc\n" +
                        "• Générateur de portail captif ZIP & planches de tickets 50/page\n" +
                        "• Scanner IP / ports / MNDP (export CSV, TXT, XML)\n" +
                        "• Parc d’antennes (MikroTik, Ubiquiti, Grandstream, Cudy, Comfast, Tenda, Wavlink)\n" +
                        "• Navigateur WebFig embarqué avec mode Bureau",
                )
            }
            item {
                InfoCard(
                    "Note importante sur PHP / Mikhmon",
                    "Cette version Android studio pure Kotlin n’embarque pas de binaires natifs PHP/NDK. " +
                        "Elle se connecte directement à vos routeurs MikroTik via le protocole API officiel (port 8728) et à WebFig sans serveur PHP intermédiaire.",
                )
            }
        }
    }
}

@Composable
fun MoreServicesScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    val services = listOf(
        Triple("Réseaux Wi-Fi Zone & Hotspot", "Installation clé en main MikroTik, portails captifs personnalisés et tickets.", Icons.Rounded.Wifi),
        Triple("Liaisons sans fil & Antennes", "Déploiement point-à-point / multipoint Ubiquiti, MikroTik, Grandstream, Cudy.", Icons.Rounded.Code),
        Triple("Électricité & Solaire", "Alimentation secourue, onduleurs et installations électriques pour sites télécoms.", Icons.Rounded.ElectricalServices),
    )
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AfroTopBar(title = "Nos services", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            items(services.size) { i ->
                val (title, desc, icon) = services[i]
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(icon, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(title, style = MaterialTheme.typography.titleMedium)
                        }
                        Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Button(onClick = {
                            val msg = Uri.encode("Bonjour AESOLTEC AFRIQUE, je souhaite un devis pour : $title")
                            runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/22654947878?text=$msg"))) }
                        }) { Text("Demander un devis (WhatsApp)") }
                    }
                }
            }
        }
    }
}

@Composable
fun MoreContactScreen(onBack: () -> Unit) {
    val ctx = LocalContext.current
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AfroTopBar(title = "Contact AESOLTEC", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            item { Text("Trois lignes disponibles :", style = MaterialTheme.typography.titleMedium) }
            items(AESOLTEC_PHONES.size) { idx ->
                val phone = AESOLTEC_PHONES[idx]
                val clean = phone.replace(" ", "").replace("+", "")
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Rounded.Phone, null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(Modifier.width(8.dp))
                            Text(phone, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_DIAL, Uri.parse("tel:$phone"))) } }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Call, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("Appeler")
                            }
                            OutlinedButton(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:$phone"))) } }, modifier = Modifier.weight(1f)) {
                                Text("SMS")
                            }
                            Button(onClick = { runCatching { ctx.startActivity(Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/$clean"))) } }, modifier = Modifier.weight(1f)) {
                                Icon(Icons.Rounded.Message, null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(4.dp))
                                Text("WA")
                            }
                        }
                    }
                }
            }
            item {
                OutlinedButton(
                    onClick = {
                        val send = Intent(Intent.ACTION_SEND).apply {
                            type = "text/plain"
                            putExtra(Intent.EXTRA_TEXT, "Découvrez AfroWebServ d’AESOLTEC AFRIQUE — contact : +226 54 94 78 78 / 78 01 05 90 / 76 90 25 02")
                        }
                        runCatching { ctx.startActivity(Intent.createChooser(send, "Partager AfroWebServ")) }
                    },
                    modifier = Modifier.fillMaxWidth(),
                ) {
                    Icon(Icons.Rounded.Share, null)
                    Spacer(Modifier.width(6.dp))
                    Text("Partager l’application")
                }
            }
        }
    }
}

@Composable
fun MoreHelpScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AfroTopBar(title = "Aide & FAQ", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
                ) {
                    Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text("Schéma d’architecture attendu", style = MaterialTheme.typography.titleMedium)
                        val preview = if (LocalInspectionMode.current) painterResource(R.drawable.img_hotspot_topology) else null
                        AsyncImage(
                            model = R.drawable.img_hotspot_topology,
                            contentDescription = "Schéma d'architecture Hotspot et PPPoE",
                            placeholder = preview,
                            error = preview,
                            modifier = Modifier.fillMaxWidth().aspectRatio(4f / 3f).clip(RoundedCornerShape(12.dp)),
                            contentScale = ContentScale.Fit,
                        )
                        Text(
                            "Internet (WAN ether1) → MikroTik (bridge1, 10.10.10.1) → Antennes Wi-Fi / Hotspot à tickets / Clients PPPoE.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
            item {
                InfoCard(
                    "Pourquoi l’horloge et NTP sont-ils essentiels ?",
                    "Si la date du routeur MikroTik est incorrecte, les scripts d’expiration Hotspot et PPPoE ne couperont pas les comptes à temps. Activez toujours le fuseau manuel et NTP.",
                )
            }
            item {
                InfoCard(
                    "Pourquoi les adresses MAC n’apparaissent pas dans le Scanner IP ?",
                    "Les versions récentes d’Android bloquent la lecture de la table ARP par les applications. Utilisez l’onglet MNDP pour les routeurs MikroTik qui annoncent eux-mêmes leur adresse MAC.",
                )
            }
            item {
                InfoCard(
                    "Comment utiliser ZeroTier ou un VPN ?",
                    "Connectez votre VPN sur le téléphone, puis saisissez l’adresse IP VPN du routeur dans AfroBox, WebFig ou l’onglet API du Scanner.",
                )
            }
        }
    }
}

@Composable
fun MoreLegalScreen(onBack: () -> Unit) {
    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AfroTopBar(title = "Mentions & Licences", onBack = onBack)
        LazyColumn(contentPadding = PaddingValues(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item {
                InfoCard(
                    "Confidentialité & Données locales",
                    "AfroWebServ fonctionne hors-ligne sur votre téléphone et votre réseau privé. " +
                        "Vos routeurs, mots de passe et antennes sont stockés uniquement dans la base interne de l’appareil. " +
                        "Aucune donnée n’est transmise à un serveur externe.",
                )
            }
            item {
                InfoCard(
                    "Sécurité des sauvegardes",
                    "Utilisez « Sauvegarde chiffrée » pour exporter vos routeurs avec un mot de passe (AES-256-GCM). " +
                        "Conservez ce mot de passe : une sauvegarde chiffrée perdue est irrécupérable.",
                )
            }
            item {
                InfoCard(
                    "Logiciels libres & Crédits",
                    "Développé avec Kotlin, Jetpack Compose, Material 3, AndroidX Room, DataStore et Coil (licences Apache 2.0).",
                )
            }
        }
    }
}

@Composable
fun MoreBackupScreen(
    viewModel: MainViewModel,
    onBack: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var encPass by remember { mutableStateOf("") }
    var replace by remember { mutableStateOf(false) }

    val exportEnc = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("application/json")
    ) { uri ->
        if (uri != null && encPass.length >= 6) {
            scope.launch {
                val data = viewModel.buildEncryptedBackupJson(encPass)
                viewModel.writeUriText(ctx, uri, data) { ok ->
                    viewModel.notify(if (ok) "Sauvegarde chiffrée enregistrée" else "Échec de la sauvegarde")
                }
            }
        }
    }

    val importEnc = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            val raw = runCatching {
                ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.use { it.readText() }
            }.getOrNull()
            if (raw != null) viewModel.importRoutersFromJson(raw, replace, encPass)
        }
    }

    Column(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
        AfroTopBar(title = "Sauvegarde chiffrée", onBack = onBack)
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            InfoCard(
                "Protection AES-256-GCM",
                "Protégez vos identifiants MikroTik avant de stocker ou transférer une sauvegarde. Minimum 6 caractères. Attention : en cas d’oubli du mot de passe, la sauvegarde ne pourra pas être récupérée.",
            )
            OutlinedTextField(
                value = encPass,
                onValueChange = { encPass = it },
                label = { Text("Mot de passe de chiffrement / déchiffrement") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                Switch(checked = replace, onCheckedChange = { replace = it })
                Spacer(Modifier.width(8.dp))
                Text("Remplacer les routeurs existants de même nom", style = MaterialTheme.typography.bodySmall)
            }
            Button(
                onClick = { exportEnc.launch("afrowebserv-backup-chiffre.json") },
                enabled = encPass.length >= 6,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Exporter sauvegarde chiffrée") }
            OutlinedButton(
                onClick = { importEnc.launch(arrayOf("application/json", "*/*")) },
                modifier = Modifier.fillMaxWidth(),
            ) { Text("Importer sauvegarde (chiffrée ou JSON)") }
        }
    }
}

@Composable
private fun InfoCard(title: String, body: String) {
    Surface(
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold), color = Emerald700)
            Text(body, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
