package com.aesoltec.afrowebserv.data.tools

import com.aesoltec.afrowebserv.data.network.NetsUtil
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.descriptors.PrimitiveKind
import kotlinx.serialization.descriptors.PrimitiveSerialDescriptor
import kotlinx.serialization.descriptors.SerialDescriptor
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import java.net.URL
import java.text.Normalizer
import java.util.Locale

private fun normalizeEnumToken(raw: String): String {
    val decomposed = Normalizer.normalize(raw.trim(), Normalizer.Form.NFD)
    val ascii = decomposed.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    return ascii.uppercase(Locale.ROOT).replace(Regex("[^A-Z0-9]"), "")
}

object ToolCategorySerializer : KSerializer<ToolCategory> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("ToolCategory", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: ToolCategory) {
        encoder.encodeString(value.displayName)
    }

    override fun deserialize(decoder: Decoder): ToolCategory {
        val token = normalizeEnumToken(decoder.decodeString())
        return when (token) {
            "NETWORK", "RESEAU", "NET", "TCP", "LAN", "WIFI", "DNS" -> ToolCategory.RESEAU
            "WEB", "WEBAPI", "API", "HTTP", "HTTPS", "TLS", "WEBAPP", "APPWEB" -> ToolCategory.WEB_API
            "DATABASE", "BASEDEDONNEES", "BASEDONNEES", "BDD", "SGBD", "SQL", "NOSQL", "DB" -> ToolCategory.BASE_DE_DONNEES
            "INFRASTRUCTURE", "INFRASTRUCTUREAD", "INFRA", "AD", "ACTIVEDIRECTORY", "LDAP", "SAMBA", "IAM" -> ToolCategory.INFRASTRUCTURE_AD
            "SYSTEM", "SYSTEME", "OS", "LINUX", "SHELL" -> ToolCategory.SYSTEME
            else -> when {
                token.contains("RESEAU") || token.contains("NETWORK") -> ToolCategory.RESEAU
                token.contains("WEB") || token.contains("API") || token.contains("HTTP") -> ToolCategory.WEB_API
                token.contains("BASE") || token.contains("DATA") || token.contains("SGBD") || token.contains("SQL") -> ToolCategory.BASE_DE_DONNEES
                token.contains("INFRA") || token.contains("SAMBA") || token.contains("LDAP") || token.contains("ACTIVEDIRECTORY") -> ToolCategory.INFRASTRUCTURE_AD
                else -> ToolCategory.SYSTEME
            }
        }
    }
}

object ExecutionModeSerializer : KSerializer<ExecutionMode> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("ExecutionMode", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: ExecutionMode) {
        encoder.encodeString(value.name)
    }

    override fun deserialize(decoder: Decoder): ExecutionMode {
        val token = normalizeEnumToken(decoder.decodeString())
        return when {
            token.contains("LOCAL") || token.contains("ARM64") || token.contains("BINARY") -> ExecutionMode.LOCAL_BINARY_ARM64
            token.contains("SSH") || token.contains("REMOTE") -> ExecutionMode.REMOTE_SSH
            else -> ExecutionMode.NATIVE_KOTLIN
        }
    }
}

object OutputFormatSerializer : KSerializer<OutputFormat> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("OutputFormat", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: OutputFormat) {
        encoder.encodeString(value.name)
    }

    override fun deserialize(decoder: Decoder): OutputFormat {
        val token = normalizeEnumToken(decoder.decodeString())
        return when {
            token == "JSON" -> OutputFormat.JSON
            token == "XML" -> OutputFormat.XML
            token.contains("REGEX") -> OutputFormat.REGEX_LINES
            else -> OutputFormat.RAW_TEXT
        }
    }
}

object ParameterTypeSerializer : KSerializer<ParameterType> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("ParameterType", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: ParameterType) {
        encoder.encodeString(value.name)
    }

    override fun deserialize(decoder: Decoder): ParameterType {
        val token = normalizeEnumToken(decoder.decodeString())
        return when (token) {
            "URL", "URI" -> ParameterType.URL
            "IPORHOST", "IP", "HOST", "TARGET", "HOSTNAME" -> ParameterType.IP_OR_HOST
            "PORTLIST", "PORTS", "PORT" -> ParameterType.PORT_LIST
            "INTEGER", "INT", "NUMBER" -> ParameterType.INTEGER
            "BOOLEAN", "BOOL" -> ParameterType.BOOLEAN
            "SELECT", "ENUM", "CHOICE" -> ParameterType.SELECT
            "FILEPATH", "FILE", "PATH" -> ParameterType.FILE_PATH
            else -> ParameterType.TEXT
        }
    }
}

