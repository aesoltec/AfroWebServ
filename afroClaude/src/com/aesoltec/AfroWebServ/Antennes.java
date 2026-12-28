package com.aesoltec.AfroWebServ;

import android.app.*;
import android.content.*;
import android.os.Bundle;
import android.view.*;
import android.widget.*;
import java.io.*;
import java.net.*;
import java.util.*;
import java.util.concurrent.*;
import org.json.*;

/** Antennes : configuration automatique (MikroTik), navigateur embarqué (autres), détection et parc. */
public class Antennes extends Activity {
    private LinearLayout box;
    // marque, adresse d'usine habituelle, rappel d'accès
    private static final String[][] BRANDS = {
        {"Ubiquiti", "https://192.168.1.20", "LiteBeam, NanoStation, PowerBeam, Rocket 5AC, LiteAP : ubnt / ubnt en sortie d'usine. Certains modèles utilisent 192.168.1.1. UniFi sans DHCP : même adresse .20. Les firmwares récents imposent de créer un mot de passe."},
        {"Cudy", "192.168.10.1", "Essayez aussi cudy.net. Certains modèles fibre utilisent 192.168.1.1. Mot de passe : voir l'étiquette ou le premier démarrage."},
        {"Grandstream", "https://192.168.1.2", "GWN76xx/ELR : adresse reçue par DHCP (192.168.1.2 est votre adresse habituelle). Sinon https://gwn_<MAC sans les deux-points>.local (Android 12 ou plus). Utilisateur admin, mot de passe sur l'étiquette ; 5 erreurs bloquent 15 minutes."},
        {"Comfast", "192.168.10.1", "Adresse et mot de passe variables selon le modèle (souvent admin) : vérifiez l'étiquette."},
        {"Tenda", "192.168.0.1", "Essayez aussi tendawifi.com. L'adresse des antennes CPE varie selon le modèle : voir l'étiquette."},
        {"Wavlink", "192.168.10.1", "Essayez aussi wavlogin.link. Voir l'étiquette pour le mot de passe."},
        {"MikroTik", "192.168.88.1", "Utilisateur admin, mot de passe sur l'étiquette des modèles récents."}};

    private int dp(int v) { return (int) (v * getResources().getDisplayMetrics().density); }
    private void toast(String t) { Toast.makeText(this, t, Toast.LENGTH_LONG).show(); }
    private void dialog(String t, String m) { new AlertDialog.Builder(this).setTitle(t).setMessage(m).setPositiveButton("OK", null).show(); }

    private void button(String label, int color, final Runnable r) { box.addView(Pages.raised(this, label, color, r)); }

    private void open(String url) { startActivity(new Intent(this, WebFig.class).putExtra("url", url)); }

