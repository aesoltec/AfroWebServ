package com.aesoltec.afrowebserv.data.security.assessment

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class DnsEmailFinding(
    val recordType: String,
    val title: String,
    val severity: FindingSeverity,
    val passed: Boolean,
    val evidence: String,
    val remediation: String
)

data class DnsEmailAuditReport(
    val domain: String,
    val spfRecord: String?,
    val dmarcRecord: String?,
    val caaRecords: List<String>,
    val findings: List<DnsEmailFinding>,
    val score: Int,
    val error: String? = null
)

/**
 * Auditeur défensif DNS / Email anti-usurpation (`DEF-18`).
 * Vérifie SPF, DMARC, CAA et sélecteur DKIM optionnel soit via évaluation hors-ligne
 * d'enregistrements TXT collés, soit via interrogation passive DNS-over-HTTPS (DoH)
 * bornée par `ScopePolicyValidator`.
 */
object DnsEmailSecurityAuditor {

    private val DOMAIN_REGEX = Regex("^(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,}$")
    private val SPF_LOOKUP_MECH_REGEX = Regex("\\b(include:|a:|a\\b|mx:|mx\\b|ptr:|ptr\\b|exists:|redirect=)", RegexOption.IGNORE_CASE)

    suspend fun auditDomainViaDoH(
        rawDomain: String,
        dkimSelector: String = "",
        scope: AuditScopePolicy?,
        explicitAuthorizationConfirmed: Boolean
    ): DnsEmailAuditReport = withContext(Dispatchers.IO) {
        val domain = rawDomain.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
            .lowercase(Locale.ROOT)

        if (!DOMAIN_REGEX.matches(domain)) {
            return@withContext DnsEmailAuditReport(domain, null, null, emptyList(), emptyList(), 0, "Nom de domaine invalide (ex: example.org).")
        }

        val validation = ScopePolicyValidator.validateTarget(
            rawTarget = domain,
            scope = scope,
            explicitAuthorizationConfirmed = explicitAuthorizationConfirmed,
            resolveDns = false
        )
        if (!validation.allowed) {
            return@withContext DnsEmailAuditReport(
                domain = domain,
                spfRecord = null,
                dmarcRecord = null,
                caaRecords = emptyList(),
                findings = emptyList(),
                score = 0,
                error = validation.rejectionReason ?: "Domaine hors périmètre autorisé."
            )
        }

        try {
            val rootTxt = queryDohRecords(domain, "TXT")
            val dmarcTxt = queryDohRecords("_dmarc.$domain", "TXT")
            val caa = queryDohRecords(domain, "CAA")
            val cleanSelector = dkimSelector.trim().lowercase(Locale.ROOT).filter { it.isLetterOrDigit() || it == '-' || it == '_' }
            val dkimTxt = if (cleanSelector.isNotEmpty()) {
                queryDohRecords("$cleanSelector._domainkey.$domain", "TXT")
            } else emptyList()

            evaluateRecords(
                domain = domain,
                rootTxtRecords = rootTxt,
                dmarcTxtRecords = dmarcTxt,
                caaRecords = caa,
                dkimSelector = cleanSelector.ifEmpty { null },
                dkimTxtRecords = dkimTxt
            )
        } catch (e: Exception) {
            DnsEmailAuditReport(
                domain = domain,
                spfRecord = null,
                dmarcRecord = null,
                caaRecords = emptyList(),
                findings = emptyList(),
                score = 0,
                error = "Échec requête DoH : ${e.message ?: "erreur réseau"}"
            )
        }
    }