object FindingSeveritySerializer : KSerializer<FindingSeverity> {
    override val descriptor: SerialDescriptor =
        PrimitiveSerialDescriptor("FindingSeverity", PrimitiveKind.STRING)

    override fun serialize(encoder: Encoder, value: FindingSeverity) {
        encoder.encodeString(value.labelFr)
    }

    override fun deserialize(decoder: Decoder): FindingSeverity {
        val token = normalizeEnumToken(decoder.decodeString())
        return when (token) {
            "CRITICAL", "CRITIQUE", "HIGH", "ELEVE" -> FindingSeverity.CRITICAL
            "MEDIUM", "MOYEN", "WARN", "WARNING" -> FindingSeverity.MEDIUM
            "LOW", "FAIBLE", "MINOR" -> FindingSeverity.LOW
            else -> FindingSeverity.INFO
        }
    }
}

@Serializable(with = ToolCategorySerializer::class)
enum class ToolCategory(val displayName: String) {
    RESEAU("Réseau"),
    WEB_API("Web/API"),
    BASE_DE_DONNEES("Base de données"),
    INFRASTRUCTURE_AD("Infrastructure/AD"),
    SYSTEME("Système")
}

@Serializable(with = ExecutionModeSerializer::class)
enum class ExecutionMode(val displayName: String, val badgeLabel: String) {
    NATIVE_KOTLIN("Kotlin Natif (OkHttp / Coroutines)", "Natif"),
    LOCAL_BINARY_ARM64("Binaire CLI ARM64 embarqué", "ARM64"),
    REMOTE_SSH("Serveur Linux distant (SSHJ)", "SSH")
}

@Serializable(with = OutputFormatSerializer::class)
enum class OutputFormat(val displayName: String) {
    JSON("JSON"),
    XML("XML"),
    REGEX_LINES("REGEX_LINES"),
    RAW_TEXT("RAW_TEXT")
}

@Serializable(with = ParameterTypeSerializer::class)
enum class ParameterType {
    URL,
    IP_OR_HOST,
    PORT_LIST,
    INTEGER,
    TEXT,
    BOOLEAN,
    SELECT,
    FILE_PATH
}

@Serializable(with = FindingSeveritySerializer::class)
enum class FindingSeverity(val labelFr: String, val weight: Int) {
    INFO("Info", 0),
    LOW("Faible", 1),
    MEDIUM("Moyen", 2),
    CRITICAL("Critique", 3)
}

@Serializable
data class RegexParseRule(
    val pattern: String,
    val title: String,
    val severity: FindingSeverity = FindingSeverity.INFO,
    val recommendation: String = ""
)

@Serializable
data class ToolParameter(
    val key: String,
    val label: String,
    val type: ParameterType,
    val required: Boolean = true,
    val defaultValue: String = "",
    val placeholder: String = "",
    val helperText: String = "",
    val validationRegex: String = "",
    val options: List<String> = emptyList(),
    val minInt: Int? = null,
    val maxInt: Int? = null
)

@Serializable
data class ToolDefinition(
    val id: String,
    val name: String,
    val category: ToolCategory,
    val description: String,
    val executionMode: ExecutionMode,
    val parameters: List<ToolParameter> = emptyList(),
    val commandTemplate: String,
    val outputFormat: OutputFormat,
    val nativeAction: String = "",
    val binaryName: String = "",
    val resultFilePath: String = "",
    val regexRules: List<RegexParseRule> = emptyList(),
    val timeoutSeconds: Int = 30,
    val requiresScopeAuthorization: Boolean = true
)

@Serializable
data class ToolParsedFinding(
    val title: String,
    val severity: FindingSeverity,
    val details: String,
    val recommendation: String = ""
)

@Serializable
data class ToolStructuredReport(
    val toolId: String,
    val toolName: String,
    val statusLabel: String,
    val summary: String,
    val formatUsed: OutputFormat,
    val findings: List<ToolParsedFinding> = emptyList(),
    val scorePercent: Int = 100
) {
    val criticalCount: Int get() = findings.count { it.severity == FindingSeverity.CRITICAL }
    val mediumCount: Int get() = findings.count { it.severity == FindingSeverity.MEDIUM }
    val lowCount: Int get() = findings.count { it.severity == FindingSeverity.LOW }
    val infoCount: Int get() = findings.count { it.severity == FindingSeverity.INFO }
}

