package com.aesoltec.afrowebserv.data.network

import android.content.Context
import android.util.Log
import com.aesoltec.afrowebserv.data.security.KeystorePrefsCrypto
import com.aesoltec.afrowebserv.data.util.CsvUtils
import org.json.JSONArray
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class SnmpWatchedDevice(
    val id: String,
    val label: String,
    val host: String,
    val port: Int = 161,
    val community: String = "public",
    val version: SnmpVersion = SnmpVersion.V2C,
    val roleHint: SnmpDeviceRole = SnmpDeviceRole.OTHER,
    val timeoutMs: Int = 1800,
    val enabled: Boolean = true
) {
    fun toConfig(): SnmpConfig = SnmpConfig(
        host = host,
        port = port,
        community = community,
        timeoutMs = timeoutMs,
        version = version
    )
}

object SnmpMonitorStore {
    private const val PREFS = "afro_snmp_fleet_prefs"
    private const val KEY_DEVICES = "watched_devices_json"
    private const val KEY_POLL_SEC = "poll_interval_sec"

    fun loadDevices(context: Context): List<SnmpWatchedDevice> {
        val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
        val stored = prefs.getString(KEY_DEVICES, null) ?: return emptyList()
        val raw = if (KeystorePrefsCrypto.isEncryptedValue(stored)) {
            KeystorePrefsCrypto.decrypt(stored) ?: run {
                Log.e("SnmpMonitorStore", "Failed to decrypt SNMP fleet configuration.")
                return emptyList()
            }
        } else {
            // Transparent migration of legacy plaintext JSON
            runCatching { KeystorePrefsCrypto.encrypt(stored) }.getOrNull()?.let { enc ->
                prefs.edit().putString(KEY_DEVICES, enc).apply()
            }
            stored
        }
        return runCatching {
            val arr = JSONArray(raw)
            (0 until arr.length()).mapNotNull { i ->
                val o = arr.optJSONObject(i) ?: return@mapNotNull null
                val host = o.optString("host", "").trim()
                if (host.isEmpty()) return@mapNotNull null
                SnmpWatchedDevice(
                    id = o.optString("id", "snmp_$host"),
                    label = o.optString("label", host).ifBlank { host },
                    host = host,
                    port = o.optInt("port", 161).coerceIn(1, 65535),
                    community = o.optString("community", "public").ifBlank { "public" },
                    version = runCatching { SnmpVersion.valueOf(o.optString("version", "V2C")) }
                        .getOrDefault(SnmpVersion.V2C),
                    roleHint = runCatching { SnmpDeviceRole.valueOf(o.optString("role", "OTHER")) }
                        .getOrDefault(SnmpDeviceRole.OTHER),
                    timeoutMs = o.optInt("timeoutMs", 1800).coerceIn(500, 6000),
                    enabled = o.optBoolean("enabled", true)
                )
            }
        }.getOrDefault(emptyList())
    }

    fun saveDevices(context: Context, devices: List<SnmpWatchedDevice>): Boolean {
        val arr = JSONArray()
        devices.forEach { d ->
            arr.put(JSONObject().apply {
                put("id", d.id)
                put("label", d.label.trim().ifBlank { d.host })
                put("host", d.host.trim())
                put("port", d.port.coerceIn(1, 65535))
                put("community", d.community.trim().ifBlank { "public" })
                put("version", d.version.name)
                put("role", d.roleHint.name)
                put("timeoutMs", d.timeoutMs.coerceIn(500, 6000))
                put("enabled", d.enabled)
            })
        }
        val encrypted = runCatching { KeystorePrefsCrypto.encrypt(arr.toString()) }
            .onFailure { Log.e("SnmpMonitorStore", "Keystore encryption failed for SNMP devices: ${it.message}") }
            .getOrNull() ?: return false
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putString(KEY_DEVICES, encrypted)
            .apply()
        return true
    }

    fun loadPollIntervalSec(context: Context): Int =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getInt(KEY_POLL_SEC, 5)
            .coerceIn(3, 60)

    fun savePollIntervalSec(context: Context, seconds: Int) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit()
            .putInt(KEY_POLL_SEC, seconds.coerceIn(3, 60))
            .apply()
    }

    fun exportCsv(
        devices: List<SnmpWatchedDevice>,
        snapshots: Map<String, SnmpSnapshot>
    ): String {
        val sb = StringBuilder()
        fun esc(s: String): String = CsvUtils.quote(s)
        val now = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).format(Date())
        sb.append("# Rapport Supervision SNMP AfroWebServ,$now\n")
        sb.append("Nom,IP,Port,Version,Role,Statut,Latence_ms,CPU_pct,RAM_pct,Rx_Mbps,Tx_Mbps,Pic_Util_pct,Erreurs,Pertes,Uptime,Interfaces_Up\n")
        devices.forEach { d ->
            val snap = snapshots[d.host]
            val upIfs = snap?.interfaces?.count { it.operUp } ?: 0
            sb.append(
                listOf(
                    esc(snap?.sysName?.ifBlank { d.label } ?: d.label),
                    esc(d.host),
                    d.port.toString(),
                    esc(d.version.label),
                    esc(snap?.deviceRole?.label ?: d.roleHint.label),
                    if (snap?.reachable == true) "ONLINE" else "OFFLINE",
                    (snap?.responseMs ?: 0L).toString(),
                    (snap?.cpuLoadAvg ?: 0).toString(),
                    (snap?.memUsedPct ?: 0).toString(),
                    String.format(Locale.ROOT, "%.2f", snap?.totalRxMbps ?: 0.0),
                    String.format(Locale.ROOT, "%.2f", snap?.totalTxMbps ?: 0.0),
                    String.format(Locale.ROOT, "%.1f", snap?.peakUtilizationPct ?: 0.0),
                    (snap?.totalErrors ?: 0L).toString(),
                    (snap?.totalDiscards ?: 0L).toString(),
                    esc(snap?.formattedUptime() ?: "—"),
                    upIfs.toString()
                ).joinToString(",")
            ).append('\n')
        }
        return sb.toString()
    }
}
