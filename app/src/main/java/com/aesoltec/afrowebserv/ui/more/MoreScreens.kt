package com.aesoltec.afrowebserv.ui.more

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.widget.Toast
import com.aesoltec.afrowebserv.BuildConfig
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Help
import androidx.compose.material.icons.filled.Call
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Gavel
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Widgets
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.R
import androidx.compose.material.icons.filled.Contrast
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.runtime.getValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.aesoltec.afrowebserv.ui.theme.AppThemeMode
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette
import com.aesoltec.afrowebserv.ui.theme.ThemeController

const val TEL1 = "+22654947878"
const val TEL2 = "+22678010590"
const val TEL3 = "+22676902502"
const val MAIL = "aestechno.info@gmail.com"

private fun safeStartActivity(context: Context, intent: Intent) {
    try {
        context.startActivity(intent)
    } catch (_: ActivityNotFoundException) {
        Toast.makeText(context, "Aucune application compatible installée.", Toast.LENGTH_SHORT).show()
    }
}

@Composable
fun PlusHubScreen(
    onOpenServerManager: () -> Unit = {},
    onOpenToolPlugins: () -> Unit = {},
    onOpenSecurityAssessment: () -> Unit = {},
    onOpenSecureStorage: () -> Unit = {},
    onOpenAppLockSettings: () -> Unit = {},
    onOpenApropos: () -> Unit,
    onOpenServices: () -> Unit,
    onOpenContact: () -> Unit,
    onOpenFaq: () -> Unit,
    onOpenToolPluginsHelp: () -> Unit = {},
    onOpenLicence: () -> Unit,
    onOpenCharte: () -> Unit,
    onOpenLibres: () -> Unit,
    onOpenMission: () -> Unit = {},
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val palette = LocalAfroPalette.current
    val currentThemeMode by ThemeController.modeFlow.collectAsStateWithLifecycle()

    LazyColumn(
        modifier = modifier
            .fillMaxSize()
            .background(palette.background)
            .statusBarsPadding()
            .testTag("plus_hub_screen"),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column {
                Text(
                    text = "Paramètres & Administration",
                    style = MaterialTheme.typography.headlineMedium,
                    color = palette.textInk
                )
                Text(
                    text = "AfroWebServ v${BuildConfig.VERSION_NAME} • AESOLTEC AFRIQUE",
                    style = MaterialTheme.typography.bodyMedium,
                    color = palette.textMuted
                )
            }
        }

        item {
            com.aesoltec.afrowebserv.ui.tools.DeploymentProvisioningSection()
        }

        item {
            SectionHeader("Administration & Modules Clés")
        }

        item {
            InfoRowCard(
                icon = Icons.Default.Dns,
                title = "Serveur Web Local (AWebServer)",
                subtitle = "127.0.0.1 / Wi-Fi LAN · PHP 7.4 · htdocs & journaux HTTP",
                onClick = onOpenServerManager
            )
        }

        item {
            InfoRowCard(
                icon = Icons.Default.Terminal,
                title = "Profils d'Outils Dynamiques (.json)",
                subtitle = "Catalogue modulaire : Natif OkHttp · Binaire ARM64 · SSH & PDF",
                onClick = onOpenToolPlugins
            )
        }

        item {
            InfoRowCard(
                icon = Icons.Default.Security,
                title = "Évaluation Sécurité Défensive (SecOps)",
                subtitle = "14 modules : ports, HTTP/TLS, entropie, conformité & audit",
                onClick = onOpenSecurityAssessment
            )
        }

        item {
            InfoRowCard(
                icon = Icons.Default.EnhancedEncryption,
                title = "Coffre-Fort & Stockage Sécurisé (Room)",
                subtitle = "Routeurs chiffrés AES-GCM · Clés Keystore · Coffres .aws",
                onClick = onOpenSecureStorage
            )
        }

        item {
            InfoRowCard(
                icon = Icons.Default.Fingerprint,
                title = "Verrouillage Biométrique / PIN",
                subtitle = "Protège vos routeurs, Mikhmon et sauvegardes chiffrées",
                onClick = onOpenAppLockSettings
            )
        }

        item {
            SectionHeader("Affichage & Thème")
        }

        item {
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = palette.surface),
                border = androidx.compose.foundation.BorderStroke(palette.cardBorderWidth, palette.outline),
                modifier = Modifier.fillMaxWidth().testTag("card_amoled_theme_settings")
            ) {
                Column(
                    modifier = Modifier.padding(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            imageVector = Icons.Default.Contrast,
                            contentDescription = null,
                            tint = palette.secondary,
                            modifier = Modifier.size(24.dp)
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = "Mode AMOLED Plein Soleil",
                                fontWeight = FontWeight.Bold,
                                color = palette.textInk
                            )
                            Text(
                                text = currentThemeMode.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = palette.textMuted
                            )
                        }
                        Switch(
                            checked = currentThemeMode == AppThemeMode.AMOLED_SUNLIGHT,
                            onCheckedChange = { enabled ->
                                ThemeController.setMode(
                                    context,
                                    if (enabled) AppThemeMode.AMOLED_SUNLIGHT else AppThemeMode.LIGHT
                                )
                            },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.Black,
                                checkedTrackColor = palette.primary
                            ),
                            modifier = Modifier.testTag("switch_amoled_sunlight")
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        AppThemeMode.entries.forEach { mode ->
                            FilterChip(
                                selected = currentThemeMode == mode,
                                onClick = { ThemeController.setMode(context, mode) },
                                label = { Text(mode.label, fontSize = 11.sp, fontWeight = FontWeight.SemiBold) },
                                colors = FilterChipDefaults.filterChipColors(
                                    selectedContainerColor = palette.primary,
                                    selectedLabelColor = palette.onPrimary
                                ),
                                modifier = Modifier.weight(1f).testTag("chip_theme_${mode.name}")
                            )
                        }
                    }
                }
            }
        }

        item {
            SectionHeader("AESOLTEC AFRIQUE")
        }

        item {
            InfoRowCard(
                icon = Icons.Default.Info,
                title = "À propos",
                subtitle = "Version, éditeur et engagements techniques",
                onClick = onOpenApropos
            )
        }

        item {
            InfoRowCard(
                icon = Icons.Default.Widgets,
                title = "Nos services",
                subtitle = "Informatique, réseaux, Wi-Fi zone, vidéosurveillance, électricité",
                onClick = onOpenServices
            )
        }

        item {
            InfoRowCard(
                icon = Icons.Default.Call,
                title = "Contact",
                subtitle = "+226 54 94 78 78 • Ouagadougou, Burkina Faso",
                onClick = onOpenContact
            )
        }

        item {
            SectionHeader("Aide & Documents")
        }

        item {
            InfoRowCard(
                icon = Icons.AutoMirrored.Filled.Help,
                title = "Aide & FAQ",
                subtitle = "Routeurs, scan, tickets, schémas de câblage, sauvegardes",
                onClick = onOpenFaq
            )
        }

        item {
            InfoRowCard(
                icon = Icons.Default.Code,
                title = "Guide des Profils d'Outils (.json)",
                subtitle = "Ajouter des outils personnalisés sans recompiler l'APK, syntaxe {{variable}} & exemples",
                onClick = onOpenToolPluginsHelp
            )
        }

        item {
            InfoRowCard(
                icon = Icons.Default.Gavel,
                title = "Contrat de licence",
                subtitle = "Objet, droits d'usage, responsabilités",
                onClick = onOpenLicence
            )
        }

        item {
            InfoRowCard(
                icon = Icons.Default.Security,
                title = "Charte & confidentialité",
                subtitle = "Vos données locales et leur protection",
                onClick = onOpenCharte
            )
        }

        item {
            InfoRowCard(
                icon = Icons.Default.Terminal,
                title = "Logiciels libres",
                subtitle = "Mikhmon, PHP 7.4 et licences libres",
                onClick = onOpenLibres
            )
        }

        item {
            InfoRowCard(
                icon = Icons.Default.Info,
                title = "Mission & Roadmap (mission.md)",
                subtitle = "Consulter, suivre les tâches et éditer /mission/mission.md",
                onClick = onOpenMission
            )
        }
    }
}

