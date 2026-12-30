package com.aesoltec.afrowebserv.data.security.assessment

import com.aesoltec.afrowebserv.data.util.CsvUtils
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

enum class ChecklistDomain(val label: String) {
    MIKROTIK("RouterOS / Routeur"),
    WIFI("Wi-Fi / Radio"),
    LAN("Segmentation & LAN"),
    SERVICES("Accès & Chiffrement"),
    BACKUP("Sauvegarde & Logs")
}

enum class CheckStatus(val label: String) {
    PENDING("À vérifier"),
    PASS("Conforme"),
    FAIL("Non conforme"),
    NA("N/A")
}

enum class FindingSeverity(val label: String, val weight: Int) {
    INFO("Info", 1),
    LOW("Faible", 2),
    MEDIUM("Moyen", 4),
    HIGH("Élevé", 7),
    CRITICAL("Critique", 10)
}

data class ComplianceCheckItem(
    val id: String,
    val domain: ChecklistDomain,
    val title: String,
    val description: String,
    val remediation: String,
    val severity: FindingSeverity,
    val status: CheckStatus = CheckStatus.PENDING,
    val note: String = ""
)

data class ComplianceScoreSummary(
    val scorePercent: Int,
    val passedCount: Int,
    val failedCount: Int,
    val pendingCount: Int,
    val naCount: Int,
    val totalApplicableWeight: Int,
    val passedWeight: Int
)

/**
 * Référentiel de conformité défensive pour audits autorisés d'infrastructures IT / MikroTik / LAN.
 */
object ComplianceChecklistEngine {

