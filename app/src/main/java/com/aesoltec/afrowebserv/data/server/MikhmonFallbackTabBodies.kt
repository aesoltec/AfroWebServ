package com.aesoltec.afrowebserv.data.server

import com.aesoltec.afrowebserv.data.mikhmon.MikhmonSite
import com.aesoltec.afrowebserv.data.routeros.DhcpLease
import com.aesoltec.afrowebserv.data.routeros.HotspotActiveUser
import com.aesoltec.afrowebserv.data.routeros.HotspotServerInfo
import com.aesoltec.afrowebserv.data.routeros.HotspotUser
import com.aesoltec.afrowebserv.data.routeros.PppActiveItem
import com.aesoltec.afrowebserv.data.routeros.PppSecretItem
import com.aesoltec.afrowebserv.data.routeros.SystemResource
import com.aesoltec.afrowebserv.data.server.MikhmonFallbackRenderer.esc
import com.aesoltec.afrowebserv.data.server.MikhmonFallbackRenderer.urlEnc

/**
 * Pure HTML tab-body renderers for the embedded Mikhmon fallback UI.
 */
internal object MikhmonFallbackTabBodies {

    fun buildDashboardBody(
        site: MikhmonSite,
        res: SystemResource,
        servers: List<HotspotServerInfo>,
        usersCount: Int,
        activeCount: Int,
        leasesCount: Int,
        pppActiveCount: Int,
        profiles: List<String>
    ): String {
        val encId = urlEnc(site.id)
        val profileOptions = profiles.joinToString("") { "<option value='${esc(it)}'>${esc(it)}</option>" }
        val hsText = servers.firstOrNull()?.let { "${it.name} (${it.interfaceName})" } ?: "Aucun serveur Hotspot"
        return """
        <div class="statgrid">
          <div class="statbox"><small>Hotspot Actifs</small><b>$activeCount</b></div>
          <div class="statbox"><small>Tickets / Users</small><b>$usersCount</b></div>
          <div class="statbox"><small>Baux DHCP</small><b>$leasesCount</b></div>
          <div class="statbox"><small>PPPoE Actifs</small><b>$pppActiveCount</b></div>
        </div>

        <div class="r">
          <strong>Routeur : ${esc(res.boardName)} (${esc(res.version)})</strong>
          <small>CPU : ${res.cpuLoad}% · RAM libre : ${esc(res.freeMemory)} / ${esc(res.totalMemory)} · Uptime : ${esc(res.uptime)}</small>
          <small>Hotspot : ${esc(hsText)}</small>
        </div>

        <div class="c">
          <h3 style="margin-top:0">Création Rapide d'un Ticket</h3>
          <form method="post" action="/mikhmon?session=$encId&view=app&tab=users">
            <input type="hidden" name="action" value="add_user">
            <input name="name" placeholder="Code / Utilisateur (ex: wf4821)" required>
            <input name="password" placeholder="Mot de passe (vide = identique au code)">
            <select name="profile">$profileOptions</select>
            <input name="limit" placeholder="Validité (ex: 1h, 1d, 30d)" value="24h">
            <button type="submit">Créer sur le MikroTik</button>
          </form>
        </div>
        """.trimIndent()
    }

