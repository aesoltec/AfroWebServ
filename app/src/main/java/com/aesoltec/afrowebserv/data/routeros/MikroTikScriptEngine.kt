package com.aesoltec.afrowebserv.data.routeros

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ScriptRiskLevel(val label: String) {
    LOW("Faible"),
    MEDIUM("Moyen"),
    HIGH("Critique")
}

enum class ScriptExecutionMode(val label: String) {
    API_DIRECT("API Direct (ligne par ligne)"),
    FTP_IMPORT("FTP + /import (script complet)"),
    SYSTEM_SCRIPT("Enregistrer dans /system/script")
}

data class ScriptAnalysis(
    val totalLines: Int,
    val executableLines: Int,
    val commentLines: Int,
    val hasScriptingConstructs: Boolean,
    val riskLevel: ScriptRiskLevel,
    val warnings: List<String>,
    val recommendedMode: ScriptExecutionMode,
    val parsedCommands: List<String>
)

data class ScriptLineResult(
    val index: Int,
    val command: String,
    val ok: Boolean,
    val message: String,
    val simulated: Boolean = false
)

data class ScriptExecutionReport(
    val routerName: String,
    val host: String,
    val mode: ScriptExecutionMode,
    val dryRun: Boolean,
    val succeeded: Int,
    val failed: Int,
    val durationMs: Long,
    val summary: String,
    val lines: List<ScriptLineResult>
)

data class SavedMikroTikScript(
    val id: String,
    val name: String,
    val description: String,
    val content: String,
    val category: String = "Personnalisé",
    val updatedAt: String = ""
)

data class ScriptAuditEntry(
    val timestamp: String,
    val scriptName: String,
    val targetLabel: String,
    val mode: String,
    val risk: String,
    val okCount: Int,
    val failCount: Int,
    val durationMs: Long,
    val dryRun: Boolean
)

object ScriptVaultStore {
    private const val PREFS = "afro_script_vault_prefs"
    private const val KEY_SCRIPTS = "saved_scripts_json"
    private const val KEY_AUDIT = "script_audit_json"

    fun loadScripts(context: Context): List<SavedMikroTikScript> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_SCRIPTS, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                SavedMikroTikScript(
                    id = o.optString("id", "scr_$i"),
                    name = o.optString("name", "Script"),
                    description = o.optString("desc"),
                    content = o.optString("content"),
                    category = o.optString("cat", "Personnalisé"),
                    updatedAt = o.optString("ts")
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveScript(context: Context, script: SavedMikroTikScript) {
        val list = loadScripts(context).toMutableList()
        val idx = list.indexOfFirst { it.id == script.id }
        val stamp = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date())
        val finalItem = script.copy(updatedAt = stamp)
        if (idx >= 0) list[idx] = finalItem else list.add(0, finalItem)
        persistScripts(context, list)
    }

    fun deleteScript(context: Context, id: String) {
        persistScripts(context, loadScripts(context).filterNot { it.id == id })
    }