@Composable
fun SectionHeader(title: String) {
    val palette = LocalAfroPalette.current
    Text(
        text = title,
        fontSize = 14.sp,
        fontWeight = FontWeight.Bold,
        color = palette.primary,
        modifier = Modifier.padding(top = 10.dp, bottom = 4.dp)
    )
}

@Composable
fun InfoRowCard(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit
) {
    val palette = LocalAfroPalette.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = androidx.compose.foundation.BorderStroke(palette.cardBorderWidth, palette.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(palette.primary.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = palette.primary, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = palette.textInk)
                Text(subtitle, fontSize = 12.sp, color = palette.textMuted)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = palette.textMuted.copy(alpha = 0.5f))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DetailScreenScaffold(
    title: String,
    onNavigateBack: () -> Unit,
    content: @Composable () -> Unit
) {
    val palette = LocalAfroPalette.current
    Scaffold(
        containerColor = palette.background,
        topBar = {
            TopAppBar(
                title = { Text(title, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = if (palette.isAmoledSunlight) palette.surface else AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item { content() }
        }
    }
}

// 1. À propos
@Composable
fun AProposScreen(onNavigateBack: () -> Unit) {
    val palette = LocalAfroPalette.current
    DetailScreenScaffold("À propos", onNavigateBack) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Card(
                shape = RoundedCornerShape(18.dp),
                colors = CardDefaults.cardColors(containerColor = palette.primaryContainer),
                border = androidx.compose.foundation.BorderStroke(palette.cardBorderWidth, palette.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(20.dp)) {
                    Text("AfroWebServ v${BuildConfig.VERSION_NAME}", fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = palette.primary)
                    Text("Développé par AESOLTEC AFRIQUE", fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = palette.textInk)
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        "Application complète sur Android pour gérer vos hotspots Wi-Fi et abonnés PPPoE MikroTik, scanner vos réseaux, configurer vos antennes et imprimer vos tickets.",
                        fontSize = 13.sp,
                        color = palette.textMuted,
                        lineHeight = 19.sp
                    )
                }
            }

            DocBlock(
                title = "Éditeur",
                body = "AESOLTEC AFRIQUE\nOuagadougou, Burkina Faso\nTél. : +226 54 94 78 78 / +226 78 01 05 90 / +226 76 90 25 02\nE-mail : $MAIL"
            )

            DocBlock(
                title = "Engagements techniques",
                body = "• Serveur accessible uniquement depuis votre téléphone.\n• Aucune publicité, aucun compte obligatoire.\n• Vos routeurs et mots de passe restent stockés sur votre appareil."
            )
        }
    }
}

// 2. Nos services
@Composable
fun ServicesScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val services = listOf(
        Pair("Informatique", "Fourniture, configuration et maintenance de postes de travail et d'équipements de gestion."),
        Pair("Réseaux & Télécoms", "Conception, câblage structuré, configuration de routeurs, points d'accès et interconnexion de sites."),
        Pair("Wi-Fi zone / Hotspot", "Portails captifs, couverture Wi-Fi, tickets prépayés et optimisation du signal."),
        Pair("Caméras de surveillance & Sécurité", "Étude, pose, configuration d'enregistreurs et maintenance de vidéosurveillance."),
        Pair("Électricité", "Installation, mise aux normes et dépannage électrique.")
    )

    val palette = LocalAfroPalette.current
    DetailScreenScaffold("Nos services", onNavigateBack) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            for ((name, desc) in services) {
                Card(
                    shape = RoundedCornerShape(16.dp),
                    colors = CardDefaults.cardColors(containerColor = palette.surface),
                    border = androidx.compose.foundation.BorderStroke(palette.cardBorderWidth, palette.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(modifier = Modifier.padding(16.dp)) {
                        Text(name, fontWeight = FontWeight.Bold, fontSize = 17.sp, color = palette.primary)
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(desc, fontSize = 13.sp, color = palette.textMuted, lineHeight = 18.sp)
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(
                            onClick = {
                                val url = "https://wa.me/22654947878?text=${Uri.encode("Bonjour AESOLTEC, je souhaite un devis pour : $name")}"
                                safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse(url)))
                            },
                            colors = ButtonDefaults.buttonColors(
                                containerColor = palette.primary,
                                contentColor = palette.onPrimary
                            ),
                            modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                        ) {
                            Text("Demander un devis (WhatsApp)")
                        }
                    }
                }
            }
        }
    }
}

