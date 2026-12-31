package com.aesoltec.afrowebserv.data.security.assessment

import com.aesoltec.afrowebserv.data.network.NetsUtil
import com.aesoltec.afrowebserv.data.network.SubnetHostPorts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.net.InetSocketAddress
import java.net.Socket

data class MonitoredPortRule(
    val port: Int,
    val service: String,
    val severity: FindingSeverity,
    val isCleartext: Boolean,
    val riskSummary: String,
    val remediation: String
)

data class ExposureFinding(
    val host: String,
    val port: Int,
    val service: String,
    val severity: FindingSeverity,
    val isCleartext: Boolean,
    val riskSummary: String,
    val remediation: String,
    val latencyMs: Long = 0L
)

data class ExposureAssessmentReport(
    val targetLabel: String,
    val analyzedHosts: Int,
    val findings: List<ExposureFinding>,
    val postureScore: Int, // 100 = aucune exposition critique/haute
    val error: String? = null
)

/**
 * Audit défensif d'exposition des services réseau (TCP connect non intrusif, sans charge utile ni exploitation).
 * Compare les ports ouverts à une matrice de risques et fournit des recommandations de durcissement.
 */
object ServiceExposureEngine {

    val RISK_MATRIX: List<MonitoredPortRule> = listOf(
        MonitoredPortRule(
            port = 23,
            service = "Telnet",
            severity = FindingSeverity.CRITICAL,
            isCleartext = true,
            riskSummary = "Administration distante en clair (identifiants et commandes interceptables).",
            remediation = "Désactiver Telnet (/ip service disable telnet) et utiliser SSH ou un VPN d'admin."
        ),
        MonitoredPortRule(
            port = 21,
            service = "FTP",
            severity = FindingSeverity.HIGH,
            isCleartext = true,
            riskSummary = "Transfert de fichiers et authentification sans chiffrement.",
            remediation = "Désactiver FTP (/ip service disable ftp) et privilégier SFTP/FTPS."
        ),
        MonitoredPortRule(
            port = 445,
            service = "SMB / CIFS",
            severity = FindingSeverity.CRITICAL,
            isCleartext = false,
            riskSummary = "Partage Windows exposé : cible fréquente de mouvements latéraux et ransomwares.",
            remediation = "Bloquer TCP 445 entre VLANs et sur le WAN ; restreindre aux serveurs autorisés."
        ),
        MonitoredPortRule(
            port = 139,
            service = "NetBIOS",
            severity = FindingSeverity.HIGH,
            isCleartext = true,
            riskSummary = "Protocole legacy divulguant les noms de machines et partages LAN.",
            remediation = "Désactiver NetBIOS sur TCP/IP et filtrer TCP 139 en dehors du VLAN bureau."
        ),
        MonitoredPortRule(
            port = 3389,
            service = "RDP",
            severity = FindingSeverity.HIGH,
            isCleartext = false,
            riskSummary = "Bureau à distance exposé : ne jamais laisser accessible depuis un réseau non fiable.",
            remediation = "Placer RDP derrière un VPN WireGuard/IPsec et activer NLA + filtrage IP."
        ),
        MonitoredPortRule(
            port = 5900,
            service = "VNC",
            severity = FindingSeverity.HIGH,
            isCleartext = true,
            riskSummary = "Contrôle d'écran à distance souvent faiblement authentifié ou non chiffré.",
            remediation = "Tunneler VNC via SSH ou VPN et désactiver l'écoute directe."
        ),
        MonitoredPortRule(
            port = 8728,
            service = "RouterOS API (clair)",
            severity = FindingSeverity.HIGH,
            isCleartext = true,
            riskSummary = "API binaire MikroTik non chiffrée exposée sur le réseau.",
            remediation = "Désactiver api (8728), activer api-ssl (8729) et restreindre address= au VLAN admin."
        ),
        MonitoredPortRule(
            port = 8291,
            service = "WinBox",
            severity = FindingSeverity.MEDIUM,
            isCleartext = false,
            riskSummary = "Console d'administration MikroTik accessible depuis cet hôte.",
            remediation = "Limiter /ip service set winbox address=<VLAN-ADMIN> et maintenir RouterOS à jour."
        ),
        MonitoredPortRule(
            port = 80,
            service = "HTTP",
            severity = FindingSeverity.MEDIUM,
            isCleartext = true,
            riskSummary = "Interface web sans TLS exposant formulaires et sessions en clair.",
            remediation = "Activer HTTPS (www-ssl / TLS 1.2+) et rediriger ou bloquer le port 80 admin."
        ),
        MonitoredPortRule(
            port = 8080,
            service = "HTTP Alt / Proxy",
            severity = FindingSeverity.MEDIUM,
            isCleartext = true,
            riskSummary = "Service web alternatif en clair ou proxy pouvant divulguer des informations.",
            remediation = "Vérifier l'authentification, passer en HTTPS et filtrer les sources autorisées."
        ),
        MonitoredPortRule(
            port = 22,
            service = "SSH",
            severity = FindingSeverity.LOW,
            isCleartext = false,
            riskSummary = "Service d'administration chiffré mais à restreindre au réseau de gestion.",
            remediation = "Restreindre par IP, préférer les clés SSH et désactiver l'accès root direct."
        ),
        MonitoredPortRule(
            port = 8729,
            service = "RouterOS API-SSL",
            severity = FindingSeverity.LOW,
            isCleartext = false,
            riskSummary = "API RouterOS chiffrée : bonne pratique à combiner avec une ACL IP.",
            remediation = "Conserver api-ssl et limiter address= au sous-réseau d'administration."
        ),
        MonitoredPortRule(
            port = 443,
            service = "HTTPS",
            severity = FindingSeverity.INFO,
            isCleartext = false,
            riskSummary = "Service web chiffré TLS détecté.",
            remediation = "Vérifier la validité du certificat et les en-têtes de sécurité HTTP."
        ),
        MonitoredPortRule(
            port = 53,
            service = "DNS",
            severity = FindingSeverity.MEDIUM,
            isCleartext = true,
            riskSummary = "Serveur DNS joignable : s'assurer qu'il n'accepte pas la récursion ouverte côté WAN.",
            remediation = "Bloquer UDP/TCP 53 en entrée sur l'interface WAN."
        ),
        MonitoredPortRule(
            port = 3306,
            service = "MySQL / MariaDB",
            severity = FindingSeverity.CRITICAL,
            isCleartext = false,
            riskSummary = "Base de données directement accessible sur le réseau.",
            remediation = "Lier MySQL sur 127.0.0.1 uniquement ou restreindre strictement via pare-feu."
        ),
        MonitoredPortRule(
            port = 5432,
            service = "PostgreSQL",
            severity = FindingSeverity.CRITICAL,
            isCleartext = false,
            riskSummary = "Base PostgreSQL directement accessible sur le réseau.",
            remediation = "Restreindre pg_hba.conf et bloquer TCP 5432 hors réseau applicatif interne."
        )
    )

