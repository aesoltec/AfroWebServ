package com.aesoltec.afrowebserv.ui.tools

import android.widget.Toast
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.Code
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.CreateNewFolder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.InstallMobile
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.aesoltec.afrowebserv.data.tools.ToolProfileRepository
import com.aesoltec.afrowebserv.ui.theme.AfroBackground
import com.aesoltec.afrowebserv.ui.theme.AfroGreenPrimary
import com.aesoltec.afrowebserv.ui.theme.AfroInfo
import com.aesoltec.afrowebserv.ui.theme.AfroOutline
import com.aesoltec.afrowebserv.ui.theme.AfroPurple
import com.aesoltec.afrowebserv.ui.theme.AfroTextInk
import com.aesoltec.afrowebserv.ui.theme.AfroTextMuted
import kotlinx.coroutines.launch

object HelpJsonExamples {
    val nativeHttpJson: String = """
{
  "id": "custom_api_tls_check",
  "name": "Contrôle API HTTPS & En-têtes",
  "category": "Web/API",
  "description": "Vérifie TLS, certificat et en-têtes de sécurité sur un portail interne.",
  "executionMode": "NATIVE_KOTLIN",
  "nativeAction": "http_tls_headers",
  "commandTemplate": "native-http-tls --url {{url}} --timeout-ms {{timeout_ms}}",
  "outputFormat": "JSON",
  "timeoutSeconds": 20,
  "requiresScopeAuthorization": true,
  "parameters": [
    {
      "key": "url",
      "label": "URL HTTPS cible",
      "type": "URL",
      "required": true,
      "defaultValue": "https://192.168.88.1",
      "placeholder": "https://intranet.local"
    },
    {
      "key": "timeout_ms",
      "label": "Timeout (ms)",
      "type": "INTEGER",
      "required": true,
      "defaultValue": "6000",
      "minInt": 1000,
      "maxInt": 30000
    }
  ]
}
    """.trimIndent()

    val localArm64Json: String = """
{
  "id": "custom_arm64_cli_check",
  "name": "Diagnostic CLI ARM64 Embarqué",
  "category": "Système",
  "description": "Exécute un binaire ARM64 placé dans jniLibs (ex. libphp.so) sans root.",
  "executionMode": "LOCAL_BINARY_ARM64",
  "binaryName": "libphp.so",
  "commandTemplate": "libphp.so -v",
  "outputFormat": "RAW_TEXT",
  "timeoutSeconds": 15,
  "requiresScopeAuthorization": false,
  "parameters": []
}
    """.trimIndent()

    val remoteSshJson: String = """
{
  "id": "custom_ssh_systemd_audit",
  "name": "Audit Services & Disques Linux (SSH)",
  "category": "Système",
  "description": "Contrôle en lecture seule des services en échec, de l'espace disque et génère un rapport exportable.",
  "executionMode": "REMOTE_SSH",
  "commandTemplate": "sh -c 'MIN_PCT=${'$'}1; OUT=${'$'}2; echo \"=== SYSTEM HEALTH ===\"; systemctl --failed --no-pager 2>/dev/null || true; df -hP | awk -v m=\"${'$'}MIN_PCT\" \"NR>1 && int(${'$'}5)>=m {print \\\"DISK_WARN \\\" ${'$'}6 \\\" \\\" ${'$'}5}\"; uname -a > \"${'$'}OUT\"' _ {{disk_warn_pct}} {{report_path}}",
  "outputFormat": "REGEX_LINES",
  "resultFilePath": "{{report_path}}",
  "timeoutSeconds": 30,
  "requiresScopeAuthorization": false,
  "parameters": [
    {
      "key": "disk_warn_pct",
      "label": "Seuil alerte disque (%)",
      "type": "INTEGER",
      "required": true,
      "defaultValue": "85",
      "minInt": 50,
      "maxInt": 99
    },
    {
      "key": "report_path",
      "label": "Chemin du rapport distant",
      "type": "FILE_PATH",
      "required": true,
      "defaultValue": "/tmp/afro_health_summary.txt"
    }
  ],
  "regexRules": [
    {
      "pattern": "DISK_WARN\\s+\\S+\\s+[0-9]+%",
      "title": "Partition disque proche de la saturation",
      "severity": "Critique",
      "recommendation": "Purger les journaux (/var/log) ou étendre le volume."
    },
    {
      "pattern": "loaded\\s+failed",
      "title": "Unité systemd en échec détectée",
      "severity": "Moyen",
      "recommendation": "Analyser avec journalctl -u <service>."
    }
  ]
}
    """.trimIndent()
    val standardPingCurlJson: String = """
{
  "id": "custom_ping_curl_headers",
  "name": "Diagnostic Ping & En-têtes HTTP (ping / curl -I)",
  "category": "Réseau",
  "description": "Vérifie la joignabilité ICMP d'un hôte distant et inspecte les en-têtes HTTP renvoyés par curl -I.",
  "executionMode": "REMOTE_SSH",
  "commandTemplate": "sh -c 'ping -c $1 -W 2 $2 && echo \"--- HTTP HEADERS ---\" && curl -I -sS --max-time 8 $3' _ {{count}} {{target}} {{url}}",
  "outputFormat": "REGEX_LINES",
  "timeoutSeconds": 25,
  "requiresScopeAuthorization": false,
  "parameters": [
    {
      "key": "target",
      "label": "Hôte ou IP à ping",
      "type": "IP_OR_HOST",
      "required": true,
      "defaultValue": "192.168.88.1",
      "placeholder": "192.168.1.1"
    },
    {
      "key": "count",
      "label": "Nombre de paquets ICMP",
      "type": "INTEGER",
      "required": true,
      "defaultValue": "4",
      "minInt": 1,
      "maxInt": 20
    },
    {
      "key": "url",
      "label": "URL HTTP/HTTPS pour curl -I",
      "type": "URL",
      "required": true,
      "defaultValue": "https://192.168.88.1",
      "placeholder": "https://intranet.local"
    }
  ],
  "regexRules": [
    {
      "pattern": "0% packet loss",
      "title": "Connectivité ICMP nominale (0% perte)",
      "severity": "Info",
      "recommendation": "Latence réseau stable."
    },
    {
      "pattern": "100% packet loss|Unreachable",
      "title": "Hôte injoignable en ICMP",
      "severity": "Critique",
      "recommendation": "Vérifier le routage, le câblage et le filtrage ICMP."
    },
    {
      "pattern": "^HTTP/[0-9.]+\\s+(200|301|302)",
      "title": "Service web joignable",
      "severity": "Info",
      "recommendation": ""
    }
  ]
}
    """.trimIndent()