data class ParameterValidationResult(
    val isValid: Boolean,
    val errorsByKey: Map<String, String> = emptyMap(),
    val normalizedValues: Map<String, String> = emptyMap()
)

object ToolParameterValidator {
    private val DANGEROUS_CHARS = listOf(";", "&&", "||", "|", "`", "$(", "\${", ">", "<", "\n", "\r", "\u0000")

    fun containsUnsafeShellSequence(value: String): Boolean =
        DANGEROUS_CHARS.any { value.contains(it) }

    fun validateAll(
        parameters: List<ToolParameter>,
        rawValues: Map<String, String>
    ): ParameterValidationResult {
        val errors = linkedMapOf<String, String>()
        val normalized = linkedMapOf<String, String>()

        for (param in parameters) {
            val raw = (rawValues[param.key] ?: param.defaultValue).trim()
            if (raw.isEmpty()) {
                if (param.required) {
                    errors[param.key] = "Le champ « ${param.label} » est obligatoire."
                } else {
                    normalized[param.key] = ""
                }
                continue
            }

            if (containsUnsafeShellSequence(raw)) {
                errors[param.key] = "Caractères de contrôle ou d'injection interdits dans « ${param.label} »."
                continue
            }

            val typeError = validateTypedValue(param, raw)
            if (typeError != null) {
                errors[param.key] = typeError
                continue
            }

            if (param.validationRegex.isNotBlank()) {
                val compiled = runCatching { Regex(param.validationRegex) }.getOrNull()
                if (compiled != null && !compiled.matches(raw)) {
                    errors[param.key] = "Format invalide pour « ${param.label} »."
                    continue
                }
            }
            normalized[param.key] = raw
        }

        return ParameterValidationResult(
            isValid = errors.isEmpty(),
            errorsByKey = errors,
            normalizedValues = normalized
        )
    }

    private fun validateTypedValue(param: ToolParameter, value: String): String? = when (param.type) {
        ParameterType.URL -> {
            val parsed = runCatching { URL(value) }.getOrNull()
            when {
                parsed == null -> "URL invalide (ex. https://intranet.local)."
                parsed.protocol.lowercase(Locale.ROOT) !in setOf("http", "https") ->
                    "Seuls les protocoles http:// et https:// sont autorisés."
                !parsed.userInfo.isNullOrBlank() ->
                    "Identifiants intégrés dans l'URL interdits."
                parsed.host.isNullOrBlank() -> "Hôte manquant dans l'URL."
                else -> null
            }
        }

        ParameterType.IP_OR_HOST -> {
            val clean = value.removePrefix("[").removeSuffix("]")
            if (!NetsUtil.isSafeHostOrIp(clean)) {
                "Adresse IP ou nom d'hôte invalide."
            } else {
                null
            }
        }

        ParameterType.PORT_LIST -> {
            val ports = parsePortList(value)
            if (ports.isEmpty()) {
                "Indiquez des ports valides entre 1 et 65535 (ex. 22,80,443 ou 8000-8010)."
            } else if (ports.size > 256) {
                "Maximum 256 ports par profil de diagnostic."
            } else {
                null
            }
        }

        ParameterType.INTEGER -> {
            val intVal = value.toIntOrNull()
            when {
                intVal == null -> "Nombre entier attendu."
                param.minInt != null && intVal < param.minInt -> "Valeur minimale : ${param.minInt}."
                param.maxInt != null && intVal > param.maxInt -> "Valeur maximale : ${param.maxInt}."
                else -> null
            }
        }

        ParameterType.BOOLEAN -> {
            if (value.lowercase(Locale.ROOT) !in setOf("true", "false")) {
                "Valeur booléenne attendue (true/false)."
            } else {
                null
            }
        }

        ParameterType.SELECT -> {
            if (param.options.isNotEmpty() && value !in param.options) {
                "Sélectionnez une option valide (${param.options.joinToString(", ")})."
            } else {
                null
            }
        }

        ParameterType.FILE_PATH -> {
            when {
                value.contains("..") -> "Le parcours relatif '..' est interdit."
                value.startsWith("content://") && Regex("^[A-Za-z0-9_./:@%?=&+-]+$").matches(value) -> null
                !Regex("^[A-Za-z0-9_./:@-]+$").matches(value) -> "Chemin de fichier invalide."
                else -> null
            }
        }

        ParameterType.TEXT -> {
            if (value.length > 2048) "Texte trop long (max 2048 caractères)." else null
        }
    }