    private fun persistScripts(context: Context, list: List<SavedMikroTikScript>) {
        val arr = JSONArray()
        list.forEach { s ->
            arr.put(JSONObject().apply {
                put("id", s.id)
                put("name", s.name)
                put("desc", s.description)
                put("content", s.content)
                put("cat", s.category)
                put("ts", s.updatedAt)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_SCRIPTS, arr.toString()).apply()
    }

    fun loadAudit(context: Context): List<ScriptAuditEntry> {
        val raw = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getString(KEY_AUDIT, null) ?: return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).map { i ->
                val o = arr.getJSONObject(i)
                ScriptAuditEntry(
                    timestamp = o.optString("ts"),
                    scriptName = o.optString("name"),
                    targetLabel = o.optString("target"),
                    mode = o.optString("mode"),
                    risk = o.optString("risk"),
                    okCount = o.optInt("ok"),
                    failCount = o.optInt("fail"),
                    durationMs = o.optLong("ms"),
                    dryRun = o.optBoolean("dry", false)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun appendAudit(context: Context, entry: ScriptAuditEntry) {
        val current = loadAudit(context).toMutableList()
        current.add(0, entry)
        val arr = JSONArray()
        current.take(35).forEach { e ->
            arr.put(JSONObject().apply {
                put("ts", e.timestamp)
                put("name", e.scriptName)
                put("target", e.targetLabel)
                put("mode", e.mode)
                put("risk", e.risk)
                put("ok", e.okCount)
                put("fail", e.failCount)
                put("ms", e.durationMs)
                put("dry", e.dryRun)
            })
        }
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putString(KEY_AUDIT, arr.toString()).apply()
    }

    fun clearAudit(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().remove(KEY_AUDIT).apply()
    }
}

object MikroTikScriptEngine {

    val builtInTemplates: List<SavedMikroTikScript> = listOf(
        SavedMikroTikScript(
            id = "tpl_antibrute",
            name = "Protection Anti-Bruteforce SSH/WinBox",
            description = "Bloque automatiquement les IP tentant des attaques par force brute sur SSH (22) et WinBox (8291).",
            category = "Sécurité",
            content = """
                # AfroWebServ - Anti-Bruteforce SSH & WinBox
                /ip firewall filter add chain=input protocol=tcp dst-port=22,8291 src-address-list=bruteforce_blacklist action=drop comment="Afro-Drop-Bruteforce"
                /ip firewall filter add chain=input protocol=tcp dst-port=22,8291 connection-state=new src-address-list=bf_stage2 action=add-src-to-address-list address-list=bruteforce_blacklist address-list-timeout=1d comment="Afro-BF-Ban"
                /ip firewall filter add chain=input protocol=tcp dst-port=22,8291 connection-state=new src-address-list=bf_stage1 action=add-src-to-address-list address-list=bf_stage2 address-list-timeout=1m comment="Afro-BF-Stage2"
                /ip firewall filter add chain=input protocol=tcp dst-port=22,8291 connection-state=new action=add-src-to-address-list address-list=bf_stage1 address-list-timeout=1m comment="Afro-BF-Stage1"
            """.trimIndent()
        ),
        SavedMikroTikScript(
            id = "tpl_dns_opt",
            name = "Optimisation DNS & Vidage Cache",
            description = "Configure Cloudflare/Google DNS rapides et vide immédiatement le cache DNS.",
            category = "Réseau",
            content = """
                # AfroWebServ - DNS rapide et vidage cache
                /ip dns set servers=1.1.1.1,8.8.8.8,9.9.9.9 allow-remote-requests=yes cache-size=4096KiB
                /ip dns cache flush
            """.trimIndent()
        ),
        SavedMikroTikScript(
            id = "tpl_harden_services",
            name = "Durcissement Services IP",
            description = "Désactive Telnet et WWW non chiffrés tout en gardant WinBox et API actifs.",
            category = "Sécurité",
            content = """
                # AfroWebServ - Désactivation services hérités non chiffrés
                /ip service disable telnet
                /ip service disable www
            """.trimIndent()
        ),
        SavedMikroTikScript(
            id = "tpl_icmp_limit",
            name = "Protection ICMP Flood (Ping)",
            description = "Limite le débit des requêtes ping entrantes pour éviter la saturation CPU.",
            category = "Sécurité",
            content = """
                # AfroWebServ - Rate-limit ICMP
                /ip firewall filter add chain=input protocol=icmp limit=10,20:packet action=accept comment="Afro-ICMP-Limit-Accept"
                /ip firewall filter add chain=input protocol=icmp action=drop comment="Afro-ICMP-Flood-Drop"
            """.trimIndent()
        ),
        SavedMikroTikScript(
            id = "tpl_daily_backup",
            name = "Auto-Backup Quotidien sur Routeur",
            description = "Crée un script natif RouterOS + planificateur quotidien à 03:00 (mode FTP + /import recommandé).",
            category = "Maintenance",
            content = """
                # AfroWebServ - Backup interne quotidien à 03:00
                /system script add name=afro-daily-backup policy=ftp,read,write,test source=":local d [/system clock get date]; /system backup save name=(\"auto-\" . ${'$'}d); /export file=(\"auto-\" . ${'$'}d);"
                /system scheduler add name=afro-daily-backup-sched start-time=03:00:00 interval=1d on-event=afro-daily-backup comment="AfroWebServ Daily Backup"
            """.trimIndent()
        ),
        SavedMikroTikScript(
            id = "tpl_weekly_reboot",
            name = "Reboot Hebdomadaire (Dimanche 04:00)",
            description = "Planifie un redémarrage automatique propre chaque semaine pour libérer la mémoire.",
            category = "Maintenance",
            content = """
                # AfroWebServ - Reboot hebdomadaire
                /system scheduler add name=afro-weekly-reboot start-time=04:00:00 interval=7d on-event="/system reboot" comment="AfroWebServ Maintenance Reboot"
            """.trimIndent()
        ),
        SavedMikroTikScript(
            id = "tpl_block_dns_ext",
            name = "Bloquer DNS Amplification Externe",
            description = "Empêche l'exploitation de votre MikroTik comme relais DNS ouvert sur l'interface WAN.",
            category = "Sécurité",
            content = """
                # AfroWebServ - Blocage DNS externe (UDP/TCP 53 depuis WAN)
                /ip firewall filter add chain=input protocol=udp dst-port=53 in-interface-list=WAN action=drop comment="Afro-Block-WAN-DNS-UDP"
                /ip firewall filter add chain=input protocol=tcp dst-port=53 in-interface-list=WAN action=drop comment="Afro-Block-WAN-DNS-TCP"
            """.trimIndent()
        )
    )

    private val dangerousPatterns = listOf(
        Regex("""reset-configuration""", RegexOption.IGNORE_CASE) to "Réinitialisation d'usine détectée (/system reset-configuration) !",
        Regex("""/system\s+(reboot|shutdown)|/system/(reboot|shutdown)""", RegexOption.IGNORE_CASE) to "Redémarrage ou arrêt du routeur détecté.",
        Regex("""/file\s+remove|/file/remove""", RegexOption.IGNORE_CASE) to "Suppression de fichiers sur le routeur détectée.",
        Regex("""/user\s+remove|/user/remove""", RegexOption.IGNORE_CASE) to "Suppression d'utilisateur système détectée.",
        Regex("""/ip\s+service\s+disable\s+api|/ip/service/disable.*api""", RegexOption.IGNORE_CASE) to "Risque de perte d'accès API (désactivation du service api).",
        Regex("""/ip\s+service\s+disable\s+winbox""", RegexOption.IGNORE_CASE) to "Risque de perte d'accès WinBox.",
        Regex("""/ip\s+firewall\s+filter\s+remove|/ip/firewall/filter/remove""", RegexOption.IGNORE_CASE) to "Suppression de règles pare-feu détectée.",
        Regex("""/interface\s+disable""", RegexOption.IGNORE_CASE) to "Désactivation d'interface réseau détectée (risque de coupure)."
    )

    private val mediumPatterns = listOf(
        Regex("""\bremove\b""", RegexOption.IGNORE_CASE) to "Contient une opération de suppression (remove).",
        Regex("""\bscheduler\b""", RegexOption.IGNORE_CASE) to "Crée ou modifie une tâche planifiée (/system scheduler).",
        Regex("""\bcertificate\b""", RegexOption.IGNORE_CASE) to "Modifie la configuration des certificats."
    )

    private val scriptingTokens = listOf(":local ", ":global ", ":if ", ":foreach ", ":for ", ":while ", ":do ", ":put ", ":delay ", ":execute ")

    /**
     * Merges backslash continuations and extracts executable RouterOS commands.
     */
    fun extractCommands(rawScript: String): Pair<List<String>, Int> {
        val mergedLines = mutableListOf<String>()
        val buffer = StringBuilder()
        var commentCount = 0

        for (raw in rawScript.replace("\r\n", "\n").lines()) {
            val trimmed = raw.trim()
            if (trimmed.isEmpty()) continue
            if (trimmed.startsWith("#")) {
                commentCount++
                continue
            }
            if (trimmed.endsWith("\\")) {
                buffer.append(trimmed.dropLast(1)).append(" ")
            } else {
                buffer.append(trimmed)
                val full = buffer.toString().trim()
                if (full.isNotEmpty()) mergedLines.add(full)
                buffer.clear()
            }
        }
        if (buffer.isNotBlank()) mergedLines.add(buffer.toString().trim())
        return mergedLines to commentCount
    }

    /**
     * Performs static pre-flight analysis: risk rating, syntax warnings, and recommended execution mode.
     */
    fun analyzeScript(rawScript: String): ScriptAnalysis {
        val totalLines = rawScript.lines().size
        val (commands, commentCount) = extractCommands(rawScript)
        val warnings = mutableListOf<String>()
        var risk = ScriptRiskLevel.LOW

        val lowerScript = rawScript.lowercase(Locale.ROOT)
        val hasScripting = scriptingTokens.any { lowerScript.contains(it) } ||
            commands.any { it.contains("{") && it.contains("}") } ||
            commands.any { it.contains("\$(") || it.contains("\$[") }

        for ((regex, msg) in dangerousPatterns) {
            if (regex.containsMatchIn(rawScript)) {
                warnings.add("CRITIQUE : $msg")
                risk = ScriptRiskLevel.HIGH
            }
        }
        if (risk != ScriptRiskLevel.HIGH) {
            for ((regex, msg) in mediumPatterns) {
                if (regex.containsMatchIn(rawScript)) {
                    warnings.add("Attention : $msg")
                    risk = ScriptRiskLevel.MEDIUM
                }
            }
        }

        // Basic bracket/quote sanity checks
        val openBraces = rawScript.count { it == '{' }
        val closeBraces = rawScript.count { it == '}' }
        if (openBraces != closeBraces) {
            warnings.add("Syntaxe : accolades { } déséquilibrées ($openBraces ouvrantes / $closeBraces fermantes).")
        }
        val quoteCount = rawScript.replace("\\\"", "").count { it == '"' }
        if (quoteCount % 2 != 0) {
            warnings.add("Syntaxe : guillemets \" impairs détectés (chaîne potentiellement non fermée).")
        }

        if (hasScripting) {
            warnings.add("Info : Ce script utilise le langage RouterOS (:local, :if, { } ou variables). Utilisez le mode « FTP + /import » pour une exécution native fidèle.")
        }

        val recommended = if (hasScripting) ScriptExecutionMode.FTP_IMPORT else ScriptExecutionMode.API_DIRECT

        return ScriptAnalysis(
            totalLines = totalLines,
            executableLines = commands.size,
            commentLines = commentCount,
            hasScriptingConstructs = hasScripting,
            riskLevel = risk,
            warnings = warnings,
            recommendedMode = recommended,
            parsedCommands = commands
        )
    }

    /**
     * Converts a single RouterOS CLI command line into API protocol words.
     * Example: `/ip dns set servers=1.1.1.1` -> `["/ip/dns/set", "=servers=1.1.1.1"]`
     */
    fun parseCliLineToApiWords(line: String): List<String> {
        val tokens = tokenizeRespectingQuotes(line.trim())
        if (tokens.isEmpty()) return emptyList()

        val actionKeywords = setOf(
            "add", "set", "remove", "enable", "disable", "print",
            "flush", "save", "export", "import", "run", "reset", "find"
        )

        val pathParts = mutableListOf<String>()
        var argStart = 0
        for (i in tokens.indices) {
            val tok = tokens[i]
            if (tok.contains("=") || tok.startsWith("[") || tok.startsWith("{")) {
                argStart = i
                break
            }
            pathParts.add(tok.trimStart('/'))
            argStart = i + 1
            if (tok in actionKeywords) break
        }

        val apiPath = "/" + pathParts.joinToString("/").replace(Regex("/+"), "/")
        val words = mutableListOf(apiPath)

        for (i in argStart until tokens.size) {
            val rawArg = tokens[i]
            val eqIdx = rawArg.indexOf('=')
            if (eqIdx > 0) {
                val key = rawArg.substring(0, eqIdx).trim()
                val value = rawArg.substring(eqIdx + 1).trim().removeSurrounding("\"")
                words.add("=$key=$value")
            } else if (rawArg.startsWith("=") || rawArg.startsWith("?")) {
                words.add(rawArg)
            } else {
                // Bare positional token (e.g. `/ip service disable telnet`)
                if (apiPath.endsWith("/enable") || apiPath.endsWith("/disable") || apiPath.endsWith("/remove")) {
                    words.add("=numbers=${rawArg.removeSurrounding("\"")}")
                }
            }
        }
        return words
    }

    private fun tokenizeRespectingQuotes(input: String): List<String> {
        val result = mutableListOf<String>()
        val cur = StringBuilder()
        var inQuotes = false
        var escaped = false

        for (ch in input) {
            when {
                escaped -> {
                    cur.append(ch)
                    escaped = false
                }
                ch == '\\' && inQuotes -> {
                    escaped = true
                }
                ch == '"' -> {
                    inQuotes = !inQuotes
                    cur.append(ch)
                }
                ch.isWhitespace() && !inQuotes -> {
                    if (cur.isNotEmpty()) {
                        result.add(cur.toString())
                        cur.clear()
                    }
                }
                else -> cur.append(ch)
            }
        }
        if (cur.isNotEmpty()) result.add(cur.toString())
        return result
    }

    /**
     * Executes a script line-by-line over the binary RouterOS API (supports dry-run & stop-on-error).
     */
    suspend fun executeViaApiDirect(
        routerName: String,
        host: String,
        port: Int,
        user: String,
        pass: String,
        rawScript: String,
        dryRun: Boolean = false,
        stopOnError: Boolean = false,
        onProgress: suspend (ScriptLineResult) -> Unit = {}
    ): ScriptExecutionReport = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val (commands, _) = extractCommands(rawScript)
        val results = mutableListOf<ScriptLineResult>()

        if (dryRun) {
            commands.forEachIndexed { idx, cmd ->
                val words = parseCliLineToApiWords(cmd)
                val ok = words.isNotEmpty() && words.first().startsWith("/")
                val res = ScriptLineResult(
                    index = idx + 1,
                    command = cmd,
                    ok = ok,
                    message = if (ok) "DRY-RUN → ${words.joinToString(" ")}" else "Syntaxe API non reconnue",
                    simulated = true
                )
                results.add(res)
                withContext(Dispatchers.Main) { onProgress(res) }
            }
            val okCount = results.count { it.ok }
            val failCount = results.size - okCount
            return@withContext ScriptExecutionReport(
                routerName = routerName,
                host = host,
                mode = ScriptExecutionMode.API_DIRECT,
                dryRun = true,
                succeeded = okCount,
                failed = failCount,
                durationMs = System.currentTimeMillis() - startMs,
                summary = "Simulation terminée : $okCount valide(s), $failCount à vérifier.",
                lines = results
            )
        }

        val client = RouterOsApiClient(host.trim(), port, timeoutMs = 6000, useTls = (port == 8729))
        if (!client.connectAndLogin(user.trim(), pass)) {
            client.close()
            return@withContext ScriptExecutionReport(
                routerName = routerName,
                host = host,
                mode = ScriptExecutionMode.API_DIRECT,
                dryRun = false,
                succeeded = 0,
                failed = commands.size.coerceAtLeast(1),
                durationMs = System.currentTimeMillis() - startMs,
                summary = "Connexion API impossible sur $host:$port",
                lines = listOf(ScriptLineResult(0, "CONNECT", false, "API injoignable ($host:$port)"))
            )
        }

        try {
            var okCount = 0
            var failCount = 0
            for ((idx, cmd) in commands.withIndex()) {
                val words = parseCliLineToApiWords(cmd)
                val (ok, msg) = if (words.isEmpty()) {
                    false to "Commande vide"
                } else if (cmd.startsWith(":")) {
                    false to "Instruction scripting (:local/:if) — utilisez le mode FTP + /import"
                } else {
                    client.executeRawSentence(words)
                }
                if (ok) okCount++ else failCount++
                val lineRes = ScriptLineResult(idx + 1, cmd, ok, msg)
                results.add(lineRes)
                withContext(Dispatchers.Main) { onProgress(lineRes) }
                if (!ok && stopOnError) break
            }
            ScriptExecutionReport(
                routerName = routerName,
                host = host,
                mode = ScriptExecutionMode.API_DIRECT,
                dryRun = false,
                succeeded = okCount,
                failed = failCount,
                durationMs = System.currentTimeMillis() - startMs,
                summary = "$okCount réussie(s), $failCount erreur(s) sur ${results.size} exécutée(s).",
                lines = results
            )
        } finally {
            client.close()
        }
    }

    /**
     * Uploads the script as a `.rsc` file via FTP and executes `/import file-name=...` on the MikroTik router.
     * Supports full native RouterOS scripting (`:local`, `:foreach`, `:if`, `{ }`, multi-line expressions).
     */
    suspend fun executeViaFtpImport(
        routerName: String,
        host: String,
        apiPort: Int,
        ftpPort: Int = 21,
        user: String,
        pass: String,
        scriptName: String,
        rawScript: String,
        cleanupAfter: Boolean = true
    ): ScriptExecutionReport = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())
        val base = scriptName.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "afro_script" }.take(24)
        val remoteFile = "${base}_$stamp.rsc"
        val results = mutableListOf<ScriptLineResult>()

