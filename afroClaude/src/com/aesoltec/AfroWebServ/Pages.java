package com.aesoltec.AfroWebServ;

import android.app.Activity;
import android.content.*;
import android.graphics.Typeface;
import android.graphics.drawable.*;
import android.net.Uri;
import android.view.*;
import android.widget.*;

/** Écrans « Plus », Aide et documents. */
class Pages {
    static final String TEL1 = "+22654947878", TEL2 = "+22678010590", TEL3 = "+22676902502", MAIL = "aestechno.info@gmail.com";
    private static final int GREEN = 0xff0B6E4F, INK = 0xff16352a, GREY = 0xff5b6f66;
    private final Activity a;
    private final LinearLayout box;
    String current = "";

    Pages(Activity a, LinearLayout box) { this.a = a; this.box = box; }

    private int dp(int v) { return (int) (v * a.getResources().getDisplayMetrics().density); }

    private GradientDrawable shape(int color) {
        GradientDrawable g = new GradientDrawable();
        g.setColor(color);
        g.setCornerRadius(dp(18));
        g.setStroke(dp(1), 0xffdfe9e4);
        return g;
    }

    private TextView text(ViewGroup p, String s, int size, int color, boolean bold) {
        TextView t = new TextView(a);
        t.setText(s);
        t.setTextSize(size);
        t.setTextColor(color);
        if (bold) t.setTypeface(null, Typeface.BOLD);
        t.setPadding(0, dp(2), 0, dp(2));
        p.addView(t);
        return t;
    }

