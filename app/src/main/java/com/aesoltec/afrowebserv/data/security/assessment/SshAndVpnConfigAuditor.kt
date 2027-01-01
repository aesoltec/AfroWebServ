package com.aesoltec.afrowebserv.data.security.assessment

data class SshVpnFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String
)

data class SshVpnAuditReport(
    val detectedFormat: String,
    val linesScanned: Int,
    val findings: List<SshVpnFinding>,
    val score: Int
)

/**
 * Auditeur statique hors-ligne de configurations SSH (`sshd_config`), WireGuard et OpenVPN (`DEF-27`).
 * Détecte les réglages faibles (connexion root, mot de passe SSH, algorithmes obsolètes,
 * absence de PSK WireGuard, `tls-auth`/`tls-crypt` manquant OpenVPN).
 * 100 % hors-ligne : zéro requête réseau, zéro authentification active.
 */
object SshAndVpnConfigAuditor {

    private val WG_MARKER = Regex("\\[(Interface|Peer)\\]|\\bAllowedIPs\\s*=", RegexOption.IGNORE_CASE)
    private val OVPN_MARKER = Regex("^\\s*(dev\\s+(tun|tap)|proto\\s+(udp|tcp)|tls-crypt|tls-auth|cipher\\s+)", RegexOption.IGNORE_CASE)
    private val SSH_MARKER = Regex("^\\s*(PermitRootLogin|PasswordAuthentication|KexAlgorithms|Ciphers|MaxAuthTries|X11Forwarding)\\b", RegexOption.IGNORE_CASE)

    private val SSH_ROOT_YES = Regex("^\\s*PermitRootLogin\\s+(yes|without-password)\\b", RegexOption.IGNORE_CASE)
    private val SSH_PWD_YES = Regex("^\\s*PasswordAuthentication\\s+yes\\b", RegexOption.IGNORE_CASE)
    private val SSH_EMPTY_PWD = Regex("^\\s*PermitEmptyPasswords\\s+yes\\b", RegexOption.IGNORE_CASE)
    private val SSH_X11_YES = Regex("^\\s*X11Forwarding\\s+yes\\b", RegexOption.IGNORE_CASE)
    private val SSH_PROTO_1 = Regex("^\\s*Protocol\\s+.*\\b1\\b", RegexOption.IGNORE_CASE)
    private val SSH_WEAK_ALGO = Regex("\\b(diffie-hellman-group1-sha1|arcfour|hmac-md5|hmac-sha1-96|ssh-dss|3des-cbc|aes128-cbc)\\b", RegexOption.IGNORE_CASE)
    private val SSH_MAX_AUTH = Regex("^\\s*MaxAuthTries\\s+(\\d+)", RegexOption.IGNORE_CASE)

    private val WG_PSK = Regex("^\\s*PresharedKey\\s*=", RegexOption.IGNORE_CASE)
    private val WG_WIDE_ALLOWED = Regex("^\\s*AllowedIPs\\s*=\\s*.*0\\.0\\.0\\.0/0", RegexOption.IGNORE_CASE)
    private val WG_ENDPOINT = Regex("^\\s*Endpoint\\s*=", RegexOption.IGNORE_CASE)

    private val OVPN_WEAK_CIPHER = Regex("^\\s*(cipher|data-ciphers)\\s+.*\\b(BF-CBC|DES-CBC|DES-EDE3-CBC|CAST5-CBC|RC2)\\b", RegexOption.IGNORE_CASE)
    private val OVPN_WEAK_AUTH = Regex("^\\s*auth\\s+(MD5|SHA1)\\b", RegexOption.IGNORE_CASE)
    private val OVPN_COMP_LZO = Regex("^\\s*(comp-lzo|compress\\s+lzo)\\b", RegexOption.IGNORE_CASE)
    private val OVPN_TLS_WRAP = Regex("^\\s*(tls-crypt|tls-crypt-v2|tls-auth)\\b", RegexOption.IGNORE_CASE)

