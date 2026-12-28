package com.aesoltec.AfroWebServ;

import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.Bundle;
import android.text.InputType;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.lang.Process;
import java.util.*;
import java.util.zip.*;
import org.json.*;

/** Assistant natif : le moteur est wizard.php, exécuté en ligne de commande. */
public class Wizard extends Activity {
    private LinearLayout form, lanBox, result;
    private final Map<String, EditText> texts = new HashMap<>();
    private final Map<String, CheckBox> checks = new HashMap<>();
    private final List<CheckBox> lan = new ArrayList<>();
    private JSONObject pending;

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }

    private void title(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(18);
        t.setTextColor(0xff0B6E4F);
        t.setPadding(0, dp(16), 0, dp(4));
        form.addView(t);
    }

    private void text(String key, String label, String value, int type) {
        TextView t = new TextView(this);
        t.setText(label);
        form.addView(t);
        EditText e = new EditText(this);
        e.setText(getPreferences(0).getString(key, value));
        e.setInputType(type == 1 ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_VARIATION_PASSWORD
                : type == 2 ? InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_MULTI_LINE : InputType.TYPE_CLASS_TEXT);
        if (type == 1) e.setText("");
        texts.put(key, e);
        form.addView(e);
    }

    private void check(String key, String label, boolean on) {
        CheckBox c = new CheckBox(this);
        c.setText(label);
        c.setChecked(on);
        checks.put(key, c);
        form.addView(c);
    }

    private void button(String label, final Runnable r) {
        Button b = new Button(this);
        b.setText(label);
        b.setAllCaps(false);
        b.setOnClickListener(new View.OnClickListener() { public void onClick(View v) { r.run(); } });
        form.addView(b);
    }

    private void act(final String label, final String action) {
        button(label, new Runnable() { public void run() {
            if (action.equals("apply") || action.equals("pages") || action.equals("mode")) {
                new AlertDialog.Builder(Wizard.this).setTitle(label)
                    .setMessage(action.equals("apply") ? "Restez relié par un port LAN coché ou par le Wi-Fi du routeur. Attendez 1 minute, reconnectez le téléphone au nouveau réseau, puis vérifiez à la nouvelle adresse." : action.equals("pages") ? "L'envoi utilise FTP (non chiffré) : faites-le uniquement depuis le réseau local ou un VPN." : "Confirmer ?")
                    .setNegativeButton("Annuler", null)
                    .setPositiveButton("Continuer", new DialogInterface.OnClickListener() {
                        public void onClick(DialogInterface d, int w) { send(action); }
                    }).show();
            } else send(action);
        }});
    }

    private void ports(String[] names) {
        lanBox.removeAllViews();
        lan.clear();
        for (String n : names) {
            if (n.startsWith("wlan") || n.startsWith("wifi")) continue;
            CheckBox c = new CheckBox(this);
            c.setText(n);
            c.setChecked(!n.equals("ether1"));
            lan.add(c);
            lanBox.addView(c);
        }
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setTitle("Configurer un MikroTik");
        form = new LinearLayout(this);
        form.setOrientation(LinearLayout.VERTICAL);
        form.setPadding(dp(16), dp(8), dp(16), dp(32));
        ScrollView scroll = new ScrollView(this);
        scroll.addView(form);
        setContentView(scroll);
        title("1. Connexion au routeur");
        text("ip", "Adresse IP", "192.168.88.1", 0);
        text("user", "Utilisateur", "admin", 0);
        text("pass", "Mot de passe (voir l'étiquette)", "", 1);
        button("Trouver le routeur (MNDP)", new Runnable() { public void run() { discover(); }});
        act("Audit (lecture seule, ne modifie rien)", "audit");
        act("Diagnostiquer", "check");
        act("Activer le mode avancé", "mode");
        title("Secours par MAC (routeur sans adresse IP)");
        note("Pour un reset « sans configuration ». Donnez d'abord une IP fixe à votre Wi-Fi dans Android (ex. 192.168.88.2, masque 255.255.255.0), puis branchez le point d'accès ou utilisez un réseau relié au routeur. Cette liaison n'est pas chiffrée après la connexion : restez sur votre propre réseau.");
        text("mac", "Adresse MAC du routeur (voir étiquette ou découverte)", "", 0);
        text("macport", "Port ou interface où poser l'adresse", "ether2", 0);
        text("macip", "Adresse à donner au routeur", "192.168.88.1/24", 0);
        button("Trouver par MAC", new Runnable() { public void run() { discover(); }});
        button("Tester la connexion MAC", new Runnable() { public void run() {
            mac("Test MAC", "/system identity print", "/interface print terse");
        }});
        button("Donner cette adresse au routeur par MAC", new Runnable() { public void run() {
            final String ip = value("macip"), port = value("macport");
            if (!ip.matches("(\\d{1,3}\\.){3}\\d{1,3}/\\d{1,2}") || !port.matches("[A-Za-z0-9._-]{1,30}")) {
                dialog("Erreur", "Adresse ou interface invalide");
                return;
            }
            new AlertDialog.Builder(Wizard.this).setMessage("Ajouter " + ip + " sur " + port + " et activer l'API ?")
                .setNegativeButton("Annuler", null)
                .setPositiveButton("Continuer", new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int w) {
                        texts.get("ip").setText(ip.substring(0, ip.indexOf('/')));
                        mac("Adresse par MAC", "/ip address add address=" + ip + " interface=" + port,
                                "/ip service set api disabled=no", "/ip address print terse");
                    }
                }).show();
        }});
        title("2. Réseau");
        text("host", "Nom du routeur", "AFRO-ZONE", 0);
        text("wan", "Port Internet (WAN)", "ether1", 0);
        TextView t = new TextView(this);
        t.setText("Ports du pont (listés après le diagnostic)");
        form.addView(t);
        lanBox = new LinearLayout(this);
        lanBox.setOrientation(LinearLayout.VERTICAL);
        form.addView(lanBox);
        ports(new String[] {"ether2", "ether3", "ether4", "ether5"});
        text("bridge", "Nom du pont (bridge)", "bridge1", 0);
        text("net", "Adresse du routeur / masque", "10.10.10.1/24", 0);
        text("off", "Décalage GMT (fuseau manuel)", "+00:00", 0);
        check("wifi", "Activer le Wi-Fi intégré (ouvert)", true);
        text("ssid", "SSID", "WIFI-ZONE", 0);
        text("wkey", "Clé Wi-Fi WPA2 (vide = ouvert, usuel pour un hotspot)", "", 1);
        text("admin", "Nouveau mot de passe du routeur (8+)", "", 1);
        title("3. Hotspot");
        check("hotspot", "Créer le serveur hotspot", true);
        text("dns", "Nom DNS du portail", "wifi.zone", 0);
        text("apm", "Adresses par MAC (MikroTik : 2)", "2", 0);
        check("http-chap", "HTTP CHAP", true);
        check("http-pap", "HTTP PAP (requis pour certains QR codes)", true);
        check("cookie", "Cookie", true);
        check("mac-cookie", "MAC cookie", true);
        check("mac", "Connexion par adresse MAC", false);
        check("https", "HTTPS (certificat auto-signé)", false);
        check("ttl", "Bloquer le partage (TTL)", false);
        text("hsuser", "Premier utilisateur hotspot (vide = aucun)", "", 0);
        text("hspass", "Son mot de passe (4 minimum)", "", 1);
        text("rate", "Débit par défaut, ex. 2M/5M", "", 0);
        text("shared", "Appareils par ticket", "1", 0);
        check("secure", "Sécuriser le routeur", true);
        title("4. Page de connexion");
        text("hname", "Nom du hotspot", "AES WIFI ZONE", 0);
        text("slogan", "Slogan", "Internet rapide, simple et abordable", 0);
        text("owner", "Nom du propriétaire", "", 0);
        text("tel", "Téléphone du propriétaire", "", 0);
        text("plans", "Forfaits, un par ligne : durée = prix", "1 heure = 100 F\n24 heures = 200 F\n7 jours = 1000 F", 2);
        check("ticket", "Connexion par ticket (prioritaire)", true);
        check("userpass", "Nom d'utilisateur et mot de passe", true);
        check("qr", "QR code", true);
        title("5. PPPoE, RADIUS, VPN");
        check("ppp", "Créer un serveur PPPoE", false);
        text("sid", "Nom du service PPPoE", "pppoe", 0);
        check("radius", "Utiliser un serveur RADIUS", false);
        text("radip", "Adresse RADIUS", "", 0);
        text("radsec", "Secret RADIUS", "", 1);
        text("zt", "ID réseau ZeroTier (facultatif)", "", 0);
        title("6. Appliquer");
        check("wipe", "Effacer la configuration existante (routeur neuf ou à refaire)", false);
        act("Voir le script", "preview");
        act("Appliquer au routeur", "apply");
        act("Vérifier la configuration", "verify");
        act("Envoyer les pages de connexion au routeur", "pages");
        act("Enregistrer les pages (ZIP)", "files");
        result = new LinearLayout(this);
        result.setOrientation(LinearLayout.VERTICAL);
        form.addView(result);
    }

    private JSONObject values(String action) throws JSONException {
        JSONObject o = new JSONObject();
        SharedPreferences.Editor save = getPreferences(0).edit();
        for (Map.Entry<String, EditText> e : texts.entrySet()) {
            String v = e.getValue().getText().toString();
            o.put(e.getKey(), v);
            if (!Arrays.asList("pass", "admin", "radsec", "wkey", "hspass").contains(e.getKey())) save.putString(e.getKey(), v);
        }
        save.apply();
        for (String k : new String[] {"wipe", "wifi", "hotspot", "ttl", "secure", "ppp", "radius"})
            if (checks.get(k).isChecked()) o.put(k, "1");
        JSONArray by = new JSONArray(), modes = new JSONArray(), ports = new JSONArray();
        for (String k : new String[] {"http-chap", "http-pap", "cookie", "mac-cookie", "mac", "https"})
            if (checks.get(k).isChecked()) by.put(k);
        if (checks.get("ticket").isChecked()) modes.put("ticket");
        if (checks.get("userpass").isChecked()) modes.put("user");
        if (checks.get("qr").isChecked()) modes.put("qr");
        for (CheckBox c : lan) if (c.isChecked()) ports.put(c.getText().toString());
        o.put("by", by).put("modes", modes).put("lan", ports).put("a", action).put("sure", "1").put("tz", "manual");
        return o;
    }

    private String php(String input, String... args) throws Exception {
        File root = new File(getFilesDir(), "htdocs");
        Installer.install(this, root);
        Installer.addons(this, root);
        List<String> cmd = new ArrayList<>();
        cmd.add(getApplicationInfo().nativeLibraryDir + "/libphp.so");
        cmd.add("-d");
        cmd.add("display_errors=0");
        cmd.addAll(Arrays.asList(args));
        ProcessBuilder pb = new ProcessBuilder(cmd);
        pb.directory(root);
        Process p = pb.start();
        try (OutputStream o = p.getOutputStream()) { o.write(input.getBytes("UTF-8")); }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Installer.copy(p.getInputStream(), out);
        p.waitFor();
        return out.toString("UTF-8");
    }

    private void send(final String action) {
        final ProgressDialog wait = ProgressDialog.show(this, null, "Veuillez patienter…");
        try {
            final String input = values(action).toString();
            new Thread(new Runnable() { public void run() {
                String out = null, error = null;
                try { out = php(input, "wizard.php"); } catch (Exception e) { error = e.getMessage(); }
                final String text = out, fail = error;
                runOnUiThread(new Runnable() { public void run() {
                    if (isFinishing() || isDestroyed()) return; wait.dismiss();
                    try { show(action, new JSONObject(text)); }
                    catch (Exception e) { dialog("Erreur", fail != null ? fail : "Réponse du moteur illisible"); }
                }});
            }}).start();
        } catch (JSONException e) { if (isFinishing() || isDestroyed()) return; wait.dismiss(); }
    }

    private void dialog(String t, String m) {
        new AlertDialog.Builder(this).setTitle(t).setMessage(m).setPositiveButton("OK", null).show();
    }

    private void show(String action, JSONObject r) throws JSONException {
        StringBuilder b = new StringBuilder();
        JSONArray err = r.getJSONArray("err");
        for (int i = 0; i < err.length(); i++) b.append("⚠ ").append(err.getString(i)).append('\n');
        if (!r.optString("msg").isEmpty()) b.append(r.getString("msg")).append('\n');
        JSONObject info = r.optJSONObject("info");
        if (info != null) for (Iterator<String> k = info.keys(); k.hasNext();) {
            String key = k.next();
            b.append(key).append(" : ").append(info.getString(key)).append('\n');
        }
        JSONArray p = r.optJSONArray("ports");
        if (action.equals("check") && p != null && p.length() > 0) {
            String[] names = new String[p.length()];
            for (int i = 0; i < names.length; i++) names[i] = p.getString(i);
            ports(names);
        }
        if (action.equals("preview") && !r.optString("rsc").isEmpty()) {
            script(r.getString("rsc"));
            return;
        }
        if (action.equals("files") && r.optJSONObject("files") != null) {
            pending = r.getJSONObject("files");
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE)
                    .setType("application/zip").putExtra(Intent.EXTRA_TITLE, "pages-hotspot.zip"), 1);
        } else dialog("Résultat", b.length() == 0 ? "Terminé" : b.toString());
    }

    /** Script sélectionnable, avec « Tout sélectionner » et « Copier ». */
    private void script(final String code) {
        final EditText view = new EditText(this);
        view.setText(code);
        view.setTextSize(12);
        view.setTypeface(android.graphics.Typeface.MONOSPACE);
        view.setKeyListener(null);
        view.setTextIsSelectable(true);
        view.setGravity(Gravity.TOP);
        view.setMaxLines(18);
        view.setVerticalScrollBarEnabled(true);
        final AlertDialog box = new AlertDialog.Builder(this).setTitle("Script à vérifier").setView(view)
                .setPositiveButton("Copier tout", null)
                .setNeutralButton("Tout sélectionner", null)
                .setNegativeButton("Fermer", null).create();
        box.show();
        box.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            ((ClipboardManager) getSystemService(CLIPBOARD_SERVICE)).setPrimaryClip(ClipData.newPlainText("Script MikroTik", code));
            Toast.makeText(Wizard.this, "Script copié", Toast.LENGTH_SHORT).show();
        }});
        box.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(new View.OnClickListener() { public void onClick(View v) {
            view.requestFocus();
            view.selectAll();
        }});
    }

    private String value(String key) { return texts.get(key).getText().toString().trim(); }

    private void note(String s) {
        TextView t = new TextView(this);
        t.setText(s);
        t.setTextSize(13);
        form.addView(t);
    }

    /** Exécute des commandes RouterOS par MAC (UDP 20561, client libmactelnet). */
    private void mac(final String title, final String... commands) {
        final String target = value("mac"), user = value("user"), password = texts.get("pass").getText().toString();
        if (!target.matches("([0-9A-Fa-f]{2}:){5}[0-9A-Fa-f]{2}")) {
            dialog(title, "Adresse MAC attendue : AA:BB:CC:DD:EE:FF");
            return;
        }
        final ProgressDialog wait = ProgressDialog.show(this, null, "Connexion par MAC…");
        new Thread(new Runnable() { public void run() {
            String out;
            try {
                String[] local = localAddress();
                List<String> cmd = new ArrayList<>(Arrays.asList(getApplicationInfo().nativeLibraryDir + "/libmactelnet.so",
                        "-u", user, "-b", local[1], "-t", "10s"));
                for (String c : commands) { cmd.add("-c"); cmd.add(c); }
                cmd.add(target);
                ProcessBuilder pb = new ProcessBuilder(cmd);
                pb.redirectErrorStream(true);
                pb.environment().put("MT_IP", local[0]);
                byte[] random = new byte[5];
                new java.security.SecureRandom().nextBytes(random);
                pb.environment().put("MT_MAC", String.format("02:%02x:%02x:%02x:%02x:%02x",
                        random[0], random[1], random[2], random[3], random[4]));
                pb.environment().put("MACTELNET_PASSWORD", password);
                android.net.wifi.WifiManager.MulticastLock lock = ((android.net.wifi.WifiManager) getApplicationContext()
                        .getSystemService(WIFI_SERVICE)).createMulticastLock("mac");
                lock.acquire();
                try {
                    final Process p = pb.start();
                    p.getOutputStream().close();
                    android.os.Handler killer = new android.os.Handler(android.os.Looper.getMainLooper());
                    Runnable stop = new Runnable() { public void run() { p.destroy(); }};
                    killer.postDelayed(stop, 60000);
                    ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                    Installer.copy(p.getInputStream(), bytes);
                    int code = p.waitFor();
                    killer.removeCallbacks(stop);
                    out = (code == 0 ? "Commandes envoyées.\n\n" : "Échec (code " + code + ").\n\n") + bytes.toString("UTF-8");
                } finally { lock.release(); }
            } catch (Exception e) { out = "Échec : " + e.getMessage(); }
            final String text = out;
            runOnUiThread(new Runnable() { public void run() { if (isFinishing() || isDestroyed()) return; wait.dismiss(); dialog(title, text); }});
        }}).start();
    }

    /** Adresse IPv4 du Wi-Fi ou d'Ethernet, et son adresse de diffusion. */
    private String[] localAddress() throws Exception {
        for (java.net.NetworkInterface n : Collections.list(java.net.NetworkInterface.getNetworkInterfaces())) {
            String name = n.getName();
            if (!n.isUp() || n.isLoopback() || name.startsWith("rmnet") || name.startsWith("ccmni") || name.startsWith("tun")) continue;
            for (java.net.InterfaceAddress a : n.getInterfaceAddresses())
                if (a.getAddress() instanceof java.net.Inet4Address && a.getBroadcast() != null)
                    return new String[] {a.getAddress().getHostAddress(), a.getBroadcast().getHostAddress()};
        }
        throw new IOException("Aucune adresse Wi-Fi. Définissez une IP fixe sur le Wi-Fi.");
    }

    private void discover() {
        final ProgressDialog wait = ProgressDialog.show(this, null, "Recherche des routeurs…");
        new Thread(new Runnable() { public void run() {
            final List<String> found = new ArrayList<>();
            try {
                StringBuilder bc = new StringBuilder();
                JSONArray nets = new JSONArray(Nets.list());
                for (int i = 0; i < nets.length(); i++) bc.append(nets.getJSONObject(i).getString("bc")).append(',');
                android.net.wifi.WifiManager.MulticastLock lock = ((android.net.wifi.WifiManager) getApplicationContext()
                        .getSystemService(WIFI_SERVICE)).createMulticastLock("wizard");
                lock.acquire();
                String out = php("", "-r", "$_GET=['op'=>'mndp','bc'=>$argv[1]];require 'scan.php';", "--", bc.toString());
                lock.release();
                JSONArray list = new JSONObject(out).getJSONArray("list");
                for (int i = 0; i < list.length(); i++)
                    found.add(list.getJSONObject(i).getString("ip") + "  ·  " + list.getJSONObject(i).getString("name")
                            + "  ·  " + list.getJSONObject(i).optString("mac"));
            } catch (Exception ignored) { }
            runOnUiThread(new Runnable() { public void run() {
                if (isFinishing() || isDestroyed()) return; wait.dismiss();
                if (found.isEmpty()) { dialog("Découverte", "Aucun routeur trouvé."); return; }
                final String[] items = found.toArray(new String[0]);
                new AlertDialog.Builder(Wizard.this).setTitle("Routeurs").setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) {
                        String[] parts = items[i].split("  ·  ", -1);
                        texts.get("ip").setText(parts[0]);
                        if (parts.length > 2 && !parts[2].isEmpty()) texts.get("mac").setText(parts[2]);
                    }
                }).show();
            }});
        }}).start();
    }

    @Override protected void onActivityResult(int code, int res, Intent data) {
        if (res != RESULT_OK || data == null || pending == null) return;
        try (ZipOutputStream zip = new ZipOutputStream(getContentResolver().openOutputStream(data.getData(), "wt"))) {
            for (Iterator<String> k = pending.keys(); k.hasNext();) {
                String name = k.next();
                zip.putNextEntry(new ZipEntry("aes-hotspot/" + name));
                zip.write(pending.getString(name).getBytes("UTF-8"));
            }
            dialog("Pages", "Archive enregistrée.");
        } catch (Exception e) { dialog("Erreur", e.getMessage()); }
    }
}