    fun parsePortList(spec: String): List<Int> {
        val normalizedSpec = spec.replace(Regex("\\s*-\\s*"), "-")
        val result = linkedSetOf<Int>()
        for (rawToken in normalizedSpec.split(',', ';', ' ')) {
            val token = rawToken.trim()
            if (token.isEmpty()) continue
            if (token.contains('-')) {
                val parts = token.split('-', limit = 2)
                val start = parts[0].trim().toIntOrNull() ?: return emptyList()
                val end = parts[1].trim().toIntOrNull() ?: return emptyList()
                if (start !in 1..65535 || end !in 1..65535 || start > end || (end - start) > 256) {
                    return emptyList()
                }
                for (p in start..end) {
                    result += p
                    if (result.size > 256) return result.toList()
                }
            } else {
                val port = token.toIntOrNull() ?: return emptyList()
                if (port !in 1..65535) return emptyList()
                result += port
                if (result.size > 256) return result.toList()
            }
        }
        return result.toList()
    }
}

object CommandTemplateBuilder {
    private val PLACEHOLDER_REGEX = Regex("\\{\\{\\s*([A-Za-z0-9_]+)\\s*\\}\\}")

    /**
     * Tokenizes [commandTemplate] into a discrete ProcessBuilder argv list and substitutes
     * placeholders per token without invoking a system shell.
     */
    fun buildLocalArgv(
        commandTemplate: String,
        values: Map<String, String>
    ): List<String> {
        val rawTokens = tokenize(commandTemplate)
        return rawTokens.mapNotNull { token ->
            val resolved = PLACEHOLDER_REGEX.replace(token) { match ->
                val key = match.groupValues[1]
                val v = values[key].orEmpty()
                require(!ToolParameterValidator.containsUnsafeShellSequence(v)) {
                    "Paramètre non sûr rejeté pour $key"
                }
                v
            }
            resolved.takeIf { it.isNotEmpty() }
        }
    }

    /**
     * Renders a remote command string by POSIX-single-quoting every substituted parameter value.
     */
    fun buildRemoteCommand(
        commandTemplate: String,
        values: Map<String, String>
    ): String {
        return PLACEHOLDER_REGEX.replace(commandTemplate) { match ->
            val key = match.groupValues[1]
            val v = values[key].orEmpty()
            require(!ToolParameterValidator.containsUnsafeShellSequence(v)) {
                "Paramètre non sûr rejeté pour $key"
            }
            posixQuote(v)
        }
    }

    fun renderPathTemplate(
        pathTemplate: String,
        values: Map<String, String>
    ): String {
        if (pathTemplate.isBlank()) return ""
        val rendered = PLACEHOLDER_REGEX.replace(pathTemplate) { match ->
            val key = match.groupValues[1]
            val v = values[key].orEmpty()
            require(!v.contains("..") && !ToolParameterValidator.containsUnsafeShellSequence(v)) {
                "Chemin distant invalide"
            }
            v
        }
        require(!rendered.contains("..")) { "Chemin distant interdit (..)" }
        return rendered
    }

    fun posixQuote(value: String): String {
        if (value.isEmpty()) return "''"
        return "'" + value.replace("'", "'\"'\"'") + "'"
    }

    private fun tokenize(input: String): List<String> {
        val tokens = mutableListOf<String>()
        val current = StringBuilder()
        var quoteChar: Char? = null
        var i = 0
        while (i < input.length) {
            val c = input[i]
            when {
                quoteChar != null -> {
                    if (c == quoteChar) {
                        quoteChar = null
                    } else {
                        current.append(c)
                    }
                }
                c == '\'' || c == '"' -> {
                    quoteChar = c
                }
                c.isWhitespace() -> {
                    if (current.isNotEmpty()) {
                        tokens += current.toString()
                        current.setLength(0)
                    }
                }
                else -> current.append(c)
            }
            i++
        }
        if (current.isNotEmpty()) {
            tokens += current.toString()
        }
        return tokens
    }
}
