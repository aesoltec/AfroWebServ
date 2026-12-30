package com.aesoltec.afrowebserv.data.mikhmon

import android.content.Context
import com.aesoltec.afrowebserv.data.routeros.RouterTlsConfig
import com.aesoltec.afrowebserv.data.security.KeystorePrefsCrypto
import com.aesoltec.afrowebserv.data.storage.SecureLocalStorageRepository
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStream
import java.util.regex.Pattern

data class MikhmonSite(
    val id: String,
    val name: String,
    val ip: String = "",
    val port: Int = 8728,
    val user: String = "admin",
    val pass: String = "",
    val hotspotName: String = "AES WIFI ZONE",
    val dnsName: String = "wifi.zone",
    val currency: String = "FCFA",
    val isDefaultPassword: Boolean = pass == "1234",
    val useTls: Boolean = (port == 8729)
)

class MikhmonRepository(context: Context) {
    private val appContext = context.applicationContext
    private val prefs = appContext.getSharedPreferences("mikhmon_sites_prefs", Context.MODE_PRIVATE)
    private val roomMirrorScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    init {
        RouterTlsConfig.init(appContext)
    }

    private fun mirrorSitesToRoomAsync(sites: List<MikhmonSite>) {
        val snapshot = sites.toList()
        roomMirrorScope.launch {
            runCatching {
                SecureLocalStorageRepository.getInstance(appContext).syncRouterSites(snapshot) { ip, port ->
                    RouterTlsConfig.getPinnedFingerprint(ip, port).orEmpty()
                }
            }
        }
    }

    companion object {
        private val TEMPLATE_IDS = setOf("MIKHMON-AIO", "mikhmon-v3", "mikhmon-v7112", "mikhmon-v7135")

        val DEFAULT_SITES = listOf(
            MikhmonSite(
                id = "MIKHMON-AIO",
                name = "MIKHMON-AIO"
            ),
            MikhmonSite(
                id = "mikhmon-v3",
                name = "mikhmon-v3"
            ),
            MikhmonSite(
                id = "mikhmon-v7112",
                name = "mikhmon-v7112"
            ),
            MikhmonSite(
                id = "mikhmon-v7135",
                name = "mikhmon-v7135"
            )
        )
    }

    fun getSelectedSiteId(): String? = prefs.getString("selected_site_id", null)

    fun setSelectedSiteId(id: String) {
        prefs.edit().putString("selected_site_id", id).apply()
    }

    @Volatile
    var lastDecryptError: Boolean = false
        private set

    fun getSites(): List<MikhmonSite> {
        val rawStored = prefs.getString("sites_json", null) ?: run {
            lastDecryptError = false
            return DEFAULT_SITES
        }
        val wasEncrypted = KeystorePrefsCrypto.isEncryptedValue(rawStored)
        val json = if (wasEncrypted) {
            val decrypted = KeystorePrefsCrypto.decrypt(rawStored)
            if (decrypted == null) {
                lastDecryptError = true
                android.util.Log.e("MikhmonRepository", "Keystore decryption failed; preserving stored blob.")
                return emptyList()
            }
            lastDecryptError = false
            decrypted
        } else {
            lastDecryptError = false
            rawStored
        }
        return try {
            val array = JSONArray(json)
            val list = mutableListOf<MikhmonSite>()
            for (i in 0 until array.length()) {
                val obj = array.getJSONObject(i)
                val id = obj.getString("id")
                val rawIp = obj.optString("ip", "")
                val rawPass = obj.optString("pass", "")
                val sitePort = obj.optInt("port", 8728)
                // Free legacy frozen factory-template defaults (192.168.88.1 / 1234) without touching custom configs
                val isFrozenFactory = id in TEMPLATE_IDS && rawIp == "192.168.88.1" && rawPass == "1234"
                val finalIp = if (isFrozenFactory) "" else rawIp
                val finalPass = if (isFrozenFactory) "" else rawPass
                list.add(
                    MikhmonSite(
                        id = id,
                        name = obj.getString("name"),
                        ip = finalIp,
                        port = sitePort,
                        user = obj.optString("user", "admin"),
                        pass = finalPass,
                        hotspotName = obj.optString("hotspotName", "AES WIFI ZONE"),
                        dnsName = obj.optString("dnsName", "wifi.zone"),
                        currency = obj.optString("currency", "FCFA"),
                        isDefaultPassword = finalPass == "1234",
                        useTls = obj.optBoolean("useTls", sitePort == 8729)
                    )
                )
            }
            val finalList = if (list.isEmpty()) DEFAULT_SITES else list
            // Transparently migrate plaintext JSON to Android Keystore encrypted storage
            if (!wasEncrypted) {
                saveSites(finalList)
            } else {
                mirrorSitesToRoomAsync(finalList)
            }
            finalList
        } catch (e: Exception) {
            android.util.Log.e("MikhmonRepository", "Failed to parse stored sites: ${e.message}")
            DEFAULT_SITES
        }
    }

