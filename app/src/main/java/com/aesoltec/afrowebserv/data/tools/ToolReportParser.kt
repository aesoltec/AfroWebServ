package com.aesoltec.afrowebserv.data.tools

import com.aesoltec.afrowebserv.data.security.assessment.SarifAndReportExporter
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import org.w3c.dom.Element
import org.xml.sax.InputSource
import java.io.StringReader
import java.util.Locale
import javax.xml.parsers.DocumentBuilderFactory

/**
 * Parseur générique transformant les sorties brutes (JSON, XML, REGEX_LINES, RAW_TEXT)
 * en un [ToolStructuredReport] unifié et exploitable sur mobile et en PDF.
 */
object ToolReportParser {

    private val json = Json {
        ignoreUnknownKeys = true
        isLenient = true
    }

    fun parse(
        tool: ToolDefinition,
        rawOutput: String,
        runStatus: ToolRunStatus = ToolRunStatus.COMPLETED
    ): ToolStructuredReport {
        val cleanedRaw = SarifAndReportExporter.redactSecrets(rawOutput).trim()
        if (cleanedRaw.isBlank()) {
            return ToolStructuredReport(
                toolId = tool.id,
                toolName = tool.name,
                statusLabel = runStatus.labelFr,
                summary = "Aucune sortie produite par l'outil.",
                formatUsed = tool.outputFormat,
                findings = emptyList(),
                scorePercent = if (runStatus == ToolRunStatus.COMPLETED) 100 else 0
            )
        }

        val nativePayload = if (cleanedRaw.startsWith("{")) {
            runCatching { json.decodeFromString(NativeDiagnosticJsonPayload.serializer(), cleanedRaw) }.getOrNull()
        } else null

        val parsed = if (nativePayload != null) {
            ToolStructuredReport(
                toolId = tool.id,
                toolName = tool.name,
                statusLabel = nativePayload.status.ifBlank { runStatus.labelFr },
                summary = nativePayload.summary,
                formatUsed = OutputFormat.JSON,
                findings = nativePayload.items
            )
        } else {
            when (tool.outputFormat) {
                OutputFormat.JSON -> parseJson(tool, cleanedRaw, runStatus)
                OutputFormat.XML -> parseXml(tool, cleanedRaw, runStatus)
                OutputFormat.REGEX_LINES -> parseRegexLines(tool, cleanedRaw, runStatus)
                OutputFormat.RAW_TEXT -> parseRawText(tool, cleanedRaw, runStatus)
            }
        }

        return parsed.copy(scorePercent = computeScore(parsed.findings, runStatus))
    }

    private fun parseJson(
        tool: ToolDefinition,
        raw: String,
        runStatus: ToolRunStatus
    ): ToolStructuredReport {
        val nativePayload = runCatching {
            json.decodeFromString(NativeDiagnosticJsonPayload.serializer(), raw)
        }.getOrNull()
        if (nativePayload != null) {
            return ToolStructuredReport(
                toolId = tool.id,
                toolName = tool.name,
                statusLabel = nativePayload.status.ifBlank { runStatus.labelFr },
                summary = nativePayload.summary,
                formatUsed = OutputFormat.JSON,
                findings = nativePayload.items
            )
        }

        val root = runCatching { json.parseToJsonElement(raw) }.getOrNull()
            ?: return parseRawText(tool, raw, runStatus).copy(formatUsed = OutputFormat.JSON)

        val findings = mutableListOf<ToolParsedFinding>()
        extractFindingsFromJson(root, findings)

        if (findings.isEmpty() && root is JsonObject) {
            root.entries.take(25).forEach { (k, v) ->
                val valueStr = when (v) {
                    is JsonPrimitive -> v.contentOrNull ?: v.toString()
                    else -> v.toString().take(180)
                }
                findings += ToolParsedFinding(
                    title = k,
                    severity = mapSeverityString(valueStr),
                    details = valueStr
                )
            }
        }

        val summary = (root as? JsonObject)
            ?.get("summary")
            ?.let { (it as? JsonPrimitive)?.contentOrNull }
            ?: "${findings.size} élément(s) extrait(s) depuis JSON."

        return ToolStructuredReport(
            toolId = tool.id,
            toolName = tool.name,
            statusLabel = runStatus.labelFr,
            summary = summary,
            formatUsed = OutputFormat.JSON,
            findings = findings
        )
    }

