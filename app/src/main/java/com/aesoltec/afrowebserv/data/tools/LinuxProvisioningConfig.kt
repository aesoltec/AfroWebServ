package com.aesoltec.afrowebserv.data.tools

import android.content.Context

enum class ProvisioningPreset(
    val labelFr: String,
    val descriptionFr: String
) {
    APT_PACKAGES(
        labelFr = "Paquets APT",
        descriptionFr = "sudo apt update && sudo apt install -y <paquets>"
    ),
    REMOTE_SCRIPT(
        labelFr = "Script distant",
        descriptionFr = "Exécute un script présent sur le serveur (ex. ~/setup_tools.sh)"
    ),
    CUSTOM_COMMAND(
        labelFr = "Commande libre",
        descriptionFr = "Commande système d'administration configurée manuellement"
    )
}

data class LinuxProvisioningConfig(
    val preset: ProvisioningPreset = ProvisioningPreset.APT_PACKAGES,
    val packagesList: String = DEFAULT_APT_PACKAGES,
    val scriptPath: String = DEFAULT_SCRIPT_PATH,
    val customCommand: String = DEFAULT_CUSTOM_COMMAND,
    val timeoutSeconds: Int = 300
) {
    fun buildEffectiveCommand(): String = when (preset) {
        ProvisioningPreset.APT_PACKAGES -> {
            val packages = normalizePackages(packagesList)
            if (packages.isEmpty()) "" else "sudo apt update && sudo apt install -y ${packages.joinToString(" ")}"
        }
        ProvisioningPreset.REMOTE_SCRIPT -> buildSafeScriptInvocation(scriptPath.trim())
        ProvisioningPreset.CUSTOM_COMMAND -> customCommand.trim()
    }

    fun validate(): String? = when (preset) {
        ProvisioningPreset.APT_PACKAGES -> {
            val rawTokens = packagesList.trim().split(Regex("[\\s,;]+")).filter { it.isNotEmpty() }
            when {
                rawTokens.isEmpty() -> "Indiquez au moins un paquet système à installer."
                rawTokens.any { !PACKAGE_NAME_REGEX.matches(it) } ->
                    "Nom de paquet invalide (caractères autorisés : lettres, chiffres, ., +, _, -)."
                else -> null
            }
        }
        ProvisioningPreset.REMOTE_SCRIPT -> {
            val clean = scriptPath.trim()
            when {
                clean.isEmpty() -> "Indiquez le chemin du script distant (ex. ~/setup_tools.sh)."
                clean.contains("..") -> "Le parcours relatif '..' est interdit."
                !SCRIPT_PATH_REGEX.matches(clean) ->
                    "Chemin de script invalide (ex. ~/setup_tools.sh ou /opt/scripts/setup.sh)."
                else -> null
            }
        }
        ProvisioningPreset.CUSTOM_COMMAND -> {
            val clean = customCommand.trim()
            when {
                clean.isEmpty() -> "La commande de provisionnement ne peut pas être vide."
                clean.contains('\u0000') -> "Caractère nul interdit dans la commande."
                else -> null
            }
        }
    }

    fun toToolDefinition(): ToolDefinition {
        val cmd = buildEffectiveCommand()
        return ToolDefinition(
            id = "linux_server_provisioning",
            name = "Provisionnement Serveur Linux",
            category = ToolCategory.SYSTEME,
            description = "Mise à jour et installation des utilitaires d'administration et de diagnostic sur le serveur Linux distant via SSH.",
            executionMode = ExecutionMode.REMOTE_SSH,
            commandTemplate = cmd,
            outputFormat = OutputFormat.RAW_TEXT,
            timeoutSeconds = timeoutSeconds.coerceIn(30, 300),
            requiresScopeAuthorization = false
        )
    }

    companion object {
        const val DEFAULT_APT_PACKAGES = "curl dnsutils iputils-ping netcat-openbsd jq openssl traceroute whois"
        const val DEFAULT_SCRIPT_PATH = "~/setup_tools.sh"
        const val DEFAULT_CUSTOM_COMMAND = "sudo apt update && sudo apt install -y $DEFAULT_APT_PACKAGES"

        private val PACKAGE_NAME_REGEX = Regex("^[a-zA-Z0-9][a-zA-Z0-9.+_-]{0,63}$")
        private val SCRIPT_PATH_REGEX = Regex("^(?:~/)?[A-Za-z0-9_./-]+$")

        fun normalizePackages(raw: String): List<String> =
            raw.trim()
                .split(Regex("[\\s,;]+"))
                .map { it.trim() }
                .filter { it.isNotEmpty() && PACKAGE_NAME_REGEX.matches(it) }
                .distinct()

        fun buildSafeScriptInvocation(rawPath: String): String {
            val clean = rawPath.trim()
            if (clean.isEmpty() || clean.contains("..") || !SCRIPT_PATH_REGEX.matches(clean)) return ""
            val quotedTarget = if (clean.startsWith("~/")) {
                "\"\$HOME/${clean.removePrefix("~/")}\""
            } else {
                CommandTemplateBuilder.posixQuote(clean)
            }
            return "if [ ! -f $quotedTarget ]; then echo \"Script introuvable : $clean\" >&2; exit 127; fi; " +
                "if [ -x $quotedTarget ]; then $quotedTarget; else bash $quotedTarget; fi"
        }
    }
}

