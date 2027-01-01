package com.aesoltec.afrowebserv.data.server

import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.HotspotUser
import java.io.File
import java.net.URLEncoder
import java.util.Locale

internal data class GeneratedBatchCache(
    val priceLabel: String,
    val vouchers: List<HotspotUser>
)

internal data class MikhmonThemePalette(
    val id: String,
    val label: String,
    val bg: String,
    val surface: String,
    val cardBorder: String,
    val text: String,
    val muted: String,
    val navBg: String,
    val accent: String
)

/**
 * Pure HTML view renderers for the embedded Kotlin fallback server
 * when native `libphp.so` is unavailable.
 */
internal object MikhmonFallbackRenderer {
    val THEMES = listOf(
        MikhmonThemePalette("dark", "Dark", "#25292d", "#2e3338", "#3d444b", "#f1f3f5", "#adb5bd", "#1d2124", "#00a65a"),
        MikhmonThemePalette("blue", "Blue", "#ecf0f5", "#ffffff", "#d2d6de", "#222d32", "#6c757d", "#3c8dbc", "#367fa9"),
        MikhmonThemePalette("green", "Green", "#f1f6f3", "#ffffff", "#d6e4dc", "#143025", "#5c756b", "#0B6E4F", "#17a673"),
        MikhmonThemePalette("light", "Light", "#f4f6f9", "#ffffff", "#dee2e6", "#212529", "#6c757d", "#343a40", "#007bff"),
        MikhmonThemePalette("pink", "Pink", "#fdf4f7", "#ffffff", "#f1d3de", "#381825", "#8a6070", "#d81b60", "#ad1457")
    )

    fun esc(s: String): String = s
        .replace("&", "&amp;")
        .replace("<", "&lt;")
        .replace(">", "&gt;")
        .replace("\"", "&quot;")
        .replace("'", "&#39;")

    fun urlEnc(s: String): String = URLEncoder.encode(s, "UTF-8")

    fun slugify(s: String): String = s
        .lowercase(Locale.ROOT)
        .replace(Regex("[^a-z0-9]+"), "_")
        .trim('_')

    fun renderLanProtectedHtml(): String =
        """<!doctype html><html lang="fr"><head><meta charset="utf-8"><title>Accès LAN protégé</title></head><body style="font-family:sans-serif;padding:24px;"><h2>Accès LAN protégé</h2><p>Ajoutez <code>?token=&lt;jeton&gt;</code> (visible dans AfroWebServ &rarr; Serveur Web) pour accéder à cette ressource depuis le Wi-Fi.</p></body></html>"""

