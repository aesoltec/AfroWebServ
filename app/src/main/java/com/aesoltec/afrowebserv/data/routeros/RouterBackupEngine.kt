package com.aesoltec.afrowebserv.data.routeros

import android.content.Context
import com.aesoltec.afrowebserv.data.security.KeystorePrefsCrypto
import com.aesoltec.afrowebserv.data.util.CsvUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class BackupSnapshotMeta(
    val id: String,
    val routerKey: String,
    val routerName: String,
    val timestampLabel: String,
    val sizeBytes: Long,
    val file: File
)

enum class DiffLineKind { SAME, ADDED, REMOVED }

data class DiffLine(
    val kind: DiffLineKind,
    val text: String
)

data class TrafficPoint(
    val timestamp: String,
    val rxBps: Long,
    val txBps: Long,
    val rxPps: Long = 0L,
    val txPps: Long = 0L
)

data class ComprehensiveReport(
    val routerName: String,
    val host: String,
    val generatedAt: String,
    val json: String,
    val csv: String,
    val sectionCounts: Map<String, Int>,
    val totalEntries: Int,
    val reachable: Boolean,
    val errorMessage: String? = null
)

object RouterBackupEngine {

    private val sensitiveKeys = setOf(
        "password", "secret", "shared-secret", "preshared-key", "pre-shared-key",
        "private-key", "wpa2-pre-shared-key", "wpa-pre-shared-key", "passphrase",
        "ipsec-secret", "radius-secret", "authentication-password", "encryption-password",
        "snmp-community", "community", "api-key", "token", "auth-key"
    )

    private val sensitiveSuffixes = listOf(
        "password", "secret", "passphrase", "community", "token", "api-key", "auth-key", "private-key", "shared-key"
    )

    private val reportSections = listOf(
        "identity" to "/system/identity/print",
        "clock" to "/system/clock/print",
        "ip_services" to "/ip/service/print",
        "interfaces" to "/interface/print",
        "ip_addresses" to "/ip/address/print",
        "dns" to "/ip/dns/print",
        "dns_static" to "/ip/dns/static/print",
        "ip_pools" to "/ip/pool/print",
        "dhcp_servers" to "/ip/dhcp-server/print",
        "dhcp_networks" to "/ip/dhcp-server/network/print",
        "dhcp_leases" to "/ip/dhcp-server/lease/print",
        "hotspot_servers" to "/ip/hotspot/print",
        "hotspot_profiles" to "/ip/hotspot/profile/print",
        "hotspot_user_profiles" to "/ip/hotspot/user/profile/print",
        "hotspot_active" to "/ip/hotspot/active/print",
        "hotspot_users" to "/ip/hotspot/user/print",
        "firewall_filter" to "/ip/firewall/filter/print",
        "firewall_nat" to "/ip/firewall/nat/print",
        "firewall_mangle" to "/ip/firewall/mangle/print",
        "routes" to "/ip/route/print",
        "ppp_secrets" to "/ppp/secret/print",
        "ppp_active" to "/ppp/active/print",
        "system_users" to "/user/print"
    )

    const val DEFAULT_MAX_SNAPSHOTS_PER_ROUTER = 10

    private fun backupRoot(context: Context): File {
        return File(context.filesDir, "router_backups").apply { mkdirs() }
    }

    private fun pruneOldSnapshots(dir: File, maxKeep: Int = DEFAULT_MAX_SNAPSHOTS_PER_ROUTER) {
        val files = dir.listFiles { f -> f.isFile && f.name.endsWith(".rsc") }
            ?.sortedByDescending { it.lastModified() }
            ?: return
        files.drop(maxKeep.coerceAtLeast(1)).forEach { runCatching { it.delete() } }
    }

    private fun safeKey(raw: String): String {
        return raw.replace(Regex("[^a-zA-Z0-9._-]"), "_").ifBlank { "router" }
    }

    internal fun sanitizeValue(key: String, value: String): String {
        val k = key.lowercase(Locale.ROOT)
        val isSensitive = k in sensitiveKeys || sensitiveSuffixes.any { k.endsWith(it) }
        return if (isSensitive && value.isNotEmpty()) {
            "***MASKED***"
        } else {
            value
        }
    }

    private fun csvEscape(value: String): String = CsvUtils.escape(value)

