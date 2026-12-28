/* Portail Hotspot — moteur partage par login/status/logout/error/alogin.
   Lit window.HOTSPOT_CONFIG definit dans config.js (le fichier a modifier).
   Aucune ressource externe : tout fonctionne avant l'authentification. */
(function () {
  "use strict";

  var cfg = window.HOTSPOT_CONFIG || {};
  var devise = cfg.devise || "FCFA";
  var proprietaire = cfg.proprietaire || {};
  var profils = cfg.profils || [];
  var passChoisi = null;

  function byId(id) { return document.getElementById(id); }
  function esc(s) {
    return String(s == null ? "" : s).replace(/[&<>"']/g, function (c) {
      return { "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" }[c];
    });
  }
  function fmtPrix(n) {
    var v = Number(n) || 0;
    return v.toLocaleString("fr-FR") + " " + devise;
  }
  function digits(s) { return String(s || "").replace(/[^0-9]/g, ""); }

  /* ---------- Textes et coordonnees du proprietaire (depuis config.js) ---------- */
  var textes = {
    nomWifi: cfg.nomWifi,
    nomHotspot: cfg.nomHotspot,
    slogan: cfg.slogan,
    dnsName: cfg.dnsName,
    adresseIp: cfg.adresseIp,
    messageAccueil: cfg.messageAccueil,
    aideVoucher: cfg.aideVoucher,
    aideUserpass: cfg.aideUserpass,
    aideQr: cfg.aideQr,
    piedDePage: cfg.piedDePage,
    proprietaireNom: proprietaire.nom,
    proprietaireVille: proprietaire.ville,
    texteEssaiGratuit: cfg.texteEssaiGratuit
  };

  function appliquerTextes() {
    var els = document.querySelectorAll("[data-hs]");
    Array.prototype.forEach.call(els, function (el) {
      var cle = el.getAttribute("data-hs");
      var val = textes[cle];
      if (val == null || val === "") return;
      if (el.tagName === "INPUT") { el.value = val; }
      else { el.textContent = val; }
    });

    // Ligne proprietaire : "Proprietaire : X — Ville" (cachee si vide)
    var ownerLine = byId("ownerLine");
    if (ownerLine) {
      var parties = [];
      if (proprietaire.nom) parties.push(proprietaire.nom);
      if (proprietaire.ville) parties.push(proprietaire.ville);
      if (parties.length) { ownerLine.textContent = parties.join(" — "); ownerLine.hidden = false; }
      else { ownerLine.hidden = true; }
    }

    // Blocs conditionnels : data-hs-if="telephone" etc. (caches si valeur vide)
    var conds = document.querySelectorAll("[data-hs-if]");
    Array.prototype.forEach.call(conds, function (el) {
      var cle = el.getAttribute("data-hs-if");
      el.hidden = !proprietaire[cle];
    });

    // Liens de contact : telephone / WhatsApp / email
    var tel = byId("lienTel");
    if (tel) {
      if (proprietaire.telephone) { tel.href = "tel:" + proprietaire.telephone.replace(/\s+/g, ""); tel.hidden = false; }
      else { tel.hidden = true; }
    }
    var wa = byId("lienWhatsapp");
    if (wa) {
      var num = digits(proprietaire.whatsapp);
      if (num) { wa.href = "https://wa.me/" + num; wa.hidden = false; }
      else { wa.hidden = true; }
    }
    var mail = byId("lienEmail");
    if (mail) {
      if (proprietaire.email) { mail.href = "mailto:" + proprietaire.email; mail.hidden = false; }
      else { mail.hidden = true; }
    }
    document.title = (cfg.nomHotspot || cfg.nomWifi || "Hotspot") + " — WiFi";
  }

  /* ---------- Tarifs des profils (depuis config.js) ---------- */
  function carteProfil(p, miniature) {
    var badge = p.badge ? '<span class="badge">' + esc(p.badge) + "</span>" : "";
    return '<button type="button" class="pcard' + (miniature ? " mini" : "") +
      '" data-profil="' + esc(p.id) + '">' + badge +
      '<span class="pnom">' + esc(p.nom) + "</span>" +
      '<span class="pduree">' + esc(p.dureeLabel || "") + "</span>" +
      '<span class="pprix">' + fmtPrix(p.prix) + "</span>" +
      (p.description ? '<span class="pdesc">' + esc(p.description) + "</span>" : "") +
      "</button>";
  }

  function rendreProfils() {
    var conteneurs = [
      { el: byId("profilsGrid"), mini: false },
      { el: byId("profilsMini"), mini: true }
    ];
    conteneurs.forEach(function (c) {
      if (!c.el) return;
      if (cfg.afficherProfils === false || !profils.length) {
        var sec = c.el.closest(".prices");
        if (sec) sec.hidden = true;
        return;
      }
      c.el.innerHTML = profils.map(function (p) { return carteProfil(p, c.mini); }).join("");
      var cartes = c.el.querySelectorAll("[data-profil]");
      Array.prototype.forEach.call(cartes, function (carte) {
        carte.addEventListener("click", function () { choisirProfil(carte.getAttribute("data-profil"), !c.mini); });
      });
    });
  }

  function profilParId(id) {
    for (var i = 0; i < profils.length; i++) { if (profils[i].id === id) return profils[i]; }
    return null;
  }

  function choisirProfil(id, defiler) {
    passChoisi = profilParId(id);
    var cartes = document.querySelectorAll("[data-profil]");
    Array.prototype.forEach.call(cartes, function (carte) {
      carte.classList.toggle("selected", carte.getAttribute("data-profil") === id);
    });
    var zone = byId("passChoisi");
    if (zone && passChoisi) {
      zone.textContent = "Pass choisi : " + passChoisi.nom + " — " + fmtPrix(passChoisi.prix) +
        " (" + (passChoisi.dureeLabel || "") + ")";
    }
    if (defiler) {
      var formZone = byId("zoneConnexion");
      if (formZone && formZone.scrollIntoView) formZone.scrollIntoView({ behavior: "smooth", block: "center" });
    }
  }

  /* ---------- Onglets voucher / utilisateur / QR Code ---------- */
  var modeActuel = "voucher";

  function setMode(mode) {
    modeActuel = mode;
    var boutons = document.querySelectorAll("[data-mode]");
    Array.prototype.forEach.call(boutons, function (b) {
      b.classList.toggle("active", b.getAttribute("data-mode") === mode);
    });
    var panneaux = document.querySelectorAll("[data-panel]");
    Array.prototype.forEach.call(panneaux, function (p) {
      p.hidden = p.getAttribute("data-panel") !== mode;
    });
    // "required" suit le panneau visible pour ne pas bloquer l'envoi des autres modes
    ["voucherCode", "f-user", "f-pass", "qrText"].forEach(function (id) {
      var el = byId(id);
      if (!el) return;
      var panneau = mode === "voucher" ? "voucher" : (mode === "qr" ? "qr" : "userpass");
      var dansCePanneau = el.closest("[data-panel]") && el.closest("[data-panel]").getAttribute("data-panel") === panneau;
      if (id === "qrText") { el.required = false; return; } // le QR est toujours optionnel au clavier
      el.required = !!dansCePanneau;
    });
  }

  function champsLogin() {
    return { user: byId("f-user"), pass: byId("f-pass") };
  }

  function syncVoucher() {
    var codeEl = byId("voucherCode");
    var f = champsLogin();
    if (codeEl && f.user && f.pass) {
      var code = codeEl.value.trim();       // voucher : username = password = code
      f.user.value = code;
      f.pass.value = code;
    }
  }

  function qrMessage(texte) {
    var el = byId("qrMsg");
    if (el) el.textContent = texte || "";
  }

  /* Lit un QR Code : lien Mikhmon (...?username=..&password=..) ou code simple. */
  function lireQr(texte) {
    var t = String(texte || "").trim();
    if (!t) { qrMessage("Collez d'abord le lien ou le code du QR Code."); return false; }
    var f = champsLogin();
    if (t.indexOf("username=") !== -1) {
      var requete = t.slice(t.indexOf("?") + 1).split("#")[0];
      var params = {};
      requete.split("&").forEach(function (couple) {
        var kv = couple.split("=");
        if (kv[0]) params[kv[0]] = decodeURIComponent(kv.slice(1).join("=") || "");
      });
      if (params.username && f.user && f.pass) {
        f.user.value = params.username;
        f.pass.value = params.password || "";
        qrMessage("QR lu : " + params.username + " — appuyez sur « Se connecter ».");
        return true;
      }
    }
    if (/^\S+$/.test(t)) {            // code voucher simple imprime sous le QR
      var codeEl = byId("voucherCode");
      if (codeEl) { codeEl.value = t; syncVoucher(); }
      qrMessage("Code voucher lu — appuyez sur « Se connecter ».");
      return true;
    }
    qrMessage("QR non reconnu : collez le lien complet du voucher.");
    return false;
  }

  function soumettre() {
    if (typeof window.doLogin === "function") { window.doLogin(); return; }  // CHAP MikroTik
    var form = document.forms && document.forms.login;
    if (!form) return;
    if (form.requestSubmit) form.requestSubmit(); else form.submit();
  }

  /* ---------- Scanner QR Code avec la camera (si le navigateur le permet) ---------- */
  var fluxVideo = null;
  function arreterScan() {
    if (fluxVideo) { fluxVideo.getTracks().forEach(function (p) { p.stop(); }); fluxVideo = null; }
    var v = byId("qrVideo"); if (v) v.hidden = true;
    var stop = byId("btnScanStop"); if (stop) stop.hidden = true;
  }
  function demarrerScan() {
    var video = byId("qrVideo");
    if (!window.BarcodeDetector || !navigator.mediaDevices || !navigator.mediaDevices.getUserMedia || !video) {
      qrMessage("Scan camera non disponible ici : scannez le QR avec l'appareil photo du telephone (le lien ouvrira cette page), ou collez le lien ci-dessus.");
      return;
    }
    navigator.mediaDevices.getUserMedia({ video: { facingMode: "environment" } }).then(function (flux) {
      fluxVideo = flux;
      video.srcObject = flux; video.hidden = false;
      var stop = byId("btnScanStop"); if (stop) stop.hidden = false;
      video.play();
      var detecteur = new window.BarcodeDetector({ formats: ["qr_code"] });
      (function boucle() {
        if (!fluxVideo) return;
        detecteur.detect(video).then(function (codes) {
          if (codes && codes.length) {
            var brut = codes[0].rawValue || "";
            var zone = byId("qrText"); if (zone) zone.value = brut;
            if (lireQr(brut)) { arreterScan(); setTimeout(soumettre, 500); }
          } else { setTimeout(boucle, 350); }
        }).catch(function () { setTimeout(boucle, 350); });
      })();
    }).catch(function () {
      qrMessage("Camera refusee ou indisponible : collez le lien du QR Code ci-dessus.");
    });
  }

  /* ---------- Initialisation ---------- */
  function init() {
    appliquerTextes();
    rendreProfils();

    // Cacher les onglets retires dans config.js (modesActifs)
    var actifs = cfg.modesActifs || ["voucher", "userpass", "qr"];
    var boutons = document.querySelectorAll("[data-mode]");
    Array.prototype.forEach.call(boutons, function (b) {
      if (actifs.indexOf(b.getAttribute("data-mode")) === -1) b.hidden = true;
    });
    var defaut = actifs.indexOf(cfg.modeDefaut) !== -1 ? cfg.modeDefaut : actifs[0];
    if (defaut) setMode(defaut);
    Array.prototype.forEach.call(boutons, function (b) {
      b.addEventListener("click", function () { setMode(b.getAttribute("data-mode")); });
    });

    // Voucher : chaque frappe duplique le code dans username + password
    var codeEl = byId("voucherCode");
    if (codeEl) codeEl.addEventListener("input", syncVoucher);

    // QR : bouton "Utiliser ce QR Code" + bouton scanner
    var btnApply = byId("btnQrApply");
    if (btnApply) btnApply.addEventListener("click", function () {
      var zone = byId("qrText");
      if (zone && lireQr(zone.value)) setTimeout(soumettre, 400);
    });
    var btnScan = byId("btnScan");
    if (btnScan) btnScan.addEventListener("click", demarrerScan);
    var btnStop = byId("btnScanStop");
    if (btnStop) btnStop.addEventListener("click", arreterScan);

    // QR scanne par l'appareil photo : ?username=..&password=.. dans l'URL
    try {
      var params = new URLSearchParams(window.location.search);
      var u = params.get("username"), p = params.get("password");
      var f = champsLogin();
      if (u && f.user) f.user.value = u;
      if (p && f.pass) f.pass.value = p;
      if (u && p && cfg.autoLoginQr !== false) {
        qrMessage("QR Code lu (" + u + ") : connexion en cours...");
        setMode("qr");
        setTimeout(soumettre, 700);
      } else if (u) {
        setMode("userpass");
      }
    } catch (e) { /* URLSearchParams absent : ignore */ }

    // Garde le voucher synchronise meme si un champ est rempli par le navigateur
    var form = document.forms && document.forms.login;
    if (form) {
      form.addEventListener("submit", function () {
        if (modeActuel === "voucher") syncVoucher();
      });
    }
  }

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", init);
  } else { init(); }
})();