        val upload = FtpPortalUploader.uploadRawFile(
            host = host,
            ftpPort = ftpPort,
            user = user,
            pass = pass,
            fileName = remoteFile,
            contentBytes = rawScript.toByteArray(Charsets.UTF_8),
            targetDir = ""
        )
        results.add(ScriptLineResult(1, "FTP PUT $remoteFile", upload.success, upload.message))
        if (!upload.success) {
            return@withContext ScriptExecutionReport(
                routerName = routerName,
                host = host,
                mode = ScriptExecutionMode.FTP_IMPORT,
                dryRun = false,
                succeeded = 0,
                failed = 1,
                durationMs = System.currentTimeMillis() - startMs,
                summary = "Échec upload FTP : ${upload.message}",
                lines = results
            )
        }

        val client = RouterOsApiClient(host.trim(), apiPort, timeoutMs = 15000, useTls = (apiPort == 8729))
        if (!client.connectAndLogin(user.trim(), pass)) {
            client.close()
            results.add(ScriptLineResult(2, "/import file-name=$remoteFile", false, "API injoignable ($host:$apiPort)"))
            return@withContext ScriptExecutionReport(
                routerName = routerName,
                host = host,
                mode = ScriptExecutionMode.FTP_IMPORT,
                dryRun = false,
                succeeded = 1,
                failed = 1,
                durationMs = System.currentTimeMillis() - startMs,
                summary = "Fichier envoyé mais API inaccessible pour lancer /import.",
                lines = results
            )
        }