// 3. Contact
@Composable
fun ContactScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    val palette = LocalAfroPalette.current

    DetailScreenScaffold("Contact", onNavigateBack) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            DocBlock(
                title = "AESOLTEC AFRIQUE",
                body = "Ouagadougou, Burkina Faso\nLigne 1 : +226 54 94 78 78\nLigne 2 : +226 78 01 05 90\nLigne 3 : +226 76 90 25 02\nE-mail : $MAIL"
            )

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = palette.surface),
                border = androidx.compose.foundation.BorderStroke(palette.cardBorderWidth, palette.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("Appels & SMS", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = palette.textInk)
                    ActionBtn("📞  Appeler Ligne 1 (+226 54 94 78 78)") { safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse("tel:$TEL1"))) }
                    ActionBtn("📞  Appeler Ligne 2 (+226 78 01 05 90)") { safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse("tel:$TEL2"))) }
                    ActionBtn("📞  Appeler Ligne 3 (+226 76 90 25 02)") { safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse("tel:$TEL3"))) }
                    ActionBtn("💬  Envoyer un SMS") { safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse("smsto:$TEL1"))) }
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = palette.surface),
                border = androidx.compose.foundation.BorderStroke(palette.cardBorderWidth, palette.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text("WhatsApp, E-mail & Partage", fontWeight = FontWeight.Bold, fontSize = 16.sp, color = palette.textInk)
                    ActionBtn("WhatsApp (Ligne 1)") { safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/22654947878"))) }
                    ActionBtn("WhatsApp (Ligne 2)") { safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/22678010590"))) }
                    ActionBtn("WhatsApp (Ligne 3)") { safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://wa.me/22676902502"))) }
                    ActionBtn("✉  Envoyer un e-mail") { safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse("mailto:$MAIL"))) }
                    Button(
                        onClick = {
                            val shareIntent = Intent(Intent.ACTION_SEND).apply {
                                type = "text/plain"
                                putExtra(Intent.EXTRA_TEXT, "AESOLTEC AFRIQUE, Ouagadougou\n+226 54 94 78 78 / +226 78 01 05 90 / +226 76 90 25 02\n$MAIL")
                            }
                            safeStartActivity(context, Intent.createChooser(shareIntent, "Partager la fiche entreprise"))
                        },
                        colors = ButtonDefaults.buttonColors(
                            containerColor = palette.primary,
                            contentColor = palette.onPrimary
                        ),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
                    ) {
                        Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Partager la fiche entreprise")
                    }
                }
            }
        }
    }
}