    fun evaluateRecords(
        domain: String,
        rootTxtRecords: List<String>,
        dmarcTxtRecords: List<String>,
        caaRecords: List<String>,
        dkimSelector: String? = null,
        dkimTxtRecords: List<String> = emptyList()
    ): DnsEmailAuditReport {
        val findings = mutableListOf<DnsEmailFinding>()
        val spf = rootTxtRecords.firstOrNull { it.trim().startsWith("v=spf1", ignoreCase = true) }?.trim()
        val dmarc = dmarcTxtRecords.firstOrNull { it.trim().startsWith("v=DMARC1", ignoreCase = true) }?.trim()

        // 1. SPF
        if (spf == null) {
            findings += DnsEmailFinding(
                recordType = "SPF",
                title = "Enregistrement SPF manquant",
                severity = FindingSeverity.HIGH,
                passed = false,
                evidence = "Aucun TXT `v=spf1` sur $domain",
                remediation = "Publiez un enregistrement TXT SPF se terminant par `-all` (ou `~all` pendant la phase de test)."
            )
        } else {
            val lower = spf.lowercase(Locale.ROOT)
            val lookups = SPF_LOOKUP_MECH_REGEX.findAll(spf).count()
            when {
                lower.contains("+all") || Regex("(?<!\\S)all(?!\\S)").containsMatchIn(lower) -> {
                    findings += DnsEmailFinding(
                        recordType = "SPF",
                        title = "Politique SPF permissive (`+all` / `all`)",
                        severity = FindingSeverity.CRITICAL,
                        passed = false,
                        evidence = spf.take(120),
                        remediation = "Remplacez impérativement `+all` par `-all` pour empêcher toute usurpation d'expéditeur."
                    )
                }
                lower.contains("?all") -> {
                    findings += DnsEmailFinding(
                        recordType = "SPF",
                        title = "Politique SPF neutre (`?all`)",
                        severity = FindingSeverity.MEDIUM,
                        passed = false,
                        evidence = spf.take(120),
                        remediation = "Durcissez vers `~all` puis `-all` une fois vos serveurs émetteurs inventoriés."
                    )
                }
                lower.contains("~all") -> {
                    findings += DnsEmailFinding(
                        recordType = "SPF",
                        title = "Politique SPF SoftFail (`~all`)",
                        severity = FindingSeverity.LOW,
                        passed = true,
                        evidence = spf.take(120),
                        remediation = "Acceptable en transition ; visez `-all` si DMARC est en `reject`."
                    )
                }
                lower.contains("-all") -> {
                    findings += DnsEmailFinding(
                        recordType = "SPF",
                        title = "Politique SPF stricte (`-all`)",
                        severity = FindingSeverity.INFO,
                        passed = true,
                        evidence = spf.take(120),
                        remediation = "Configuration conforme."
                    )
                }
            }
            if (lookups > 10) {
                findings += DnsEmailFinding(
                    recordType = "SPF",
                    title = "Limite RFC 7208 dépassée ($lookups mécanismes DNS > 10)",
                    severity = FindingSeverity.MEDIUM,
                    passed = false,
                    evidence = "Nombre de lookups estimé : $lookups",
                    remediation = "Aplatissez ou simplifiez les directives `include:` pour rester <= 10 requêtes DNS."
                )
            }
        }

        // 2. DMARC
        if (dmarc == null) {
            findings += DnsEmailFinding(
                recordType = "DMARC",
                title = "Enregistrement DMARC manquant (`_dmarc.$domain`)",
                severity = FindingSeverity.HIGH,
                passed = false,
                evidence = "Aucun TXT `v=DMARC1`",
                remediation = "Publiez `v=DMARC1; p=quarantine; rua=mailto:dmarc@$domain` puis évoluez vers `p=reject`."
            )
        } else {
            val lower = dmarc.lowercase(Locale.ROOT)
            when {
                lower.contains("p=reject") -> findings += DnsEmailFinding(
                    recordType = "DMARC",
                    title = "Politique DMARC stricte (`p=reject`)",
                    severity = FindingSeverity.INFO,
                    passed = true,
                    evidence = dmarc.take(120),
                    remediation = "Protection anti-spoofing optimale."
                )
                lower.contains("p=quarantine") -> findings += DnsEmailFinding(
                    recordType = "DMARC",
                    title = "Politique DMARC `p=quarantine`",
                    severity = FindingSeverity.LOW,
                    passed = true,
                    evidence = dmarc.take(120),
                    remediation = "Bonne protection ; planifiez le passage à `p=reject`."
                )
                else -> findings += DnsEmailFinding(
                    recordType = "DMARC",
                    title = "Politique DMARC en observation seule (`p=none`)",
                    severity = FindingSeverity.MEDIUM,
                    passed = false,
                    evidence = dmarc.take(120),
                    remediation = "Après analyse des rapports `rua`, migrez vers `p=quarantine` puis `p=reject`."
                )
            }
            if (!lower.contains("rua=")) {
                findings += DnsEmailFinding(
                    recordType = "DMARC",
                    title = "Adresse de rapports agrégés `rua=` absente",
                    severity = FindingSeverity.LOW,
                    passed = false,
                    evidence = dmarc.take(120),
                    remediation = "Ajoutez `rua=mailto:dmarc@$domain` pour superviser les rejets et usurpations."
                )
            }
        }

        // 3. CAA
        if (caaRecords.isEmpty()) {
            findings += DnsEmailFinding(
                recordType = "CAA",
                title = "Enregistrement DNS CAA absent",
                severity = FindingSeverity.LOW,
                passed = false,
                evidence = "Aucune restriction d'autorité de certification (CA)",
                remediation = "Ajoutez un CAA (ex: `0 issue \"letsencrypt.org\"`) pour limiter les autorités autorisées."
            )
        } else {
            findings += DnsEmailFinding(
                recordType = "CAA",
                title = "Enregistrement CAA présent (${caaRecords.size})",
                severity = FindingSeverity.INFO,
                passed = true,
                evidence = caaRecords.joinToString(" | ").take(120),
                remediation = "Vérifiez périodiquement que seules vos CA officielles sont autorisées."
            )
        }

        // 4. Optional DKIM selector
        if (!dkimSelector.isNullOrBlank()) {
            val dkim = dkimTxtRecords.firstOrNull { it.contains("v=DKIM1", ignoreCase = true) || it.contains("p=", ignoreCase = true) }
            findings += if (dkim != null) {
                DnsEmailFinding(
                    recordType = "DKIM",
                    title = "Clé publique DKIM trouvée (sélecteur `$dkimSelector`)",
                    severity = FindingSeverity.INFO,
                    passed = true,
                    evidence = dkim.take(100),
                    remediation = "Privilégiez des clés RSA >= 2048 bits et une rotation régulière."
                )
            } else {
                DnsEmailFinding(
                    recordType = "DKIM",
                    title = "Aucun enregistrement DKIM pour le sélecteur `$dkimSelector`",
                    severity = FindingSeverity.MEDIUM,
                    passed = false,
                    evidence = "$dkimSelector._domainkey.$domain introuvable",
                    remediation = "Activez la signature DKIM sur votre relais mail ou vérifiez le nom exact du sélecteur."
                )
            }
        }

        var score = 100
        findings.forEach { f ->
            if (!f.passed) {
                score -= when (f.severity) {
                    FindingSeverity.CRITICAL -> 30
                    FindingSeverity.HIGH -> 20
                    FindingSeverity.MEDIUM -> 12
                    FindingSeverity.LOW -> 6
                    FindingSeverity.INFO -> 0
                }
            }
        }

        return DnsEmailAuditReport(
            domain = domain,
            spfRecord = spf,
            dmarcRecord = dmarc,
            caaRecords = caaRecords,
            findings = findings,
            score = score.coerceIn(0, 100)
        )
    }

    internal fun parseDohJsonAnswers(jsonText: String): List<String> {
        if (jsonText.isBlank()) return emptyList()
        return runCatching {
            val obj = Json.parseToJsonElement(jsonText).jsonObject
            val answers = obj["Answer"]?.jsonArray ?: return emptyList()
            answers.mapNotNull { ans ->
                ans.jsonObject["data"]?.jsonPrimitive?.content
                    ?.trim()
                    ?.removeSurrounding("\"")
                    ?.replace("\" \"", "")
            }.filter { it.isNotBlank() }
        }.getOrDefault(emptyList())
    }

    private fun queryDohRecords(name: String, type: String): List<String> {
        var conn: HttpURLConnection? = null
        return try {
            val encodedName = URLEncoder.encode(name, "UTF-8")
            val url = URL("https://dns.google/resolve?name=$encodedName&type=$type")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 6000
                readTimeout = 7000
                setRequestProperty("Accept", "application/dns-json")
                setRequestProperty("User-Agent", "AfroWebServ-DnsEmailAudit/1.0")
            }
            if (conn.responseCode !in 200..299) return emptyList()
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            parseDohJsonAnswers(body)
        } finally {
            conn?.disconnect()
        }
    }
}
