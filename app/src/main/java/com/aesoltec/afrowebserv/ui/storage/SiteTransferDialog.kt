package com.aesoltec.afrowebserv.ui.storage

import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.FileOpen
import androidx.compose.material.icons.filled.QrCode2
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.VerifiedUser
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.mikhmon.SiteTransferBundle
import com.aesoltec.afrowebserv.data.mikhmon.SiteTransferPayload
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Exports a single [MikhmonSite] as an encrypted `.afrosite` bundle (PBKDF2 210k + AES-256-GCM)
 * or a secret-free shareable `afrosite://v1?...` URI for offline technician handover.
 */
@Composable
fun SiteExportTransferDialog(
    site: MikhmonSite,
    pinnedTlsSha256: String,
    onDismiss: () -> Unit,
    onFeedback: (String) -> Unit
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val palette = LocalAfroPalette.current
    val scope = rememberCoroutineScope()

    var modeEncryptedFile by remember { mutableStateOf(true) }
    var passphrase by remember { mutableStateOf("") }
    var azimuth by remember { mutableStateOf("") }
    var vlans by remember { mutableStateOf("") }
    var notes by remember { mutableStateOf("") }
    var isWorking by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    val secretFreeUri = remember(site, pinnedTlsSha256, azimuth, vlans, notes) {
        val payload = SiteTransferBundle.fromSite(
            site = site,
            tlsPinSha256 = pinnedTlsSha256,
            referenceAzimuthDeg = azimuth,
            vlans = vlans,
            notes = notes,
            includePassword = false
        )
        SiteTransferBundle.toSecretFreeShareUri(payload)
    }

    AlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        containerColor = palette.surface,
        icon = {
            Icon(
                imageVector = if (modeEncryptedFile) Icons.Default.EnhancedEncryption else Icons.Default.QrCode2,
                contentDescription = null,
                tint = palette.primary
            )
        },
        title = {
            Text(
                text = "Transférer « ${site.name} »",
                fontWeight = FontWeight.Bold,
                color = palette.textInk
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = modeEncryptedFile,
                        onClick = {
                            modeEncryptedFile = true
                            errorText = null
                        },
                        label = { Text(".afrosite chiffré", fontSize = 12.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("chip_export_afrosite")
                    )
                    FilterChip(
                        selected = !modeEncryptedFile,
                        onClick = {
                            modeEncryptedFile = false
                            errorText = null
                        },
                        label = { Text("Lien sans secret", fontSize = 12.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("chip_export_secret_free")
                    )
                }

                Surface(
                    color = palette.surfaceVariant,
                    shape = RoundedCornerShape(10.dp),
                    border = BorderStroke(palette.cardBorderWidth, palette.outline),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        Text(
                            text = "${site.ip.ifBlank { "IP non définie" }}:${site.port} (${if (site.useTls || site.port == 8729) "api-ssl" else "api"})",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textInk
                        )
                        Text(
                            text = if (pinnedTlsSha256.isNotBlank()) {
                                "Empreinte TLS incluse : ${pinnedTlsSha256.take(16)}…"
                            } else {
                                "Aucune empreinte TLS épinglée pour ce routeur."
                            },
                            fontSize = 11.sp,
                            color = if (pinnedTlsSha256.isNotBlank()) palette.success else palette.textMuted
                        )
                    }
                }

                OutlinedTextField(
                    value = azimuth,
                    onValueChange = { azimuth = it },
                    label = { Text("Azimut de référence (optionnel, ex: 142°)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = vlans,
                    onValueChange = { vlans = it },
                    label = { Text("VLANs (optionnel, ex: 10, 20-mgmt)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                OutlinedTextField(
                    value = notes,
                    onValueChange = { notes = it },
                    label = { Text("Notes de pointage / site (optionnel)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    maxLines = 3,
                    modifier = Modifier.fillMaxWidth()
                )

                if (modeEncryptedFile) {
                    Text(
                        text = "Le bundle .afrosite contient les identifiants chiffrés (PBKDF2 210k + AES-256-GCM). Transmettez la phrase secrète par un autre canal.",
                        fontSize = 11.sp,
                        color = palette.textMuted
                    )
                    OutlinedTextField(
                        value = passphrase,
                        onValueChange = {
                            passphrase = it
                            errorText = null
                        },
                        label = { Text("Phrase secrète (min. ${SiteTransferBundle.MIN_PASSPHRASE_LENGTH} car.)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier
                            .fillMaxWidth()
                            .testTag("input_export_afrosite_passphrase")
                    )
                } else {
                    Text(
                        text = "Aucun mot de passe n'est inclus dans ce lien. Idéal pour SMS, QR thermique ou passage rapide sur pylône.",
                        fontSize = 11.sp,
                        color = palette.textMuted
                    )
                    Surface(
                        color = palette.surfaceVariant,
                        shape = RoundedCornerShape(10.dp),
                        border = BorderStroke(palette.cardBorderWidth, palette.outline),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = secretFreeUri,
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 10.sp,
                            color = palette.textInk,
                            modifier = Modifier.padding(10.dp)
                        )
                    }
                }

                errorText?.let { err ->
                    Text(err, fontSize = 12.sp, color = palette.error)
                }
            }
        },
        confirmButton = {
            if (modeEncryptedFile) {
                Button(
                    enabled = !isWorking && passphrase.length >= SiteTransferBundle.MIN_PASSPHRASE_LENGTH,
                    onClick = {
                        isWorking = true
                        errorText = null
                        scope.launch {
                            val result = withContext(Dispatchers.Default) {
                                val payload = SiteTransferBundle.fromSite(
                                    site = site,
                                    tlsPinSha256 = pinnedTlsSha256,
                                    referenceAzimuthDeg = azimuth,
                                    vlans = vlans,
                                    notes = notes,
                                    includePassword = true
                                )
                                SiteTransferBundle.sealBundle(payload, passphrase)
                                    .mapCatching { bytes ->
                                        SiteTransferBundle.buildShareBundleIntent(
                                            context = context,
                                            siteName = site.name,
                                            encryptedBytes = bytes
                                        ).getOrThrow()
                                    }
                            }
                            isWorking = false
                            result.onSuccess { shareIntent ->
                                context.startActivity(
                                    Intent.createChooser(shareIntent, "Partager ${SiteTransferBundle.safeBundleFileName(site.name)}")
                                )
                                onFeedback("Fiche site chiffrée ${SiteTransferBundle.safeBundleFileName(site.name)} prête au partage.")
                                onDismiss()
                            }.onFailure { err ->
                                errorText = err.message ?: "Échec du chiffrement."
                            }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_export_afrosite_share")
                ) {
                    Icon(Icons.Default.Share, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(if (isWorking) "Chiffrement…" else "Partager .afrosite")
                }
            } else {
                Button(
                    onClick = {
                        clipboard.setText(AnnotatedString(secretFreeUri))
                        onFeedback("Lien de site sans secret copié dans le presse-papiers.")
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_copy_secret_free_uri")
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copier le lien")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isWorking,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Fermer")
            }
        }
    )
}

/**
 * Imports a site handover from either an encrypted `.afrosite` file or a secret-free
 * `afrosite://v1?...` URI, previewing details and pre-pinning the SHA-256 TLS fingerprint.
 */
@Composable
fun SiteImportTransferDialog(
    onDismiss: () -> Unit,
    onImportConfirmed: (SiteTransferPayload, overridePassword: String?) -> Unit
) {
    val context = LocalContext.current
    val palette = LocalAfroPalette.current
    val scope = rememberCoroutineScope()

    var modeFile by remember { mutableStateOf(true) }
    var fileBytes by remember { mutableStateOf<ByteArray?>(null) }
    var fileName by remember { mutableStateOf("") }
    var passphrase by remember { mutableStateOf("") }
    var rawLink by remember { mutableStateOf("") }
    var overridePassword by remember { mutableStateOf("") }
    var previewPayload by remember { mutableStateOf<SiteTransferPayload?>(null) }
    var errorText by remember { mutableStateOf<String?>(null) }
    var isWorking by remember { mutableStateOf(false) }

    val openDocLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        scope.launch {
            val loaded = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { stream ->
                        stream.readBytes()
                    } ?: error("Impossible de lire le fichier sélectionné.")
                }
            }
            loaded.onSuccess { bytes ->
                if (bytes.size > SiteTransferBundle.MAX_BUNDLE_BYTES) {
                    errorText = "Fichier trop volumineux (max. 256 Ko)."
                    fileBytes = null
                } else {
                    fileBytes = bytes
                    fileName = uri.lastPathSegment?.substringAfterLast('/') ?: "fiche.afrosite"
                    previewPayload = null
                    errorText = null
                }
            }.onFailure { err ->
                errorText = err.message ?: "Lecture impossible."
            }
        }
    }

    AlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        containerColor = palette.surface,
        icon = { Icon(Icons.Default.FileOpen, contentDescription = null, tint = palette.primary) },
        title = {
            Text(
                text = "Importer une fiche site",
                fontWeight = FontWeight.Bold,
                color = palette.textInk
            )
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    FilterChip(
                        selected = modeFile,
                        onClick = {
                            modeFile = true
                            previewPayload = null
                            errorText = null
                        },
                        label = { Text("Fichier .afrosite", fontSize = 12.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("chip_import_afrosite")
                    )
                    FilterChip(
                        selected = !modeFile,
                        onClick = {
                            modeFile = false
                            previewPayload = null
                            errorText = null
                        },
                        label = { Text("Lien afrosite://", fontSize = 12.sp) },
                        modifier = Modifier
                            .weight(1f)
                            .heightIn(min = 48.dp)
                            .testTag("chip_import_link")
                    )
                }

                if (previewPayload == null) {
                    if (modeFile) {
                        OutlinedButton(
                            onClick = { openDocLauncher.launch(arrayOf("*/*")) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .testTag("btn_pick_afrosite_file")
                        ) {
                            Icon(Icons.Default.FileOpen, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text(if (fileBytes == null) "Choisir un fichier .afrosite" else "Fichier : $fileName")
                        }
                        OutlinedTextField(
                            value = passphrase,
                            onValueChange = {
                                passphrase = it
                                errorText = null
                            },
                            label = { Text("Phrase secrète", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_import_afrosite_passphrase")
                        )
                    } else {
                        OutlinedTextField(
                            value = rawLink,
                            onValueChange = {
                                rawLink = it
                                errorText = null
                            },
                            label = { Text("Coller le lien afrosite://v1?...", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            minLines = 3,
                            maxLines = 5,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_import_afrosite_link")
                        )
                    }
                } else {
                    val p = previewPayload!!
                    Surface(
                        color = palette.primaryContainer.copy(alpha = 0.45f),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(palette.cardBorderWidth, palette.primary.copy(alpha = 0.4f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Icon(Icons.Default.VerifiedUser, contentDescription = null, tint = palette.primary, modifier = Modifier.size(18.dp))
                                Spacer(Modifier.width(6.dp))
                                Text(p.name, fontWeight = FontWeight.Bold, color = palette.textInk)
                            }
                            Text(
                                text = "${p.ip.ifBlank { "IP vide" }}:${p.port} · ${if (p.useTls) "API-SSL" else "API"} · user=${p.user}",
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 12.sp,
                                color = palette.textInk
                            )
                            if (p.hasValidTlsPin) {
                                Text(
                                    text = "TLS SHA-256 à pré-épingler : ${p.tlsPinSha256.take(16)}…",
                                    fontSize = 11.sp,
                                    color = palette.success
                                )
                            }
                            if (p.referenceAzimuthDeg.isNotBlank() || p.vlans.isNotBlank()) {
                                Text(
                                    text = listOfNotNull(
                                        p.referenceAzimuthDeg.takeIf { it.isNotBlank() }?.let { "Azimut : $it" },
                                        p.vlans.takeIf { it.isNotBlank() }?.let { "VLANs : $it" }
                                    ).joinToString(" · "),
                                    fontSize = 11.sp,
                                    color = palette.textMuted
                                )
                            }
                            if (p.notes.isNotBlank()) {
                                Text(p.notes, fontSize = 11.sp, color = palette.textMuted)
                            }
                        }
                    }

                    if (p.pass.isEmpty()) {
                        OutlinedTextField(
                            value = overridePassword,
                            onValueChange = { overridePassword = it },
                            label = { Text("Mot de passe routeur (optionnel)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            visualTransformation = PasswordVisualTransformation(),
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        Text(
                            text = "Mot de passe inclus et vérifié depuis le bundle chiffré.",
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.success
                        )
                    }
                }

                errorText?.let { err ->
                    Text(err, fontSize = 12.sp, color = palette.error)
                }
            }
        },
        confirmButton = {
            if (previewPayload == null) {
                Button(
                    enabled = !isWorking && if (modeFile) fileBytes != null && passphrase.isNotEmpty() else rawLink.isNotBlank(),
                    onClick = {
                        isWorking = true
                        errorText = null
                        scope.launch {
                            val result = withContext(Dispatchers.Default) {
                                if (modeFile) {
                                    SiteTransferBundle.openBundle(fileBytes!!, passphrase)
                                } else {
                                    SiteTransferBundle.parseSecretFreeShareUri(rawLink)
                                }
                            }
                            isWorking = false
                            result.onSuccess { previewPayload = it }
                                .onFailure { err -> errorText = err.message ?: "Validation échouée." }
                        }
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_decode_afrosite")
                ) {
                    Text(if (isWorking) "Vérification…" else if (modeFile) "Déchiffrer" else "Analyser")
                }
            } else {
                Button(
                    onClick = {
                        val p = previewPayload!!
                        onImportConfirmed(p, overridePassword.takeIf { it.isNotEmpty() })
                        onDismiss()
                    },
                    colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                    modifier = Modifier
                        .heightIn(min = 48.dp)
                        .testTag("btn_confirm_import_afrosite")
                ) {
                    Text("Importer & épingler")
                }
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isWorking,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Annuler")
            }
        }
    )
}