@Composable
fun ActionBtn(label: String, onClick: () -> Unit) {
    val palette = LocalAfroPalette.current
    OutlinedButton(
        onClick = onClick,
        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
    ) {
        Text(label, color = palette.primary, fontSize = 14.sp)
    }
}

// 4. Aide & FAQ
@Composable
fun FaqScreen(onNavigateBack: () -> Unit) {
    val palette = LocalAfroPalette.current
    DetailScreenScaffold("Aide & FAQ", onNavigateBack) {
        Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
            DocBlock(
                title = "Étapes de configuration MikroTik",
                body = "1. Diagnostiquer la connexion.\n2. Choisir les ports du pont local (LAN).\n3. Voir et copier le script .rsc généré.\n4. Appliquer et vérifier."
            )

            // Architecture Schemas from drawables
            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = palette.surface),
                border = androidx.compose.foundation.BorderStroke(palette.cardBorderWidth, palette.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Schéma de câblage réseau Hotspot", fontWeight = FontWeight.Bold, color = palette.primary)
                    Spacer(modifier = Modifier.height(10.dp))
                    Image(
                        painter = painterResource(id = R.drawable.schema),
                        contentDescription = "Schéma de réseau",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            Card(
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = palette.surface),
                border = androidx.compose.foundation.BorderStroke(palette.cardBorderWidth, palette.outline),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(14.dp)) {
                    Text("Points de contrôle de gestion", fontWeight = FontWeight.Bold, color = palette.primary)
                    Spacer(modifier = Modifier.height(10.dp))
                    Image(
                        painter = painterResource(id = R.drawable.controle),
                        contentDescription = "Points de contrôle",
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }

            DocBlock(
                title = "Après un reset du routeur",
                body = "Reset normal : le routeur est joignable sur 192.168.88.1 par un port LAN (ether2 à 5) ou son Wi-Fi, avec le mot de passe imprimé sur l'étiquette.\n\nReset sans configuration : aucune IP n'est attribuée, utilisez la section 'Secours par MAC' pour assigner une IP par adresse MAC."
            )

            DocBlock(
                title = "Préparer le routeur pour AfroWebServ",
                body = "Sur votre MikroTik, activez le service API (port 8728) dans IP > Services. Cela permet à AfroBox et à l'assistant de lire les informations en temps réel."
            )
        }
    }
}

