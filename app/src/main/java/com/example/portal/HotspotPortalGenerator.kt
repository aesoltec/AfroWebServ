package com.example.portal

import android.content.res.AssetManager
import com.example.data.HotspotPackage
import com.example.data.PortalConfig
import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.FileOutputStream
import java.security.SecureRandom
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

data class PortalTemplateOption(
    val id: String,
    val title: String,
    val subtitle: String,
    val bgHex: String,
    val cardHex: String,
    val defaultPrimaryHex: String,
    val defaultAccentHex: String,
    val isDark: Boolean,
)

data class VoucherEntry(
    val code: String,
    val password: String,
    val profile: String,
    val planLabel: String,
    val price: String,
    val limitUptime: String = "",
)

object HotspotPortalGenerator {

    private const val VOUCHER_CHARSET = "ABCDEFGHJKLMNPQRSTUVWXYZ23456789"
    private val secureRandom = SecureRandom()

    val templates: List<PortalTemplateOption> = listOf(
        PortalTemplateOption(
            id = "emerald_pro",
            title = "Émeraude & Or",
            subtitle = "Identité AESOLTEC AFRIQUE, dégradé émeraude chaleureux",
            bgHex = "#0A6844",
            cardHex = "#FFFFFF",
            defaultPrimaryHex = "#0A6844",
            defaultAccentHex = "#D49B1A",
            isDark = false,
        ),
        PortalTemplateOption(
            id = "midnight_dark",
            title = "Sombre Cyber ISP",
            subtitle = "Fond obsidienne élégant avec accents néon menthe",
            bgHex = "#0C1512",
            cardHex = "#14241E",
            defaultPrimaryHex = "#1CE097",
            defaultAccentHex = "#F4B942",
            isDark = true,
        ),
        PortalTemplateOption(
            id = "minimal_light",
            title = "Clair Minimaliste",
            subtitle = "Ultra-léger, fond blanc épuré, idéal faible débit",
            bgHex = "#F5F7F6",
            cardHex = "#FFFFFF",
            defaultPrimaryHex = "#0D7A8A",
            defaultAccentHex = "#0A6844",
            isDark = false,
        ),
    )

    fun templateFor(id: String): PortalTemplateOption =
        templates.firstOrNull { it.id == id } ?: templates.first()

    const val REAL_PORTAL_ASSET_PATH = "portail-hotspot"

    /**
     * Charge récursivement l'arborescence réelle [assets/portail-hotspot] en binaire pur
     * (préserve les sous-dossiers css/, img/, xml/ et favicon.ico).
     */
    fun loadRealPortalAssets(assets: AssetManager, basePath: String = REAL_PORTAL_ASSET_PATH): Map<String, ByteArray> {
        val result = linkedMapOf<String, ByteArray>()
        fun walk(assetPath: String, relPath: String) {
            val children = assets.list(assetPath).orEmpty()
            if (children.isNotEmpty()) {
                for (child in children.sorted()) {
                    val nextAsset = "$assetPath/$child"
                    val nextRel = if (relPath.isEmpty()) child else "$relPath/$child"
                    walk(nextAsset, nextRel)
                }
            } else if (relPath.isNotEmpty()) {
                if (relPath.endsWith("README-portail.md")) return
                runCatching {
                    assets.open(assetPath).use { input ->
                        result[relPath] = input.readBytes()
                    }
                }
            }
        }
        walk(basePath.trim('/'), "")
        return result
    }

    /**
     * Charge récursivement une arborescence portail depuis le disque en binaire pur.
     */
    fun loadPortalTreeFromDir(rootDir: File): Map<String, ByteArray> {
        if (!rootDir.isDirectory) return emptyMap()
        val base = rootDir.canonicalPath + File.separator
        val result = linkedMapOf<String, ByteArray>()
        rootDir.walkTopDown()
            .filter { it.isFile && it.name != "README-portail.md" }
            .sortedBy { it.canonicalPath }
            .forEach { file ->
                val rel = file.canonicalPath.removePrefix(base).replace(File.separatorChar, '/')
                result[rel] = file.readBytes()
            }
        return result
    }