    private val RULE_BY_PORT = RISK_MATRIX.associateBy { it.port }

    suspend fun assessSingleHost(
        rawHost: String,
        timeoutMs: Int = 900,
        scope: AuditScopePolicy? = null,
        explicitAuthorizationConfirmed: Boolean = true
    ): ExposureAssessmentReport = withContext(Dispatchers.IO) {
        val validation = ScopePolicyValidator.validateTarget(
            rawTarget = rawHost,
            scope = scope,
            explicitAuthorizationConfirmed = explicitAuthorizationConfirmed,
            resolveDns = true
        )
        if (!validation.allowed) {
            return@withContext ExposureAssessmentReport(
                targetLabel = rawHost.trim(),
                analyzedHosts = 0,
                findings = emptyList(),
                postureScore = 0,
                error = validation.rejectionReason ?: "Cible hors périmètre autorisé."
            )
        }
        val host = validation.normalizedTarget
        val allowedPorts = scope?.allowedPorts()?.takeIf { it.isNotEmpty() }
        val rulesToCheck = if (allowedPorts != null) {
            RISK_MATRIX.filter { it.port in allowedPorts }
        } else RISK_MATRIX

        val sem = Semaphore(4) // Débit volontairement limité pour ne pas saturer l'équipement
        val findings = coroutineScope {
            rulesToCheck.map { rule ->
                async {
                    sem.withPermit {
                        val t0 = System.currentTimeMillis()
                        val open = runCatching {
                            Socket().use { s ->
                                s.connect(InetSocketAddress(host, rule.port), timeoutMs)
                                true
                            }
                        }.getOrDefault(false)
                        if (open) {
                            ExposureFinding(
                                host = host,
                                port = rule.port,
                                service = rule.service,
                                severity = rule.severity,
                                isCleartext = rule.isCleartext,
                                riskSummary = rule.riskSummary,
                                remediation = rule.remediation,
                                latencyMs = (System.currentTimeMillis() - t0).coerceAtLeast(1L)
                            )
                        } else null
                    }
                }
            }.awaitAll().filterNotNull().sortedByDescending { it.severity.weight }
        }
        ExposureAssessmentReport(
            targetLabel = host,
            analyzedHosts = 1,
            findings = findings,
            postureScore = computePostureScore(findings)
        )
    }

    fun assessFromPortScanSnapshot(
        targetSpec: String,
        hosts: List<SubnetHostPorts>
    ): ExposureAssessmentReport {
        val findings = mutableListOf<ExposureFinding>()
        hosts.forEach { host ->
            host.openPorts.forEach { openPort ->
                val rule = RULE_BY_PORT[openPort.port]
                if (rule != null) {
                    findings += ExposureFinding(
                        host = host.ip,
                        port = openPort.port,
                        service = rule.service,
                        severity = rule.severity,
                        isCleartext = rule.isCleartext,
                        riskSummary = rule.riskSummary,
                        remediation = rule.remediation,
                        latencyMs = openPort.latencyMs
                    )
                }
            }
        }
        val sorted = findings.sortedWith(
            compareByDescending<ExposureFinding> { it.severity.weight }.thenBy { it.host }.thenBy { it.port }
        )
        return ExposureAssessmentReport(
            targetLabel = targetSpec.ifBlank { "Snapshot scan LAN" },
            analyzedHosts = hosts.size,
            findings = sorted,
            postureScore = computePostureScore(sorted)
        )
    }

    fun computePostureScore(findings: List<ExposureFinding>): Int {
        var penalty = 0
        val uniqueRiskPorts = findings.distinctBy { "${it.host}:${it.port}" }
        uniqueRiskPorts.forEach { f ->
            penalty += when (f.severity) {
                FindingSeverity.CRITICAL -> 25
                FindingSeverity.HIGH -> 14
                FindingSeverity.MEDIUM -> 7
                FindingSeverity.LOW -> 2
                FindingSeverity.INFO -> 0
            }
        }
        return (100 - penalty).coerceIn(0, 100)
    }
}