// 5. Licence
@Composable
fun LicenceScreen(onNavigateBack: () -> Unit) {
    DetailScreenScaffold("Contrat de licence", onNavigateBack) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DocBlock(
                title = "1. Objet",
                body = "Ce contrat encadre l'utilisation d'AfroWebServ, conçue par AESOLTEC AFRIQUE (Ouagadougou), pour administrer des réseaux et routeurs MikroTik sur Android."
            )
            DocBlock(
                title = "2. Droits d'usage",
                body = "Droit d'utilisation non exclusif, personnel ou professionnel. Vous restez propriétaire de vos données, routeurs et tickets."
            )
            DocBlock(
                title = "3. Propriété intellectuelle",
                body = "La marque AESOLTEC AFRIQUE et l'interface de l'application appartiennent à leurs auteurs. Les composants libres restent soumis à leurs licences respectives."
            )
            DocBlock(
                title = "4. Responsabilités",
                body = "Vous êtes responsable des routeurs que vous administrez, de vos identifiants, des tickets vendus et de la conservation sécurisée de vos sauvegardes."
            )
        }
    }
}

// 6. Charte
@Composable
fun CharteScreen(onNavigateBack: () -> Unit) {
    DetailScreenScaffold("Charte & Confidentialité", onNavigateBack) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DocBlock(
                title = "1. Données locales",
                body = "Routeurs, identifiants et réglages sont stockés localement sur votre appareil. L'application ne comporte ni pistage publicitaire, ni envoi de données tierces."
            )
            DocBlock(
                title = "2. Accès réseau",
                body = "L'accès réseau sert exclusivement à joindre vos routeurs et équipements locaux pour les administrer et les diagnostiquer."
            )
            DocBlock(
                title = "3. Protection",
                body = "Les mots de passe des routeurs sont enregistrés sous forme chiffrée. Gardez votre téléphone verrouillé et ne partagez pas vos fichiers de sauvegarde sans mot de passe."
            )
        }
    }
}

// 7. Logiciels libres
@Composable
fun LibresScreen(onNavigateBack: () -> Unit) {
    val context = LocalContext.current
    DetailScreenScaffold("Logiciels libres", onNavigateBack) {
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            DocBlock(
                title = "Mikhmon (MikroTik Hotspot Monitor)",
                body = "Créé par laksa19 et ses contributeurs sous licence GNU GPL v2. Conçu pour le suivi de hotspots et la génération de tickets."
            )
            DocBlock(
                title = "PHP",
                body = "Sous licence PHP 3.01, accessible sur https://www.php.net."
            )
            Button(
                onClick = {
                    safeStartActivity(context, Intent(Intent.ACTION_VIEW, Uri.parse("https://github.com/laksa19/mikhmonv3")))
                },
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)
            ) {
                Text("Voir Mikhmon sur GitHub")
            }
        }
    }
}

@Composable
fun DocBlock(title: String, body: String) {
    val palette = LocalAfroPalette.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = androidx.compose.foundation.BorderStroke(palette.cardBorderWidth, palette.outline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 16.sp, color = palette.primary)
            Spacer(modifier = Modifier.height(6.dp))
            Text(body, fontSize = 13.sp, color = palette.textInk, lineHeight = 19.sp)
        }
    }
}
