package com.aesoltec.afrowebserv.data.network

import android.content.Context
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.util.Locale

data class AntennaBrand(
    val name: String,
    val defaultIp: String,
    val notes: String
)

data class DiscoveredAntenna(
    val ip: String,
    val info: String
)

data class FleetItem(
    val ip: String,
    val name: String,
    val isOnline: Boolean = false
)

class AntennaEngine(private val context: Context) {
    private val prefs = context.getSharedPreferences("antennes_prefs", Context.MODE_PRIVATE)

    val brands = listOf(
        AntennaBrand(
            "Ubiquiti",
            "https://192.168.1.20",
            "LiteBeam, NanoStation, PowerBeam, Rocket 5AC, LiteAP : identifiants d'usine ubnt / ubnt. Certains modèles utilisent 192.168.1.1. Les firmwares récents imposent de changer le mot de passe."
        ),
        AntennaBrand(
            "Cudy",
            "192.168.10.1",
            "Essayez aussi cudy.net. Certains modèles fibre utilisent 192.168.1.1. Mot de passe sur l'étiquette ou configuré au premier démarrage."
        ),
        AntennaBrand(
            "Grandstream",
            "https://192.168.1.2",
            "GWN76xx/ELR : adresse reçue par DHCP (192.168.1.2 est habituelle). Sinon https://gwn_<MAC sans deux-points>.local. Utilisateur admin, mot de passe sur l'étiquette (5 erreurs bloquent 15 min)."
        ),
        AntennaBrand(
            "Comfast",
            "192.168.10.1",
            "Adresse et mot de passe variables selon le modèle (souvent admin / admin) : vérifiez l'étiquette sous le boîtier."
        ),
        AntennaBrand(
            "Tenda",
            "192.168.0.1",
            "Essayez aussi tendawifi.com. L'adresse des antennes CPE varie selon le modèle : voir l'étiquette."
        ),
        AntennaBrand(
            "Wavlink",
            "192.168.10.1",
            "Essayez aussi wavlogin.link. Voir l'étiquette pour le mot de passe initial."
        ),
        AntennaBrand(
            "MikroTik",
            "192.168.88.1",
            "Utilisateur admin, mot de passe sur l'étiquette des modèles récents. Permet la configuration automatique en point d'accès transparent (AP)."
        )
    )

    suspend fun detectAntennas(): List<DiscoveredAntenna> = withContext(Dispatchers.IO) {
        val found = mutableMapOf<String, String>()
        val nets = NetsUtil.getLocalNetworks()

        for (net in nets) {
            // 1. Ubiquiti UDP 10001
            detectUbiquiti(net.broadcast, found)

            // 2. HTTP probing on subnet /24
            val prefix = net.subnet.removeSuffix("0/24")
            coroutineScope {
                val deferreds = (1..254).map { i ->
                    async {
                        val ip = "$prefix$i"
                        probeHttp(ip, found)
                    }
                }
                deferreds.awaitAll()
            }
        }

        found.map { DiscoveredAntenna(it.key, it.value) }.sortedBy { it.ip }
    }

    private fun detectUbiquiti(broadcast: String, found: MutableMap<String, String>) {
        try {
            DatagramSocket().use { s ->
                s.broadcast = true
                s.soTimeout = 500
                s.send(DatagramPacket(byteArrayOf(1, 0, 0, 0), 4, InetAddress.getByName(broadcast), 10001))
                val b = ByteArray(2048)
                val end = System.currentTimeMillis() + 2000
                while (System.currentTimeMillis() < end) {
                    val p = DatagramPacket(b, b.size)
                    try {
                        s.receive(p)
                    } catch (_: SocketTimeoutException) {
                        continue
                    } catch (_: Exception) {
                        break
                    }

                    var name = ""
                    var model = ""
                    var i = 4
                    while (i + 3 <= p.length) {
                        val type = b[i].toInt() and 0xFF
                        val len = ((b[i + 1].toInt() and 0xFF) shl 8) or (b[i + 2].toInt() and 0xFF)
                        if (i + 3 + len > p.length) break
                        if (type == 0x0b) name = String(b, i + 3, len, Charsets.UTF_8)
                        if (type == 0x0c || type == 0x14) model = String(b, i + 3, len, Charsets.UTF_8)
                        i += 3 + len
                    }
                    val senderIp = p.address?.hostAddress ?: ""
                    found[senderIp] = "Ubiquiti $model $name".trim()
                }
            }
        } catch (_: Exception) { }
    }

