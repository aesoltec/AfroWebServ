package com.aesoltec.afrowebserv.data.security.assessment

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.net.HttpURLConnection
import java.net.InetAddress
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

data class PassiveAssetRecord(
    val hostname: String,
    val resolvedIps: List<String>,
    val source: String
)

data class PassiveDnsReconReport(
    val domain: String,
    val assets: List<PassiveAssetRecord>,
    val rawCertEntries: Int,
    val error: String? = null
)

/**
 * Inventaire passif d'actifs DNS & sous-domaines (équivalent passif d'Amass — `DEF-10`).
 * Utilise uniquement les journaux publics Certificate Transparency (crt.sh) et la résolution
 * DNS standard pour un domaine explicitement autorisé dans `ScopePolicyValidator`.
 * Zéro brute-force de sous-domaines, zéro transfert de zone actif.
 */
object PassiveDnsReconEngine {

    private const val MAX_ASSETS = 60
    private val DOMAIN_REGEX = Regex("^(?:[a-z0-9](?:[a-z0-9-]{0,61}[a-z0-9])?\\.)+[a-z]{2,}$")

    suspend fun discoverPassiveAssets(
        rawDomain: String,
        scope: AuditScopePolicy?,
        explicitAuthorizationConfirmed: Boolean,
        resolveHosts: Boolean = true
    ): PassiveDnsReconReport = withContext(Dispatchers.IO) {
        val domain = rawDomain.trim()
            .removePrefix("https://")
            .removePrefix("http://")
            .substringBefore("/")
            .substringBefore(":")
            .removePrefix("*.")
            .lowercase(Locale.ROOT)

        if (!DOMAIN_REGEX.matches(domain)) {
            return@withContext PassiveDnsReconReport(domain, emptyList(), 0, "Nom de domaine invalide (ex: example.org).")
        }

        val validation = ScopePolicyValidator.validateTarget(
            rawTarget = domain,
            scope = scope,
            explicitAuthorizationConfirmed = explicitAuthorizationConfirmed,
            resolveDns = false
        )
        if (!validation.allowed) {
            return@withContext PassiveDnsReconReport(
                domain = domain,
                assets = emptyList(),
                rawCertEntries = 0,
                error = validation.rejectionReason ?: "Domaine hors périmètre autorisé."
            )
        }

        var conn: HttpURLConnection? = null
        try {
            val encoded = URLEncoder.encode("%.$domain", "UTF-8")
            val url = URL("https://crt.sh/?q=$encoded&output=json")
            conn = (url.openConnection() as HttpURLConnection).apply {
                requestMethod = "GET"
                connectTimeout = 7000
                readTimeout = 9000
                setRequestProperty("Accept", "application/json")
                setRequestProperty("User-Agent", "AfroWebServ-PassiveAssetAudit/1.0")
            }
            val code = conn.responseCode
            if (code !in 200..299) {
                return@withContext PassiveDnsReconReport(
                    domain = domain,
                    assets = emptyList(),
                    rawCertEntries = 0,
                    error = "crt.sh a répondu HTTP $code (service temporairement indisponible)."
                )
            }
            val body = conn.inputStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
            val (parsedNames, rawCount) = parseCrtShJson(body, domain)
            val assets = parsedNames.take(MAX_ASSETS).map { host ->
                val ips = if (resolveHosts) {
                    runCatching {
                        InetAddress.getAllByName(host).mapNotNull { it.hostAddress }.distinct()
                    }.getOrDefault(emptyList())
                } else emptyList()
                PassiveAssetRecord(hostname = host, resolvedIps = ips, source = "Certificate Transparency (crt.sh)")
            }
            PassiveDnsReconReport(domain = domain, assets = assets, rawCertEntries = rawCount)
        } catch (e: Exception) {
            PassiveDnsReconReport(
                domain = domain,
                assets = emptyList(),
                rawCertEntries = 0,
                error = "Échec inventaire passif : ${e.message ?: "erreur réseau"}"
            )
        } finally {
            conn?.disconnect()
        }
    }

    internal fun parseCrtShJson(jsonText: String, rootDomain: String): Pair<List<String>, Int> {
        if (jsonText.isBlank()) return emptyList<String>() to 0
        val cleanRoot = rootDomain.trim().lowercase(Locale.ROOT)
        return runCatching {
            val arr = Json.parseToJsonElement(jsonText).jsonArray
            val seen = linkedSetOf<String>()
            arr.forEach { element ->
                val nameValue = element.jsonObject["name_value"]?.jsonPrimitive?.content.orEmpty()
                nameValue.lineSequence().forEach { line ->
                    val candidate = line.trim().removePrefix("*.").lowercase(Locale.ROOT)
                    if (candidate == cleanRoot || candidate.endsWith(".$cleanRoot")) {
                        if (DOMAIN_REGEX.matches(candidate)) {
                            seen += candidate
                        }
                    }
                }
            }
            seen.sorted() to arr.size
        }.getOrDefault(emptyList<String>() to 0)
    }
}