    /**
     * Construit le JSON de configuration compatible avec /afroClaude/assets/portail-hotspot/config.js & config.json.
     * SÉCURITÉ : ne contient JAMAIS de mot de passe routeur / hotspot.
     */
    fun buildPortalConfigJson(cfg: PortalConfig, routerIp: String = "10.10.10.1", wifiSsid: String = ""): JSONObject {
        val activeModes = buildList {
            if (cfg.enableTicketMode) add("voucher")
            if (cfg.enableUserPassMode) add("userpass")
            if (cfg.enableQrMode) add("qr")
        }.ifEmpty { listOf("voucher", "userpass") }
        val defaultMode = activeModes.first()

        val waDigits = cfg.phone.replace(Regex("[^0-9+]"), "")
        val profils = JSONArray()
        for (p in cfg.packages) {
            val numericPrice = p.price.replace(Regex("[^0-9]"), "").toIntOrNull() ?: 0
            val cleanId = p.id.ifBlank { p.label.replace(Regex("[^A-Za-z0-9_-]"), "-") }.take(24)
            profils.put(JSONObject().apply {
                put("id", cleanId)
                put("nom", p.label)
                put("dureeLabel", p.duration)
                put("prix", numericPrice)
                put("description", if (p.price.isNotBlank() && numericPrice == 0) p.price else p.duration)
                put("badge", "")
            })
        }

        return JSONObject().apply {
            put("nomWifi", wifiSsid.ifBlank { cfg.hotspotName })
            put("nomHotspot", cfg.hotspotName)
            put("slogan", cfg.slogan)
            put("dnsName", cfg.dnsName)
            put("adresseIp", routerIp.ifBlank { "10.10.10.1" })
            put("proprietaire", JSONObject().apply {
                put("nom", cfg.ownerName)
                put("telephone", cfg.phone)
                put("whatsapp", waDigits)
                put("ville", "")
                put("email", "")
            })
            put("devise", cfg.currency.ifBlank { "FCFA" })
            put("modeDefaut", defaultMode)
            put("modesActifs", JSONArray(activeModes))
            put("autoLoginQr", cfg.enableQrMode)
            put("afficherProfils", cfg.packages.isNotEmpty())
            put("texteBouton", "Se connecter")
            put("messageAccueil", "Choisissez votre pass, entrez votre code voucher, puis connectez-vous.")
            put("aideVoucher", "Le code est imprime sur votre ticket voucher (achete aupres du revendeur).")
            put("aideUserpass", "Entrez le nom d'utilisateur et le mot de passe de votre compte.")
            put("aideQr", "Scannez le QR Code du voucher avec votre telephone, ou collez son lien ici.")
            put("texteEssaiGratuit", "Essai gratuit disponible, cliquez ici.")
            put("profils", profils)
            put("piedDePage", "Powered by MikroTik RouterOS")
        }
    }

    /**
     * Applique la configuration [cfg] sur l'arborescence réelle [baseFiles] en préservant
     * tous les sous-dossiers, fichiers binaires (favicon.ico, img/, xml/), CHAP (md5.js),
     * et l'injection portail-config.js compatible avec /afroClaude/assets/hotspot.php.
     */
    fun buildRealPortalTree(
        baseFiles: Map<String, ByteArray>,
        cfg: PortalConfig,
        routerIp: String = "10.10.10.1",
        wifiSsid: String = "",
    ): Map<String, ByteArray> {
        val out = linkedMapOf<String, ByteArray>()
        val configJson = buildPortalConfigJson(cfg, routerIp, wifiSsid)
        val prettyJson = configJson.toString(2)
        val configJs = """
            /* Configuration generee par AfroWebServ — ne mettez JAMAIS de mot de passe routeur ici. */
            window.HOTSPOT_CONFIG = $prettyJson;
        """.trimIndent() + "\n"

        val overlayJs = "(function(){var c=window.HOTSPOT_CONFIG=window.HOTSPOT_CONFIG||{};" +
            "var o=${configJson.toString()};" +
            "for(var k in o)if(k!==\"proprietaire\")c[k]=o[k];" +
            "if(o.proprietaire)c.proprietaire=Object.assign(c.proprietaire||{},o.proprietaire);})();"

        for ((path, bytes) in baseFiles) {
            when {
                path == "config.js" -> out[path] = configJs.toByteArray(Charsets.UTF_8)
                path == "config.json" -> out[path] = (prettyJson + "\n").toByteArray(Charsets.UTF_8)
                path.endsWith(".html") -> {
                    val html = String(bytes, Charsets.UTF_8)
                    val patched = if (html.contains("""<script src="config.js"></script>""") &&
                        !html.contains("""portail-config.js""")
                    ) {
                        html.replace(
                            """<script src="config.js"></script>""",
                            """<script src="config.js"></script><script src="portail-config.js"></script>""",
                        )
                    } else html
                    out[path] = patched.toByteArray(Charsets.UTF_8)
                }
                else -> out[path] = bytes // binaire pur préservé octet par octet
            }
        }
        out["portail-config.js"] = overlayJs.toByteArray(Charsets.UTF_8)
        return out.toSortedMap()
    }

    /**
     * Déploie le portail réel depuis les assets vers [dir] en préservant sous-dossiers et fichiers binaires.
     */
    fun writeRealPortalToDir(
        assets: AssetManager,
        cfg: PortalConfig,
        dir: File,
        routerIp: String = "10.10.10.1",
        wifiSsid: String = "",
    ): Int {
        val base = loadRealPortalAssets(assets)
        if (base.isEmpty()) {
            writePortalToDir(cfg, dir)
            return 0
        }
        val tree = buildRealPortalTree(base, cfg, routerIp, wifiSsid)
        writeTreeToDir(tree, dir)
        return tree.size
    }

    fun writeTreeToDir(tree: Map<String, ByteArray>, dir: File) {
        dir.mkdirs()
        for ((relPath, bytes) in tree) {
            val target = File(dir, relPath)
            target.parentFile?.mkdirs()
            FileOutputStream(target).use { it.write(bytes) }
        }
    }

