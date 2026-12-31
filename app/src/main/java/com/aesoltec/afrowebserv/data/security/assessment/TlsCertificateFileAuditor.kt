package com.aesoltec.afrowebserv.data.security.assessment

import java.io.ByteArrayInputStream
import java.security.cert.CertificateFactory
import java.security.cert.X509Certificate
import java.security.interfaces.DSAPublicKey
import java.security.interfaces.ECPublicKey
import java.security.interfaces.RSAPublicKey
import java.util.concurrent.TimeUnit

data class CertAuditFinding(
    val title: String,
    val severity: FindingSeverity,
    val remediation: String
)

data class TlsCertificateAuditReport(
    val subject: String,
    val issuer: String,
    val algorithmSummary: String,
    val sigAlgorithm: String,
    val daysRemaining: Long,
    val validitySpanDays: Long,
    val isSelfSigned: Boolean,
    val sanCount: Int,
    val findings: List<CertAuditFinding>,
    val score: Int,
    val error: String? = null
)

/**
 * Inspecteur hors-ligne de certificats X.509 / PEM (`DEF-19`).
 * Utilise exclusivement `java.security.cert.CertificateFactory` — 100 % local,
 * zéro requête réseau, zéro risque d'exposition de clé privée.
 */
object TlsCertificateFileAuditor {

    fun auditPemCertificate(rawPem: String, nowMs: Long = System.currentTimeMillis()): TlsCertificateAuditReport {
        val clean = rawPem.trim()
        if (clean.isEmpty()) {
            return emptyError("Collez ou importez un certificat X.509 au format PEM (-----BEGIN CERTIFICATE-----).")
        }
        if (clean.contains("PRIVATE KEY", ignoreCase = true)) {
            return emptyError("Par sécurité, ne collez JAMAIS une clé privée ici : fournissez uniquement le certificat public.")
        }

        val cert = runCatching {
            val factory = CertificateFactory.getInstance("X.509")
            factory.generateCertificate(ByteArrayInputStream(clean.toByteArray(Charsets.UTF_8))) as X509Certificate
        }.getOrElse { e ->
            return emptyError("Certificat PEM invalide : ${e.message ?: "format non reconnu"}")
        }

        val findings = mutableListOf<CertAuditFinding>()
        val notBeforeMs = cert.notBefore.time
        val notAfterMs = cert.notAfter.time
        val daysRemaining = TimeUnit.MILLISECONDS.toDays(notAfterMs - nowMs)
        val validitySpanDays = TimeUnit.MILLISECONDS.toDays(notAfterMs - notBeforeMs)
        val isSelfSigned = cert.subjectX500Principal == cert.issuerX500Principal
        val sigAlg = cert.sigAlgName.orEmpty()
        val sanCount = runCatching { cert.subjectAlternativeNames?.size ?: 0 }.getOrDefault(0)

        val pubKey = cert.publicKey
        val (algSummary, weakKey) = when (pubKey) {
            is RSAPublicKey -> {
                val bits = pubKey.modulus.bitLength()
                "RSA $bits bits" to (bits < 2048)
            }
            is ECPublicKey -> {
                val bits = pubKey.params.curve.field.fieldSize
                "EC $bits bits" to (bits < 256)
            }
            is DSAPublicKey -> {
                val bits = pubKey.params.p.bitLength()
                "DSA $bits bits" to true
            }
            else -> pubKey.algorithm to false
        }

        // Checks
        when {
            daysRemaining < 0 -> findings += CertAuditFinding(
                title = "Certificat EXPIRÉ depuis ${-daysRemaining} jour(s)",
                severity = FindingSeverity.CRITICAL,
                remediation = "Renouvelez immédiatement le certificat et redéployez-le sur le service."
            )
            daysRemaining < 30 -> findings += CertAuditFinding(
                title = "Expiration imminente ($daysRemaining jour(s) restants)",
                severity = FindingSeverity.HIGH,
                remediation = "Planifiez le renouvellement automatique (ACME / Let's Encrypt ou PKI interne)."
            )
            daysRemaining < 60 -> findings += CertAuditFinding(
                title = "Expiration prochaine ($daysRemaining jour(s) restants)",
                severity = FindingSeverity.MEDIUM,
                remediation = "Vérifiez la tâche de renouvellement automatique avant échéance."
            )
        }

        if (weakKey) {
            findings += CertAuditFinding(
                title = "Clé publique faible ($algSummary)",
                severity = FindingSeverity.HIGH,
                remediation = "Régénérez le certificat avec RSA >= 2048 bits ou ECDSA P-256/P-384."
            )
        }

        if (sigAlg.contains("SHA1", ignoreCase = true) || sigAlg.contains("MD5", ignoreCase = true)) {
            findings += CertAuditFinding(
                title = "Algorithme de signature déprécié ($sigAlg)",
                severity = FindingSeverity.CRITICAL,
                remediation = "Réémettez le certificat avec SHA-256 ou SHA-384 (ex: SHA256withRSA / SHA256withECDSA)."
            )
        }

        if (isSelfSigned) {
            findings += CertAuditFinding(
                title = "Certificat auto-signé",
                severity = FindingSeverity.MEDIUM,
                remediation = "Acceptable uniquement en labo/LAN maîtrisé ; utilisez une CA reconnue ou une PKI interne en production."
            )
        }

        if (sanCount == 0) {
            findings += CertAuditFinding(
                title = "Aucune extension SAN (Subject Alternative Name)",
                severity = FindingSeverity.MEDIUM,
                remediation = "Les navigateurs modernes exigent la présence des DNS/IP dans l'extension SAN."
            )
        }

        if (validitySpanDays > 398) {
            findings += CertAuditFinding(
                title = "Durée de validité excessive ($validitySpanDays jours > 398)",
                severity = FindingSeverity.LOW,
                remediation = "Limitez la durée de vie des certificats serveur publics à 398 jours maximum (standard CA/B Forum)."
            )
        }

        var score = 100
        findings.forEach { f ->
            score -= when (f.severity) {
                FindingSeverity.CRITICAL -> 30
                FindingSeverity.HIGH -> 18
                FindingSeverity.MEDIUM -> 10
                FindingSeverity.LOW -> 5
                FindingSeverity.INFO -> 0
            }
        }

        return TlsCertificateAuditReport(
            subject = cert.subjectX500Principal.name,
            issuer = cert.issuerX500Principal.name,
            algorithmSummary = algSummary,
            sigAlgorithm = sigAlg,
            daysRemaining = daysRemaining,
            validitySpanDays = validitySpanDays,
            isSelfSigned = isSelfSigned,
            sanCount = sanCount,
            findings = findings,
            score = score.coerceIn(0, 100)
        )
    }

    private fun emptyError(msg: String) = TlsCertificateAuditReport(
        subject = "—",
        issuer = "—",
        algorithmSummary = "—",
        sigAlgorithm = "—",
        daysRemaining = 0,
        validitySpanDays = 0,
        isSelfSigned = false,
        sanCount = 0,
        findings = emptyList(),
        score = 0,
        error = msg
    )
}