class LinuxProvisioningConfigStore(context: Context) {

    private val prefs = context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    fun load(): LinuxProvisioningConfig {
        val presetName = prefs.getString(KEY_PRESET, ProvisioningPreset.APT_PACKAGES.name).orEmpty()
        val preset = runCatching { ProvisioningPreset.valueOf(presetName) }
            .getOrDefault(ProvisioningPreset.APT_PACKAGES)
        val packages = prefs.getString(KEY_PACKAGES, LinuxProvisioningConfig.DEFAULT_APT_PACKAGES)
            ?: LinuxProvisioningConfig.DEFAULT_APT_PACKAGES
        val scriptPath = prefs.getString(KEY_SCRIPT_PATH, LinuxProvisioningConfig.DEFAULT_SCRIPT_PATH)
            ?: LinuxProvisioningConfig.DEFAULT_SCRIPT_PATH
        val customCommand = prefs.getString(KEY_CUSTOM_COMMAND, LinuxProvisioningConfig.DEFAULT_CUSTOM_COMMAND)
            ?: LinuxProvisioningConfig.DEFAULT_CUSTOM_COMMAND
        val timeoutSeconds = prefs.getInt(KEY_TIMEOUT_SECONDS, 300).coerceIn(30, 300)

        return LinuxProvisioningConfig(
            preset = preset,
            packagesList = packages,
            scriptPath = scriptPath,
            customCommand = customCommand,
            timeoutSeconds = timeoutSeconds
        )
    }

    fun save(config: LinuxProvisioningConfig) {
        prefs.edit()
            .putString(KEY_PRESET, config.preset.name)
            .putString(KEY_PACKAGES, config.packagesList.trim())
            .putString(KEY_SCRIPT_PATH, config.scriptPath.trim())
            .putString(KEY_CUSTOM_COMMAND, config.customCommand.trim())
            .putInt(KEY_TIMEOUT_SECONDS, config.timeoutSeconds.coerceIn(30, 300))
            .apply()
    }

    companion object {
        private const val PREFS_NAME = "afrowebserv_linux_provisioning_v1"
        private const val KEY_PRESET = "preset"
        private const val KEY_PACKAGES = "packages_list"
        private const val KEY_SCRIPT_PATH = "script_path"
        private const val KEY_CUSTOM_COMMAND = "custom_command"
        private const val KEY_TIMEOUT_SECONDS = "timeout_seconds"
    }
}
