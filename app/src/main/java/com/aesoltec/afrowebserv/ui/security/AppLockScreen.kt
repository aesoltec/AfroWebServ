package com.aesoltec.afrowebserv.ui.security

import android.app.Activity
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Fingerprint
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.security.AppLockManager
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun AppLockOverlay(
    onUnlocked: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var pinInput by remember { mutableStateOf("") }
    var isVerifying by remember { mutableStateOf(false) }
    var errorMsg by remember { mutableStateOf<String?>(null) }
    var lockoutSec by remember { mutableLongStateOf(AppLockManager.getRemainingLockoutSeconds(context)) }
    val bioEnabled = remember { AppLockManager.isBiometricEnabled(context) }

    LaunchedEffect(lockoutSec) {
        while (lockoutSec > 0L) {
            delay(1000L)
            lockoutSec = AppLockManager.getRemainingLockoutSeconds(context)
        }
    }

    LaunchedEffect(Unit) {
        if (bioEnabled && context is Activity && lockoutSec <= 0L) {
            AppLockManager.showBiometricPrompt(
                activity = context,
                onSuccess = {
                    AppLockManager.resetFailedAttempts(context)
                    onUnlocked()
                },
                onError = { errorMsg = it }
            )
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(AfroGreenPrimary)
            .padding(24.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Card(
            shape = RoundedCornerShape(24.dp),
            colors = CardDefaults.cardColors(containerColor = Color.White),
            modifier = Modifier.fillMaxWidth()
        ) {
            Column(
                modifier = Modifier.padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Icon(Icons.Default.Lock, contentDescription = null, tint = AfroGreenPrimary, modifier = Modifier.size(48.dp))
                Text("AfroWebServ verrouillé", style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, color = AfroTextInk)
                Text("Protège vos routeurs, Mikhmon et le coffre-fort .aws", fontSize = 12.sp, color = AfroTextMuted)

                OutlinedTextField(
                    value = pinInput,
                    onValueChange = {
                        if (it.length <= 6) {
                            pinInput = it.filter { ch -> ch.isDigit() }
                            errorMsg = null
                        }
                    },
                    label = { Text("Code PIN", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    enabled = lockoutSec <= 0L,
                    modifier = Modifier.fillMaxWidth().testTag("applock_pin_input")
                )

                if (lockoutSec > 0L) {
                    Text(
                        "Trop de tentatives. Réessayez dans ${lockoutSec}s.",
                        fontSize = 12.sp,
                        color = AfroError,
                        fontWeight = FontWeight.SemiBold
                    )
                } else if (errorMsg != null) {
                    Text(errorMsg ?: "", fontSize = 12.sp, color = AfroError)
                }

                Button(
                    onClick = {
                        if (isVerifying) return@Button
                        isVerifying = true
                        val entered = pinInput
                        scope.launch {
                            val ok = withContext(Dispatchers.Default) {
                                AppLockManager.verifyPin(context, entered)
                            }
                            isVerifying = false
                            if (ok) {
                                onUnlocked()
                            } else {
                                lockoutSec = AppLockManager.getRemainingLockoutSeconds(context)
                                val tries = AppLockManager.getFailedAttempts(context)
                                errorMsg = if (lockoutSec > 0L) {
                                    "Verrouillage temporaire ($lockoutSec s)"
                                } else {
                                    "Code PIN incorrect ($tries/5)"
                                }
                                pinInput = ""
                            }
                        }
                    },
                    enabled = lockoutSec <= 0L && pinInput.length >= 4 && !isVerifying,
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("applock_unlock_button")
                ) {
                    if (isVerifying) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = Color.White)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Vérification…", fontWeight = FontWeight.Bold)
                    } else {
                        Text("Déverrouiller", fontWeight = FontWeight.Bold)
                    }
                }

                if (bioEnabled && context is Activity) {
                    OutlinedButton(
                        onClick = {
                            AppLockManager.showBiometricPrompt(
                                activity = context,
                                onSuccess = {
                                    AppLockManager.resetFailedAttempts(context)
                                    onUnlocked()
                                },
                                onError = { errorMsg = it }
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp).testTag("applock_bio_button")
                    ) {
                        Icon(Icons.Default.Fingerprint, contentDescription = null, modifier = Modifier.size(20.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Utiliser l'empreinte digitale")
                    }
                }
            }
        }
    }
}

@Composable
fun SecurityLockSettingsDialog(
    onDismiss: () -> Unit
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var enabled by remember { mutableStateOf(AppLockManager.isLockEnabled(context)) }
    var bio by remember { mutableStateOf(AppLockManager.isBiometricEnabled(context)) }
    var newPin by remember { mutableStateOf("") }
    var isSaving by remember { mutableStateOf(false) }
    var feedback by remember { mutableStateOf<String?>(null) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Verrouillage Biométrique / PIN") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    if (enabled) "Protection active." else "Définissez un code PIN (4 à 6 chiffres) pour sécuriser l'application.",
                    fontSize = 12.sp,
                    color = AfroTextMuted
                )
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Empreinte digitale", fontWeight = FontWeight.SemiBold, color = AfroTextInk)
                    Switch(checked = bio, onCheckedChange = {
                        bio = it
                        AppLockManager.setBiometricEnabled(context, it)
                    })
                }
                OutlinedTextField(
                    value = newPin,
                    onValueChange = { if (it.length <= 6) newPin = it.filter { c -> c.isDigit() } },
                    label = { Text(if (enabled) "Nouveau PIN (optionnel)" else "Choisir un code PIN (4-6 chiffres)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    visualTransformation = PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.NumberPassword),
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                if (feedback != null) {
                    Text(feedback ?: "", fontSize = 12.sp, color = AfroError)
                }
            }
        },
        confirmButton = {
            Button(
                enabled = !isSaving,
                onClick = {
                    if (newPin.length >= 4) {
                        isSaving = true
                        val pinToSave = newPin
                        val bioToSave = bio
                        scope.launch {
                            withContext(Dispatchers.Default) {
                                AppLockManager.setPinAndEnable(context, pinToSave, bioToSave)
                            }
                            isSaving = false
                            enabled = true
                            onDismiss()
                        }
                    } else if (enabled) {
                        AppLockManager.setBiometricEnabled(context, bio)
                        onDismiss()
                    } else {
                        feedback = "Le PIN doit contenir au moins 4 chiffres."
                    }
                },
                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary)
            ) {
                Text(if (isSaving) "Enregistrement…" else "Enregistrer")
            }
        },
        dismissButton = {
            Row {
                if (enabled) {
                    TextButton(onClick = {
                        AppLockManager.disableLock(context)
                        onDismiss()
                    }) { Text("Désactiver", color = AfroError) }
                }
                TextButton(onClick = onDismiss) { Text("Fermer") }
            }
        }
    )
}