    private fun extractFindingsFromJson(element: JsonElement, out: MutableList<ToolParsedFinding>) {
        when (element) {
            is JsonArray -> element.forEach { extractFindingsFromJson(it, out) }
            is JsonObject -> {
                val listKeys = listOf("findings", "items", "results", "checks", "issues", "alerts", "ports")
                var consumedList = false
                for (key in listKeys) {
                    val child = element[key]
                    if (child is JsonArray) {
                        consumedList = true
                        child.forEach { item ->
                            if (item is JsonObject) {
                                val title = item.str("title", "name", "rule", "check", "port", "id")
                                    ?: "Élément $key"
                                val sev = mapSeverityString(item.str("severity", "level", "status", "risk").orEmpty())
                                val details = item.str("details", "description", "message", "evidence", "state")
                                    ?: item.entries.joinToString(" · ") { "${it.key}=${it.value.toString().trim('"')}" }.take(220)
                                val rec = item.str("recommendation", "remediation", "fix").orEmpty()
                                out += ToolParsedFinding(title = title, severity = sev, details = details, recommendation = rec)
                            } else {
                                out += ToolParsedFinding(
                                    title = key,
                                    severity = FindingSeverity.INFO,
                                    details = item.toString().trim('"')
                                )
                            }
                        }
                    }
                }
                if (!consumedList) {
                    val hasDirectFindingShape = element.containsKey("title") || element.containsKey("severity")
                    if (hasDirectFindingShape) {
                        val title = element.str("title", "name", "rule") ?: "Constat"
                        val sev = mapSeverityString(element.str("severity", "level", "status").orEmpty())
                        val details = element.str("details", "description", "message", "evidence")
                            ?: element.toString().take(220)
                        val rec = element.str("recommendation", "remediation").orEmpty()
                        out += ToolParsedFinding(title, sev, details, rec)
                    } else {
                        element.values.forEach { child ->
                            if (child is JsonObject || child is JsonArray) {
                                extractFindingsFromJson(child, out)
                            }
                        }
                    }
                }
            }
            else -> Unit
        }
    }

    private fun parseXml(
        tool: ToolDefinition,
        raw: String,
        runStatus: ToolRunStatus
    ): ToolStructuredReport {
        val findings = mutableListOf<ToolParsedFinding>()
        val parseOk = runCatching {
            val dbf = DocumentBuilderFactory.newInstance().apply {
                runCatching { setFeature("http://apache.org/xml/features/disallow-doctype-decl", true) }
                runCatching { setFeature("http://xml.org/sax/features/external-general-entities", false) }
                runCatching { setFeature("http://xml.org/sax/features/external-parameter-entities", false) }
                isExpandEntityReferences = false
            }
            val doc = dbf.newDocumentBuilder().parse(InputSource(StringReader(raw)))
            val recordTags = setOf("finding", "issue", "item", "check", "port", "alert", "entry", "vulnerability")
            val allElements = doc.getElementsByTagName("*")
            for (i in 0 until allElements.length) {
                val el = allElements.item(i) as? Element ?: continue
                val tag = el.tagName.lowercase(Locale.ROOT)
                if (tag !in recordTags) continue

                val attrs = buildString {
                    val map = el.attributes
                    for (a in 0 until map.length) {
                        val node = map.item(a)
                        if (isNotEmpty()) append(" · ")
                        append("${node.nodeName}=${node.nodeValue}")
                    }
                }

                var childTitle = ""
                var childSev = ""
                var childRec = ""
                val childDetails = StringBuilder()

                val children = el.childNodes
                for (c in 0 until children.length) {
                    val childEl = children.item(c) as? Element ?: continue
                    val cTag = childEl.tagName.lowercase(Locale.ROOT)
                    val cText = childEl.textContent?.trim().orEmpty()
                    if (cText.isEmpty()) continue
                    when (cTag) {
                        "title", "name", "rule" -> if (childTitle.isBlank()) childTitle = cText
                        "severity", "level", "risk" -> if (childSev.isBlank()) childSev = cText
                        "recommendation", "remediation", "fix" -> {
                            if (childRec.isNotEmpty()) childRec += " "
                            childRec += cText
                        }
                        else -> {
                            if (childDetails.isNotEmpty()) childDetails.append(" | ")
                            childDetails.append(cText)
                        }
                    }
                }

                val title = childTitle.ifBlank {
                    el.getAttribute("title").ifBlank {
                        el.getAttribute("name").ifBlank {
                            val portId = el.getAttribute("portid")
                            if (portId.isNotBlank()) "Port $portId/${el.getAttribute("protocol").ifBlank { "tcp" }}" else tag.uppercase(Locale.ROOT)
                        }
                    }
                }
                val sevRaw = childSev.ifBlank {
                    el.getAttribute("severity").ifBlank {
                        el.getAttribute("level").ifBlank { el.getAttribute("state") }
                    }
                }
                val combinedDetails = listOf(attrs, childDetails.toString(), el.textContent?.takeIf { childDetails.isEmpty() }?.trim().orEmpty())
                    .filter { it.isNotBlank() }
                    .distinct()
                    .joinToString(" | ")
                    .ifBlank { "Élément XML détecté." }
                    .take(260)

                findings += ToolParsedFinding(
                    title = title,
                    severity = mapSeverityString(sevRaw),
                    details = combinedDetails,
                    recommendation = childRec.take(260)
                )
            }
        }.isSuccess

        if (!parseOk || findings.isEmpty()) {
            return parseRawText(tool, raw, runStatus).copy(formatUsed = OutputFormat.XML)
        }

        return ToolStructuredReport(
            toolId = tool.id,
            toolName = tool.name,
            statusLabel = runStatus.labelFr,
            summary = "${findings.size} élément(s) extrait(s) depuis XML.",
            formatUsed = OutputFormat.XML,
            findings = findings
        )
    }

    private fun parseRegexLines(
        tool: ToolDefinition,
        raw: String,
        runStatus: ToolRunStatus
    ): ToolStructuredReport {
        val lines = raw.lines().map { it.trim() }.filter { it.isNotBlank() }
        val findings = mutableListOf<ToolParsedFinding>()
        val compiledRules = tool.regexRules.mapNotNull { rule ->
            runCatching { Regex(rule.pattern, setOf(RegexOption.IGNORE_CASE)) to rule }.getOrNull()
        }

        val seenKeys = hashSetOf<String>()
        for (line in lines) {
            var matchedAny = false
            for ((regex, rule) in compiledRules) {
                if (regex.containsMatchIn(line)) {
                    matchedAny = true
                    val key = "${rule.title}|$line"
                    if (seenKeys.add(key)) {
                        findings += ToolParsedFinding(
                            title = rule.title,
                            severity = rule.severity,
                            details = line.take(240),
                            recommendation = rule.recommendation
                        )
                    }
                }
            }
            if (!matchedAny && compiledRules.isEmpty()) {
                val lower = line.lowercase(Locale.ROOT)
                val sev = when {
                    lower.contains("crit") || lower.contains("vuln") || lower.contains("fail") -> FindingSeverity.CRITICAL
                    lower.contains("warn") || lower.contains("moyen") || lower.contains("disabled") -> FindingSeverity.MEDIUM
                    lower.contains("low") || lower.contains("notice") -> FindingSeverity.LOW
                    else -> FindingSeverity.INFO
                }
                if (sev != FindingSeverity.INFO || lines.size <= 30) {
                    findings += ToolParsedFinding(
                        title = line.take(72),
                        severity = sev,
                        details = line
                    )
                }
            }
        }

        // Include non-rule informational lines summary if rules existed but matched nothing
        if (findings.isEmpty()) {
            findings += ToolParsedFinding(
                title = "Aucune anomalie détectée par les règles du profil",
                severity = FindingSeverity.INFO,
                details = lines.take(8).joinToString(" | ").take(260)
            )
        }

        val critCount = findings.count { it.severity == FindingSeverity.CRITICAL }
        val medCount = findings.count { it.severity == FindingSeverity.MEDIUM }
        return ToolStructuredReport(
            toolId = tool.id,
            toolName = tool.name,
            statusLabel = "$critCount critique(s), $medCount moyen(s)",
            summary = "${findings.size} constat(s) structuré(s) sur ${lines.size} ligne(s) analysée(s).",
            formatUsed = OutputFormat.REGEX_LINES,
            findings = findings
        )
    }

    private fun parseRawText(
        tool: ToolDefinition,
        raw: String,
        runStatus: ToolRunStatus
    ): ToolStructuredReport {
        val lines = raw.lines().map { it.trimEnd() }.filter { it.isNotBlank() }
        val findings = mutableListOf<ToolParsedFinding>()

        var currentSection = "Sortie console"
        val buffer = mutableListOf<String>()

        fun flushSection() {
            if (buffer.isEmpty()) return
            val joined = buffer.joinToString("\n").take(320)
            val sev = mapSeverityString(joined)
            findings += ToolParsedFinding(
                title = currentSection,
                severity = sev,
                details = joined
            )
            buffer.clear()
        }

        for (line in lines) {
            val trimmed = line.trim()
            if ((trimmed.startsWith("[") && trimmed.endsWith("]")) || trimmed.startsWith("===")) {
                flushSection()
                currentSection = trimmed.trim('=', ' ', '[', ']').ifBlank { "Section" }
            } else {
                buffer += trimmed
                if (buffer.size >= 8) flushSection()
            }
        }
        flushSection()

        return ToolStructuredReport(
            toolId = tool.id,
            toolName = tool.name,
            statusLabel = runStatus.labelFr,
            summary = "${lines.size} ligne(s) capturée(s) en texte brut.",
            formatUsed = OutputFormat.RAW_TEXT,
            findings = findings
        )
    }

    private fun mapSeverityString(raw: String): FindingSeverity {
        val l = raw.lowercase(Locale.ROOT)
        return when {
            l.contains("crit") || l.contains("high") || l.contains("élevé") || l.contains("error") || l.contains("alert") -> FindingSeverity.CRITICAL
            l.contains("med") || l.contains("moyen") || l.contains("warn") || l.contains("open") -> FindingSeverity.MEDIUM
            l.contains("low") || l.contains("faible") || l.contains("minor") -> FindingSeverity.LOW
            else -> FindingSeverity.INFO
        }
    }

    private fun computeScore(findings: List<ToolParsedFinding>, runStatus: ToolRunStatus): Int {
        if (runStatus == ToolRunStatus.FAILED) return 0
        var score = 100
        findings.forEach { f ->
            score -= when (f.severity) {
                FindingSeverity.CRITICAL -> 25
                FindingSeverity.MEDIUM -> 10
                FindingSeverity.LOW -> 3
                FindingSeverity.INFO -> 0
            }
        }
        return score.coerceIn(0, 100)
    }

    private fun JsonObject.str(vararg keys: String): String? {
        for (k in keys) {
            val prim = this[k] as? JsonPrimitive ?: continue
            val content = prim.contentOrNull
            if (!content.isNullOrBlank()) return content
        }
        return null
    }
}