    fun buildUsersBody(site: MikhmonSite, users: List<HotspotUser>, profiles: List<String>): String {
        val encId = urlEnc(site.id)
        val profileOptions = profiles.joinToString("") { "<option value='${esc(it)}'>${esc(it)}</option>" }
        val rows = if (users.isEmpty()) {
            "<tr><td colspan='4'>Aucun utilisateur Hotspot trouvé.</td></tr>"
        } else {
            users.take(120).joinToString("") { u ->
                """
                <tr>
                  <td><b>${esc(u.name)}</b><br><small>${esc(u.comment)}</small></td>
                  <td>${esc(u.profile)}</td>
                  <td>${esc(u.uptimeLimit)}</td>
                  <td>
                    <form method="post" action="/mikhmon?session=$encId&view=app&tab=users" style="margin:0">
                      <input type="hidden" name="action" value="delete_user">
                      <input type="hidden" name="id" value="${esc(u.id)}">
                      <button type="submit" class="btn-sm" style="background:#c0392b">Suppr.</button>
                    </form>
                  </td>
                </tr>
                """.trimIndent()
            }
        }
        return """
        <div class="c">
          <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap">
            <h3 style="margin:0">Tickets Hotspot (${users.size})</h3>
            <a class="b btn-sm" href="/mikhmon?session=$encId&view=app&tab=print">Imprimer la planche</a>
          </div>
          <div style="overflow-x:auto;margin-top:8px">
            <table>
              <thead><tr><th>Code</th><th>Profil</th><th>Limite</th><th>Action</th></tr></thead>
              <tbody>$rows</tbody>
            </table>
          </div>
        </div>
        <div class="c">
          <h3 style="margin-top:0">Nouveau Ticket</h3>
          <form method="post" action="/mikhmon?session=$encId&view=app&tab=users">
            <input type="hidden" name="action" value="add_user">
            <input name="name" placeholder="Code / Login" required>
            <input name="password" placeholder="Mot de passe (optionnel)">
            <select name="profile">$profileOptions</select>
            <input name="limit" value="24h" placeholder="Limite uptime (ex: 24h)">
            <button type="submit">Ajouter</button>
          </form>
        </div>
        """.trimIndent()
    }

    fun buildGenerateBody(site: MikhmonSite, profiles: List<String>): String {
        val encId = urlEnc(site.id)
        val profileOptions = profiles.joinToString("") { "<option value='${esc(it)}'>${esc(it)}</option>" }
        return """
        <div class="c">
          <h3 style="margin-top:0">Générateur de Lot de Tickets Mikhmon</h3>
          <form method="post" action="/mikhmon?session=$encId&view=app&tab=print">
            <input type="hidden" name="action" value="generate_batch">
            <label>Quantité de tickets (1 - 100)</label>
            <input type="number" name="count" value="12" min="1" max="100" required>
            <label>Préfixe</label>
            <input name="prefix" value="wf" required>
            <label>Profil Hotspot</label>
            <select name="profile">$profileOptions</select>
            <label>Validité (limit-uptime)</label>
            <input name="limit" value="24h">
            <label>Tarif affiché sur le ticket</label>
            <input name="price" value="200 ${esc(site.currency)}">
            <label><input type="checkbox" name="push" value="1" checked> Enregistrer directement sur le routeur MikroTik</label>
            <button type="submit">Générer et Ouvrir la Planche d'Impression</button>
          </form>
        </div>
        """.trimIndent()
    }

    fun buildActiveBody(site: MikhmonSite, active: List<HotspotActiveUser>): String {
        val encId = urlEnc(site.id)
        val rows = if (active.isEmpty()) {
            "<tr><td colspan='4'>Aucun client Hotspot connecté actuellement.</td></tr>"
        } else {
            active.joinToString("") { a ->
                """
                <tr>
                  <td><b>${esc(a.user)}</b><br><small>${esc(a.macAddress)}</small></td>
                  <td>${esc(a.address)}<br><small>${esc(a.uptime)}</small></td>
                  <td>↓${esc(a.bytesIn)}<br>↑${esc(a.bytesOut)}</td>
                  <td>
                    <form method="post" action="/mikhmon?session=$encId&view=app&tab=active" style="margin:0">
                      <input type="hidden" name="action" value="kick_active">
                      <input type="hidden" name="id" value="${esc(a.id)}">
                      <button type="submit" class="btn-sm" style="background:#c0392b">Couper</button>
                    </form>
                  </td>
                </tr>
                """.trimIndent()
            }
        }
        return """
        <div class="c">
          <h3 style="margin-top:0">Clients Hotspot Actifs (${active.size})</h3>
          <div style="overflow-x:auto">
            <table>
              <thead><tr><th>Utilisateur</th><th>IP / Durée</th><th>Trafic</th><th>Action</th></tr></thead>
              <tbody>$rows</tbody>
            </table>
          </div>
        </div>
        """.trimIndent()
    }

