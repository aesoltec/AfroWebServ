package com.aesoltec.afrowebserv.data.tools

import android.content.Context
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.File
import java.util.Locale
import java.util.zip.ZipInputStream

data class NamedPackBytes(
    val fileName: String,
    val bytes: ByteArray
)

data class ToolPackImportResult(
    val importedTools: List<ToolDefinition>,
    val skippedEntries: List<String>,
    val reloadedTotalCount: Int
)

class ToolProfileRepository(private val context: Context) {

    private val json = Json {
        ignoreUnknownKeys = true
        coerceInputValues = true
        isLenient = true
    }

    fun getExternalCustomToolsDir(): File? =
        runCatching {
            context.getExternalFilesDir(CUSTOM_TOOLS_EXTERNAL_DIR)?.apply {
                if (!exists()) mkdirs()
            }
        }.getOrNull()

    fun getExternalCustomToolsDisplayPath(): String =
        getExternalCustomToolsDir()?.absolutePath
            ?: "/Android/data/${context.packageName}/files/$CUSTOM_TOOLS_EXTERNAL_DIR/"

    suspend fun loadToolProfiles(): List<ToolDefinition> = withContext(Dispatchers.IO) {
        val result = mutableListOf<ToolDefinition>()
        val assetFiles = runCatching { context.assets.list(TOOLS_ASSET_DIR)?.toList().orEmpty() }
            .getOrDefault(emptyList())
            .filter { it.endsWith(".json", ignoreCase = true) }
            .sorted()

        for (fileName in assetFiles) {
            val raw = runCatching {
                context.assets.open("$TOOLS_ASSET_DIR/$fileName").bufferedReader(Charsets.UTF_8).use { it.readText() }
            }.getOrNull() ?: continue
            parseToolDefinition(raw)?.let { result += it }
        }

        // Load JSON plugins imported inside internal filesDir/tools/
        loadDirectoryInto(File(context.filesDir, TOOLS_ASSET_DIR), result)

        // Load user-provided JSON plugins dropped into /Android/data/<pkg>/files/custom_tools/
        getExternalCustomToolsDir()?.let { externalDir ->
            loadDirectoryInto(externalDir, result)
        }

        result.sortedWith(compareBy({ it.category.ordinal }, { it.name }))
    }

    private fun loadDirectoryInto(dir: File, target: MutableList<ToolDefinition>) {
        if (!dir.exists() || !dir.isDirectory) return
        dir.listFiles()
            ?.filter { it.isFile && it.name.endsWith(".json", ignoreCase = true) }
            ?.sortedBy { it.name }
            ?.forEach { file ->
                val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return@forEach
                parseToolDefinition(raw)?.let { parsed ->
                    target.removeAll { it.id == parsed.id }
                    target += parsed
                }
            }
    }

    fun parseToolDefinition(rawJson: String): ToolDefinition? =
        Companion.parseToolDefinition(rawJson)

    fun validateToolDefinition(rawJson: String): Result<ToolDefinition> =
        Companion.validateToolDefinition(rawJson)

    suspend fun importCustomProfile(rawJson: String): Result<ToolDefinition> = withContext(Dispatchers.IO) {
        val parsed = Companion.validateToolDefinition(rawJson).getOrElse { return@withContext Result.failure(it) }
        persistProfileJsonToDirs(
            toolId = parsed.id,
            rawJson = rawJson,
            externalCustomToolsDir = getExternalCustomToolsDir(),
            internalToolsDir = File(context.filesDir, TOOLS_ASSET_DIR).apply { mkdirs() }
        )
        notifyProfilesUpdated()
        Result.success(parsed)
    }

