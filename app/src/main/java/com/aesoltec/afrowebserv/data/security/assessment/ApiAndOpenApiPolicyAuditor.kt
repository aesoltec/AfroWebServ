package com.aesoltec.afrowebserv.data.security.assessment

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.util.Locale

data class ApiSpecFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val location: String,
    val remediation: String,
    val owaspApiRef: String
)

data class ApiPolicyAuditReport(
    val specTitle: String,
    val specVersion: String,
    val endpointsCount: Int,
    val findings: List<ApiSpecFinding>,
    val score: Int,
    val error: String? = null
)

/**
 * Auditeur statique hors-ligne de spécifications OpenAPI / Swagger JSON (`DEF-15`).
 * Complément défensif aligné OWASP API Security Top 10 (2023).
 * Zéro fuzzing, zéro requête active, zéro payload d'attaque.
 */
object ApiAndOpenApiPolicyAuditor {

    private val SENSITIVE_QUERY_NAMES = setOf(
        "password", "passwd", "pwd", "pass", "token", "access_token",
        "refresh_token", "api_key", "apikey", "secret", "jwt", "auth", "key"
    )
    private val SENSITIVE_PATH_KEYWORDS = listOf(
        "/admin", "/actuator", "/debug", "/metrics", "/swagger", "/internal", "/backup", "/console"
    )
    private val HTTP_METHODS = setOf("get", "post", "put", "patch", "delete", "head", "options")

