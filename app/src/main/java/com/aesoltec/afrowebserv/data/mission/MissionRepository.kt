package com.aesoltec.afrowebserv.data.mission

import android.content.Context
import java.io.File
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class MissionTaskStatus(
    val marker: String,
    val label: String
) {
    TODO("[ ]", "À faire"),
    IN_PROGRESS("[~]", "En cours"),
    DONE("[x]", "Terminé");

    companion object {
        fun fromRaw(raw: String): MissionTaskStatus {
            val trimmed = raw.trim().lowercase(Locale.ROOT)
            return when {
                trimmed.contains("[x]") -> DONE
                trimmed.contains("[~]") || trimmed.contains("en cours") -> IN_PROGRESS
                else -> TODO
            }
        }
    }
}

enum class MissionLot(val label: String) {
    ALL("Tous"),
    RELIABILITY("Fiabilité"),
    SECURITY("Sécurité"),
    PLAY("Google Play"),
    ARCHITECTURE("Architecture"),
    INNOVATION("Innovation")
}

data class MissionTask(
    val id: String,
    val title: String,
    val category: String,
    val lot: MissionLot,
    val status: MissionTaskStatus,
    val commitOrDate: String,
    val shortNotes: String,
    val detailMarkdown: String
)

data class MissionLogEntry(
    val header: String,
    val bodyMarkdown: String
)

data class ParsedMissionDocument(
    val rawMarkdown: String,
    val tasks: List<MissionTask>,
    val logs: List<MissionLogEntry>,
    val isLocallyModified: Boolean,
    val localFilePath: String
)

class MissionRepository(context: Context) {
    private val appContext = context.applicationContext
    private val localDir = File(appContext.filesDir, "mission")
    private val localFile = File(localDir, "mission.md")

    fun loadDocument(): ParsedMissionDocument {
        val modified = localFile.isFile
        val raw = if (modified) {
            runCatching { localFile.readText(Charsets.UTF_8) }.getOrElse { readBundledAsset() }
        } else {
            readBundledAsset()
        }
        return parse(raw, modified)
    }

    fun saveRawMarkdown(markdown: String): ParsedMissionDocument {
        localDir.mkdirs()
        localFile.writeText(markdown, Charsets.UTF_8)
        return parse(markdown, isLocallyModified = true)
    }

    fun importMarkdown(inputStream: InputStream): ParsedMissionDocument {
        val text = inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
        require(text.isNotBlank()) { "Le fichier Markdown importé est vide." }
        return saveRawMarkdown(text)
    }

    fun resetToBundled(): ParsedMissionDocument {
        if (localFile.exists()) {
            localFile.delete()
        }
        val raw = readBundledAsset()
        return parse(raw, isLocallyModified = false)
    }

    fun updateTaskStatus(
        taskId: String,
        newStatus: MissionTaskStatus,
        commitOrDate: String? = null,
        shortNotes: String? = null
    ): ParsedMissionDocument {
        val current = loadDocument()
        val lines = current.rawMarkdown.lines().toMutableList()
        val idToken = "`$taskId`"
        var updated = false

        for (i in lines.indices) {
            val line = lines[i]
            if (line.trimStart().startsWith("|") && line.contains(idToken)) {
                val cols = splitTableRow(line)
                if (cols.size >= 5) {
                    val cat = cols[1].trim()
                    val statusText = "${newStatus.marker} ${newStatus.label}"
                    val dateCol = (commitOrDate ?: todayStamp(newStatus, cols[3].trim())).ifBlank { "—" }
                    val notesCol = (shortNotes ?: cols[4].trim()).ifBlank { "—" }
                    lines[i] = "| ${cols[0].trim()} | $cat | $statusText | $dateCol | $notesCol |"
                    updated = true
                    break
                }
            }
        }

        val nextRaw = if (updated) lines.joinToString("\n") else current.rawMarkdown
        return saveRawMarkdown(nextRaw)
    }

