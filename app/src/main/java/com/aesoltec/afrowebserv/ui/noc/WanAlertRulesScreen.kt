package com.aesoltec.afrowebserv.ui.noc

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DoneAll
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.NotificationsActive
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Tab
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.WanAlertEvent
import com.aesoltec.afrowebserv.data.routeros.WanAlertRule
import com.aesoltec.afrowebserv.data.routeros.WanAlertStore
import com.aesoltec.afrowebserv.data.routeros.WanAlertTriggerType
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroError
import com.aesoltec.afrowebserv.ui.theme.AfroErrorContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenContainer
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroInfoContainer
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroSuccess
import com.aesoltec.afrowebserv.ui.theme.AfroSuccessContainer
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import com.aesoltec.afrowebserv.ui.theme.AfroWarningBg
import com.aesoltec.afrowebserv.ui.theme.AfroWarningText
import com.aesoltec.afrowebserv.ui.theme.JetBrainsMonoFontFamily
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun WanAlertRulesScreen(
    site: MikhmonSite,
    onNavigateBack: () -> Unit,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current

    var selectedTab by remember { mutableIntStateOf(0) }
    var rules by remember { mutableStateOf(WanAlertStore.getRules(context)) }
    var events by remember { mutableStateOf(WanAlertStore.getEvents(context)) }
    var editingRule by remember { mutableStateOf<WanAlertRule?>(null) }
    var showRuleDialog by remember { mutableStateOf(false) }

    var hasNotifPermission by remember {
        mutableStateOf(
            Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasNotifPermission = granted
    }

    fun persistRules(updated: List<WanAlertRule>) {
        rules = updated
        WanAlertStore.saveRules(context, updated)
    }

    fun reloadEvents() {
        events = WanAlertStore.getEvents(context)
    }

    val unreadCount = events.count { !it.acknowledged }

    Scaffold(
        containerColor = AfroBackground,
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Règles d'Alerte & Failover", style = MaterialTheme.typography.titleLarge, color = Color.White, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        Text(
                            text = if (site.ip.isNotBlank()) "${site.name} (${site.ip})" else "Notifications automatiques Multi-WAN",
                            fontFamily = JetBrainsMonoFontFamily,
                            fontSize = 11.sp,
                            color = Color.White.copy(alpha = 0.85f), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("btn_alerts_back")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour", tint = Color.White)
                    }
                },
                actions = {
                    IconButton(
                        onClick = {
                            editingRule = null
                            showRuleDialog = true
                        },
                        modifier = Modifier.testTag("btn_alerts_add_rule")
                    ) {
                        Icon(Icons.Default.Add, contentDescription = "Nouvelle règle d'alerte", tint = Color.White)
                    }
                    IconButton(
                        onClick = {
                            persistRules(WanAlertStore.defaultRules())
                            Toast.makeText(context, "Règles par défaut restaurées", Toast.LENGTH_SHORT).show()
                        },
                        modifier = Modifier.testTag("btn_alerts_reset")
                    ) {
                        Icon(Icons.Default.RestartAlt, contentDescription = "Réinitialiser les règles", tint = Color.White)
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = AfroGreenPrimary,
                    titleContentColor = Color.White,
                    navigationIconContentColor = Color.White
                )
            )
        },
        modifier = modifier.testTag("wan_alert_rules_screen")
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
        ) {
            PrimaryTabRow(
                selectedTabIndex = selectedTab,
                containerColor = Color.White,
                contentColor = AfroGreenPrimary
            ) {
                Tab(
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    text = {
                        Text(
                            "Règles (${rules.size})",
                            fontWeight = if (selectedTab == 0) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTab == 0) AfroGreenPrimary else AfroTextMuted
                        )
                    }
                )
                Tab(
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    text = {
                        Text(
                            if (unreadCount > 0) "Historique ($unreadCount non lu)" else "Historique (${events.size})",
                            fontWeight = if (selectedTab == 1) FontWeight.Bold else FontWeight.Medium,
                            color = if (selectedTab == 1) AfroGreenPrimary else AfroTextMuted
                        )
                    }
                )
            }

            if (selectedTab == 0) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    if (!hasNotifPermission && Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                        item {
                            Card(
                                colors = CardDefaults.cardColors(containerColor = AfroWarningBg),
                                shape = RoundedCornerShape(14.dp),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    Icon(Icons.Default.Warning, contentDescription = null, tint = AfroWarningText)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Permission Notifications requise", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroWarningText)
                                        Text("Autorisez les notifications Android pour recevoir les alertes failover même en arrière-plan.", fontSize = 11.sp, color = AfroTextInk)
                                    }
                                    Button(
                                        onClick = { permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS) },
                                        colors = ButtonDefaults.buttonColors(containerColor = AfroWarningText),
                                        modifier = Modifier.heightIn(min = 48.dp)
                                    ) {
                                        Text("Autoriser")
                                    }
                                }
                            }
                        }
                    }

                    item {
                        Card(
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.cardColors(containerColor = Color.White),
                            border = BorderStroke(1.dp, AfroOutline),
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                    Icon(Icons.Default.NotificationsActive, contentDescription = null, tint = AfroGreenPrimary)
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text("Déclenchement & Test Automatique", style = MaterialTheme.typography.titleMedium, color = AfroTextInk)
                                        Text("Vérifiez instantanément la réception des notifications lors d'une coupure WAN Principal -> Backup.", fontSize = 12.sp, color = AfroTextMuted)
                                    }
                                }
                                Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                                    Button(
                                        onClick = {
                                            val ts = SimpleDateFormat("HH:mm:ss", Locale.ROOT).format(Date())
                                            val title = "Test Failover : WAN1 coupé -> WAN2 actif"
                                            val body = "Simulation : Bascule automatique vers le lien de secours effectuée à $ts."
                                            WanAlertStore.showSystemNotification(
                                                context = context,
                                                title = title,
                                                body = body,
                                                highPriority = true
                                            )
                                            WanAlertStore.pushEvent(
                                                context,
                                                WanAlertEvent(
                                                    id = UUID.randomUUID().toString(),
                                                    timestamp = ts,
                                                    ruleName = "Test Notification Failover",
                                                    wanName = "WAN1",
                                                    severity = "CRITICAL",
                                                    message = body
                                                )
                                            )
                                            reloadEvents()
                                            Toast.makeText(context, "Notification failover envoyée", Toast.LENGTH_SHORT).show()
                                        },
                                        colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("btn_test_failover_notif")
                                    ) {
                                        Icon(Icons.Default.Notifications, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Tester Notification", fontWeight = FontWeight.Bold)
                                    }

                                    OutlinedButton(
                                        onClick = {
                                            editingRule = null
                                            showRuleDialog = true
                                        },
                                        shape = RoundedCornerShape(12.dp),
                                        modifier = Modifier
                                            .weight(1f)
                                            .heightIn(min = 48.dp)
                                            .testTag("btn_new_alert_rule")
                                    ) {
                                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                                        Spacer(modifier = Modifier.width(4.dp))
                                        Text("Nouvelle Règle")
                                    }
                                }
                            }
                        }
                    }

                    items(rules.size, key = { rules[it].id }) { idx ->
                        val rule = rules[idx]
                        WanAlertRuleCard(
                            rule = rule,
                            onToggle = { enabled ->
                                persistRules(rules.toMutableList().apply { set(idx, rule.copy(enabled = enabled)) })
                            },
                            onEdit = {
                                editingRule = rule
                                showRuleDialog = true
                            },
                            onDelete = {
                                persistRules(rules.filterNot { it.id == rule.id })
                            }
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(14.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    item {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            OutlinedButton(
                                onClick = {
                                    WanAlertStore.acknowledgeAll(context)
                                    reloadEvents()
                                },
                                enabled = events.any { !it.acknowledged },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_ack_all_alerts")
                            ) {
                                Icon(Icons.Default.DoneAll, contentDescription = null, modifier = Modifier.size(18.dp))
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Tout acquitter")
                            }
                            OutlinedButton(
                                onClick = {
                                    WanAlertStore.clearEvents(context)
                                    reloadEvents()
                                },
                                enabled = events.isNotEmpty(),
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("btn_clear_all_alerts")
                            ) {
                                Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp), tint = AfroError)
                                Spacer(modifier = Modifier.width(6.dp))
                                Text("Effacer", color = AfroError)
                            }
                        }
                    }

                    if (events.isEmpty()) {
                        item {
                            Card(
                                shape = RoundedCornerShape(16.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(24.dp),
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(8.dp)
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = AfroSuccess, modifier = Modifier.size(36.dp))
                                    Text("Aucune alerte Multi-WAN enregistrée", fontWeight = FontWeight.Bold, color = AfroTextInk)
                                    Text(
                                        "Les bascules failover, latences excessives et rétablissements WAN apparaîtront ici automatiquement.",
                                        fontSize = 12.sp,
                                        color = AfroTextMuted
                                    )
                                }
                            }
                        }
                    } else {
                        items(events.size, key = { events[it].id }) { idx ->
                            val ev = events[idx]
                            val (bg, fg) = when (ev.severity) {
                                "CRITICAL" -> AfroErrorContainer to AfroError
                                "WARNING" -> AfroWarningBg to AfroWarningText
                                else -> AfroSuccessContainer to AfroSuccess
                            }
                            Card(
                                shape = RoundedCornerShape(14.dp),
                                colors = CardDefaults.cardColors(containerColor = Color.White),
                                border = BorderStroke(1.dp, if (!ev.acknowledged) fg.copy(alpha = 0.6f) else AfroOutline),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        horizontalArrangement = Arrangement.SpaceBetween,
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
                                            Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
                                                Text(
                                                    text = "${ev.severity} · ${ev.wanName}",
                                                    fontWeight = FontWeight.Bold,
                                                    fontSize = 11.sp,
                                                    color = fg,
                                                    modifier = Modifier.padding(horizontal = 8.dp, vertical = 3.dp)
                                                )
                                            }
                                            if (!ev.acknowledged) {
                                                Surface(color = AfroInfoContainer, shape = RoundedCornerShape(8.dp)) {
                                                    Text(
                                                        "Nouveau",
                                                        fontWeight = FontWeight.Bold,
                                                        fontSize = 10.sp,
                                                        color = AfroInfo,
                                                        modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                                    )
                                                }
                                            }
                                        }
                                        Text(ev.timestamp, fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp, color = AfroTextMuted)
                                    }
                                    Text(ev.ruleName, fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk)
                                    Text(ev.message, fontSize = 12.sp, color = AfroTextMuted)
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    if (showRuleDialog) {
        RuleEditorDialog(
            initial = editingRule,
            onDismiss = { showRuleDialog = false },
            onSave = { savedRule ->
                val updated = if (editingRule == null) {
                    rules + savedRule
                } else {
                    rules.map { if (it.id == savedRule.id) savedRule else it }
                }
                persistRules(updated)
                showRuleDialog = false
                Toast.makeText(context, "Règle enregistrée", Toast.LENGTH_SHORT).show()
            }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WanAlertRuleCard(
    rule: WanAlertRule,
    onToggle: (Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = if (rule.enabled) Color.White else Color(0xFFF6F8F7)),
        border = BorderStroke(1.dp, if (rule.enabled) AfroGreenPrimary.copy(alpha = 0.35f) else AfroOutline),
        modifier = Modifier
            .fillMaxWidth()
            .testTag("alert_rule_${rule.id}")
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(rule.name, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
                    Text(rule.triggerType.label, fontSize = 12.sp, color = AfroGreenPrimary, fontWeight = FontWeight.Medium)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onEdit, modifier = Modifier.testTag("btn_edit_rule_${rule.id}")) {
                        Icon(Icons.Default.Edit, contentDescription = "Modifier la règle", tint = AfroInfo, modifier = Modifier.size(20.dp))
                    }
                    IconButton(onClick = onDelete, modifier = Modifier.testTag("btn_delete_rule_${rule.id}")) {
                        Icon(Icons.Default.Delete, contentDescription = "Supprimer la règle", tint = AfroError, modifier = Modifier.size(20.dp))
                    }
                    Switch(
                        checked = rule.enabled,
                        onCheckedChange = onToggle,
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = AfroGreenPrimary)
                    )
                }
            }

            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                RuleBadge("Cible : ${rule.targetWanName}", AfroInfoContainer, AfroInfo)
                RuleBadge("Seuil : ${rule.thresholdValue} ${rule.triggerType.unit}", AfroGreenContainer, AfroGreenPrimary)
                RuleBadge("Cooldown : ${rule.cooldownSec}s", AfroBackground, AfroTextMuted)
                if (rule.sendAndroidNotification) {
                    RuleBadge(
                        if (rule.highPrioritySoundVibrate) "Notif + Son/Vibreur" else "Notif Silencieuse",
                        AfroSuccessContainer,
                        AfroSuccess
                    )
                }
                if (rule.sendRouterOsLog) {
                    RuleBadge("Log MikroTik", AfroWarningBg, AfroWarningText)
                }
                if (rule.sendWebhook && rule.webhookUrl.isNotBlank()) {
                    RuleBadge("Webhook JSON", AfroInfoContainer, AfroInfo)
                }
            }
        }
    }
}