    val webDirFuzzJson: String = """
{
  "id": "custom_web_fuzzer",
  "name": "Fuzzer Répertoires Web & API (Autonome)",
  "category": "Web / API",
  "description": "Énumération concurrente en Kotlin pur (Semaphore 15) des chemins de assets/wordlists/common.txt.",
  "executionMode": "NATIVE_KOTLIN",
  "nativeAction": "web_dir_fuzz",
  "commandTemplate": "native-web-fuzz --url {{url}} --concurrency {{concurrency}}",
  "outputFormat": "JSON",
  "timeoutSeconds": 45,
  "requiresScopeAuthorization": true,
  "parameters": [
    {
      "key": "url",
      "label": "URL Web de base",
      "type": "URL",
      "required": true,
      "defaultValue": "http://192.168.88.1"
    },
    {
      "key": "concurrency",
      "label": "Concurrence (1-15)",
      "type": "INTEGER",
      "required": true,
      "defaultValue": "15",
      "minInt": 1,
      "maxInt": 15
    }
  ]
}
    """.trimIndent()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HelpScreen(
    onNavigateBack: () -> Unit,
    onOpenToolCatalog: (() -> Unit)? = null
) {
    val context = LocalContext.current
    val clipboard = LocalClipboardManager.current
    val coroutineScope = rememberCoroutineScope()
    val repository = remember(context) { ToolProfileRepository(context) }
    var resolvedExternalPath by remember { mutableStateOf(repository.getExternalCustomToolsDisplayPath()) }

    fun copyText(label: String, content: String) {
        clipboard.setText(AnnotatedString(content))
        Toast.makeText(context, "$label copié dans le presse-papiers.", Toast.LENGTH_SHORT).show()
    }

    fun installExample(jsonContent: String) {
        coroutineScope.launch {
            repository.importCustomProfile(jsonContent)
                .onSuccess { def ->
                    Toast.makeText(
                        context,
                        "Profil « ${def.name} » ajouté dans custom_tools/.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
                .onFailure { err ->
                    Toast.makeText(
                        context,
                        err.message ?: "Erreur d'importation.",
                        Toast.LENGTH_SHORT
                    ).show()
                }
        }
    }

    Scaffold(
        containerColor = AfroBackground,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = {
                    Column {
                        Text("Aide · Profils d'Outils", fontWeight = FontWeight.Bold, fontSize = 18.sp)
                        Text(
                            "Ajouter des outils JSON sans recompiler l'APK",
                            fontSize = 11.sp,
                            color = AfroTextMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack, modifier = Modifier.testTag("help_back_button")) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Retour")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(containerColor = Color.White),
                modifier = Modifier.statusBarsPadding()
            )
        }
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .windowInsetsPadding(WindowInsets.navigationBars)
                .testTag("help_screen"),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp)
        ) {
            item {
                Card(
                    shape = RoundedCornerShape(18.dp),
                    colors = CardDefaults.cardColors(containerColor = Color(0xFFE8F4EE)),
                    border = BorderStroke(1.dp, AfroGreenPrimary.copy(alpha = 0.25f)),
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Column(
                        modifier = Modifier.padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                Icons.AutoMirrored.Filled.HelpOutline,
                                contentDescription = null,
                                tint = AfroGreenPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text(
                                "Mode 100 % autonome & Plugins JSON",
                                fontWeight = FontWeight.ExtraBold,
                                fontSize = 17.sp,
                                color = AfroGreenPrimary
                            )
                        }
                        Text(
                            "AfroWebServ fonctionne 100 % hors ligne sur le smartphone : chargez n'importe quel pack .json ou .zip dans custom_tools/. Les profils HTTP/TLS/JWT, Fuzzer Web (250 chemins), SGBD et LAN/TCP s'exécutent nativement en Kotlin, et tout profil SSH/ARM64 sans cible externe bascule automatiquement sur le moteur autonome.",
                            fontSize = 13.sp,
                            lineHeight = 19.sp,
                            color = AfroTextInk
                        )
                        if (onOpenToolCatalog != null) {
                            Button(
                                onClick = onOpenToolCatalog,
                                colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .heightIn(min = 48.dp)
                                    .testTag("help_open_catalog_button")
                            ) {
                                Text("Ouvrir le catalogue des Profils d'Outils", fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                }
            }

            item {
                HelpSectionCard(
                    icon = Icons.Default.FolderOpen,
                    accent = AfroInfo,
                    title = "1. Où placer vos fichiers .json ?",
                    content = {
                        Text(
                            "Deux emplacements sont scannés automatiquement au démarrage du catalogue :",
                            fontSize = 13.sp,
                            color = AfroTextInk
                        )
                        Spacer(Modifier.height(8.dp))
                        PathHighlightBox(
                            label = "Sans recompiler l'APK (recommandé sur appareil) :",
                            path = resolvedExternalPath,
                            description = "Copiez vos fichiers .json dans ce dossier via le gestionnaire de fichiers Android ou utilisez le bouton « Importer JSON » du catalogue."
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                onClick = {
                                    repository.getExternalCustomToolsDir()
                                    resolvedExternalPath = repository.getExternalCustomToolsDisplayPath()
                                    Toast.makeText(context, "Dossier vérifié : $resolvedExternalPath", Toast.LENGTH_SHORT).show()
                                },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("help_ensure_folder_button")
                            ) {
                                Icon(Icons.Default.CreateNewFolder, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Vérifier dossier", fontSize = 12.sp)
                            }
                            OutlinedButton(
                                onClick = { copyText("Chemin custom_tools", resolvedExternalPath) },
                                modifier = Modifier
                                    .weight(1f)
                                    .heightIn(min = 48.dp)
                                    .testTag("help_copy_path_button")
                            ) {
                                Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                                Spacer(Modifier.width(6.dp))
                                Text("Copier chemin", fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        PathHighlightBox(
                            label = "Intégré au code source (avant compilation APK) :",
                            path = "app/src/main/assets/tools/*.json",
                            description = "En cas d'identifiant (id) identique, un fichier présent dans custom_tools/ surcharge le profil intégré."
                        )
                    }
                )
            }

            item {
                HelpSectionCard(
                    icon = Icons.Default.Code,
                    accent = AfroGreenPrimary,
                    title = "2. Structure des champs JSON",
                    content = {
                        FieldDocRow("id (obligatoire)", "Identifiant unique alphanumérique, tirets ou underscores (ex. audit_dns_interne).")
                        FieldDocRow("name (obligatoire)", "Titre affiché dans la liste et l'en-tête PDF.")
                        FieldDocRow("category (tolérant)", "Accepte les libellés français (« Réseau », « Web / API », « Base de données », « Infrastructure / AD », « Système ») ou les noms enum (NETWORK, WEB, DATABASE, INFRASTRUCTURE, SYSTEM) avec repli automatique sur Système.")
                        FieldDocRow("description (optionnel)", "Résumé technique affiché sous le titre.")
                        FieldDocRow("executionMode", "« NATIVE_KOTLIN » (autonome par défaut), « LOCAL_BINARY_ARM64 » ou « REMOTE_SSH » (bascule auto vers natif si non configuré).")
                        FieldDocRow("nativeAction (moteur natif)", "4 moteurs autonomes : « http_tls_headers » (HTTP/TLS/Cookies/JWT), « web_dir_fuzz » (wordlists/common.txt), « web_db_param_diag » (paramètres & SGBD) et « tcp_dns_inventory » (DNS/LAN Wi-Fi/TCP/bannières).")
                        FieldDocRow("commandTemplate / outputFormat", "Modèle CLI avec variables {{cle}} et format « JSON », « XML », « REGEX_LINES » ou « RAW_TEXT ».")
                        FieldDocRow("parameters", "Tableau des champs dynamiques générés dans l'interface (URL, IP_OR_HOST, PORT_LIST, INTEGER, BOOLEAN, SELECT, FILE_PATH, TEXT).")
                        FieldDocRow("resultFilePath / regexRules", "Chemin SFTP optionnel (si SSH actif) et règles regex (pattern, title, severity, recommendation).")
                    }
                )
            }

            item {
                HelpSectionCard(
                    icon = Icons.Default.Tune,
                    accent = AfroPurple,
                    title = "3. Variables dynamiques {{variable}} et validation",
                    content = {
                        Text(
                            "Chaque marqueur {{cle}} présent dans commandTemplate ou resultFilePath est remplacé automatiquement par la valeur saisie dans le paramètre correspondant (key = \"cle\").",
                            fontSize = 13.sp,
                            color = AfroTextInk,
                            lineHeight = 19.sp
                        )
                        Spacer(Modifier.height(8.dp))
                        CodePreviewBox(
                            code = "commandTemplate: \"outil -u {{url}} -p {{ports}} -t {{timeout_ms}}\"\nresultFilePath:  \"{{report_path}}\""
                        )
                        Spacer(Modifier.height(8.dp))
                        Text("Types de paramètres pris en charge :", fontWeight = FontWeight.Bold, fontSize = 13.sp, color = AfroTextInk)
                        Spacer(Modifier.height(4.dp))
                        FieldDocRow("URL", "Contrôle http:// ou https:// sans identifiants intégrés.")
                        FieldDocRow("IP_OR_HOST", "IPv4/IPv6, CIDR (/24../32), nom d'hôte ou mot-clé « auto » pour le Wi-Fi local.")
                        FieldDocRow("PORT_LIST", "Ports ou plages courtes (ex. 22,80,443,8000-8010).")
                        FieldDocRow("INTEGER", "Entier borné par minInt et maxInt.")
                        FieldDocRow("BOOLEAN / SELECT", "Interrupteur true/false ou puces de choix via options[].")
                        FieldDocRow("FILE_PATH / TEXT", "Chemin (wordlist personnalisée) ou texte filtré (les séquences ; && | ` .. sont bloquées).")
                    }
                )
            }

            item {
                Text(
                    "4. Exemples JSON prêts à copier ou installer",
                    fontWeight = FontWeight.ExtraBold,
                    fontSize = 16.sp,
                    color = AfroTextInk,
                    modifier = Modifier.padding(top = 4.dp)
                )
            }

            item {
                JsonExampleCard(
                    title = "Exemple 1 · Commande standard (ping & curl -I)",
                    subtitle = "Exemple simple utilisant {{target}}, {{count}} et {{url}} avec détection regex.",
                    jsonCode = HelpJsonExamples.standardPingCurlJson,
                    copyTag = "help_copy_example_ping_curl",
                    installTag = "help_install_example_ping_curl",
                    onCopy = { copyText("Exemple Ping & curl -I", HelpJsonExamples.standardPingCurlJson) },
                    onInstall = { installExample(HelpJsonExamples.standardPingCurlJson) }
                )
            }

            item {
                JsonExampleCard(
                    title = "Exemple 2 · Moteur NATIVE_KOTLIN (HTTP/TLS · JSON)",
                    subtitle = "Contrôle d'en-têtes HTTP, certificat TLS et cookies via OkHttp.",
                    jsonCode = HelpJsonExamples.nativeHttpJson,
                    copyTag = "help_copy_example_native",
                    installTag = "help_install_example_native",
                    onCopy = { copyText("Exemple Natif HTTP/TLS", HelpJsonExamples.nativeHttpJson) },
                    onInstall = { installExample(HelpJsonExamples.nativeHttpJson) }
                )
            }

            item {
                JsonExampleCard(
                    title = "Exemple 3 · Moteur LOCAL_BINARY_ARM64 (jniLibs)",
                    subtitle = "Exécute un binaire embarqué dans jniLibs avec streaming stdout/stderr et bouton Arrêter.",
                    jsonCode = HelpJsonExamples.localArm64Json,
                    copyTag = "help_copy_example_arm64",
                    installTag = "help_install_example_arm64",
                    onCopy = { copyText("Exemple Binaire ARM64", HelpJsonExamples.localArm64Json) },
                    onInstall = { installExample(HelpJsonExamples.localArm64Json) }
                )
            }

            item {
                JsonExampleCard(
                    title = "Exemple 4 · Moteur REMOTE_SSH (Bascule autonome si non configuré)",
                    subtitle = "Audit Linux via SSHJ (optionnel) ou bascule automatique sur le moteur natif si aucun serveur SSH n'est configuré.",
                    jsonCode = HelpJsonExamples.remoteSshJson,
                    copyTag = "help_copy_example_ssh",
                    installTag = "help_install_example_ssh",
                    onCopy = { copyText("Exemple SSH Audit Linux", HelpJsonExamples.remoteSshJson) },
                    onInstall = { installExample(HelpJsonExamples.remoteSshJson) }
                )
            }

            item {
                JsonExampleCard(
                    title = "Exemple 5 · Fuzzer Web & API Autonome (common.txt)",
                    subtitle = "Énumération concurrente sur smartphone avec Semaphore(15) et 250 endpoints intégrés.",
                    jsonCode = HelpJsonExamples.webDirFuzzJson,
                    copyTag = "help_copy_example_fuzz",
                    installTag = "help_install_example_fuzz",
                    onCopy = { copyText("Exemple Fuzzer Web", HelpJsonExamples.webDirFuzzJson) },
                    onInstall = { installExample(HelpJsonExamples.webDirFuzzJson) }
                )
            }
        }
    }
}

@Composable
private fun HelpSectionCard(
    icon: ImageVector,
    accent: Color,
    title: String,
    content: @Composable () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(icon, contentDescription = null, tint = accent, modifier = Modifier.size(20.dp))
                Spacer(Modifier.width(8.dp))
                Text(title, fontWeight = FontWeight.Bold, fontSize = 15.sp, color = AfroTextInk)
            }
            Spacer(Modifier.height(10.dp))
            content()
        }
    }
}

@Composable
private fun PathHighlightBox(
    label: String,
    path: String,
    description: String
) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFFF3F6F4),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(modifier = Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, fontWeight = FontWeight.Bold, fontSize = 12.sp, color = AfroGreenPrimary)
            Text(
                text = path,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.5.sp,
                color = AfroTextInk
            )
            Text(description, fontSize = 11.5.sp, color = AfroTextMuted, lineHeight = 16.sp)
        }
    }
}

