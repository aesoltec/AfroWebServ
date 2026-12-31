package com.aesoltec.afrowebserv.data.security.assessment

data class AuthPolicyFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String
)

data class AuthPolicyAuditReport(
    val linesAnalyzed: Int,
    val findings: List<AuthPolicyFinding>,
    val score: Int
)

/**
 * Auditeur défensif hors-ligne des politiques d'authentification, MFA & comptes (`DEF-17`).
 * Universel : Linux PAM / `login.defs` / `fail2ban`, Windows/AD GPO, Kerberos/NTLM, SSO/OAuth.
 * Aligné NIST SP 800-63B & ANSSI. Zéro force brute, zéro pulvérisation de mots de passe, zéro exploitation.
 */
object SshAndAuthPolicyAuditor {

    private val MIN_LEN_REGEX = Regex("\\b(minlen|minimumpasswordlength|min_?length)\\s*[:=]\\s*(\\d+)", RegexOption.IGNORE_CASE)
    private val LOCKOUT_ZERO_REGEX = Regex("\\b(lockoutthreshold|maxretry|deny)\\s*[:=]\\s*0\\b", RegexOption.IGNORE_CASE)
    private val MFA_OFF_REGEX = Regex("\\b(mfa|2fa|totp|webauthn|multifactor)\\s*[:=]\\s*(off|disabled|no|false|0|optional)\\b", RegexOption.IGNORE_CASE)
    private val LM_HASH_REGEX = Regex("\\b(nolmhash\\s*[:=]\\s*0|lmcompatibilitylevel\\s*[:=]\\s*[0-4])\\b", RegexOption.IGNORE_CASE)
    private val KERB_WEAK_REGEX = Regex("\\b(rc4-hmac|des-cbc-crc|des-cbc-md5|allowweakcrypto\\s*[:=]\\s*(true|1|yes))\\b", RegexOption.IGNORE_CASE)
    private val FAIL2BAN_OFF_REGEX = Regex("\\b(fail2ban|pam_faillock|rate_?limit)\\s*[:=]?\\s*(off|disabled|inactive|no|false|0)\\b", RegexOption.IGNORE_CASE)
    private val IDLE_TIMEOUT_OFF_REGEX = Regex("\\b(clientaliveinterval|session_?timeout|idletimeout|tmout)\\s*[:=]\\s*0\\b", RegexOption.IGNORE_CASE)

    fun auditPolicyText(rawText: String): AuthPolicyAuditReport {
        val lines = rawText.lines()
        val findings = mutableListOf<AuthPolicyFinding>()
        val seenIds = mutableSetOf<String>()
        var analyzed = 0

        lines.forEachIndexed { idx, line ->
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("#") || trimmed.startsWith(";")) return@forEachIndexed
            analyzed++
            val ev = "L${idx + 1}: ${trimmed.take(110)}"

            MIN_LEN_REGEX.find(trimmed)?.let { m ->
                val len = m.groupValues[2].toIntOrNull() ?: 0
                if (len in 1..11 && "AUTH-MIN-LEN" !in seenIds) {
                    seenIds += "AUTH-MIN-LEN"
                    findings += AuthPolicyFinding(
                        ruleId = "AUTH-MIN-LEN",
                        title = "Longueur minimale de mot de passe trop faible ($len caractères)",
                        severity = if (len < 8) FindingSeverity.CRITICAL else FindingSeverity.HIGH,
                        evidence = ev,
                        remediation = "Imposez au minimum 12 à 14 caractères (ou phrases secrètes) selon NIST 800-63B / ANSSI."
                    )
                }
            }

            if ("AUTH-LOCKOUT-OFF" !in seenIds && LOCKOUT_ZERO_REGEX.containsMatchIn(trimmed)) {
                seenIds += "AUTH-LOCKOUT-OFF"
                findings += AuthPolicyFinding(
                    ruleId = "AUTH-LOCKOUT-OFF",
                    title = "Verrouillage de compte désactivé (`threshold = 0`)",
                    severity = FindingSeverity.HIGH,
                    evidence = ev,
                    remediation = "Activez un verrouillage progressif (ex: 5 tentatives / blocage temporaire ou temporisation)."
                )
            }

            if ("AUTH-MFA-OFF" !in seenIds && MFA_OFF_REGEX.containsMatchIn(trimmed)) {
                seenIds += "AUTH-MFA-OFF"
                findings += AuthPolicyFinding(
                    ruleId = "AUTH-MFA-OFF",
                    title = "Authentification multi-facteurs (MFA / 2FA) désactivée ou optionnelle",
                    severity = FindingSeverity.CRITICAL,
                    evidence = ev,
                    remediation = "Rendez le MFA obligatoire (FIDO2/WebAuthn ou TOTP) sur tous les comptes admin, VPN et cloud."
                )
            }

            if ("AD-LM-NTLM-WEAK" !in seenIds && LM_HASH_REGEX.containsMatchIn(trimmed)) {
                seenIds += "AD-LM-NTLM-WEAK"
                findings += AuthPolicyFinding(
                    ruleId = "AD-LM-NTLM-WEAK",
                    title = "Stockage LM Hash ou NTLMv1 toléré (Windows / Active Directory)",
                    severity = FindingSeverity.CRITICAL,
                    evidence = ev,
                    remediation = "Définissez `NoLMHash = 1` et `LmCompatibilityLevel = 5` (refuser LM et NTLMv1)."
                )
            }

            if ("AD-KERB-WEAK" !in seenIds && KERB_WEAK_REGEX.containsMatchIn(trimmed)) {
                seenIds += "AD-KERB-WEAK"
                findings += AuthPolicyFinding(
                    ruleId = "AD-KERB-WEAK",
                    title = "Chiffrement Kerberos obsolète autorisé (RC4 / DES)",
                    severity = FindingSeverity.HIGH,
                    evidence = ev,
                    remediation = "Désactivez DES/RC4 et forcez AES128/AES256 pour Kerberos."
                )
            }

            if ("AUTH-BRUTEFORCE-DEF-OFF" !in seenIds && FAIL2BAN_OFF_REGEX.containsMatchIn(trimmed)) {
                seenIds += "AUTH-BRUTEFORCE-DEF-OFF"
                findings += AuthPolicyFinding(
                    ruleId = "AUTH-BRUTEFORCE-DEF-OFF",
                    title = "Protection anti-force brute désactivée (fail2ban / pam_faillock / rate-limit)",
                    severity = FindingSeverity.HIGH,
                    evidence = ev,
                    remediation = "Activez `pam_faillock`, `fail2ban` ou un rate-limit reverse-proxy sur les écrans de connexion."
                )
            }

            if ("AUTH-NO-TIMEOUT" !in seenIds && IDLE_TIMEOUT_OFF_REGEX.containsMatchIn(trimmed)) {
                seenIds += "AUTH-NO-TIMEOUT"
                findings += AuthPolicyFinding(
                    ruleId = "AUTH-NO-TIMEOUT",
                    title = "Expiration de session inactive désactivée (`timeout = 0`)",
                    severity = FindingSeverity.MEDIUM,
                    evidence = ev,
                    remediation = "Configurez un délai d'inactivité (ex: 10–15 min pour SSH/admin)."
                )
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

        return AuthPolicyAuditReport(
            linesAnalyzed = analyzed,
            findings = findings.sortedByDescending { it.severity.weight },
            score = score.coerceIn(0, 100)
        )
    }
}
