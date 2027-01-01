package com.aesoltec.afrowebserv.ui.home

import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Print
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.mikhmon.VoucherTemplate
import com.aesoltec.afrowebserv.data.network.DiscoveredRouter
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily

@Composable
internal fun MndpDiscoveryDialog(
    discoveredRouters: List<DiscoveredRouter>,
    onDismiss: () -> Unit,
    onSelectRouter: (DiscoveredRouter) -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Routeurs MikroTik (MNDP)") },
        text = {
            if (discoveredRouters.isEmpty()) {
                Text(
                    "Aucun routeur MikroTik détecté en diffusion MNDP (UDP 5678). Vérifiez que le téléphone est connecté au Wi-Fi du routeur.",
                    style = MaterialTheme.typography.bodyMedium
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    discoveredRouters.forEach { router ->
                        Card(
                            colors = CardDefaults.cardColors(containerColor = AfroGreenContainer.copy(alpha = 0.4f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onSelectRouter(router) }
                        ) {
                            Column(modifier = Modifier.padding(12.dp)) {
                                Text(router.identity, fontWeight = FontWeight.Bold, color = AfroGreenPrimary)
                                Text(
                                    "${router.ip} · ${router.mac}",
                                    fontFamily = JetBrainsMonoFontFamily,
                                    fontSize = 12.sp,
                                    color = AfroTextInk
                                )
                                if (router.boardName.isNotEmpty()) {
                                    Text("${router.boardName} (${router.version})", fontSize = 11.sp, color = AfroTextMuted)
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("Fermer") }
        }
    )
}

@Composable
internal fun BackupVaultDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var backupPassword by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Sauvegarde Chiffrée (.aws)") },
        text = {
            Column {
                Text(
                    "Définissez un mot de passe (8 caractères minimum) pour protéger vos identifiants routeurs en AES-256-GCM :",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = backupPassword,
                    onValueChange = { backupPassword = it },
                    label = { Text("Mot de passe", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_backup_password")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (backupPassword.length >= 8) {
                        onConfirm(backupPassword)
                    }
                },
                enabled = backupPassword.length >= 8,
                modifier = Modifier.testTag("btn_confirm_backup")
            ) {
                Text("Sauvegarder")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
internal fun RestoreVaultDialog(
    onDismiss: () -> Unit,
    onConfirm: (String) -> Unit
) {
    var restorePassword by remember { mutableStateOf("") }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Restaurer une Sauvegarde") },
        text = {
            Column {
                Text(
                    "Entrez le mot de passe de votre fichier .aws (laisser vide pour un export JSON non chiffré) :",
                    style = MaterialTheme.typography.bodyMedium
                )
                Spacer(modifier = Modifier.height(10.dp))
                OutlinedTextField(
                    value = restorePassword,
                    onValueChange = { restorePassword = it },
                    label = { Text("Mot de passe", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    visualTransformation = PasswordVisualTransformation(),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_restore_password")
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { onConfirm(restorePassword) },
                modifier = Modifier.testTag("btn_confirm_restore")
            ) {
                Text("Choisir le fichier")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
internal fun EditRouterDialog(
    initialSite: MikhmonSite,
    isNew: Boolean,
    suggestedGateway: String = "",
    onDismiss: () -> Unit,
    onSave: (MikhmonSite) -> Unit
) {
    var name by remember { mutableStateOf(initialSite.name) }
    var ip by remember { mutableStateOf(initialSite.ip) }
    var port by remember { mutableStateOf(initialSite.port.toString()) }
    var useTls by remember { mutableStateOf(initialSite.useTls || initialSite.port == 8729) }
    var user by remember { mutableStateOf(initialSite.user) }
    var pass by remember { mutableStateOf(if (initialSite.isDefaultPassword) "" else initialSite.pass) }
    var hotspotName by remember { mutableStateOf(initialSite.hotspotName) }
    var dnsName by remember { mutableStateOf(initialSite.dnsName) }
    var currency by remember { mutableStateOf(initialSite.currency) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) "Ajouter un routeur MikroTik" else "Configurer ${initialSite.name}") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Nom du site", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = ip,
                        onValueChange = { ip = it },
                        label = { Text("IP / Hôte libre", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        placeholder = { Text("ex: 10.0.3.1 ou hôte", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        modifier = Modifier.weight(2f)
                    )
                    OutlinedTextField(value = port, onValueChange = { port = it.filter { c -> c.isDigit() } }, label = { Text("Port API", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                FilterChip(
                    selected = useTls,
                    onClick = {
                        val next = !useTls
                        useTls = next
                        if (next && (port == "8728" || port.isBlank())) port = "8729"
                        else if (!next && port == "8729") port = "8728"
                    },
                    label = { Text(if (useTls) "API-SSL TLS activé (port 8729)" else "Activer API-SSL (TLS · 8729)", fontSize = 11.sp) }
                )
                if (suggestedGateway.isNotBlank() && ip.trim() != suggestedGateway) {
                    FilterChip(
                        selected = false,
                        onClick = { ip = suggestedGateway },
                        label = { Text("Utiliser passerelle détectée : $suggestedGateway", fontSize = 11.sp) }
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = user, onValueChange = { user = it }, label = { Text("Utilisateur API", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(
                        value = pass,
                        onValueChange = { pass = it },
                        label = { Text("Mot de passe", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.weight(1f)
                    )
                }
                OutlinedTextField(value = hotspotName, onValueChange = { hotspotName = it }, label = { Text("Nom du Hotspot", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = dnsName, onValueChange = { dnsName = it }, label = { Text("DNS Portail", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(2f))
                    OutlinedTextField(value = currency, onValueChange = { currency = it }, label = { Text("Devise", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && ip.isNotBlank()) {
                        val parsedPort = port.toIntOrNull() ?: if (useTls) 8729 else 8728
                        onSave(
                            initialSite.copy(
                                name = name.trim(),
                                ip = ip.trim(),
                                port = parsedPort,
                                user = user.trim().ifEmpty { "admin" },
                                pass = pass,
                                hotspotName = hotspotName.trim().ifEmpty { "AES WIFI ZONE" },
                                dnsName = dnsName.trim().ifEmpty { "wifi.zone" },
                                currency = currency.trim().ifEmpty { "FCFA" },
                                isDefaultPassword = pass == "1234" || pass.isEmpty(),
                                useTls = useTls || parsedPort == 8729
                            )
                        )
                    }
                },
                enabled = name.isNotBlank() && ip.isNotBlank()
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Annuler") }
        }
    )
}

@Composable
internal fun VoucherPrintDialog(
    site: MikhmonSite,
    profiles: List<String>,
    existingTicketsCount: Int,
    isLoading: Boolean,
    onDismiss: () -> Unit,
    onGenerateAndPrint: (String, Int, String, String, String, VoucherTemplate, Boolean) -> Unit,
    onPrintExisting: (String, VoucherTemplate) -> Unit
) {
    var prefix by remember { mutableStateOf("wf") }
    var countText by remember { mutableStateOf("12") }
    var uptime by remember { mutableStateOf("24h") }
    var profile by remember { mutableStateOf(profiles.firstOrNull() ?: "default") }
    var priceLabel by remember { mutableStateOf("200 ${site.currency}") }
    var template by remember { mutableStateOf(VoucherTemplate.A4_STANDARD) }
    var pushToRouter by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Impression de Tickets Wi-Fi") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "Routeur : ${site.name} (${site.ip})",
                    style = MaterialTheme.typography.labelMedium,
                    color = AfroGreenPrimary
                )
                if (existingTicketsCount > 0) {
                    OutlinedButton(
                        onClick = { onPrintExisting(priceLabel, template) },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Icon(Icons.Default.Print, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Imprimer les $existingTicketsCount tickets existants")
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = prefix, onValueChange = { prefix = it }, label = { Text("Préfixe", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = countText, onValueChange = { countText = it }, label = { Text("Quantité", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(value = uptime, onValueChange = { uptime = it }, label = { Text("Validité", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                    OutlinedTextField(value = priceLabel, onValueChange = { priceLabel = it }, label = { Text("Tarif affiché", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.weight(1f))
                }
                OutlinedTextField(value = profile, onValueChange = { profile = it }, label = { Text("Profil Hotspot", maxLines = 1, overflow = TextOverflow.Ellipsis) }, singleLine = true, modifier = Modifier.fillMaxWidth())

                Text("Format d'impression :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                Row(
                    modifier = Modifier.horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    VoucherTemplate.entries.forEach { t ->
                        FilterChip(
                            selected = template == t,
                            onClick = { template = t },
                            label = { Text(t.label, fontSize = 11.sp) }
                        )
                    }
                }

                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.clickable { pushToRouter = !pushToRouter }
                ) {
                    Checkbox(checked = pushToRouter, onCheckedChange = { pushToRouter = it })
                    Text("Créer les tickets sur le MikroTik via API", fontSize = 13.sp)
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val count = (countText.toIntOrNull() ?: 12).coerceIn(1, 100)
                    onGenerateAndPrint(prefix, count, uptime, profile, priceLabel, template, pushToRouter)
                },
                enabled = !isLoading
            ) {
                if (isLoading) {
                    CircularProgressIndicator(color = Color.White, modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text("Générer & Imprimer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Fermer") }
        }
    )
}
