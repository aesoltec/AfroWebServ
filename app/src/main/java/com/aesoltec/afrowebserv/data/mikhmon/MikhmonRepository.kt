package com.aesoltec.afrowebserv.data.mikhmon

import android.content.Context
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.util.regex.Pattern
import java.util.zip.ZipInputStream

data class MikhmonSite(
    val id: String,
    val name: String,
    val ip: String = "192.168.88.1",
    val port: Int = 8728,
    val user: String = "admin",
    val pass: String = "1234",
    val hotspotName: String = "AES WIFI ZONE",
    val dnsName: String = "wifi.zone",
    val currency: String = "FCFA",
    val isDefaultPassword: Boolean = pass == "1234" || pass.isEmpty()
)

class MikhmonRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("mikhmon_sites_prefs", Context.MODE_PRIVATE)

    companion object {
        val DEFAULT_SITES = listOf(
            MikhmonSite(
                id = "MIKHMON-AIO",
                name = "MIKHMON-AIO",
                ip = "192.168.88.1",
                pass = "1234",
                isDefaultPassword = true
            ),
            MikhmonSite(
                id = "mikhmon-v3",
                name = "mikhmon-v3",
                ip = "192.168.88.1",
                pass = "1234",
                isDefaultPassword = true
            ),
            MikhmonSite(
                id = "mikhmon-v7112",
                name = "mikhmon-v7112",
                ip = "192.168.88.1",
                pass = "1234",
                isDefaultPassword = true
            ),
            MikhmonSite(
                id = "mikhmon_v7135",
                name = "Mikhmon v7135",
                ip = "192.168.88.1",
                pass = "1234",
                isDefaultPassword = true
            )
        )
    }

    fun getSelectedSiteId(): String? = prefs.getString("selected_site_id", null)

    fun setSelectedSiteId(id: String) {
        prefs.edit().putString("selected_site_id", id).apply()
    }

    fun getSites(): List<MikhmonSite> {
        val json = prefs.getString("sites_json", null) ?: return DEFAULT_SITES
        return try {
            val array = JSONArray(json)
            val list = mutableListOf<MikhmonSite>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val pass = obj.optString("pass", "1234")
                list.add(
                    MikhmonSite(
                        id = obj.getString("id"),
                        name = obj.getString("name"),
                        ip = obj.optString("ip", "192.168.88.1"),
                        port = obj.optInt("port", 8728),
                        user = obj.optString("user", "admin"),
                        pass = pass,
                        hotspotName = obj.optString("hotspotName", "AES WIFI ZONE"),
                        dnsName = obj.optString("dnsName", "wifi.zone"),
                        currency = obj.optString("currency", "FCFA"),
                        isDefaultPassword = pass == "1234" || pass.isEmpty()
                    )
                )
            }
            if (list.isEmpty()) DEFAULT_SITES else list
        } catch (_: Exception) {
            DEFAULT_SITES
        }
    }

    fun saveSites(sites: List<MikhmonSite>) {
        val array = JSONArray()
        for (s in sites) {
            val obj = JSONObject()
            obj.put("id", s.id)
            obj.put("name", s.name)
            obj.put("ip", s.ip)
            obj.put("port", s.port)
            obj.put("user", s.user)
            obj.put("pass", s.pass)
            obj.put("hotspotName", s.hotspotName)
            obj.put("dnsName", s.dnsName)
            obj.put("currency", s.currency)
            array.put(obj)
        }
        prefs.edit().putString("sites_json", array.toString()).apply()
    }

    fun addOrUpdateSite(site: MikhmonSite) {
        val fixed = site.copy(isDefaultPassword = site.pass == "1234" || site.pass.isEmpty())
        val current = getSites().toMutableList()
        val index = current.indexOfFirst { it.id == fixed.id }
        if (index >= 0) {
            current[index] = fixed
        } else {
            current.add(fixed)
        }
        saveSites(current)
    }

    fun removeSite(id: String) {
        val current = getSites().filter { it.id != id }
        saveSites(current)
    }

    fun renameSite(id: String, newName: String) {
        val current = getSites().map {
            if (it.id == id) it.copy(name = newName) else it
        }
        saveSites(current)
    }

    fun exportToJson(): String {
        val sites = getSites()
        return JSONArray().apply {
            for (s in sites) {
                put(JSONObject().apply {
                    put("id", s.id)
                    put("name", s.name)
                    put("ip", s.ip)
                    put("port", s.port)
                    put("user", s.user)
                    put("pass", s.pass)
                    put("hotspotName", s.hotspotName)
                    put("dnsName", s.dnsName)
                    put("currency", s.currency)
                })
            }
        }.toString()
    }

    fun importFromJson(jsonString: String): Int {
        val array = JSONArray(jsonString)
        val list = mutableListOf<MikhmonSite>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val pass = obj.optString("pass", "1234")
            list.add(
                MikhmonSite(
                    id = obj.optString("id", "site_${System.currentTimeMillis()}_$i"),
                    name = obj.optString("name", "Mikhmon Importé"),
                    ip = obj.optString("ip", "192.168.88.1"),
                    port = obj.optInt("port", 8728),
                    user = obj.optString("user", "admin"),
                    pass = pass,
                    hotspotName = obj.optString("hotspotName", "AES WIFI ZONE"),
                    dnsName = obj.optString("dnsName", "wifi.zone"),
                    currency = obj.optString("currency", "FCFA"),
                    isDefaultPassword = pass == "1234" || pass.isEmpty()
                )
            )
        }
        saveSites(list)
        return list.size
    }

    /**
     * Parses Mikhmon ZIP backups or Mikhmon folder archives containing include/config.php,
     * extracts configured routers into AfroWebServ, and deploys web files into filesDir/htdocs.
     */
    fun importFromMikhmonZip(inputStream: InputStream): Int {
        val imported = mutableListOf<MikhmonSite>()
        var foundFolders = 0
        val htdocsRoot = java.io.File(appContext.filesDir, "htdocs").apply { mkdirs() }
        val htdocsCanonical = htdocsRoot.canonicalPath

        ZipInputStream(inputStream).use { zip ->
            var entry = zip.nextEntry
            while (entry != null) {
                val entryName = entry.name.replace("\\", "/")
                if (!entry.isDirectory) {
                    if (entryName.endsWith("include/config.php")) {
                        foundFolders++
                        val folderName = entryName.substringBefore("/include/config.php")
                            .substringAfterLast("/")
                            .ifEmpty { "Mikhmon-Import" }
                        val content = zip.bufferedReader(Charsets.UTF_8).readText()
                        val parsed = parseMikhmonConfigPhp(content, folderName)
                        imported.addAll(parsed)
                    } else {
                        val dest = java.io.File(htdocsRoot, entryName)
                        if (dest.canonicalPath.startsWith(htdocsCanonical + java.io.File.separator)) {
                            dest.parentFile?.mkdirs()
                            dest.outputStream().use { out -> zip.copyTo(out) }
                        }
                    }
                }
                entry = zip.nextEntry
            }
        }

        if (imported.isNotEmpty()) {
            val current = getSites().toMutableList()
            for (item in imported) {
                val idx = current.indexOfFirst { it.name.equals(item.name, ignoreCase = true) && it.ip == item.ip }
                if (idx >= 0) current[idx] = item else current.add(item)
            }
            saveSites(current)
            return imported.size
        }
        return foundFolders
    }

    private fun parseMikhmonConfigPhp(phpText: String, fallbackFolder: String): List<MikhmonSite> {
        val results = mutableListOf<MikhmonSite>()
        val rowPattern = Pattern.compile("\\\$data\\['([^']+)'\\]\\s*=\\s*array\\s*\\(([^;]+)\\);")
        val matcher = rowPattern.matcher(phpText)
        while (matcher.find()) {
            val key = matcher.group(1) ?: continue
            if (key == "mikhmon") continue
            val body = matcher.group(2) ?: continue

            var ip = "192.168.88.1"
            var port = 8728
            var user = "admin"
            var pass = ""
            var hotspot = "AES WIFI ZONE"
            var dns = "wifi.zone"
            var currency = "FCFA"

            val itemPattern = Pattern.compile("'([^']*)'")
            val im = itemPattern.matcher(body)
            while (im.find()) {
                val token = im.group(1) ?: continue
                when {
                    token.startsWith("$key!") -> {
                        val rawHost = token.removePrefix("$key!")
                        if (rawHost.contains(":")) {
                            ip = rawHost.substringBefore(":")
                            port = rawHost.substringAfter(":").toIntOrNull() ?: 8728
                        } else {
                            ip = rawHost
                        }
                    }
                    token.startsWith("$key@|@") -> user = token.removePrefix("$key@|@")
                    token.startsWith("$key#|#") -> pass = token.removePrefix("$key#|#")
                    token.startsWith("$key%") -> hotspot = token.removePrefix("$key%")
                    token.startsWith("$key^") -> dns = token.removePrefix("$key^")
                    token.startsWith("$key&") -> currency = token.removePrefix("$key&")
                }
            }

            results.add(
                MikhmonSite(
                    id = "zip_${key}_${System.currentTimeMillis()}",
                    name = if (key.isNotEmpty()) key else fallbackFolder,
                    ip = ip,
                    port = port,
                    user = user,
                    pass = pass,
                    hotspotName = hotspot,
                    dnsName = dns,
                    currency = currency,
                    isDefaultPassword = pass == "1234" || pass.isEmpty()
                )
            )
        }
        return results
    }
}