    fun renderHubHtml(
        statusVal: LocalServerStatus,
        sites: List<MikhmonSite>,
        htdocsFolders: List<String>
    ): String {
        val sitesHtml = sites.joinToString("\n") { site ->
            val encId = urlEnc(site.id)
            """
            <div class="c">
              <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap">
                <div>
                  <strong style="font-size:17px">${esc(site.name)}</strong>
                  <small>${esc(site.ip)}:${site.port} · ${esc(site.hotspotName)} (${esc(site.dnsName)})</small>
                </div>
                <span style="background:#e6f4ee;color:#0B6E4F;padding:4px 10px;border-radius:999px;font-size:12px;font-weight:700">${esc(site.currency)}</span>
              </div>
              <div style="display:grid;grid-template-columns:1fr 1fr;gap:8px;margin-top:10px">
                <a class="b" href="/$encId/admin.php?id=sessions">Liste des routeurs</a>
                <a class="b" style="background:linear-gradient(135deg,#c98900,#F2A900)" href="/mikhmon?session=$encId&view=app&tab=dashboard">Ouvrir Session</a>
              </div>
            </div>
            """.trimIndent()
        }

        val foldersHtml = if (htdocsFolders.isNotEmpty()) {
            val links = htdocsFolders.joinToString("") { f ->
                "<a class='b' style='background:#334e43' href='/${urlEnc(f)}/'>htdocs/${esc(f)}/</a>"
            }
            "<div class='c'><h3>Dossiers Web (htdocs)</h3>$links</div>"
        } else ""

        return """
        <!doctype html>
        <html lang="fr">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width,initial-scale=1">
          <title>AfroWebServ · ${statusVal.baseUrl}</title>
          <link rel="stylesheet" href="/afro.css">
          <style>
            .hero{background:linear-gradient(135deg,#074d37,#0B6E4F,#17a673);color:#fff;padding:18px;border-radius:20px;margin-bottom:14px}
            .pill{display:inline-block;background:rgba(255,255,255,.18);padding:5px 12px;border-radius:999px;font-size:12px;font-weight:700;margin-top:8px}
          </style>
        </head>
        <body>
          <div class="hero">
            <div style="display:flex;align-items:center;gap:12px">
              <img src="/logo.png" alt="AfroWebServ" style="width:44px;height:44px;border-radius:12px;background:#fff;padding:4px">
              <div>
                <h2 style="margin:0;color:#fff;font-size:21px">AfroWebServ · Serveur Web</h2>
                <div style="opacity:.9;font-size:13px">${esc(statusVal.baseUrl)} · ${if (statusVal.lanUrl != null) "LAN : ${esc(statusVal.lanUrl!!)}" else "Mode Local"}</div>
              </div>
            </div>
            <div class="pill">● Serveur actif · ${statusVal.requestsServed} requête(s)</div>
          </div>

          <h3>Instances Mikhmon</h3>
          $sitesHtml
          $foldersHtml
        </body>
        </html>
        """.trimIndent()
    }