@Composable
private fun RuleBadge(text: String, bg: Color, fg: Color) {
    Surface(color = bg, shape = RoundedCornerShape(8.dp)) {
        Text(
            text = text,
            fontSize = 11.sp,
            fontWeight = FontWeight.SemiBold,
            color = fg,
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RuleEditorDialog(
    initial: WanAlertRule?,
    onDismiss: () -> Unit,
    onSave: (WanAlertRule) -> Unit
) {
    var name by remember { mutableStateOf(initial?.name ?: "Alerte Failover Personnalisée") }
    var triggerType by remember { mutableStateOf(initial?.triggerType ?: WanAlertTriggerType.PRIMARY_WAN_DOWN_FAILOVER) }
    var targetWan by remember { mutableStateOf(initial?.targetWanName ?: "WAN1") }
    var thresholdStr by remember { mutableStateOf((initial?.thresholdValue ?: triggerType.defaultThreshold).toString()) }
    var cooldownStr by remember { mutableStateOf((initial?.cooldownSec ?: 60).toString()) }
    var sendAndroid by remember { mutableStateOf(initial?.sendAndroidNotification ?: true) }
    var highPriority by remember { mutableStateOf(initial?.highPrioritySoundVibrate ?: true) }
    var sendRosLog by remember { mutableStateOf(initial?.sendRouterOsLog ?: true) }
    var sendWebhook by remember { mutableStateOf(initial?.sendWebhook ?: false) }
    var webhookUrl by remember { mutableStateOf(initial?.webhookUrl ?: "") }

    val targets = listOf("ALL", "WAN1", "WAN2", "WAN3", "WAN4")

    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(
                if (initial == null) "Nouvelle Règle d'Alerte" else "Modifier la Règle",
                style = MaterialTheme.typography.titleLarge
            )
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Nom de la règle", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )

                Text("Condition de déclenchement :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    WanAlertTriggerType.entries.forEach { t ->
                        FilterChip(
                            selected = triggerType == t,
                            onClick = {
                                triggerType = t
                                if (initial == null) thresholdStr = t.defaultThreshold.toString()
                            },
                            label = { Text(t.label, fontSize = 11.sp) },
                            colors = FilterChipDefaults.filterChipColors(
                                selectedContainerColor = AfroGreenContainer,
                                selectedLabelColor = AfroGreenPrimary
                            )
                        )
                    }
                }

                Text("Interface WAN ciblée :", style = MaterialTheme.typography.labelMedium, color = AfroTextMuted)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    targets.forEach { w ->
                        FilterChip(
                            selected = targetWan == w,
                            onClick = { targetWan = w },
                            label = { Text(w, fontSize = 11.sp) }
                        )
                    }
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = thresholdStr,
                        onValueChange = { thresholdStr = it },
                        label = { Text("Seuil (${triggerType.unit})", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                    OutlinedTextField(
                        value = cooldownStr,
                        onValueChange = { cooldownStr = it },
                        label = { Text("Cooldown (s)", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                        modifier = Modifier.weight(1f)
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Notification système Android", fontSize = 13.sp, color = AfroTextInk)
                    Switch(checked = sendAndroid, onCheckedChange = { sendAndroid = it })
                }
                if (sendAndroid) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Text("Sonnerie & Vibreur haute priorité", fontSize = 13.sp, color = AfroTextInk)
                        Switch(checked = highPriority, onCheckedChange = { highPriority = it })
                    }
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Écrire dans /log MikroTik", fontSize = 13.sp, color = AfroTextInk)
                    Switch(checked = sendRosLog, onCheckedChange = { sendRosLog = it })
                }
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("Webhook HTTP JSON (Discord/Slack)", fontSize = 13.sp, color = AfroTextInk)
                    Switch(checked = sendWebhook, onCheckedChange = { sendWebhook = it })
                }
                if (sendWebhook) {
                    OutlinedTextField(
                        value = webhookUrl,
                        onValueChange = { webhookUrl = it },
                        label = { Text("URL Webhook HTTPS", maxLines = 1, overflow = TextOverflow.Ellipsis) },
                        singleLine = true,
                        textStyle = TextStyle(fontFamily = JetBrainsMonoFontFamily, fontSize = 11.sp),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    val saved = WanAlertRule(
                        id = initial?.id ?: UUID.randomUUID().toString(),
                        name = name.trim().ifEmpty { triggerType.label },
                        enabled = initial?.enabled ?: true,
                        triggerType = triggerType,
                        targetWanName = targetWan,
                        thresholdValue = thresholdStr.toIntOrNull()?.coerceAtLeast(1) ?: triggerType.defaultThreshold,
                        cooldownSec = cooldownStr.toIntOrNull()?.coerceIn(5, 3600) ?: 60,
                        sendAndroidNotification = sendAndroid,
                        highPrioritySoundVibrate = highPriority,
                        sendRouterOsLog = sendRosLog,
                        sendWebhook = sendWebhook,
                        webhookUrl = webhookUrl.trim()
                    )
                    onSave(saved)
                },
                modifier = Modifier.heightIn(min = 48.dp)
            ) {
                Text("Enregistrer")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, modifier = Modifier.height(48.dp)) {
                Text("Annuler")
            }
        }
    )
}
