package com.aesoltec.afrowebserv.data.security.assessment

import com.aesoltec.afrowebserv.data.network.NetsUtil
import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URL
import java.util.Locale

data class AuditScopePolicy(
    val id: Long = 0L,
    val name: String,
    val organization: String = "",
    val authorizedCidrsCsv: String = "",
    val authorizedDomainsCsv: String = "",
    val allowedPortsCsv: String = "22,53,80,123,161,443,8080,8291,8443,8728,8729",
    val approverName: String = "",
    val validUntilMs: Long = 0L, // 0 = pas d'échéance fixée
    val allowLocalPrivateNetworks: Boolean = false
) {
    fun cidrs(): List<String> = authorizedCidrsCsv
        .split(',', ';', '\n')
        .map { it.trim() }
        .filter { it.isNotBlank() }

    fun domains(): List<String> = authorizedDomainsCsv
        .split(',', ';', '\n')
        .map { it.trim().lowercase(Locale.ROOT) }
        .filter { it.isNotBlank() }

    fun allowedPorts(): Set<Int> = allowedPortsCsv
        .split(',', ';', ' ')
        .mapNotNull { it.trim().toIntOrNull() }
        .filter { it in 1..65535 }
        .toSet()
}

data class ScopeValidationResult(
    val allowed: Boolean,
    val normalizedTarget: String,
    val resolvedIps: List<String> = emptyList(),
    val matchedRule: String = "",
    val rejectionReason: String? = null
)

/**
 * Validateur contextuel de périmètre et prévention SSRF (Section 4.3 du framework).
 * - Refuse les identifiants intégrés dans l'URL (user:pass@host).
 * - Bloque loopback, link-local, multicast et adresses de métadonnées cloud par défaut.
 * - N'autorise les plages privées LAN ou domaines que s'ils correspondent au périmètre enregistré.
 * - Revalide les résolutions DNS contre les plages interdites.
 */
object ScopePolicyValidator {

    private val BLOCKED_METADATA_HOSTS = setOf(
        "169.254.169.254",
        "100.100.100.200",
        "metadata.google.internal",
        "metadata.goog",
        "169.254.170.2"
    )