    fun buildDhcpBody(leases: List<DhcpLease>): String {
        val rows = if (leases.isEmpty()) {
            "<tr><td colspan='3'>Aucun bail DHCP actif.</td></tr>"
        } else {
            leases.take(150).joinToString("") { l ->
                "<tr><td><b>${esc(l.hostName.ifEmpty { "Appareil" })}</b></td><td>${esc(l.address)}<br><small>${esc(l.macAddress)}</small></td><td>${esc(l.status)}</td></tr>"
            }
        }
        return """
        <div class="c">
          <h3 style="margin-top:0">Baux DHCP (${leases.size})</h3>
          <div style="overflow-x:auto">
            <table>
              <thead><tr><th>Hôte</th><th>IP / MAC</th><th>État</th></tr></thead>
              <tbody>$rows</tbody>
            </table>
          </div>
        </div>
        """.trimIndent()
    }

    fun buildPppBody(
        site: MikhmonSite,
        secrets: List<PppSecretItem>,
        active: List<PppActiveItem>
    ): String {
        val encId = urlEnc(site.id)
        val activeRows = if (active.isEmpty()) {
            "<tr><td colspan='4'>Aucune session PPPoE active.</td></tr>"
        } else {
            active.joinToString("") { a ->
                """
                <tr>
                  <td><b>${esc(a.name)}</b></td>
                  <td>${esc(a.address)}<br><small>${esc(a.callerId)}</small></td>
                  <td>${esc(a.uptime)}</td>
                  <td>
                    <form method="post" action="/mikhmon?session=$encId&view=app&tab=ppp" style="margin:0">
                      <input type="hidden" name="action" value="ppp_kick">
                      <input type="hidden" name="id" value="${esc(a.id)}">
                      <button type="submit" class="btn-sm" style="background:#c0392b">Couper</button>
                    </form>
                  </td>
                </tr>
                """.trimIndent()
            }
        }

        val secretRows = if (secrets.isEmpty()) {
            "<tr><td colspan='3'>Aucun compte PPP configuré.</td></tr>"
        } else {
            secrets.joinToString("") { s ->
                val nextDisable = if (s.disabled) "0" else "1"
                val btnLabel = if (s.disabled) "Activer" else "Suspendre"
                val btnBg = if (s.disabled) "#0B6E4F" else "#c98900"
                """
                <tr>
                  <td><b>${esc(s.name)}</b><br><small>${esc(s.service)} · ${esc(s.profile)}</small></td>
                  <td>${if (s.disabled) "Suspendu" else "Actif"}</td>
                  <td>
                    <form method="post" action="/mikhmon?session=$encId&view=app&tab=ppp" style="margin:0">
                      <input type="hidden" name="action" value="ppp_toggle">
                      <input type="hidden" name="id" value="${esc(s.id)}">
                      <input type="hidden" name="disable" value="$nextDisable">
                      <button type="submit" class="btn-sm" style="background:$btnBg">$btnLabel</button>
                    </form>
                  </td>
                </tr>
                """.trimIndent()
            }
        }

        return """
        <div class="c">
          <h3 style="margin-top:0">Sessions PPPoE Actives (${active.size})</h3>
          <div style="overflow-x:auto">
            <table><thead><tr><th>Client</th><th>IP / MAC</th><th>Durée</th><th>Action</th></tr></thead><tbody>$activeRows</tbody></table>
          </div>
        </div>
        <div class="c">
          <h3 style="margin-top:0">Comptes Clients PPP (${secrets.size})</h3>
          <div style="overflow-x:auto">
            <table><thead><tr><th>Compte</th><th>État</th><th>Action</th></tr></thead><tbody>$secretRows</tbody></table>
          </div>
        </div>
        """.trimIndent()
    }