    fun analyzeConfig(rawConfig: String): SshVpnAuditReport {
        val activeLines = rawConfig.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith(";") }
        val joined = activeLines.joinToString("\n")

        val format = when {
            WG_MARKER.containsMatchIn(joined) -> "WireGuard"
            activeLines.any { OVPN_MARKER.containsMatchIn(it) } -> "OpenVPN"
            activeLines.any { SSH_MARKER.containsMatchIn(it) } -> "OpenSSH (sshd_config)"
            else -> "SSH / VPN générique"
        }

        val findings = mutableListOf<SshVpnFinding>()

        when (format) {
            "WireGuard" -> {
                if (WG_ENDPOINT.containsMatchIn(joined) || Regex("\\[Peer\\]", RegexOption.IGNORE_CASE).containsMatchIn(joined)) {
                    if (!activeLines.any { WG_PSK.containsMatchIn(it) }) {
                        findings += SshVpnFinding(
                            ruleId = "WG-NO-PSK",
                            title = "Clé pré-partagée (`PresharedKey`) absente sur le pair WireGuard",
                            severity = FindingSeverity.LOW,
                            evidence = "Aucun champ `PresharedKey` trouvé",
                            remediation = "Ajoutez une `PresharedKey` unique (`wg genpsk`) par pair pour renforcer la résistance post-quantique."
                        )
                    }
                    activeLines.firstOrNull { WG_WIDE_ALLOWED.containsMatchIn(it) }?.let { line ->
                        findings += SshVpnFinding(
                            ruleId = "WG-FULL-TUNNEL-WIDE",
                            title = "`AllowedIPs = 0.0.0.0/0` détecté (routage tunnel complet / accès large)",
                            severity = FindingSeverity.INFO,
                            evidence = line.take(120),
                            remediation = "Sur un tunnel d'administration site-à-site, restreignez `AllowedIPs` aux seuls sous-réseaux nécessaires."
                        )
                    }
                }
            }
            "OpenVPN" -> {
                activeLines.firstOrNull { OVPN_WEAK_CIPHER.containsMatchIn(it) }?.let { line ->
                    findings += SshVpnFinding(
                        ruleId = "OVPN-WEAK-CIPHER",
                        title = "Chiffrement OpenVPN obsolète (BF-CBC / DES / RC2)",
                        severity = FindingSeverity.HIGH,
                        evidence = line.take(120),
                        remediation = "Migrez vers `data-ciphers AES-256-GCM:CHACHA20-POLY1305:AES-128-GCM`."
                    )
                }
                activeLines.firstOrNull { OVPN_WEAK_AUTH.containsMatchIn(it) }?.let { line ->
                    findings += SshVpnFinding(
                        ruleId = "OVPN-WEAK-AUTH",
                        title = "Algorithme d'intégrité HMAC faible (MD5 / SHA1)",
                        severity = FindingSeverity.MEDIUM,
                        evidence = line.take(120),
                        remediation = "Utilisez `auth SHA256` ou `SHA512`."
                    )
                }
                activeLines.firstOrNull { OVPN_COMP_LZO.containsMatchIn(it) }?.let { line ->
                    findings += SshVpnFinding(
                        ruleId = "OVPN-COMP-LZO",
                        title = "Compression LZO activée (risque d'attaque oracle de type VORACLE)",
                        severity = FindingSeverity.MEDIUM,
                        evidence = line.take(120),
                        remediation = "Supprimez `comp-lzo` / `compress lzo` et utilisez `allow-compression no`."
                    )
                }
                if (!activeLines.any { OVPN_TLS_WRAP.containsMatchIn(it) }) {
                    findings += SshVpnFinding(
                        ruleId = "OVPN-NO-TLS-CRYPT",
                        title = "Protection `tls-crypt` / `tls-auth` absente",
                        severity = FindingSeverity.MEDIUM,
                        evidence = "Directive `tls-crypt` ou `tls-auth` non détectée",
                        remediation = "Activez `tls-crypt` pour masquer et authentifier la négociation TLS contre les scans/DoS."
                    )
                }
            }
            else -> {
                activeLines.firstOrNull { SSH_EMPTY_PWD.containsMatchIn(it) }?.let { line ->
                    findings += SshVpnFinding(
                        ruleId = "SSH-EMPTY-PASSWORD",
                        title = "Mots de passe vides autorisés (`PermitEmptyPasswords yes`)",
                        severity = FindingSeverity.CRITICAL,
                        evidence = line.take(120),
                        remediation = "Définissez immédiatement `PermitEmptyPasswords no`."
                    )
                }
                activeLines.firstOrNull { SSH_PROTO_1.containsMatchIn(it) }?.let { line ->
                    findings += SshVpnFinding(
                        ruleId = "SSH-PROTO-1",
                        title = "Protocole SSHv1 obsolète autorisé",
                        severity = FindingSeverity.CRITICAL,
                        evidence = line.take(120),
                        remediation = "Imposez exclusivement SSHv2 (`Protocol 2`)."
                    )
                }
                activeLines.firstOrNull { SSH_ROOT_YES.containsMatchIn(it) }?.let { line ->
                    findings += SshVpnFinding(
                        ruleId = "SSH-ROOT-LOGIN",
                        title = "Connexion SSH directe `root` autorisée",
                        severity = FindingSeverity.HIGH,
                        evidence = line.take(120),
                        remediation = "Passez à `PermitRootLogin no` et utilisez un compte nommé + `sudo`."
                    )
                }
                activeLines.firstOrNull { SSH_PWD_YES.containsMatchIn(it) }?.let { line ->
                    findings += SshVpnFinding(
                        ruleId = "SSH-PASSWORD-AUTH",
                        title = "Authentification SSH par mot de passe activée",
                        severity = FindingSeverity.MEDIUM,
                        evidence = line.take(120),
                        remediation = "Désactivez `PasswordAuthentication no` après déploiement de clés Ed25519 + MFA."
                    )
                }
                activeLines.firstOrNull { SSH_WEAK_ALGO.containsMatchIn(it) }?.let { line ->
                    findings += SshVpnFinding(
                        ruleId = "SSH-WEAK-ALGO",
                        title = "Algorithme SSH obsolète détecté (SHA1 / MD5 / CBC / DSS / arcfour)",
                        severity = FindingSeverity.HIGH,
                        evidence = line.take(120),
                        remediation = "Limitez aux algorithmes modernes (`curve25519-sha256`, `chacha20-poly1305@openssh.com`, `hmac-sha2-512-etm@openssh.com`)."
                    )
                }
                activeLines.firstOrNull { SSH_X11_YES.containsMatchIn(it) }?.let { line ->
                    findings += SshVpnFinding(
                        ruleId = "SSH-X11",
                        title = "Redirection `X11Forwarding yes` activée",
                        severity = FindingSeverity.LOW,
                        evidence = line.take(120),
                        remediation = "Désactivez `X11Forwarding no` sur les serveurs sans interface graphique."
                    )
                }
                activeLines.firstOrNull {
                    val m = SSH_MAX_AUTH.find(it)
                    m != null && (m.groupValues[1].toIntOrNull() ?: 0) > 6
                }?.let { line ->
                    findings += SshVpnFinding(
                        ruleId = "SSH-MAX-AUTH-HIGH",
                        title = "Seuil `MaxAuthTries` trop élevé (> 6)",
                        severity = FindingSeverity.LOW,
                        evidence = line.take(120),
                        remediation = "Fixez `MaxAuthTries 3` ou `4`."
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
        return SshVpnAuditReport(
            detectedFormat = format,
            linesScanned = activeLines.size,
            findings = findings,
            score = score.coerceIn(0, 100)
        )
    }
}
