package com.aesoltec.afrowebserv.data.security.assessment

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonObject
import java.util.Locale

data class IamPolicyFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val location: String,
    val remediation: String
)

data class CloudIamAuditReport(
    val statementsCount: Int,
    val findings: List<IamPolicyFinding>,
    val score: Int,
    val error: String? = null
)

/**
 * Auditeur statique hors-ligne de politiques IAM Cloud JSON (`DEF-23`).
 * Compatible AWS IAM, politiques RBAC/JSON génériques (moindre privilège).
 * Zéro appel Cloud, zéro escalade — analyse 100 % locale via `kotlinx.serialization.json`.
 */
object CloudIamPolicyAuditor {

    private val ESCALATION_ACTIONS = setOf(
        "iam:passrole",
        "iam:createaccesskey",
        "iam:attachuserpolicy",
        "iam:attachrolepolicy",
        "iam:putuserpolicy",
        "iam:putrolepolicy",
        "iam:createpolicyversion",
        "iam:*"
    )

    fun analyzePolicyJson(rawJson: String): CloudIamAuditReport {
        val clean = rawJson.trim()
        if (clean.isEmpty()) {
            return CloudIamAuditReport(0, emptyList(), 0, "Collez ou importez une politique IAM JSON.")
        }

        val root = runCatching { Json.parseToJsonElement(clean).jsonObject }.getOrNull()
            ?: return CloudIamAuditReport(0, emptyList(), 0, "Document JSON IAM invalide.")

        val statements = when (val st = root["Statement"]) {
            is JsonArray -> st.mapNotNull { it as? JsonObject }
            is JsonObject -> listOf(st)
            else -> emptyList()
        }

        if (statements.isEmpty()) {
            return CloudIamAuditReport(0, emptyList(), 0, "Aucun bloc `Statement` trouvé dans cette politique JSON.")
        }

        val findings = mutableListOf<IamPolicyFinding>()
        statements.forEachIndexed { idx, st ->
            val sid = (st["Sid"] as? JsonPrimitive)?.content ?: "Statement[${idx + 1}]"
            val effect = (st["Effect"] as? JsonPrimitive)?.content.orEmpty()
            if (!effect.equals("Allow", ignoreCase = true)) return@forEachIndexed

            val actions = extractStrings(st["Action"]).map { it.lowercase(Locale.ROOT) }
            val resources = extractStrings(st["Resource"])
            val principalWildcard = isWildcardPrincipal(st["Principal"])
            val hasCondition = st["Condition"] is JsonObject && (st["Condition"] as JsonObject).isNotEmpty()

            val fullAdminAction = actions.any { it == "*" || it == "*:*" }
            val wildcardResource = resources.any { it == "*" }
            val serviceWildcardActions = actions.filter { it.endsWith(":*") && it != "*:*" }

            if (fullAdminAction && wildcardResource) {
                findings += IamPolicyFinding(
                    ruleId = "IAM-FULL-ADMIN-$idx",
                    title = "Privilèges administrateur complets (`Action: *` sur `Resource: *`)",
                    severity = FindingSeverity.CRITICAL,
                    location = sid,
                    remediation = "Remplacez par des actions et ARN explicites selon le principe du moindre privilège."
                )
            } else if (fullAdminAction) {
                findings += IamPolicyFinding(
                    ruleId = "IAM-WILDCARD-ACTION-$idx",
                    title = "Action générique `\"*\"` autorisée",
                    severity = FindingSeverity.HIGH,
                    location = sid,
                    remediation = "Énumérez uniquement les actions métier nécessaires."
                )
            }

            if (principalWildcard && !hasCondition) {
                findings += IamPolicyFinding(
                    ruleId = "IAM-PUBLIC-PRINCIPAL-$idx",
                    title = "Accès ouvert à tout principal (`Principal: *`) sans `Condition`",
                    severity = FindingSeverity.CRITICAL,
                    location = sid,
                    remediation = "Restreignez `Principal` aux comptes/rôles autorisés ou ajoutez une `Condition` stricte (IP, VPC, OrgID)."
                )
            }

            val riskyEsc = actions.filter { it in ESCALATION_ACTIONS }
            if (riskyEsc.isNotEmpty() && wildcardResource) {
                findings += IamPolicyFinding(
                    ruleId = "IAM-ESC-ACTIONS-$idx",
                    title = "Actions IAM sensibles autorisées sur `*` (${riskyEsc.joinToString(", ")})",
                    severity = FindingSeverity.HIGH,
                    location = sid,
                    remediation = "Limitez ces actions IAM aux rôles approuvés avec condition MFA (`aws:MultiFactorAuthPresent`)."
                )
            } else if (serviceWildcardActions.isNotEmpty() && wildcardResource) {
                findings += IamPolicyFinding(
                    ruleId = "IAM-SVC-WILDCARD-$idx",
                    title = "Actions de service larges sur `*` (${serviceWildcardActions.take(3).joinToString(", ")})",
                    severity = FindingSeverity.MEDIUM,
                    location = sid,
                    remediation = "Remplacez `service:*` par les opérations en lecture/écriture strictement requises."
                )
            }

            if (!hasCondition && (riskyEsc.isNotEmpty() || fullAdminAction)) {
                findings += IamPolicyFinding(
                    ruleId = "IAM-NO-MFA-COND-$idx",
                    title = "Aucune condition MFA / contexte sur une règle à haut privilège",
                    severity = FindingSeverity.MEDIUM,
                    location = sid,
                    remediation = "Ajoutez une condition MFA ou restriction réseau/durée sur les permissions sensibles."
                )
            }
        }

        var score = 100
        findings.forEach { f ->
            score -= when (f.severity) {
                FindingSeverity.CRITICAL -> 28
                FindingSeverity.HIGH -> 16
                FindingSeverity.MEDIUM -> 10
                FindingSeverity.LOW -> 5
                FindingSeverity.INFO -> 0
            }
        }

        return CloudIamAuditReport(
            statementsCount = statements.size,
            findings = findings.sortedByDescending { it.severity.weight },
            score = score.coerceIn(0, 100)
        )
    }

    private fun extractStrings(elem: JsonElement?): List<String> = when (elem) {
        is JsonPrimitive -> listOf(elem.content)
        is JsonArray -> elem.mapNotNull { (it as? JsonPrimitive)?.content }
        else -> emptyList()
    }

    private fun isWildcardPrincipal(elem: JsonElement?): Boolean = when (elem) {
        is JsonPrimitive -> elem.content.trim() == "*"
        is JsonObject -> elem.values.any { v -> extractStrings(v).any { it.trim() == "*" } }
        else -> false
    }
}