    private LinearLayout card(int color) {
        LinearLayout c = new LinearLayout(a);
        c.setOrientation(LinearLayout.VERTICAL);
        c.setPadding(dp(16), dp(14), dp(16), dp(14));
        c.setBackground(shape(color));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, dp(6), 0, dp(6));
        box.addView(c, lp);
        return c;
    }

    private void tool(String label, int color, final Class<?> target) {
        box.addView(raised(a, label, color, new Runnable() { public void run() { a.startActivity(new Intent(a, target)); }}));
    }

    /** Bouton coloré avec effet surélevé. */
    static Button raised(Activity a, String label, int color, final Runnable r) {
        float d = a.getResources().getDisplayMetrics().density;
        int dark = (color & 0xff000000) | ((color >> 1) & 0x7f7f7f);
        GradientDrawable base = new GradientDrawable(), top = new GradientDrawable(GradientDrawable.Orientation.TOP_BOTTOM,
                new int[] {color | 0xff000000, ((color >> 1) & 0x7f7f7f) + ((color >> 2) & 0x3f3f3f) | 0xff000000});
        base.setColor(dark);
        base.setCornerRadius(18 * d);
        top.setCornerRadius(18 * d);
        LayerDrawable layers = new LayerDrawable(new Drawable[] {base, top});
        layers.setLayerInset(1, 0, 0, 0, (int) (5 * d));
        Button b = new Button(a);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextSize(15);
        b.setTextColor(0xffffffff);
        b.setTypeface(null, Typeface.BOLD);
        b.setBackground(new RippleDrawable(android.content.res.ColorStateList.valueOf(0x55ffffff), layers, null));
        b.setElevation(6 * d);
        b.setPadding((int) (14 * d), (int) (14 * d), (int) (14 * d), (int) (19 * d));
        LinearLayout.LayoutParams lp = new LinearLayout.LayoutParams(-1, -2);
        lp.setMargins(0, (int) (8 * d), 0, (int) (8 * d));
        b.setLayoutParams(lp);
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
        return b;
    }

    private void block(String title, String body) {
        LinearLayout c = card(0xffffffff);
        text(c, title, 16, INK, true);
        text(c, body, 14, GREY, false);
    }

    private void row(String icon, String title, String sub, final String page) {
        LinearLayout c = card(0xffffffff);
        c.setOrientation(LinearLayout.HORIZONTAL);
        c.setGravity(Gravity.CENTER_VERTICAL);
        TextView i = text(c, icon, 20, GREEN, false);
        i.setGravity(Gravity.CENTER);
        i.setBackground(shape(0xffe3f3ec));
        i.setLayoutParams(new LinearLayout.LayoutParams(dp(46), dp(46)));
        LinearLayout middle = new LinearLayout(a);
        middle.setOrientation(LinearLayout.VERTICAL);
        middle.setPadding(dp(14), 0, dp(8), 0);
        text(middle, title, 16, INK, true);
        text(middle, sub, 13, GREY, false);
        c.addView(middle, new LinearLayout.LayoutParams(0, -2, 1));
        text(c, "›", 24, GREY, false);
        c.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { show(page); }});
    }

    private void action(ViewGroup p, String label, final Intent intent, boolean filled) {
        TextView t = text(p, label, 15, filled ? 0xffffffff : GREEN, true);
        t.setGravity(Gravity.CENTER);
        t.setPadding(dp(12), dp(13), dp(12), dp(13));
        t.setBackground(shape(filled ? GREEN : 0xffffffff));
        ((LinearLayout.LayoutParams) t.getLayoutParams()).setMargins(0, dp(5), 0, dp(5));
        ((LinearLayout.LayoutParams) t.getLayoutParams()).width = -1;
        t.setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            try { a.startActivity(intent); }
            catch (ActivityNotFoundException e) { Toast.makeText(a, "Aucune application disponible", Toast.LENGTH_LONG).show(); }
        }});
    }

    private static Intent view(String uri) { return new Intent(Intent.ACTION_VIEW, Uri.parse(uri)); }

    private void header(String title) {
        if (!current.equals("plus") && !current.equals("outils")) {
            TextView back = text(box, "←  Retour", 16, GREEN, true);
            back.setPadding(0, dp(6), 0, dp(10));
            back.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { show("plus"); }});
        }
        text(box, title, 26, INK, true);
    }

    private void section(String s) { text(box, s, 15, GREEN, true).setPadding(0, dp(14), 0, dp(2)); }

    private void legalWarning() {
        text(card(0xfffdeedc), "⚖  Modèle à faire valider par un juriste au Burkina Faso avant toute diffusion commerciale définitive.", 13, 0xff5a2d0c, false);
    }

    void show(String page) {
        current = page;
        box.removeAllViews();
        ((ScrollView) box.getParent()).scrollTo(0, 0);
        if (page.equals("outils")) {
            header("Outils");
            text(box, "Configuration et gestion de vos équipements", 14, GREY, false);
            tool("⚙  Configurer un MikroTik\nHotspot · PPPoE · pages de connexion", 0xff0B6E4F, Wizard.class);
            tool("◫  Gestion complète du routeur\nWebFig : interface officielle, terminal", 0xff1565c0, WebFig.class);
            box.addView(raised(a, "▦  AfroBox\nTableaux de gestion rapide", 0xff6a1b9a, new Runnable() { public void run() { ((MainActivity) a).openBox(); }}));
            tool("🌐  Scanner IP\nHôtes, ports, noms, fabricants, export", 0xff00695c, Scanner.class);
            tool("📡  Antennes et points d'accès\nUbiquiti · Cudy · Grandstream · Tenda · Wavlink · MikroTik", 0xffef6c00, Antennes.class);
        } else if (page.equals("plus")) {
            header("Plus");
            text(box, "AfroWebServ 10.5 • AESOLTEC AFRIQUE", 13, GREY, false);
            section("AESOLTEC AFRIQUE");
            row("ⓘ", "À propos", "Version, éditeur et engagements", "apropos");
            row("▦", "Nos services", "Informatique, réseaux, Wi-Fi zone, sécurité…", "services");
            row("☎", "Contact", "+226 54 94 78 78 • Ouagadougou", "contact");
            section("Aide & documents");
            row("?", "Aide & FAQ", "Routeurs, scan, tickets, sauvegardes", "aide");
            row("⚖", "Contrat de licence", "Objet, droits, responsabilités", "licence");
            row("🔒", "Charte & confidentialité", "Vos données et leur protection", "charte");
            row("©", "Logiciels libres", "Mikhmon, PHP et licences", "libres");
        } else if (page.equals("aide")) {
            header("Aide & FAQ");
            section("Configurer un MikroTik (menu Mikhmon)");
            block("Étapes", "Diagnostiquer, activer le mode avancé si besoin (débrancher le routeur), choisir les ports, voir le script, appliquer, puis vérifier.");
            for (String n : new String[] {"schema", "controle"}) {
                ImageView image = new ImageView(a);
                image.setImageResource(a.getResources().getIdentifier(n, "drawable", a.getPackageName()));
                image.setAdjustViewBounds(true);
                box.addView(image, new LinearLayout.LayoutParams(-1, -2));
            }
            block("Après un reset", "Reset normal : routeur joignable à 192.168.88.1 par un port LAN (ether2 à 5) ou son Wi-Fi, avec le mot de passe de l'étiquette. Reset « sans configuration » : aucune adresse IP, utilisez WinBox par adresse MAC sur un ordinateur ou refaites un reset normal.");
            section("Utiliser l'application");
            block("1. Démarrer", "Le serveur démarre avec l'application. Touchez un Mikhmon, puis connectez-vous. Sur une installation neuve : mikhmon / 1234. Changez ce mot de passe.");
            block("2. Préparer le routeur", "Sur le MikroTik, activez le service API (port 8728) dans IP > Services.");
            block("3. Ajouter un routeur", "Menu > Scan : MNDP (réseau local), API (plage VPN ou ZeroTier), IP ou RoMON (via un routeur enregistré). RoMON sans adresse IP ne permet pas la connexion.");
            block("4. Imprimer des tickets", "Lancez l'impression dans Mikhmon, choisissez le nombre de tickets par page (50 par défaut), puis Imprimer.");
            block("5. Sauvegarder", "Utilisez « Sauvegarder » sur l'accueil avant toute désinstallation. Le fichier contient des mots de passe : gardez-le privé.");
            block("Le serveur s'arrête ?", "Touchez « Garder actif » et, sur Xiaomi, Tecno ou Infinix, autorisez le démarrage automatique.");
            block("Connexion impossible ?", "Vérifiez le VPN, l'adresse IP (pas de nom de domaine), l'API et les identifiants.");
        } else if (page.equals("apropos")) {
            header("À propos");
            LinearLayout c = card(0xffe3f3ec);
            text(c, "AfroWebServ  v10.5", 26, INK, true);
            text(c, "Développé par AESOLTEC AFRIQUE", 15, GREEN, true);
            text(c, "Serveur Mikhmon sur Android pour gérer vos hotspots et abonnés PPPoE MikroTik et imprimer vos tickets.", 14, GREY, false);
            block("Éditeur", "AESOLTEC AFRIQUE\nOuagadougou, Burkina Faso\nTél. : +226 54 94 78 78 / +226 78 01 05 90 / +226 76 90 25 02\nE-mail : " + MAIL);
            block("Engagements techniques", "• Serveur accessible uniquement depuis votre téléphone.\n• Aucune publicité, aucun compte.\n• Vos routeurs restent enregistrés sur l'appareil.");
        } else if (page.equals("services")) {
            header("Nos services");
            String[][] s = {
                {"Informatique", "Fourniture, configuration et maintenance de postes de travail et d'équipements de gestion."},
                {"Réseaux et télécoms", "Conception, câblage structuré, configuration de routeurs, points d'accès et interconnexion de sites."},
                {"Wi-Fi zone / hotspot", "Portails captifs, couverture Wi-Fi, tickets prépayés et optimisation du signal."},
                {"Caméras de surveillance et sécurité", "Étude, pose, configuration d'enregistreurs et maintenance de vidéosurveillance."},
                {"Électricité", "Installation, mise aux normes et dépannage électrique."}};
            for (String[] x : s) {
                LinearLayout c = card(0xffffffff);
                text(c, x[0], 17, INK, true);
                text(c, x[1], 14, GREY, false);
                action(c, "Demander un devis", view("https://wa.me/" + TEL1.substring(1) + "?text=" + Uri.encode("Bonjour, je souhaite un devis : " + x[0])), false);
            }
        } else if (page.equals("contact")) {
            header("Contact");
            block("AESOLTEC AFRIQUE", "Ouagadougou, Burkina Faso\nLigne 1 : +226 54 94 78 78\nLigne 2 : +226 78 01 05 90\nLigne 3 : +226 76 90 25 02\nE-mail : " + MAIL);
            LinearLayout c = card(0xffffffff);
            text(c, "Appeler ou envoyer un SMS", 16, INK, true);
            action(c, "📞  Appeler la ligne 1", view("tel:" + TEL1), false);
            action(c, "📞  Appeler la ligne 2", view("tel:" + TEL2), false);
            action(c, "📞  Appeler la ligne 3", view("tel:" + TEL3), false);
            action(c, "💬  SMS", view("smsto:" + TEL1), false);
            LinearLayout d = card(0xffffffff);
            text(d, "WhatsApp, e-mail et partage", 16, INK, true);
            action(d, "WhatsApp (ligne 1)", view("https://wa.me/" + TEL1.substring(1)), false);
            action(d, "WhatsApp (ligne 2)", view("https://wa.me/" + TEL2.substring(1)), false);
            action(d, "WhatsApp (ligne 3)", view("https://wa.me/" + TEL3.substring(1)), false);
            action(d, "✉  Envoyer un e-mail", view("mailto:" + MAIL), false);
            Intent share = new Intent(Intent.ACTION_SEND).setType("text/plain").putExtra(Intent.EXTRA_TEXT,
                    "AESOLTEC AFRIQUE, Ouagadougou\n+226 54 94 78 78 / +226 78 01 05 90 / +226 76 90 25 02\n" + MAIL);
            action(d, "Partager la fiche entreprise", Intent.createChooser(share, "Partager"), true);
        } else if (page.equals("licence")) {
            header("Contrat de licence");
            legalWarning();
            block("1. Objet", "Ce contrat encadre l'utilisation d'AfroWebServ, proposée par AESOLTEC AFRIQUE (Ouagadougou), pour exécuter Mikhmon sur Android.");
            block("2. Droits d'usage", "Droit d'utilisation non exclusif, personnel ou professionnel. Vous restez propriétaire de vos données, routeurs et tickets.");
            block("3. Propriété intellectuelle", "La marque AESOLTEC AFRIQUE et l'interface propre à l'application appartiennent à leurs auteurs. Les composants libres (Mikhmon, PHP) restent soumis à leurs licences, que ce contrat ne restreint pas.");
            block("4. Responsabilités", "Vous êtes responsable des routeurs que vous administrez, de vos identifiants, des tickets vendus et de vos sauvegardes.");
            block("5. Limites", "Dans les limites permises par la loi, AESOLTEC AFRIQUE ne répond pas des pertes de données, interruptions de service ou litiges avec vos clients.");
            block("6. Assistance", "+226 54 94 78 78 / +226 78 01 05 90 / +226 76 90 25 02\n" + MAIL);
        } else if (page.equals("charte")) {
            header("Charte & confidentialité");
            legalWarning();
            block("1. Données locales", "Routeurs, identifiants et réglages sont stockés sur votre appareil. L'application ne comporte ni compte, ni publicité, ni envoi de données à AESOLTEC AFRIQUE.");
            block("2. Accès réseau", "L'accès réseau sert à joindre vos routeurs et à les découvrir. Certaines pages Mikhmon ou certains liens peuvent ouvrir des sites externes.");
            block("3. Protection", "Les mots de passe des routeurs sont enregistrés sous une forme récupérable. Verrouillez votre téléphone et ne partagez ni sauvegardes ni exports.");
            block("4. Usage loyal et légal", "Utilisez l'application uniquement sur des réseaux que vous êtes autorisé à exploiter, dans le respect de la réglementation.");
        } else {
            header("Logiciels libres");
            block("Base logicielle : Mikhmon", "Créé par laksa19 et ses contributeurs, licence GNU GPL v2. Le code PHP est disponible sur demande auprès d'AESOLTEC AFRIQUE.");
            block("PHP 7.4", "Ce produit inclut PHP, disponible sur https://www.php.net, sous licence PHP 3.01.");
            block("Client MAC-Telnet", "kamilakis/mactelnet, licence GPL-3.0, adapté pour Android. Code source disponible sur demande.");
            block("Modules PPP", "Issus des projets Mikhmon-PPPoE de heruhendri (GitHub).");
            action(box, "Voir Mikhmon sur GitHub", view("https://github.com/laksa19/mikhmonv3"), false);
        }
    }
}