    fun analyzeOpenApiJson(rawJson: String): ApiPolicyAuditReport {
        val clean = rawJson.trim()
        if (clean.isEmpty()) {
            return ApiPolicyAuditReport("—", "—", 0, emptyList(), 0, "Collez ou importez un fichier OpenAPI / Swagger JSON.")
        }

        val root = runCatching { Json.parseToJsonElement(clean).jsonObject }.getOrNull()
            ?: return ApiPolicyAuditReport("—", "—", 0, emptyList(), 0, "JSON OpenAPI/Swagger invalide.")

        val openApiVer = root["openapi"]?.jsonPrimitive?.content
            ?: root["swagger"]?.jsonPrimitive?.content
            ?: "Inconnue"
        val infoObj = root["info"] as? JsonObject
        val specTitle = infoObj?.get("title")?.jsonPrimitive?.content ?: "API sans titre"

        val findings = mutableListOf<ApiSpecFinding>()

        // 1. Check servers / schemes for cleartext HTTP
        val servers = root["servers"] as? JsonArray
        servers?.forEach { elem ->
            val url = (elem as? JsonObject)?.get("url")?.jsonPrimitive?.content.orEmpty()
            if (url.startsWith("http://", ignoreCase = true) &&
                !url.contains("localhost", ignoreCase = true) &&
                !url.contains("127.0.0.1")
            ) {
                findings += ApiSpecFinding(
                    ruleId = "API-CLEARTEXT-SERVER",
                    title = "Serveur API exposé en HTTP non chiffré",
                    severity = FindingSeverity.HIGH,
                    location = url.take(90),
                    remediation = "Imposez HTTPS (TLS 1.2/1.3) pour tous les environnements exposés.",
                    owaspApiRef = "API8:2023"
                )
            }
        }
        val schemes = root["schemes"] as? JsonArray
        if (schemes != null && schemes.any { it.jsonPrimitive.content.equals("http", ignoreCase = true) }) {
            findings += ApiSpecFinding(
                ruleId = "API-SWAGGER-HTTP",
                title = "Schéma Swagger 2.0 `http` autorisé",
                severity = FindingSeverity.HIGH,
                location = "schemes",
                remediation = "Conservez uniquement `\"https\"` dans `schemes`.",
                owaspApiRef = "API8:2023"
            )
        }

        // 2. Check global security definition presence
        val globalSecurity = (root["security"] as? JsonArray)?.takeIf { it.isNotEmpty() }
        val securitySchemes = ((root["components"] as? JsonObject)?.get("securitySchemes") as? JsonObject)
            ?: (root["securityDefinitions"] as? JsonObject)
        if (securitySchemes == null || securitySchemes.isEmpty()) {
            findings += ApiSpecFinding(
                ruleId = "API-NO-SEC-SCHEMES",
                title = "Aucun schéma d'authentification déclaré (`securitySchemes`)",
                severity = FindingSeverity.HIGH,
                location = "components.securitySchemes",
                remediation = "Définissez un schéma d'authentification robuste (OAuth2 / OIDC / Bearer JWT).",
                owaspApiRef = "API2:2023"
            )
        }

        // 3. Inspect paths & operations
        val pathsObj = root["paths"] as? JsonObject
        var endpointCount = 0
        pathsObj?.entries?.forEach { (pathKey, pathVal) ->
            val pathObj = pathVal as? JsonObject ?: return@forEach
            val lowerPath = pathKey.lowercase(Locale.ROOT)
            val isSensitivePath = SENSITIVE_PATH_KEYWORDS.any { lowerPath.contains(it) }

            pathObj.entries.forEach { (methodKey, opVal) ->
                val method = methodKey.lowercase(Locale.ROOT)
                if (method !in HTTP_METHODS) return@forEach
                endpointCount++
                val opObj = opVal as? JsonObject ?: return@forEach
                val opLabel = "${method.uppercase(Locale.ROOT)} $pathKey"

                val opSecurity = opObj["security"] as? JsonArray
                val effectivelyUnauth = when {
                    opSecurity != null -> opSecurity.isEmpty()
                    else -> globalSecurity == null
                }

                if (effectivelyUnauth && isSensitivePath) {
                    findings += ApiSpecFinding(
                        ruleId = "API-UNAUTH-SENSITIVE-${opLabel.hashCode().toUInt()}",
                        title = "Endpoint sensible potentiellement sans authentification",
                        severity = FindingSeverity.CRITICAL,
                        location = opLabel,
                        remediation = "Protégez cet endpoint par authentification forte + contrôle de rôle (RBAC) ou retirez-le d'Internet.",
                        owaspApiRef = "API5:2023"
                    )
                } else if (effectivelyUnauth) {
                    findings += ApiSpecFinding(
                        ruleId = "API-UNAUTH-${opLabel.hashCode().toUInt()}",
                        title = "Opération sans exigence `security` déclarée",
                        severity = FindingSeverity.MEDIUM,
                        location = opLabel,
                        remediation = "Ajoutez une politique `security` globale ou par opération (sauf endpoint volontairement public).",
                        owaspApiRef = "API2:2023"
                    )
                }

                val params = opObj["parameters"] as? JsonArray
                params?.forEach { pElem ->
                    val pObj = pElem as? JsonObject ?: return@forEach
                    val loc = pObj["in"]?.jsonPrimitive?.content.orEmpty().lowercase(Locale.ROOT)
                    val pName = pObj["name"]?.jsonPrimitive?.content.orEmpty().lowercase(Locale.ROOT)
                    if ((loc == "query" || loc == "path") && pName in SENSITIVE_QUERY_NAMES) {
                        findings += ApiSpecFinding(
                            ruleId = "API-SECRET-IN-URL-${opLabel.hashCode().toUInt()}-$pName",
                            title = "Paramètre sensible transmis dans l'URL (`$pName` en `$loc`)",
                            severity = FindingSeverity.HIGH,
                            location = opLabel,
                            remediation = "Transférez les jetons, clés API et mots de passe dans l'en-tête `Authorization` ou le corps POST chiffré.",
                            owaspApiRef = "API2:2023"
                        )
                    }
                }

                // Basic rate-limiting / 429 check
                val responses = opObj["responses"] as? JsonObject
                if (responses != null && method in setOf("post", "put", "delete") && "429" !in responses.keys) {
                    // Record once globally below if widespread, avoid spamming
                }
            }
        }

        // Check global rate limit documentation presence
        val has429 = pathsObj?.values?.any { pv ->
            val po = pv as? JsonObject ?: return@any false
            po.entries.any { (m, ov) ->
                m.lowercase(Locale.ROOT) in HTTP_METHODS &&
                    ((ov as? JsonObject)?.get("responses") as? JsonObject)?.containsKey("429") == true
            }
        } == true
        if (endpointCount > 0 && !has429) {
            findings += ApiSpecFinding(
                ruleId = "API-NO-RATE-LIMIT-DOC",
                title = "Aucune réponse `429 Too Many Requests` documentée (limitation de débit)",
                severity = FindingSeverity.LOW,
                location = "global",
                remediation = "Appliquez et documentez un rate-limiting (HTTP 429 + Retry-After) sur les endpoints critiques.",
                owaspApiRef = "API4:2023"
            )
        }

        var score = 100
        findings.forEach { f ->
            score -= when (f.severity) {
                FindingSeverity.CRITICAL -> 24
                FindingSeverity.HIGH -> 16
                FindingSeverity.MEDIUM -> 8
                FindingSeverity.LOW -> 4
                FindingSeverity.INFO -> 0
            }
        }

        return ApiPolicyAuditReport(
            specTitle = specTitle,
            specVersion = openApiVer,
            endpointsCount = endpointCount,
            findings = findings.sortedByDescending { it.severity.weight },
            score = score.coerceIn(0, 100)
        )
    }
}