    suspend fun importPackFromUris(uris: List<Uri>): ToolPackImportResult = withContext(Dispatchers.IO) {
        val namedBytes = mutableListOf<NamedPackBytes>()
        val readErrors = mutableListOf<String>()

        uris.forEachIndexed { index, uri ->
            val name = resolveDisplayName(uri) ?: "fichier_${index + 1}"
            val bytes = runCatching {
                context.contentResolver.openInputStream(uri)?.use { input ->
                    readBoundedBytes(input, MAX_SOURCE_FILE_BYTES)
                }
            }.getOrNull()

            if (bytes == null) {
                readErrors += "$name : lecture impossible ou fichier > 20 Mo"
            } else {
                namedBytes += NamedPackBytes(fileName = name, bytes = bytes)
            }
        }

        val packResult = importPackFromBytes(namedBytes)
        ToolPackImportResult(
            importedTools = packResult.importedTools,
            skippedEntries = readErrors + packResult.skippedEntries,
            reloadedTotalCount = packResult.reloadedTotalCount
        )
    }

    suspend fun importPackFromBytes(items: List<NamedPackBytes>): ToolPackImportResult = withContext(Dispatchers.IO) {
        val extDir = getExternalCustomToolsDir()
        val internalDir = File(context.filesDir, TOOLS_ASSET_DIR).apply { mkdirs() }
        val packResult = importPackIntoDirectories(
            items = items,
            externalCustomToolsDir = extDir,
            internalToolsDir = internalDir
        )
        if (packResult.importedTools.isNotEmpty()) {
            notifyProfilesUpdated()
        }
        val reloaded = loadToolProfiles()
        packResult.copy(reloadedTotalCount = reloaded.size)
    }