    fun validateTarget(
        rawTarget: String,
        scope: AuditScopePolicy?,
        explicitAuthorizationConfirmed: Boolean,
        resolveDns: Boolean = true,
        nowMs: Long = System.currentTimeMillis()
    ): ScopeValidationResult {
        val trimmed = rawTarget.trim()
        if (!explicitAuthorizationConfirmed) {
            return ScopeValidationResult(
                allowed = false,
                normalizedTarget = trimmed,
                rejectionReason = "Confirmation explicite d'autorisation requise avant tout contrôle."
            )
        }
        if (trimmed.isBlank()) {
            return ScopeValidationResult(false, trimmed, rejectionReason = "Cible vide.")
        }
        if (scope != null && scope.validUntilMs > 0L && nowMs > scope.validUntilMs) {
            return ScopeValidationResult(
                allowed = false,
                normalizedTarget = trimmed,
                rejectionReason = "Le mandat d'audit du périmètre « ${scope.name} » est expiré."
            )
        }

        // Reject embedded credentials in URLs (e.g. http://user:pass@host)
        val hasScheme = trimmed.contains("://")
        val parsedUrl = if (hasScheme) runCatching { URL(trimmed) }.getOrNull() else null
        if (hasScheme) {
            if (parsedUrl == null) {
                return ScopeValidationResult(false, trimmed, rejectionReason = "URL malformée.")
            }
            if (!parsedUrl.userInfo.isNullOrBlank()) {
                return ScopeValidationResult(
                    allowed = false,
                    normalizedTarget = trimmed,
                    rejectionReason = "URL avec identifiants intégrés interdite (politique SSRF)."
                )
            }
            val proto = parsedUrl.protocol.lowercase(Locale.ROOT)
            if (proto != "http" && proto != "https") {
                return ScopeValidationResult(false, trimmed, rejectionReason = "Protocole non autorisé : $proto.")
            }
        }

        val hostPart = (parsedUrl?.host ?: trimmed.substringBefore("/").substringBefore("?"))
            .trim()
            .removePrefix("[")
            .removeSuffix("]")
        val cleanHost = if (hostPart.count { it == ':' } == 1) hostPart.substringBefore(":") else hostPart

        if (cleanHost.isBlank()) {
            return ScopeValidationResult(false, trimmed, rejectionReason = "Hôte cible vide.")
        }
        if (!NetsUtil.isSafeHostOrIp(cleanHost)) {
            return ScopeValidationResult(false, cleanHost, rejectionReason = "Format d'IP ou de nom d'hôte invalide.")
        }

        // Check port policy if explicit port is given
        val explicitPort = parsedUrl?.port?.takeIf { it > 0 }
            ?: if (!hasScheme && trimmed.substringBefore("/").count { it == ':' } == 1) {
                trimmed.substringBefore("/").substringAfter(":").toIntOrNull()
            } else null
        if (explicitPort != null && scope != null) {
            val allowedPorts = scope.allowedPorts()
            if (allowedPorts.isNotEmpty() && explicitPort !in allowedPorts) {
                return ScopeValidationResult(
                    allowed = false,
                    normalizedTarget = cleanHost,
                    rejectionReason = "Port $explicitPort hors politique du périmètre « ${scope.name} »."
                )
            }
        }

        val lowerHost = cleanHost.lowercase(Locale.ROOT)
        if (lowerHost in BLOCKED_METADATA_HOSTS || lowerHost == "localhost") {
            return ScopeValidationResult(
                allowed = false,
                normalizedTarget = cleanHost,
                rejectionReason = "Cible loopback ou métadonnées cloud bloquée ($cleanHost)."
            )
        }

        val isIpv4Literal = NetsUtil.ipv4ToInt(cleanHost) != null
        val isIpv6Literal = cleanHost.contains(':')

        if (isIpv4Literal && isForbiddenIpv4(cleanHost)) {
            return ScopeValidationResult(
                allowed = false,
                normalizedTarget = cleanHost,
                rejectionReason = "Adresse IPv4 loopback, link-local ou multicast interdite ($cleanHost)."
            )
        }
        if (isIpv6Literal && isForbiddenIpv6(cleanHost)) {
            return ScopeValidationResult(
                allowed = false,
                normalizedTarget = cleanHost,
                rejectionReason = "Adresse IPv6 loopback, link-local ou multicast interdite ($cleanHost)."
            )
        }

        // Validate against authorized CIDRs or domains
        val scopeMatch = checkScopeMembership(cleanHost, isIpv4Literal, scope)
        if (!scopeMatch.first) {
            return ScopeValidationResult(
                allowed = false,
                normalizedTarget = cleanHost,
                rejectionReason = scopeMatch.second
            )
        }

        // Optional DNS resolution re-check against SSRF sinkholes / loopback / metadata
        val resolvedList = mutableListOf<String>()
        if (resolveDns && !isIpv4Literal && !isIpv6Literal) {
            val addrs = runCatching { InetAddress.getAllByName(cleanHost).toList() }.getOrNull()
            if (addrs.isNullOrEmpty()) {
                return ScopeValidationResult(
                    allowed = false,
                    normalizedTarget = cleanHost,
                    rejectionReason = "Résolution DNS impossible pour $cleanHost."
                )
            }
            for (addr in addrs) {
                val ip = addr.hostAddress.orEmpty().substringBefore('%')
                resolvedList += ip
                val forbidden = when (addr) {
                    is Inet4Address -> isForbiddenIpv4(ip)
                    is Inet6Address -> isForbiddenIpv6(ip)
                    else -> true
                }
                if (forbidden) {
                    return ScopeValidationResult(
                        allowed = false,
                        normalizedTarget = cleanHost,
                        resolvedIps = resolvedList,
                        rejectionReason = "Rebinding / SSRF bloqué : $cleanHost résout vers $ip (loopback/link-local/multicast)."
                    )
                }
                if (addr is Inet4Address && isPrivateIpv4(ip)) {
                    val inScopeCidr = scope?.cidrs()?.any { NetsUtil.isIpInCidr(ip, it) } == true
                    val allowPrivate = scope?.allowLocalPrivateNetworks == true
                    if (!inScopeCidr && !allowPrivate) {
                        return ScopeValidationResult(
                            allowed = false,
                            normalizedTarget = cleanHost,
                            resolvedIps = resolvedList,
                            rejectionReason = "SSRF bloqué : $cleanHost résout vers l'IP privée $ip hors périmètre CIDR autorisé."
                        )
                    }
                }
            }
        } else if (isIpv4Literal || isIpv6Literal) {
            resolvedList += cleanHost
        }

        return ScopeValidationResult(
            allowed = true,
            normalizedTarget = cleanHost,
            resolvedIps = resolvedList,
            matchedRule = scopeMatch.second
        )
    }