    private fun probeHttp(ip: String, found: MutableMap<String, String>) {
        if (found.containsKey(ip)) return
        try {
            Socket().use { s ->
                s.connect(InetSocketAddress(ip, 80), 600)
                s.soTimeout = 1200
                s.getOutputStream().write(("GET / HTTP/1.0\r\nHost: $ip\r\n\r\n").toByteArray(Charsets.US_ASCII))
                val b = ByteArray(8192)
                val readBytes = s.getInputStream().read(b)
                if (readBytes > 0) {
                    val page = String(b, 0, readBytes, Charsets.ISO_8859_1).lowercase(Locale.ROOT)
                    var label = "Interface web"
                    val marks = arrayOf(
                        arrayOf("ubnt", "Ubiquiti"),
                        arrayOf("airos", "Ubiquiti"),
                        arrayOf("unifi", "Ubiquiti"),
                        arrayOf("routeros", "MikroTik"),
                        arrayOf("mikrotik", "MikroTik"),
                        arrayOf("cudy", "Cudy"),
                        arrayOf("grandstream", "Grandstream"),
                        arrayOf("gwn", "Grandstream"),
                        arrayOf("tenda", "Tenda"),
                        arrayOf("wavlink", "Wavlink"),
                        arrayOf("luci", "OpenWrt / LuCI")
                    )
                    for (m in marks) {
                        if (page.contains(m[0])) {
                            label = "${m[1]} (probable)"
                            break
                        }
                    }
                    synchronized(found) {
                        found[ip] = label
                    }
                }
            }
        } catch (_: IOException) { }
    }

    fun saveToFleet(ip: String, label: String) {
        val cleanIp = ip.removePrefix("http://").removePrefix("https://").trim()
        if (cleanIp.isNotEmpty()) {
            prefs.edit().putString("fleet:$cleanIp", label.removeSuffix(" (probable)")).apply()
        }
    }

    fun removeFromFleet(ip: String) {
        prefs.edit().remove("fleet:$ip").apply()
    }

    suspend fun getFleet(): List<FleetItem> = withContext(Dispatchers.IO) {
        val allKeys = prefs.all.keys.filter { it.startsWith("fleet:") }
        allKeys.map { key ->
            val ip = key.removePrefix("fleet:")
            val name = prefs.getString(key, "Antenne") ?: "Antenne"
            var online = false
            for (port in intArrayOf(80, 443, 22, 8728)) {
                try {
                    Socket().use { s ->
                        s.connect(InetSocketAddress(ip, port), 600)
                        online = true
                    }
                    break
                } catch (_: IOException) { }
            }
            FleetItem(ip = ip, name = name, isOnline = online)
        }.sortedBy { it.ip }
    }

    fun generateMikrotikApScript(
        name: String,
        ssid: String,
        wkey: String,
        fixedIp: String,
        gateway: String
    ): String {
        val sb = StringBuilder()
        sb.append("# MikroTik AP Mode Configuration by AfroWebServ\n")
        sb.append("/system identity set name=\"$name\"\n")
        sb.append("/interface bridge add name=bridge1\n")
        sb.append("/interface bridge port add bridge=bridge1 interface=all\n")

        if (fixedIp.isNotEmpty()) {
            sb.append("/ip address add address=$fixedIp interface=bridge1\n")
            if (gateway.isNotEmpty()) {
                sb.append("/ip route add gateway=$gateway\n")
            }
            sb.append("/ip dhcp-client remove [find interface=bridge1]\n")
        } else {
            sb.append("/ip dhcp-client add interface=bridge1 disabled=no\n")
        }

        if (wkey.isEmpty()) {
            sb.append("/interface wireless security-profiles set [find default=yes] mode=none\n")
        } else {
            sb.append("/interface wireless security-profiles set [find default=yes] mode=dynamic-keys authentication-types=wpa2-psk wpa2-pre-shared-key=\"$wkey\"\n")
        }
        sb.append("/interface wireless set [find] mode=ap-bridge ssid=\"$ssid\" disabled=no\n")
        sb.append("/ip service set api disabled=no\n")
        return sb.toString()
    }
}