    fun addTask(
        id: String,
        lot: MissionLot,
        title: String,
        filesConcerned: String,
        problem: String,
        expectedFix: String
    ): ParsedMissionDocument {
        val cleanId = id.trim().uppercase(Locale.ROOT).ifBlank {
            "TASK-${System.currentTimeMillis() % 10000}"
        }
        val category = when (lot) {
            MissionLot.RELIABILITY -> "Fiabilité"
            MissionLot.SECURITY -> "Sécurité"
            MissionLot.PLAY -> "Google Play"
            MissionLot.ARCHITECTURE -> "Architecture"
            MissionLot.INNOVATION, MissionLot.ALL -> "Innovation"
        }
        val current = loadDocument()
        val lines = current.rawMarkdown.lines().toMutableList()

        // 1. Insert row at end of tracking table
        val tableRow = "| `$cleanId` | $category | `[ ]` À faire | — | ${title.trim()} |"
        var lastTableIdx = -1
        for (i in lines.indices) {
            val t = lines[i].trim()
            if (t.startsWith("| `")) {
                lastTableIdx = i
            }
        }
        if (lastTableIdx >= 0) {
            lines.add(lastTableIdx + 1, tableRow)
        }

        // 2. Insert detailed section before "## Journal des modifications"
        val detailBlock = buildString {
            appendLine()
            appendLine("### `$cleanId` — ${title.trim()}")
            if (filesConcerned.isNotBlank()) {
                appendLine("- **Fichiers concernés** : ${filesConcerned.trim()}")
            }
            if (problem.isNotBlank()) {
                appendLine("- **Problème / Contexte** : ${problem.trim()}")
            }
            if (expectedFix.isNotBlank()) {
                appendLine("- **Action attendue** : ${expectedFix.trim()}")
            }
        }.trimEnd()

        val journalIdx = lines.indexOfFirst { it.trim().startsWith("## Journal des modifications") }
        if (journalIdx >= 0) {
            lines.add(journalIdx, detailBlock)
            lines.add(journalIdx + 1, "---")
            lines.add(journalIdx + 2, "")
        } else {
            lines.add("")
            lines.add(detailBlock)
        }

        return saveRawMarkdown(lines.joinToString("\n"))
    }

    fun appendLogEntry(
        taskIds: String,
        filesSummary: String,
        technicalSummary: String,
        buildStatus: String,
        testStatus: String,
        attentionPoints: String
    ): ParsedMissionDocument {
        val current = loadDocument()
        val dateStr = SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
        val entry = buildString {
            appendLine()
            appendLine("#### [$dateStr] — Lot / Tâche(s) : `${taskIds.trim().ifBlank { "Général" }}`")
            appendLine("- **Fichiers modifiés / créés / supprimés** :")
            val fileLines = filesSummary.lines().map { it.trim() }.filter { it.isNotEmpty() }
            if (fileLines.isEmpty()) {
                appendLine("  - Aucun fichier listé.")
            } else {
                fileLines.forEach { fl ->
                    val cleaned = fl.removePrefix("-").trim()
                    appendLine("  - $cleaned")
                }
            }
            appendLine("- **Résumé technique** :")
            appendLine("  - ${technicalSummary.trim().ifBlank { "Mise à jour enregistrée depuis AfroWebServ." }}")
            appendLine("- **Vérifications exécutées** :")
            appendLine("  - Build (`./gradlew assembleDebug`) : ${buildStatus.trim().ifBlank { "Non exécuté" }}")
            appendLine("  - Tests unitaires (`./gradlew :app:testDebugUnitTest`) : ${testStatus.trim().ifBlank { "Non exécuté" }}")
            appendLine("- **Points d’attention / Reste à faire** :")
            appendLine("  - ${attentionPoints.trim().ifBlank { "Aucun." }}")
        }.trimEnd()

        val raw = current.rawMarkdown
        val codeBlockStart = raw.indexOf("```markdown")
        val updated = if (codeBlockStart >= 0) {
            val codeBlockEnd = raw.indexOf("```", codeBlockStart + 11)
            if (codeBlockEnd > codeBlockStart) {
                raw.substring(0, codeBlockEnd + 3) + "\n" + entry + raw.substring(codeBlockEnd + 3)
            } else {
                raw.trimEnd() + "\n" + entry + "\n"
            }
        } else {
            raw.trimEnd() + "\n" + entry + "\n"
        }

        return saveRawMarkdown(updated)
    }

    private fun readBundledAsset(): String {
        return runCatching {
            appContext.assets.open("mission.md").bufferedReader(Charsets.UTF_8).use { it.readText() }
        }.getOrElse {
            "# Mission Technique — AfroWebServ\n\nFichier mission.md introuvable dans les assets.\n"
        }
    }

    private fun parse(raw: String, isLocallyModified: Boolean): ParsedMissionDocument {
        val detailsMap = extractTaskDetails(raw)
        val tasks = extractTasksFromTable(raw, detailsMap)
        val logs = extractLogEntries(raw)
        return ParsedMissionDocument(
            rawMarkdown = raw,
            tasks = tasks,
            logs = logs,
            isLocallyModified = isLocallyModified,
            localFilePath = localFile.absolutePath
        )
    }

