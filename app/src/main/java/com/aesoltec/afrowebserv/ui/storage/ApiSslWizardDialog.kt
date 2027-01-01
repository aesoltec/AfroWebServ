package com.aesoltec.afrowebserv.ui.storage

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
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.EnhancedEncryption
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonRepository
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.ApiSslProvisioner
import com.aesoltec.afrowebserv.data.routeros.ApiSslStatus
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import com.aesoltec.afrowebserv.ui.theme.LocalAfroPalette
import kotlinx.coroutines.launch

/**
 * Guided 1-click wizard to enable RouterOS `api-ssl` (TLS 8729), restrict plaintext `api` (8728),
 * explicitly pin the live SHA-256 certificate fingerprint, and switch the local profile to TLS.
 */
@Composable
fun ApiSslWizardDialog(
    site: MikhmonSite,
    onDismiss: () -> Unit,
    onProvisioned: (message: String) -> Unit
) {
    val context = LocalContext.current
    val palette = LocalAfroPalette.current
    val scope = rememberCoroutineScope()
    val repository = remember(context) { MikhmonRepository(context) }

    var isInspecting by remember { mutableStateOf(true) }
    var status by remember { mutableStateOf<ApiSslStatus?>(null) }
    var createNewCert by remember { mutableStateOf(true) }
    var certName by remember { mutableStateOf(ApiSslProvisioner.DEFAULT_CERT_NAME) }
    var restrictPlaintextApi by remember { mutableStateOf(true) }
    var allowedSubnet by remember { mutableStateOf(ApiSslProvisioner.DEFAULT_LAN_SUBNET) }
    var isProvisioning by remember { mutableStateOf(false) }
    var errorText by remember { mutableStateOf<String?>(null) }

    LaunchedEffect(site.id) {
        isInspecting = true
        val probed = ApiSslProvisioner.inspectRouter(site)
        status = probed
        if (probed.reachable && probed.existingCertificates.isNotEmpty()) {
            createNewCert = false
            certName = probed.existingCertificates.first()
        }
        isInspecting = false
    }

    val previewCli = remember(certName, createNewCert, restrictPlaintextApi, allowedSubnet) {
        ApiSslProvisioner.buildEnableApiSslScript(
            certName = certName,
            createNewCert = createNewCert,
            restrictPlaintextApi = restrictPlaintextApi,
            allowedPlaintextSubnet = allowedSubnet
        )
    }

    val subnetValid = !restrictPlaintextApi || ApiSslProvisioner.isValidCidr(allowedSubnet)

    AlertDialog(
        onDismissRequest = { if (!isProvisioning) onDismiss() },
        containerColor = palette.surface,
        icon = { Icon(Icons.Default.Security, contentDescription = null, tint = palette.primary) },
        title = {
            Text(
                text = "Assistant api-ssl · ${site.name}",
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
                if (isInspecting) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        modifier = Modifier.padding(vertical = 8.dp)
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp, color = palette.primary)
                        Text("Inspection des certificats et services sur ${site.ip}…", fontSize = 12.sp, color = palette.textMuted)
                    }
                } else {
                    val s = status
                    if (s == null || !s.reachable) {
                        Surface(
                            color = palette.errorContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(Icons.Default.WarningAmber, contentDescription = null, tint = palette.error, modifier = Modifier.size(18.dp))
                                Text(
                                    text = s?.errorMessage ?: "Routeur injoignable. Vérifiez le réseau et les identifiants.",
                                    fontSize = 12.sp,
                                    color = palette.error
                                )
                            }
                        }
                    } else {
                        Surface(
                            color = if (s.apiSslEnabled) palette.successContainer else palette.infoContainer,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Row(
                                modifier = Modifier.padding(10.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                Icon(
                                    imageVector = if (s.apiSslEnabled) Icons.Default.CheckCircle else Icons.Default.EnhancedEncryption,
                                    contentDescription = null,
                                    tint = if (s.apiSslEnabled) palette.success else palette.info,
                                    modifier = Modifier.size(18.dp)
                                )
                                Text(
                                    text = if (s.apiSslEnabled) {
                                        "api-ssl déjà actif (port ${s.apiSslPort}, cert : ${s.apiSslCertificate.ifBlank { "non défini" }})."
                                    } else {
                                        "api-ssl désactivé. ${s.existingCertificates.size} certificat(s) valide(s) détecté(s)."
                                    },
                                    fontSize = 12.sp,
                                    color = palette.textInk
                                )
                            }
                        }

                        if (s.existingCertificates.isNotEmpty()) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                FilterChip(
                                    selected = !createNewCert,
                                    onClick = {
                                        createNewCert = false
                                        certName = s.existingCertificates.first()
                                    },
                                    label = { Text("Certificat existant", fontSize = 11.sp) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                )
                                FilterChip(
                                    selected = createNewCert,
                                    onClick = {
                                        createNewCert = true
                                        certName = ApiSslProvisioner.DEFAULT_CERT_NAME
                                    },
                                    label = { Text("Créer nouveau", fontSize = 11.sp) },
                                    modifier = Modifier
                                        .weight(1f)
                                        .heightIn(min = 48.dp)
                                )
                            }
                        }

                        OutlinedTextField(
                            value = certName,
                            onValueChange = { certName = it },
                            label = { Text("Nom du certificat RouterOS", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                            singleLine = true,
                            modifier = Modifier
                                .fillMaxWidth()
                                .testTag("input_apissl_cert_name")
                        )

                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Checkbox(
                                checked = restrictPlaintextApi,
                                onCheckedChange = { restrictPlaintextApi = it },
                                modifier = Modifier.testTag("chk_restrict_plaintext_api")
                            )
                            Text(
                                text = "Restreindre api (8728 en clair) au LAN/VPN",
                                fontSize = 12.sp,
                                color = palette.textInk,
                                modifier = Modifier.weight(1f)
                            )
                        }

                        if (restrictPlaintextApi) {
                            OutlinedTextField(
                                value = allowedSubnet,
                                onValueChange = { allowedSubnet = it },
                                label = { Text("Sous-réseau autorisé (CIDR)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                                isError = !subnetValid,
                                supportingText = if (!subnetValid) {
                                    { Text("Format attendu : 192.168.88.0/24") }
                                } else null,
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth()
                            )
                        }

                        Text(
                            text = "Aperçu des commandes RouterOS :",
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = palette.textMuted
                        )
                        Surface(
                            color = palette.surfaceVariant,
                            shape = RoundedCornerShape(10.dp),
                            border = BorderStroke(palette.cardBorderWidth, palette.outline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Text(
                                text = previewCli,
                                fontFamily = JetBrainsMonoFontFamily,
                                fontSize = 10.sp,
                                color = palette.textInk,
                                lineHeight = 14.sp,
                                modifier = Modifier.padding(10.dp)
                            )
                        }
                    }
                }

                errorText?.let { err ->
                    Text(err, fontSize = 12.sp, color = palette.error)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isInspecting && !isProvisioning && status?.reachable == true && subnetValid,
                onClick = {
                    isProvisioning = true
                    errorText = null
                    scope.launch {
                        val res = ApiSslProvisioner.provisionAndPin(
                            site = site,
                            repository = repository,
                            certName = certName,
                            createNewCert = createNewCert,
                            restrictPlaintextApi = restrictPlaintextApi,
                            allowedPlaintextSubnet = allowedSubnet
                        )
                        isProvisioning = false
                        if (res.success) {
                            onProvisioned(res.message)
                            onDismiss()
                        } else {
                            errorText = res.message
                        }
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = palette.primary),
                modifier = Modifier
                    .heightIn(min = 48.dp)
                    .testTag("btn_confirm_apissl_provision")
            ) {
                Icon(Icons.Default.EnhancedEncryption, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(6.dp))
                Text(if (isProvisioning) "Activation…" else "Activer & Épingler")
            }
        },
        dismissButton = {
            TextButton(
                onClick = onDismiss,
                enabled = !isProvisioning,
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Fermer")
            }
        }
    )
}
