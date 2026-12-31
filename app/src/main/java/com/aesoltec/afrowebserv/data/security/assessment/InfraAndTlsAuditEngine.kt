package com.aesoltec.afrowebserv.data.security.assessment

import com.aesoltec.afrowebserv.data.network.NetworkToolboxEngine
import com.aesoltec.afrowebserv.data.network.SnmpClient
import com.aesoltec.afrowebserv.data.network.SslCertificateReport
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.util.Locale

data class InfraAuditFinding(
    val id: String,
    val category: String, // DNS, TLS, SNMP, HTTP
    val title: String,
    val status: GuardianFindingStatus,
    val severity: FindingSeverity,
    val evidence: String,
    val remediation: String,
    val cweId: String = ""
)

data class InfraAndTlsAuditReport(
    val targetHost: String,
    val scopeMatchedRule: String,
    val sslReport: SslCertificateReport? = null,
    val findings: List<InfraAuditFinding>,
    val score: Int,
    val error: String? = null
)

/**
 * Auditeur d'infrastructure (DNS, SNMP lecture seule, TLS/certificats) strictement borné par [ScopePolicyValidator].
 * Aucun envoi massif ni bruteforce : uniquement des requêtes ciblées et non destructives.
 */
object InfraAndTlsAuditEngine {

    private val WEAK_CIPHER_TOKENS = listOf("RC4", "DES", "3DES", "MD5", "NULL", "EXPORT", "ANON")

    suspend fun runAudit(
        rawTarget: String,
        scope: AuditScopePolicy?,
        explicitAuthorizationConfirmed: Boolean,
        tlsPort: Int = 443,
        checkSnmpDefaults: Boolean = true,
        checkDnsRecursion: Boolean = true
    ): InfraAndTlsAuditReport = withContext(Dispatchers.IO) {
        val validation = ScopePolicyValidator.validateTarget(
            rawTarget = rawTarget,
            scope = scope,
            explicitAuthorizationConfirmed = explicitAuthorizationConfirmed,
            resolveDns = true
        )
        if (!validation.allowed) {
            return@withContext InfraAndTlsAuditReport(
                targetHost = validation.normalizedTarget,
                scopeMatchedRule = "",
                findings = emptyList(),
                score = 0,
                error = validation.rejectionReason ?: "Cible hors périmètre autorisé."
            )
        }

        val host = validation.normalizedTarget
        val findings = mutableListOf<InfraAuditFinding>()

        // 1. Deep TLS / Certificate analysis
        val sslAndHttp = runCatching { NetworkToolboxEngine.inspectSslAndHttp("https://$host:$tlsPort", tlsPort) }.getOrNull()
        val ssl = sslAndHttp?.sslReport
        if (ssl != null && ssl.error == null) {
            if (ssl.isExpired) {
                findings += InfraAuditFinding(
                    id = "TLS-EXP-01",
                    category = "TLS",
                    title = "Certificat TLS expiré",
                    status = GuardianFindingStatus.MISCONFIGURATION,
                    severity = FindingSeverity.CRITICAL,
                    evidence = "Expiré depuis le ${ssl.validUntil} (${ssl.subject})",
                    remediation = "Renouveler immédiatement le certificat TLS.",
                    cweId = "CWE-298"
                )
            } else if (ssl.daysRemaining in 0..30) {
                findings += InfraAuditFinding(
                    id = "TLS-EXP-02",
                    category = "TLS",
                    title = "Certificat TLS proche de l'expiration",
                    status = GuardianFindingStatus.RISK,
                    severity = FindingSeverity.MEDIUM,
                    evidence = "Expire dans ${ssl.daysRemaining} jour(s) (${ssl.validUntil}).",
                    remediation = "Planifier le renouvellement automatique ACME / Let's Encrypt.",
                    cweId = "CWE-298"
                )
            } else {
                findings += InfraAuditFinding(
                    id = "TLS-VALID-01",
                    category = "TLS",
                    title = "Validité temporelle du certificat",
                    status = GuardianFindingStatus.PASS,
                    severity = FindingSeverity.INFO,
                    evidence = "Valide jusqu'au ${ssl.validUntil} (${ssl.daysRemaining} j restants).",
                    remediation = "Aucune action."
                )
            }

            if (!ssl.isTrustedBySystem) {
                findings += InfraAuditFinding(
                    id = "TLS-TRUST-01",
                    category = "TLS",
                    title = "Certificat auto-signé ou chaîne incomplète",
                    status = GuardianFindingStatus.MISCONFIGURATION,
                    severity = FindingSeverity.MEDIUM,
                    evidence = "Émetteur : ${ssl.issuer.ifBlank { "Inconnu" }}",
                    remediation = "Installer la chaîne intermédiaire complète ou un certificat signé par une AC de confiance.",
                    cweId = "CWE-295"
                )
            }

            val proto = ssl.protocol.uppercase(Locale.ROOT)
            val weakProto = proto.contains("TLSV1.0") || proto.contains("TLSV1.1") || proto.contains("SSLV")
            findings += InfraAuditFinding(
                id = "TLS-PROTO-01",
                category = "TLS",
                title = "Protocole TLS négocié ($proto)",
                status = if (weakProto) GuardianFindingStatus.MISCONFIGURATION else GuardianFindingStatus.PASS,
                severity = if (weakProto) FindingSeverity.HIGH else FindingSeverity.INFO,
                evidence = "Protocole=$proto · Suite=${ssl.cipherSuite}",
                remediation = "Désactiver TLS 1.0/1.1 et activer TLS 1.2/1.3.",
                cweId = "CWE-326"
            )

            val upperCipher = ssl.cipherSuite.uppercase(Locale.ROOT)
            val weakToken = WEAK_CIPHER_TOKENS.firstOrNull { upperCipher.contains(it) }
            if (weakToken != null) {
                findings += InfraAuditFinding(
                    id = "TLS-CIPHER-01",
                    category = "TLS",
                    title = "Suite cryptographique faible ($weakToken)",
                    status = GuardianFindingStatus.MISCONFIGURATION,
                    severity = FindingSeverity.HIGH,
                    evidence = "Suite négociée : ${ssl.cipherSuite}",
                    remediation = "Restreindre les suites à ECDHE/AEAD (AES-GCM, ChaCha20-Poly1305).",
                    cweId = "CWE-327"
                )
            }
        } else {
            findings += InfraAuditFinding(
                id = "TLS-UNREACH-01",
                category = "TLS",
                title = "Port TLS $tlsPort non actif ou inaccessible",
                status = GuardianFindingStatus.OBSERVATION,
                severity = FindingSeverity.INFO,
                evidence = ssl?.error ?: "Aucun service TLS sur le port $tlsPort.",
                remediation = "Si une interface d'administration HTTP (80) est ouverte, migrez-la vers HTTPS."
            )
        }

        // 2. Non-intrusive DNS open recursion check (single UDP query with RD=1)
        if (checkDnsRecursion) {
            val dnsOpen = probeDnsRecursion(host)
            findings += InfraAuditFinding(
                id = "DNS-REC-01",
                category = "DNS",
                title = "Test de récursion DNS exposée (UDP/53)",
                status = if (dnsOpen) GuardianFindingStatus.MISCONFIGURATION else GuardianFindingStatus.PASS,
                severity = if (dnsOpen) FindingSeverity.HIGH else FindingSeverity.INFO,
                evidence = if (dnsOpen) "Le service DNS sur $host:53 répond aux requêtes récursives depuis ce poste." else "Pas de récursion DNS ouverte détectée depuis ce poste.",
                remediation = "Limiter la récursion DNS aux réseaux LAN internes et bloquer UDP/TCP 53 sur le WAN.",
                cweId = "CWE-406"
            )
        }

        // 3. Controlled read-only SNMP default community check (only 'public' / 'private' sysDescr GET)
        if (checkSnmpDefaults) {
            val publicHits = listOf("public", "private").filter { comm ->
                runCatching {
                    SnmpClient.probeSnmpHost(host = host, port = 161, community = comm, timeoutMs = 1100) != null
                }.getOrDefault(false)
            }
            findings += InfraAuditFinding(
                id = "SNMP-COMM-01",
                category = "SNMP",
                title = "Contrôle communautés SNMP par défaut (lecture seule)",
                status = if (publicHits.isNotEmpty()) GuardianFindingStatus.MISCONFIGURATION else GuardianFindingStatus.PASS,
                severity = if (publicHits.isNotEmpty()) FindingSeverity.HIGH else FindingSeverity.INFO,
                evidence = if (publicHits.isNotEmpty()) {
                    "SNMPv2c répond à la communauté par défaut : ${publicHits.joinToString()}"
                } else {
                    "Aucune réponse SNMP aux chaînes « public » / « private »."
                },
                remediation = "Remplacer les communautés par défaut ou passer à SNMPv3 authentifié + chiffré.",
                cweId = "CWE-798"
            )
        }

        var score = 100
        findings.forEach { f ->
            if (f.status == GuardianFindingStatus.MISCONFIGURATION || f.status == GuardianFindingStatus.RISK) {
                score -= when (f.severity) {
                    FindingSeverity.CRITICAL -> 25
                    FindingSeverity.HIGH -> 16
                    FindingSeverity.MEDIUM -> 8
                    FindingSeverity.LOW -> 4
                    FindingSeverity.INFO -> 0
                }
            }
        }

        InfraAndTlsAuditReport(
            targetHost = host,
            scopeMatchedRule = validation.matchedRule,
            sslReport = ssl,
            findings = findings,
            score = score.coerceIn(0, 100)
        )
    }

