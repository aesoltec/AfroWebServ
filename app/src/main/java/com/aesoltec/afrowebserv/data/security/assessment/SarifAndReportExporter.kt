package com.aesoltec.afrowebserv.data.security.assessment

import com.aesoltec.afrowebserv.data.storage.SecurityFindingEntity
import com.aesoltec.afrowebserv.data.util.CsvUtils
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class ImportedSarifFinding(
    val ruleId: String,
    val title: String,
    val target: String,
    val severity: FindingSeverity,
    val description: String,
    val toolName: String
)

/**
 * Import/Export normalisé SARIF 2.1.0, Markdown (exécutif & technique), CSV et JSON
 * avec expurgation systématique des secrets éventuels.
 */
object SarifAndReportExporter {

    private val jsonFormatter = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
    }

    private val SECRET_REDACT_REGEX = Regex(
        """(password|passwd|secret|token|api[_-]?key|community|authorization\s*:\s*bearer)\s*[:=]\s*("[^"]*"|\S+)""",
        RegexOption.IGNORE_CASE
    )

    fun redactSecrets(text: String): String =
        SECRET_REDACT_REGEX.replace(text) { m -> "${m.groupValues[1]}=[EXPURGÉ]" }

    fun exportSarif210(
        scopeName: String,
        findings: List<SecurityFindingEntity>
    ): String {
        val seenRuleIds = HashSet<String>()
        val uniqueRuleFindings = findings.filter { seenRuleIds.add(it.ruleId) }

        val root = buildJsonObject {
            put("\$schema", "https://json.schemastore.org/sarif-2.1.0.json")
            put("version", "2.1.0")
            put("runs", buildJsonArray {
                add(buildJsonObject {
                    put("tool", buildJsonObject {
                        put("driver", buildJsonObject {
                            put("name", "AfroWebServ Security Assessment")
                            put("informationUri", "https://github.com/aesoltec/AfroWebServ")
                            put("rules", buildJsonArray {
                                uniqueRuleFindings.forEach { f ->
                                    add(buildJsonObject {
                                        put("id", f.ruleId)
                                        put("name", f.title)
                                        put("shortDescription", buildJsonObject { put("text", f.title) })
                                        put("help", buildJsonObject { put("text", redactSecrets(f.remediation)) })
                                    })
                                }
                            })
                        })
                    })
                    put("properties", buildJsonObject { put("scope", scopeName) })
                    put("results", buildJsonArray {
                        findings.forEach { f ->
                            val sarifLevel = when (f.severity) {
                                "CRITICAL", "HIGH" -> "error"
                                "MEDIUM" -> "warning"
                                else -> "note"
                            }
                            add(buildJsonObject {
                                put("ruleId", f.ruleId)
                                put("level", sarifLevel)
                                put("message", buildJsonObject {
                                    put("text", redactSecrets("${f.title} — ${f.evidence}"))
                                })
                                put("locations", buildJsonArray {
                                    add(buildJsonObject {
                                        put("physicalLocation", buildJsonObject {
                                            put("artifactLocation", buildJsonObject {
                                                put("uri", f.target)
                                            })
                                        })
                                    })
                                })
                                put("properties", buildJsonObject {
                                    put("severity", f.severity)
                                    put("workflowState", f.workflowState)
                                    put("category", f.category)
                                    if (f.cweId.isNotBlank()) put("cwe", f.cweId)
                                    if (f.owaspRef.isNotBlank()) put("owasp", f.owaspRef)
                                })
                            })
                        }
                    })
                })
            })
        }
        return jsonFormatter.encodeToString(kotlinx.serialization.json.JsonObject.serializer(), root)
    }

    fun parseSarif210(rawJson: String): List<ImportedSarifFinding> {
        val out = mutableListOf<ImportedSarifFinding>()
        val root = jsonFormatter.parseToJsonElement(rawJson).jsonObject
        val runs = root["runs"]?.jsonArray ?: return emptyList()
        for (runEl in runs) {
            val run = runEl.jsonObject
            val driver = run["tool"]?.jsonObject?.get("driver")?.jsonObject
            val toolName = driver?.get("name")?.jsonPrimitive?.contentOrNull
                ?.takeIf { it.isNotBlank() } ?: "Worker Externe"

            val rulesById = hashMapOf<String, String>()
            driver?.get("rules")?.jsonArray?.forEach { rEl ->
                val ruleObj = rEl.jsonObject
                val id = ruleObj["id"]?.jsonPrimitive?.contentOrNull.orEmpty()
                val name = ruleObj["shortDescription"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull
                    ?: ruleObj["name"]?.jsonPrimitive?.contentOrNull
                    ?: id
                if (id.isNotBlank()) rulesById[id] = name
            }

            val results = run["results"]?.jsonArray ?: continue
            results.forEachIndexed { idx, resEl ->
                val res = resEl.jsonObject
                val ruleId = res["ruleId"]?.jsonPrimitive?.contentOrNull ?: "SARIF-$idx"
                val level = (res["level"]?.jsonPrimitive?.contentOrNull ?: "warning").lowercase(Locale.ROOT)
                val sev = when (level) {
                    "error" -> FindingSeverity.HIGH
                    "warning" -> FindingSeverity.MEDIUM
                    else -> FindingSeverity.INFO
                }
                val msg = res["message"]?.jsonObject?.get("text")?.jsonPrimitive?.contentOrNull.orEmpty()
                val uri = res["locations"]?.jsonArray
                    ?.firstOrNull()?.jsonObject
                    ?.get("physicalLocation")?.jsonObject
                    ?.get("artifactLocation")?.jsonObject
                    ?.get("uri")?.jsonPrimitive?.contentOrNull
                    .orEmpty()

                out += ImportedSarifFinding(
                    ruleId = ruleId,
                    title = rulesById[ruleId] ?: ruleId,
                    target = uri.ifBlank { "worker-target" },
                    severity = sev,
                    description = redactSecrets(msg),
                    toolName = toolName
                )
            }
        }
        return out
    }

    fun exportFindingsCsv(findings: List<SecurityFindingEntity>): String {
        val sb = StringBuilder()
        sb.appendLine("Fingerprint,Regle,Categorie,Cible,Severite,Statut,Preuve,Recommandation,CWE,Responsable")
        findings.forEach { f ->
            sb.appendLine(
                listOf(
                    CsvUtils.quote(f.fingerprint),
                    CsvUtils.quote(f.ruleId),
                    CsvUtils.quote(f.category),
                    CsvUtils.quote(f.target),
                    CsvUtils.quote(f.severity),
                    CsvUtils.quote(f.workflowState),
                    CsvUtils.quote(redactSecrets(f.evidence)),
                    CsvUtils.quote(redactSecrets(f.remediation)),
                    CsvUtils.quote(f.cweId),
                    CsvUtils.quote(f.assignee)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun exportMarkdownReport(
        scopeName: String,
        score: AfroWebServSecurityScore,
        findings: List<SecurityFindingEntity>
    ): String {
        val now = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date())
        val sb = StringBuilder()
        sb.appendLine("# Rapport d'Audit de Sécurité — AfroWebServ")
        sb.appendLine()
        sb.appendLine("- **Date** : $now")
        sb.appendLine("- **Périmètre** : ${scopeName.ifBlank { "Non spécifié" }}")
        sb.appendLine("- **AfroWebServ Security Score** : **${score.overallScore}/100** (Confiance : ${score.confidencePercent}%, ${score.evaluatedDomainsCount}/${score.totalDomainsCount} domaines)")
        sb.appendLine("- **Note méthodologique** : ${score.methodologyNote}")
        sb.appendLine()
        sb.appendLine("## Synthèse Exécutive par Domaine")
        score.domains.forEach { d ->
            sb.appendLine("- **${d.domain}** : ${d.score?.let { "$it/100" } ?: "Non évalué"} — ${d.detail}")
        }
        sb.appendLine()
        sb.appendLine("## Constats & Suivi de Remédiation (${findings.size})")
        if (findings.isEmpty()) {
            sb.appendLine("_Aucun constat enregistré._")
        } else {
            findings.forEach { f ->
                sb.appendLine("### [${f.severity}] ${f.ruleId} — ${f.title}")
                sb.appendLine("- **Cible** : `${f.target}` | **Statut** : `${f.workflowState}` | **Catégorie** : ${f.category}")
                if (f.cweId.isNotBlank()) sb.appendLine("- **Référence** : ${f.cweId} ${f.owaspRef}")
                sb.appendLine("- **Preuve (expurgée)** : ${redactSecrets(f.evidence)}")
                sb.appendLine("- **Remédiation** : ${redactSecrets(f.remediation)}")
                sb.appendLine()
            }
        }
        return sb.toString()
    }
}