    /**
     * Crée un ZIP binaire préservant tous les sous-dossiers (css/, img/, xml/) et fichiers binaires.
     * [rootFolder] = "aes-hotspot" reprend exactement le format de /afroClaude/Wizard.java.
     */
    fun buildZipBytesFromTree(tree: Map<String, ByteArray>, rootFolder: String = "aes-hotspot"): ByteArray {
        val prefix = rootFolder.trim('/').let { if (it.isEmpty()) "" else "$it/" }
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zip ->
            for ((relPath, bytes) in tree.toSortedMap()) {
                val safeRel = relPath.replace('\\', '/').trimStart('/')
                if (safeRel.isEmpty() || safeRel.split('/').any { it == ".." }) continue
                zip.putNextEntry(ZipEntry(prefix + safeRel))
                zip.write(bytes)
                zip.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    /**
     * Construit un aperçu HTML autonome à partir du vrai portail /afroClaude/assets/portail-hotspot.
     * Remplace les balises RouterOS ($(if ...), $(username), etc.) UNIQUEMENT pour l'aperçu WebView.
     */
    fun buildRealPortalPreviewHtml(
        tree: Map<String, ByteArray>,
        page: String = "login",
    ): String {
        val fileName = if (page.endsWith(".html")) page else "$page.html"
        val rawBytes = tree[fileName] ?: tree["login.html"] ?: return ""
        var html = String(rawBytes, Charsets.UTF_8)

        // Neutralize RouterOS conditionals cleanly for local preview while preserving real files on disk/export
        html = html
            .replace(Regex("""\$\(if chap-id\)[\s\S]*?\$\(endif\)"""), "")
            .replace(Regex("""\$\(if error == ""\)"""), "")
            .replace(Regex("""\$\(if error\)[\s\S]*?\$\(endif\)"""), "")
            .replace(Regex("""\$\(if trial == 'yes'\)[\s\S]*?\$\(endif\)"""), "")
            .replace(Regex("""\$\(if advert-pending == 'yes'\)[\s\S]*?\$\(endif\)"""), "")
            .replace(Regex("""\$\(if refresh-timeout\)[\s\S]*?\$\(endif\)"""), "")
            .replace(Regex("""\$\(if login-by == 'trial'\)[\s\S]*?\$\(elif login-by != 'mac'\)"""), "")
            .replace(Regex("""\$\(if blocked == 'yes'\)[\s\S]*?\$\(elif refresh-timeout\)[\s\S]*?\$\(endif\)"""), "")
            .replace(Regex("""\$\(if session-time-left\)"""), "")
            .replace(Regex("""\$\(if login-by-mac != 'yes'\)"""), "")
            .replace("$(else)", "")
            .replace("$(endif)", "")
            .replace("$(link-login-only)", "#preview")
            .replace("$(link-login)", "#login")
            .replace("$(link-logout)", "#logout")
            .replace("$(link-orig)", "#orig")
            .replace("$(link-orig-esc)", "#orig")
            .replace("$(link-advert)", "#advert")
            .replace("$(username)", "VOUCHER-8492")
            .replace("$(ip)", "10.10.10.42")
            .replace("$(mac)", "AA:BB:CC:DD:EE:FF")
            .replace("$(mac-esc)", "AA:BB:CC:DD:EE:FF")
            .replace("$(uptime)", "01:24:18")
            .replace("$(session-time-left)", "22:35:42")
            .replace("$(bytes-out-nice)", "148.2 MiB")
            .replace("$(bytes-in-nice)", "19.4 MiB")
            .replace("$(error)", "Exemple d’erreur : code voucher invalide ou expiré")

        // Inline CSS and JS assets from the real tree for instant self-contained WebView rendering
        val css = tree["css/style.css"]?.toString(Charsets.UTF_8)
        if (css != null) {
            html = html.replace("""<link rel="stylesheet" href="css/style.css">""", "<style>\n$css\n</style>")
        }
        val configJs = tree["config.js"]?.toString(Charsets.UTF_8)
        if (configJs != null) {
            html = html.replace("""<script src="config.js"></script>""", "<script>\n$configJs\n</script>")
        }
        val overlayJs = tree["portail-config.js"]?.toString(Charsets.UTF_8)
        if (overlayJs != null) {
            html = html.replace("""<script src="portail-config.js"></script>""", "<script>\n$overlayJs\n</script>")
        }
        val portalJs = tree["portal.js"]?.toString(Charsets.UTF_8)
        if (portalJs != null) {
            html = html.replace("""<script src="portal.js"></script>""", "<script>\n$portalJs\n</script>")
        }
        val userSvg = tree["img/user.svg"]?.let { "data:image/svg+xml;base64," + java.util.Base64.getEncoder().encodeToString(it) }
        val passSvg = tree["img/password.svg"]?.let { "data:image/svg+xml;base64," + java.util.Base64.getEncoder().encodeToString(it) }
        if (userSvg != null) html = html.replace("img/user.svg", userSvg)
        if (passSvg != null) html = html.replace("img/password.svg", passSvg)
        return html
    }

    /**
     * Convertit une liste de noms de profils RouterOS réels en forfaits [HotspotPackage]
     * en préservant les prix existants s'il y a correspondance de nom.
     */
    fun mergeRealProfiles(
        existing: List<HotspotPackage>,
        routerProfiles: List<String>,
        currency: String = "FCFA",
    ): List<HotspotPackage> {
        val cleanProfiles = routerProfiles.map { it.trim() }.filter { it.isNotEmpty() }.distinct()
        if (cleanProfiles.isEmpty()) return existing
        return cleanProfiles.map { profName ->
            val match = existing.firstOrNull {
                it.id.equals(profName, ignoreCase = true) ||
                    it.label.equals(profName, ignoreCase = true)
            }
            match ?: HotspotPackage(
                id = profName,
                label = profName,
                duration = "Profil MikroTik",
                price = "— $currency",
            )
        }
    }

    fun writePortalToDir(cfg: PortalConfig, dir: File) {
        dir.mkdirs()
        File(dir, "index.html").writeText(buildLoginHtml(cfg), Charsets.UTF_8)
        File(dir, "login.html").writeText(buildLoginHtml(cfg), Charsets.UTF_8)
        File(dir, "status.html").writeText(buildStatusHtml(cfg), Charsets.UTF_8)
        File(dir, "logout.html").writeText(buildLogoutHtml(cfg), Charsets.UTF_8)
        File(dir, "style.css").writeText(buildCss(cfg), Charsets.UTF_8)
    }

    fun buildZipBytes(cfg: PortalConfig, assets: AssetManager? = null, routerIp: String = "10.10.10.1"): ByteArray {
        if (assets != null) {
            val base = loadRealPortalAssets(assets)
            if (base.isNotEmpty()) {
                val tree = buildRealPortalTree(base, cfg, routerIp)
                return buildZipBytesFromTree(tree, "aes-hotspot")
            }
        }
        val bos = ByteArrayOutputStream()
        ZipOutputStream(bos).use { zip ->
            val files = mapOf(
                "login.html" to buildLoginHtml(cfg),
                "status.html" to buildStatusHtml(cfg),
                "logout.html" to buildLogoutHtml(cfg),
                "style.css" to buildCss(cfg),
                "README.txt" to "Portail captif Hotspot généré par AfroWebServ (AESOLTEC AFRIQUE).\n" +
                    "Modèle : ${templateFor(cfg.templateId).title}\n" +
                    "Copiez ces fichiers dans le dossier /hotspot de votre routeur MikroTik.\n" +
                    "URL QR Code recommandée : http://${cfg.dnsName}/login?username=CODE&password=CODE\n",
            )
            for ((name, content) in files) {
                zip.putNextEntry(ZipEntry(name))
                zip.write(content.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        }
        return bos.toByteArray()
    }

    /**
     * Generates a self-contained HTML string with embedded CSS and realistic sample
     * RouterOS variables so the embedded WebView splash preview renders instantaneously.
     */
    fun buildInlineHtml(cfg: PortalConfig, page: String = "login"): String {
        val css = buildCss(cfg)
        val raw = when (page) {
            "status" -> buildStatusHtml(cfg)
                .replace("$(username)", "AES-8492")
                .replace("$(ip)", "10.10.10.42")
                .replace("$(uptime)", "01:24:18")
                .replace("$(session-time-left)", "22:35:42")
                .replace("$(bytes-out-nice)", "148.2 MiB")
                .replace("$(bytes-in-nice)", "19.4 MiB")
                .replace("$(link-logout)", "#logout")
            "logout" -> buildLogoutHtml(cfg)
                .replace("$(username)", "AES-8492")
                .replace("$(uptime)", "01:24:18")
                .replace("$(link-login)", "#login")
            else -> buildLoginHtml(cfg)
                .replace("$(link-login-only)", "#preview")
                .replace("$(link-orig)", "#orig")
        }
        return raw.replace(
            """<link rel="stylesheet" href="style.css">""",
            "<style>\n$css\n</style>",
        )
    }

    fun buildCss(cfg: PortalConfig): String {
        val p = cfg.primaryColorHex.ifBlank { "#0A6844" }
        val a = cfg.accentColorHex.ifBlank { "#D49B1A" }
        return when (cfg.templateId) {
            "midnight_dark" -> """
                :root { --primary: $p; --accent: $a; --bg: #0c1512; --card: #14241e; --ink: #e8f5ee; --muted: #93afa1; --line: #233b31; }
                * { box-sizing: border-box; font-family: system-ui, -apple-system, sans-serif; }
                body { margin: 0; background: radial-gradient(circle at top, #183a2c 0%, var(--bg) 55%); min-height: 100vh; color: var(--ink); padding: 18px; }
                .wrap { max-width: 440px; margin: 0 auto; }
                .hero { color: var(--ink); text-align: center; padding: 18px 8px 18px; }
                .hero-badge { display: inline-block; padding: 4px 12px; border-radius: 99px; font-size: 11px; font-weight: 700; letter-spacing: .5px; text-transform: uppercase; background: rgba(28,224,151,0.14); color: var(--primary); border: 1px solid rgba(28,224,151,0.35); margin-bottom: 10px; }
                .hero h1 { margin: 0 0 6px; font-size: 25px; letter-spacing: -0.3px; }
                .hero p { margin: 0; color: var(--muted); font-size: 13px; }
                .card { background: var(--card); border: 1px solid var(--line); border-radius: 18px; padding: 18px; margin-bottom: 14px; box-shadow: 0 12px 32px rgba(0,0,0,0.45); }
                .tabs { display: flex; gap: 6px; margin-bottom: 14px; }
                .tab { flex: 1; padding: 10px 6px; border-radius: 10px; border: 1px solid var(--line); background: #0f1b16; color: var(--muted); font-size: 12px; font-weight: 700; cursor: pointer; text-align: center; }
                .tab.active { background: var(--primary); color: #062116; border-color: var(--primary); }
                label { display: block; font-size: 12px; font-weight: 600; margin-bottom: 6px; color: var(--muted); }
                input { width: 100%; padding: 12px 14px; border-radius: 12px; border: 1.5px solid var(--line); background: #0e1915; color: var(--ink); font-size: 15px; margin-bottom: 12px; outline: none; }
                input:focus { border-color: var(--primary); box-shadow: 0 0 0 3px rgba(28,224,151,0.18); }
                .btn { width: 100%; padding: 13px; border: 0; border-radius: 12px; background: var(--primary); color: #062116; font-weight: 800; font-size: 15px; cursor: pointer; }
                .btn-gold { background: var(--accent); color: #1f1700; }
                .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
                .pkg { border: 1px solid var(--line); border-radius: 12px; padding: 11px 12px; background: #0e1a15; }
                .pkg b { display: block; color: var(--primary); font-size: 13px; }
                .pkg .dur { font-size: 11px; color: var(--muted); margin: 3px 0; }
                .pkg .price { font-weight: 800; color: var(--accent); font-size: 14px; }
                .qr-box { margin-top: 12px; padding: 10px; border-radius: 10px; background: rgba(244,185,66,0.1); border: 1px solid rgba(244,185,66,0.35); color: #f6d586; font-size: 12px; }
                .footer { text-align: center; font-size: 11px; color: var(--muted); padding: 10px 4px 18px; }
                .row { display: flex; justify-content: space-between; padding: 9px 0; border-bottom: 1px solid var(--line); font-size: 13px; }
                .hidden { display: none; }
            """.trimIndent()

            "minimal_light" -> """
                :root { --primary: $p; --accent: $a; --bg: #f5f7f6; --card: #ffffff; --ink: #12211d; --muted: #5a6f69; --line: #dce5e2; }
                * { box-sizing: border-box; font-family: system-ui, -apple-system, sans-serif; }
                body { margin: 0; background: var(--bg); min-height: 100vh; color: var(--ink); padding: 18px; border-top: 5px solid var(--primary); }
                .wrap { max-width: 440px; margin: 0 auto; }
                .hero { color: var(--ink); text-align: left; padding: 12px 4px 16px; }
                .hero-badge { display: inline-block; padding: 3px 10px; border-radius: 6px; font-size: 11px; font-weight: 700; background: #e3f3f5; color: var(--primary); margin-bottom: 8px; }
                .hero h1 { margin: 0 0 4px; font-size: 24px; letter-spacing: -0.4px; color: var(--primary); }
                .hero p { margin: 0; color: var(--muted); font-size: 13px; }
                .card { background: var(--card); border: 1px solid var(--line); border-radius: 14px; padding: 18px; margin-bottom: 12px; }
                .tabs { display: flex; gap: 6px; margin-bottom: 14px; border-bottom: 1px solid var(--line); padding-bottom: 10px; }
                .tab { flex: 1; padding: 9px 6px; border-radius: 8px; border: 1px solid var(--line); background: #f8fbfa; color: var(--muted); font-size: 12px; font-weight: 700; cursor: pointer; text-align: center; }
                .tab.active { background: var(--primary); color: #fff; border-color: var(--primary); }
                label { display: block; font-size: 12px; font-weight: 600; margin-bottom: 6px; color: var(--muted); }
                input { width: 100%; padding: 12px 14px; border-radius: 10px; border: 1.5px solid var(--line); font-size: 15px; margin-bottom: 12px; outline: none; }
                input:focus { border-color: var(--primary); }
                .btn { width: 100%; padding: 13px; border: 0; border-radius: 10px; background: var(--primary); color: #fff; font-weight: 700; font-size: 15px; cursor: pointer; }
                .btn-gold { background: var(--accent); color: #fff; }
                .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 8px; }
                .pkg { border: 1px solid var(--line); border-radius: 10px; padding: 10px 12px; background: #fbfdfc; }
                .pkg b { display: block; color: var(--ink); font-size: 13px; }
                .pkg .dur { font-size: 11px; color: var(--muted); margin: 2px 0; }
                .pkg .price { font-weight: 800; color: var(--primary); font-size: 14px; }
                .qr-box { margin-top: 12px; padding: 10px; border-radius: 8px; background: #f1f7f7; border: 1px solid var(--line); font-size: 12px; color: var(--ink); }
                .footer { text-align: center; font-size: 11px; color: var(--muted); padding: 10px 4px 18px; }
                .row { display: flex; justify-content: space-between; padding: 8px 0; border-bottom: 1px solid var(--line); font-size: 13px; }
                .hidden { display: none; }
            """.trimIndent()

            else -> """
                :root { --primary: $p; --accent: $a; --bg: #f4f7f5; --ink: #0f241b; }
                * { box-sizing: border-box; font-family: system-ui, -apple-system, sans-serif; }
                body { margin: 0; background: linear-gradient(160deg, var(--primary) 0%, #063d27 42%, var(--bg) 42%); min-height: 100vh; color: var(--ink); padding: 18px; }
                .wrap { max-width: 440px; margin: 0 auto; }
                .hero { color: #fff; text-align: center; padding: 14px 8px 20px; }
                .hero-badge { display: inline-block; padding: 4px 12px; border-radius: 99px; font-size: 11px; font-weight: 700; background: rgba(255,255,255,0.18); color: #fff; margin-bottom: 8px; }
                .hero h1 { margin: 0 0 4px; font-size: 24px; letter-spacing: -0.3px; }
                .hero p { margin: 0; opacity: 0.92; font-size: 13px; }
                .card { background: #fff; border-radius: 18px; padding: 18px; margin-bottom: 14px; box-shadow: 0 10px 28px rgba(10, 40, 26, 0.12); }
                .tabs { display: flex; gap: 6px; margin-bottom: 14px; }
                .tab { flex: 1; padding: 9px 6px; border-radius: 10px; border: 1px solid #d7e2dc; background: #f4f7f5; font-size: 12px; font-weight: 700; cursor: pointer; text-align: center; }
                .tab.active { background: var(--primary); color: #fff; border-color: var(--primary); }
                label { display: block; font-size: 12px; font-weight: 600; margin-bottom: 6px; color: #365044; }
                input { width: 100%; padding: 12px 14px; border-radius: 12px; border: 1.5px solid #cfdcd5; font-size: 15px; margin-bottom: 12px; outline: none; }
                input:focus { border-color: var(--primary); }
                .btn { width: 100%; padding: 13px; border: 0; border-radius: 12px; background: var(--primary); color: #fff; font-weight: 700; font-size: 15px; cursor: pointer; }
                .btn-gold { background: var(--accent); color: #1f1700; }
                .grid { display: grid; grid-template-columns: 1fr 1fr; gap: 10px; }
                .pkg { border: 1px solid #dde6e1; border-radius: 12px; padding: 10px 12px; background: #f9fbfa; }
                .pkg b { display: block; color: var(--primary); font-size: 13px; }
                .pkg .dur { font-size: 11px; color: #546b60; margin: 2px 0; }
                .pkg .price { font-weight: 800; color: #8c6200; font-size: 14px; }
                .qr-box { margin-top: 12px; padding: 10px; border-radius: 10px; background: #fff9e8; border: 1px solid #f4d382; font-size: 12px; color: #4e3700; }
                .footer { text-align: center; font-size: 11px; color: #4f645b; padding: 10px 4px 18px; }
                .row { display: flex; justify-content: space-between; padding: 8px 0; border-bottom: 1px solid #eef2ef; font-size: 13px; }
                .hidden { display: none; }
            """.trimIndent()
        }
    }

    fun buildLoginHtml(cfg: PortalConfig): String {
        val pkgsHtml = cfg.packages.joinToString("\n") { p ->
            """<div class="pkg"><b>${esc(p.label)}</b><div class="dur">${esc(p.duration)}</div><div class="price">${esc(p.price)}</div></div>"""
        }
        val ticketTab = if (cfg.enableTicketMode) """<button type="button" class="tab active" onclick="showMode('ticket',this)">Ticket</button>""" else ""
        val userTab = if (cfg.enableUserPassMode) """<button type="button" class="tab${if (!cfg.enableTicketMode) " active" else ""}" onclick="showMode('member',this)">Identifiants</button>""" else ""
        val qrHint = if (cfg.enableQrMode) """<div class="qr-box">📷 <b>Connexion QR Code :</b> scannez le QR code de votre ticket (<code>http://${esc(cfg.dnsName)}/login?username=CODE&amp;password=CODE</code>).</div>""" else ""
        val initialMode = if (cfg.enableTicketMode) "ticket" else "member"

        return """
            <!DOCTYPE html>
            <html lang="fr">
            <head>
              <meta charset="utf-8">
              <meta name="viewport" content="width=device-width,initial-scale=1">
              <title>${esc(cfg.hotspotName)}</title>
              <link rel="stylesheet" href="style.css">
            </head>
            <body>
              <div class="wrap">
                <div class="hero">
                  <span class="hero-badge">Wi-Fi Zone • ${esc(cfg.dnsName)}</span>
                  <h1>${esc(cfg.hotspotName)}</h1>
                  <p>${esc(cfg.slogan)}</p>
                </div>
                <div class="card">
                  <div class="tabs">$ticketTab$userTab</div>
                  <form name="login" action="$(link-login-only)" method="post" onsubmit="return syncCreds()">
                    <input type="hidden" name="dst" value="$(link-orig)">
                    <input type="hidden" name="popup" value="true">
                    <div id="mode-ticket"${if (!cfg.enableTicketMode) " class=\"hidden\"" else ""}>
                      <label for="ticket">Code Ticket</label>
                      <input id="ticket" type="text" placeholder="Saisissez votre code ticket" autocomplete="off">
                    </div>
                    <div id="mode-member"${if (cfg.enableTicketMode) " class=\"hidden\"" else ""}>
                      <label for="username">Nom d’utilisateur</label>
                      <input id="username" name="username" type="text" placeholder="Utilisateur">
                      <label for="password">Mot de passe</label>
                      <input id="password" name="password" type="password" placeholder="Mot de passe">
                    </div>
                    <button class="btn" type="submit">Se connecter</button>
                  </form>
                  $qrHint
                </div>
                <div class="card">
                  <div style="font-weight:800;font-size:14px;margin-bottom:10px;">Nos Forfaits Wi-Fi</div>
                  <div class="grid">$pkgsHtml</div>
                </div>
                <div class="footer">
                  <b>${esc(cfg.ownerName)}</b> • Contact : ${esc(cfg.phone)}<br>
                  Propulsé par <b>AESOLTEC AFRIQUE</b> — AfroWebServ
                </div>
              </div>
              <script>
                var activeMode = '$initialMode';
                function showMode(m, el){
                  activeMode = m;
                  document.getElementById('mode-ticket').classList.toggle('hidden', m !== 'ticket');
                  document.getElementById('mode-member').classList.toggle('hidden', m !== 'member');
                  document.querySelectorAll('.tab').forEach(function(t){t.classList.remove('active');});
                  el.classList.add('active');
                }
                function syncCreds(){
                  if(activeMode === 'ticket'){
                    var code = document.getElementById('ticket').value.trim();
                    document.getElementById('username').value = code;
                    document.getElementById('password').value = code;
                  }
                  return true;
                }
              </script>
            </body>
            </html>
        """.trimIndent()
    }

    fun buildStatusHtml(cfg: PortalConfig): String = """
        <!DOCTYPE html>
        <html lang="fr">
        <head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Statut — ${esc(cfg.hotspotName)}</title><link rel="stylesheet" href="style.css"></head>
        <body><div class="wrap">
          <div class="hero">
            <span class="hero-badge">Session active</span>
            <h1>Connecté</h1>
            <p>${esc(cfg.hotspotName)}</p>
          </div>
          <div class="card">
            <div class="row"><span>Utilisateur</span><b>$(username)</b></div>
            <div class="row"><span>Adresse IP</span><b>$(ip)</b></div>
            <div class="row"><span>Temps écoulé</span><b>$(uptime)</b></div>
            <div class="row"><span>Temps restant</span><b>$(session-time-left)</b></div>
            <div class="row"><span>Données reçues / envoyées</span><b>$(bytes-out-nice) / $(bytes-in-nice)</b></div>
            <form action="$(link-logout)" method="post" style="margin-top:14px;">
              <button class="btn btn-gold" type="submit">Se déconnecter</button>
            </form>
          </div>
          <div class="footer">${esc(cfg.ownerName)} • ${esc(cfg.phone)}<br>AESOLTEC AFRIQUE</div>
        </div></body></html>
    """.trimIndent()

    fun buildLogoutHtml(cfg: PortalConfig): String = """
        <!DOCTYPE html>
        <html lang="fr">
        <head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Déconnecté — ${esc(cfg.hotspotName)}</title><link rel="stylesheet" href="style.css"></head>
        <body><div class="wrap">
          <div class="hero">
            <span class="hero-badge">À bientôt</span>
            <h1>Session terminée</h1>
            <p>Merci d’avoir utilisé ${esc(cfg.hotspotName)}</p>
          </div>
          <div class="card">
            <div class="row"><span>Compte</span><b>$(username)</b></div>
            <div class="row"><span>Durée de session</span><b>$(uptime)</b></div>
            <a class="btn" style="display:block;text-align:center;text-decoration:none;margin-top:14px;" href="$(link-login)">Se reconnecter</a>
          </div>
          <div class="footer">${esc(cfg.ownerName)} • ${esc(cfg.phone)}<br>AESOLTEC AFRIQUE</div>
        </div></body></html>
    """.trimIndent()

    fun generateVouchers(
        prefix: String,
        codeLength: Int,
        count: Int,
        samePassword: Boolean,
        profile: String,
        planLabel: String,
        price: String,
        limitUptime: String = "1d",
    ): List<VoucherEntry> {
        val cleanPrefix = prefix.trim().uppercase().replace(Regex("[^A-Z0-9-]"), "")
        val safeLen = codeLength.coerceIn(4, 12)
        val safeCount = count.coerceIn(1, 500)
        val seen = LinkedHashSet<String>(safeCount)
        val result = ArrayList<VoucherEntry>(safeCount)

        while (result.size < safeCount) {
            val suffix = buildRandomToken(safeLen)
            val code = if (cleanPrefix.isEmpty()) suffix else "$cleanPrefix$suffix"
            if (seen.add(code)) {
                val pass = if (samePassword) code else buildRandomToken(safeLen.coerceAtLeast(6))
                result.add(
                    VoucherEntry(
                        code = code,
                        password = pass,
                        profile = profile.ifBlank { "default" },
                        planLabel = planLabel.ifBlank { "Pass Wi-Fi" },
                        price = price.ifBlank { "300 FCFA" },
                        limitUptime = limitUptime.trim(),
                    )
                )
            }
        }
        return result
    }

    private fun buildRandomToken(length: Int): String = buildString(length) {
        repeat(length) {
            append(VOUCHER_CHARSET[secureRandom.nextInt(VOUCHER_CHARSET.length)])
        }
    }

    fun vouchersToCsv(vouchers: List<VoucherEntry>): String = buildString {
        appendLine("code,password,profile,forfait,prix,limite_temps")
        vouchers.forEach { v ->
            appendLine(
                "${csvEsc(v.code)},${csvEsc(v.password)},${csvEsc(v.profile)},${csvEsc(v.planLabel)},${csvEsc(v.price)},${csvEsc(v.limitUptime)}"
            )
        }
    }

    fun vouchersToRouterOsScript(
        vouchers: List<VoucherEntry>,
        dnsName: String,
        defaultLimitUptime: String,
    ): String = buildString {
        appendLine("# Script MikroTik RouterOS — Vouchers Hotspot générés par AfroWebServ (AESOLTEC AFRIQUE)")
        appendLine("# URL QR Code : http://$dnsName/login?username=CODE&password=CODE")
        appendLine("# Quantité : ${vouchers.size} ticket(s)")
        appendLine("/ip hotspot user")
        vouchers.forEach { v ->
            val limit = v.limitUptime.ifBlank { defaultLimitUptime }.trim()
            val limitPart = if (limit.isNotEmpty()) " limit-uptime=$limit" else ""
            val safeName = v.code.replace("\"", "")
            val safePass = v.password.replace("\"", "")
            val safeProf = v.profile.replace("\"", "")
            val safeComment = "AfroVoucher ${v.planLabel} ${v.price}".replace("\"", "")
            appendLine("add name=\"$safeName\" password=\"$safePass\" profile=\"$safeProf\"$limitPart comment=\"$safeComment\"")
        }
    }

    fun buildBatchTicketsHtml(
        cfg: PortalConfig,
        prefix: String,
        count: Int,
        perPage: Int,
        planLabel: String,
        planPrice: String,
        vouchers: List<VoucherEntry>? = null,
    ): String {
        val safePerPage = perPage.coerceIn(10, 60)
        val cols = if (safePerPage >= 40) 5 else 4
        val entries = if (!vouchers.isNullOrEmpty()) {
            vouchers
        } else {
            val safeCount = count.coerceIn(1, 500)
            (0 until safeCount).map { i ->
                VoucherEntry(
                    code = "$prefix${1000 + i}",
                    password = "$prefix${1000 + i}",
                    profile = "default",
                    planLabel = planLabel,
                    price = planPrice,
                )
            }
        }
        val pages = entries.chunked(safePerPage)
        val pagesHtml = pages.joinToString("\n") { slice ->
            val cards = slice.joinToString("\n") { v ->
                val passLine = if (v.password != v.code) {
                    """<div class="p">Pass : <b>${esc(v.password)}</b></div>"""
                } else ""
                """<div class="t"><div class="h">${esc(cfg.hotspotName)}</div><div class="c">${esc(v.code)}</div>$passLine<div class="m">${esc(v.planLabel)} • <b>${esc(v.price)}</b></div><div class="f">${esc(cfg.dnsName)}</div></div>"""
            }
            """<div class="page">$cards</div>"""
        }
        return """
            <!DOCTYPE html><html lang="fr"><head><meta charset="utf-8">
            <title>Impression Tickets — ${esc(cfg.hotspotName)}</title>
            <style>
              @page { size: A4; margin: 6mm; }
              body { font-family: system-ui, sans-serif; margin: 0; background: #fff; color: #0f241b; }
              .page { display: grid; grid-template-columns: repeat($cols, 1fr); gap: 3mm; page-break-after: always; padding: 2mm; }
              .t { border: 1px dashed #0a6844; border-radius: 5px; padding: 4px 5px; text-align: center; font-size: 9px; }
              .h { font-weight: 800; color: #0a6844; font-size: 8px; }
              .c { font-family: monospace; font-size: 11px; font-weight: 800; margin: 3px 0; background: #ecf8f2; border-radius: 3px; padding: 2px; }
              .p { font-family: monospace; font-size: 8px; color: #2d443a; margin-bottom: 2px; }
              .m { font-size: 8px; color: #4f645b; }
              .f { font-size: 7px; color: #8c6200; margin-top: 2px; }
            </style></head><body>$pagesHtml</body></html>
        """.trimIndent()
    }

    fun defaultWelcomeHtml(): String = """
        <!DOCTYPE html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>AfroWebServ — AESOLTEC AFRIQUE</title>
        <style>body{font-family:system-ui,sans-serif;background:#f4f7f5;color:#0f241b;padding:24px;margin:0}
        .card{background:#fff;border-radius:18px;padding:22px;max-width:480px;margin:24px auto;box-shadow:0 8px 24px rgba(0,0,0,.07)}
        h1{color:#0a6844;margin:0 0 8px}.badge{display:inline-block;background:#fff1cc;color:#8c6200;font-weight:700;font-size:12px;padding:4px 10px;border-radius:99px}</style></head>
        <body><div class="card"><span class="badge">Serveur local actif</span><h1>AfroWebServ</h1>
        <p>Votre serveur web HTTP statique embarqué fonctionne correctement sur votre téléphone Android.</p>
        <p style="font-size:13px;color:#4f645b">Modifiez ce fichier depuis <b>Sites locaux</b> dans AfroWebServ.</p>
        <hr style="border:0;border-top:1px solid #e4ece7;margin:16px 0">
        <small>AESOLTEC AFRIQUE</small></div></body></html>
    """.trimIndent()

    private fun csvEsc(s: String): String =
        if (s.contains(",") || s.contains("\"") || s.contains("\n")) {
            "\"" + s.replace("\"", "\"\"") + "\""
        } else s

    private fun esc(s: String) =
        s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")
}