    private fun checkScopeMembership(
        cleanHost: String,
        isIpv4: Boolean,
        scope: AuditScopePolicy?
    ): Pair<Boolean, String> {
        if (scope == null) {
            // Without an explicit saved scope, only private LAN IPs are permitted (never arbitrary Internet scan)
            return if (isIpv4 && isPrivateIpv4(cleanHost)) {
                true to "LAN privé local (aucun scan Internet arbitraire)"
            } else {
                false to "Définissez et sélectionnez un périmètre autorisé (CIDR ou domaine) pour auditer $cleanHost."
            }
        }

        if (isIpv4) {
            val matchedCidr = scope.cidrs().firstOrNull { NetsUtil.isIpInCidr(cleanHost, it) }
            if (matchedCidr != null) return true to "CIDR autorisé : $matchedCidr"
            if (isPrivateIpv4(cleanHost) && scope.allowLocalPrivateNetworks) {
                return true to "Sous-réseau privé autorisé par le profil « ${scope.name} »"
            }
            return false to "L'IP $cleanHost n'appartient à aucun CIDR du périmètre « ${scope.name} »."
        }

        val lower = cleanHost.lowercase(Locale.ROOT)
        val matchedDomain = scope.domains().firstOrNull { pattern ->
            if (pattern.startsWith("*.")) {
                val suffix = pattern.removePrefix("*.")
                lower == suffix || lower.endsWith(".$suffix")
            } else {
                lower == pattern
            }
        }
        return if (matchedDomain != null) {
            true to "Domaine autorisé : $matchedDomain"
        } else {
            false to "Le domaine $cleanHost n'est pas listé dans le périmètre « ${scope.name} »."
        }
    }

    fun isPrivateIpv4(ip: String): Boolean {
        val v = NetsUtil.ipv4ToInt(ip) ?: return false
        val b0 = (v ushr 24) and 0xFF
        val b1 = (v ushr 16) and 0xFF
        return b0 == 10 ||
            (b0 == 172 && b1 in 16..31) ||
            (b0 == 192 && b1 == 168) ||
            (b0 == 100 && b1 in 64..127) // CGNAT RFC 6598
    }

    fun isForbiddenIpv4(ip: String): Boolean {
        val v = NetsUtil.ipv4ToInt(ip) ?: return true
        val b0 = (v ushr 24) and 0xFF
        val b1 = (v ushr 16) and 0xFF
        if (b0 == 0 || b0 == 127) return true // 0.0.0.0/8, 127.0.0.0/8 loopback
        if (b0 == 169 && b1 == 254) return true // 169.254.0.0/16 link-local & AWS/GCP metadata
        if (b0 >= 224) return true // 224.0.0.0/4 multicast & reserved
        return false
    }

    fun isForbiddenIpv6(ip: String): Boolean {
        val lower = ip.lowercase(Locale.ROOT).substringBefore('%')
        return lower == "::1" ||
            lower == "::" ||
            lower.startsWith("fe80:") || // link-local
            lower.startsWith("ff") || // multicast
            lower.startsWith("fd00:ec2:") // AWS IMDSv6
    }
}