    private fun resolveDisplayName(uri: Uri): String? =
        runCatching {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    if (idx >= 0) cursor.getString(idx) else null
                } else null
            }
        }.getOrNull() ?: uri.lastPathSegment?.substringAfterLast('/')

    companion object {
        const val TOOLS_ASSET_DIR = "tools"
        const val CUSTOM_TOOLS_EXTERNAL_DIR = "custom_tools"
        private const val MAX_SOURCE_FILE_BYTES = 20 * 1024 * 1024
        private const val MAX_JSON_ENTRY_BYTES = 512 * 1024
        private const val MAX_ZIP_JSON_ENTRIES = 100
        private const val MAX_ZIP_TOTAL_ENTRIES = 500
        private val ID_REGEX = Regex("^[a-zA-Z0-9_-]{2,64}$")
        private val SAFE_BINARY_NAME_REGEX = Regex("^lib[a-zA-Z0-9_-]+\\.so$")
        val SUPPORTED_NATIVE_ACTIONS = setOf(
            "http_tls_headers",
            "tcp_dns_inventory",
            "web_dir_enum",
            "web_db_diagnostic"
        )

        private val sharedJson = Json {
            ignoreUnknownKeys = true
            coerceInputValues = true
            isLenient = true
        }

        private val _profileVersionFlow = MutableStateFlow(0L)
        val profileVersionFlow: StateFlow<Long> = _profileVersionFlow.asStateFlow()

        fun notifyProfilesUpdated() {
            _profileVersionFlow.value = _profileVersionFlow.value + 1L
        }

        fun parseToolDefinition(rawJson: String): ToolDefinition? =
            runCatching { sharedJson.decodeFromString(ToolDefinition.serializer(), rawJson) }.getOrNull()

        fun validateToolDefinition(rawJson: String): Result<ToolDefinition> {
            val parsed = runCatching { sharedJson.decodeFromString(ToolDefinition.serializer(), rawJson) }
                .getOrElse {
                    return Result.failure(IllegalArgumentException("JSON invalide : ${it.message}"))
                }

            if (parsed.id.isBlank() || !ID_REGEX.matches(parsed.id)) {
                return Result.failure(
                    IllegalArgumentException("Identifiant d'outil invalide « ${parsed.id} » (2 à 64 caractères alphanumériques, _ ou -).")
                )
            }
            if (parsed.name.isBlank() || parsed.commandTemplate.isBlank()) {
                return Result.failure(
                    IllegalArgumentException("Nom et modèle de commande obligatoires pour « ${parsed.id} ».")
                )
            }
            if (parsed.timeoutSeconds !in 5..300) {
                return Result.failure(
                    IllegalArgumentException("timeoutSeconds hors plage (5..300 s) pour « ${parsed.id} ».")
                )
            }
            if (parsed.executionMode == ExecutionMode.NATIVE_KOTLIN && parsed.nativeAction !in SUPPORTED_NATIVE_ACTIONS) {
                return Result.failure(
                    IllegalArgumentException("nativeAction non reconnue « ${parsed.nativeAction} » pour « ${parsed.id} ».")
                )
            }
            if (parsed.executionMode == ExecutionMode.LOCAL_BINARY_ARM64 && !SAFE_BINARY_NAME_REGEX.matches(parsed.binaryName.trim())) {
                return Result.failure(
                    IllegalArgumentException("binaryName invalide « ${parsed.binaryName} » (attendu : lib*.so dans jniLibs).")
                )
            }
            if (parsed.resultFilePath.contains("..")) {
                return Result.failure(
                    IllegalArgumentException("resultFilePath interdit (..) pour « ${parsed.id} ».")
                )
            }
            parsed.parameters.forEach { param ->
                if (param.validationRegex.isNotBlank() && runCatching { Regex(param.validationRegex) }.isFailure) {
                    return Result.failure(
                        IllegalArgumentException("Expression régulière invalide sur le paramètre « ${param.key} ».")
                    )
                }
            }
            parsed.regexRules.forEach { rule ->
                if (runCatching { Regex(rule.pattern) }.isFailure) {
                    return Result.failure(
                        IllegalArgumentException("Expression régulière invalide dans regexRules : « ${rule.pattern} ».")
                    )
                }
            }
            return Result.success(parsed)
        }

        fun loadDirectoryInto(dir: File, target: MutableList<ToolDefinition>) {
            if (!dir.exists() || !dir.isDirectory) return
            dir.listFiles()
                ?.filter { it.isFile && it.name.endsWith(".json", ignoreCase = true) }
                ?.sortedBy { it.name }
                ?.forEach { file ->
                    val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrNull() ?: return@forEach
                    parseToolDefinition(raw)?.let { parsed ->
                        target.removeAll { it.id == parsed.id }
                        target += parsed
                    }
                }
        }

        internal fun importPackIntoDirectories(
            items: List<NamedPackBytes>,
            externalCustomToolsDir: File?,
            internalToolsDir: File?
        ): ToolPackImportResult {
            val importedById = linkedMapOf<String, ToolDefinition>()
            val skipped = mutableListOf<String>()

            for (item in items) {
                if (isZipPayload(item.fileName, item.bytes)) {
                    processZipArchive(
                        archiveName = item.fileName,
                        zipBytes = item.bytes,
                        externalCustomToolsDir = externalCustomToolsDir,
                        internalToolsDir = internalToolsDir,
                        importedById = importedById,
                        skipped = skipped
                    )
                } else {
                    processSingleJsonBytes(
                        entryName = item.fileName,
                        bytes = item.bytes,
                        externalCustomToolsDir = externalCustomToolsDir,
                        internalToolsDir = internalToolsDir,
                        importedById = importedById,
                        skipped = skipped
                    )
                }
            }

            val reloadedFromDirs = mutableListOf<ToolDefinition>()
            internalToolsDir?.let { loadDirectoryInto(it, reloadedFromDirs) }
            externalCustomToolsDir?.let { loadDirectoryInto(it, reloadedFromDirs) }

            return ToolPackImportResult(
                importedTools = importedById.values.toList(),
                skippedEntries = skipped,
                reloadedTotalCount = reloadedFromDirs.size
            )
        }

        private fun processZipArchive(
            archiveName: String,
            zipBytes: ByteArray,
            externalCustomToolsDir: File?,
            internalToolsDir: File?,
            importedById: MutableMap<String, ToolDefinition>,
            skipped: MutableList<String>
        ) {
            var jsonEntryCount = 0
            var totalEntryCount = 0
            runCatching {
                ZipInputStream(ByteArrayInputStream(zipBytes)).use { zis ->
                    var entry = zis.nextEntry
                    while (entry != null) {
                        totalEntryCount++
                        if (totalEntryCount > MAX_ZIP_TOTAL_ENTRIES) {
                            skipped += "$archiveName : trop d'entrées dans l'archive (> $MAX_ZIP_TOTAL_ENTRIES)"
                            break
                        }
                        val entryName = entry.name.orEmpty()
                        if (!entry.isDirectory && isAllowedZipJsonEntry(entryName)) {
                            jsonEntryCount++
                            if (jsonEntryCount > MAX_ZIP_JSON_ENTRIES) {
                                skipped += "$archiveName : limite de $MAX_ZIP_JSON_ENTRIES fichiers JSON atteinte"
                                break
                            }
                            val contentBytes = readBoundedBytes(zis, MAX_JSON_ENTRY_BYTES)
                            if (contentBytes == null) {
                                skipped += "$entryName : fichier JSON trop volumineux (> 512 Ko)"
                            } else {
                                processSingleJsonBytes(
                                    entryName = entryName,
                                    bytes = contentBytes,
                                    externalCustomToolsDir = externalCustomToolsDir,
                                    internalToolsDir = internalToolsDir,
                                    importedById = importedById,
                                    skipped = skipped
                                )
                            }
                        }
                        zis.closeEntry()
                        entry = zis.nextEntry
                    }
                }
            }.onFailure { err ->
                skipped += "$archiveName : archive ZIP invalide (${err.message ?: "erreur lecture"})"
            }

            if (jsonEntryCount == 0 && skipped.none { it.startsWith(archiveName) }) {
                skipped += "$archiveName : aucun fichier .json trouvé dans l'archive"
            }
        }

        private fun processSingleJsonBytes(
            entryName: String,
            bytes: ByteArray,
            externalCustomToolsDir: File?,
            internalToolsDir: File?,
            importedById: MutableMap<String, ToolDefinition>,
            skipped: MutableList<String>
        ) {
            val rawJson = bytes.toString(Charsets.UTF_8).removePrefix("\uFEFF").trim()
            if (rawJson.isEmpty()) {
                skipped += "$entryName : fichier vide"
                return
            }
            val validation = validateToolDefinition(rawJson)
            validation.onSuccess { tool ->
                persistProfileJsonToDirs(tool.id, rawJson, externalCustomToolsDir, internalToolsDir)
                importedById[tool.id] = tool
            }.onFailure { err ->
                skipped += "$entryName : ${err.message ?: "profil invalide"}"
            }
        }

        private fun persistProfileJsonToDirs(
            toolId: String,
            rawJson: String,
            externalCustomToolsDir: File?,
            internalToolsDir: File?
        ) {
            val safeFileName = "$toolId.json"
            val targetDir = externalCustomToolsDir ?: internalToolsDir ?: return
            if (!targetDir.exists()) targetDir.mkdirs()
            File(targetDir, safeFileName).writeText(rawJson, Charsets.UTF_8)
        }

        private fun isAllowedZipJsonEntry(entryName: String): Boolean {
            val normalized = entryName.replace('\\', '/')
            if (normalized.contains("..") || normalized.startsWith("/")) return false
            val leafName = normalized.substringAfterLast('/')
            if (normalized.startsWith("__MACOSX/") || leafName.startsWith("._")) return false
            return leafName.lowercase(Locale.ROOT).endsWith(".json")
        }

        private fun isZipPayload(fileName: String, bytes: ByteArray): Boolean {
            if (fileName.lowercase(Locale.ROOT).endsWith(".zip")) return true
            return bytes.size >= 4 &&
                bytes[0] == 0x50.toByte() &&
                bytes[1] == 0x4B.toByte() &&
                (bytes[2] == 0x03.toByte() || bytes[2] == 0x05.toByte() || bytes[2] == 0x07.toByte())
        }

        private fun readBoundedBytes(input: java.io.InputStream, maxBytes: Int): ByteArray? {
            val buffer = ByteArray(8192)
            val out = ByteArrayOutputStream()
            var total = 0
            while (true) {
                val read = input.read(buffer)
                if (read <= 0) break
                total += read
                if (total > maxBytes) return null
                out.write(buffer, 0, read)
            }
            return out.toByteArray()
        }
    }
}
