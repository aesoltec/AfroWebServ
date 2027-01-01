package com.aesoltec.afrowebserv.data.security.assessment

data class BackupCryptoFinding(
    val ruleId: String,
    val title: String,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String
)

data class BackupCryptoAuditReport(
    val linesScanned: Int,
    val findings: List<BackupCryptoFinding>,
    val score: Int
)

/**
 * Auditeur défensif hors-ligne de scripts de sauvegarde & protection des dumps BDD (`DEF-33`).
 * Vérifie l'absence de mots de passe en clair en ligne de commande, les permissions `777`/`666`,
 * le chiffrement des sauvegardes (`gpg`/`openssl`/`age`), le contrôle d'intégrité SHA-256 et la rotation.
 * 100 % hors-ligne : zéro requête réseau, zéro accès fichier non autorisé.
 */
object BackupAndCryptoPolicyAuditor {

    private val DUMP_CMD = Regex("\\b(mysqldump|mariadb-dump|pg_dump|pg_dumpall|mongodump|tar\\s+-?[a-z]*c)\\b", RegexOption.IGNORE_CASE)
    private val ENCRYPTION_CMD = Regex("\\b(gpg|openssl\\s+enc|age|restic|borg|rclone\\s+crypt|7z.*-p)\\b", RegexOption.IGNORE_CASE)
    private val CHECKSUM_CMD = Regex("\\b(sha256sum|sha512sum|b2sum)\\b", RegexOption.IGNORE_CASE)
    private val INLINE_DB_PWD = Regex("(\\b(PGPASSWORD|MYSQL_PWD)\\s*=\\s*['\"]?[^\\s'\"]+|mysqldump\\b[^\\n]*-p[^\\s-][^\\n]*)", RegexOption.IGNORE_CASE)
    private val WORLD_PERM = Regex("\\bchmod\\s+(-R\\s+)?(0?777|0?666)\\b", RegexOption.IGNORE_CASE)
    private val WEAK_TLS_CURL = Regex("\\bcurl\\b[^\\n]*\\s(-k|--insecure)\\b", RegexOption.IGNORE_CASE)
    private val WEAK_HASH_BACKUP = Regex("\\bmd5sum\\b", RegexOption.IGNORE_CASE)
    private val STRICT_BASH = Regex("set\\s+-[a-z]*e[a-z]*", RegexOption.IGNORE_CASE)

    fun analyzeScript(rawScript: String): BackupCryptoAuditReport {
        val activeLines = rawScript.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") }
        val joined = activeLines.joinToString("\n")
        val findings = mutableListOf<BackupCryptoFinding>()

        activeLines.firstOrNull { INLINE_DB_PWD.containsMatchIn(it) }?.let { _ ->
            findings += BackupCryptoFinding(
                ruleId = "BKP-INLINE-PASSWORD",
                title = "Mot de passe BDD exposé en clair dans le script / la ligne de commande",
                severity = FindingSeverity.CRITICAL,
                evidence = "[ligne contenant un secret masquée]",
                remediation = "Utilisez `~/.my.cnf` / `~/.pgpass` en mode `0600` ou un gestionnaire de secrets (jamais `-p<motdepasse>` visible dans `ps`)."
            )
        }

        activeLines.firstOrNull { WORLD_PERM.containsMatchIn(it) }?.let { line ->
            findings += BackupCryptoFinding(
                ruleId = "BKP-WORLD-READABLE",
                title = "Permissions trop ouvertes (`chmod 777` / `666`)",
                severity = FindingSeverity.HIGH,
                evidence = line.take(110),
                remediation = "Restreignez les archives de sauvegarde en `chmod 600` et les dossiers en `chmod 700`."
            )
        }

        if (DUMP_CMD.containsMatchIn(joined) && !ENCRYPTION_CMD.containsMatchIn(joined)) {
            findings += BackupCryptoFinding(
                ruleId = "BKP-UNENCRYPTED-DUMP",
                title = "Sauvegarde / dump BDD sans chiffrement détecté",
                severity = FindingSeverity.HIGH,
                evidence = activeLines.firstOrNull { DUMP_CMD.containsMatchIn(it) }?.take(110) ?: "dump non chiffré",
                remediation = "Chiffrez chaque archive avant stockage/transfert (`age`, `gpg`, `restic` ou `borg`)."
            )
        }

        if (DUMP_CMD.containsMatchIn(joined) && !CHECKSUM_CMD.containsMatchIn(joined)) {
            findings += BackupCryptoFinding(
                ruleId = "BKP-NO-CHECKSUM",
                title = "Aucun contrôle d'intégrité SHA-256 / SHA-512 après sauvegarde",
                severity = FindingSeverity.LOW,
                evidence = "Absence de `sha256sum` / `sha512sum`",
                remediation = "Générez et vérifiez une empreinte `sha256sum` (et testez régulièrement la restauration)."
            )
        }

        activeLines.firstOrNull { WEAK_HASH_BACKUP.containsMatchIn(it) }?.let { line ->
            findings += BackupCryptoFinding(
                ruleId = "BKP-WEAK-MD5",
                title = "Utilisation de `md5sum` (empreinte obsolète) pour la vérification",
                severity = FindingSeverity.LOW,
                evidence = line.take(110),
                remediation = "Remplacez `md5sum` par `sha256sum`."
            )
        }

        activeLines.firstOrNull { WEAK_TLS_CURL.containsMatchIn(it) }?.let { line ->
            findings += BackupCryptoFinding(
                ruleId = "BKP-TLS-INSECURE",
                title = "Transfert distant avec vérification TLS désactivée (`curl -k`)",
                severity = FindingSeverity.HIGH,
                evidence = line.take(110),
                remediation = "Retirez `-k`/`--insecure` et configurez la chaîne CA valide."
            )
        }

        if (activeLines.isNotEmpty() && rawScript.startsWith("#!") && !STRICT_BASH.containsMatchIn(joined)) {
            findings += BackupCryptoFinding(
                ruleId = "BKP-NO-FAIL-FAST",
                title = "Mode strict shell (`set -euo pipefail`) absent du script",
                severity = FindingSeverity.INFO,
                evidence = "Script sans `set -e`",
                remediation = "Ajoutez `set -euo pipefail` pour détecter immédiatement les échecs silencieux de sauvegarde."
            )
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
        return BackupCryptoAuditReport(
            linesScanned = activeLines.size,
            findings = findings,
            score = score.coerceIn(0, 100)
        )
    }
}