    fun renderAdminSessionsHtml(
        sites: List<MikhmonSite>,
        adminUser: String,
        instanceLabel: String,
        theme: MikhmonThemePalette,
        lang: String,
        msg: String?,
        isErr: Boolean,
        editTarget: MikhmonSite?,
        showAddForm: Boolean
    ): String {
        val encInstance = urlEnc(instanceLabel)
        val cardColors = listOf("#f39c12", "#00c0ef", "#605ca8", "#6c757d", "#00a65a", "#dd4b39")
        val routerCardsHtml = sites.mapIndexed { idx, s ->
            val bg = cardColors[idx % cardColors.size]
            val encSiteId = urlEnc(s.id)
            """
            <div class="router-box" style="background:$bg">
              <div class="rb-icon">☰</div>
              <div class="rb-body">
                <div class="rb-line">${if (lang == "en") "Hotspot name" else "Nom du hotspot"} : <b>${esc(s.hotspotName)}</b></div>
                <div class="rb-line">${if (lang == "en") "Session Name" else "Nom de la session"} : <b>${esc(s.name)}</b></div>
                <div class="rb-sub">${esc(s.ip)}:${s.port} · ${esc(s.dnsName)}</div>
                <div class="rb-actions">
                  <a href="/mikhmon?session=$encSiteId&view=app&tab=dashboard&inst=$encInstance">↗ ${if (lang == "en") "Open" else "Ouvrir"}</a>
                  <a href="/$encInstance/admin.php?id=sessions&edit=$encSiteId">✎ ${if (lang == "en") "Edit" else "Modifier"}</a>
                  <form method="post" action="/$encInstance/admin.php?id=sessions" style="display:inline;margin:0" onsubmit="return confirm('Supprimer ${esc(s.name)} ?')">
                    <input type="hidden" name="action" value="delete_session">
                    <input type="hidden" name="id" value="${esc(s.id)}">
                    <button type="submit" class="rb-del">✕ ${if (lang == "en") "Delete" else "Supprimer"}</button>
                  </form>
                </div>
              </div>
            </div>
            """.trimIndent()
        }.joinToString("\n")

        val themeOptions = THEMES.joinToString("") { t ->
            val sel = if (t.id == theme.id) " selected" else ""
            "<option value='${t.id}'$sel>${t.label}</option>"
        }

        val editModalHtml = if (editTarget != null || showAddForm) {
            val formSite = editTarget ?: MikhmonSite(
                id = "site_${System.currentTimeMillis()}",
                name = "",
                ip = "",
                port = 8728,
                user = "admin",
                pass = "",
                hotspotName = "AES WIFI ZONE",
                dnsName = "wifi.zone",
                currency = "FCFA"
            )
            val title = if (editTarget != null) "Modifier : ${esc(formSite.name)}" else "Ajouter un routeur MikroTik"
            """
            <div class="panel">
              <div class="panel-head"><span>✎ $title</span><a href="/$encInstance/admin.php?id=sessions" style="color:${theme.muted};text-decoration:none">✕ Fermer</a></div>
              <form method="post" action="/$encInstance/admin.php?id=sessions" class="form-grid">
                <input type="hidden" name="action" value="save_session">
                <input type="hidden" name="id" value="${esc(formSite.id)}">
                <label>Nom de la session<input name="name" value="${esc(formSite.name)}" placeholder="ex: AES-Technologie" required></label>
                <label>Nom du hotspot<input name="hotspot" value="${esc(formSite.hotspotName)}" placeholder="ex: AES WIFI ZONE" required></label>
                <label>IP ou hôte MikroTik (API)<input name="ip" value="${esc(formSite.ip)}" placeholder="IP dynamique ou hôte du routeur" required></label>
                <label>Port API<input name="port" type="number" value="${formSite.port}" required></label>
                <label>Utilisateur API<input name="user" value="${esc(formSite.user)}" required></label>
                <label>Mot de passe API<input name="pass" type="password" placeholder="${if (editTarget != null) "Laisser vide pour conserver" else "Mot de passe routeur"}"></label>
                <label>DNS Portail<input name="dns" value="${esc(formSite.dnsName)}"></label>
                <label>Devise<input name="currency" value="${esc(formSite.currency)}"></label>
                <button type="submit" class="btn-primary">Enregistrer la session</button>
              </form>
            </div>
            """.trimIndent()
        } else ""

        val alertHtml = if (!msg.isNullOrBlank()) {
            val bg = if (isErr) "#c0392b" else "#00a65a"
            "<div style='background:$bg;color:#fff;padding:10px 14px;border-radius:10px;margin-bottom:12px;font-weight:600'>${esc(msg)}</div>"
        } else ""

        return """
        <!doctype html>
        <html lang="$lang">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width,initial-scale=1">
          <title>${esc(instanceLabel)} · Paramètres administrateur</title>
          <style>
            *{box-sizing:border-box}
            body{margin:0;font-family:system-ui,-apple-system,sans-serif;background:${theme.bg};color:${theme.text};font-size:14px}
            .mikh-nav{background:${theme.navBg};color:#fff;padding:10px 14px;display:flex;align-items:center;justify-content:space-between;gap:8px;flex-wrap:wrap}
            .mikh-nav-left{display:flex;align-items:center;gap:10px;font-weight:700}
            .mikh-nav-right{display:flex;align-items:center;gap:8px;flex-wrap:wrap}
            .mikh-nav select,.mikh-nav a{background:transparent;color:#fff;border:1px solid rgba(255,255,255,.22);border-radius:6px;padding:5px 8px;font-size:12px;text-decoration:none}
            .mikh-nav option{color:#111}
            .wrap{padding:14px;max-width:900px;margin:auto}
            .panel{background:${theme.surface};border:1px solid ${theme.cardBorder};border-radius:10px;margin-bottom:14px;overflow:hidden}
            .panel-head{padding:12px 14px;border-bottom:1px solid ${theme.cardBorder};display:flex;justify-content:space-between;align-items:center;font-weight:700}
            .panel-body{padding:14px}
            .router-box{display:flex;align-items:center;gap:14px;padding:14px 16px;border-radius:8px;color:#fff;margin-bottom:12px;box-shadow:0 3px 10px rgba(0,0,0,.18)}
            .rb-icon{font-size:32px;opacity:.92;padding:6px 10px;background:rgba(0,0,0,.14);border-radius:8px}
            .rb-body{flex:1;min-width:0}
            .rb-line{font-size:14px;line-height:1.4;word-break:break-word}
            .rb-sub{font-size:11px;opacity:.88;font-family:monospace;margin-top:2px}
            .rb-actions{display:flex;flex-wrap:wrap;gap:12px;margin-top:8px;align-items:center}
            .rb-actions a,.rb-del{color:#fff;text-decoration:none;font-weight:700;font-size:13px;background:rgba(0,0,0,.16);padding:5px 10px;border-radius:6px;border:0;cursor:pointer}
            .form-grid{padding:14px;display:grid;grid-template-columns:1fr;gap:10px}
            label{display:flex;flex-direction:column;gap:4px;font-size:12px;color:${theme.muted};font-weight:600}
            input,select{padding:10px;border-radius:8px;border:1px solid ${theme.cardBorder};background:${theme.bg};color:${theme.text};font-size:14px}
            .btn-primary{background:${theme.accent};color:#fff;border:0;border-radius:8px;padding:11px;font-weight:700;font-size:14px;cursor:pointer}
            details summary{cursor:pointer;list-style:none}
          </style>
        </head>
        <body>
          <div class="mikh-nav">
            <div class="mikh-nav-left">
              <span>☰</span>
              <span>${esc(instanceLabel)}</span>
            </div>
            <div class="mikh-nav-right">
              <form method="get" action="/$encInstance/admin.php" style="margin:0;display:inline">
                <input type="hidden" name="id" value="sessions">
                <select name="lang" onchange="this.form.submit()">
                  <option value="fr"${if (lang == "fr") " selected" else ""}>Langue : FR</option>
                  <option value="en"${if (lang == "en") " selected" else ""}>Language : EN</option>
                </select>
              </form>
              <form method="get" action="/$encInstance/admin.php" style="margin:0;display:inline">
                <input type="hidden" name="id" value="sessions">
                <select name="theme" onchange="this.form.submit()">$themeOptions</select>
              </form>
              <a href="/">← 127.0.0.1</a>
            </div>
          </div>

          <div class="wrap">
            $alertHtml

            <details class="panel">
              <summary class="panel-head">
                <span>⚙ ${if (lang == "en") "Admin Settings" else "Paramètres administrateur"}</span>
                <span style="font-size:12px;color:${theme.muted}">↻</span>
              </summary>
              <form method="post" action="/$encInstance/admin.php?id=sessions" class="form-grid">
                <input type="hidden" name="action" value="save_admin">
                <label>Nom d'utilisateur Mikhmon<input name="admin_user" value="${esc(adminUser)}"></label>
                <label>Nouveau mot de passe Mikhmon (remplace 1234)<input name="admin_pass" type="password" placeholder="••••"></label>
                <button type="submit" class="btn-primary">Enregistrer l'accès admin</button>
              </form>
            </details>

            $editModalHtml

            <div class="panel">
              <div class="panel-head">
                <span>☷ ${if (lang == "en") "Router List" else "Liste des routeurs"} (${sites.size})</span>
                <a href="/$encInstance/admin.php?id=sessions&add=1" class="btn-primary" style="text-decoration:none;padding:6px 10px;font-size:12px">+ Ajouter</a>
              </div>
              <div class="panel-body">
                $routerCardsHtml
              </div>
            </div>
          </div>
        </body>
        </html>
        """.trimIndent()
    }