@Composable
private fun FieldDocRow(field: String, description: String) {
    Column(modifier = Modifier.padding(vertical = 3.dp)) {
        Text(field, fontWeight = FontWeight.Bold, fontSize = 12.5.sp, color = AfroTextInk)
        Text(description, fontSize = 12.sp, color = AfroTextMuted, lineHeight = 17.sp)
    }
}

@Composable
private fun CodePreviewBox(code: String) {
    Surface(
        shape = RoundedCornerShape(10.dp),
        color = Color(0xFF0F172A),
        modifier = Modifier.fillMaxWidth()
    ) {
        Text(
            text = code,
            color = Color(0xFFE2E8F0),
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            lineHeight = 16.sp,
            modifier = Modifier
                .horizontalScroll(rememberScrollState())
                .padding(12.dp)
        )
    }
}

@Composable
private fun JsonExampleCard(
    title: String,
    subtitle: String,
    jsonCode: String,
    copyTag: String,
    installTag: String,
    onCopy: () -> Unit,
    onInstall: () -> Unit
) {
    Card(
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = Color.White),
        border = BorderStroke(1.dp, AfroOutline),
        modifier = Modifier.fillMaxWidth()
    ) {
        Column(
            modifier = Modifier.padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Text(title, fontWeight = FontWeight.Bold, fontSize = 14.5.sp, color = AfroGreenPrimary)
            Text(subtitle, fontSize = 12.sp, color = AfroTextMuted)
            CodePreviewBox(code = jsonCode)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(
                    onClick = onCopy,
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(copyTag)
                ) {
                    Icon(Icons.Default.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Copier JSON", fontSize = 12.sp)
                }
                Button(
                    onClick = onInstall,
                    colors = ButtonDefaults.buttonColors(containerColor = AfroGreenPrimary),
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = 48.dp)
                        .testTag(installTag)
                ) {
                    Icon(Icons.Default.InstallMobile, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text("Installer", fontSize = 12.sp)
                }
            }
        }
    }
}