    fun listSnapshots(context: Context, routerKey: String? = null): List<BackupSnapshotMeta> {
        val root = backupRoot(context)
        val dirs = if (routerKey.isNullOrBlank()) {
            root.listFiles()?.filter { it.isDirectory } ?: emptyList()
        } else {
            val d = File(root, safeKey(routerKey))
            if (d.isDirectory) listOf(d) else emptyList()
        }
        val fmt = SimpleDateFormat("dd/MM/yyyy HH:mm:ss", Locale.FRANCE)
        return dirs.flatMap { dir ->
            dir.listFiles { f -> f.isFile && f.name.endsWith(".rsc") }?.map { f ->
                BackupSnapshotMeta(
                    id = "${dir.name}/${f.name}",
                    routerKey = dir.name,
                    routerName = dir.name.replace("_", " "),
                    timestampLabel = fmt.format(Date(f.lastModified())),
                    sizeBytes = f.length(),
                    file = f
                )
            } ?: emptyList()
        }.sortedByDescending { it.file.lastModified() }
    }

    suspend fun captureLiveSnapshot(
        context: Context,
        routerKey: String,
        host: String,
        port: Int,
        user: String,
        pass: String,
        alsoSaveOnRouter: Boolean = true,
        useTls: Boolean = (port == 8729),
        backupEncryptionPassword: String? = null
    ): Pair<Boolean, String> = withContext(Dispatchers.IO) {
        val client = RouterOsApiClient(host.trim(), port, useTls = useTls)
        if (!client.connectAndLogin(user.trim(), pass)) {
            client.close()
            return@withContext false to "Impossible de se connecter à l'API $host:$port"
        }
        try {
            val res = client.getSystemResource()
            val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.ROOT).format(Date())

            var encryptedBackup = false
            if (alsoSaveOnRouter) {
                val saveWords = mutableListOf("/system/backup/save", "=name=afro-$stamp")
                val encPwd = backupEncryptionPassword?.takeIf { it.isNotBlank() } ?: pass.takeIf { it.isNotBlank() }
                if (encPwd != null) {
                    saveWords.add("=encryption=aes-sha256")
                    saveWords.add("=password=$encPwd")
                    encryptedBackup = true
                }
                client.executeRawSentence(saveWords)
            }

            val sb = StringBuilder()
            sb.append("# AfroWebServ Snapshot — ${res.identity} ($host)\n")
            sb.append("# Date: $stamp | Board: ${res.boardName} | ROS: ${res.version}\n\n")

            val sections = listOf(
                "Identité" to "/system/identity/print",
                "Horloge" to "/system/clock/print",
                "Services IP" to "/ip/service/print",
                "Interfaces" to "/interface/print",
                "Adresses IP" to "/ip/address/print",
                "DNS" to "/ip/dns/print",
                "DNS Statique" to "/ip/dns/static/print",
                "Pools IP" to "/ip/pool/print",
                "Serveurs DHCP" to "/ip/dhcp-server/print",
                "Réseaux DHCP" to "/ip/dhcp-server/network/print",
                "Serveurs Hotspot" to "/ip/hotspot/print",
                "Profils Hotspot" to "/ip/hotspot/profile/print",
                "Profils Utilisateurs Hotspot" to "/ip/hotspot/user/profile/print",
                "Pare-feu Filter" to "/ip/firewall/filter/print",
                "Pare-feu NAT" to "/ip/firewall/nat/print",
                "Pare-feu Mangle" to "/ip/firewall/mangle/print",
                "Routes" to "/ip/route/print",
                "Utilisateurs" to "/user/print"
            )

            for ((title, cmd) in sections) {
                val rows = client.queryMaps(cmd)
                sb.append("# --- $title (${rows.size}) ---\n")
                rows.forEach { m ->
                    val line = m.entries
                        .filter { it.key != ".id" && !it.key.startsWith("bytes") && !it.key.startsWith("packets") && !it.key.startsWith("rx-") && !it.key.startsWith("tx-") }
                        .sortedBy { it.key }
                        .joinToString(" ") { "${it.key}=${sanitizeValue(it.key, it.value)}" }
                    sb.append(line).append("\n")
                }
                sb.append("\n")
            }

            val dir = File(backupRoot(context), safeKey(routerKey)).apply { mkdirs() }
            val file = File(dir, "snapshot_$stamp.rsc")
            val encryptedPayload = runCatching {
                KeystorePrefsCrypto.encrypt(sb.toString())
            }.getOrElse { err ->
                return@withContext false to "Échec du chiffrement local (Keystore) : ${err.message}"
            }
            file.writeText(encryptedPayload, Charsets.UTF_8)
            pruneOldSnapshots(dir, DEFAULT_MAX_SNAPSHOTS_PER_ROUTER)

            val encNote = if (alsoSaveOnRouter) {
                if (encryptedBackup) " + backup .backup chiffré (aes-sha256) créé sur le routeur."
                else " + backup .backup créé sur le routeur."
            } else ""
            true to "Sauvegarde locale chiffrée enregistrée (${file.name}, ${file.length()} o)$encNote"
        } catch (e: Exception) {
            false to "Erreur backup : ${e.message}"
        } finally {
            client.close()
        }
    }

    /**
     * Generates a comprehensive live network backup & configuration report in both JSON and CSV.
     * Sensitive fields (passwords, secrets, pre-shared keys) are masked.
     */
    suspend fun generateComprehensiveReport(
        host: String,
        port: Int,
        user: String,
        pass: String,
        fallbackName: String = "MikroTik",
        useTls: Boolean = (port == 8729)
    ): ComprehensiveReport = withContext(Dispatchers.IO) {
        val nowIso = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss", Locale.ROOT).format(Date())
        val client = RouterOsApiClient(host.trim(), port, useTls = useTls)
        if (!client.connectAndLogin(user.trim(), pass)) {
            client.close()
            return@withContext ComprehensiveReport(
                routerName = fallbackName,
                host = host,
                generatedAt = nowIso,
                json = "",
                csv = "",
                sectionCounts = emptyMap(),
                totalEntries = 0,
                reachable = false,
                errorMessage = "Impossible de se connecter à l'API $host:$port"
            )
        }
        try {
            val res = client.getSystemResource()
            val routerName = res.identity.ifBlank { fallbackName }

            val rootJson = JSONObject()
            rootJson.put("format", "AfroWebServ Network Backup & Configuration Report")
            rootJson.put("schema_version", "1.0")
            rootJson.put("generated_at", nowIso)
            rootJson.put("host", host)
            rootJson.put("port", port)

            val sysJson = JSONObject().apply {
                put("identity", routerName)
                put("board_name", res.boardName)
                put("platform", res.platform)
                put("architecture", res.architectureName)
                put("routeros_version", res.version)
                put("uptime", res.uptime)
                put("cpu_load_percent", res.cpuLoad)
                put("cpu_count", res.cpuCount)
                put("cpu_frequency_mhz", res.cpuFrequencyMhz)
                put("memory_used_bytes", res.memoryUsedBytes)
                put("memory_free_bytes", res.freeMemoryBytes)
                put("memory_total_bytes", res.totalMemoryBytes)
                put("memory_used_percent", res.memoryUsedPercent)
            }
            rootJson.put("system_resource", sysJson)

            val sectionsJson = JSONObject()
            val countsJson = JSONObject()
            val sectionCounts = linkedMapOf<String, Int>()
            val csv = StringBuilder()
            csv.append("section,entry_index,key,value\n")

            // System resource metadata rows in CSV
            val sysMeta = listOf(
                "identity" to routerName,
                "host" to host,
                "generated_at" to nowIso,
                "board_name" to res.boardName,
                "architecture" to res.architectureName,
                "routeros_version" to res.version,
                "uptime" to res.uptime,
                "cpu_load_percent" to res.cpuLoad.toString(),
                "memory_used_percent" to res.memoryUsedPercent.toString(),
                "memory_total_bytes" to res.totalMemoryBytes.toString(),
                "memory_free_bytes" to res.freeMemoryBytes.toString()
            )
            sysMeta.forEach { (k, v) ->
                csv.append(csvEscape("system_resource"))
                    .append(",0,")
                    .append(csvEscape(k))
                    .append(",")
                    .append(csvEscape(v))
                    .append("\n")
            }

            var totalEntries = 0
            for ((sectionKey, cmd) in reportSections) {
                val rows = runCatching { client.queryMaps(cmd) }.getOrDefault(emptyList())
                sectionCounts[sectionKey] = rows.size
                countsJson.put(sectionKey, rows.size)
                totalEntries += rows.size

                val arr = JSONArray()
                rows.forEachIndexed { idx, row ->
                    val obj = JSONObject()
                    row.entries
                        .filter { it.key != ".id" }
                        .sortedBy { it.key }
                        .forEach { (k, v) ->
                            val clean = sanitizeValue(k, v)
                            obj.put(k, clean)
                            csv.append(csvEscape(sectionKey))
                                .append(",")
                                .append(idx + 1)
                                .append(",")
                                .append(csvEscape(k))
                                .append(",")
                                .append(csvEscape(clean))
                                .append("\n")
                        }
                    arr.put(obj)
                }
                sectionsJson.put(sectionKey, arr)
            }

            rootJson.put("section_counts", countsJson)
            rootJson.put("total_entries", totalEntries)
            rootJson.put("sections", sectionsJson)

            ComprehensiveReport(
                routerName = routerName,
                host = host,
                generatedAt = nowIso,
                json = rootJson.toString(2),
                csv = csv.toString(),
                sectionCounts = sectionCounts,
                totalEntries = totalEntries,
                reachable = true
            )
        } catch (e: Exception) {
            ComprehensiveReport(
                routerName = fallbackName,
                host = host,
                generatedAt = nowIso,
                json = "",
                csv = "",
                sectionCounts = emptyMap(),
                totalEntries = 0,
                reachable = false,
                errorMessage = "Erreur génération rapport : ${e.message}"
            )
        } finally {
            client.close()
        }
    }

    /**
     * Converts a saved offline `.rsc` snapshot into a structured JSON report.
     */
    fun exportSnapshotAsJson(meta: BackupSnapshotMeta): String {
        val text = readSnapshot(meta)
        val root = JSONObject()
        root.put("format", "AfroWebServ Offline Snapshot Report")
        root.put("snapshot_file", meta.file.name)
        root.put("router_name", meta.routerName)
        root.put("captured_at", meta.timestampLabel)
        root.put("size_bytes", meta.sizeBytes)

        val sections = JSONObject()
        var currentSection = "header"
        var currentArr = JSONArray()
        val kvRegex = Regex("""([a-zA-Z0-9._-]+)=([^\s]+)""")

        for (rawLine in text.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("# --- ")) {
                if (currentArr.length() > 0) sections.put(currentSection, currentArr)
                currentSection = line.removePrefix("# --- ")
                    .substringBefore(" (")
                    .substringBefore(" ---")
                    .trim()
                    .lowercase(Locale.ROOT)
                    .replace(Regex("[^a-z0-9]+"), "_")
                    .trim('_')
                    .ifBlank { "section" }
                currentArr = JSONArray()
            } else if (line.startsWith("#")) {
                continue
            } else {
                val obj = JSONObject()
                val matches = kvRegex.findAll(line).toList()
                if (matches.isEmpty()) {
                    obj.put("raw", line)
                } else {
                    matches.forEach { m ->
                        val k = m.groupValues[1]
                        val v = sanitizeValue(k, m.groupValues[2])
                        obj.put(k, v)
                    }
                }
                currentArr.put(obj)
            }
        }
        if (currentArr.length() > 0) sections.put(currentSection, currentArr)
        root.put("sections", sections)
        return root.toString(2)
    }

    /**
     * Converts a saved offline `.rsc` snapshot into an RFC-4180 escaped CSV report.
     */
    fun exportSnapshotAsCsv(meta: BackupSnapshotMeta): String {
        val text = readSnapshot(meta)
        val csv = StringBuilder()
        csv.append("snapshot_file,router_name,section,entry_index,key,value\n")
        var currentSection = "header"
        var entryIndex = 0
        val kvRegex = Regex("""([a-zA-Z0-9._-]+)=([^\s]+)""")

        for (rawLine in text.lines()) {
            val line = rawLine.trim()
            if (line.isEmpty()) continue
            if (line.startsWith("# --- ")) {
                currentSection = line.removePrefix("# --- ")
                    .substringBefore(" (")
                    .substringBefore(" ---")
                    .trim()
                entryIndex = 0
            } else if (line.startsWith("#")) {
                continue
            } else {
                entryIndex++
                val matches = kvRegex.findAll(line).toList()
                if (matches.isEmpty()) {
                    csv.append(csvEscape(meta.file.name)).append(",")
                        .append(csvEscape(meta.routerName)).append(",")
                        .append(csvEscape(currentSection)).append(",")
                        .append(entryIndex).append(",")
                        .append("raw").append(",")
                        .append(csvEscape(line)).append("\n")
                } else {
                    matches.forEach { m ->
                        val k = m.groupValues[1]
                        val v = sanitizeValue(k, m.groupValues[2])
                        csv.append(csvEscape(meta.file.name)).append(",")
                            .append(csvEscape(meta.routerName)).append(",")
                            .append(csvEscape(currentSection)).append(",")
                            .append(entryIndex).append(",")
                            .append(csvEscape(k)).append(",")
                            .append(csvEscape(v)).append("\n")
                    }
                }
            }
        }
        return csv.toString()
    }

    /**
     * Exports real-time interface bandwidth history points to CSV.
     */
    fun exportTrafficSeriesCsv(
        routerName: String,
        routerIp: String,
        interfaceName: String,
        points: List<TrafficPoint>
    ): String {
        val csv = StringBuilder()
        csv.append("router_name,router_ip,interface,timestamp,rx_bps,tx_bps,rx_mbps,tx_mbps,rx_pps,tx_pps\n")
        points.forEach { pt ->
            val rxMbps = String.format(Locale.ROOT, "%.3f", pt.rxBps / 1_000_000.0)
            val txMbps = String.format(Locale.ROOT, "%.3f", pt.txBps / 1_000_000.0)
            csv.append(csvEscape(routerName)).append(",")
                .append(csvEscape(routerIp)).append(",")
                .append(csvEscape(interfaceName)).append(",")
                .append(csvEscape(pt.timestamp)).append(",")
                .append(pt.rxBps).append(",")
                .append(pt.txBps).append(",")
                .append(rxMbps).append(",")
                .append(txMbps).append(",")
                .append(pt.rxPps).append(",")
                .append(pt.txPps).append("\n")
        }
        return csv.toString()
    }

    /**
     * Exports real-time interface bandwidth history points to JSON.
     */
    fun exportTrafficSeriesJson(
        routerName: String,
        routerIp: String,
        interfaceName: String,
        points: List<TrafficPoint>
    ): String {
        val root = JSONObject()
        root.put("format", "AfroWebServ Interface Traffic Telemetry")
        root.put("router_name", routerName)
        root.put("router_ip", routerIp)
        root.put("interface", interfaceName)
        root.put("sample_count", points.size)
        val arr = JSONArray()
        points.forEach { pt ->
            arr.put(JSONObject().apply {
                put("timestamp", pt.timestamp)
                put("rx_bps", pt.rxBps)
                put("tx_bps", pt.txBps)
                put("rx_pps", pt.rxPps)
                put("tx_pps", pt.txPps)
            })
        }
        root.put("samples", arr)
        return root.toString(2)
    }

    fun deleteSnapshot(meta: BackupSnapshotMeta) {
        if (meta.file.exists()) meta.file.delete()
    }

    fun readSnapshot(meta: BackupSnapshotMeta): String = readSnapshotFile(meta.file)

    /**
     * Reads a local `.rsc` snapshot file, transparently decrypting `ENC1:` Keystore-encrypted
     * payloads while preserving backward compatibility with legacy plaintext `.rsc` files.
     */
    fun readSnapshotFile(file: File): String {
        val raw = runCatching { file.readText(Charsets.UTF_8) }.getOrDefault("")
        if (raw.isEmpty()) return ""
        return if (KeystorePrefsCrypto.isEncryptedValue(raw)) {
            KeystorePrefsCrypto.decrypt(raw).orEmpty()
        } else {
            raw
        }
    }

    /**
     * Calcul de diff lisible entre deux snapshots `.rsc` (ajouté / supprimé / inchangé).
     */
    fun computeDiff(olderText: String, newerText: String): List<DiffLine> {
        val oldLines = olderText.lines().filter { it.isNotBlank() && !it.startsWith("# Date:") }
        val newLines = newerText.lines().filter { it.isNotBlank() && !it.startsWith("# Date:") }
        val oldSet = oldLines.toSet()
        val newSet = newLines.toSet()

        val result = mutableListOf<DiffLine>()
        oldLines.filter { it !in newSet }.forEach {
            result.add(DiffLine(DiffLineKind.REMOVED, "- $it"))
        }
        newLines.forEach { line ->
            if (line !in oldSet) {
                result.add(DiffLine(DiffLineKind.ADDED, "+ $line"))
            }
        }
        if (result.isEmpty()) {
            result.add(DiffLine(DiffLineKind.SAME, "Aucune différence détectée entre les deux sauvegardes."))
        }
        return result
    }
}