        try {
            val (ok, msg) = client.executeRawSentence(listOf("/import", "=file-name=$remoteFile"))
            results.add(ScriptLineResult(2, "/import file-name=$remoteFile", ok, msg))

            if (cleanupAfter && ok) {
                val (rmOk, rmMsg) = client.executeRawSentence(listOf("/file/remove", "=numbers=$remoteFile"))
                results.add(ScriptLineResult(3, "/file/remove $remoteFile", rmOk, if (rmOk) "Fichier temporaire supprimé" else rmMsg))
            }

            ScriptExecutionReport(
                routerName = routerName,
                host = host,
                mode = ScriptExecutionMode.FTP_IMPORT,
                dryRun = false,
                succeeded = results.count { it.ok },
                failed = results.count { !it.ok },
                durationMs = System.currentTimeMillis() - startMs,
                summary = if (ok) "Script importé et exécuté nativement ($remoteFile)." else "Erreur /import : $msg",
                lines = results
            )
        } finally {
            client.close()
        }
    }

    /**
     * Saves the script inside RouterOS `/system/script` and optionally runs it immediately.
     */
    suspend fun pushToSystemScriptAndRun(
        routerName: String,
        host: String,
        apiPort: Int,
        user: String,
        pass: String,
        scriptName: String,
        rawScript: String,
        runImmediately: Boolean = true
    ): ScriptExecutionReport = withContext(Dispatchers.IO) {
        val startMs = System.currentTimeMillis()
        val safeName = scriptName.replace(Regex("[^a-zA-Z0-9._-]"), "-").ifBlank { "afro-script" }.take(32)
        val results = mutableListOf<ScriptLineResult>()

        val client = RouterOsApiClient(host.trim(), apiPort, timeoutMs = 10000, useTls = (apiPort == 8729))
        if (!client.connectAndLogin(user.trim(), pass)) {
            client.close()
            return@withContext ScriptExecutionReport(
                routerName = routerName,
                host = host,
                mode = ScriptExecutionMode.SYSTEM_SCRIPT,
                dryRun = false,
                succeeded = 0,
                failed = 1,
                durationMs = System.currentTimeMillis() - startMs,
                summary = "API injoignable ($host:$apiPort)",
                lines = listOf(ScriptLineResult(0, "CONNECT", false, "API injoignable"))
            )
        }

        try {
            // Remove existing script with same name if present to avoid duplicate trap
            val existing = client.queryMaps("/system/script/print").firstOrNull { it["name"] == safeName }
            existing?.get(".id")?.let { id ->
                client.executeRawSentence(listOf("/system/script/remove", "=.id=$id"))
            }

            val (addOk, addMsg) = client.executeRawSentence(
                listOf(
                    "/system/script/add",
                    "=name=$safeName",
                    "=policy=ftp,reboot,read,write,policy,test,password,sniff,sensitive,romon",
                    "=source=$rawScript",
                    "=comment=Deploye par AfroWebServ"
                )
            )
            results.add(ScriptLineResult(1, "/system/script/add name=$safeName", addOk, addMsg))

            if (addOk && runImmediately) {
                val (runOk, runMsg) = client.executeRawSentence(
                    listOf("/system/script/run", "=number=$safeName")
                )
                results.add(ScriptLineResult(2, "/system/script/run $safeName", runOk, runMsg))
            }

            ScriptExecutionReport(
                routerName = routerName,
                host = host,
                mode = ScriptExecutionMode.SYSTEM_SCRIPT,
                dryRun = false,
                succeeded = results.count { it.ok },
                failed = results.count { !it.ok },
                durationMs = System.currentTimeMillis() - startMs,
                summary = if (results.all { it.ok }) {
                    if (runImmediately) "Script « $safeName » enregistré et exécuté." else "Script « $safeName » enregistré sur le routeur."
                } else {
                    "Échec : ${results.firstOrNull { !it.ok }?.message}"
                },
                lines = results
            )
        } finally {
            client.close()
        }
    }
}