    fun defaultChecklist(): List<ComplianceCheckItem> = listOf(
        ComplianceCheckItem(
            id = "MT-01",
            domain = ChecklistDomain.MIKROTIK,
            title = "Compte administrateur par défaut désactivé",
            description = "Le compte « admin » sans mot de passe ou avec identifiant d'usine doit être remplacé par un compte nominatif fort.",
            remediation = "Créer un utilisateur groupe full avec mot de passe fort puis désactiver « admin ».",
            severity = FindingSeverity.CRITICAL
        ),
        ComplianceCheckItem(
            id = "MT-02",
            domain = ChecklistDomain.MIKROTIK,
            title = "Services en clair désactivés (Telnet, FTP, HTTP, API 8728)",
            description = "Les services non chiffrés exposent les identifiants sur le réseau.",
            remediation = "Désactiver telnet, ftp, www et api ; activer ssh, www-ssl et api-ssl (8729).",
            severity = FindingSeverity.CRITICAL
        ),
        ComplianceCheckItem(
            id = "MT-03",
            domain = ChecklistDomain.MIKROTIK,
            title = "Liste d'adresses autorisées (address=) sur /ip service",
            description = "Restreindre WinBox, SSH et API-SSL uniquement au VLAN ou sous-réseau d'administration.",
            remediation = "Définir address=192.168.x.0/24 sur winbox, ssh et api-ssl.",
            severity = FindingSeverity.HIGH
        ),
        ComplianceCheckItem(
            id = "MT-04",
            domain = ChecklistDomain.MIKROTIK,
            title = "Pare-feu WAN input (Drop par défaut + blocage DNS 53)",
            description = "Empêcher les connexions non sollicitées et la récursion DNS ouverte depuis Internet.",
            remediation = "Ajouter drop sur input in-interface-list=WAN après established,related.",
            severity = FindingSeverity.CRITICAL
        ),
        ComplianceCheckItem(
            id = "MT-05",
            domain = ChecklistDomain.MIKROTIK,
            title = "RouterOS & firmware RouterBOARD à jour (Long-term / Stable)",
            description = "Les versions obsolètes exposent à des vulnérabilités connues.",
            remediation = "Planifier /system/package/update puis /system/routerboard/upgrade après sauvegarde.",
            severity = FindingSeverity.HIGH
        ),
        ComplianceCheckItem(
            id = "MT-06",
            domain = ChecklistDomain.MIKROTIK,
            title = "Découverte MNDP / MAC-Server restreinte au LAN",
            description = "Éviter la fuite d'informations d'équipement sur les ports WAN ou invités.",
            remediation = "Configurer neighbor-discovery et mac-winbox sur interface-list=MGMT.",
            severity = FindingSeverity.MEDIUM
        ),
        ComplianceCheckItem(
            id = "WF-01",
            domain = ChecklistDomain.WIFI,
            title = "Chiffrement WPA2-AES ou WPA3 activé (WPS désactivé)",
            description = "Écarter WEP, TKIP et le WPS vulnérable.",
            remediation = "Passer en WPA2-PSK (AES/CCMP) ou WPA3-SAE et couper WPS.",
            severity = FindingSeverity.HIGH
        ),
        ComplianceCheckItem(
            id = "WF-02",
            domain = ChecklistDomain.WIFI,
            title = "Isolation des clients Wi-Fi invités / hotspot",
            description = "Empêcher les communications directes entre postes clients sur un réseau public.",
            remediation = "Activer client-isolation / default-forwarding=no sur les points d'accès.",
            severity = FindingSeverity.HIGH
        ),
        ComplianceCheckItem(
            id = "LN-01",
            domain = ChecklistDomain.LAN,
            title = "Segmentation VLAN (Admin / Employés / Invités / Caméras)",
            description = "Limiter le rayon d'impact d'un poste compromis.",
            remediation = "Séparer le plan d'administration, les postes utilisateurs et l'IoT par VLAN + règles firewall.",
            severity = FindingSeverity.HIGH
        ),
        ComplianceCheckItem(
            id = "LN-02",
            domain = ChecklistDomain.LAN,
            title = "Protection contre les serveurs DHCP non autorisés",
            description = "Un routeur branché à l'envers peut détourner la passerelle et le DNS du LAN.",
            remediation = "Activer DHCP Snooping sur les switches managés ou /ip dhcp-server alert sur MikroTik.",
            severity = FindingSeverity.MEDIUM
        ),
        ComplianceCheckItem(
            id = "SV-01",
            domain = ChecklistDomain.SERVICES,
            title = "Certificats TLS valides & HTTP redirigé vers HTTPS",
            description = "Assurer l'intégrité et la confidentialité des portails web.",
            remediation = "Déployer TLS 1.2+/1.3, en-tête HSTS et renouveler avant expiration.",
            severity = FindingSeverity.HIGH
        ),
        ComplianceCheckItem(
            id = "SV-02",
            domain = ChecklistDomain.SERVICES,
            title = "Communautés SNMP par défaut (public/private) supprimées",
            description = "Les chaînes publiques divulguent la topologie et les compteurs d'équipements.",
            remediation = "Désactiver SNMP si inutilisé ou utiliser des communautés complexes restreintes par IP (idéalement SNMPv3).",
            severity = FindingSeverity.MEDIUM
        ),
        ComplianceCheckItem(
            id = "BK-01",
            domain = ChecklistDomain.BACKUP,
            title = "Sauvegardes chiffrées régulières stockées hors routeur",
            description = "Permettre une reprise rapide après panne ou incident.",
            remediation = "Planifier des backups .backup (aes-sha256) et exports .rsc hors ligne.",
            severity = FindingSeverity.HIGH
        ),
        ComplianceCheckItem(
            id = "BK-02",
            domain = ChecklistDomain.BACKUP,
            title = "Synchronisation NTP active & journalisation centralisée",
            description = "Des journaux correctement horodatés sont indispensables à l'analyse d'incidents.",
            remediation = "Configurer NTP + syslog distant pour les événements d'authentification et firewall.",
            severity = FindingSeverity.LOW
        )
    )