    private fun probeDnsRecursion(host: String): Boolean {
        return runCatching {
            val out = ByteArrayOutputStream()
            // DNS Header: ID=0x4146, Flags=0x0100 (Standard query + Recursion Desired), QDCOUNT=1
            out.write(byteArrayOf(0x41, 0x46, 0x01, 0x00, 0x00, 0x01, 0x00, 0x00, 0x00, 0x00, 0x00, 0x00))
            // Question: example.com Type A Class IN
            for (label in listOf("example", "com")) {
                out.write(label.length)
                out.write(label.toByteArray(Charsets.US_ASCII))
            }
            out.write(0)
            out.write(byteArrayOf(0x00, 0x01, 0x00, 0x01))
            val queryBytes = out.toByteArray()

            DatagramSocket().use { socket ->
                socket.soTimeout = 1300
                val addr = InetAddress.getByName(host)
                socket.send(DatagramPacket(queryBytes, queryBytes.size, InetSocketAddress(addr, 53)))
                val buf = ByteArray(512)
                val resp = DatagramPacket(buf, buf.size)
                socket.receive(resp)
                if (resp.length < 4) return false
                val flags = ((buf[2].toInt() and 0xFF) shl 8) or (buf[3].toInt() and 0xFF)
                val isResponse = (flags and 0x8000) != 0
                val raBit = (flags and 0x0080) != 0 // Recursion Available
                val rcode = flags and 0x000F
                isResponse && raBit && rcode == 0
            }
        }.getOrDefault(false)
    }
}
