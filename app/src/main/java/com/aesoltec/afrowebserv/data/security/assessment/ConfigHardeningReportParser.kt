package com.aesoltec.afrowebserv.data.security.assessment

data class HardeningFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String
)

data class ConfigHardeningReport(
    val linesAnalyzed: Int,
    val findings: List<HardeningFinding>,
    val score: Int
)

/**
 * Analyseur défensif hors-ligne de fichiers de configuration & rapports système (`DEF-12`).
 * Compatible Linux (`sshd_config`, `sysctl`, logs `lynis`), Windows/Active Directory (exports GPO/SMBv1),
 * pare-feux et équipements génériques. Zéro script d'escalade ni exploitation.
 */
object ConfigHardeningReportParser {

    private data class RuleSpec(
        val id: String,
        val title: String,
        val severity: FindingSeverity,
        val regex: Regex,
        val remediation: String
    )

    private val RULES = listOf(
        RuleSpec(
            id = "SSH-ROOT-LOGIN",
            title = "Connexion SSH root autorisée",
            severity = FindingSeverity.HIGH,
            regex = Regex("^\\s*permitrootlogin\\s+(yes|without-password)\\b", RegexOption.IGNORE_CASE),
            remediation = "Définissez `PermitRootLogin no` et utilisez un compte nommé avec sudo."
        ),
        RuleSpec(
            id = "SSH-PASS-AUTH",
            title = "Authentification SSH par mot de passe active",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("^\\s*passwordauthentication\\s+yes\\b", RegexOption.IGNORE_CASE),
            remediation = "Migrez vers des clés SSH (Ed25519) et configurez `PasswordAuthentication no`."
        ),
        RuleSpec(
            id = "SSH-EMPTY-PASS",
            title = "Mots de passe vides autorisés sur SSH",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("^\\s*permitemptypasswords\\s+yes\\b", RegexOption.IGNORE_CASE),
            remediation = "Définissez impérativement `PermitEmptyPasswords no`."
        ),
        RuleSpec(
            id = "SSH-PROTO-1",
            title = "Protocole SSHv1 obsolète activé",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("^\\s*protocol\\s+.*\\b1\\b", RegexOption.IGNORE_CASE),
            remediation = "Utilisez exclusivement `Protocol 2` (OpenSSH moderne)."
        ),
        RuleSpec(
            id = "SMB-V1-ENABLED",
            title = "SMBv1 activé (Windows / Samba / AD)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\b(smb1protocol\\s*[:=]\\s*(true|enabled|1)|min\\s+protocol\\s*=\\s*nt1|smbv1\\s+(enabled|active|yes))\\b", RegexOption.IGNORE_CASE),
            remediation = "Désactivez SMBv1 et imposez SMBv2/v3 avec signature obligatoire."
        ),
        RuleSpec(
            id = "SMB-SIGNING-OFF",
            title = "Signature SMB désactivée",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(server\\s+signing\\s*=\\s*(disabled|no)|requiresigning\\s*[:=]\\s*(false|0)|smb\\s+signing\\s*[:=]\\s*disabled)\\b", RegexOption.IGNORE_CASE),
            remediation = "Activez la signature SMB obligatoire pour bloquer les relais NTLM."
        ),
        RuleSpec(
            id = "GUEST-ACCOUNT-ON",
            title = "Compte Invité / Guest ou accès anonyme actif",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(guest\\s+ok\\s*=\\s*yes|anonymous_enable\\s*=\\s*yes|guest\\s+account\\s*[:=]\\s*(enabled|active|yes))\\b", RegexOption.IGNORE_CASE),
            remediation = "Désactivez les comptes anonymes/invités et exigez une authentification nominative."
        ),
        RuleSpec(
            id = "FIREWALL-OFF",
            title = "Pare-feu système désactivé",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(firewall\\s*[:=]\\s*(off|disabled|inactive|no)|ufw\\s+inactive|state\\s+off)\\b", RegexOption.IGNORE_CASE),
            remediation = "Réactivez le pare-feu local avec une politique par défaut restrictive en entrée."
        ),
        RuleSpec(
            id = "LEGACY-TLS",
            title = "Protocole TLS 1.0 / 1.1 ou SSLv3 obsolète",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("\\b(sslv2|sslv3|tlsv1\\.0|tlsv1\\.1|tls\\s+1\\.0|tls\\s+1\\.1)\\b", RegexOption.IGNORE_CASE),
            remediation = "Imposez TLS 1.2 minimum et privilégiez TLS 1.3."
        ),
        RuleSpec(
            id = "WORLD-WRITABLE",
            title = "Permission critique ouverte à tous (777 / Everyone FullControl)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(chmod\\s+777|mode\\s*[:=]\\s*0?777|everyone\\s*[:\\(]\\s*full)\\b", RegexOption.IGNORE_CASE),
            remediation = "Appliquez le moindre privilège (ex: 750/640 sur Linux, ACL ciblées sur Windows/AD)."
        )
    )

    fun analyzeConfigText(rawText: String): ConfigHardeningReport {
        val lines = rawText.lines()
        val findings = mutableListOf<HardeningFinding>()
        val seenIds = mutableSetOf<String>()

        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) return@forEachIndexed
            RULES.forEach { rule ->
                if (rule.id !in seenIds && rule.regex.containsMatchIn(trimmed)) {
                    seenIds += rule.id
                    findings += HardeningFinding(
                        ruleId = rule.id,
                        title = rule.title,
                        severity = rule.severity,
                        evidence = "L${idx + 1}: ${trimmed.take(110)}",
                        remediation = rule.remediation
                    )
                }
            }
        }

        var score = 100
        findings.forEach { f ->
            score -= when (f.severity) {
                FindingSeverity.CRITICAL -> 25
                FindingSeverity.HIGH -> 16
                FindingSeverity.MEDIUM -> 10
                FindingSeverity.LOW -> 5
                FindingSeverity.INFO -> 0
            }
        }

        return ConfigHardeningReport(
            linesAnalyzed = lines.count { line ->
                val t = line.trim()
                t.isNotEmpty() && !t.startsWith("#") && !t.startsWith(";")
            },
            findings = findings.sortedByDescending { it.severity.weight },
            score = score.coerceIn(0, 100)
        )
    }
}
