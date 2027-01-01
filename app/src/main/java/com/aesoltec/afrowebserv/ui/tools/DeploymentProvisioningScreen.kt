package com.aesoltec.afrowebserv.ui.tools

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Build
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DeploymentProvisioningScreen(
    onNavigateBack: () -> Unit,
    onOpenToolCatalog: () -> Unit,
    onOpenHelp: () -> Unit,
    onOpenServerManager: () -> Unit
) {
    val palette = LocalAfroPalette.current

    Scaffold(
        containerColor = palette.background,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text(
                            text = "Déploiement & Provisionnement",
                            fontWeight = FontWeight.Bold,
                            fontSize = 18.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            text = "Packs .json / .zip & Serveur Linux SSH",
                            fontSize = 11.sp,
                            color = palette.textMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(
                        onClick = onNavigateBack,
                        modifier = Modifier.testTag("deployment_back_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                actions = {
                    IconButton(
                        onClick = onOpenHelp,
                        modifier = Modifier.testTag("deployment_help_button")
                    ) {
                        Icon(Icons.AutoMirrored.Filled.HelpOutline, contentDescription = "Documentation JSON")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = palette.surface),
                modifier = Modifier.statusBarsPadding()
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .testTag("deployment_provisioning_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                DeploymentProvisioningSection()
            }

            item {
                Text(
                    text = "Modules associés",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Bold,
                    color = AfroGreenPrimary,
                    modifier = Modifier.padding(top = 6.dp)
                )
            }

            item {
                DeploymentLinkCard(
                    icon = Icons.Default.Build,
                    accent = AfroGreenPrimary,
                    title = "Catalogue des Profils d'Outils",
                    subtitle = "Exécuter vos outils natifs, ARM64 et SSH (y compris les profils importés)",
                    testTag = "deployment_link_catalog",
                    onClick = onOpenToolCatalog
                )
            }

            item {
                DeploymentLinkCard(
                    icon = Icons.AutoMirrored.Filled.HelpOutline,
                    accent = AfroInfo,
                    title = "Documentation & Exemples JSON",
                    subtitle = "Format des champs, variables {{cle}} et modèles prêts à installer",
                    testTag = "deployment_link_help",
                    onClick = onOpenHelp
                )
            }

            item {
                DeploymentLinkCard(
                    icon = Icons.Default.Dns,
                    accent = AfroPurple,
                    title = "Serveur Web Local (AWebServer)",
                    subtitle = "Gérer htdocs, port HTTP local, PHP 7.4 et journaux d'accès",
                    testTag = "deployment_link_server_manager",
                    onClick = onOpenServerManager
                )
            }
        }
    }
}

@Composable
private fun DeploymentLinkCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    subtitle: String,
    testTag: String,
    onClick: () -> Unit
) {
    val palette = LocalAfroPalette.current
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = palette.surface),
        border = BorderStroke(palette.cardBorderWidth, palette.outline),
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .testTag(testTag)
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .background(accent.copy(alpha = 0.12f), RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center
            ) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(22.dp))
            }
            Spacer(modifier = Modifier.width(14.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = palette.textInk)
                Text(subtitle, fontSize = 12.sp, color = palette.textMuted)
            }
            Icon(Icons.Default.ChevronRight, contentDescription = null, tint = palette.textMuted.copy(alpha = 0.6f))
        }
    }
}