    fun saveSites(sites: List<MikhmonSite>, forceOverwrite: Boolean = false): Boolean {
        if (lastDecryptError && !forceOverwrite) {
            android.util.Log.e("MikhmonRepository", "Refusing to overwrite undecryptable encrypted sites blob.")
            return false
        }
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
            obj.put("useTls", s.useTls)
            array.put(obj)
        }
        val encrypted = runCatching { KeystorePrefsCrypto.encrypt(array.toString()) }
            .onFailure { err ->
                android.util.Log.e("MikhmonRepository", "Keystore encryption failed; aborting save to avoid plaintext storage: ${err.message}")
            }
            .getOrNull() ?: return false
        prefs.edit().putString("sites_json", encrypted).apply()
        lastDecryptError = false
        mirrorSitesToRoomAsync(sites)
        return true
    }

    fun addOrUpdateSite(site: MikhmonSite): Boolean {
        val fixed = site.copy(isDefaultPassword = site.pass == "1234")
        val current = getSites().toMutableList()
        val index = current.indexOfFirst { it.id == fixed.id }
        if (index >= 0) {
            current[index] = fixed
        } else {
            current.add(fixed)
        }
        return saveSites(current)
    }

    fun removeSite(id: String): Boolean {
        val current = getSites().filter { it.id != id }
        return saveSites(current)
    }

    fun renameSite(id: String, newName: String): Boolean {
        val current = getSites().map {
            if (it.id == id) it.copy(name = newName) else it
        }
        return saveSites(current)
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
                    put("useTls", s.useTls)
                })
            }
        }.toString()
    }

    fun importFromJson(jsonString: String): Int {
        val array = JSONArray(jsonString)
        val list = mutableListOf<MikhmonSite>()
        for (i in 0 until array.length()) {
            val obj = array.getJSONObject(i)
            val pass = obj.optString("pass", "")
            val port = obj.optInt("port", 8728)
            list.add(
                MikhmonSite(
                    id = obj.optString("id", "site_${System.currentTimeMillis()}_$i"),
                    name = obj.optString("name", "Mikhmon Importé"),
                    ip = obj.optString("ip", ""),
                    port = port,
                    user = obj.optString("user", "admin"),
                    pass = pass,
                    hotspotName = obj.optString("hotspotName", "AES WIFI ZONE"),
                    dnsName = obj.optString("dnsName", "wifi.zone"),
                    currency = obj.optString("currency", "FCFA"),
                    isDefaultPassword = pass == "1234",
                    useTls = obj.optBoolean("useTls", port == 8729)
                )
            )
        }
        saveSites(list)
        return list.size
    }

    /**
     * Unpacks Mikhmon ZIP archives into filesDir/htdocs (preserving include/config.php for PHP),
     * deploys AfroWebServ addons, and parses configured routers into MikhmonRepository.
     */
    fun importFromMikhmonZip(inputStream: InputStream): Int {
        val htdocsRoot = java.io.File(appContext.filesDir, "htdocs").apply { mkdirs() }
        val workDir = java.io.File(appContext.filesDir, "travail")
        val foundFolders = com.aesoltec.afrowebserv.data.server.PhpHtdocsInstaller.importSitesZip(
            context = appContext,
            source = inputStream,
            root = htdocsRoot,
            workDir = workDir
        )

        val imported = mutableListOf<MikhmonSite>()
        val siteDirs = com.aesoltec.afrowebserv.data.server.PhpHtdocsInstaller.listSites(htdocsRoot)
        for (siteDir in siteDirs) {
            val cfg = java.io.File(siteDir, "include/config.php")
            if (cfg.isFile) {
                imported.addAll(parseMikhmonConfigPhp(cfg.readText(Charsets.UTF_8), siteDir.name))
            }
        }

        val current = getSites().toMutableList()
        for (siteDir in siteDirs) {
            if (current.none { it.name.equals(siteDir.name, ignoreCase = true) || it.id.equals(siteDir.name, ignoreCase = true) }) {
                current.add(
                    MikhmonSite(
                        id = siteDir.name,
                        name = siteDir.name,
                        ip = "",
                        pass = "",
                        isDefaultPassword = false
                    )
                )
            }
        }
        for (item in imported) {
            val idx = current.indexOfFirst { it.name.equals(item.name, ignoreCase = true) && it.ip == item.ip }
            if (idx >= 0) current[idx] = item else current.add(item)
        }
        saveSites(current)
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

            var ip = ""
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
                    isDefaultPassword = pass == "1234"
                )
            )
        }
        return results
    }
}
