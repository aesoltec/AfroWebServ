package com.example.data

import android.content.Context
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import org.json.JSONArray
import org.json.JSONObject

private val Context.dataStore by preferencesDataStore(name = "afrowebserv_prefs")

data class AppSettings(
    val serverPort: Int = 8080,
    val bindLan: Boolean = false, // Localhost-only by default for security
    val darkMode: Boolean = false,
    val useSystemTheme: Boolean = false, // Light-first per user request
    val autoStartServer: Boolean = false,
    val activeSiteFolder: String = "portail-hotspot",
    val portalConfig: PortalConfig = PortalConfig(),
)

class PreferencesStore(private val context: Context) {
    private object Keys {
        val SERVER_PORT = intPreferencesKey("server_port")
        val BIND_LAN = booleanPreferencesKey("bind_lan")
        val DARK_MODE = booleanPreferencesKey("dark_mode")
        val USE_SYSTEM_THEME = booleanPreferencesKey("use_system_theme")
        val ACTIVE_SITE = stringPreferencesKey("active_site")
        val PORTAL_JSON = stringPreferencesKey("portal_json")
    }

    val settings: Flow<AppSettings> = context.dataStore.data.map { prefs ->
        AppSettings(
            serverPort = prefs[Keys.SERVER_PORT] ?: 8080,
            bindLan = prefs[Keys.BIND_LAN] ?: false,
            darkMode = prefs[Keys.DARK_MODE] ?: false,
            useSystemTheme = prefs[Keys.USE_SYSTEM_THEME] ?: false,
            activeSiteFolder = prefs[Keys.ACTIVE_SITE] ?: "portail-hotspot",
            portalConfig = prefs[Keys.PORTAL_JSON]?.let(::decodePortal) ?: PortalConfig(),
        )
    }

    suspend fun updateServerConfig(port: Int, bindLan: Boolean) {
        context.dataStore.edit {
            it[Keys.SERVER_PORT] = port.coerceIn(1024, 65535)
            it[Keys.BIND_LAN] = bindLan
        }
    }

    suspend fun updateActiveSite(folder: String) {
        context.dataStore.edit { it[Keys.ACTIVE_SITE] = folder }
    }

    suspend fun updateDarkMode(dark: Boolean) {
        context.dataStore.edit {
            it[Keys.DARK_MODE] = dark
            it[Keys.USE_SYSTEM_THEME] = false
        }
    }

    suspend fun updatePortalConfig(config: PortalConfig) {
        context.dataStore.edit { it[Keys.PORTAL_JSON] = encodePortal(config) }
    }

    private fun encodePortal(config: PortalConfig): String = JSONObject().apply {
        put("templateId", config.templateId)
        put("hotspotName", config.hotspotName)
        put("slogan", config.slogan)
        put("ownerName", config.ownerName)
        put("phone", config.phone)
        put("currency", config.currency)
        put("dnsName", config.dnsName)
        put("enableTicketMode", config.enableTicketMode)
        put("enableUserPassMode", config.enableUserPassMode)
        put("enableQrMode", config.enableQrMode)
        put("primaryColorHex", config.primaryColorHex)
        put("accentColorHex", config.accentColorHex)
        val pkgs = JSONArray()
        for (p in config.packages) {
            pkgs.put(JSONObject().apply {
                put("id", p.id)
                put("label", p.label)
                put("duration", p.duration)
                put("price", p.price)
            })
        }
        put("packages", pkgs)
    }.toString()

    private fun decodePortal(raw: String): PortalConfig = runCatching {
        val o = JSONObject(raw)
        val arr = o.optJSONArray("packages")
        val pkgs = buildList {
            if (arr != null) {
                for (i in 0 until arr.length()) {
                    val p = arr.getJSONObject(i)
                    add(
                        HotspotPackage(
                            id = p.optString("id", "p$i"),
                            label = p.optString("label"),
                            duration = p.optString("duration"),
                            price = p.optString("price"),
                        )
                    )
                }
            }
        }
        PortalConfig(
            templateId = o.optString("templateId", "emerald_pro"),
            hotspotName = o.optString("hotspotName", "AESOLTEC Wi-Fi Zone"),
            slogan = o.optString("slogan", "Connexion rapide, stable et accessible 24h/24"),
            ownerName = o.optString("ownerName", "AESOLTEC AFRIQUE"),
            phone = o.optString("phone", "+226 54 94 78 78"),
            currency = o.optString("currency", "FCFA"),
            dnsName = o.optString("dnsName", "wifi.zone"),
            enableTicketMode = o.optBoolean("enableTicketMode", true),
            enableUserPassMode = o.optBoolean("enableUserPassMode", true),
            enableQrMode = o.optBoolean("enableQrMode", true),
            primaryColorHex = o.optString("primaryColorHex", "#0A6844"),
            accentColorHex = o.optString("accentColorHex", "#D49B1A"),
            packages = pkgs.ifEmpty { PortalConfig().packages },
        )
    }.getOrDefault(PortalConfig())
}