    private fun extractTaskDetails(raw: String): Map<String, Pair<String, String>> {
        val result = linkedMapOf<String, Pair<String, String>>()
        val headerRegex = Regex("""^###\s+`([^`]+)`\s+[—-]\s+(.+)$""")
        val lines = raw.lines()
        var currentId: String? = null
        var currentTitle = ""
        val buffer = StringBuilder()

        fun flush() {
            val id = currentId ?: return
            result[id] = currentTitle to buffer.toString().trim()
        }

        for (line in lines) {
            val match = headerRegex.matchEntire(line.trim())
            if (match != null) {
                flush()
                currentId = match.groupValues[1].trim()
                currentTitle = match.groupValues[2].trim()
                buffer.clear()
            } else if (currentId != null) {
                if (line.trim().startsWith("## ")) {
                    flush()
                    currentId = null
                    buffer.clear()
                } else if (line.trim() != "---") {
                    buffer.appendLine(line)
                }
            }
        }
        flush()
        return result
    }

    private fun extractTasksFromTable(
        raw: String,
        detailsMap: Map<String, Pair<String, String>>
    ): List<MissionTask> {
        val tasks = mutableListOf<MissionTask>()
        for (line in raw.lines()) {
            val trimmed = line.trim()
            if (!trimmed.startsWith("| `")) continue
            val cols = splitTableRow(trimmed)
            if (cols.size < 5) continue
            val id = cols[0].trim().removeSurrounding("`").trim()
            if (id.isBlank()) continue
            val category = cols[1].trim()
            val status = MissionTaskStatus.fromRaw(cols[2])
            val commitOrDate = cols[3].trim()
            val shortNotes = cols[4].trim()
            val detailPair = detailsMap[id]
            val title = detailPair?.first ?: shortNotes
            val detailMd = detailPair?.second ?: ""
            tasks.add(
                MissionTask(
                    id = id,
                    title = title,
                    category = category,
                    lot = inferLot(id, category),
                    status = status,
                    commitOrDate = commitOrDate,
                    shortNotes = shortNotes,
                    detailMarkdown = detailMd
                )
            )
        }
        return tasks
    }

    private fun extractLogEntries(raw: String): List<MissionLogEntry> {
        val entries = mutableListOf<MissionLogEntry>()
        val lines = raw.lines()
        val historyIdx = lines.indexOfFirst { it.trim().startsWith("### Historique détaillé") }
        if (historyIdx < 0) return emptyList()

        var inTemplateFence = false
        var currentHeader: String? = null
        val buffer = StringBuilder()

        fun flush() {
            val h = currentHeader ?: return
            entries.add(MissionLogEntry(header = h, bodyMarkdown = buffer.toString().trim()))
        }

        for (i in (historyIdx + 1) until lines.size) {
            val line = lines[i]
            val trimmed = line.trim()
            if (trimmed.startsWith("```")) {
                inTemplateFence = !inTemplateFence
                continue
            }
            if (inTemplateFence) continue
            if (trimmed.startsWith("#### ")) {
                flush()
                currentHeader = trimmed.removePrefix("#### ").trim()
                buffer.clear()
            } else if (currentHeader != null) {
                buffer.appendLine(line)
            }
        }
        flush()
        return entries.reversed()
    }

    private fun splitTableRow(line: String): List<String> {
        return line.trim()
            .removePrefix("|")
            .removeSuffix("|")
            .split("|")
    }

    private fun inferLot(id: String, category: String): MissionLot {
        val c = category.lowercase(Locale.ROOT)
        return when {
            id.startsWith("CORR") || c.contains("fiabil") -> MissionLot.RELIABILITY
            id.startsWith("SEC") || c.contains("sécur") || c.contains("secur") -> MissionLot.SECURITY
            id.startsWith("PLAY") || c.contains("play") || c.contains("release") || c.contains("widget") -> MissionLot.PLAY
            id.startsWith("ARCH") || c.contains("arch") || c.contains("test") -> MissionLot.ARCHITECTURE
            id.startsWith("INNOV") || c.contains("innov") -> MissionLot.INNOVATION
            else -> MissionLot.RELIABILITY
        }
    }

    private fun todayStamp(status: MissionTaskStatus, existing: String): String {
        return when (status) {
            MissionTaskStatus.TODO -> "—"
            MissionTaskStatus.IN_PROGRESS, MissionTaskStatus.DONE -> {
                if (existing.isNotBlank() && existing != "—") existing
                else SimpleDateFormat("yyyy-MM-dd", Locale.ROOT).format(Date())
            }
        }
    }
}