    fun computeScore(items: List<ComplianceCheckItem>): ComplianceScoreSummary {
        var passedWeight = 0
        var totalWeight = 0
        var passed = 0
        var failed = 0
        var pending = 0
        var na = 0

        items.forEach { item ->
            when (item.status) {
                CheckStatus.PASS -> {
                    passed++
                    passedWeight += item.severity.weight
                    totalWeight += item.severity.weight
                }
                CheckStatus.FAIL -> {
                    failed++
                    totalWeight += item.severity.weight
                }
                CheckStatus.PENDING -> {
                    pending++
                }
                CheckStatus.NA -> {
                    na++
                }
            }
        }

        val percent = if (totalWeight == 0) 0 else ((passedWeight * 100.0) / totalWeight).toInt().coerceIn(0, 100)
        return ComplianceScoreSummary(
            scorePercent = percent,
            passedCount = passed,
            failedCount = failed,
            pendingCount = pending,
            naCount = na,
            totalApplicableWeight = totalWeight,
            passedWeight = passedWeight
        )
    }

    fun exportCsv(
        scopeLabel: String,
        auditorName: String,
        items: List<ComplianceCheckItem>,
        summary: ComplianceScoreSummary
    ): String {
        val sb = StringBuilder()
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        sb.appendLine("# Rapport d'Audit de Securite Defensif - AfroWebServ,$now")
        sb.appendLine("# Perimetre autorise,${CsvUtils.quote(scopeLabel)},Auditeur,${CsvUtils.quote(auditorName)},Score,${summary.scorePercent}/100")
        sb.appendLine("ID,Domaine,Severite,Statut,Controle,Recommandation,Note")
        items.forEach { item ->
            sb.appendLine(
                listOf(
                    CsvUtils.quote(item.id),
                    CsvUtils.quote(item.domain.label),
                    CsvUtils.quote(item.severity.label),
                    CsvUtils.quote(item.status.label),
                    CsvUtils.quote(item.title),
                    CsvUtils.quote(item.remediation),
                    CsvUtils.quote(item.note)
                ).joinToString(",")
            )
        }
        return sb.toString()
    }

    fun exportTextReport(
        scopeLabel: String,
        auditorName: String,
        items: List<ComplianceCheckItem>,
        summary: ComplianceScoreSummary
    ): String {
        val now = SimpleDateFormat("dd/MM/yyyy HH:mm", Locale.FRANCE).format(Date())
        val sb = StringBuilder()
        sb.appendLine("====================================================")
        sb.appendLine("  RAPPORT D'AUDIT DE POSTURE SECURITE - AFROWEBSERV")
        sb.appendLine("====================================================")
        sb.appendLine("Date            : $now")
        sb.appendLine("Perimetre       : ${scopeLabel.ifBlank { "Non renseigne" }}")
        sb.appendLine("Auditeur        : ${auditorName.ifBlank { "Non renseigne" }}")
        sb.appendLine("Score conformite: ${summary.scorePercent}/100")
        sb.appendLine("Synthese        : ${summary.passedCount} OK | ${summary.failedCount} Non conforme | ${summary.pendingCount} A verifier | ${summary.naCount} N/A")
        sb.appendLine()
        val failedItems = items.filter { it.status == CheckStatus.FAIL }
            .sortedByDescending { it.severity.weight }
        if (failedItems.isNotEmpty()) {
            sb.appendLine("--- POINTS NON CONFORMES PRIORITAIRES ---")
            failedItems.forEach { item ->
                sb.appendLine("[${item.severity.label.uppercase(Locale.ROOT)}] ${item.id} - ${item.title}")
                sb.appendLine("  Action : ${item.remediation}")
                if (item.note.isNotBlank()) sb.appendLine("  Note   : ${item.note}")
            }
            sb.appendLine()
        }
        sb.appendLine("--- DETAIL COMPLET ---")
        items.forEach { item ->
            sb.appendLine("${item.id} | ${item.status.label} | ${item.severity.label} | ${item.title}")
            if (item.note.isNotBlank()) sb.appendLine("  Note : ${item.note}")
        }
        return sb.toString()
    }
}