    fun renderMikhmonPage(
        site: MikhmonSite,
        allSites: List<MikhmonSite>,
        instanceLabel: String,
        tab: String,
        theme: MikhmonThemePalette,
        lang: String,
        isConnected: Boolean,
        bannerMessage: String?,
        bannerIsError: Boolean,
        bodyHtml: String,
        identity: String = site.name,
        latencyMs: Long = 0L
    ): String {
        val encId = urlEnc(site.id)
        val encInst = urlEnc(instanceLabel)
        val siteOptions = allSites.joinToString("") { s ->
            val sel = if (s.id == site.id) " selected" else ""
            "<option value='${esc(s.id)}'$sel>${esc(s.name)} (${esc(s.ip)})</option>"
        }
        val tabs = listOf(
            "dashboard" to "Dashboard",
            "users" to "Tickets",
            "generate" to "Générer",
            "active" to "Actifs",
            "dhcp" to "DHCP",
            "ppp" to "PPPoE",
            "print" to "Imprimer"
        )
        val navHtml = tabs.joinToString("") { (key, label) ->
            val activeCls = if (tab == key) {
                "background:${theme.accent};color:#fff;border-color:${theme.accent}"
            } else {
                "background:${theme.surface};color:${theme.text};border-color:${theme.cardBorder}"
            }
            "<a href='/mikhmon?session=$encId&view=app&tab=$key&inst=$encInst' style='text-decoration:none;padding:8px 12px;border-radius:10px;border:1px solid;font-weight:600;font-size:13px;white-space:nowrap;$activeCls'>$label</a>"
        }

        val bannerHtml = if (!bannerMessage.isNullOrBlank()) {
            val bg = if (bannerIsError) "#fdecea" else "#e6f4ee"
            val fg = if (bannerIsError) "#b71c1c" else "#0B6E4F"
            "<div class='c' style='background:$bg;border-color:$fg;color:$fg;font-weight:600'>${esc(bannerMessage)}</div>"
        } else ""

        val statusBadge = if (isConnected) {
            "<span style='background:#00a65a;color:#fff;padding:4px 10px;border-radius:999px;font-size:11px;font-weight:700'>● En ligne · ${latencyMs} ms</span>"
        } else {
            "<span style='background:#dd4b39;color:#fff;padding:4px 10px;border-radius:999px;font-size:11px;font-weight:700'>● Hors ligne · ${esc(site.ip)}:${site.port}</span>"
        }

        return """
        <!doctype html>
        <html lang="$lang">
        <head>
          <meta charset="utf-8">
          <meta name="viewport" content="width=device-width,initial-scale=1">
          <title>Mikhmon · ${esc(site.name)}</title>
          <link rel="stylesheet" href="/afro.css">
          <style>
            body{background:${theme.bg};color:${theme.text};padding:0}
            .mikh-bar{background:${theme.navBg};color:#fff;padding:10px 14px;display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap}
            .mikh-bar a{color:#fff;text-decoration:none;font-size:12px;font-weight:700;background:rgba(255,255,255,.14);padding:5px 9px;border-radius:6px}
            .content-wrap{padding:12px;max-width:960px;margin:auto}
            .c,.r,.statbox{background:${theme.surface};border-color:${theme.cardBorder};color:${theme.text}}
            .navstrip{display:flex;gap:6px;overflow-x:auto;padding-bottom:6px;margin-bottom:8px}
            table{width:100%;border-collapse:collapse;font-size:13px}
            th,td{padding:8px 6px;border-bottom:1px solid ${theme.cardBorder};text-align:left;word-break:break-word}
            th{color:${theme.muted};font-size:11px;text-transform:uppercase}
            .statgrid{display:grid;grid-template-columns:repeat(2,1fr);gap:8px;margin:10px 0}
            .statbox{border:1px solid ${theme.cardBorder};border-radius:14px;padding:12px}
            .statbox b{display:block;font-size:22px;color:${theme.accent}}
            .voucher-grid{display:grid;grid-template-columns:repeat(auto-fill,minmax(175px,1fr));gap:10px}
            .voucher{border:1.5px dashed #0B6E4F;border-radius:12px;padding:10px;background:#fff;color:#143025;page-break-inside:avoid}
            .voucher .vh{display:flex;justify-content:space-between;font-size:11px;font-weight:700;color:#0B6E4F;border-bottom:1px solid #e6efea;padding-bottom:4px;margin-bottom:6px}
            .voucher .code{font-family:monospace;font-size:18px;font-weight:800;letter-spacing:1px;text-align:center;padding:6px;background:#f4f8f6;border-radius:8px}
            .btn-sm{padding:6px 10px;font-size:12px;border-radius:10px;width:auto;display:inline-block;margin:0}
            @media print { .no-print{display:none!important} body{background:#fff;padding:4px} }
          </style>
        </head>
        <body>
          <div class="no-print">
            <div class="mikh-bar">
              <div style="display:flex;align-items:center;gap:8px">
                <a href="/$encInst/admin.php?id=sessions">← Liste des routeurs</a>
                <strong style="font-size:15px">${esc(identity)}</strong>
              </div>
              $statusBadge
            </div>
          </div>

          <div class="content-wrap">
            <div class="no-print">
              <form method="get" action="/mikhmon" style="margin-bottom:8px">
                <input type="hidden" name="view" value="app">
                <input type="hidden" name="tab" value="${esc(tab)}">
                <input type="hidden" name="inst" value="${esc(instanceLabel)}">
                <select name="session" onchange="this.form.submit()">$siteOptions</select>
              </form>
              <div class="navstrip">$navHtml</div>
            </div>

            $bannerHtml
            $bodyHtml
          </div>
        </body>
        </html>
        """.trimIndent()
    }

