package com.aesoltec.afrowebserv.ui.telemetry

import android.widget.Toast
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Security
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import com.aesoltec.afrowebserv.data.telemetry.FieldTelemetryHmacSigner
import com.aesoltec.afrowebserv.data.telemetry.FieldTelemetrySyncWorker
import com.aesoltec.afrowebserv.data.telemetry.FieldWebhookConfigStore
import com.aesoltec.afrowebserv.data.telemetry.WebhookSyncOutcome
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Composable
fun WebhookSyncConfigDialog(
    pendingCount: Int,
    onDismiss: () -> Unit,
    onSyncResultMessage: (message: String, isError: Boolean) -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val palette = LocalAfroPalette.current

    val initial = remember { FieldWebhookConfigStore.load(context) }
    var urlText by remember { mutableStateOf(initial.url) }
    var secretText by remember { mutableStateOf(initial.hmacSecret) }
    var bearerText by remember { mutableStateOf(initial.bearerToken) }
    var autoSyncEnabled by remember { mutableStateOf(initial.autoSyncEnabled) }
    var allowPrivateHost by remember { mutableStateOf(initial.allowPrivateHost) }
    var validationError by remember { mutableStateOf<String?>(null) }
    var isWorking by remember { mutableStateOf(false) }

    fun saveValidated(): Boolean {
        val urlErr = FieldTelemetryHmacSigner.validateHttpsWebhookUrl(
            rawUrl = urlText,
            allowPrivateHost = allowPrivateHost
        )
        if (urlErr != null) {
            validationError = urlErr
            return false
        }
        if (secretText.trim().length < 12) {
            validationError = "Le secret HMAC-SHA256 doit contenir au moins 12 caractères."
            return false
        }
        validationError = null
        FieldWebhookConfigStore.save(
            context = context,
            url = urlText,
            hmacSecret = secretText,
            bearerToken = bearerText,
            autoSyncEnabled = autoSyncEnabled,
            allowPrivateHost = allowPrivateHost
        )
        FieldTelemetrySyncWorker.schedulePeriodicSync(context, autoSyncEnabled)
        return true
    }

    AlertDialog(
        onDismissRequest = { if (!isWorking) onDismiss() },
        containerColor = palette.surface,
        title = {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Icon(Icons.Default.Security, contentDescription = null, tint = palette.primary)
                Text("Webhook HTTPS (HMAC-SHA256)", fontWeight = FontWeight.Bold, color = palette.textInk)
            }
        },
        text = {
            Column(
                modifier = Modifier.verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Text(
                    text = "L'URL et le secret HMAC sont chiffrés localement (AndroidKeyStore AES-256-GCM). Les mesures ne passent en SYNCED qu'après confirmation HTTP 200 ou 201.",
                    style = MaterialTheme.typography.bodySmall,
                    color = palette.textMuted
                )

                if (initial.lastSyncAtMs > 0L) {
                    val fmt = SimpleDateFormat("dd/MM HH:mm", Locale.getDefault()).format(Date(initial.lastSyncAtMs))
                    Surface(
                        color = palette.successContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = "Dernière synchro réussie : $fmt (${initial.lastSyncCount} mesure(s))",
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.success,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }
                if (initial.lastSyncError.isNotBlank()) {
                    Surface(
                        color = palette.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = initial.lastSyncError,
                            style = MaterialTheme.typography.labelSmall,
                            color = palette.error,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                OutlinedTextField(
                    value = urlText,
                    onValueChange = {
                        urlText = it
                        validationError = null
                    },
                    label = { Text("URL HTTPS du serveur NOC", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    placeholder = { Text("https://noc.exemple.org/api/telemetry", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth().testTag("input_webhook_url")
                )

                OutlinedTextField(
                    value = secretText,
                    onValueChange = {
                        secretText = it
                        validationError = null
                    },
                    label = { Text("Secret de signature HMAC-SHA256", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("input_webhook_hmac_secret")
                )

                OutlinedTextField(
                    value = bearerText,
                    onValueChange = { bearerText = it },
                    label = { Text("Jeton Bearer (optionnel)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    visualTransformation = PasswordVisualTransformation(),
                    modifier = Modifier.fillMaxWidth().testTag("input_webhook_bearer")
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Synchro auto arrière-plan", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = palette.textInk)
                        Text("WorkManager toutes les 30 min dès qu'un réseau est actif", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                    }
                    Switch(
                        checked = autoSyncEnabled,
                        onCheckedChange = { autoSyncEnabled = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = palette.primary, checkedThumbColor = palette.onPrimary),
                        modifier = Modifier.testTag("switch_webhook_autosync")
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Autoriser IP privée / VPN NOC", style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.SemiBold, color = palette.textInk)
                        Text("10.x / 172.16.x / 192.168.x en HTTPS uniquement", style = MaterialTheme.typography.labelSmall, color = palette.textMuted)
                    }
                    Switch(
                        checked = allowPrivateHost,
                        onCheckedChange = { allowPrivateHost = it },
                        colors = SwitchDefaults.colors(checkedTrackColor = palette.secondary, checkedThumbColor = palette.onPrimary),
                        modifier = Modifier.testTag("switch_webhook_allow_private")
                    )
                }

                if (validationError != null) {
                    Surface(
                        color = palette.errorContainer,
                        shape = RoundedCornerShape(8.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text(
                            text = validationError.orEmpty(),
                            style = MaterialTheme.typography.bodySmall,
                            color = palette.error,
                            modifier = Modifier.padding(8.dp)
                        )
                    }
                }

                if (initial.isConfigured) {
                    TextButton(
                        onClick = {
                            FieldWebhookConfigStore.clear(context)
                            FieldTelemetrySyncWorker.schedulePeriodicSync(context, false)
                            Toast.makeText(context, "Configuration Webhook supprimée.", Toast.LENGTH_SHORT).show()
                            onDismiss()
                        },
                        enabled = !isWorking,
                        modifier = Modifier.testTag("btn_webhook_clear")
                    ) {
                        Text("Supprimer la configuration", color = palette.error)
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (!saveValidated()) return@Button
                    isWorking = true
                    scope.launch {
                        val outcome = FieldTelemetrySyncWorker.syncPendingNow(context)
                        isWorking = false
                        when (outcome) {
                            is WebhookSyncOutcome.Success -> {
                                onSyncResultMessage("${outcome.syncedCount} mesure(s) synchronisée(s) via HTTPS (HTTP ${outcome.httpCode}).", false)
                                onDismiss()
                            }
                            is WebhookSyncOutcome.NothingPending -> {
                                Toast.makeText(context, "Configuration enregistrée. Aucune mesure PENDING.", Toast.LENGTH_SHORT).show()
                                onSyncResultMessage("Configuration HTTPS enregistrée (aucune mesure en attente).", false)
                                onDismiss()
                            }
                            is WebhookSyncOutcome.Failure -> {
                                if (outcome.retryable) {
                                    FieldTelemetrySyncWorker.enqueueImmediateSync(context)
                                }
                                validationError = outcome.message
                                onSyncResultMessage(outcome.message, true)
                            }
                        }
                    }
                },
                enabled = !isWorking,
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary, contentColor = palette.onPrimary),
                modifier = Modifier.testTag("btn_webhook_save_and_sync")
            ) {
                if (isWorking) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = palette.onPrimary)
                } else {
                    Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                }
                Spacer(modifier = Modifier.width(6.dp))
                Text(if (pendingCount > 0) "Envoyer ($pendingCount)" else "Enregistrer")
            }
        },
        dismissButton = {
            OutlinedButton(
                onClick = {
                    if (saveValidated()) {
                        Toast.makeText(context, "Configuration Webhook enregistrée.", Toast.LENGTH_SHORT).show()
                        onDismiss()
                    }
                },
                enabled = !isWorking,
                modifier = Modifier.testTag("btn_webhook_save_only")
            ) {
                Text("Sauver")
            }
        }
    )
}
