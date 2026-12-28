/* ============================================================================
   CONFIGURATION DU PORTAIL HOTSPOT  —  C'EST LE SEUL FICHIER A MODIFIER
   ----------------------------------------------------------------------------
   Nom du WiFi, informations du propriétaire, tarifs des profils, textes :
   tout se change ici, puis rechargez la page (aucune autre modification).
   Le fichier config.json contient exactement les mêmes valeurs (copie pour
   vos autres outils). En cas de doute, c'est ce config.js qui est lu par
   les pages HTML du portail.

   SECURITE : ne mettez JAMAIS de mot de passe routeur / hotspot dans ce
   fichier : il est téléchargeable par les clients du portail.
   ============================================================================ */
window.HOTSPOT_CONFIG = {

  /* ---- Nom du WiFi / du hotspot ------------------------------------------ */
  nomWifi:     "zone1",                 // SSID affiche sur le portail
  nomHotspot:  "ZONE1 WIFI ZONE",       // Titre affiche en haut des pages
  slogan:      "Internet rapide et illimite selon votre pass",
  dnsName:     "zone.wifi",             // Nom DNS du hotspot (info affichee)
  adresseIp:   "10.10.10.1",            // Adresse du routeur (info affichee)

  /* ---- Informations du proprietaire (laissez vide = non affiche) ---------- */
  proprietaire: {
    nom:       "",                      // Ex : "KABORE WIFI ZONE"
    telephone: "",                      // Ex : "+226 76 90 25 02"
    whatsapp:  "",                      // Ex : "+22676902502" (lien wa.me)
    ville:     "",                      // Ex : "Ouagadougou"
    email:     ""
  },

  /* ---- Devise ------------------------------------------------------------- */
  devise: "FCFA",

  /* ---- Mode de connexion par defaut -------------------------------------- */
  // "voucher"  = code voucher (le meme code sert de nom d'utilisateur ET de
  //              mot de passe : mode "vc" de Mikhmon)
  // "userpass" = nom d'utilisateur + mot de passe classiques (mode "up")
  // "qr"       = QR Code (lien/colle du QR imprime sur le voucher)
  modeDefaut: "voucher",
  modesActifs: ["voucher", "userpass", "qr"],   // retirez un mode pour le cacher

  // Connexion automatique si l'URL contient ?username=...&password=...
  // (cas du QR Code scanne avec l'appareil photo du telephone)
  autoLoginQr: true,

  /* ---- Affichage ---------------------------------------------------------- */
  afficherProfils: true,
  texteBouton: "Se connecter",
  messageAccueil: "Choisissez votre pass, entrez votre code voucher, puis connectez-vous.",
  aideVoucher: "Le code est imprime sur votre ticket voucher (achete aupres du revendeur).",
  aideUserpass: "Entrez le nom d'utilisateur et le mot de passe de votre compte.",
  aideQr: "Scannez le QR Code du voucher avec votre telephone, ou collez son lien ici.",
  texteEssaiGratuit: "Essai gratuit disponible, cliquez ici.",

  /* ---- LES 4 PROFILS ET LEURS TARIFS -------------------------------------- */
  // "prix" est en FCFA. "badge" peut rester vide (""), ex : "POPULAIRE".
  // "description" et "dureeLabel" sont les textes affiches sur la carte.
  // ATTENTION : ces profils doivent aussi exister sur le routeur
  // (IP > Hotspot > User Profiles) avec les memes durees/limites generees
  // par Mikhmon : le portail les affiche seulement, il ne cree pas de codes.
  profils: [
    {
      id: "2H",
      nom: "PASS 2 HEURES",
      dureeLabel: "2 heures",
      prix: 50,
      description: "Ideal pour un usage rapide",
      badge: ""
    },
    {
      id: "24H",
      nom: "PASS 24 HEURES",
      dureeLabel: "24 heures",
      prix: 100,
      description: "Le meilleur rapport duree / prix",
      badge: "POPULAIRE"
    },
    {
      id: "7-J",
      nom: "PASS 7 JOURS",
      dureeLabel: "7 jours",
      prix: 500,
      description: "Une semaine de connexion",
      badge: ""
    },
    {
      id: "1-MOIS",
      nom: "PASS 1 MOIS",
      dureeLabel: "30 jours",
      prix: 1500,
      description: "Le pass longue duree",
      badge: "MEILLEUR RAPPORT"
    }
  ],

  /* ---- Pied de page ------------------------------------------------------- */
  piedDePage: "Powered by MikroTik RouterOS"
};