    private EditText field(LinearLayout p, String hint, String value) {
        EditText e = new EditText(this);
        e.setHint(hint);
        e.setText(value);
        e.setSingleLine(true);
        p.addView(e);
        return e;
    }

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        setTitle("Antennes et points d'accès");
        box = new LinearLayout(this);
        box.setOrientation(LinearLayout.VERTICAL);
        box.setPadding(dp(14), dp(10), dp(14), dp(30));
        ScrollView s = new ScrollView(this);
        s.addView(box);
        s.setBackgroundColor(0xfff4f8f6);
        setContentView(s);
        button("🔎  Détecter les antennes du réseau", 0xff1565c0, new Runnable() { public void run() { detect(); }});
        button("📋  Mon parc d'antennes (état en ligne)", 0xff6a1b9a, new Runnable() { public void run() { fleet(); }});
        int[] colors = {0xff0277bd, 0xffef6c00, 0xff00838f, 0xff558b2f, 0xffc62828, 0xff4527a0, 0xff0B6E4F};
        for (int i = 0; i < BRANDS.length; i++) {
            final String[] b = BRANDS[i];
            button("Conf " + b[0] + " antenne", colors[i], new Runnable() { public void run() { brand(b); }});
        }
    }

    private void brand(final String[] b) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(20), dp(8), dp(20), 0);
        TextView t = new TextView(this);
        t.setText(b[2] + "\n\nDonnez au téléphone une adresse dans le même réseau si la page ne s'ouvre pas.");
        p.addView(t);
        final EditText ip = field(p, "Adresse de l'antenne", b[1]);
        AlertDialog.Builder d = new AlertDialog.Builder(this).setTitle(b[0]).setView(p)
            .setPositiveButton("Ouvrir l'interface", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface x, int w) { String address = ip.getText().toString().trim();
                    open(address.startsWith("http") ? address : "http://" + address); }
            })
            .setNeutralButton("Ajouter au parc", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface x, int w) { remember(b[0], ip.getText().toString().trim()); }
            });
        if (b[0].equals("MikroTik")) d.setNegativeButton("Config auto (AP)", new DialogInterface.OnClickListener() {
            public void onClick(DialogInterface x, int w) { mikrotik(ip.getText().toString().trim()); }
        });
        d.show();
    }

    /** Transforme un MikroTik en point d'accès transparent. */
    private void mikrotik(String address) {
        LinearLayout p = new LinearLayout(this);
        p.setOrientation(LinearLayout.VERTICAL);
        p.setPadding(dp(20), dp(8), dp(20), 0);
        final EditText ip = field(p, "Adresse actuelle", address), user = field(p, "Utilisateur", "admin"), pass = field(p, "Mot de passe", ""),
                name = field(p, "Nom de l'antenne", "AP-1"), ssid = field(p, "SSID", "WIFI-ZONE"), key = field(p, "Clé Wi-Fi (vide = ouvert)", ""),
                fixed = field(p, "IP fixe, ex. 10.10.10.2/24 (vide = DHCP)", ""), gateway = field(p, "Passerelle si IP fixe", "10.10.10.1");
        pass.setInputType(129);
        ScrollView s = new ScrollView(this);
        s.addView(p);
        new AlertDialog.Builder(this).setTitle("MikroTik en point d'accès").setView(s).setNegativeButton("Annuler", null)
            .setPositiveButton("Appliquer (remplace la config)", new DialogInterface.OnClickListener() {
                public void onClick(DialogInterface x, int w) {
                    final ProgressDialog wait = ProgressDialog.show(Antennes.this, null, "Configuration…");
                    try {
                        final String input = new JSONObject().put("a", "apply").put("apmode", "1").put("wipe", "1").put("sure", "1")
                                .put("ip", ip.getText().toString().trim()).put("user", user.getText().toString()).put("pass", pass.getText().toString())
                                .put("host", name.getText().toString()).put("ssid", ssid.getText().toString()).put("wkey", key.getText().toString())
                                .put("apip", fixed.getText().toString().trim()).put("apgw", gateway.getText().toString().trim()).toString();
                        new Thread(new Runnable() { public void run() {
                            String result;
                            try {
                                JSONObject r = new JSONObject(engine(input));
                                JSONArray err = r.getJSONArray("err");
                                result = err.length() > 0 ? err.join("\n") : r.optString("msg").startsWith("Configuration lancée")
                                        ? "Configuration lancée. Attendez une minute puis reconnectez-vous au réseau." : r.optString("msg");
                            } catch (Exception e) { result = "Échec : " + e.getMessage(); }
                            final String text = result;
                            runOnUiThread(new Runnable() { public void run() { if (isFinishing() || isDestroyed()) return; wait.dismiss(); dialog("Résultat", text); }});
                        }}).start();
                    } catch (JSONException e) { if (isFinishing() || isDestroyed()) return; wait.dismiss(); }
                }
            }).show();
    }

    private String engine(String input) throws Exception {
        File root = new File(getFilesDir(), "htdocs");
        Installer.install(this, root);
        Installer.addons(this, root);
        ProcessBuilder pb = new ProcessBuilder(getApplicationInfo().nativeLibraryDir + "/libphp.so", "-d", "display_errors=0", "wizard.php");
        pb.directory(root);
        java.lang.Process p = pb.start();
        try (OutputStream o = p.getOutputStream()) { o.write(input.getBytes("UTF-8")); }
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        Installer.copy(p.getInputStream(), out);
        p.waitFor();
        return out.toString("UTF-8");
    }

    /** Découverte Ubiquiti (UDP 10001) et interfaces web du réseau /24. */
    private void detect() {
        final ProgressDialog wait = ProgressDialog.show(this, null, "Analyse du réseau…");
        new Thread(new Runnable() { public void run() {
            final Map<String, String> found = new ConcurrentHashMap<>();
            try {
                JSONArray nets = new JSONArray(Nets.list());
                for (int n = 0; n < nets.length(); n++) {
                    ubiquiti(nets.getJSONObject(n).getString("bc"), found);
                    String prefix = nets.getJSONObject(n).getString("net").replace("0/24", "");
                    ExecutorService pool = Executors.newFixedThreadPool(32);
                    for (int i = 1; i < 255; i++) {
                        final String ip = prefix + i;
                        pool.execute(new Runnable() { public void run() { probe(ip, found); }});
                    }
                    pool.shutdown();
                    pool.awaitTermination(40, TimeUnit.SECONDS);
                }
            } catch (Exception ignored) { }
            runOnUiThread(new Runnable() { public void run() {
                if (isFinishing() || isDestroyed()) return; wait.dismiss();
                if (found.isEmpty()) { dialog("Détection", "Aucun appareil trouvé sur le réseau Wi-Fi ou VPN."); return; }
                final List<String> ips = new ArrayList<>(found.keySet());
                Collections.sort(ips);
                String[] items = new String[ips.size()];
                for (int i = 0; i < items.length; i++) items[i] = ips.get(i) + "  ·  " + found.get(ips.get(i));
                new AlertDialog.Builder(Antennes.this).setTitle(items.length + " appareil(s)").setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) {
                        final String ip = ips.get(i), info = found.get(ip);
                        new AlertDialog.Builder(Antennes.this).setTitle(ip).setMessage(info)
                            .setPositiveButton("Ouvrir", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface x, int w) { open("http://" + ip); }})
                            .setNeutralButton("Ajouter au parc", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface x, int w) { remember(info, ip); }}).show();
                    }
                }).show();
            }});
        }}).start();
    }

    private void ubiquiti(String broadcast, Map<String, String> found) {
        try (DatagramSocket s = new DatagramSocket()) {
            s.setBroadcast(true);
            s.setSoTimeout(500);
            s.send(new DatagramPacket(new byte[] {1, 0, 0, 0}, 4, InetAddress.getByName(broadcast), 10001));
            byte[] b = new byte[2048];
            for (long end = System.currentTimeMillis() + 2500; System.currentTimeMillis() < end;) {
                DatagramPacket p = new DatagramPacket(b, b.length);
                try { s.receive(p); } catch (SocketTimeoutException e) { continue; }
                String name = "", model = "";
                for (int i = 4; i + 3 <= p.getLength();) {
                    int type = b[i] & 255, len = (b[i + 1] & 255) << 8 | (b[i + 2] & 255);
                    if (i + 3 + len > p.getLength()) break;
                    if (type == 0x0b) name = new String(b, i + 3, len, "UTF-8");
                    if (type == 0x0c || type == 0x14) model = new String(b, i + 3, len, "UTF-8");
                    i += 3 + len;
                }
                found.put(p.getAddress().getHostAddress(), "Ubiquiti " + model + " " + name);
            }
        } catch (IOException ignored) { }
    }

    private void probe(String ip, Map<String, String> found) {
        if (found.containsKey(ip)) return;
        try (Socket s = new Socket()) {
            s.connect(new InetSocketAddress(ip, 80), 900);
            s.setSoTimeout(1500);
            s.getOutputStream().write(("GET / HTTP/1.0\r\nHost: " + ip + "\r\n\r\n").getBytes("US-ASCII"));
            byte[] b = new byte[8192];
            int total = 0, n;
            while (total < b.length && (n = s.getInputStream().read(b, total, b.length - total)) > 0) total += n;
            String page = new String(b, 0, total, "ISO-8859-1").toLowerCase(Locale.ROOT), label = "Interface web";
            String[][] marks = {{"ubnt", "Ubiquiti"}, {"airos", "Ubiquiti"}, {"unifi", "Ubiquiti"}, {"routeros", "MikroTik"}, {"mikrotik", "MikroTik"},
                    {"cudy", "Cudy"}, {"grandstream", "Grandstream"}, {"gwn", "Grandstream"}, {"tenda", "Tenda"}, {"wavlink", "Wavlink"}, {"luci", "OpenWrt / LuCI"}};
            for (String[] m : marks) if (page.contains(m[0])) { label = m[1] + " (probable)"; break; }
            found.put(ip, label);
        } catch (IOException closed) { }
    }

    private void remember(String label, String ip) {
        ip = ip.replaceFirst("^https?://", "");
        if (ip.isEmpty()) return;
        getPreferences(0).edit().putString("d:" + ip, label.replace(" (probable)", "")).apply();
        toast("Ajouté au parc");
    }

    private void fleet() {
        final List<String> ips = new ArrayList<>();
        for (String k : getPreferences(0).getAll().keySet()) if (k.startsWith("d:")) ips.add(k.substring(2));
        if (ips.isEmpty()) { dialog("Mon parc", "Aucune antenne. Utilisez « Détecter » ou « Ajouter au parc »."); return; }
        Collections.sort(ips);
        final ProgressDialog wait = ProgressDialog.show(this, null, "Vérification…");
        new Thread(new Runnable() { public void run() {
            final String[] items = new String[ips.size()];
            for (int i = 0; i < items.length; i++) {
                boolean up = false;
                for (int port : new int[] {80, 443, 22, 8728}) {
                    try (Socket s = new Socket()) { s.connect(new InetSocketAddress(ips.get(i), port), 700); up = true; break; }
                    catch (IOException ignored) { }
                }
                items[i] = (up ? "🟢 " : "🔴 ") + getPreferences(0).getString("d:" + ips.get(i), "") + "  ·  " + ips.get(i);
            }
            runOnUiThread(new Runnable() { public void run() {
                if (isFinishing() || isDestroyed()) return; wait.dismiss();
                new AlertDialog.Builder(Antennes.this).setTitle("Mon parc").setItems(items, new DialogInterface.OnClickListener() {
                    public void onClick(DialogInterface d, int i) {
                        final String ip = ips.get(i);
                        final EditText name = new EditText(Antennes.this);
                        name.setText(getPreferences(0).getString("d:" + ip, ""));
                        new AlertDialog.Builder(Antennes.this).setTitle(ip).setView(name)
                            .setPositiveButton("Ouvrir", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface x, int w) { open("http://" + ip); }})
                            .setNeutralButton("Renommer", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface x, int w) { remember(name.getText().toString(), ip); }})
                            .setNegativeButton("Retirer", new DialogInterface.OnClickListener() {
                                public void onClick(DialogInterface x, int w) { getPreferences(0).edit().remove("d:" + ip).apply(); }}).show();
                    }
                }).show();
            }});
        }}).start();
    }
}
