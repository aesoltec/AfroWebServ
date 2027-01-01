package com.aesoltec.afrowebserv.data.security.assessment

data class AccessControlSastFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String,
    val owaspRef: String
)

data class AccessControlSastReport(
    val linesScanned: Int,
    val findings: List<AccessControlSastFinding>,
    val score: Int
)

/**
 * Analyseur statique SAST hors-ligne de contrôle d'accès & autorisations (`DEF-34`).
 * Repère dans le code source (Node/Express, PHP, Python/Django/Flask, Java/Kotlin) les risques
 * de référence directe d'objet (IDOR / BOLA), assignation en masse et contournement JWT,
 * afin de corriger le code avant déploiement.
 * 100 % hors-ligne : zéro requête réseau, zéro payload d'attaque.
 */
object AccessControlSastAuditor {

    private val DIRECT_ID_INPUT = Regex(
        "(\\\$_(GET|POST|REQUEST)\\[['\"](id|user_?id|account_?id|order_?id|doc_?id)['\"]\\]|req\\.(params|query)\\.(id|userId|accountId|orderId)|request\\.(args|form)\\.get\\(['\"](id|user_?id)['\"]\\)|@PathVariable)",
        RegexOption.IGNORE_CASE
    )
    private val DB_LOOKUP_CONTEXT = Regex("\\b(findById|findOne|select\\b|where\\b|getById|deleteById|update|fetch\\w*)\\b", RegexOption.IGNORE_CASE)
    private val AUTHZ_GUARD = Regex("\\b(current_?user|req\\.user|auth\\(|authorize|hasRole|@PreAuthorize|is_owner|owner_?id|tenant_?id|Gate::allows|policy|checkAccess)\\b", RegexOption.IGNORE_CASE)

    private val MASS_ASSIGNMENT = Regex(
        "(\\.create\\(\\s*req\\.body\\s*\\)|\\.update\\(\\s*req\\.body\\s*\\)|\\.fill\\(\\s*\\\$_(POST|REQUEST)\\s*\\)|Model\\.objects\\.create\\(\\s*\\*\\*request\\.)",
        RegexOption.IGNORE_CASE
    )
    private val JWT_NO_VERIFY = Regex(
        "(jwt\\.decode\\([^\\n]*verify\\s*=\\s*False|verify_signature['\"]?\\s*[:=]\\s*False|Algorithm\\.none\\s*\\(|ignoreExpiration\\s*[:=]\\s*true)",
        RegexOption.IGNORE_CASE
    )
    private val SENSITIVE_ROUTE_OPEN = Regex(
        "(app\\.(get|post|put|delete)\\(['\"]/(admin|users|accounts|orders|billing)[^'\"]*['\"]\\s*,\\s*(async\\s*)?\\([^)]*\\)\\s*=>)",
        RegexOption.IGNORE_CASE
    )

    fun analyzeCode(rawCode: String): AccessControlSastReport {
        val activeLines = rawCode.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("//") && !it.startsWith("#") }
        val joined = activeLines.joinToString("\n")
        val findings = mutableListOf<AccessControlSastFinding>()
        val seen = mutableSetOf<String>()

        val hasGlobalAuthGuard = AUTHZ_GUARD.containsMatchIn(joined)

        activeLines.forEachIndexed { idx, line ->
            val ev = "L${idx + 1}: ${line.take(110)}"

            if ("SAST-IDOR-NO-OWNERSHIP" !in seen &&
                DIRECT_ID_INPUT.containsMatchIn(line) &&
                (DB_LOOKUP_CONTEXT.containsMatchIn(joined)) &&
                !hasGlobalAuthGuard
            ) {
                seen += "SAST-IDOR-NO-OWNERSHIP"
                findings += AccessControlSastFinding(
                    ruleId = "SAST-IDOR-NO-OWNERSHIP",
                    title = "Identifiant issu de la requête utilisé sans vérification visible de propriété / rôle (risque IDOR)",
                    severity = FindingSeverity.HIGH,
                    evidence = ev,
                    remediation = "Vérifiez côté serveur que l'utilisateur authentifié possède la ressource (ex: `WHERE id = ? AND owner_id = currentUser.id`) ou appliquez une Policy/RBAC.",
                    owaspRef = "OWASP A01:2021 / API1"
                )
            }

            if ("SAST-MASS-ASSIGNMENT" !in seen && MASS_ASSIGNMENT.containsMatchIn(line)) {
                seen += "SAST-MASS-ASSIGNMENT"
                findings += AccessControlSastFinding(
                    ruleId = "SAST-MASS-ASSIGNMENT",
                    title = "Assignation en masse directe depuis `req.body` / `\$_POST`",
                    severity = FindingSeverity.HIGH,
                    evidence = ev,
                    remediation = "Filtrez explicitement les champs modifiables via une liste blanche (DTO / Zod / `\$fillable`) et excluez `role`, `isAdmin`, `ownerId`.",
                    owaspRef = "OWASP API3:2023"
                )
            }

            if ("SAST-JWT-NO-VERIFY" !in seen && JWT_NO_VERIFY.containsMatchIn(line)) {
                seen += "SAST-JWT-NO-VERIFY"
                findings += AccessControlSastFinding(
                    ruleId = "SAST-JWT-NO-VERIFY",
                    title = "Vérification de signature ou d'expiration JWT désactivée",
                    severity = FindingSeverity.CRITICAL,
                    evidence = ev,
                    remediation = "Validez toujours la signature JWT avec une liste blanche d'algorithmes (HS256/RS256/EdDSA) et vérifiez `exp`, `iss`, `aud`.",
                    owaspRef = "OWASP A07:2021"
                )
            }

            if ("SAST-ROUTE-NO-AUTH-MW" !in seen && SENSITIVE_ROUTE_OPEN.containsMatchIn(line)) {
                seen += "SAST-ROUTE-NO-AUTH-MW"
                findings += AccessControlSastFinding(
                    ruleId = "SAST-ROUTE-NO-AUTH-MW",
                    title = "Route sensible définie sans middleware d'authentification/autorisation visible",
                    severity = FindingSeverity.MEDIUM,
                    evidence = ev,
                    remediation = "Ajoutez un middleware explicite (`requireAuth`, `requireRole('admin')`) avant le handler de la route.",
                    owaspRef = "OWASP A01:2021"
                )
            }
        }

        var score = 100
        findings.forEach { f ->
            score -= when (f.severity) {
                FindingSeverity.CRITICAL -> 25
                FindingSeverity.HIGH -> 18
                FindingSeverity.MEDIUM -> 10
                FindingSeverity.LOW -> 5
                FindingSeverity.INFO -> 0
            }
        }
        return AccessControlSastReport(
            linesScanned = activeLines.size,
            findings = findings,
            score = score.coerceIn(0, 100)
        )
    }
}
