package com.aesoltec.afrowebserv.data.security.assessment

data class AdGpoFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String
)

data class AdGpoAuditReport(
    val linesScanned: Int,
    val findings: List<AdGpoFinding>,
    val score: Int
)

/**
 * Auditeur défensif hors-ligne Active Directory & GPO (`DEF-30`).
 * Analyse des exports statiques (`secedit`, GPO, rapports PowerShell, `gpresult`) :
 * SMBv1/signature SMB, signature LDAP & Channel Binding, pré-authentification Kerberos,
 * comptes privilégiés / sans expiration, RDP NLA, journalisation PowerShell.
 * 100 % hors-ligne : zéro requête LDAP, zéro collecte d'identifiants, zéro action intrusive.
 */
object ActiveDirectoryGpoAuditor {

    private data class AdRule(
        val id: String,
        val title: String,
        val severity: FindingSeverity,
        val regex: Regex,
        val remediation: String
    )

    private val RULES = listOf(
        AdRule(
            id = "AD-SMBV1-ENABLED",
            title = "SMBv1 activé (protocole vulnérable aux vers réseau)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\b(smb1protocol|smbv1|enable-smb1protocol|smb1)\\s*[:=]?\\s*(true|enabled|1|yes)\\b", RegexOption.IGNORE_CASE),
            remediation = "Désactivez SMBv1 par GPO (`Set-SmbServerConfiguration -EnableSMB1Protocol \$false`) sur tous les serveurs et postes."
        ),
        AdRule(
            id = "AD-SMB-SIGNING-OFF",
            title = "Signature SMB non exigée (exposition aux relais)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(requiresigning|enablesecuritysignature|requiresecuritysignature)\\s*[:=]?\\s*(false|disabled|0|no)\\b", RegexOption.IGNORE_CASE),
            remediation = "Activez `RequireSecuritySignature = 1` sur les contrôleurs de domaine et serveurs membres."
        ),
        AdRule(
            id = "AD-LDAP-SIGNING-OFF",
            title = "Signature LDAP ou Channel Binding désactivé",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(ldapserverintegrity|ldapenforcechannelbinding)\\s*[:=]?\\s*(0|1|none|never|disabled|false)\\b", RegexOption.IGNORE_CASE),
            remediation = "Définissez `LDAPServerIntegrity = 2` (obligatoire) et `LdapEnforceChannelBinding = 2` (toujours)."
        ),
        AdRule(
            id = "AD-KERB-NO-PREAUTH",
            title = "Compte avec pré-authentification Kerberos désactivée (`DONT_REQ_PREAUTH`)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\b(dont_req_preauth|doesnotrequirepreauth)\\s*[:=]?\\s*(true|1|yes)?\\b", RegexOption.IGNORE_CASE),
            remediation = "Réactivez immédiatement la pré-authentification Kerberos sur les comptes concernés et renouvelez leur secret."
        ),
        AdRule(
            id = "AD-PWD-NEVER-EXPIRES",
            title = "Compte privilégié ou utilisateur avec `PasswordNeverExpires`",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("\\bpasswordneverexpires\\s*[:=]?\\s*(true|1|yes)\\b", RegexOption.IGNORE_CASE),
            remediation = "Migrez les comptes de service vers des gMSA et imposez la rotation des mots de passe humains."
        ),
        AdRule(
            id = "AD-ANON-SAM-ENUM",
            title = "Énumération anonyme SAM / partages autorisée (`RestrictAnonymous = 0`)",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(restrictanonymous|restrictanonymoussam)\\s*[:=]?\\s*0\\b", RegexOption.IGNORE_CASE),
            remediation = "Configurez `RestrictAnonymous = 1` et `RestrictAnonymousSAM = 1` par GPO de sécurité."
        ),
        AdRule(
            id = "AD-SPOOLER-DC",
            title = "Service Spouleur d'impression (`Spooler`) actif sur un contrôleur de domaine",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(spooler|print\\s*spooler).*(running|auto|enabled|true)\\b", RegexOption.IGNORE_CASE),
            remediation = "Arrêtez et désactivez le service `Spooler` sur les contrôleurs de domaine n'ayant pas besoin d'imprimer."
        ),
        AdRule(
            id = "AD-RDP-NLA-OFF",
            title = "Authentification au niveau réseau RDP (NLA) désactivée",
            severity = FindingSeverity.HIGH,
            regex = Regex("\\b(userauthentication|enable_nla|rdpnla)\\s*[:=]?\\s*(0|false|disabled|no)\\b", RegexOption.IGNORE_CASE),
            remediation = "Activez NLA (`UserAuthentication = 1`) et restreignez RDP derrière un VPN/bastion + MFA."
        ),
        AdRule(
            id = "AD-UNCONSTRAINED-DELEG",
            title = "Délégation Kerberos non contrainte détectée (`TrustedForDelegation`)",
            severity = FindingSeverity.CRITICAL,
            regex = Regex("\\b(trustedfordelegation|unconstrained\\s+delegation)\\s*[:=]?\\s*(true|1|yes)?\\b", RegexOption.IGNORE_CASE),
            remediation = "Remplacez par la délégation contrainte basée sur les ressources (RBCD) sur tout hôte hors DC."
        ),
        AdRule(
            id = "AD-PS-LOGGING-OFF",
            title = "Journalisation PowerShell (`ScriptBlockLogging`) désactivée",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("\\benablescriptblocklogging\\s*[:=]?\\s*(0|false|disabled|no)\\b", RegexOption.IGNORE_CASE),
            remediation = "Activez `EnableScriptBlockLogging = 1` et la transcription PowerShell vers votre SIEM."
        ),
        AdRule(
            id = "AD-WEC-SYSLOG-OFF",
            title = "NetBIOS / LLMNR non désactivé dans la GPO",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("\\b(enablemulticast|netbiosoptions)\\s*[:=]?\\s*(1|true|enabled)\\b", RegexOption.IGNORE_CASE),
            remediation = "Désactivez LLMNR (`EnableMulticast = 0`) et NetBIOS sur TCP/IP (`2`) par GPO/DHCP."
        ),
        AdRule(
            id = "AD-ADMIN-SPRAWL",
            title = "Indication de comptes `Domain Admins` multiples ou excessifs",
            severity = FindingSeverity.MEDIUM,
            regex = Regex("\\bdomain\\s+admins\\b.*\\b(membercount|count)\\s*[:=]\\s*([6-9]|\\d{2,})\\b", RegexOption.IGNORE_CASE),
            remediation = "Limitez `Domain Admins` à un nombre minimal de comptes dédiés Tier-0 (aucun usage bureautique)."
        )
    )

    fun analyzeExport(rawText: String): AdGpoAuditReport {
        val activeLines = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith(";") }
        val findings = mutableListOf<AdGpoFinding>()
        val seenIds = mutableSetOf<String>()

        activeLines.forEachIndexed { idx, line ->
            RULES.forEach { rule ->
                if (rule.id !in seenIds && rule.regex.containsMatchIn(line)) {
                    seenIds += rule.id
                    findings += AdGpoFinding(
                        ruleId = rule.id,
                        title = rule.title,
                        severity = rule.severity,
                        evidence = "L${idx + 1}: ${line.take(110)}",
                        remediation = rule.remediation
                    )
                }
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
        return AdGpoAuditReport(
            linesScanned = activeLines.size,
            findings = findings,
            score = score.coerceIn(0, 100)
        )
    }
}