    fun renderDirectoryListingHtml(relDir: String, dir: File, theme: MikhmonThemePalette): String {
        val items = dir.listFiles()?.sortedBy { it.name.lowercase(Locale.ROOT) }?.joinToString("") { f ->
            val icon = if (f.isDirectory) "📁" else "📄"
            val href = "/${urlEnc(relDir)}/${urlEnc(f.name)}${if (f.isDirectory) "/" else ""}"
            "<li><a href='$href'>$icon ${esc(f.name)}</a> <small>(${if (f.isDirectory) "dossier" else "${f.length()} o"})</small></li>"
        } ?: "<li>Dossier vide</li>"
        return """
        <!doctype html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Index of /${esc(relDir)}</title>
        <style>body{font-family:system-ui,sans-serif;background:${theme.bg};color:${theme.text};padding:16px}a{color:${theme.accent};text-decoration:none}li{padding:6px 0;border-bottom:1px solid ${theme.cardBorder}}</style>
        </head><body><h2>Index de /${esc(relDir)}</h2><p><a href="/">← Retour accueil serveur</a></p><ul>$items</ul></body></html>
        """.trimIndent()
    }

    fun renderPhpNoticeHtml(path: String, instanceLabel: String, theme: MikhmonThemePalette): String {
        val encInst = urlEnc(instanceLabel)
        return """
        <!doctype html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <title>Script PHP · ${esc(path)}</title>
        <style>body{font-family:system-ui,sans-serif;background:${theme.bg};color:${theme.text};padding:16px}.card{background:${theme.surface};border:1px solid ${theme.cardBorder};border-radius:14px;padding:16px;max-width:600px;margin:auto}a.btn{display:block;text-align:center;background:#0B6E4F;color:#fff;padding:12px;border-radius:10px;text-decoration:none;font-weight:700;margin-top:10px}</style>
        </head><body><div class="card"><h2>Script PHP personnalisé</h2>
        <p>Le fichier <code>${esc(path)}</code> est présent dans <code>htdocs</code>, mais aucun binaire natif <code>libphp.so</code> n'est embarqué dans cet APK pour exécuter des scripts PHP arbitraires.</p>
        <p>Les interfaces Mikhmon intégrées (sessions, hotspot, tickets, PPPoE, DHCP) fonctionnent néanmoins nativement via le serveur embarqué :</p>
        <a class="btn" href="/$encInst/admin.php?id=sessions">Ouvrir Mikhmon (${esc(instanceLabel)})</a>
        <a class="btn" style="background:#3c8dbc" href="/">Accueil serveur 127.0.0.1</a></div></body></html>
        """.trimIndent()
    }

    fun renderNotFoundHtml(path: String): String =
        """
        <!doctype html><html lang="fr"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
        <link rel="stylesheet" href="/afro.css"><title>404 · AfroWebServ</title></head>
        <body><div class="r"><h2>Page introuvable (404)</h2><p>La ressource <code>${esc(path)}</code> n'existe pas sur 127.0.0.1.</p>
        <a class="b" href="/">Retour à l'accueil serveur</a></div></body></html>
        """.trimIndent()
}