    fun buildPrintBody(
        site: MikhmonSite,
        vouchers: List<HotspotUser>,
        priceLabel: String,
        fromBatch: Boolean
    ): String {
        val encId = urlEnc(site.id)
        val cards = if (vouchers.isEmpty()) {
            "<p>Aucun ticket disponible à imprimer. Utilisez l'onglet <b>Générer</b> pour créer un lot.</p>"
        } else {
            vouchers.joinToString("") { v ->
                """
                <div class="voucher">
                  <div class="vh"><span>${esc(site.hotspotName)}</span><span>${esc(priceLabel)}</span></div>
                  <div class="code">${esc(v.name)}</div>
                  <div style="display:flex;justify-content:space-between;font-size:11px;color:#556b62;margin-top:6px">
                    <span>Profil: ${esc(v.profile)}</span>
                    <span>Durée: ${esc(v.uptimeLimit.ifEmpty { "illimité" })}</span>
                  </div>
                  <div style="text-align:center;font-size:10px;color:#6b8077;margin-top:4px">Portail : http://${esc(site.dnsName)}</div>
                </div>
                """.trimIndent()
            }
        }
        val subtitle = if (fromBatch) {
            "Dernier lot généré (${vouchers.size} tickets)"
        } else {
            "Tickets existants du routeur (${vouchers.size})"
        }
        return """
        <div class="c no-print">
          <div style="display:flex;justify-content:space-between;align-items:center;gap:8px;flex-wrap:wrap">
            <div><h3 style="margin:0">Planche d'Impression Tickets</h3><small>$subtitle</small></div>
            <div style="display:flex;gap:8px">
              <a class="b btn-sm" style="background:#556b62" href="/mikhmon?session=$encId&view=app&tab=generate">Nouveau lot</a>
              <button type="button" class="btn-sm" onclick="window.print()">Imprimer PDF / Thermique</button>
            </div>
          </div>
        </div>
        <div class="voucher-grid">$cards</div>
        """.trimIndent()
    }

    fun buildOfflineBody(
        site: MikhmonSite,
        instanceLabel: String,
        tab: String,
        cache: GeneratedBatchCache?
    ): String {
        val encId = urlEnc(site.id)
        val encInst = urlEnc(instanceLabel)
        if (tab == "print" && cache != null) {
            return buildPrintBody(site, cache.vouchers, cache.priceLabel, fromBatch = true)
        }
        if (tab == "generate") {
            return buildGenerateBody(site, listOf("default"))
        }
        return """
        <div class="r">
          <h3 style="margin-top:0">Session « ${esc(site.name)} » · Routeur non joignable</h3>
          <p>La connexion API RouterOS vers <code>${esc(site.ip)}:${site.port}</code> (utilisateur <code>${esc(site.user)}</code>) a échoué.</p>
          <ul style="padding-left:18px;margin:8px 0">
            <li>Vérifiez la connexion Wi-Fi au routeur MikroTik.</li>
            <li>Activez <b>IP → Services → api (port ${site.port})</b> sur RouterOS.</li>
            <li>Ou modifiez l'adresse IP et les identifiants depuis la Liste des routeurs.</li>
          </ul>
          <a class="b" href="/mikhmon?session=$encId&view=app&tab=${urlEnc(tab)}&inst=$encInst">Réessayer la connexion</a>
          <a class="b" style="background:#3c8dbc" href="/$encInst/admin.php?id=sessions&edit=$encId">Modifier les paramètres de cette session</a>
          <a class="b" style="background:#c98900" href="/mikhmon?session=$encId&view=app&tab=generate&inst=$encInst">Générer des tickets hors ligne</a>
        </div>
        """.trimIndent()
    }
}
